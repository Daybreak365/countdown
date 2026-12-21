package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 크랩스 테이블의 모양 (서버·클라이언트·에셋 생성기 공용). 좌표는 테이블 로컬 블록 단위로, 원점은 기준(마스터) 칸의 바닥 중심,
 * 정면(플레이어 쪽)이 +Z, 보는 사람 오른쪽이 +X 다.
 *
 * 벽을 두른 긴 욕조 모양: 왼쪽 끝이 던지는 곳(주사위 자리), 오른쪽 끝이 고무 돌기가 박힌 튕김벽. 그 사이에 위에서부터 숫자 칸 여섯, 필드, 돈패스,
 * 그리고 앞을 지나 오른쪽 끝까지 감아 도는 패스 줄. 앞 난간은 서서 봐도 패스 줄이 가리지 않게 낮다. 뒤에는 눈사람과 전광판이 선다.
 */
public final class CrapsTable {
    private CrapsTable() {}

    public static final double PX = 1.0 / 32.0;
    public static final double TOP = 0.76, RAIL_TOP = 0.88, APRON_Y = 0.48;
    /** 가운데 z 와, 안쪽(펠트)·바깥쪽 {반폭 x, 반폭 z, 모서리 반지름}. */
    public static final double CZ = 0.05;
    private static final double[] IN = {2.1, 0.9, 0.16}, OUT = {2.42, 1.19, 0.42};
    public static final double FX0 = -2.125, FX1 = 2.125, FZ0 = CZ - 0.90625, FZ1 = CZ + 0.90625;
    /** 펠트 그림: 1px = 1/128 블록. */
    public static final int FELT_PPB = 128, FELT_W = 544, FELT_H = 232;

    // ------------------------------------------------------------------ 거는 칸

    private static final double[][] RECT = new double[CrapsRules.ZONES][];
    /** 패스 줄의 오른쪽 팔 {x0, z0, x1, z1} (RECT 의 앞줄과 이어진다). */
    public static final double[] PASS_ARM = {1.56, -0.80, 1.96, 0.88};

    static {
        RECT[CrapsRules.PASS] = new double[]{-1.49, 0.53, 1.96, 0.88};
        RECT[CrapsRules.DONT] = new double[]{-1.49, 0.24, 1.49, 0.475};
        RECT[CrapsRules.FIELD] = new double[]{-1.49, -0.155, 1.49, 0.195};
        for (int i = 0; i < 6; i++) RECT[CrapsRules.NUMBER + i] = new double[]{-1.49 + i * 0.4967 + 0.006, -0.80, -1.49 + (i + 1) * 0.4967 - 0.006, -0.20};
    }

    public static double[] rect(int zone) {
        return RECT[zone];
    }

    private static boolean in(double[] r, double x, double z) {
        return x >= r[0] && x <= r[2] && z >= r[1] && z <= r[3];
    }

    /** (x, z) 가 어느 거는 칸인지 (아니면 -1). */
    public static int zoneAt(double x, double z) {
        for (int i = 0; i < RECT.length; i++) if (in(RECT[i], x, z)) return i;
        return in(PASS_ARM, x, z) ? CrapsRules.PASS : -1;
    }

    public static int zoneAt(double x, double y, double z) {
        return Math.abs(y - TOP) > 0.04 ? -1 : zoneAt(x, z);
    }

    /** 칸에서 칩이 놓이는 부분: 인쇄한 이름·배수·포인트 표시를 되도록 가리지 않는다. */
    private static boolean chipArea(int zone, double x, double z) {
        if (zoneAt(x, z) != zone) return false;
        return switch (zone) {
            case CrapsRules.PASS -> x > -0.95 && (z > 0.62 || x > PASS_ARM[0]);
            case CrapsRules.DONT -> x > -0.9 && x < 0.62;
            case CrapsRules.FIELD -> z > 0.055;
            default -> z > -0.46;
        };
    }

    static double[] stackSpot(int zone, double x, double z, List<double[]> taken) {
        double[] r = RECT[zone];
        double[] area = zone == CrapsRules.PASS ? new double[]{r[0], PASS_ARM[1], r[2], r[3]} : r;
        return ChipSpots.freeSpot((a, b) -> chipArea(zone, a, b), area, x, z, taken);
    }

