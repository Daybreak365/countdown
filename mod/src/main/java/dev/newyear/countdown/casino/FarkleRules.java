package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 파클 규칙 (순수 계산: 서버·클라이언트·테스트 공용).
 *
 * 차례마다 주사위 여섯을 굴려 점수가 되는 주사위를 하나 이상 골라 두고, 남은 주사위를 더 굴리거나 멈춰서 점수를 적는다.
 * 굴린 주사위에 점수가 하나도 없으면 "파클": 이번 차례에 모은 점수를 모두 잃는다. 여섯을 다 골라 두면 "핫 다이스": 여섯을 다시 굴린다.
 * 누군가 목표 점수에 닿으면 나머지가 한 번씩 더 굴리고, 가장 높은 사람이 이긴다.
 *
 * 점수표 (위키백과의 기본 규칙 + 같은 눈 넷부터는 두 배씩): 1 = 100, 5 = 50, 같은 눈 셋 = 눈 × 100 (1 은 1000),
 * 넷·다섯·여섯 = 셋의 2·4·8 배, 1-2-3-4-5-6 = 1500, 세 쌍 = 1000.
 */
public final class FarkleRules {
    private FarkleRules() {}

    public static final int DICE = 6;
    public static final int STRAIGHT = 1500, THREE_PAIRS = 1000;
    /** 목표 점수 선택지 (점수판을 눌러 바꾼다)와 처음 값. */
    public static final int[] TARGETS = {2000, 3000, 5000, 10_000};
    public static final int DEFAULT_TARGET = 0;
    public static final long MIN_STAKE = 20, MAX_STAKE = 10_000, SOLO_MAX = 2000;
    /** 눈사람을 이기면 눈사람이 건 칩에서 떼는 수수료 (%). 사람끼리는 떼지 않는다. */
    public static final int SOLO_FEE = 5;

    /** 눈마다 개수 [_, 1 .. 6]. */
    public static int[] counts(int... faces) {
        int[] c = new int[7];
        for (int f : faces) if (f >= 1 && f <= 6) c[f]++;
        return c;
    }

    /** 이 주사위들을 모두 써서 얻는 점수. 점수에 들어가지 않는 주사위가 하나라도 있거나 비어 있으면 0. */
    public static int score(int[] c) {
        int n = 0, pairs = 0, singles = 0;
        for (int f = 1; f <= 6; f++) {
            n += c[f];
            if (c[f] % 2 == 0) pairs += c[f] / 2;
            if (c[f] == 1) singles++;
        }
        if (n == 0) return 0;
        int best = singles == 6 ? STRAIGHT : pairs == 3 ? THREE_PAIRS : 0;
        int sum = 0;
        for (int f = 1; f <= 6; f++) {
            if (c[f] == 0) continue;
            if (c[f] >= 3) sum += (f == 1 ? 1000 : f * 100) << (c[f] - 3);
            else if (f == 1) sum += c[f] * 100;
            else if (f == 5) sum += c[f] * 50;
            else return best;
        }
        return Math.max(best, sum);
    }

    /** faces 에서 mask 로 고른 주사위의 점수 (0 = 그렇게는 고를 수 없음). */
    public static int score(int[] faces, int mask) {
        int[] c = new int[7];
        for (int i = 0; i < faces.length; i++) if ((mask >> i & 1) != 0) c[faces[i]]++;
        return score(c);
    }

    /** 고를 수 있는 모든 조합 (mask). 비어 있으면 파클. 같은 눈끼리 바꾼 것은 하나로 친다. */
    public static List<Integer> options(int[] faces) {
        List<Integer> out = new ArrayList<>();
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (int m = 1; m < 1 << faces.length; m++) {
            int[] c = new int[7];
            for (int i = 0; i < faces.length; i++) if ((m >> i & 1) != 0) c[faces[i]]++;
            if (score(c) > 0 && seen.add(key(c))) out.add(m);
        }
        return out;
    }

    private static int key(int[] c) {
        int k = 0;
        for (int f = 1; f <= 6; f++) k = k * 7 + c[f];
        return k;
    }

    public static boolean farkled(int[] faces) {
        int[] c = counts(faces);
        if (c[1] > 0 || c[5] > 0) return false;
        for (int f = 1; f <= 6; f++) if (c[f] >= 3) return false;
        return score(c) == 0;
    }

    /** 점수가 가장 높은 조합 (같으면 주사위를 적게 쓰는 쪽). 파클이면 0. */
    public static int bestMask(int[] faces) {
        int best = 0, pts = 0;
        for (int m : options(faces)) {
            int s = score(faces, m);
            if (s > pts || s == pts && Integer.bitCount(m) < Integer.bitCount(best)) {
                best = m;
                pts = s;
            }
        }
        return best;
    }

