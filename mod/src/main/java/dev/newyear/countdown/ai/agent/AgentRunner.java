package dev.newyear.countdown.ai.agent;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.newyear.countdown.ai.WishModels;
import dev.newyear.countdown.ai.openai.ApiException;
import dev.newyear.countdown.ai.openai.ApiResponse;
import dev.newyear.countdown.ai.openai.OpenAiClient;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 도구 호출 루프. 모델이 함수를 부르면 실행해 결과를 돌려주고, 최종 구조화 응답이 나올 때까지 반복한다.
 * Minecraft 와 무관하다 — 도구 실행은 {@link ToolExecutor} 가 맡는다 (서버 스레드 전환은 그쪽 책임).
 */
public final class AgentRunner {
    public interface ToolExecutor {
        /** 결과는 모델에 그대로 전달할 문자열 (보통 JSON). 예외를 던지지 말고 오류도 문자열로 돌려준다. */
        String execute(String name, String argumentsJson);
    }

    public record Request(String model, String reasoningEffort, String instructions, List<JsonObject> input,
                          JsonArray tools, JsonObject outputSchema, String schemaName, int maxRounds, int maxCalls,
                          int maxOutputTokens, boolean store, String cacheKey, String safetyId, PromptCache cache) {
        public Request(String model, String reasoningEffort, String instructions, List<JsonObject> input,
                       JsonArray tools, JsonObject outputSchema, String schemaName, int maxRounds, int maxCalls,
                       int maxOutputTokens, boolean store, String cacheKey, String safetyId) {
            this(model, reasoningEffort, instructions, input, tools, outputSchema, schemaName, maxRounds, maxCalls,
                    maxOutputTokens, store, cacheKey, safetyId, PromptCache.LEGACY);
        }
    }

    public record ToolTrace(String name, String arguments, String result, long millis) {}

    public static final class Result {
        public String text = "";
        public JsonObject json;
        public ApiResponse.Usage usage = ApiResponse.Usage.ZERO;
        public int rounds;
        public int apiCalls;
        public final List<ToolTrace> trace = new ArrayList<>();
        public boolean truncated;
        /** 한도(맡긴 칩, 도구 횟수, 출력 토큰) 때문에 도구를 끊고 마무리했다: 할 일이 남았을 수 있다. */
        public boolean limited;
    }

    private final OpenAiClient client;

    public AgentRunner(OpenAiClient client) {
        this.client = client;
    }

    public Result run(Request req, ToolExecutor tools, OpenAiClient.CancelToken cancel, Consumer<ApiResponse.Usage> onUsage,
                      Consumer<String> onStatus) throws ApiException {
        return run(req, tools, cancel, onUsage, onStatus, null);
    }

    public Result run(Request req, ToolExecutor tools, OpenAiClient.CancelToken cancel, Consumer<ApiResponse.Usage> onUsage,
                      Consumer<String> onStatus, Supplier<String> unfinishedWork) throws ApiException {
        return run(req, tools, cancel, onUsage, onStatus, unfinishedWork, null);
    }

    /** 한도에 걸린 대답의 마무리 부탁. 소원은 끝나지 않고 잠시 멈추며, 같은 대화에서 이어 간다. */
    private static final String PAUSE_REPLY = "Reply now with the final JSON: say briefly what is done and what is still left. "
            + "This wish only pauses here: the player continues it in this same chat by saying \"이어서 해줘\", so never tell them to make a new wish. "
            + "Set expect_reply to true if ANY part of the wish is still undone, false only if all of it is finished.";

    /** 마무리 문장. 맡긴 칩(소원 값)을 거의 다 쓰면 도구를 끊고 바로 대답하게 한다. */
    static final String WRAP_UP = "[system] The player's chip deposit for this reply is almost used up. Do not call tools. "
            + AgentRunner.PAUSE_REPLY;