    /** 포인트 표시(ON)가 놓이는 자리 {x, z}: 그 숫자의 왼쪽. 포인트가 없으면 던지는 곳 위쪽. */
    public static double[] puck(int point) {
        int zone = CrapsRules.number(point);
        if (zone < 0) return new double[]{MAT_X, -0.69};
        return new double[]{RECT[zone][0] + 0.1, -0.69};
    }

    // ------------------------------------------------------------------ 던지는 곳과 주사위

    public static final double DIE = 0.12;
    /** 던지는 곳 (왼쪽 끝의 매트). */
    public static final double MAT_X = -1.79, MAT_X0 = -2.0, MAT_X1 = -1.58, MAT_Z0 = -0.80, MAT_Z1 = 0.88;
    /** 굴리기 전 주사위 둘이 놓인 자리 {x, z, 도는 각}. */
    public static final double[][] REST = {{MAT_X - 0.085, -0.03, 0.18}, {MAT_X + 0.085, 0.03, -0.3}};
    /** 쥐고 흔드는 손의 자리 {x, y, z}. */
    public static final double[] FIST = {MAT_X + 0.05, TOP + 0.44, 0.0};
    /** 튕김벽에 닿는 x (주사위 가운데). */
    public static final double WALL_X = IN[0] - 0.045 - DIE / 2;

    /** "지난 판 그대로" 버튼: 매트의 앞쪽. */
    public static final double BTN_W = 0.37, BTN_D = 0.12, BTN_Z = 0.74;

    public static boolean onButton(double x, double y, double z) {
        return Math.abs(y - TOP) <= 0.04 && Math.abs(x - MAT_X) <= BTN_W / 2 + 0.008 && Math.abs(z - BTN_Z) <= BTN_D / 2 + 0.01;
    }

    public static boolean onMat(double x, double y, double z) {
        return Math.abs(y - TOP) <= 0.04 && x >= MAT_X0 && x <= MAT_X1 && z >= MAT_Z0 && z <= MAT_Z1;
    }

    /** 던진 주사위 둘이 멈추는 자리 {x, z, 도는 각}: 튕김벽에서 되돌아온 곳 가운데 칩 더미(taken)를 피하는 자리. */
    static double[][] spots(Random rng, List<double[]> taken) {
        double[][] p = new double[CrapsRules.DICE][];
        for (int i = 0; i < p.length; i++) {
            double best = -1;
            for (int t = 0; t < 80; t++) {
                double x = 0.55 + rng.nextDouble() * 0.9, z = -0.62 + rng.nextDouble() * 1.0, near = 0.2;
                for (double[] c : taken) near = Math.min(near, Math.hypot(c[0] - x, c[1] - z));
                if (i > 0) near = Math.min(near, Math.hypot(p[0][0] - x, p[0][1] - z) - 0.05);
                if (near > best) {
                    best = near;
                    p[i] = new double[]{x, z, rng.nextDouble() * Math.PI * 2};
                }
                if (best >= 0.15) break;
            }
        }
        return p;
    }

    // ------------------------------------------------------------------ 눈사람·전광판·칩 받침

    public static final double SNOW_X = 0.35, SNOW_Z = -1.58;
    public static final double BOARD_X0 = -2.3, BOARD_X1 = -0.46, BOARD_Y0 = 1.08, BOARD_Y1 = 1.98, BOARD_Z = -1.42;
    /** 칩 받침(칩 교환소): 눈사람 앞 난간 위. */
    public static final double RACK_X0 = SNOW_X - 0.42, RACK_X1 = SNOW_X + 0.42, RACK_Z0 = -1.10, RACK_Z1 = -0.93, RACK_H = 0.04;

    public static boolean onSnowman(double x, double y, double z) {
        return y > TOP - 0.2 && Math.hypot(x - SNOW_X, z - SNOW_Z) < 0.42;
    }

    public static boolean onBoard(double x, double y, double z) {
        return x >= BOARD_X0 - 0.03 && x <= BOARD_X1 + 0.03 && y >= BOARD_Y0 - 0.05 && z <= BOARD_Z + 0.05 && z >= BOARD_Z - 0.1;
    }

    public static boolean onRack(double x, double y, double z) {
        return x >= RACK_X0 - 0.02 && x <= RACK_X1 + 0.02 && z >= RACK_Z0 - 0.03 && z <= RACK_Z1 + 0.03 && y > RAIL_TOP - 0.02 && y < RAIL_TOP + RACK_H + 0.05;
    }

