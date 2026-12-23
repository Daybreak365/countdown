package dev.newyear.countdown.casino;

/** 다트판의 점수와 손 떨림, 두 가지 게임의 규칙 (서버·클라이언트 공용). 다트판 좌표는 가운데가 (0, 0), 오른쪽이 +x, 위가 +y, 단위는 블록. */
public final class DartsRules {
    private DartsRules() {}

    /** 위(20)부터 시계 방향의 숫자. */
    public static final int[] ORDER = {20, 1, 18, 4, 13, 6, 10, 15, 2, 17, 3, 19, 7, 16, 8, 11, 14, 9, 12, 5};
    /** 점수가 나는 바깥 끝, 더블·트리플 띠, 불 둘. 진짜 다트판의 2.3배 크기에 띠는 조금 더 넓다. */
    public static final double OUT = 0.400, DOUBLE_IN = 0.370, TRIPLE_IN = 0.226, TRIPLE_OUT = 0.258, BULL = 0.046, BULLSEYE = 0.021, FACE = 0.465;

    public static final int COUNT_UP = 0, ZERO_ONE = 1, MODES = 2;
    public static final int DARTS = 3, START = 301;

    public static int rounds(int mode) {
        return mode == COUNT_UP ? 8 : 10;
    }

    /** 맞힌 곳: base = 숫자 (불은 25, 빗나가면 0), mult = 1 · 2 · 3. */
    public record Spot(int base, int mult) {
        public int points() {
            return base * mult;
        }
    }

    public static final Spot MISS = new Spot(0, 0);

    public static Spot spot(double x, double y) {
        double r = Math.hypot(x, y);
        if (r > OUT) return MISS;
        if (r <= BULLSEYE) return new Spot(25, 2);
        if (r <= BULL) return new Spot(25, 1);
        int k = Math.floorMod((int) Math.floor(Math.toDegrees(Math.atan2(x, y)) / 18 + 0.5), 20);
        return new Spot(ORDER[k], r >= DOUBLE_IN ? 2 : r >= TRIPLE_IN && r <= TRIPLE_OUT ? 3 : 1);
    }

    // ------------------------------------------------------------------ 손 떨림

    /** 숨을 고르는 데 걸리는 틱, 그대로 버틸 수 있는 틱, 고리가 한 번 줄었다 커지는 틱. */
    public static final int SETTLE = 16, HOLD = 50, BREATH = 10;
    /** 고리가 가장 작을 때와 클 때의 반지름, 이보다 작으면 잘 놓은 것. */
    public static final double BEST = 0.012, LOOSE = 0.24, SHARP = 0.050;

    /** 겨눈 지 t 틱일 때 다트가 흩어지는 반지름. 숨을 쉬듯 줄었다 커지므로 가장 작을 때 놓아야 하고, 너무 오래 겨누면 팔이 떨려 덜 줄어든다. */
    public static double spread(double t) {
        if (t < 0) return LOOSE;
        double u = t / BREATH, best = Math.min(LOOSE / 2, BEST + Math.max(0, t - HOLD) * 0.0011);
        return best + (LOOSE - best) * Math.abs((u - Math.floor(u)) * 2 - 1);
    }

    /** 겨눈 지 t 틱일 때 조준점이 흔들려 벗어난 만큼 {x, y}. */
    public static double[] sway(double t, long seed) {
        double a = 0.013 + Math.max(0, t - HOLD) * 0.0004 + 0.03 * Math.max(0, 1 - t / SETTLE), p = (seed & 1023) * 0.37;
        return new double[]{a * (0.75 * Math.sin(t * 0.16 + p) + 0.35 * Math.sin(t * 0.37 + p * 2.1)), a * (0.75 * Math.sin(t * 0.21 + p * 1.7 + 1) + 0.30 * Math.sin(t * 0.43 + p))};
    }

    // ------------------------------------------------------------------ 게임

    /** 다트 하나를 더한 점수. 301 에서 0 을 넘어서면 -1 (버스트: 이번 차례의 점수가 모두 지워진다). */
    public static int add(int mode, int score, int points) {
        if (mode == COUNT_UP) return score + points;
        return score - points < 0 ? -1 : score - points;
    }

    public static int begin(int mode) {
        return mode == COUNT_UP ? 0 : START;
    }

    /** a 가 b 보다 앞서는지. */
    public static boolean ahead(int mode, int a, int b) {
        return mode == COUNT_UP ? a > b : a < b;
    }
}