    /**
     * spendLimit: 요청 전에 true 를 돌려주면(맡긴 칩을 다 써 감) 그때부터 도구 없이 마무리 대답만 한다.
     */
    public Result run(Request req, ToolExecutor tools, OpenAiClient.CancelToken cancel, Consumer<ApiResponse.Usage> onUsage,
                      Consumer<String> onStatus, Supplier<String> unfinishedWork, java.util.function.BooleanSupplier spendLimit) throws ApiException {
        Result result = new Result();
        PromptCache cache = req.cache().forModel(req.model());
        List<JsonObject> context = firstInput(req, cache);
        List<JsonObject> pending = new ArrayList<>(context);
        String previousId = null;
        int totalCalls = 0;
        int repairs = 0;
        int implementationRepairs = 0;
        boolean toolsAllowed = true;

        boolean wrapped = false;
        while (true) {
            if (cancel != null && cancel.isCancelled()) throw new ApiException(ApiException.Kind.CANCELLED, "cancelled");
            if (!wrapped && result.apiCalls > 0 && spendLimit != null && spendLimit.getAsBoolean()) {
                wrapped = true;
                result.limited = true;
                toolsAllowed = false;
                JsonObject nudge = userMessage(WRAP_UP);
                context.add(nudge);
                pending.add(nudge);
            }
            JsonObject body = buildBody(req, cache, req.store() && previousId != null ? pending : context, previousId, toolsAllowed);
            ApiResponse r;
            try {
                r = client.create(body, cancel, WishModels.minTimeoutSeconds(req.reasoningEffort()));
            } catch (ApiException e) {
                // 캐시 항목을 모르는 API(프록시 등): 같은 내용을 예전 방식으로 한 번 다시 보낸다
                if (result.apiCalls > 0 || cache.mode() == PromptCache.Mode.LEGACY || !PromptCache.rejected(e, req.model())) throw e;
                cache = PromptCache.LEGACY;
                context = firstInput(req, cache);
                pending = new ArrayList<>(context);
                continue;
            }
            result.apiCalls++;
            result.usage = result.usage.plus(r.usage);
            if (onUsage != null) onUsage.accept(r.usage);
            previousId = r.id;
            pending = new ArrayList<>();
            context.addAll(r.outputItems);

            if (!r.functionCalls.isEmpty() && toolsAllowed) {
                result.rounds++;
                for (ApiResponse.FunctionCall call : r.functionCalls) {
                    String out;
                    long t0 = System.nanoTime();
                    if (++totalCalls > req.maxCalls()) {
                        result.limited = true;
                        out = "{\"error\":\"Tool call limit for this turn reached. Stop calling tools and give your final answer now.\"}";
                    } else {
                        if (onStatus != null) onStatus.accept(call.name());
                        out = tools.execute(call.name(), call.arguments());
                    }
                    long ms = (System.nanoTime() - t0) / 1_000_000;
                    result.trace.add(new ToolTrace(call.name(), call.arguments(), out, ms));
                    JsonObject item = new JsonObject();
                    item.addProperty("type", "function_call_output");
                    item.addProperty("call_id", call.callId());
                    item.addProperty("output", out);
                    context.add(item);
                    pending.add(item);
                }
                if (result.rounds >= req.maxRounds()) {
                    // 라운드 한도: 도구 없이 마무리하게 한다
                    result.limited = true;
                    toolsAllowed = false;
                    JsonObject nudge = userMessage("[system] Tool round limit reached. Do not call tools. " + PAUSE_REPLY);
                    context.add(nudge);
                    pending.add(nudge);
                }
                continue;
            }

            // Give the model a bounded opportunity to finish required implementation before narrating success.
            if (unfinishedWork != null && toolsAllowed && totalCalls < req.maxCalls() && implementationRepairs < 2) {
                String missing = unfinishedWork.get();
                if (missing != null && !missing.isBlank()) {
                    implementationRepairs++;
                    JsonObject nudge = userMessage("[system] " + missing);
                    context.add(nudge);
                    pending.add(nudge);
                    continue;
                }
            }

            // 최종 응답
            String text = r.outputText == null ? "" : r.outputText.trim();
            if (text.isEmpty() && r.refusal != null) {
                result.text = r.refusal;
                result.json = fallbackJson(r.refusal);
                return result;
            }
            JsonObject parsed = tryParse(text);
            if (parsed != null && (req.outputSchema() == null || hasRequired(parsed, req.outputSchema()))) {
                result.text = text;
                result.json = parsed;
                result.truncated = "incomplete".equals(r.status);
                result.limited |= result.truncated;
                return result;
            }
            if (req.outputSchema() == null && !text.isEmpty()) {
                result.text = text;
                return result;
            }
            // 출력 복구: 한두 번까지 다시 요청
            if (repairs++ < 2) {
                String why = "incomplete".equals(r.status) ? "Your answer was cut off (" + r.incompleteReason + "). Be brief." :
                        "Your last message was not a valid JSON object matching the required schema.";
                JsonObject nudge = userMessage("[system] " + why + " Reply again with ONLY the final JSON object.");
                context.add(nudge);
                pending.add(nudge);
                if ("incomplete".equals(r.status)) {
                    result.limited = true;
                    toolsAllowed = false;
                }
                continue;
            }
            if (!text.isEmpty()) {
                // 마지막 수단: 평문을 대사로 사용
                result.text = text;
                result.json = fallbackJson(text);
                return result;
            }
            throw new ApiException(ApiException.Kind.INVALID_OUTPUT, "model returned no usable output");
        }
    }

    /** 첫 요청의 input. 공통 지침은 여기 한 번만 들어가고, 도구 루프에서는 문맥(또는 previous_response_id)으로 이어진다. */
    private static List<JsonObject> firstInput(Request req, PromptCache cache) {
        List<JsonObject> in = new ArrayList<>();
        if (cache.mode() == PromptCache.Mode.SHARED && req.instructions() != null) in.add(cache.sharedMessage(req.instructions()));
        in.addAll(req.input());
        return in;
    }

