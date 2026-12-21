package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 친치로 테이블의 모양 (서버·클라이언트·에셋 생성기 공용). 좌표는 테이블 로컬 블록 단위로, 원점은 기준(마스터) 칸의 바닥 중심,
 * 정면(놓은 사람 쪽)이 +Z, 보는 사람 오른쪽이 +X 다.
 *
 * 파클과 같은 크기의 둥근 테이블에 다다미를 깔고, 가운데에 청화 사발을 놓았다. 둘레에 자리 여섯과 눈사람(SNOW, 뒤쪽)이 앉는다.
 * 자리마다 왼쪽에 건 칩, 오른쪽에 나온 눈(작은 주사위 셋), 그 바깥에 버튼. 눈사람 왼쪽 뒤에 눈의 순서를 적은 판, 앞에 칩 받침(칩 교환소)이 있다.
 */
public final class ChinchiroTable {
    private ChinchiroTable() {}

    public static final double PX = 1.0 / 32.0;
    public static final double TOP = FarkleTable.TOP, RAIL_TOP = FarkleTable.RAIL_TOP, APRON_Y = FarkleTable.APRON_Y, R_IN = FarkleTable.R_IN, R_OUT = FarkleTable.R_OUT;
    /** 다다미 그림: 1px = 1/64 블록, 원을 덮는 사각형 (밖은 투명). */
    public static final int FELT_PPB = 64;
    public static final int FELT_PX = FarkleTable.FELT_PX;
    public static final double F0 = FarkleTable.F0, F1 = FarkleTable.F1;

    // ------------------------------------------------------------------ 자리

    /** 플레이어 자리 수와, 자리 번호로 친 눈사람. 차례는 0 … 5, 눈사람 순서 (위에서 볼 때 시계 방향). */
    public static final int SEATS = 6, SNOW = 6, ALL = 7;
    private static final double[] DEG = {115, 69, 23, -23, -69, -115, 180};
    public static final double SEAT_R = 0.94;
    /** 버튼: 크기, 간격, 자리 중심에서 바깥으로. */
    public static final double BTN_W = 0.235, BTN_D = 0.1, BTN_STEP = 0.25, BTN_OUT = 0.185;
    /** 건 칩과 나온 눈(작은 주사위 셋)의 자리 (along, out). */
    public static final double STAKE_ALONG = -0.2, STAKE_OUT = 0.01, SHOW_ALONG = 0.16, SHOW_OUT = 0.01, SHOW_DIE = 0.075, SHOW_STEP = 0.088;

    private static final double[][] OUT = new double[ALL][];

    static {
        for (int i = 0; i < ALL; i++) {
            double a = Math.toRadians(DEG[i]);
            OUT[i] = new double[]{Math.sin(a), Math.cos(a)};
        }
    }

    /** 자리 i 를 마주 보는 회전 (Y 축, 라디안): 로컬 +Z 가 바깥, +X 가 오른쪽이 된다. */
    public static double yaw(int i) {
        return Math.toRadians(DEG[i]);
    }

    /** 자리 좌표계의 점 → 테이블 로컬 {x, z}. */
    public static double[] seatPoint(int i, double along, double out) {
        double[] o = OUT[i];
        double r = SEAT_R + out;
        return new double[]{along * o[1] + r * o[0], -along * o[0] + r * o[1]};
    }

    /** 테이블 로컬 (x, z) → 자리 i 좌표계 {along, out}. */
    public static double[] toSeat(int i, double x, double z) {
        double[] o = OUT[i];
        return new double[]{x * o[1] - z * o[0], x * o[0] + z * o[1] - SEAT_R};
    }

    public static double[] stake(int seat) {
        return seatPoint(seat, STAKE_ALONG, STAKE_OUT);
    }

    /** 자리에 놓이는 k 번째 작은 주사위의 중심. */
    public static double[] shown(int seat, int k) {
        return seatPoint(seat, SHOW_ALONG + (k - 1) * SHOW_STEP, SHOW_OUT);
    }

    public static double[] buttonPos(int seat, int k, int n) {
        return seatPoint(seat, (k - (n - 1) / 2.0) * BTN_STEP, BTN_OUT);
    }

