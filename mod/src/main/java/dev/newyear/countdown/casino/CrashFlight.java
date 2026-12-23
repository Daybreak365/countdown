package dev.newyear.countdown.casino;

import java.util.Arrays;
import java.util.random.RandomGenerator;

/**
 * 불꽃 크래시의 한 번 비행 (순수 계산). 시각 t 는 떠난 뒤의 틱.
 *
 * <p>0.5배에서 떠나 RISE 틱 동안 0.97배까지 오르고 (이 동안은 터지지도 꺾이지도 않는다), 그 뒤로는 조금씩 자라다가
 * 틱마다 정해진 확률로 터지거나, 꺾여 떨어지거나(0.4~0.8배), 솟구친다(1.25~1.75배). 터질 확률은 다음 틱의 배수의 평균이 지금과 같아지도록
 * 정했으므로, 언제 내리든, 떨어질 때 내리든 다시 오르기를 기다리든, 오래 하면 97% 를 돌려받는다.</p>
 *
 * <p>꺾이는 순간 배수는 한 번에 바뀐다. 떨어지는 동안 조금씩 줄어든다면 그것을 보고 내리는 사람이 늘 이득을 본다. 불꽃의 움직임만 뒤따른다.</p>
 *
 * @param turns 꺾인 때와 배율: 틱 << 12 | 배율 × 1000
 * @param end   끝나는 틱
 * @param top   터지지 않고 끝까지 간 비행 (200배에 닿았거나 LIMIT 까지 버텼다)
 */
public record CrashFlight(int[] turns, int end, boolean top) {
    public static final double START = 0.5;
    public static final int RISE = 50, LIMIT = 1500;
    private static final double CLIMB = Math.log(CrashRules.RETURN / START) / RISE, GROWTH = 0.005;
    /** 틱마다 꺾여 떨어질 확률과 솟구칠 확률, 그 배율 (× 1000) 의 범위. */
    static final double DIVE = 0.007, SURGE = 0.003;
    static final int DIVE_MIN = 400, DIVE_MAX = 800, SURGE_MIN = 1250, SURGE_MAX = 1750;
    /** 틱마다 터질 확률: 나머지가 모두 벌어 준 만큼. */
    static final double BURST = 1 - 1 / (Math.exp(GROWTH) * (1 + DIVE * ((DIVE_MIN + DIVE_MAX) / 2000.0 - 1) + SURGE * ((SURGE_MIN + SURGE_MAX) / 2000.0 - 1)));

    public static CrashFlight plan(RandomGenerator r) {
        int[] turns = new int[32];
        int n = 0;
        for (int t = RISE + 1; ; t++) {
            if (r.nextDouble() < BURST) return new CrashFlight(Arrays.copyOf(turns, n), t, false);
            double u = r.nextDouble();
            if (u < DIVE + SURGE) {
                if (n == turns.length) turns = Arrays.copyOf(turns, n * 2);
                turns[n++] = t << 12 | (u < DIVE ? r.nextInt(DIVE_MIN, DIVE_MAX + 1) : r.nextInt(SURGE_MIN, SURGE_MAX + 1));
            }
            if (t >= LIMIT || mult(Arrays.copyOf(turns, n), t) >= CrashRules.MAX) return new CrashFlight(Arrays.copyOf(turns, n), t, true);
        }
    }

    public static int at(int turn) {
        return turn >> 12;
    }

    public static double factor(int turn) {
        return (turn & 0xFFF) / 1000.0;
    }

    /** 꺾인 것을 빼고 자란 배수. */
    static double curve(double t) {
        return START * Math.exp(CLIMB * Math.max(0, Math.min(RISE, t)) + GROWTH * Math.max(0, t - RISE));
    }

    /** t 틱의 배수 (그때까지 꺾인 것만 센다). */
    public static double mult(int[] turns, double t) {
        double m = curve(t);
        for (int turn : turns) if (at(turn) <= t) m *= factor(turn);
        return Math.min(CrashRules.MAX, m);
    }

