package dev.newyear.countdown.ai.usage;

import dev.newyear.countdown.ai.openai.ApiResponse;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * 토큰·비용·오류율·지연 시간 집계. AI 작업 스레드와 서버 스레드 양쪽에서 부르므로 synchronized.
 * 일일 합계는 저장되어 서버를 다시 켜도 하루 예산이 이어진다.
 */
public final class UsageTracker {
    public static final class Day {
        public String date;
        public long requests;
        public long turns;
        public long errors;
        public long inputTokens;
        public long cachedTokens;
        public long outputTokens;
        public long reasoningTokens;
        public double costUsd;
        public long totalLatencyMs;
        public Map<String, Long> turnsByPlayer = new HashMap<>();
        public Map<String, Double> costByPlayer = new HashMap<>();
        public Map<String, Long> errorsByKind = new HashMap<>();
        /** 응답에 실린 실제 모델 이름별 비용·토큰 (가격표가 모델마다 다르므로). */
        public Map<String, Double> costByModel = new HashMap<>();
        public Map<String, Long> tokensByModel = new HashMap<>();
        public long embeddingRequests;
        public long embeddingTokens;
        public long imageRequests;
        public long estimatedImageRequests;
        public double imageCostUsd;
    }

    public static final class Snapshot {
        public Day today;
        public Day lifetime;
        public int inFlight;
        public int queued;
        public double avgLatencyMs;
        public double errorRate;
    }

    private Day today = new Day();
    private Day lifetime = new Day();
    private final Deque<long[]> recentLatency = new ArrayDeque<>();
    private final ZoneId zone;
    private double imageReservations;
    public volatile int inFlight;
    public volatile int queued;

    public UsageTracker(ZoneId zone) {
        this.zone = zone;
        today.date = LocalDate.now(zone).toString();
        lifetime.date = "lifetime";
    }

    private void rollover() {
        String d = LocalDate.now(zone).toString();
        if (!d.equals(today.date)) {
            today = new Day();
            today.date = d;
        }
    }

    public synchronized void load(Day savedToday, Day savedLifetime) {
        if (savedLifetime != null) lifetime = fix(savedLifetime);
        if (savedToday != null) today = fix(savedToday);
        rollover();
    }

    private static Day fix(Day d) {
        if (d.turnsByPlayer == null) d.turnsByPlayer = new HashMap<>();
        if (d.costByPlayer == null) d.costByPlayer = new HashMap<>();
        if (d.errorsByKind == null) d.errorsByKind = new HashMap<>();
        if (d.costByModel == null) d.costByModel = new HashMap<>();
        if (d.tokensByModel == null) d.tokensByModel = new HashMap<>();
        return d;
    }

    /** 한 요청의 입력이 이보다 많으면 그 요청 전체에 긴 문맥 요금(입력·캐시 2배, 출력 1.5배)이 붙는다. */
    public static final long LONG_CONTEXT_TOKENS = 272_000;

    /**
     * OpenAI 표준 요금으로 한 요청의 비용. 입력 토큰은 일반 입력 · 캐시 읽기 · 캐시 쓰기 중 하나로만 청구되고,
     * 캐시 쓰기는 일반 입력 단가의 1.25배(30분) 또는 2.5배(12시간)다.
     */
    public synchronized double cost(ApiResponse.Usage u, double inPrice, double cachedPrice, double outPrice) {
        long plain = Math.max(0, u.input() - u.cachedInput() - u.cacheWrites());
        boolean longContext = u.input() > LONG_CONTEXT_TOKENS;
        double inScale = longContext ? 2.0 : 1.0, outScale = longContext ? 1.5 : 1.0;
        double input = plain * inPrice + u.cachedInput() * cachedPrice + (u.cacheWrite30m() * 1.25 + u.cacheWrite12h() * 2.5) * inPrice;
        return (input * inScale + u.output() * outPrice * outScale) / 1_000_000.0;
    }

