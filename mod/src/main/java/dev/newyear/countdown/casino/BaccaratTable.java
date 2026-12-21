package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.List;

/**
 * 바카라 테이블의 모양 (서버·클라이언트·에셋 생성기 공용). 좌표는 테이블 로컬 블록 단위로, 원점은 기준(마스터) 칸의 바닥 중심,
 * 정면(플레이어 쪽)이 +Z, 보는 사람 오른쪽이 +X 다.
 *
 * 블랙잭과 같은 반달 상판에, 자리 대신 다 함께 거는 큰 칸이 있다: 왼쪽 파랑 = 플레이어, 오른쪽 빨강 = 뱅커, 가운데 초록 = 타이, 그 아래 페어 둘.
 * 딜러 앞에는 두 손의 카드 자리(왼쪽 플레이어, 오른쪽 뱅커)와 그 사이 버튼, 뒤에는 눈사람 딜러와 전적판(왼쪽)이 선다.
 */
public final class BaccaratTable {
    private BaccaratTable() {}

    public static final double PX = BlackjackTable.PX, TOP = BlackjackTable.TOP, RAIL_TOP = BlackjackTable.RAIL_TOP, APRON_Y = BlackjackTable.APRON_Y;
    public static final double ZB = BlackjackTable.ZB, BACK = BlackjackTable.BACK;
    public static final double A_IN = BlackjackTable.A_IN, B_IN = BlackjackTable.B_IN, A_OUT = BlackjackTable.A_OUT, B_OUT = BlackjackTable.B_OUT;

    // ------------------------------------------------------------------ 카드

    /** 카드 크기 (블랙잭보다 크다: 다 함께 두 손만 본다). */
    public static final double CARD_W = 0.205, CARD_H = 0.282;
    /** 카드 줄의 가운데 z, 손마다 두 장의 x (안쪽·바깥쪽)와 가로로 눕히는 셋째 장의 x. */
    public static final double CARD_Z = ZB + 0.43, CARD_X0 = 0.29, CARD_X1 = 0.515, CARD_X3 = 0.79;
    /** 손 하나의 카드 자리 (안쪽 x, 바깥쪽 x, z 두 끝). */
    public static final double HAND_X0 = 0.165, HAND_X1 = 0.955, HAND_Z0 = CARD_Z - CARD_H / 2 - 0.022, HAND_Z1 = CARD_Z + CARD_H / 2 + 0.022;

    /** side 의 k 번째 카드 {x, z, 도는 각}. 플레이어(왼쪽)는 바깥쪽부터, 뱅커(오른쪽)는 안쪽부터 놓여 둘 다 왼쪽에서 오른쪽으로 읽힌다. */
    public static double[] cardPos(int side, int k) {
        boolean p = side == BaccaratRules.PLAYER;
        if (k >= 2) return new double[]{p ? -CARD_X3 : CARD_X3, CARD_Z, Math.PI / 2};
        return new double[]{p ? k == 0 ? -CARD_X1 : -CARD_X0 : k == 0 ? CARD_X0 : CARD_X1, CARD_Z, 0};
    }

    /** (x, z) 가 어느 손의 카드 자리 위인지 (아니면 -1). */
    public static int handAt(double x, double y, double z) {
        if (Math.abs(y - TOP) > 0.05 || z < HAND_Z0 - 0.02 || z > HAND_Z1 + 0.06) return -1;
        double a = Math.abs(x);
        return a < HAND_X0 - 0.01 || a > HAND_X1 + 0.05 ? -1 : x < 0 ? BaccaratRules.PLAYER : BaccaratRules.BANKER;
    }

    // ------------------------------------------------------------------ 거는 칸

    /** 칸의 위쪽 끝 z 와, 난간 안 금 줄까지의 타원 비율. */
    public static final double ZONE_Z0 = 0.145, ZONE_E = 0.915;
    /** 큰 칸의 안쪽·바깥쪽 x. */
    public static final double BIG_X0 = 0.4, BIG_X1 = 1.82;
    /** 가운데 칸: 타이의 아래쪽 끝, 페어의 위·아래쪽 끝과 바깥쪽 x. */
    public static final double TIE_X = 0.36, TIE_Z1 = 0.545, PAIR_Z0 = 0.585, PAIR_Z1 = 0.995;

    private static double edge(double x, double z) {
        double u = x / A_IN, v = (z - ZB) / B_IN;
        return Math.sqrt(u * u + v * v);
    }

    /** (x, z) 가 어느 거는 칸인지 (아니면 -1). */
    public static int zoneAt(double x, double z) {
        double a = Math.abs(x);
        if (z < ZONE_Z0 || edge(x, z) > ZONE_E) return -1;
        if (a >= BIG_X0 && a <= BIG_X1) return x < 0 ? BaccaratRules.PLAYER : BaccaratRules.BANKER;
        if (a > TIE_X) return -1;
        if (z <= TIE_Z1) return BaccaratRules.TIE;
        if (z < PAIR_Z0 || z > PAIR_Z1 || a < 0.012) return -1;
        return x < 0 ? BaccaratRules.PLAYER_PAIR : BaccaratRules.BANKER_PAIR;
    }

