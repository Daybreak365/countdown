package dev.newyear.countdown.ai.agent;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.newyear.countdown.ai.openai.ApiException;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 요청의 고정된 앞부분(도구 정의 + 응답 스키마 + 공통 지침)을 모든 플레이어가 함께 쓰는 프롬프트 캐시에 올리는 방법.
 *
 * <p>GPT-6.2 부터 최상위 instructions 는 input 뒤에 붙어 캐시되지 않고 요청마다 정가로 청구된다. 그래서 공통 지침을 input 의 첫
 * developer 메시지로 보내고 그 끝에 명시적 캐시 지점을 둔다. 그 뒤의 상황·대화·도구 결과는 기본(implicit) 캐시가 맡는다.
 * 이 메시지에는 서버 설정에서만 나온 글이 들어간다 — 플레이어의 말이나 기억을 넣지 말 것.
 */
public record PromptCache(Mode mode, String ttl) {
    public enum Mode {
        /** 예전 방식: 최상위 instructions, 캐시 지점 없음. */
        LEGACY,
        /** 공통 지침을 첫 developer 메시지로 보내고 캐시 지점을 둔다. */
        SHARED,
        /** 한 번만 보내는 요청 (기억 요약): 다시 읽히지 않을 캐시를 쓰는 값(1.25배)을 내지 않는다. */
        ONE_SHOT
    }

    public static final PromptCache LEGACY = new PromptCache(Mode.LEGACY, "30m");
    public static final PromptCache ONE_SHOT = new PromptCache(Mode.ONE_SHOT, "30m");

    private static final Pattern GPT = Pattern.compile("gpt-(\\d+)(?:\\.(\\d+))?(?:-.*)?");
    /** API 가 캐시 지점을 거절한 모델. 서버를 다시 켤 때까지 그 모델에는 예전 방식으로 보낸다. */
    private static volatile String rejectedModel;

    /** 관리자 설정 → 방식. */
    public static PromptCache configured(String mode, String ttl) {
        return "legacy".equals(mode) ? LEGACY : new PromptCache(Mode.SHARED, "12h".equals(ttl) ? "12h" : "30m");
    }

    /** 이 모델에 실제로 쓸 방식: prompt_cache_options 와 캐시 지점은 GPT-5.6 부터 있다. */
    public PromptCache forModel(String model) {
        return mode == Mode.LEGACY || !supported(model) || model.equals(rejectedModel) ? LEGACY : this;
    }

    public static boolean supported(String model) {
        Matcher m = GPT.matcher(model == null ? "" : model);
        if (!m.matches()) return false;
        int major = Integer.parseInt(m.group(1)), minor = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        return major > 5 || (major == 5 && minor >= 6);
    }

    /** 공통 지침 메시지. 끝에 캐시 지점이 있어, 앞의 도구 정의·스키마까지 함께 캐시된다. */
    JsonObject sharedMessage(String instructions) {
        JsonObject point = new JsonObject();
        point.addProperty("mode", "explicit");
        if (!"30m".equals(ttl)) point.addProperty("ttl", ttl);   // 30m 은 요청의 기본값
        JsonObject text = new JsonObject();
        text.addProperty("type", "input_text");
        text.addProperty("text", instructions);
        text.add("prompt_cache_breakpoint", point);
        JsonArray content = new JsonArray();
        content.add(text);
        JsonObject m = new JsonObject();
        m.addProperty("role", "developer");
        m.add("content", content);
        return m;
    }

    /** 요청이 캐시 항목 때문에 거절됐으면 true (예전 방식으로 다시 보내면 된다). 거절된 요청은 청구되지 않는다. */
    static boolean rejected(ApiException e, String model) {
        if (e.kind != ApiException.Kind.BAD_REQUEST || e.getMessage() == null || !e.getMessage().contains("prompt_cache")) return false;
        rejectedModel = model;
        return true;
    }

    static void forgetRejections() {
        rejectedModel = null;
    }
}