    // ------------------------------------------------------------------ 둥근 네모 모양

    private static double[] grow(double[] s, double d) {
        return new double[]{s[0] + d, s[1] + d, Math.max(0, s[2] + d)};
    }

    /** 가운데에서 dz 떨어진 줄의 반폭 (모양 밖이면 -1). */
    private static double half(double[] s, double dz) {
        double k = Math.abs(dz);
        if (k >= s[1]) return -1;
        k -= s[1] - s[2];
        return k <= 0 ? s[0] : s[0] - s[2] + Math.sqrt(s[2] * s[2] - k * k);
    }

    /** 둥근 네모(inner 가 있으면 그 안은 뺀 고리)를 step 간격 줄로 나눈 상자들 {x0, z0, x1, z1}. 폭이 같은 줄은 하나로 잇는다. */
    static List<double[]> rows(double[] outer, double[] inner, double step) {
        List<double[]> out = new ArrayList<>();
        int n = (int) Math.ceil(outer[1] / step);
        double a0 = -2, b0 = -2, from = 0;
        for (int j = -n; j <= n; j++) {
            double mid = (j + 0.5) * step, a = j == n ? -1 : half(outer, mid), b = inner == null || j == n ? -1 : half(inner, mid);
            a = a < 0 ? -1 : Math.round(a / step) * step;
            b = b < 0 ? -1 : Math.round(b / step) * step;
            if (a == a0 && b == b0) continue;
            double z0 = CZ + from, z1 = CZ + j * step;
            if (a0 > 0 && b0 < 0) out.add(new double[]{-a0, z0, a0, z1});
            else if (a0 > b0 && b0 >= 0) {
                out.add(new double[]{-a0, z0, -b0, z1});
                out.add(new double[]{b0, z0, a0, z1});
            }
            a0 = a;
            b0 = b;
            from = j * step;
        }
        return out;
    }

    /** 아이템 모델이 쓰는 굵은 몸통과 난간. */
    public static List<double[]> bodyRows(double step) {
        return rows(grow(OUT, -0.05), null, step);
    }

    public static List<double[]> railRows(double step) {
        return rows(OUT, IN, step);
    }

    // ------------------------------------------------------------------ 충돌 상자·겉모습

    public static final double LEG = 0.1;
    private static final double[][] FEET = {{-1.75, -0.7}, {1.75, -0.7}, {-1.75, 0.8}, {1.75, 0.8}};
    /** 설치할 때 이 아래가 단단해야 한다 (다리, 눈사람, 전광판). */
    public static final double[][] LEGS = {FEET[0], FEET[1], FEET[2], FEET[3], {SNOW_X, SNOW_Z}, {BOARD_X0 + 0.16, BOARD_Z}, {BOARD_X1 - 0.16, BOARD_Z}};
    public static final TableShape SHAPE = new TableShape(solid(), LEGS);
    public static final int FELT = CasinoStyle.FELT_CRAPS, NUMBER_FELT = 0xFF2C4688, GREEN = BaccaratTable.GREEN, RED = 0xFF74222A, BLUE = BaccaratTable.BLUE, MAT = 0xFF1A2850;

    /** 칸의 바탕색. */
    public static int color(int zone) {
        return zone == CrapsRules.PASS ? BLUE : zone == CrapsRules.DONT ? RED : zone == CrapsRules.FIELD ? GREEN : NUMBER_FELT;
    }

    public static final List<RouletteTable.Part> PARTS = buildParts();
    public static final List<RouletteTable.Part> HEAD = BlackjackTable.snowmanHead(SNOW_X, SNOW_Z);