    /** 큰 칸이 x 에서 앞쪽으로 끝나는 z (금 줄의 타원). */
    public static double zoneEnd(double x) {
        return ZB + B_IN * Math.sqrt(Math.max(0, ZONE_E * ZONE_E - x * x / (A_IN * A_IN)));
    }

    public static int zoneAt(double x, double y, double z) {
        return Math.abs(y - TOP) > 0.04 ? -1 : zoneAt(x, z);
    }

    /** 칸 이름을 인쇄하는 자리 {x, z}: 칸의 위쪽. */
    public static double[] zoneLabel(int zone) {
        return switch (zone) {
            case BaccaratRules.PLAYER -> new double[]{-1.0, ZONE_Z0 + 0.05};
            case BaccaratRules.BANKER -> new double[]{1.0, ZONE_Z0 + 0.05};
            case BaccaratRules.TIE -> new double[]{0, ZONE_Z0 + 0.045};
            case BaccaratRules.PLAYER_PAIR -> new double[]{-TIE_X / 2, PAIR_Z0 + 0.035};
            default -> new double[]{TIE_X / 2, PAIR_Z0 + 0.035};
        };
    }

    /** 칩 더미 사이 간격 (이긴 칩이 오른쪽에 하나 더 놓인다) 과 칸 끝에서 떨어지는 양. */
    public static final double STACK_DX = 0.155, STACK_DZ = 0.095, STACK_IN = 0.058, STACK_SMALL = 0.126;

    private static boolean fits(int zone, double x, double z) {
        for (double[] o : new double[][]{{-STACK_IN, 0}, {STACK_IN, 0}, {0, -STACK_IN}, {0, STACK_IN}}) if (zoneAt(x + o[0], z + o[1]) != zone) return false;
        // 칸 이름은 가리지 않는다
        return z > zoneLabel(zone)[1] + (zone >= BaccaratRules.TIE ? 0.075 : 0.12);
    }

    /** (x, z) 를 눌러 놓는 새 칩 더미의 자리: 칸 안이고 다른 더미(taken)와 겹치지 않는 가장 가까운 곳. 꽉 찼으면 칸 안 가장 가까운 곳. */
    public static double[] stackSpot(int zone, double x, double z, List<double[]> taken) {
        double[] best = null, any = null;
        double bd = 1e9, ad = 1e9;
        // 좁은 가운데 칸은 줄을 맞춰 놓아야 여럿이 들어간다
        boolean small = zone >= BaccaratRules.TIE;
        double sx = small ? STACK_SMALL : 0.042, sz = small ? STACK_SMALL : 0.042, z0 = !small ? ZONE_Z0 + 0.04 : zone == BaccaratRules.TIE ? 0.28 : 0.765;
        double shift = !small || zone == BaccaratRules.TIE ? 0 : zone == BaccaratRules.PLAYER_PAIR ? -0.123 : 0.123;
        for (int i = -44; i <= 44; i++) {
            for (int j = 0; j <= 24; j++) {
                double px = shift + i * sx, pz = z0 + j * sz, d = Math.hypot(px - x, pz - z);
                if (d >= ad && d >= bd || !fits(zone, px, pz)) continue;
                if (d < ad) {
                    ad = d;
                    any = new double[]{px, pz};
                }
                boolean free = d < bd;
                for (double[] t : taken) free = free && (Math.abs(t[0] - px) >= (small ? STACK_SMALL - 1e-6 : STACK_DX) || Math.abs(t[1] - pz) >= STACK_DZ);
                if (free) {
                    bd = d;
                    best = new double[]{px, pz};
                }
            }
        }
        return best != null ? best : any != null ? any : new double[]{x, z};
    }

    // ------------------------------------------------------------------ 버튼·딜러 쪽

    /** 두 손 사이의 버튼 둘 (딜 · 지난 판 그대로): 크기와 z. */
    public static final double BTN_W = 0.285, BTN_D = 0.105;
    public static final double[] BTN_Z = {CARD_Z - 0.066, CARD_Z + 0.07};

    /** (x, z) 가 몇 번째 버튼 위인지 (아니면 -1). */
    public static int buttonAt(double x, double y, double z) {
        if (Math.abs(y - TOP) > 0.04 || Math.abs(x) > BTN_W / 2 + 0.01) return -1;
        for (int i = 0; i < BTN_Z.length; i++) if (Math.abs(z - BTN_Z[i]) <= BTN_D / 2 + 0.008) return i;
        return -1;
    }

    public static final double MOUTH_X = BlackjackTable.MOUTH_X, MOUTH_Y = BlackjackTable.MOUTH_Y, MOUTH_Z = BlackjackTable.MOUTH_Z;
    public static final double DISCARD_X = BlackjackTable.DISCARD_X, DISCARD_Z = BlackjackTable.DISCARD_Z;
    public static final double SNOW_X = BlackjackTable.SNOW_X, SNOW_Z = BlackjackTable.SNOW_Z;

