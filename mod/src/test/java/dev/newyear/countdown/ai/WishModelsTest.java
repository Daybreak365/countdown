package dev.newyear.countdown.ai;

import com.google.gson.JsonObject;
import dev.newyear.countdown.ai.WishModels.Choice;
import dev.newyear.countdown.ai.openai.ApiResponse;
import dev.newyear.countdown.ai.usage.UsageLog;
import dev.newyear.countdown.ai.usage.UsageTracker;
import org.junit.jupiter.api.Test;

import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

class WishModelsTest {
    private static AiState.PlayerProfile picked(String model, String effort) {
        AiState.PlayerProfile p = new AiState.PlayerProfile();
        p.wishModel = model;
        p.wishEffort = effort;
        return p;
    }

    @Test
    void onlyListedChoicesAreAccepted() {
        for (WishModels.Option m : WishModels.MODELS) for (WishModels.Option e : WishModels.EFFORTS)
            assertEquals(new Choice(m.id(), e.id()), WishModels.parse(m.id() + "/" + e.id()));
        for (String bad : new String[]{null, "", "/", "gpt-6.2-sol", "gpt-6.2-sol/max", "gpt-6.2-sol/low/x", "gpt-6-astra/low", "null/null", " gpt-6.2-sol/low"})
            assertNull(WishModels.parse(bad), String.valueOf(bad));
    }

    @Test
    void playerChoiceThenServerDefault() {
        AiConfig cfg = new AiConfig();
        cfg.reasoningEffort = "low";
        assertEquals(new Choice(WishModels.SOL, "low"), WishModels.of(cfg, null));
        assertEquals(new Choice(WishModels.SOL, "low"), WishModels.of(cfg, new AiState.PlayerProfile()));
        assertEquals(new Choice(WishModels.ASTRA, "xhigh"), WishModels.of(cfg, picked(WishModels.ASTRA, "xhigh")));
        assertEquals(new Choice(WishModels.SOL, "low"), WishModels.of(cfg, picked("gpt-9", "low")));
        cfg.model = "gpt-6.1-sol";
        cfg.reasoningEffort = "high";
        assertEquals(new Choice(WishModels.SOL, "low"), WishModels.of(cfg, null), "목록에 없는 기본값은 화면에 보일 수 없다");
        cfg.wishModelChoice = false;
        assertEquals(new Choice("gpt-6.1-sol", "high"), WishModels.of(cfg, picked(WishModels.ASTRA, "xhigh")));
    }

    @Test
    void dearerModelsAndEffortsCostMoreChips() {
        long[][] typical = new long[3][3];
        StringBuilder table = new StringBuilder();
        for (int m = 0; m < 3; m++) for (int e = 0; e < 3; e++) {
            Choice c = new Choice(WishModels.MODELS.get(m).id(), WishModels.EFFORTS.get(e).id());
            long t = typical[m][e] = WishChips.typical(null, c, false), min = WishChips.minimum(c, false), hold = WishChips.maxHold(c, false);
            table.append(c.label()).append(": typical ").append(t).append(", min ").append(min).append(", hold ").append(hold).append('\n');
            assertTrue(min >= t && min >= AiConfig.get().wishChipMinimum, c.label());
            assertTrue(hold >= 6 * t && hold >= AiConfig.get().wishChipHold && min <= hold, c.label());
            if (e > 0) assertTrue(t > typical[m][e - 1], c.label());
            if (m > 0) assertTrue(t > typical[m - 1][e], c.label());
        }
        System.out.print(table);
        // Astra 는 실제 비용(Sol 의 4배)에 배수 2 를 더 곱한다
        for (int e = 1; e < 3; e++) assertEquals(8.0, (double) typical[2][e] / typical[1][e], 0.15);
        // 2026-12-25 서버 기록과 5% 안에서 맞는다
        assertEquals(174, typical[1][1], 9);
        assertEquals(344, typical[1][2], 17);
        assertEquals(480, typical[2][0], 24);
    }

    @Test
    void astraPaysItsMultiplierOnRealCost() {
        assertEquals(200, WishChips.chips(0.1, WishChips.rate(new Choice(WishModels.SOL, "low"), false)));
        assertEquals(400, WishChips.chips(0.1, WishChips.rate(new Choice(WishModels.ASTRA, "low"), false)));
        assertEquals(280, WishChips.chips(0.1, WishChips.rate(new Choice(WishModels.ASTRA, "low"), true)));
    }

    @Test
    void longThinkingGetsRoomAndTime() {
        AiConfig cfg = new AiConfig();
        assertEquals(16_000, WishModels.maxOutputTokens(cfg, "low"));
        assertEquals(32_000, WishModels.maxOutputTokens(cfg, "xhigh"));
        cfg.maxOutputTokens = 64_000;
        assertEquals(64_000, WishModels.maxOutputTokens(cfg, "xhigh"));
        assertEquals(0, WishModels.minTimeoutSeconds("low"));
        assertTrue(WishModels.minTimeoutSeconds("xhigh") > WishModels.minTimeoutSeconds("medium"));
    }

    @Test
    void realAverageReplacesTheEstimate() {
        AiConfig cfg = AiConfig.get();
        UsageTracker usage = new UsageTracker(ZoneId.of("Asia/Seoul"));
        Choice c = new Choice(WishModels.SOL, "medium");
        long guess = WishChips.typical(usage, c, false);
        for (int i = 0; i < 5; i++) {
            assertEquals(guess, WishChips.typical(usage, c, false), "기록이 모자라면 예상값");
            UsageLog.Source s = new UsageLog.Source("p", "w", "t" + i, "chat", c.model(), c.effort(), "shared");
            usage.record(s, new ApiResponse.Usage(0, 0, 10_000, 0), cfg.priceFor(c.model()));   // $0.1
            usage.recordTurn(s, 1, 0, 10, null);
            // 자율 이벤트와 요청을 못 보낸 대답은 섞이지 않는다
            UsageLog.Source other = new UsageLog.Source(null, null, null, "autonomous", c.model(), c.effort(), "shared");
            usage.record(other, new ApiResponse.Usage(0, 0, 1_000_000, 0), cfg.priceFor(c.model()));
            usage.recordTurn(other, 1, 0, 10, null);
            usage.recordTurn(s, 0, 0, 10, "CANCELLED");
        }
        assertEquals(200, WishChips.typical(usage, c, false));
        assertEquals(140, WishChips.typical(usage, c, true));
        UsageTracker loaded = new UsageTracker(ZoneId.of("Asia/Seoul"));
        UsageTracker.Snapshot snap = usage.snapshot();
        loaded.load(snap.today, snap.lifetime, snap.history);
        assertEquals(200, WishChips.typical(loaded, c, false));
    }

    @Test
    void screenTableMatchesTheServerPrices() {
        AiConfig cfg = AiConfig.get();
        Choice now = new Choice(WishModels.TERRA, "medium");
        JsonObject o = WishModels.toJson(cfg, null, now, false);
        assertTrue(o.get("on").getAsBoolean());
        assertEquals(WishModels.TERRA, o.get("model").getAsString());
        assertEquals("medium", o.get("effort").getAsString());
        assertEquals(9, o.getAsJsonArray("prices").size());
        var cell = o.getAsJsonArray("prices").get(1).getAsJsonArray();
        assertEquals(WishChips.typical(null, now, false), cell.get(0).getAsLong());
        assertEquals(WishChips.minimum(now, false), cell.get(1).getAsLong());
        assertEquals(WishChips.maxHold(now, false), cell.get(2).getAsLong());
    }
}
