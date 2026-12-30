package dev.newyear.countdown.ai.agent;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.newyear.countdown.NewYearCountdown;
import dev.newyear.countdown.ai.AiConfig;
import dev.newyear.countdown.ai.WishChips;
import dev.newyear.countdown.ai.WishEngine;
import dev.newyear.countdown.ai.WishModels;
import dev.newyear.countdown.ai.openai.ApiException;
import dev.newyear.countdown.ai.openai.ApiResponse;
import dev.newyear.countdown.ai.openai.OpenAiClient;
import dev.newyear.countdown.ai.wish.Quest;
import dev.newyear.countdown.ai.wish.Wish;
import net.minecraft.server.level.ServerPlayer;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * AI 턴 실행기. 서버 메인 스레드를 막지 않도록 HTTP 와 도구 루프는 작업 스레드에서 돌고,
 * 세계를 읽고 바꾸는 도구 처리기는 서버 스레드로 넘겨 실행한다.
 * 플레이어마다 한 턴만 진행한다. 새 입력은 막고, 시스템 알림은 원래 종류와 순서를 보존한다.
 */
public final class WishAgent {
    private final WishEngine eng;
    private final OpenAiClient client;
    private final OpenAiClient imageClient;
    private final AgentRunner runner;
    private final ThreadPoolExecutor pool;
    private final AtomicInteger threadSeq = new AtomicInteger();

    private static final class InFlight {
        final OpenAiClient.CancelToken cancel = new OpenAiClient.CancelToken();
        /** 이번 대답에 맡긴 칩 (0 = 칩을 받지 않는 대답). */
        long chipHold;
        /** 이번 대답의 칩 값 비율 (해피아워 할인 × 관리자 배수 × 모델 배수). 도중에 해피아워나 배수가 바뀌어도 그대로다. */
        double chipRate = 1;
        /** 그 가운데 모델 배수. 그림 생성처럼 모델과 상관없는 비용에는 붙이지 않는다. */
        double markup = 1;
        boolean happyHour;
        WishModels.Choice choice;
        UUID chipOwner;
        String chipName;
        /** 이번 대답에 실제로 쓴 비용 (작업 스레드가 더한다). */
        private double spentUsd, lastUsd;
        /** 할 일을 남기고 멈췄다 (정산 안내에 이어 하는 법을 적는다). */
        boolean paused;
        /** 이번 대답이 부른 도구 (작업 스레드만 더하고, 끝난 뒤 서버 스레드가 읽는다). 오류로 끊겨도 남는다. */
        final List<AgentRunner.ToolTrace> work = java.util.Collections.synchronizedList(new ArrayList<>());
        boolean settled;
        /** 작업 스레드가 시작했다 (정산도 거기서 한다). */
        volatile boolean started;

        synchronized void spend(double usd) {
            spentUsd += Math.max(0, usd);
            lastUsd = Math.max(0, usd);
        }

        /** 요청 말고 따로 든 비용 (그림 생성): 다음 요청 비용 추정에는 넣지 않는다. */
        synchronized void spendExtra(double usd) {
            spentUsd += Math.max(0, usd) / markup;
        }

        synchronized double spent() {
            return spentUsd;
        }

        /** 맡긴 칩으로 다음 요청을 감당하기 어려운지. */
        synchronized boolean nearlySpent() {
            return chipHold > 0 && WishChips.nearlySpent(chipHold, spentUsd, lastUsd, chipRate);
        }

        /** 맡긴 칩으로 아직 치를 수 있는 그림 생성 비용 (칩을 받지 않는 대답이면 무한). */
        synchronized double leftUsd() {
            return chipHold <= 0 ? Double.POSITIVE_INFINITY : (WishChips.usd(chipHold, chipRate) - spentUsd) * markup;
        }
    }

    /** 서버 스레드에서만 접근. */
    private final TurnQueue<InFlight> turns = new TurnQueue<>();
    private final Map<UUID, Long> lastRequest = new HashMap<>();

    public WishAgent(WishEngine eng) {
        this.eng = eng;
        AiConfig cfg = AiConfig.get();
        this.client = new OpenAiClient(() -> {
            AiConfig c = AiConfig.get();
            return new OpenAiClient.Settings(c.effectiveApiBase(), AiConfig.apiKey(), Duration.ofSeconds(c.requestTimeoutSeconds), c.maxRetries);
        });
        this.runner = new AgentRunner(client);
        this.imageClient = new OpenAiClient(() -> {
            AiConfig c = AiConfig.get();
            return new OpenAiClient.Settings(c.effectiveApiBase(),AiConfig.apiKey(),Duration.ofSeconds(c.imageTimeoutSeconds),0);
        });
        this.pool = new ThreadPoolExecutor(cfg.maxConcurrentRequests, cfg.maxConcurrentRequests, 30, TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(cfg.maxQueuedRequests), r -> {
            Thread t = new Thread(r, "WishAI-" + threadSeq.incrementAndGet());
            t.setDaemon(true);
            return t;
        });
        this.pool.allowCoreThreadTimeOut(true);
    }