    /** 전적판 (눈사람 왼쪽 뒤에 선 이젤): 좌우·높이, 앞면 z. */
    public static final double BOARD_X0 = -2.36, BOARD_X1 = -0.52, BOARD_Y0 = 1.03, BOARD_Y1 = 1.93, BOARD_Z = -0.93, BOARD_T = 0.04;

    public static boolean onBoard(double x, double y, double z) {
        return x >= BOARD_X0 - 0.03 && x <= BOARD_X1 + 0.03 && y >= BOARD_Y0 - 0.05 && z <= BOARD_Z + 0.05 && z >= BOARD_Z - BOARD_T - 0.06;
    }

    // ------------------------------------------------------------------ 충돌 상자·겉모습

    /** 다리 중심 {x, z} — 설치할 때 이 아래가 단단해야 한다 (눈사람·전적판 자리도). */
    public static final double[][] LEGS = {{-1.55, -0.22}, {1.55, -0.22}, {-0.78, 0.95}, {0.78, 0.95}, {SNOW_X, SNOW_Z}, {BOARD_X0 + 0.16, BOARD_Z}, {BOARD_X1 - 0.16, BOARD_Z}};
    public static final TableShape SHAPE = new TableShape(solid(), LEGS);

    public static final int FELT = CasinoStyle.FELT_BACCARAT, BLUE = 0xFF27508F, RED = 0xFF8E2A33, GREEN = 0xFF27704E;
    /** 칸마다 바탕색 (전적판의 동그라미도 같은 색 계열). */
    public static final int[] ZONE_COLOR = {BLUE, RED, GREEN, 0xFF1F4076, 0xFF74222A};

    public static final List<RouletteTable.Part> PARTS = buildParts();
    public static final List<RouletteTable.Part> HEAD = BlackjackTable.HEAD;

    private static List<double[]> solid() {
        // 상판·난간·다리·눈사람·슈·칩 받침은 블랙잭과 같고(규칙 안내판은 없다), 전적판이 뒤에 선다
        List<double[]> l = new ArrayList<>();
        for (double[] b : BlackjackTable.SOLID) if (!(b[0] == BlackjackTable.SIGN_X0 && b[1] == TOP)) l.add(b);
        boardSolid(l, BOARD_X0, BOARD_X1, BOARD_Y0, BOARD_Y1, BOARD_Z);
        return l;
    }

    private static List<RouletteTable.Part> buildParts() {
        List<RouletteTable.Part> l = new ArrayList<>(BlackjackTable.PARTS);
        // 블랙잭의 규칙 안내판은 뺀다
        l.removeIf(p -> p.x0() >= BlackjackTable.SIGN_X0 - 0.001 && p.x1() <= BlackjackTable.SIGN_X1 + 0.001 && p.z0() >= BlackjackTable.SIGN_Z0 - 0.001
                && p.z1() <= BlackjackTable.SIGN_Z1 + 0.001 && p.y0() >= TOP - 0.005);
        board(l, BOARD_X0, BOARD_X1, BOARD_Y0, BOARD_Y1, BOARD_Z);
        return l;
    }

    /** 이젤에 세운 검은 판 (다이사이·크랩스의 전광판도 같은 것): 두 다리, 금 테, 화면, 호랑가시와 눈. z 가 앞면. */
    static void board(List<RouletteTable.Part> l, double x0, double x1, double y0, double y1, double z) {
        for (double lx : new double[]{x0 + 0.16, x1 - 0.16}) {
            CasinoStyle.p(l, lx - 0.024, 0.04, z - BOARD_T - 0.052, lx + 0.024, y0 + 0.02, z - BOARD_T - 0.006, "jjan_plank", CasinoStyle.WALNUT);
            CasinoStyle.p(l, lx - 0.034, 0, z - BOARD_T - 0.064, lx + 0.034, 0.04, z - BOARD_T + 0.004, "jjan_wood", CasinoStyle.WALNUT_DARK);
        }
        CasinoStyle.p(l, x0 + 0.05, y0 - 0.03, z - BOARD_T - 0.01, x1 - 0.05, y0 + 0.002, z - 0.004, "jjan_plank", CasinoStyle.WALNUT_EDGE);
        CasinoStyle.p(l, x0, y0, z - BOARD_T, x1, y1, z - 0.008, "jjan_metal", CasinoStyle.GOLD);
        CasinoStyle.p(l, x0 + 0.018, y0 + 0.018, z - 0.009, x1 - 0.018, y1 - 0.018, z, "jjan_white", CasinoStyle.SCREEN);
        CasinoStyle.holly(l, x0 + 0.12, y1, z - 0.02, 1);
        CasinoStyle.snow(l, x1 - 0.62, y1, z - 0.038, x1 - 0.05, z - 0.01, 0.02);
    }

    /** 그 판의 충돌 상자: 판과 두 다리. */
    static void boardSolid(List<double[]> l, double x0, double x1, double y0, double y1, double z) {
        l.add(new double[]{x0, y0, z - BOARD_T, x1, y1, z});
        for (double x : new double[]{x0 + 0.16, x1 - 0.16}) l.add(new double[]{x - 0.03, 0, z - BOARD_T - 0.05, x + 0.03, y0, z});
    }
}
