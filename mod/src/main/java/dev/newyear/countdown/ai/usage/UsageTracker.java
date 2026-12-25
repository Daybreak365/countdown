package dev.newyear.countdown.ai.usage;

import dev.newyear.countdown.ai.openai.ApiResponse;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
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
        public long cacheWrite30mTokens;
        public long cacheWrite12hTokens;
        /** 캐시가 전혀 없었다면 들었을 비용과, 같은 요청들의 실제 비용. 차이가 순절감액이다 (캐시 쓰기 값 때문에 음수일 수도 있다). */
        public double uncachedCostUsd;
        public double comparedCostUsd;
        /** 기능별 (chat · ui · script · autonomous · summary · image · embedding). */
        public Map<String, Double> costByFeature = new HashMap<>();
        public Map<String, Long> requestsByFeature = new HashMap<>();
        /** 시각별 ("00"~"23", 서울 시간). */
        public Map<String, Double> costByHour = new HashMap<>();
        /** 소원별 비용은 오늘 것만 둔다. 지난 날과 누적은 개수와 합만 남긴다. */
        public Map<String, Double> costByWish = new HashMap<>();
        public long wishes;
        public double wishCostUsd;
        /** 플레이어가 고른 "모델|추론 강도" 별 대답 수와 비용 (자율 이벤트·요약·그림은 뺀다). */
        public Map<String, Long> turnsByChoice = new HashMap<>();
        public Map<String, Double> costByChoice = new HashMap<>();

        /** 캐시에서 읽은 입력의 비율 (0~1). */
        public double cacheHitRate() {
            return inputTokens <= 0 ? 0 : (double) cachedTokens / inputTokens;
        }

        public double savedUsd() {
            return uncachedCostUsd - comparedCostUsd;
        }

        /** 순절감률. 캐시 때문에 더 들었으면 음수. */
        public double savedRate() {
            return uncachedCostUsd <= 0 ? 0 : savedUsd() / uncachedCostUsd;
        }

        public double perRequest() {
            return requests <= 0 ? 0 : costUsd / requests;
        }

        public double perWish() {
            return wishes <= 0 ? 0 : wishCostUsd / wishes;
        }

        public double perPlayer() {
            return costByPlayer.isEmpty() ? 0 : costByPlayer.values().stream().mapToDouble(Double::doubleValue).sum() / costByPlayer.size();
        }

        Day copy() {
            Day d = new Day();
            d.date = date;
            d.requests = requests;
            d.turns = turns;
            d.errors = errors;
            d.inputTokens = inputTokens;
            d.cachedTokens = cachedTokens;
            d.outputTokens = outputTokens;
            d.reasoningTokens = reasoningTokens;
            d.costUsd = costUsd;
            d.totalLatencyMs = totalLatencyMs;
            d.turnsByPlayer = new HashMap<>(turnsByPlayer);
            d.costByPlayer = new HashMap<>(costByPlayer);
            d.errorsByKind = new HashMap<>(errorsByKind);
            d.costByModel = new HashMap<>(costByModel);
            d.tokensByModel = new HashMap<>(tokensByModel);
            d.embeddingRequests = embeddingRequests;
            d.embeddingTokens = embeddingTokens;
            d.imageRequests = imageRequests;
            d.estimatedImageRequests = estimatedImageRequests;
            d.imageCostUsd = imageCostUsd;
            d.cacheWrite30mTokens = cacheWrite30mTokens;
            d.cacheWrite12hTokens = cacheWrite12hTokens;
            d.uncachedCostUsd = uncachedCostUsd;
            d.comparedCostUsd = comparedCostUsd;
            d.costByFeature = new HashMap<>(costByFeature);
            d.requestsByFeature = new HashMap<>(requestsByFeature);
            d.costByHour = new HashMap<>(costByHour);
            d.costByWish = new HashMap<>(costByWish);
            d.wishes = wishes;
            d.wishCostUsd = wishCostUsd;
            d.turnsByChoice = new HashMap<>(turnsByChoice);
            d.costByChoice = new HashMap<>(costByChoice);
            return d;
        }
    }

    /** 지난 날의 기록을 몇 일치 남길지. */
    static final int HISTORY_DAYS = 120;

    public static final class Snapshot {
        public Day today;
        public Day lifetime;
        /** 지난 날들 (오래된 것부터, 오늘은 빼고). */
        public List<Day> history;
        public int inFlight;
        public int queued;
        public double avgLatencyMs;
        public double errorRate;
    }

    private Day today = new Day();
    private Day lifetime = new Day();
    private final List<Day> history = new ArrayList<>();
    private volatile UsageLog log;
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
            if (today.requests > 0 || today.embeddingRequests > 0) {
                today.costByWish.clear();
                history.add(today);
                while (history.size() > HISTORY_DAYS) history.removeFirst();
            }
            today = new Day();
            today.date = d;
        }
    }

    public void setLog(UsageLog log) {
        this.log = log;
    }

    public synchronized void load(Day savedToday, Day savedLifetime, List<Day> savedHistory) {
        history.clear();
        if (savedHistory != null) for (Day d : savedHistory) if (d != null && d.date != null) history.add(fix(d));
        load(savedToday, savedLifetime);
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
        if (d.costByFeature == null) d.costByFeature = new HashMap<>();
        if (d.requestsByFeature == null) d.requestsByFeature = new HashMap<>();
        if (d.costByHour == null) d.costByHour = new HashMap<>();
        if (d.costByWish == null) d.costByWish = new HashMap<>();
        if (d.turnsByChoice == null) d.turnsByChoice = new HashMap<>();
        if (d.costByChoice == null) d.costByChoice = new HashMap<>();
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

    /** 캐시가 전혀 없었다면 들었을 비용: 입력 전부를 일반 입력 단가로. */
    public double uncachedCost(ApiResponse.Usage u, double[] price) {
        return cost(new ApiResponse.Usage(u.input(), 0, u.output(), u.reasoning()), price);
    }

    /** 요청 하나를 집계하고 요청별 기록에 한 줄 남긴다. 실제 비용을 돌려준다. */
    public double record(UsageLog.Source s, ApiResponse.Usage u, double[] price) {
        double usd = cost(u, price), uncached = uncachedCost(u, price);
        synchronized (this) {
            recordRequest(s.player(), u, usd, s.model());
            for (Day d : new Day[]{today, lifetime}) {
                d.cacheWrite30mTokens += u.cacheWrite30m();
                d.cacheWrite12hTokens += u.cacheWrite12h();
                d.uncachedCostUsd += uncached;
                d.comparedCostUsd += usd;
                if (choice(s) != null) d.costByChoice.merge(choice(s), usd, Double::sum);
            }
            attribute(s.feature(), s.wish(), usd);
        }
        UsageLog l = log;
        if (l != null) l.request(s, u, usd, uncached);
        return usd;
    }

    /** 기능·시각·소원별로 나눠 적는다. */
    private void attribute(String feature, String wish, double usd) {
        String hour = String.format("%02d", java.time.LocalTime.now(zone).getHour());
        boolean fresh = wish != null && !today.costByWish.containsKey(wish);
        if (wish != null) today.costByWish.merge(wish, usd, Double::sum);
        for (Day d : new Day[]{today, lifetime}) {
            d.costByHour.merge(hour, usd, Double::sum);
            if (feature != null) {
                d.costByFeature.merge(feature, usd, Double::sum);
                d.requestsByFeature.merge(feature, 1L, Long::sum);
            }
            if (wish != null) {
                if (fresh) d.wishes++;   // 이틀에 걸친 소원은 날마다 한 번씩 센다
                d.wishCostUsd += usd;
            }
        }
    }

    private static String choice(UsageLog.Source s) {
        return s.effort() != null && s.feature() != null && List.of("chat", "ui", "script").contains(s.feature()) ? s.model() + "|" + s.effort() : null;
    }

    static final int ENOUGH_TURNS = 5;

    /** 이 "모델|추론 강도" 의 대답 하나 평균 비용: 오늘, 적으면 누적. 기록이 모자라면 -1. */
    public synchronized double averageOf(String choice) {
        rollover();
        for (Day d : new Day[]{today, lifetime}) {
            long n = d.turnsByChoice.getOrDefault(choice, 0L);
            if (n >= ENOUGH_TURNS) return d.costByChoice.getOrDefault(choice, 0.0) / n;
        }
        return -1;
    }

    /** 턴이 끝남: 합계와 요청별 기록. */
    public void recordTurn(UsageLog.Source s, int calls, int tools, long latencyMs, String errorKind) {
        recordTurn(s.player(), latencyMs, errorKind != null, errorKind);
        if (calls > 0 && choice(s) != null) synchronized (this) {
            for (Day d : new Day[]{today, lifetime}) d.turnsByChoice.merge(choice(s), 1L, Long::sum);
        }
        UsageLog l = log;
        if (l != null) l.turn(s, calls, tools, latencyMs, errorKind);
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
        attribute("embedding", null, costUsd);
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

    public void recordImage(UsageLog.Source s, ApiResponse.Usage usage, double cost, boolean estimated) {
        synchronized (this) {
            recordImage(s.player(), usage, cost, s.model(), estimated);
            attribute(s.feature(), s.wish(), cost);
        }
        UsageLog l = log;
        if (l != null) l.request(s, usage, cost, cost);
    }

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
        // 작업 스레드가 집계하는 동안 서버 스레드가 읽어도 되게 사본을 준다
        s.today = today.copy();
        s.lifetime = lifetime.copy();
        s.history = history.stream().map(Day::copy).toList();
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
