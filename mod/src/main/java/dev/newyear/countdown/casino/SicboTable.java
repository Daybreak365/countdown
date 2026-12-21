package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.List;

/**
 * 다이사이 테이블의 모양 (서버·클라이언트·에셋 생성기 공용). 좌표는 테이블 로컬 블록 단위로, 원점은 기준(마스터) 칸의 바닥 중심,
 * 정면(플레이어 쪽)이 +Z, 보는 사람 오른쪽이 +X 다.
 *
 * 바카라와 같은 반달 상판·눈사람·전광판에, 카드 대신 가운데 안쪽에 뚜껑 덮은 주사위 통이 놓인다. 칸은 왼쪽 소, 오른쪽 대, 그 사이 트리플,
 * 아래로 합계 4 ~ 17, 숫자 하나 1 ~ 6.
 */
public final class SicboTable {
    private SicboTable() {}

    public static final double TOP = BlackjackTable.TOP, ZB = BlackjackTable.ZB;
    public static final double SNOW_X = BlackjackTable.SNOW_X, SNOW_Z = BlackjackTable.SNOW_Z;
    public static final double BOARD_X0 = BaccaratTable.BOARD_X0, BOARD_X1 = BaccaratTable.BOARD_X1, BOARD_Y0 = BaccaratTable.BOARD_Y0, BOARD_Y1 = BaccaratTable.BOARD_Y1, BOARD_Z = BaccaratTable.BOARD_Z;
    /** 펠트 그림: 1px = 1/128 블록 (칸마다 숫자가 들어간다). */
    public static final int FELT_PPB = 128, FELT_W = BlackjackTable.FELT_W * 2, FELT_H = BlackjackTable.FELT_H * 2;
    /** 칸이 끝나는 타원 비율 (바카라와 같은 금 줄). */
    public static final double ZONE_E = BaccaratTable.ZONE_E;

    // ------------------------------------------------------------------ 거는 칸

    /** 소·대의 안쪽·바깥쪽 x 와 위·아래 z. */
    public static final double BIG_X0 = 1.06, BIG_X1 = 2.0, BIG_Z0 = -0.30, BIG_Z1 = 0.235;
    /** 펠트 그림의 한 점: 작은 칸은 여기에 맞춰야 숫자가 칸 한가운데 온다. */
    private static final double PX = 1.0 / FELT_PPB;
    private static final double[][] RECT = new double[SicboRules.ZONES][];

    static {
        RECT[SicboRules.SMALL] = new double[]{-BIG_X1, BIG_Z0, -BIG_X0, BIG_Z1};
        RECT[SicboRules.BIG] = new double[]{BIG_X0, BIG_Z0, BIG_X1, BIG_Z1};
        RECT[SicboRules.ANY] = new double[]{-1.0, 0.07, 1.0, 0.235};
        for (int i = 0; i < 6; i++) {
            int t = i < 3 ? -128 + i * 29 : 41 + (i - 3) * 29, s = -108 + i * 36;
            RECT[SicboRules.TRIPLE + i] = new double[]{t * PX, -0.30, (t + 28) * PX, 0.035};
            RECT[SicboRules.SINGLE + i] = new double[]{s * PX, 0.68, (s + 35) * PX, 0.905};
        }
        for (int i = 0; i < 14; i++) RECT[SicboRules.TOTAL + i] = new double[]{(-182 + i * 26) * PX, 0.27, (-157 + i * 26) * PX, 0.65};
    }

    /** 칸의 네모 {x0, z0, x1, z1} (소·대의 바깥쪽은 타원으로 더 잘린다). */
    public static double[] rect(int zone) {
        return RECT[zone];
    }

    /** (x, z) 가 금 줄 타원의 어디쯤인지 (ZONE_E 가 줄). */
    public static double edge(double x, double z) {
        double u = x / BlackjackTable.A_IN, v = (z - ZB) / BlackjackTable.B_IN;
        return Math.sqrt(u * u + v * v);
    }

    /** (x, z) 가 어느 거는 칸인지 (아니면 -1). */
    public static int zoneAt(double x, double z) {
        if (edge(x, z) > ZONE_E) return -1;
        for (int i = 0; i < RECT.length; i++) if (x >= RECT[i][0] && x <= RECT[i][2] && z >= RECT[i][1] && z <= RECT[i][3]) return i;
        return -1;
    }

    public static int zoneAt(double x, double y, double z) {
        return Math.abs(y - TOP) > 0.04 ? -1 : zoneAt(x, z);
    }