    /** [입력, 캐시 입력, 출력] 단가로 계산. */
    public double cost(ApiResponse.Usage u, double[] price) {
        return cost(u, price[0], price[1], price[2]);
    }

    public synchronized void recordRequest(String player, ApiResponse.Usage u, double costUsd) {
        recordRequest(player, u, costUsd, null);
    }

    public synchronized void recordRequest(String player, ApiResponse.Usage u, double costUsd, String model) {
        rollover();
        for (Day d : new Day[]{today, lifetime}) {
            if (model != null && !model.isEmpty()) {
                d.costByModel.merge(model, costUsd, Double::sum);
                d.tokensByModel.merge(model, u.input() + u.output(), Long::sum);
            }
            d.requests++;
            d.inputTokens += u.input();
            d.cachedTokens += u.cachedInput();
            d.outputTokens += u.output();
            d.reasoningTokens += u.reasoning();
            d.costUsd += costUsd;
            if (player != null) d.costByPlayer.merge(player, costUsd, Double::sum);
        }
    }

    public synchronized void recordTurn(String player, long latencyMs, boolean error, String errorKind) {
        rollover();
        for (Day d : new Day[]{today, lifetime}) {
            d.turns++;
            d.totalLatencyMs += latencyMs;
            if (player != null) d.turnsByPlayer.merge(player, 1L, Long::sum);
            if (error) {
                d.errors++;
                d.errorsByKind.merge(errorKind == null ? "unknown" : errorKind, 1L, Long::sum);
            }
        }
        recentLatency.addLast(new long[]{System.currentTimeMillis(), latencyMs, error ? 1 : 0});
        while (recentLatency.size() > 200) recentLatency.removeFirst();
    }

    /** 임베딩 요청 (기억 색인·검색 질의). 비용은 하루 예산에 함께 들어간다. */
    public synchronized void recordEmbedding(long tokens, double costUsd, String model) {
        rollover();
        for (Day d : new Day[]{today, lifetime}) {
            d.embeddingRequests++;
            d.embeddingTokens += tokens;
            d.costUsd += costUsd;
            if (model != null) {
                d.costByModel.merge(model, costUsd, Double::sum);
                d.tokensByModel.merge(model, tokens, Long::sum);
            }
        }
    }

    public synchronized long turnsToday(String player) {
        rollover();
        return today.turnsByPlayer.getOrDefault(player, 0L);
    }

    public synchronized double costToday() {
        rollover();
        return today.costUsd;
    }

    public synchronized boolean reserveImage(double estimate, double dailyLimit) {
        rollover();
        if (!Double.isFinite(estimate) || estimate <= 0) throw new IllegalArgumentException("Invalid image budget reservation");
        if (dailyLimit > 0 && today.costUsd + imageReservations + estimate > dailyLimit) return false;
        imageReservations += estimate;
        return true;
    }

    public synchronized void releaseImage(double estimate) { imageReservations = Math.max(0,imageReservations-estimate); }

    public synchronized void recordImage(String player, ApiResponse.Usage usage, double cost, String model, boolean estimated) {
        recordRequest(player,usage,cost,model);
        for (Day d : new Day[]{today,lifetime}) {
            d.imageRequests++;
            d.imageCostUsd += cost;
            if (estimated) d.estimatedImageRequests++;
        }
    }

    public synchronized Snapshot snapshot() {
        rollover();
        Snapshot s = new Snapshot();
        s.today = today;
        s.lifetime = lifetime;
        s.inFlight = inFlight;
        s.queued = queued;
        long n = 0, sum = 0, err = 0;
        for (long[] e : recentLatency) { n++; sum += e[1]; err += e[2]; }
        s.avgLatencyMs = n == 0 ? 0 : (double) sum / n;
        s.errorRate = n == 0 ? 0 : (double) err / n;
        return s;
    }

    public synchronized Day today() {
        rollover();
        return today;
    }

    public synchronized Day lifetime() {
        return lifetime;
    }
}