    private static List<double[]> solid() {
        List<double[]> l = new ArrayList<>();
        double s = 1.0 / 16;
        for (double[] r : rows(OUT, null, s)) l.add(new double[]{r[0], APRON_Y, r[1], r[2], TOP, r[3]});
        // 앞 난간의 판정은 보이는 것보다 낮게: 서서 볼 때 패스 줄과 버튼으로 가는 시선이 난간에 걸리지 않는다
        for (double[] r : rows(OUT, IN, s)) l.add(new double[]{r[0], TOP, r[1], r[2], r[1] > CZ + 0.6 ? TOP + 0.05 : RAIL_TOP, r[3]});
        for (double[] g : FEET) l.add(new double[]{g[0] - LEG, 0, g[1] - LEG, g[0] + LEG, APRON_Y, g[1] + LEG});
        l.add(new double[]{SNOW_X - 0.34, 0, SNOW_Z - 0.34, SNOW_X + 0.34, BlackjackTable.HAT_TOP, SNOW_Z + 0.32});
        l.add(new double[]{RACK_X0, RAIL_TOP, RACK_Z0, RACK_X1, RAIL_TOP + RACK_H, RACK_Z1});
        BaccaratTable.boardSolid(l, BOARD_X0, BOARD_X1, BOARD_Y0, BOARD_Y1, BOARD_Z);
        return l;
    }

    private static void ring(List<RouletteTable.Part> l, double[] outer, double[] inner, double y0, double y1, String tex, int color) {
        for (double[] r : rows(outer, inner, PX)) CasinoStyle.p(l, r[0], y0, r[1], r[2], y1, r[3], tex, color);
    }