    /** 점수가 될 수 있는 주사위들 (어떤 조합에든 들어가는 것). */
    public static int usable(int[] faces) {
        int[] c = counts(faces);
        boolean all = faces.length == DICE && (score(c) > 0);
        int out = 0;
        for (int i = 0; i < faces.length; i++) if (all || faces[i] == 1 || faces[i] == 5 || c[faces[i]] >= 3) out |= 1 << i;
        return out;
    }

    /** 골라 두고 남는 주사위 수: 여섯을 다 쓰면 다시 여섯 (핫 다이스). */
    public static int left(int inTray, int picked) {
        int n = inTray - picked;
        return n <= 0 ? DICE : n;
    }

    /** 눈사람을 이겼을 때 돌려받는 칩 (건 칩 포함). */
    public static long soloReturn(long stake) {
        return stake * 2 - (stake * SOLO_FEE + 50) / 100;
    }

    // ------------------------------------------------------------------ 확률

    /** 주사위 n 개를 굴려 나올 수 있는 눈 묶음 하나: 확률과, 고를 수 있는 {점수, 쓰는 주사위 수} 들. */
    private record Roll(double p, int[][] picks) {}

    private static final Roll[][] ROLLS = new Roll[DICE + 1][];
    private static final double[] FARKLE = new double[DICE + 1];

    static {
        for (int n = 1; n <= DICE; n++) {
            List<Roll> l = new ArrayList<>();
            build(n, 1, new int[7], n, l);
            ROLLS[n] = l.toArray(new Roll[0]);
            for (Roll r : l) if (r.picks.length == 0) FARKLE[n] += r.p;
        }
    }

    private static void build(int n, int face, int[] c, int left, List<Roll> out) {
        if (face == 6) {
            c[6] = left;
            double ways = 1;
            for (int i = 2; i <= n; i++) ways *= i;
            for (int f = 1; f <= 6; f++) for (int i = 2; i <= c[f]; i++) ways /= i;
            out.add(new Roll(ways / Math.pow(6, n), picks(c)));
            c[6] = 0;
            return;
        }
        for (int k = 0; k <= left; k++) {
            c[face] = k;
            build(n, face + 1, c, left - k, out);
        }
        c[face] = 0;
    }

    /** 고르는 법들: 쓰는 주사위 수마다 점수가 가장 높은 것만 남긴다. */
    private static int[][] picks(int[] c) {
        int[] best = new int[DICE + 1];
        int[] t = new int[7];
        for (t[1] = 0; t[1] <= c[1]; t[1]++) for (t[2] = 0; t[2] <= c[2]; t[2]++) for (t[3] = 0; t[3] <= c[3]; t[3]++)
            for (t[4] = 0; t[4] <= c[4]; t[4]++) for (t[5] = 0; t[5] <= c[5]; t[5]++) for (t[6] = 0; t[6] <= c[6]; t[6]++) {
                int s = score(t);
                if (s <= 0) continue;
                int used = t[1] + t[2] + t[3] + t[4] + t[5] + t[6];
                best[used] = Math.max(best[used], s);
            }
        List<int[]> l = new ArrayList<>();
        for (int k = 1; k <= DICE; k++) if (best[k] > 0) l.add(new int[]{best[k], k});
        return l.toArray(new int[0][]);
    }

    /** 주사위 n 개를 굴릴 때 파클이 날 확률. */
    public static double farkleChance(int n) {
        return n >= 1 && n <= DICE ? FARKLE[n] : 0;
    }

    // ------------------------------------------------------------------ 눈사람의 판단

    /** 점수는 50 단위. 한 차례에 이만큼 모으면 더 굴리지 않는다. */
    private static final int UNIT = 50, CAP = 12_000 / UNIT;

    /**
     * 한 차례를 가장 잘 두는 법: roll[n][t] = t 점을 모은 채 주사위 n 개를 굴릴 때 바랄 수 있는 값, stop[t] = 지금 멈출 때의 값.
     * 점수가 나는 굴림은 t 를 반드시 늘리므로 큰 t 부터 차례로 채우면 된다.
     */
    private record Plan(double[][] roll, double[] stop) {
        double after(int n, int t) {
            if (t >= CAP) return stop[CAP];
            return Math.max(stop[t], roll[n][t]);
        }
    }

    private static Plan solve(java.util.function.IntToDoubleFunction value) {
        double[] stop = new double[CAP + 1];
        for (int t = 0; t <= CAP; t++) stop[t] = value.applyAsDouble(t * UNIT);
        double none = stop[0];   // 파클: 이번 차례 점수 0
        double[][] roll = new double[DICE + 1][CAP + 1];
        Plan plan = new Plan(roll, stop);
        for (int t = CAP - 1; t >= 0; t--) {
            for (int n = 1; n <= DICE; n++) {
                double v = 0;
                for (Roll r : ROLLS[n]) {
                    double best = r.picks.length == 0 ? none : -1e18;
                    for (int[] k : r.picks) best = Math.max(best, plan.after(left(n, k[1]), t + k[0] / UNIT));
                    v += r.p * best;
                }
                roll[n][t] = v;
            }
        }
        return plan;
    }