    /** (x, z) 가 자리 i 의 n 개 버튼 중 몇 번째 위인지 (아니면 -1). 펠트 높이 근처만. */
    public static int buttonAt(int seat, int n, double x, double y, double z) {
        if (n <= 0 || Math.abs(y - TOP) > 0.04) return -1;
        double[] s = toSeat(seat, x, z);
        if (Math.abs(s[1] - BTN_OUT) > BTN_D / 2 + 0.012) return -1;
        int i = (int) Math.round(s[0] / BTN_STEP + (n - 1) / 2.0);
        return i < 0 || i >= n ? -1 : i;
    }

    /** (x, z) 가 어느 플레이어 자리 앞(사발 밖부터 난간 바깥 옆면까지)인지 (아니면 -1). */
    public static int seatAt(double x, double y, double z) {
        if (y < TOP - 0.16 || y > RAIL_TOP + 0.04) return -1;
        double r = Math.hypot(x, z);
        if (r < BOWL_R + 0.03 || r > R_OUT + 0.03) return -1;
        for (int i = 0; i < SEATS; i++) if (x * OUT[i][0] + z * OUT[i][1] > r * Math.cos(Math.toRadians(23))) return i;
        return -1;
    }

    // ------------------------------------------------------------------ 사발과 주사위

    /** 사발: 바깥 반지름(입), 굽 반지름, 높이, 안쪽 바닥의 반지름과 높이. */
    public static final double BOWL_R = 0.43, BOWL_FOOT = 0.2, BOWL_H = 0.14, BOWL_IN = 0.215, BOWL_Y = TOP + 0.026;
    /** 주사위 한 변. */
    public static final double DIE = 0.1;

    /** 사발 안쪽 면의 높이 (가운데는 평평하고, 벽을 따라 둥글게 올라간다). */
    public static double bowlY(double r) {
        if (r <= BOWL_IN) return BOWL_Y;
        double u = Math.min(1, (r - BOWL_IN) / (BOWL_R - 0.03 - BOWL_IN));
        return BOWL_Y + (TOP + BOWL_H - BOWL_Y) * (1 - Math.sqrt(Math.max(0, 1 - u * u)));
    }

    /** 사발을 맞혔는지: 입 둘레 안이고 펠트보다 조금 위. */
    public static boolean onBowl(double x, double y, double z) {
        return Math.hypot(x, z) < BOWL_R + 0.03 && Math.abs(y - TOP - BOWL_H / 2) < BOWL_H / 2 + 0.04;
    }

    /**
     * 던진 주사위 셋이 멈추는 자리 {x, z, 도는 각}. 가운데에서 세 갈래로 놓여 겹치지 않는다. out 번째 주사위는 사발 밖으로 튀어나간다 (-1 = 없음).
     * 씨앗이 같으면 늘 같다.
     */
    public static double[][] spots(long seed, int seat, int out) {
        Random rng = new Random(seed);
        double base = rng.nextDouble() * Math.PI * 2;
        double[][] p = new double[ChinchiroRules.DICE][];
        for (int i = 0; i < p.length; i++) {
            double a = base + i * Math.PI * 2 / 3 + (rng.nextDouble() - 0.5) * 0.3, r = 0.09 + rng.nextDouble() * 0.022, turn = rng.nextDouble() * Math.PI * 2;
            p[i] = new double[]{r * Math.sin(a), r * Math.cos(a), turn};
            if (i == out) {
                // 던진 사람 맞은편 자리 사이의 빈 다다미로
                double away = yaw(seat) + Math.PI + (rng.nextDouble() - 0.5) * 1.2, far = 0.6 + rng.nextDouble() * 0.06;
                p[i] = new double[]{far * Math.sin(away), far * Math.cos(away), turn};
            }
        }
        return p;
    }

    /** 주사위를 쥐고 흔드는 손의 자리 {x, y, z}: 자리와 사발 사이, 사발보다 높이. */
    public static double[] fist(int seat) {
        double[] p = seatPoint(seat, 0.05, seat == SNOW ? 0.02 : -0.22);
        return new double[]{p[0], TOP + 0.34, p[1]};
    }

    // ------------------------------------------------------------------ 눈사람·판·칩 받침 (파클과 같은 자리)

    public static final double SNOW_X = FarkleTable.SNOW_X, SNOW_Z = FarkleTable.SNOW_Z;
    public static final double SIGN_X0 = FarkleTable.SIGN_X0, SIGN_X1 = FarkleTable.SIGN_X1, SIGN_Y0 = FarkleTable.SIGN_Y0, SIGN_Y1 = FarkleTable.SIGN_Y1, SIGN_Z = FarkleTable.SIGN_Z;