    private JsonObject buildBody(Request req, PromptCache cache, List<JsonObject> input, String previousId, boolean toolsAllowed) {
        JsonObject body = new JsonObject();
        body.addProperty("model", req.model());
        if (req.instructions() != null && cache.mode() != PromptCache.Mode.SHARED) body.addProperty("instructions", req.instructions());
        if (cache.mode() == PromptCache.Mode.ONE_SHOT) {
            JsonObject options = new JsonObject();
            options.addProperty("mode", "explicit");   // 캐시 지점이 없으면 읽지도 쓰지도 않는다
            body.add("prompt_cache_options", options);
        }
        JsonArray in = new JsonArray();
        for (JsonObject o : input) in.add(o);
        body.add("input", in);
        if (req.store() && previousId != null) body.addProperty("previous_response_id", previousId);
        if (req.tools() != null && !req.tools().isEmpty()) {
            body.add("tools", req.tools());
            body.addProperty("tool_choice", toolsAllowed ? "auto" : "none");
            body.addProperty("parallel_tool_calls", true);
        }
        if (req.reasoningEffort() != null && !req.reasoningEffort().isEmpty() && !req.reasoningEffort().equals("none")) {
            JsonObject reasoning = new JsonObject();
            reasoning.addProperty("effort", req.reasoningEffort());
            body.add("reasoning", reasoning);
        }
        if (req.outputSchema() != null) {
            JsonObject format = new JsonObject();
            format.addProperty("type", "json_schema");
            format.addProperty("name", req.schemaName() == null ? "reply" : req.schemaName());
            format.addProperty("strict", true);
            format.add("schema", req.outputSchema());
            JsonObject text = new JsonObject();
            text.add("format", format);
            body.add("text", text);
        }
        if (req.maxOutputTokens() > 0) body.addProperty("max_output_tokens", req.maxOutputTokens());
        body.addProperty("store", req.store());
        if (!req.store()) {
            JsonArray include = new JsonArray();
            include.add("reasoning.encrypted_content");
            body.add("include", include);
        }
        if (req.cacheKey() != null) body.addProperty("prompt_cache_key", req.cacheKey());
        if (req.safetyId() != null) body.addProperty("safety_identifier", req.safetyId());
        return body;
    }

    public static JsonObject userMessage(String text) {
        JsonObject m = new JsonObject();
        m.addProperty("role", "user");
        m.addProperty("content", text);
        return m;
    }

    /** 글과 사진 한 장. detail "low": 512×512 안으로 줄여서 보므로 토큰이 가장 적다. */
    public static JsonObject userMessageWithImage(String text, String imageDataUrl) {
        JsonArray content = new JsonArray();
        JsonObject t = new JsonObject();
        t.addProperty("type", "input_text");
        t.addProperty("text", text);
        content.add(t);
        JsonObject img = new JsonObject();
        img.addProperty("type", "input_image");
        img.addProperty("image_url", imageDataUrl);
        img.addProperty("detail", "low");
        content.add(img);
        JsonObject m = new JsonObject();
        m.addProperty("role", "user");
        m.add("content", content);
        return m;
    }

    public static JsonObject developerMessage(String text) {
        JsonObject m = new JsonObject();
        m.addProperty("role", "developer");
        m.addProperty("content", text);
        return m;
    }

    public static JsonObject assistantMessage(String text) {
        JsonObject m = new JsonObject();
        m.addProperty("role", "assistant");
        m.addProperty("content", text);
        return m;
    }

    static JsonObject tryParse(String text) {
        if (text == null || text.isEmpty()) return null;
        String t = text.trim();
        if (t.startsWith("```")) {
            int nl = t.indexOf('\n');
            int end = t.lastIndexOf("```");
            if (nl > 0 && end > nl) t = t.substring(nl + 1, end).trim();
        }
        int s = t.indexOf('{'), e = t.lastIndexOf('}');
        if (s < 0 || e <= s) return null;
        try {
            JsonElement el = JsonParser.parseString(t.substring(s, e + 1));
            return el.isJsonObject() ? el.getAsJsonObject() : null;
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private static boolean hasRequired(JsonObject obj, JsonObject schema) {
        if (!schema.has("required")) return true;
        for (JsonElement k : schema.getAsJsonArray("required")) if (!obj.has(k.getAsString())) return false;
        return true;
    }

    private static JsonObject fallbackJson(String text) {
        JsonObject o = new JsonObject();
        o.addProperty("say", text.length() > 600 ? text.substring(0, 600) : text);
        o.addProperty("expect_reply", false);
        o.add("quick_replies", new JsonArray());
        o.addProperty("mood", "neutral");
        return o;
    }
}