    private static List<RouletteTable.Part> buildParts() {
        List<RouletteTable.Part> l = new ArrayList<>();
        String wood = "jjan_wood", plank = "jjan_plank", metal = "jjan_metal", cloth = "jjan_fabric";
        for (double[] g : FEET) {
            CasinoStyle.p(l, g[0] - LEG - 0.03, 0, g[1] - LEG - 0.03, g[0] + LEG + 0.03, 0.06, g[1] + LEG + 0.03, wood, CasinoStyle.WALNUT_DARK);
            CasinoStyle.p(l, g[0] - LEG, 0.06, g[1] - LEG, g[0] + LEG, APRON_Y, g[1] + LEG, plank, CasinoStyle.WALNUT);
            CasinoStyle.p(l, g[0] - LEG - 0.006, 0.36, g[1] - LEG - 0.006, g[0] + LEG + 0.006, 0.39, g[1] + LEG + 0.006, metal, CasinoStyle.GOLD);
        }
        // 몸통: 짙은 나무, 아래위로 금 띠
        ring(l, grow(OUT, -0.05), null, APRON_Y, TOP - 0.006, plank, CasinoStyle.WALNUT_DARK);
        ring(l, grow(OUT, -0.05), IN, TOP - 0.006, RAIL_TOP - 0.06, plank, CasinoStyle.WALNUT);
        ring(l, grow(OUT, -0.03), grow(OUT, -0.09), APRON_Y, APRON_Y + 0.032, metal, CasinoStyle.GOLD_DARK);
        ring(l, grow(OUT, -0.03), grow(OUT, -0.09), RAIL_TOP - 0.085, RAIL_TOP - 0.06, metal, CasinoStyle.GOLD);
        // 안벽: 펠트와 같은 천, 위에 금 턱
        ring(l, IN, grow(IN, -0.03), TOP - 0.002, RAIL_TOP - 0.05, cloth, 0xFF1B2A57);
        ring(l, grow(IN, 0.012), grow(IN, -0.04), RAIL_TOP - 0.05, RAIL_TOP - 0.032, metal, CasinoStyle.GOLD);
        // 난간: 가죽 세 단, 가운데에 칩을 꽂는 홈처럼 짙은 나무 줄
        ring(l, OUT, grow(IN, 0.012), RAIL_TOP - 0.06, RAIL_TOP - 0.02, cloth, CasinoStyle.LEATHER_DARK);
        ring(l, grow(OUT, -0.02), grow(IN, 0.03), RAIL_TOP - 0.02, RAIL_TOP - 0.004, cloth, CasinoStyle.LEATHER);
        ring(l, grow(OUT, -0.05), grow(IN, 0.17), RAIL_TOP - 0.004, RAIL_TOP + 0.01, cloth, CasinoStyle.LEATHER_HI);
        ring(l, grow(IN, 0.155), grow(IN, 0.055), RAIL_TOP - 0.004, RAIL_TOP - 0.001, wood, CasinoStyle.WALNUT_DARK);
        // 양 끝 안벽에 박힌 고무 돌기 (다이아몬드 돌기를 복셀로)
        double in = IN[0] - 0.03;
        for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 16; i++) for (int j = 0; j < 2; j++) {
            double z = CZ + (i - 7.5) * 0.095, y = TOP + 0.034 + j * 0.05;
            CasinoStyle.p(l, s * in, y - 0.02, z - 0.032, s * (in - 0.018), y + 0.02, z + 0.032, "jjan_white", CasinoStyle.FELT_ROULETTE);
            CasinoStyle.p(l, s * (in - 0.018), y - 0.01, z - 0.016, s * (in - 0.032), y + 0.01, z + 0.016, "jjan_white", 0xFF3F6FA6);
        }
        // 앞판에 금 상감 눈송이 셋
        for (double x : new double[]{-1.2, 0, 1.2}) flake(l, x, 0.655, CZ + OUT[1] - 0.05);
        // 칩 받침 (눈사람 앞 난간 위)
        rack(l);
        for (double[] s : new double[][]{{-2.08, -1.06}, {1.9, -1.06}}) CasinoStyle.snow(l, s[0], RAIL_TOP + 0.008, s[1], s[0] + 0.24, s[1] + 0.13, 0.024);
        CasinoStyle.holly(l, 1.62, RAIL_TOP + 0.01, -1.0, 1);
        BaccaratTable.board(l, BOARD_X0, BOARD_X1, BOARD_Y0, BOARD_Y1, BOARD_Z);
        BlackjackTable.snowmanBody(l, SNOW_X, SNOW_Z);
        return l;
    }

    /** 앞면에 붙은 금 눈송이: 가로세로 막대와 네 귀퉁이 점. */
    private static void flake(List<RouletteTable.Part> l, double x, double y, double z) {
        CasinoStyle.p(l, x - 0.056, y - 0.007, z, x + 0.056, y + 0.007, z + 0.006, "jjan_metal", CasinoStyle.GOLD);
        CasinoStyle.p(l, x - 0.007, y - 0.056, z, x + 0.007, y + 0.056, z + 0.006, "jjan_metal", CasinoStyle.GOLD);
        for (int a = -1; a <= 1; a += 2) for (int b = -1; b <= 1; b += 2) for (int k = 1; k <= 2; k++)
            CasinoStyle.p(l, x + a * 0.017 * k - 0.008, y + b * 0.017 * k - 0.008, z, x + a * 0.017 * k + 0.008, y + b * 0.017 * k + 0.008, z + 0.005, "jjan_metal", CasinoStyle.GOLD);
    }

    private static void rack(List<RouletteTable.Part> l) {
        double y = RAIL_TOP + 0.01, y1 = RAIL_TOP + RACK_H;
        CasinoStyle.p(l, RACK_X0, y - 0.004, RACK_Z0, RACK_X1, y + 0.006, RACK_Z1, "jjan_plank", CasinoStyle.WALNUT_DARK);
        CasinoStyle.p(l, RACK_X0, y + 0.006, RACK_Z0, RACK_X1, y1, RACK_Z0 + 0.012, "jjan_plank", CasinoStyle.WALNUT_EDGE);
        CasinoStyle.p(l, RACK_X0, y + 0.006, RACK_Z1 - 0.012, RACK_X1, y1, RACK_Z1, "jjan_plank", CasinoStyle.WALNUT_EDGE);
        for (double x : new double[]{RACK_X0, RACK_X1 - 0.012}) CasinoStyle.p(l, x, y + 0.006, RACK_Z0, x + 0.012, y1, RACK_Z1, "jjan_plank", CasinoStyle.WALNUT_EDGE);
        int n = 8;
        double w = (RACK_X1 - RACK_X0 - 0.024) / n;
        for (int k = 0; k < n; k++) {
            int t = 4 - k / 2 - (k > 5 ? 1 : 0);
            double x0 = RACK_X0 + 0.012 + k * w + 0.006, x1 = x0 + w - 0.012;
            CasinoStyle.p(l, x0, y + 0.006, RACK_Z0 + 0.018, x1, y + 0.026, RACK_Z1 - 0.018, "jjan_white", 0xFF000000 | CasinoChips.BODY[t]);
            for (double z = RACK_Z0 + 0.03; z < RACK_Z1 - 0.03; z += 0.024)
                CasinoStyle.p(l, x0 - 0.0005, y + 0.014, z, x1 + 0.0005, y + 0.0265, z + 0.006, "jjan_white", 0xFF000000 | CasinoChips.SPOT[t]);
        }
    }
}