    /** 화면에 보이고 실제로 받는 배수 × 100 (소수 셋째 자리부터 버린다). */
    public static int cents(int[] turns, double t) {
        return (int) Math.floor(mult(turns, t) * 100 + 1e-7);
    }

    /** t 까지 가장 높았던 배수 × 100. */
    public static int peak(int[] turns, double t) {
        double top = mult(turns, t);
        for (int turn : turns) if (at(turn) <= t) top = Math.max(top, Math.max(mult(turns, at(turn)), mult(turns, at(turn)) / factor(turn)));
        return (int) Math.floor(Math.min(CrashRules.MAX, top) * 100 + 1e-7);
    }

    /** t 까지 꺾인 횟수. */
    public static int known(int[] turns, double t) {
        int n = 0;
        while (n < turns.length && at(turns[n]) <= t) n++;
        return n;
    }

    // ------------------------------------------------------------------ 불꽃이 나는 길 (돔 속, 테이블 로컬)

    private static final double SLIDE = 12, SWERVE = 20, SWOOP = 30, LOW = 1.22, HIGH = 2.30;

    /** 배수에 맞는 높이: 낮을수록 마을 가까이, 높을수록 돔 위쪽. */
    static double height(double m) {
        return LOW + (HIGH - LOW) / (1 + Math.exp(-(Math.log(Math.max(0.01, m)) - 0.35) / 0.6));
    }

    private static double ease(double u) {
        u = Math.max(0, Math.min(1, u));
        return u * u * (3 - 2 * u);
    }

    private static double hash(int n) {
        n = (n ^ n >>> 15) * 0x2C1B3C6D;
        n = (n ^ n >>> 12) * 0x297A2D39;
        return ((n ^ n >>> 15) & 0xFFFFFF) / (double) 0x1000000;
    }

    /** t 틱의 불꽃 자리 {x, y, z}. 꺾이면 새 방향으로 비껴 날며 새 높이로 내리꽂히거나 솟구친다. seed 는 방향만 정한다. */
    public static double[] rocket(int[] turns, int seed, double t) {
        double m = curve(t), y = 0, x = 0, z = 0, fx = 0, fz = 0, tx = 0, tz = 0, was = 0, k = 1;
        for (int i = 0; i < turns.length && at(turns[i]) <= t; i++) {
            double at = at(turns[i]), before = curve(at) * k, u = ease((at - was) / SWERVE);
            k *= factor(turns[i]);
            y += (height(before) - height(before * factor(turns[i]))) * (1 - ease((t - at) / SLIDE));
            // 새 높이를 지나쳤다가 돌아온다: 높은 배수에서 꺾여도 크게 보이도록
            double to = height(before * factor(turns[i])), s = Math.sin(Math.PI * ease((t - at) / SWOOP));
            y += (factor(turns[i]) < 1 ? LOW - to : HIGH - to) * 0.35 * s;
            fx += (tx - fx) * u;
            fz += (tz - fz) * u;
            // 앞서 간 쪽의 맞은편으로 꺾어야 크게 비껴 난다
            double a = (i % 2 == 0 ? 0 : Math.PI) + hash(seed) * Math.PI * 2 + (hash(seed * 31 + i) - 0.5) * 1.8, r = 0.20 + 0.12 * hash(seed * 17 + i);
            tx = Math.sin(a) * r;
            tz = Math.cos(a) * r;
            was = at;
        }
        double u = ease((t - was) / SWERVE), sway = Math.min(1, Math.max(0, t) / 60) * 0.018;
        x = fx + (tx - fx) * u + Math.sin(t * 0.21) * sway;
        z = fz + (tz - fz) * u + Math.cos(t * 0.17) * sway;
        y = Math.max(LOW - 0.02, Math.min(HIGH + 0.02, y + height(m * k)));
        return new double[]{x, CrashTable.LAUNCH_Y + (y - CrashTable.LAUNCH_Y) * (1 - Math.exp(-Math.max(0, t) / 14)), z};
    }
}
