package dev.newyear.countdown.ai.usage;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.newyear.countdown.ai.openai.ApiResponse;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

/** 캐시 순절감, 기능·소원별 집계, 지난 날 기록, 요청별 기록. */
class UsageDetailTest {
    private static final double[] ASTRA = {8, .4, 40};
    private static final ZoneId UTC = ZoneId.of("UTC");
    @TempDir Path dir;

    private static UsageLog.Source chat(String player, String wish) {
        return new UsageLog.Source(player, wish, "t-1", "chat", "gpt-6.3-astra", "low", "shared");
    }

    @Test void savingsCompareWithNoCacheAndCanBeNegative() {
        UsageTracker t = new UsageTracker(UTC);
        t.record(chat("a", "w1"), new ApiResponse.Usage(10000, 0, 100, 0, 10000, 0), ASTRA);   // 쓰기만: 손해
        UsageTracker.Day d = t.snapshot().today;
        assertEquals(.084, d.uncachedCostUsd, 1e-9);
        assertEquals(-.02, d.savedUsd(), 1e-9);
        assertTrue(d.savedRate() < 0);
        t.record(chat("a", "w1"), new ApiResponse.Usage(11000, 10000, 100, 0, 1000, 0), ASTRA);
        d = t.snapshot().today;
        assertEquals(.104 + .018, d.costUsd, 1e-9);
        assertEquals(.084 + .092 - .122, d.savedUsd(), 1e-9);
        assertEquals(10000 / 21000.0, d.cacheHitRate(), 1e-9);
        assertEquals(11000, d.cacheWrite30mTokens);
    }

    @Test void averagesAndFeaturesAddUp() {
        UsageTracker t = new UsageTracker(UTC);
        ApiResponse.Usage u = new ApiResponse.Usage(1000, 0, 0, 0);
        t.record(chat("a", "w1"), u, ASTRA);
        t.record(chat("a", "w1"), u, ASTRA);
        t.record(chat("b", "w2"), u, ASTRA);
        t.record(new UsageLog.Source(null, null, null, "summary", "gpt-6.3-astra", "low", null), u, ASTRA);
        t.recordEmbedding(100, .000002, "text-embedding-3-small");
        UsageTracker.Day d = t.snapshot().today;
        assertEquals(2, d.wishes);
        assertEquals(.012, d.perWish(), 1e-9);
        assertEquals(.012, d.perPlayer(), 1e-9);
        assertEquals(.024, d.costByFeature.get("chat"), 1e-9);
        assertEquals(d.costUsd, d.costByFeature.values().stream().mapToDouble(x -> x).sum(), 1e-9);
        assertEquals(d.costUsd, d.costByHour.values().stream().mapToDouble(x -> x).sum(), 1e-9);
    }

    @Test void oldFilesLoadAndPastDaysMoveToHistory() {
        Gson gson = new Gson();
        UsageTracker.Day old = gson.fromJson("{\"date\":\"2026-12-24\",\"requests\":5,\"turns\":2,\"inputTokens\":100,\"cachedTokens\":40,\"costUsd\":1.5}", UsageTracker.Day.class);
        UsageTracker.Day life = gson.fromJson("{\"date\":\"lifetime\",\"requests\":50,\"costUsd\":9.5}", UsageTracker.Day.class);
        UsageTracker t = new UsageTracker(UTC);
        t.load(old, life, null);
        UsageTracker.Snapshot s = t.snapshot();
        assertEquals(LocalDate.now(UTC).toString(), s.today.date);
        assertEquals(0, s.today.costUsd);
        assertEquals(9.5, s.lifetime.costUsd);
        assertEquals(1, s.history.size());
        assertEquals(1.5, s.history.getFirst().costUsd);
        UsageTracker again = new UsageTracker(UTC);
        again.load(s.today, s.lifetime, s.history);
        assertEquals(1, again.snapshot().history.size(), "다시 켜도 같은 날이 두 번 들어가지 않는다");
    }

    @Test void requestLogHoldsNumbersOnly() throws Exception {
        UsageTracker t = new UsageTracker(UTC);
        t.setLog(new UsageLog(dir.resolve("usage-log"), UTC));
        t.record(chat("a", "w1"), new ApiResponse.Usage(1000, 200, 30, 4, 500, 0), ASTRA);
        t.recordTurn(chat("a", "w1"), 1, 0, 1234, null);
        List<String> lines;
        try (var files = Files.list(dir.resolve("usage-log"))) { lines = Files.readAllLines(files.findFirst().orElseThrow()); }
        assertEquals(2, lines.size());
        JsonObject r = JsonParser.parseString(lines.getFirst()).getAsJsonObject();
        assertEquals(java.util.Set.of("k", "t", "turn", "wish", "player", "feature", "model", "effort", "layout", "in", "cached", "w30", "w12", "out", "reason", "usd", "nocache"), r.keySet());
        assertEquals(500, r.get("w30").getAsLong());
        assertTrue(lines.getFirst().length() < 300);
    }

    @Test void workersCanRecordWhileTheServerSaves() throws Exception {
        UsageTracker t = new UsageTracker(UTC);
        t.setLog(new UsageLog(dir.resolve("log"), UTC));
        Gson gson = new Gson();
        try (var pool = Executors.newFixedThreadPool(4)) {
            var jobs = new java.util.ArrayList<java.util.concurrent.Future<?>>();
            for (int w = 0; w < 4; w++) {
                int id = w;
                jobs.add(pool.submit(() -> { for (int i = 0; i < 250; i++) t.record(chat("p" + id + i, "w" + id + i), new ApiResponse.Usage(10, 0, 1, 0), ASTRA); }));
            }
            for (int i = 0; i < 200; i++) gson.toJson(t.snapshot().today);
            for (var j : jobs) j.get();
        }
        assertEquals(1000, t.snapshot().today.requests);
        assertEquals(1000, t.snapshot().today.wishes);
    }
}
