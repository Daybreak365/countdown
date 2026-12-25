package dev.newyear.countdown.ai;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.newyear.countdown.ai.usage.UsageTracker;

import java.util.List;

/**
 * 플레이어가 소원 창에서 고르는 AI 모델과 추론 강도.
 * 칩 값은 실제 비용({@link AiConfig#priceFor})을 따르고, 가장 비싼 Astra 는 {@link AiConfig#astraChipMultiplier} 배를 더 받는다.
 * 고르지 않은 플레이어는 관리자 설정의 대화 모델을 쓴다. 자율 이벤트와 기억 요약에는 이 선택을 쓰지 않는다.
 */
public final class WishModels {
    private WishModels() {}

    public record Option(String id, String name, String note) {}

    public static final String TERRA = "gpt-6.1-terra", SOL = "gpt-6.2-sol", ASTRA = "gpt-6.3-astra";
    /** 싼 것부터. */
    public static final List<Option> MODELS = List.of(
            new Option(TERRA, "6.1 Terra", "가장 싸요"),
            new Option(SOL, "6.2 Sol", "대부분의 소원에 알맞아요"),
            new Option(ASTRA, "6.3 Astra", "아주 비싸요"));
    public static final List<Option> EFFORTS = List.of(
            new Option("low", "낮음", ""),
            new Option("medium", "보통", ""),
            new Option("xhigh", "매우 높음", ""));

    public record Choice(String model, String effort) {
        /** 사용량을 나눠 적는 이름. */
        public String key() {
            return model + "|" + effort;
        }

        public String label() {
            return name(MODELS, model) + " " + name(EFFORTS, effort);
        }
    }

    private static String name(List<Option> options, String id) {
        for (Option o : options) if (o.id.equals(id)) return o.name;
        return id;
    }

    private static boolean has(List<Option> options, String id) {
        return options.stream().anyMatch(o -> o.id.equals(id));
    }

    /** "모델/강도". 목록에 없는 값이면 null (클라이언트가 보낸 이름을 그대로 믿지 않는다). */
    public static Choice parse(String s) {
        String[] p = s == null ? new String[0] : s.split("/", -1);
        return p.length == 2 && has(MODELS, p[0]) && has(EFFORTS, p[1]) ? new Choice(p[0], p[1]) : null;
    }

    /** 이 플레이어의 다음 대답에 쓸 모델과 강도. */
    public static Choice of(AiConfig cfg, AiState.PlayerProfile profile) {
        if (!cfg.wishModelChoice) return new Choice(cfg.model, cfg.reasoningEffort);
        Choice c = profile == null ? null : parse(profile.wishModel + "/" + profile.wishEffort);
        if (c != null) return c;
        return new Choice(has(MODELS, cfg.model) ? cfg.model : SOL, has(EFFORTS, cfg.reasoningEffort) ? cfg.reasoningEffort : "low");
    }

    // ---------------------------------------------------------------- 값

    /** 실제 비용에 더 곱하는 칩 배수: Astra 만 1보다 크다. */
    public static double markup(AiConfig cfg, String model) {
        return model != null && model.startsWith(ASTRA) ? cfg.astraChipMultiplier : 1;
    }

    /**
     * 기록이 모이기 전의 예상 비용 (대답 하나). 토큰은 {캐시에서 읽음, 새로 읽음, 출력}.
     * 2026-12-25 서버 기록에 맞췄다: Astra 낮음 $0.120, Sol 보통 $0.087, Sol 매우 높음 $0.172. 깊이 생각할수록 요청 횟수도 늘어 입력이 함께 커진다.
     * 기록이 없던 조합(Terra 전부, Sol 낮음, Astra 보통·매우 높음)은 어림이다.
     */
    static double estimateUsd(AiConfig cfg, Choice c) {
        double[] p = cfg.priceFor(c.model);
        long[] t = switch (c.effort) {
            case "medium" -> new long[]{155_000, 16_000, 3_100};
            case "high" -> new long[]{200_000, 22_000, 5_000};
            case "xhigh" -> new long[]{260_000, 28_000, 7_450};
            case "max" -> new long[]{300_000, 34_000, 12_000};
            default -> c.model.startsWith(ASTRA) ? new long[]{60_000, 6_500, 700} : new long[]{100_000, 10_000, 1_200};
        };
        return (t[0] * p[1] + t[1] * 1.25 * p[0] + t[2] * p[2]) / 1_000_000;
    }

    /** 대답 하나에 보통 드는 비용: 이 조합의 오늘 평균, 없으면 누적 평균, 그것도 적으면 예상값. */
    static double typicalUsd(AiConfig cfg, UsageTracker usage, Choice c) {
        double measured = usage == null ? -1 : usage.averageOf(c.key());
        return measured > 0 ? measured : estimateUsd(cfg, c);
    }

    // ---------------------------------------------------------------- 요청 한도

    /** 추론 토큰도 출력 한도에 들어간다. 매우 높음은 생각하다 답이 잘리지 않게 넉넉히 둔다. */
    public static int maxOutputTokens(AiConfig cfg, String effort) {
        return "xhigh".equals(effort) || "max".equals(effort) ? Math.max(cfg.maxOutputTokens, 32_000) : cfg.maxOutputTokens;
    }

    /** 요청 하나를 적어도 이만큼은 기다린다 (초). 짧게 끊고 다시 보내면 같은 생각에 값을 두 번 낸다. */
    public static int minTimeoutSeconds(String effort) {
        return switch (effort == null ? "" : effort) {
            case "medium", "high" -> 180;
            case "xhigh", "max" -> 600;
            default -> 0;
        };
    }

    // ---------------------------------------------------------------- 화면

    /** 소원 창의 고르기 표. prices 는 모델마다 강도 순서로 [보통 드는 칩, 최소, 맡기는 최대]. */
    public static JsonObject toJson(AiConfig cfg, UsageTracker usage, Choice now, boolean happyHour) {
        JsonObject o = new JsonObject();
        o.addProperty("on", cfg.wishModelChoice);
        if (!cfg.wishModelChoice) return o;
        o.addProperty("model", now.model);
        o.addProperty("effort", now.effort);
        o.add("models", options(MODELS));
        o.add("efforts", options(EFFORTS));
        JsonArray prices = new JsonArray();
        for (Option m : MODELS) for (Option e : EFFORTS) {
            Choice c = new Choice(m.id, e.id);
            JsonArray p = new JsonArray();
            p.add(WishChips.typical(usage, c, happyHour));
            p.add(WishChips.minimum(c, happyHour));
            p.add(WishChips.maxHold(c, happyHour));
            prices.add(p);
        }
        o.add("prices", prices);
        return o;
    }

    private static JsonArray options(List<Option> list) {
        JsonArray a = new JsonArray();
        for (Option x : list) {
            JsonObject o = new JsonObject();
            o.addProperty("id", x.id);
            o.addProperty("name", x.name);
            o.addProperty("note", x.note);
            a.add(o);
        }
        return a;
    }
}