    /** 칸에서 칩이 놓이는 부분: 인쇄한 이름과 배수를 되도록 가리지 않는다. */
    private static boolean chipArea(int zone, double x, double z) {
        if (zoneAt(x, z) != zone) return false;
        double[] r = RECT[zone];
        if (zone == SicboRules.ANY) return Math.abs(x) > 0.44;
        if (zone < SicboRules.TRIPLE) return z > -0.01;
        if (zone < SicboRules.TOTAL) return z > -0.155;
        return zone < SicboRules.SINGLE ? z > 0.395 : x > r[0] + 0.12;
    }

    static double[] stackSpot(int zone, double x, double z, List<double[]> taken) {
        double[] r = RECT[zone];
        if (zone >= SicboRules.TRIPLE) {
            // 작은 칸은 귀퉁이부터 채워야 두 사람의 칩이 겹치지 않는다
            x = x < (r[0] + r[2]) / 2 ? r[0] : r[2];
            z = z < (r[1] + r[3]) / 2 ? r[1] : r[3];
            double e = ChipSpots.STACK_R + 1e-6, x0 = zone < SicboRules.SINGLE ? r[0] : r[0] + 0.12;
            double z0 = zone < SicboRules.TOTAL ? -0.155 : zone < SicboRules.SINGLE ? 0.395 : r[1];
            r = new double[]{x0 + e, z0 + e, r[2] - e, r[3] - e};
        }
        return ChipSpots.freeSpot((a, b) -> chipArea(zone, a, b), r, x, z, taken);
    }

    // ------------------------------------------------------------------ 주사위 통·버튼

    /** 주사위 통: 가운데, 반지름, 받침 높이, 뚜껑 높이. */
    public static final double CUP_X = 0, CUP_Z = -0.14, CUP_R = 0.2, TRAY_H = 0.052, LID_H = 0.23;
    public static final double DIE = 0.088;
    /** 통 안에서 주사위가 놓이는 자리 (가운데에서 {x, z}). */
    public static final double[][] DIE_AT = {{-0.072, 0.045}, {0.072, 0.04}, {0.0, -0.068}};
    /** 뚜껑을 들어 두는 자리 {x, y, z} (바닥 가운데). */
    public static final double[] LID_AWAY = {0.5, TOP + 0.36, -0.72};

    public static boolean onCup(double x, double y, double z) {
        return Math.hypot(x - CUP_X, z - CUP_Z) < CUP_R + 0.02 && y > TOP - 0.02 && y < TOP + TRAY_H + LID_H + 0.12;
    }

    /** 버튼 둘 (시작 · 지난 판 그대로): 딜러의 칩 받침 양옆. */
    public static final double BTN_W = 0.42, BTN_D = 0.12, BTN_Z = -0.425;
    public static final double[] BTN_X = {0.86, -0.86};

    /** (x, z) 가 몇 번째 버튼 위인지 (아니면 -1). */
    public static int buttonAt(double x, double y, double z) {
        if (Math.abs(y - TOP) > 0.04 || Math.abs(z - BTN_Z) > BTN_D / 2 + 0.008) return -1;
        for (int i = 0; i < BTN_X.length; i++) if (Math.abs(x - BTN_X[i]) <= BTN_W / 2 + 0.008) return i;
        return -1;
    }

    // ------------------------------------------------------------------ 충돌 상자·겉모습

    public static final double[][] LEGS = BaccaratTable.LEGS;
    public static final TableShape SHAPE = new TableShape(solid(), LEGS);
    public static final int FELT = CasinoStyle.FELT_SICBO, BLUE = BaccaratTable.BLUE, RED = BaccaratTable.RED, GREEN = BaccaratTable.GREEN, PLUM = 0xFF5E2C52, DARK = 0xFF35182E;
    private static final int LACQUER = 0xFF8E1F2B, LACQUER_HI = 0xFFA52B36, LACQUER_DARK = 0xFF741823;

    /** 칸의 바탕색. */
    public static int color(int zone) {
        return zone == SicboRules.SMALL ? BLUE : zone == SicboRules.BIG ? RED : zone == SicboRules.ANY ? GREEN : zone >= SicboRules.TOTAL && zone < SicboRules.SINGLE ? DARK : PLUM;
    }

