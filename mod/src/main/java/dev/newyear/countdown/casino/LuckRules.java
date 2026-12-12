package dev.newyear.countdown.casino;

/**
 * 복불복 돌림판 규칙 (순수 로직, Minecraft 없이 단위 테스트로 검증한다).
 *
 * 복불복 돌림판은 위험 낮음·보통·높음 세 가지 휠(블록)이고, 모두 20칸이다. 줄(ring) 하나가 휠 하나의 칸 배수다.
 * 휠 어디를 눌러도 그 휠에 걸리고, 휠이 서면 바늘 아래 칸의 배수만큼 돌려받는다. 배수는 건 칩을 포함한 양이고 1 보다 작을 수도 있다:
 * ×0.2 에 50 을 걸었으면 10 을 돌려받는다(40 을 잃음). 꽝(×0)이면 다 잃는다.
 *
 * 기대 반환은 위험 낮음 90% (본전 칸 없이 작은 손해 칸이 많다), 보통 95%, 높음 93.75% (32칸 중 ×30 한 칸). 오르내림의 크기는 위험이 높을수록 크다.
 * 배수는 10분의 1 단위라 10 의 배수로 건 칩은 소수점 없이 딱 떨어진다. 나머지는 소수점 아래를 버린다.
 */
public final class LuckRules {
    private LuckRules() {}

    public static final int RINGS = 3;
    public static final int LOW = 0, MID = 1, HIGH = 2;
    /** 말(lang) 키 이름. */
    public static final String[] IDS = {"low", "mid", "high"};
    /** 휠 색 (칸 바탕·글자): 낮음 청 · 보통 황 · 높음 적. */
    public static final int[] RING_COLOR = {0x2C5DA8, 0xF0C23A, 0xC8323C};

    /** 배수 단위: 칸 배수는 이 수로 나눈 값이다 (10 = ×1). */
    public static final int UNIT = 10;

    /**
     * 휠마다 칸 배수, 10분의 1 단위 (12 = ×1.2, 5 = ×0.5, 0 = 꽝). 칸 0 이 처음 바늘 아래에 있고 앞에서 볼 때 시계 방향으로 번호가 커진다.
     * 위험 낮음 (20칸): ×0.2 두 칸·×0.4 다섯 칸·×0.5 네 칸(일부만 돌려받음), ×1.2~×2 아홉 칸, 꽝·본전 없음.
     * 위험 보통 (20칸): 꽝 일곱 칸과 ×5 까지. 같은 배수는 이웃하지 않는다.
     * 위험 높음 (32칸): 칸 0 의 ×30 한 칸 말고는 모두 꽝.
     */
    public static final int[][] TENTHS = {
            {12, 4, 5, 12, 4, 2, 5, 12, 20, 5, 16, 4, 5, 16, 12, 20, 2, 4, 16, 4},
            {0, 12, 16, 0, 20, 0, 16, 12, 0, 2, 4, 0, 2, 0, 4, 0, 30, 50, 2, 20},
            {300, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0},
    };
    /** 가장 큰 배수 (위험 높음 ×30). */
    public static final int TOP = 300;

    /** 휠(ring)의 칸 수. */
    public static int segments(int ring) {
        return TENTHS[ring].length;
    }

    /** 휠(ring) 칸의 배수 (10분의 1 단위). */
    public static int tenths(int ring, int segment) {
        return TENTHS[ring][Math.floorMod(segment, segments(ring))];
    }

    /** 돌려받는 칩 (건 칩 포함, 소수점 아래 버림). 아직 결과가 없으면 0. */
    public static long returnFor(int ring, long stake, int segment) {
        return segment < 0 ? 0 : stake * tenths(ring, segment) / UNIT;
    }

    /** 기대 반환율 (건 칩 1 당 돌려받는 양의 기댓값, 소수점 버림 전). */
    public static double rtp(int ring) {
        int sum = 0;
        for (int t : TENTHS[ring]) sum += t;
        return sum / (double) UNIT / segments(ring);
    }

    /** 휠의 가장 큰 배수 (10분의 1 단위). */
    public static int best(int ring) {
        int b = 0;
        for (int t : TENTHS[ring]) b = Math.max(b, t);
        return b;
    }

    /** 본전 이상(×1 이상)인 칸 수. */
    public static int evenOrBetter(int ring) {
        int n = 0;
        for (int t : TENTHS[ring]) if (t >= UNIT) n++;
        return n;
    }

    /** 위험 높음 휠의 ×30 칸인지 (잔치). */
    public static boolean jackpot(int segment) {
        return segment >= 0 && tenths(HIGH, segment) == TOP;
    }

    /** 배수 글자: 0.2, 0.5, 1.2, 2, 12 (꽝은 따로). */
    public static String number(int tenths) {
        return tenths % UNIT == 0 ? Integer.toString(tenths / UNIT) : (tenths / UNIT) + "." + (tenths % UNIT);
    }

    /**
     * 칸 색 (휠 그림·최근 결과): 꽝은 휠 색이 살짝 도는 먹색, 1 보다 작으면 휠 색을 아주 옅게, 본전은 조금 옅게, 이기는 칸은 휠 색 그대로.
     * ×30 은 색동 줄무늬라 대표색(금)만 준다.
     */
    public static int cellColor(int ring, int tenths) {
        int c = RING_COLOR[ring];
        if (tenths == 0) return mix(c, 0x1C1D22, 0.8);
        if (tenths == TOP) return 0xE8C46A;
        if (tenths < UNIT) return mix(c, 0xF3EBDA, 0.7);
        if (tenths == UNIT) return mix(c, 0xF3EBDA, 0.4);
        return c;
    }

    /** 칸 글자색. */
    public static int cellInk(int ring, int tenths) {
        if (tenths == 0) return mix(RING_COLOR[ring], 0xA8AEB8, 0.7);
        if (tenths == TOP) return 0xFFE08A;
        if (tenths <= UNIT) return mix(RING_COLOR[ring], 0x000000, 0.5);
        return ring == MID ? 0x4A3410 : 0xFFF3E0;
    }

    /** a 와 b 를 t 만큼 섞은 색 (t = 0 이면 a). */
    public static int mix(int a, int b, double t) {
        int r = (int) Math.round((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t);
        int g = (int) Math.round((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t);
        int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    public static boolean validRing(int ring) {
        return ring >= 0 && ring < RINGS;
    }
}