    public OpenAiClient client() {
        return client;
    }

    public int queued() {
        return pool.getQueue().size();
    }

    public int active() {
        return pool.getActiveCount();
    }

    public boolean busy(String wishId) {
        return turns.busyWish(wishId);
    }

    public boolean busyPlayer(UUID player) { return turns.busy(player); }

    public String busyWish(UUID player) {
        for (var a : turns.active()) if (java.util.Objects.equals(a.request().player(), player)) return a.request().wishId();
        return null;
    }

    public boolean rejectWhileBusy(ServerPlayer player) {
        if (!busyPlayer(player.getUUID())) return false;
        eng.ui().thinking(player, busyWish(player.getUUID()), true, "앞선 대답을 마무리하는 중");
        return true;
    }

    public void shutdown() {
        for (var a : turns.active()) a.token().cancel.cancel();
        pool.shutdownNow();
        try {
            pool.awaitTermination(3, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** 킬 스위치: 대기열을 비우고 진행 중인 요청을 모두 취소한다 (실행기는 살려 둔다). */
    public void shutdownQueued() {
        pool.getQueue().clear();
        for (var a : turns.active()) {
            a.token().cancel.cancel();
            if (!a.token().started) settleChips(a.token());   // 줄 서 있던 소원은 실행되지 않으므로 맡긴 칩을 여기서 돌려준다
            release(a.request(), a.token());
        }
        turns.clear();
    }

    /** 진행 중인 요청 취소 (소원 취소 시). */
    public void cancel(String wishId, boolean hard) {
        turns.discardWish(wishId);
        if (hard) for (var a : turns.active()) {
            if (!java.util.Objects.equals(wishId, a.request().wishId())) continue;
            a.token().cancel.cancel();
            release(a.request(), a.token());
        }
    }

    // ---------------------------------------------------------------- 제출 (서버 스레드)

    /** 사진은 붙인 턴에만 보내고 대화 기록에는 표시만 남긴다 (다음 턴마다 다시 보내면 토큰이 쌓인다). */
    static final String PHOTO_NOTE = "[The player attached the photo below. It is sent only with this message; later turns show just \""
            + dev.newyear.countdown.ai.image.WishPhoto.MARK + "\", so keep in your reply or memories whatever you will need from it. "
            + "To use the picture itself in the world (item look, display, fireworks picture), call save_photo_texture in this turn.]";

    public void submit(TurnRequest req) {
        Wish w = req.wishId() == null ? null : eng.state().wishes.get(req.wishId());
        ServerPlayer p = req.player() == null ? null : eng.player(req.player());

        if (busyPlayer(req.player()) || (w != null && busy(w.id))) {
            if (req.kind() == TurnRequest.Kind.PLAYER) {
                if (p != null) rejectWhileBusy(p);
            } else if (!turns.defer(req)) {
                NewYearCountdown.LOGGER.warn("[WishAI] deferred notification queue full for {}", req.wishId());
            }
            return;
        }

        String refusal = gate(req, p);
        if (refusal != null) {
            if (p != null && req.kind() != TurnRequest.Kind.AUTONOMOUS) eng.ui().spiritLine(p, w == null ? null : w.id, refusal, "sad");
            if (p != null) eng.ui().thinking(p, w == null ? null : w.id, false, "");
            return;
        }
        AiConfig cfg = AiConfig.get();
        String turnId = "t-" + UUID.randomUUID().toString().substring(0, 8);
        // 요청 내용은 지금 서버 상태로 만든다
        List<JsonObject> input = new ArrayList<>();
        ContextBuilder.MemoryQuery mq = new ContextBuilder.MemoryQuery();
        input.add(AgentRunner.developerMessage(ContextBuilder.turnContext(eng, req, w, p, mq)));
        if (w != null) {
            int from = Math.max(0, w.conversation.size() - 16);
            // 마지막 줄은 이번 요청 메시지일 수 있으므로 중복을 피한다
            int to = w.conversation.size();
            if (req.kind() == TurnRequest.Kind.PLAYER && to > 0 && w.conversation.get(to - 1).role().equals("player")
                    && w.conversation.get(to - 1).text().equals(req.message())) to--;
            for (int i = from; i < to; i++) {
                Wish.Line l = w.conversation.get(i);
                if (l.role().equals("player")) input.add(AgentRunner.userMessage(l.text()));
                else if (l.role().equals("spirit")) input.add(AgentRunner.assistantMessage(l.text()));
            }
        }
        if (w != null && w.hasPausedWork()) input.add(AgentRunner.developerMessage(PausedWork.INTRO + w.pausedWork));
        String msg = switch (req.kind()) {
            case PLAYER -> req.message();
            case UI -> req.message();
            case SCRIPT -> "[script notification] " + req.trigger() + (req.message() == null || req.message().isEmpty() ? "" : " | data: " + req.message());
            case AUTONOMOUS -> "[autonomous check] " + req.trigger()
                    + "\nDecide whether something should happen in the world now, based on memories and the real state. "
                    + "It is fine to do nothing (say = \"\"). If you act, keep it small, delightful, fair, connected to past events; never grief.";
        };
        if (req.image() != null && req.kind() == TurnRequest.Kind.PLAYER) {
            input.add(AgentRunner.userMessageWithImage(msg + "\n" + PHOTO_NOTE, req.image()));
        } else {
            input.add(AgentRunner.userMessage(msg));
        }

        boolean autonomous = req.kind() == TurnRequest.Kind.AUTONOMOUS;
        WishModels.Choice choice = autonomous ? new WishModels.Choice(cfg.model, cfg.autonomyReasoningEffort) : choiceOf(req.player());
        AgentRunner.Request areq = new AgentRunner.Request(choice.model(), choice.effort(),
                Prompts.instructions(), input, Tools.definitions(), Prompts.outputSchema(), "wish_reply",
                cfg.maxToolRounds, cfg.maxToolCallsPerTurn, WishModels.maxOutputTokens(cfg, choice.effort()), cfg.storeResponses, Prompts.VERSION, safetyId(req.player()),
                PromptCache.configured(cfg.promptCacheMode, cfg.promptCacheTtl));

        InFlight f = new InFlight();
        if (!turns.start(req, f)) return;
        if (w != null) {
            w.thinking = true;
            w.turns++;
            if (w.state == Wish.State.CREATED || w.state == Wish.State.PAUSED) eng.wishes().transition(w, Wish.State.ANALYZING, "thinking");
        }
        if (p != null) eng.ui().thinking(p, w == null ? null : w.id, true, "대답을 준비하는 중");
        if (req.player() != null && req.kind() == TurnRequest.Kind.PLAYER) lastRequest.put(req.player(), System.currentTimeMillis());
        // 칩 맡기기: 끝나면 쓴 만큼만 받고 돌려준다
        if (WishChips.applies(req) && p != null) {
            f.choice = choice;
            f.happyHour = dev.newyear.countdown.jjan.JjanHappyHour.honored();
            f.markup = WishModels.markup(cfg, choice.model());
            f.chipRate = WishChips.rate(choice, f.happyHour);
            f.chipHold = WishChips.hold(p, choice, f.happyHour);
            f.chipOwner = p.getUUID();
            f.chipName = p.getGameProfile().name();
            if (f.chipHold <= 0) {
                if (w != null && w.hasPausedWork()) eng.wishes().pause(w, "no chips held");
                release(req, f);
                if (req.kind() != TurnRequest.Kind.AUTONOMOUS) eng.ui().spiritLine(p, w == null ? null : w.id, "칩을 맡기지 못했구나. 칩을 가방에 넣고 다시 말해 보거라.", "sad");
                return;
            }
        }

        Tools.Ctx ctx = new Tools.Ctx(eng, req, turnId, w);
        long started = System.currentTimeMillis();
        try {
            eng.usage().queued = pool.getQueue().size() + 1;
            pool.execute(() -> runTurn(req, areq, ctx, f, started, mq));
        } catch (RejectedExecutionException e) {
            settleChips(f);
            release(req, f);
            if (p != null) {
                eng.ui().thinking(p, w == null ? null : w.id, false, "");
                if (!autonomous) eng.ui().spiritLine(p, w == null ? null : w.id, "소원을 비는 이들이 너무 많구나… 잠시 뒤에 다시 말해 주겠느냐.", "sad");
            }
        }
    }

    /** 한도·예산·킬 스위치 확인. 막아야 하면 플레이어에게 보여 줄 문장을 돌려준다. */
    public String gate(TurnRequest req, ServerPlayer p) {
        AiConfig cfg = AiConfig.get();
        if (!eng.aiEnabled()) return "지금은 눈이 그쳐 있구나. (AI 기능이 꺼져 있습니다)";
        if (!AiConfig.hasApiKey()) return "하늘과 이어지는 실이 끊어져 있구나… (관리자 설정 → 세션 키 또는 서버 OPENAI_API_KEY 설정이 필요합니다)";
        if (cfg.dailyBudgetUsd > 0 && eng.usage().costToday() >= cfg.dailyBudgetUsd) {
            return "오늘 내릴 눈은 모두 내렸구나. 내일 다시 빌어 보거라. (서버 일일 AI 예산 소진)";
        }
        if (req.player() != null && req.kind() == TurnRequest.Kind.PLAYER) {
            String u = req.player().toString();
            if (eng.usage().turnsToday(u) >= cfg.perPlayerDailyTurns) return "오늘은 충분히 이야기했단다. 내일 또 오거라. (하루 대화 한도)";
            Long last = lastRequest.get(req.player());
            if (last != null && System.currentTimeMillis() - last < cfg.perPlayerCooldownSeconds * 1000L) return "숨 좀 고르고 말하거라.";
        }
        return WishChips.refusal(req, p, choiceOf(req.player()));
    }

    /** 플레이어가 소원 창에서 고른 모델과 추론 강도 (서버 스레드). */
    private WishModels.Choice choiceOf(UUID player) {
        return WishModels.of(AiConfig.get(), player == null ? null : eng.state().players.get(player.toString()));
    }

    private static String safetyId(UUID player) {
        if (player == null) return null;
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(("wishai:" + player).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 16; i++) sb.append(String.format("%02x", d[i]));
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- 실행 (작업 스레드)

    private void runTurn(TurnRequest req, AgentRunner.Request areq, Tools.Ctx ctx, InFlight f, long started, ContextBuilder.MemoryQuery mq) {
        f.started = true;
        AgentRunner.Result result = null;
        ApiException error = null;
        String who = req.player() == null ? null : req.player().toString();
        var source = new dev.newyear.countdown.ai.usage.UsageLog.Source(who, req.wishId(), ctx.turnId, feature(req.kind()), areq.model(),
                areq.reasoningEffort(), areq.cache().forModel(areq.model()).mode().name().toLowerCase(java.util.Locale.ROOT));
        AtomicInteger calls = new AtomicInteger();
        eng.usage().inFlight++;
        try {
            if (f.cancel.isCancelled()) throw new ApiException(ApiException.Kind.CANCELLED, "cancelled before execution");
            AiConfig cfg = AiConfig.get();
            addSemanticRecall(areq, mq);
            result = runner.run(areq, (name, args) -> {
                        String out = runTool(req, ctx, f, name, args);
                        f.work.add(new AgentRunner.ToolTrace(name, args, out, 0));
                        return out;
                    }, f.cancel,
                    u -> {
                        calls.incrementAndGet();
                        f.spend(eng.usage().record(source, u, cfg.priceFor(areq.model())));
                    },
                    toolName -> onServerAsync(() -> {
                        if (f.cancel.isCancelled() || !turns.current(req, f)) return;
                        ServerPlayer p = ctx.player();
                        if (p != null && req.kind() != TurnRequest.Kind.AUTONOMOUS) eng.ui().thinking(p, ctx.wish == null ? null : ctx.wish.id, true, statusLabel(toolName));
                    }), () -> onServer(() -> f.cancel.isCancelled() || ctx.wish == null ? "" : eng.quests().preparationHint(ctx.wish.id)),
                    f::nearlySpent);
        } catch (ApiException e) {
            error = e;
        } catch (RuntimeException e) {
            NewYearCountdown.LOGGER.error("[WishAI] turn crashed", e);
            error = new ApiException(ApiException.Kind.SERVER, "internal: " + e.getClass().getSimpleName());
        } finally {
            eng.usage().inFlight--;
            eng.usage().queued = pool.getQueue().size();
        }
        long latency = System.currentTimeMillis() - started;
        eng.usage().recordTurn(source, calls.get(), result == null ? 0 : result.trace.size(), latency, error == null ? null : error.kind.name());
        AgentRunner.Result fr = result;
        ApiException fe = error;
        onServerAsync(() -> {
            try {
                finish(req, ctx, f, fr, fe);
            } finally {
                settleChips(f);
            }
        });
    }

    /** 도구 하나 (작업 스레드에서). 세계를 읽고 바꾸는 일은 서버 스레드로 넘긴다. */
    private String runTool(TurnRequest req, Tools.Ctx ctx, InFlight f, String name, String args) {
        if (name.equals("generate_texture")) return generateTexture(req, ctx, f, args);
        // 의미 검색: 질의 임베딩은 HTTP 라서 여기(작업 스레드)서 먼저 만들고, 검색 자체는 서버 스레드에서
        float[] qv = name.equals("search_memories") ? eng.embedQueryBlocking(Tools.queryArg(args)) : null;
        return onServer(() -> {
            if (f.cancel.isCancelled() || !turns.current(req, f)) return Tools.err("Turn cancelled; no action applied");
            ctx.queryVector = qv;
            return Tools.execute(ctx, name, args);
        });
    }

    /** 맡긴 칩 정산: 쓴 비용만큼 받고 나머지를 돌려준 뒤 채팅으로 알린다. 서버 스레드에서, 한 번만. */
    private void settleChips(InFlight f) {
        if (f.settled || f.chipHold <= 0 || f.chipOwner == null) return;
        f.settled = true;
        var s = WishChips.settle(eng.server(), f.chipOwner, f.chipName, f.chipHold, f.spent(), f.chipRate);
        ServerPlayer p = eng.player(f.chipOwner);
        if (p == null) return;
        eng.ui().sendChipInfo(p);
        String paid = dev.newyear.countdown.casino.CasinoChips.format(s.charged()), back = dev.newyear.countdown.casino.CasinoChips.format(s.refunded());
        var text = net.minecraft.network.chat.Component.translatable(
                f.paused ? "casino.newyearcountdown.wish.paid_limit" : "casino.newyearcountdown.wish.paid", paid, back);
        if (f.happyHour) text.append(net.minecraft.network.chat.Component.translatable("casino.newyearcountdown.wish.happy", Math.round(100 - WishChips.rate(true) * 100)));
        if (AiConfig.get().wishModelChoice) text.append(" · " + f.choice.label());
        p.sendSystemMessage(text.withStyle(net.minecraft.ChatFormatting.GOLD));
    }

    /**
     * 키워드 검색이 놓친, 뜻이 가까운 기억을 덧붙인다 (컨텍스트 메시지 바로 뒤의 developer 메시지로).
     * 임베딩을 쓸 수 없거나 더할 것이 없으면 아무것도 하지 않는다.
     */
    private void addSemanticRecall(AgentRunner.Request areq, ContextBuilder.MemoryQuery mq) {
        if (mq == null || mq.query.isBlank() || AiConfig.get().embeddingExtraMemories <= 0) return;
        float[] qv = eng.embedQueryBlocking(mq.query);
        if (qv == null) return;
        String extra = onServer(() -> {
            JsonArray arr = ContextBuilder.semanticMemories(eng, mq, qv, AiConfig.get().embeddingExtraMemories);
            return arr.isEmpty() ? "" : arr.toString();
        });
        if (extra == null || extra.isEmpty() || extra.startsWith("{\"error\"")) return;
        areq.input().add(1, AgentRunner.developerMessage("[semantic memory recall — memories whose MEANING is close to this wish even though "
                + "the words differ; same honesty rules apply; JSON]\n" + extra));
    }

    private static String statusLabel(String tool) {
        return switch (tool) {
            case "generate_texture" -> "아이템의 픽셀 외형을 만드는 중";
            case "search_memories", "get_wish_history" -> "눈 위의 발자국을 더듬는 중";
            case "validate_script", "activate_script", "update_script", "run_script" -> "눈꽃을 엮는 중";
            case "get_player_context", "inspect_entities", "inspect_region", "get_world_context", "get_active_content" -> "눈 덮인 세상을 살피는 중";
            case "create_quest", "propose_contract" -> "성에 낀 창에 계약을 적는 중";
            default -> "";
        };
    }

    /** HTTP and PNG conversion stay off the Minecraft server thread. Only prepare/publish touch world state. */
    private String generateTexture(TurnRequest req, Tools.Ctx ctx, InFlight flight, String args) {
        try {
            String prepared=onServer(() -> {
                if (flight.cancel.isCancelled() || !turns.current(req,flight)) return Tools.err("Turn cancelled");
                try { return TextureGeneration.prepare(ctx,args).toString(); }
                catch (IllegalArgumentException | Tools.ToolError e) { return Tools.err(e.getMessage()); }
            });
            JsonObject spec=com.google.gson.JsonParser.parseString(prepared).getAsJsonObject();
            if (spec.has("error") || spec.has("ready")) return prepared;
            double reserve=spec.get("reserve").getAsDouble();
            if (flight.leftUsd() < reserve) return Tools.err("The player's chip deposit for this turn cannot cover an image generation; reuse an existing texture or ask them to bring more chips next time");
            if (!eng.usage().reserveImage(reserve,spec.get("budget").getAsDouble())) return Tools.err("Daily budget has insufficient room for image generation");
            try {
                String model=spec.get("model").getAsString();
                JsonObject response=imageClient.generateImage(dev.newyear.countdown.ai.openai.TextureImages.request(model,
                        spec.get("quality").getAsString(),spec.get("description").getAsString(),spec.get("pixels").getAsInt(),safetyId(req.player())),flight.cancel);
                JsonObject usage=response.has("usage") && response.get("usage").isJsonObject()?response.getAsJsonObject("usage"):new JsonObject();
                long input=usage.has("input_tokens")?Math.max(0,usage.get("input_tokens").getAsLong()):0;
                long output=usage.has("output_tokens")?Math.max(0,usage.get("output_tokens").getAsLong()):0;
                ApiResponse.Usage tokens=new ApiResponse.Usage(input,0,output,0);
                boolean estimated=output==0;
                double imageCost=estimated?reserve:eng.usage().cost(tokens,AiConfig.get().priceFor(model));
                eng.usage().recordImage(new dev.newyear.countdown.ai.usage.UsageLog.Source(ctx.playerUuid(),req.wishId(),ctx.turnId,"image",model,null,null),tokens,imageCost,estimated);
                flight.spendExtra(imageCost);
                if (flight.cancel.isCancelled()) return Tools.err("Turn cancelled; image was not applied");
                if (!response.has("data") || !response.get("data").isJsonArray() || response.getAsJsonArray("data").isEmpty())
                    return Tools.err("Image API returned no image");
                JsonObject first=response.getAsJsonArray("data").get(0).getAsJsonObject();
                if (!first.has("b64_json")) return Tools.err("Image API returned no base64 PNG");
                var texture=dev.newyear.countdown.ai.openai.TextureImages.decode(first.get("b64_json").getAsString(),spec.get("id").getAsString(),spec.get("pixels").getAsInt());
                return onServer(() -> {
                    if (flight.cancel.isCancelled() || !turns.current(req,flight)) return Tools.err("Turn cancelled; image was not applied");
                    try { return TextureGeneration.publish(ctx,spec,texture).toString(); }
                    catch (Tools.ToolError e) { return Tools.err(e.getMessage()); }
                });
            } finally { eng.usage().releaseImage(reserve); }
        } catch (ApiException e) { return Tools.err("Image generation failed ("+e.kind+"): "+e.getMessage()); }
        catch (java.io.IOException e) { return Tools.err("Generated image could not become an item texture: "+e.getMessage()); }
        catch (RuntimeException e) { return Tools.err("Image generation failed: "+e.getClass().getSimpleName()); }
    }

    /** 작업 스레드에서 서버 스레드로 넘겨 실행하고 결과를 기다린다 (서버가 멈추면 시간 초과). */
    private String onServer(java.util.function.Supplier<String> task) {
        if (!eng.server().isRunning()) return Tools.err("Server is shutting down");
        java.util.concurrent.atomic.AtomicBoolean allowed = new java.util.concurrent.atomic.AtomicBoolean(true);
        CompletableFuture<String> fut = eng.server().submit(() -> allowed.get() ? task.get() : Tools.err("Tool expired before execution"));
        try {
            return fut.get(20, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Tools.err("interrupted");
        } catch (Exception e) {
            return Tools.err("Tool timed out or failed on the server thread: " + e.getClass().getSimpleName());
        } finally {
            allowed.set(false);
            fut.cancel(false);
        }
    }

    private void onServerAsync(Runnable r) {
        if (eng.server().isRunning()) eng.server().execute(() -> {
            if (WishEngine.get() == eng) r.run();
        });
    }

    // ---------------------------------------------------------------- 마무리 (서버 스레드)

    private void finish(TurnRequest req, Tools.Ctx ctx, InFlight f, AgentRunner.Result result, ApiException error) {
        if (!turns.current(req, f)) { drainNotifications(); return; }
        try {
            if (!f.cancel.isCancelled()) publishResult(req, ctx, f, result, error);
        } finally {
            release(req, f);
            drainNotifications();
        }
    }

    private void drainNotifications() {
        TurnRequest next;
        while ((next = turns.nextReady()) != null) {
            Wish queuedWish = next.wishId() == null ? null : eng.state().wishes.get(next.wishId());
            if (next.wishId() != null && (queuedWish == null || queuedWish.state.terminal())) continue;
            submit(next);
        }
    }

    private void release(TurnRequest req, InFlight f) {
        if (!turns.finish(req, f)) return;
        Wish w = req.wishId() == null ? null : eng.state().wishes.get(req.wishId());
        if (w != null) w.thinking = false;
        ServerPlayer p = req.player() == null ? null : eng.player(req.player());
        if (p != null) {
            eng.ui().thinking(p, w == null ? null : w.id, false, "");
            eng.ui().refreshInteractions(p);
        }
    }

    /** 이 대답이 도중에 끊기면 플레이어가 이어 갈 수 있는지: 플레이어가 시작한 일만 (능력이 부른 AI 는 능력이 알아서 한다). */
    private static boolean resumable(TurnRequest req, Wish w) {
        return w != null && !w.state.terminal() && fromPlayer(req);
    }

    private static boolean fromPlayer(TurnRequest req) {
        return req.kind() == TurnRequest.Kind.PLAYER || req.kind() == TurnRequest.Kind.UI;
    }

    private void publishResult(TurnRequest req, Tools.Ctx ctx, InFlight f, AgentRunner.Result result, ApiException error) {
        Wish w = ctx.wish;
        ServerPlayer p = ctx.player();
        boolean autonomous = req.kind() == TurnRequest.Kind.AUTONOMOUS;

        if (error != null) {
            NewYearCountdown.LOGGER.warn("[WishAI] turn failed ({}): {}", error.kind, error.getMessage());
            // 하던 일이 있으면 적어 두고 멈춘다: 그냥 두면 '진행 중' 이 되어 다음 말이 새 소원으로 넘어간다
            if (resumable(req, w) && error.kind != ApiException.Kind.CANCELLED && !f.work.isEmpty()) {
                w.pausedWork = PausedWork.add(w.pausedWork, f.work);
            }
            if (w != null && w.hasPausedWork()) eng.wishes().pause(w, "AI error: " + error.kind + " (work kept, player may continue)");
            if (w != null) w.failures++;
            if (p != null && !autonomous && error.kind != ApiException.Kind.CANCELLED) {
                eng.ui().spiritLine(p, w == null ? null : w.id, friendly(error), "sad");
            }
            if (w != null && (w.state == Wish.State.ANALYZING || w.state == Wish.State.CREATED)) {
                eng.wishes().transition(w, Wish.State.NEGOTIATING, "AI error: " + error.kind + " (player may retry)");
            }
            if (w != null && w.failures >= 4 && !w.state.terminal() && w.scriptIds.isEmpty() && !w.hasPausedWork()) {
                eng.wishes().transition(w, Wish.State.FAILED, "AI unavailable: " + error.kind);
            }
            return;
        }
        if (w != null) w.failures = 0;
        JsonObject j = result.json == null ? new JsonObject() : result.json;
        String say = str(j, "say");
        String mood = str(j, "mood");
        boolean expect = j.has("expect_reply") && j.get("expect_reply").isJsonPrimitive() && j.get("expect_reply").getAsBoolean();
        List<String> quick = new ArrayList<>();
        if (j.has("quick_replies") && j.get("quick_replies").isJsonArray()) {
            for (JsonElement e : j.getAsJsonArray("quick_replies")) if (e.isJsonPrimitive() && quick.size() < 4) quick.add(dev.newyear.countdown.ai.script.api.McUtil.clean(e.getAsString(), 40));
        }
        say = dev.newyear.countdown.ai.script.api.McUtil.clean(say, 800);
        if (w != null && eng.quests().hasPreparing(w.id)) {
            boolean approval = eng.state().scripts.values().stream().anyMatch(s -> w.id.equals(s.wishId)
                    && s.state == dev.newyear.countdown.ai.script.ScriptRecord.State.PENDING_APPROVAL);
            say = approval ? "과제를 준비했지만 겨울밤의 허락을 기다리고 있구나. 아직 과제는 시작되지 않았다."
                    : "과제가 제대로 움직이도록 준비를 마치지 못했구나. 아직 시작되지 않았으니, 이어서 준비해도 되겠느냐?";
            expect = !approval;
            quick = approval ? new ArrayList<>() : new ArrayList<>(List.of("계속 준비해줘", "취소할게"));
            if (w.state != Wish.State.AWAITING_APPROVAL) eng.wishes().transition(w, Wish.State.PREPARING, "quest tracker unfinished");
        }
        f.paused = result.limited && resumable(req, w) && eng.wishes().unfinished(w, expect);
        if (f.paused) {
            w.pausedWork = PausedWork.add(w.pausedWork, f.work);
            expect = true;
        } else if (w != null && fromPlayer(req)) {
            w.pausedWork = "";
        }
        // 능력이 부른 AI 가 사이에 끼어들어도 멈춰 둔 일은 플레이어가 이어 갈 때까지 남는다
        boolean paused = f.paused || w != null && w.hasPausedWork();
        if (paused) eng.wishes().pause(w, "limit reached (player may continue)");
        if (!say.isBlank()) {
            if (autonomous) {
                if (p != null) {
                    eng.ui().spiritLine(p, w == null ? null : w.id, say, mood, quick, expect);
                    eng.ui().notify(p, eng.spiritName(), say, "mystic", 8);
                }
            } else {
                eng.ui().spiritLine(p, w == null ? null : w.id, say, mood, quick, expect);
            }
        } else if (w != null && autonomous && w.conversation.isEmpty()) {
            // 자율 판단 결과 아무것도 하지 않음: 빈 기록은 지운다
            if (w.scriptIds.isEmpty() && w.questIds.isEmpty()) eng.state().wishes.remove(w.id);
        }

        // 상태 추론: AI 가 명시하지 않았을 때
        if (w != null && !paused && !w.state.terminal() && eng.state().wishes.containsKey(w.id)) {
            boolean activeWork = false;
            if(w.buildPlan!=null && w.buildPlan.unfinished()) activeWork=true;
            for (String qid : w.questIds) {
                Quest q = eng.state().quests.get(qid);
                if (q != null && q.state == Quest.State.ACTIVE) activeWork = true;
            }
            for (String sid : w.scriptIds) {
                var r = eng.state().scripts.get(sid);
                if (r != null && r.state.live() && !r.edits.isEmpty()) activeWork = true;
                // 지속 능력(lasting)은 소원이 이뤄진 결과물이므로 '진행 중인 일'로 보지 않는다
                if (r != null && !r.lasting && (r.state.live() || r.state == dev.newyear.countdown.ai.script.ScriptRecord.State.PENDING_APPROVAL) && !r.keepEntitiesDefault) activeWork = true;
            }
            String wid = w.id;
            // AI 가 직접 띄운 UI(답이 다음 턴으로 오는 것)만 '대화 대기'로 본다. 스크립트가 띄운 UI 는 진행 중인 일이다.
            boolean waitingUi = eng.ui().pending().values().stream().anyMatch(x -> wid.equals(x.wishId) && (x.responder == null || x.responder.scriptId() == null));
            if (eng.ui().pending().values().stream().anyMatch(x -> wid.equals(x.wishId) && x.responder != null && x.responder.scriptId() != null)) activeWork = true;
            if (expect || waitingUi) {
                if (w.state == Wish.State.ANALYZING || w.state == Wish.State.CREATED) eng.wishes().transition(w, Wish.State.NEGOTIATING, "awaiting player reply");
            } else if (activeWork) {
                if (w.state != Wish.State.ACTIVE && w.state != Wish.State.AWAITING_APPROVAL && w.state != Wish.State.AWAITING_ACCEPTANCE) {
                    eng.wishes().transition(w, Wish.State.ACTIVE, "work in progress");
                }
            } else if (w.state != Wish.State.AWAITING_ACCEPTANCE && w.state != Wish.State.AWAITING_APPROVAL) {
                w.summary = w.summary == null || w.summary.isEmpty() ? say : w.summary;
                eng.wishes().transition(w, Wish.State.COMPLETED, say.isEmpty() ? "conversation ended" : say);
            }
        }

        if (result.trace.size() > 0) {
            NewYearCountdown.LOGGER.info("[WishAI] turn {} done: {} api calls, {} tool calls, usage in={} cached={} out={} written={}", ctx.turnId,
                    result.apiCalls, result.trace.size(), result.usage.input(), result.usage.cachedInput(), result.usage.output(), result.usage.cacheWrites());
        }
    }

    /** 비용을 나눠 보는 이름. */
    private static String feature(TurnRequest.Kind kind) {
        return switch (kind) {
            case PLAYER -> "chat";
            case UI -> "ui";
            case SCRIPT -> "script";
            case AUTONOMOUS -> "autonomous";
        };
    }

    private static String str(JsonObject j, String k) {
        JsonElement e = j.get(k);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : "";
    }

    private static String friendly(ApiException e) {
        return switch (e.kind) {
            case NO_API_KEY -> "하늘과 이어지는 실이 끊어져 있구나… (서버에 OPENAI_API_KEY 가 설정되지 않았습니다)";
            case AUTH -> "겨울 문이 꽁꽁 얼어붙어 있구나. (AI 인증에 실패했습니다 — 관리자에게 알려 주세요)";
            case RATE_LIMIT -> "하늘이 소원들로 붐비는구나. 잠시 뒤 다시 말해 주겠느냐.";
            case QUOTA, BUDGET -> "오늘 내릴 눈은 모두 내렸구나. 다음에 다시 빌어 보거라.";
            case TIMEOUT -> "생각이 너무 깊어져 길을 잃었구나… 한 번만 더 말해 주겠느냐.";
            case NETWORK, SERVER -> "눈보라에 길이 잠시 막혔구나. 조금 뒤에 다시 빌어 보거라.";
            case BAD_REQUEST, INVALID_OUTPUT -> "말이 엉켜 버렸구나. 다르게 다시 말해 주겠느냐.";
            case DISABLED -> "지금은 눈이 그쳐 있구나.";
            case CANCELLED -> "";
        };
    }

    // ---------------------------------------------------------------- 요약 (도구 없는 가벼운 호출)

    /** 기억 요약. 작업 스레드에서 돌고 결과는 콜백(서버 스레드)으로. */
    public void summarize(String text, java.util.function.Consumer<String> onDone) {
        if (!eng.aiEnabled() || !AiConfig.hasApiKey()) return;
        AiConfig cfg = AiConfig.get();
        if (cfg.dailyBudgetUsd > 0 && eng.usage().costToday() >= cfg.dailyBudgetUsd * 0.9) return;
        List<JsonObject> input = new ArrayList<>();
        input.add(AgentRunner.userMessage("Summarize these memories of a Minecraft player's history with the wish spirit into 2-4 short Korean sentences. "
                + "Keep names, places, promises and unresolved stories. Memories:\n" + text));
        String model = cfg.summaryModel == null || cfg.summaryModel.isBlank() ? cfg.model : cfg.summaryModel;
        AgentRunner.Request areq = new AgentRunner.Request(model, "low", "You compress game memories faithfully. Never invent facts.", input,
                new JsonArray(), Prompts.summarySchema(), "memory_summary", 1, 0, 800, cfg.storeResponses, Prompts.VERSION + "-sum", null, PromptCache.ONE_SHOT);
        var source = new dev.newyear.countdown.ai.usage.UsageLog.Source(null, null, null, "summary", model, "low", null);
        try {
            pool.execute(() -> {
                try {
                    AgentRunner.Result r = runner.run(areq, (a, b) -> "{}", null,
                            u -> eng.usage().record(source, u, cfg.priceFor(model)), null);
                    String s = r.json != null && r.json.has("summary") ? r.json.get("summary").getAsString() : r.text;
                    if (s != null && !s.isBlank()) onServerAsync(() -> onDone.accept(s));
                } catch (ApiException e) {
                    NewYearCountdown.LOGGER.info("[WishAI] memory summary skipped: {}", e.getMessage());
                }
            });
        } catch (RejectedExecutionException ignored) {
            // 바쁘면 다음 기회에
        }
    }

    public ApiResponse.Usage zero() {
        return ApiResponse.Usage.ZERO;
    }
}