    private static Plan steady;

    /** 평소: 한 차례의 기대 점수를 가장 크게. */
    private static synchronized Plan steady() {
        if (steady == null) steady = solve(t -> t);
        return steady;
    }

    /** 눈사람이 대충 두는 차례의 비율 (차례를 시작할 때 정한다). 늘 가장 좋은 수만 두면 평범한 사람의 승률이 37% 밖에 안 된다.
     *  목표가 길수록 실력 차가 벌어지므로 비율을 줄인다. */
    private static final double[] CARELESS = {0.6, 0.55, 0.45, 0.35};
    private static final int CARELESS_STOP = 300;
    private static final java.util.Map<Integer, Plan> CHASE = new java.util.HashMap<>();

    /** 마지막 차례: need 점 넘게 모을 확률을 가장 크게 (딱 need 면 비김). */
    private static synchronized Plan chase(int need) {
        return CHASE.computeIfAbsent(need, k -> solve(t -> t > k ? 1 : t == k ? 0.5 : 0));
    }

    /** 목표 선택지 target (번호) 에서 눈사람이 대충 두는 차례의 비율. */
    public static double careless(int target) {
        return CARELESS[Math.max(0, Math.min(CARELESS.length - 1, target))];
    }

    /** 결정: 고를 주사위 (tray 의 mask) 와 그다음 더 굴릴지. */
    public record Choice(int mask, boolean roll) {}

    /**
     * 눈사람의 결정. tray = 방금 굴린 주사위, turn = 이번 차례에 이미 모은 점수, mine = 적어 둔 점수, rival = 상대 중 가장 높은 점수,
     * last = 마지막 한 차례(이번에 넘지 못하면 진다). 평소에는 기대 점수가 가장 큰 길을, 마지막에는 넘을 확률이 가장 큰 길을 간다.
     * careless 면 사람처럼 대충 둔다: 점수가 되는 주사위를 다 집고, CARELESS_STOP 점이 모이면 멈춘다.
     */
    public static Choice decide(int[] tray, int turn, int mine, int rival, int target, boolean last, boolean careless) {
        if (careless && !last) {
            int m = bestMask(tray), t = turn + score(tray, m);
            return new Choice(m, m != 0 && t < CARELESS_STOP && mine + t < target);
        }
        Plan plan = last ? chase(rival - mine) : steady();
        int best = 0;
        double value = -1e18;
        for (int m : options(tray)) {
            int t = Math.min(CAP, (turn + score(tray, m)) / UNIT);
            double v = plan.after(left(tray.length, Integer.bitCount(m)), t);
            if (v > value + 1e-12) {
                value = v;
                best = m;
            }
        }
        if (best == 0) return new Choice(0, false);
        int total = turn + score(tray, best), t = Math.min(CAP, total / UNIT);
        boolean roll = t < CAP && plan.roll[left(tray.length, Integer.bitCount(best))][t] > plan.stop[t] + 1e-12;
        if (!last && mine + total >= target) roll = false;   // 목표에 닿았으면 적는다
        if (!roll) {
            // 멈출 거면 점수가 가장 높은 조합으로
            int most = bestMask(tray);
            if (score(tray, most) >= score(tray, best)) best = most;
        }
        return new Choice(best, roll);
    }

    /** 한 차례의 기대 점수 (가장 잘 둘 때). */
    public static double turnValue() {
        return steady().roll[DICE][0];
    }

    /** 고른 주사위의 이름표용: 번역 키 뒤에 붙는 조합 이름 (singles, three, four, five, six, straight, pairs, mixed). */
    public static String comboId(int[] faces) {
        int[] c = counts(faces);
        int n = Arrays.stream(c).sum(), kinds = 0, max = 0, pairs = 0;
        for (int f = 1; f <= 6; f++) {
            if (c[f] > 0) kinds++;
            max = Math.max(max, c[f]);
            if (c[f] % 2 == 0) pairs += c[f] / 2;
        }
        if (score(c) == 0) return "none";
        if (n == 6 && kinds == 6) return "straight";
        if (n == 6 && pairs == 3 && score(c) == THREE_PAIRS && max < 6) return "pairs";
        if (kinds == 1 && max >= 3) return new String[]{"three", "four", "five", "six"}[max - 3];
        return max < 3 ? "singles" : "mixed";
    }
}