    // ------------------------------------------------------------------ 충돌 상자·겉모습

    public static final double[][] LEGS = FarkleTable.LEGS;
    public static final TableShape SHAPE = new TableShape(solid(), LEGS);
    public static final int FELT = CasinoStyle.FELT_CHINCHIRO, BORDER = 0xFF2E3A2A;
    private static final int GLAZE = 0xFFEAF1F6, GLAZE_SHADE = 0xFFC9D6E2, GLAZE_IN = 0xFFF6FAFC, COBALT = 0xFF2C4C94, COBALT_HI = 0xFF4A6DB8;

    public static final List<RouletteTable.Part> PARTS = buildParts();
    public static final List<RouletteTable.Part> HEAD = FarkleTable.HEAD;

    private static List<double[]> solid() {
        List<double[]> l = new ArrayList<>(FarkleTable.SOLID);
        for (double[] r : PokerTable.eRows(BOWL_R, BOWL_R, BOWL_R - 0.05, BOWL_R - 0.05, 1.0 / 16)) l.add(new double[]{r[0], TOP, r[1], r[2], TOP + BOWL_H, r[3]});
        return l;
    }

    private static List<RouletteTable.Part> buildParts() {
        List<RouletteTable.Part> l = new ArrayList<>(FarkleTable.PARTS);
        // 파클의 주사위 판을 두른 금 테 대신 사발이 놓인다
        l.removeIf(p -> p.y0() >= TOP - 0.005 && p.y1() <= TOP + FarkleTable.TRAY_H + 1e-4 && Math.hypot((p.x0() + p.x1()) / 2, (p.z0() + p.z1()) / 2) < FarkleTable.TRAY_OUT + 0.01
                && Math.max(Math.abs(p.x0()), Math.abs(p.x1())) < FarkleTable.TRAY_OUT + 0.02 && Math.max(Math.abs(p.z0()), Math.abs(p.z1())) < FarkleTable.TRAY_OUT + 0.02);
        bowl(l);
        return l;
    }

    private static void ring(List<RouletteTable.Part> l, double r, double in, double y0, double y1, int color) {
        for (double[] b : PokerTable.eRows(r, r, in, in, PX * 0.75)) CasinoStyle.p(l, b[0], y0, b[1], b[2], y1, b[3], "jjan_white", color);
    }

    /** 청화 사발: 굽, 층층이 벌어지는 몸통(아래위에 코발트 띠), 안쪽 바닥, 코발트 입술. */
    private static void bowl(List<RouletteTable.Part> l) {
        ring(l, BOWL_FOOT, 0, TOP - 0.002, TOP + 0.014, GLAZE_SHADE);
        ring(l, BOWL_IN + 0.03, 0, TOP + 0.014, BOWL_Y - 0.004, GLAZE);
        // 안쪽 바닥: 흰 유약 위에 코발트 동그라미
        ring(l, BOWL_IN + 0.012, 0, BOWL_Y - 0.004, BOWL_Y, GLAZE_IN);
        int n = 7;
        double y0 = BOWL_Y - 0.004, step = (TOP + BOWL_H - y0) / n;
        for (int i = 0; i < n; i++) {
            double a = y0 + i * step, b = a + step, in = inner(a + step * 0.35);
            // 층 사이로 다다미가 비치지 않게, 바깥은 다음 층의 안쪽보다 넓게
            double out = Math.min(BOWL_R, Math.max(in + 0.03, inner(b + step * 0.35) + 0.012));
            int c = i == n - 1 ? COBALT : i == 1 ? COBALT_HI : i == 4 ? COBALT : i % 2 == 0 ? GLAZE : 0xFFE2EBF2;
            ring(l, out, in, a, b, c);
        }
    }

    /** 높이 y 에서 사발 안쪽 면의 반지름 (bowlY 의 거꾸로). */
    private static double inner(double y) {
        double v = Math.max(0, Math.min(1, (y - BOWL_Y) / (TOP + BOWL_H - BOWL_Y)));
        return BOWL_IN + (BOWL_R - 0.03 - BOWL_IN) * Math.sqrt(1 - sq(1 - v));
    }

    private static double sq(double v) {
        return v * v;
    }
}