    public static final List<RouletteTable.Part> PARTS = buildParts();
    public static final List<RouletteTable.Part> HEAD = BlackjackTable.HEAD;
    /** 주사위 통의 받침과 뚜껑 (원점 = 통 바닥 가운데, 뚜껑은 뚜껑 바닥 가운데). 흔들 때는 함께 들린다. */
    public static final List<RouletteTable.Part> TRAY = tray(), LID = lid();

    private static boolean shoeOrDiscard(double x0, double x1, double z1) {
        return x0 >= BlackjackTable.SHOE_X0 - 0.01 && x1 <= BlackjackTable.SHOE_X1 + 0.01 && z1 <= BlackjackTable.SHOE_Z1 + 0.01
                || x0 >= BlackjackTable.DISCARD_X - 0.12 && x1 <= BlackjackTable.DISCARD_X + 0.12 && z1 <= BlackjackTable.DISCARD_Z + 0.15;
    }

    private static List<double[]> solid() {
        List<double[]> l = new ArrayList<>();
        for (double[] b : BlackjackTable.SOLID) if (!(b[1] == TOP && (b[0] == BlackjackTable.SIGN_X0 || b[0] == BlackjackTable.SHOE_X0))) l.add(b);
        BaccaratTable.boardSolid(l, BOARD_X0, BOARD_X1, BOARD_Y0, BOARD_Y1, BOARD_Z);
        double r = CUP_R * 0.72;
        l.add(new double[]{CUP_X - CUP_R, TOP, CUP_Z - r, CUP_X + CUP_R, TOP + TRAY_H + LID_H * 0.8, CUP_Z + r});
        l.add(new double[]{CUP_X - r, TOP, CUP_Z - CUP_R, CUP_X + r, TOP + TRAY_H + LID_H * 0.8, CUP_Z + CUP_R});
        return l;
    }

    private static List<RouletteTable.Part> buildParts() {
        // 바카라에서 카드 슈와 버린 카드 통만 뺀다
        List<RouletteTable.Part> l = new ArrayList<>(BaccaratTable.PARTS);
        l.removeIf(p -> p.y0() >= TOP - 0.005 && p.z0() >= ZB - 0.001 && shoeOrDiscard(p.x0(), p.x1(), p.z1()));
        return l;
    }

    private static void ring(List<RouletteTable.Part> l, double r, double in, double y0, double y1, String tex, int color) {
        for (double[] b : PokerTable.eRows(r, r, in, in, 1.0 / 48)) CasinoStyle.p(l, b[0], y0, b[1], b[2], y1, b[3], tex, color);
    }

    private static List<RouletteTable.Part> tray() {
        List<RouletteTable.Part> l = new ArrayList<>();
        ring(l, CUP_R, 0, 0.001, 0.018, "jjan_metal", CasinoStyle.GOLD_DARK);
        ring(l, CUP_R - 0.012, 0, 0.018, TRAY_H - 0.004, "jjan_wood", CasinoStyle.WALNUT);
        ring(l, CUP_R - 0.03, 0, TRAY_H - 0.004, TRAY_H, "jjan_fabric", 0xFF7E2432);
        return l;
    }

    /** 붉은 옻칠 뚜껑: 금 테 둘, 위로 갈수록 둥글게 좁아지고 눈 덮인 금 꼭지가 달렸다. 속은 비었다. */
    private static List<RouletteTable.Part> lid() {
        List<RouletteTable.Part> l = new ArrayList<>();
        double[] r = {0.172, 0.172, 0.172, 0.168, 0.16, 0.147, 0.126, 0.096, 0.055};
        double h = LID_H / r.length;
        for (int i = 0; i < r.length; i++) {
            boolean gold = i == 0 || i == 4;
            // 안쪽은 위 층의 벽이 받쳐 틈이 없을 만큼만 판다
            double in = i + 1 >= r.length ? 0 : Math.max(0, r[i + 1] - 0.024);
            ring(l, r[i] + (gold ? 0.005 : 0), in, i * h, (i + 1) * h, gold ? "jjan_metal" : "jjan_white", gold ? CasinoStyle.GOLD : i < 4 ? LACQUER : i < 7 ? LACQUER_HI : LACQUER_DARK);
        }
        CasinoStyle.p(l, -0.024, LID_H, -0.024, 0.024, LID_H + 0.026, 0.024, "jjan_metal", CasinoStyle.GOLD);
        CasinoStyle.p(l, -0.038, LID_H + 0.026, -0.038, 0.038, LID_H + 0.062, 0.038, "jjan_fabric", CasinoStyle.SNOW);
        return l;
    }
}
