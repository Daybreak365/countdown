package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.List;

/**
 * 불꽃 크래시 기계의 모양 (서버·클라이언트·에셋 생성기 공용). 원점은 가운데 칸 바닥 중심, 정면이 +Z.
 *
 * 아래부터: 호두나무 둥근 몸통(네 방향에 지난 결과판) → 칩을 놓는 가죽 난간 → 눈 덮인 작은 항구 마을이 든 유리 돔(금 살 열둘)
 * → 금 고리 → 사방에서 보이는 배수 전광판. 둥글어서 어느 쪽에 서도 똑같이 걸고 볼 수 있다.
 */
public final class CrashTable {
    private CrashTable() {}

    /** 난간 윗면(칩 자리)과 바깥·안쪽 반지름, 몸통 반지름. */
    public static final double TOP = 0.96, R_OUT = 1.42, R_IN = 1.10, R_BODY = 1.30, CHIP_R = 1.26;
    /** 유리 돔: 반지름, 원통이 끝나는 높이, 둥근 천장의 높이, 꼭대기 금 고리의 아래. */
    public static final double GLASS_R = 1.05, WALL_Y = 2.34, CAP_H = 0.78, RING_Y = 3.08;
    /** 마을의 땅 높이. */
    public static final double GROUND = 1.0;
    /** 배수 전광판: 반폭, 아래·위. */
    public static final double SIGN = 0.56, SIGN_Y0 = 3.22, SIGN_Y1 = 3.72;
    /** 몸통 네 면의 결과판: 반폭, 아래·위, 앞면까지의 거리. */
    public static final double PANEL = 0.62, PANEL_Y0 = 0.24, PANEL_Y1 = 0.70, PANEL_Z = 1.345;
    /** 불꽃이 쏘아 올려지는 곳과 다 올라가 머무는 높이. */
    public static final double LAUNCH_X = 0, LAUNCH_Z = 0, LAUNCH_Y = GROUND + 0.1, HOVER_Y = 2.2;
    /** 진짜 불꽃을 줄이는 배율. */
    public static final double SCALE = 1 / 40.0;

    /** 피날레에서 이어 터지는 때 (터진 뒤 틱). */
    public static final int[] FINALE = {0, 10, 18, 28, 40, 52, 68};

    public static final int NONE = 0, RAIL = 1, GLASS = 2, PANELS = 3;

    /** t 틱 날아간 불꽃의 높이: 빠르게 올라 돔 위쪽에 머물고, 그 뒤로는 별이 아래로 흐른다. */
    public static double rocketY(double t) {
        return LAUNCH_Y + (HOVER_Y - LAUNCH_Y) * (1 - Math.exp(-Math.max(0, t) / 55));
    }

    /** 누른 곳. */
    public static int zone(double x, double y, double z) {
        double r = Math.hypot(x, z);
        if (y > SIGN_Y0 - 0.1 || r < R_IN - 0.01 && y > TOP - 0.02) return GLASS;
        return y > 0.82 ? RAIL : PANELS;
    }

    /** 난간에서 새 칩 더미가 놓일 자리: 누른 쪽에서 가장 가까운 빈자리. */
    static double[] stackSpot(double x, double z, List<double[]> taken) {
        double a = Math.atan2(x, z), step = 2 * Math.asin(ChipSpots.STACK_GAP / 2 / CHIP_R) / 2;
        int n = (int) (Math.PI / step);
        for (int i = 0; i <= n; i++) for (int s = 1; s >= -1; s -= 2) {
            double b = a + s * i * step, px = Math.sin(b) * CHIP_R, pz = Math.cos(b) * CHIP_R;
            boolean free = true;
            for (double[] t : taken) free &= Math.hypot(t[0] - px, t[1] - pz) >= ChipSpots.STACK_GAP - 1e-6;
            if (free) return new double[]{px, pz};
        }
        return new double[]{Math.sin(a) * CHIP_R, Math.cos(a) * CHIP_R};
    }

    // ------------------------------------------------------------------ 충돌 상자·겉모습

    public static final TableShape SHAPE = new TableShape(solid(), new double[][]{{0, 0}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}});
    public static final List<RouletteTable.Part> PARTS = parts();
    /** 마을 가운데 스스로 빛나는 것 (창문·등대 불빛). */
    public static final List<RouletteTable.Part> LIGHTS = new ArrayList<>();
    /** 마을 (불꽃 빛을 받아 밝아진다). */
    public static final List<RouletteTable.Part> VILLAGE = village();

    private static void rows(List<double[]> l, double r, double in, double y0, double y1) {
        for (double[] b : PokerTable.eRows(r, r, in, in, 1.0 / 8)) l.add(new double[]{Math.max(b[0], -1.5), y0, Math.max(b[1], -1.5), Math.min(b[2], 1.5), y1, Math.min(b[3], 1.5)});
    }

    private static List<double[]> solid() {
        List<double[]> l = new ArrayList<>();
        rows(l, R_OUT, 0, 0, TOP);
        rows(l, GLASS_R, 0, TOP, WALL_Y);
        rows(l, 0.86, 0, WALL_Y, WALL_Y + 0.4);
        rows(l, 0.5, 0, WALL_Y + 0.4, SIGN_Y0);
        l.add(new double[]{-SIGN, SIGN_Y0, -SIGN, SIGN, SIGN_Y1 + 0.06, SIGN});
        return l;
    }

    private static void p(List<RouletteTable.Part> l, double x0, double y0, double z0, double x1, double y1, double z1, String tex, int color) {
        CasinoStyle.p(l, x0, y0, z0, x1, y1, z1, tex, color);
    }

    private static void ring(List<RouletteTable.Part> l, double r, double in, double y0, double y1, String tex, int color) {
        for (double[] b : PokerTable.eRows(r, r, in, in, 1.0 / 32)) p(l, b[0], y0, b[1], b[2], y1, b[3], tex, color);
    }

    private static List<RouletteTable.Part> parts() {
        List<RouletteTable.Part> l = new ArrayList<>();
        ring(l, R_BODY + 0.05, 0, 0, 0.09, "jjan_wood", CasinoStyle.WALNUT_DARK);
        ring(l, R_BODY + 0.02, 0, 0.09, 0.115, "jjan_metal", CasinoStyle.GOLD_DARK);
        ring(l, R_BODY, 0, 0.115, 0.79, "jjan_plank", CasinoStyle.WALNUT);
        ring(l, R_BODY + 0.03, 0, 0.79, 0.82, "jjan_metal", CasinoStyle.GOLD);
        // 난간: 아래는 호두나무, 위는 가죽, 바깥·안쪽에 금 테
        ring(l, R_OUT - 0.02, 0, 0.82, 0.88, "jjan_plank", CasinoStyle.WALNUT_EDGE);
        ring(l, R_OUT, R_IN, 0.88, TOP, "jjan_fabric", CasinoStyle.LEATHER);
        ring(l, R_OUT, R_OUT - 0.03, TOP, TOP + 0.008, "jjan_metal", CasinoStyle.GOLD);
        ring(l, R_IN, GLASS_R - 0.03, 0.88, TOP + 0.03, "jjan_metal", CasinoStyle.GOLD);
        // 돔 위: 금 고리와 전광판 받침
        ring(l, 0.30, 0, RING_Y, RING_Y + 0.05, "jjan_metal", CasinoStyle.GOLD);
        ring(l, 0.20, 0, RING_Y + 0.05, SIGN_Y0, "jjan_plank", CasinoStyle.WALNUT);
        double s = SIGN;
        p(l, -s, SIGN_Y0, -s, s, SIGN_Y0 + 0.04, s, "jjan_metal", CasinoStyle.GOLD);
        p(l, -s + 0.03, SIGN_Y0 + 0.04, -s + 0.03, s - 0.03, SIGN_Y1 - 0.04, s - 0.03, "jjan_white", CasinoStyle.SCREEN);
        p(l, -s, SIGN_Y1 - 0.04, -s, s, SIGN_Y1, s, "jjan_metal", CasinoStyle.GOLD);
        for (int a = -1; a <= 1; a += 2) for (int b = -1; b <= 1; b += 2)
            p(l, a * s, SIGN_Y0 + 0.04, b * s, a * (s - 0.045), SIGN_Y1 - 0.04, b * (s - 0.045), "jjan_metal", CasinoStyle.GOLD);
        CasinoStyle.snow(l, -s + 0.05, SIGN_Y1, -s + 0.05, s - 0.05, s - 0.05, 0.045);
        // 몸통 네 면의 결과판 자리 (앞·뒤·양옆)
        for (int k = 0; k < 4; k++) {
            box(l, k, -PANEL - 0.04, PANEL_Y0 - 0.04, 1.1, PANEL + 0.04, PANEL_Y1 + 0.04, PANEL_Z - 0.012, "jjan_metal", CasinoStyle.GOLD);
            box(l, k, -PANEL, PANEL_Y0, 1.1, PANEL, PANEL_Y1, PANEL_Z, "jjan_white", CasinoStyle.SCREEN);
        }
        return List.copyOf(l);
    }

    /** 앞면 기준으로 적은 상자를 k × 90° 돌려 놓는다. */
    private static void box(List<RouletteTable.Part> l, int k, double x0, double y0, double z0, double x1, double y1, double z1, String tex, int color) {
        double[] a = turn(k, x0, z0), b = turn(k, x1, z1);
        p(l, a[0], y0, a[1], b[0], y1, b[1], tex, color);
    }

    static double[] turn(int k, double x, double z) {
        return switch (k) {
            case 0 -> new double[]{x, z};
            case 1 -> new double[]{z, -x};
            case 2 -> new double[]{-x, -z};
            default -> new double[]{-z, x};
        };
    }

    // ------------------------------------------------------------------ 마을

    private static final int WALL = 0xFFE9DCC3, WALL2 = 0xFFC7A98A, WALL3 = 0xFFB9C7CF, ROOF = 0xFF8C3B34, ROOF2 = 0xFF3F5570, WINDOW = 0xFFFFD98A, SEA = 0xFF274B66, FLOE = 0xFFCFE6F2;

    private static List<RouletteTable.Part> village() {
        List<RouletteTable.Part> l = new ArrayList<>();
        double g = GROUND, in = GLASS_R - 0.035;
        // 바다와, 초승달 모양 눈밭 (뒤쪽이 언덕)
        ring(l, in, 0, 0.93, g - 0.012, "jjan_white", SEA);
        double c = 1.0 / 32;
        for (double[] b : PokerTable.eRows(in, in, 0, 0, c)) {
            double from = b[0], was = Double.NaN;
            for (double x = b[0]; x <= b[2] + 1e-6; x += c) {
                double h = x < b[2] - 1e-6 ? ground(x + c / 2, b[1] + c / 2) : Double.NaN;
                if (h == was) continue;
                // 높이가 같은 칸은 한 줄로 잇는다
                if (was >= 0) p(l, from, 0.95, b[1], x, g + was, b[3], "jjan_fabric", CasinoStyle.SNOW);
                else if (was == -1) p(l, from, g - 0.012, b[1], x, g - 0.004, b[3], "jjan_white", FLOE);
                from = x;
                was = h;
            }
        }
        // 쏘아 올리는 광장: 돌바닥과 발사통
        ring(l, 0.13, 0, g, g + 0.008, "jjan_white", 0xFF8C8F98);
        p(l, -0.022, g + 0.008, -0.022, 0.022, g + 0.07, 0.022, "jjan_metal", 0xFF4A4F5A);
        // 집들 {x, z, 폭, 깊이, 벽 높이, 벽색, 지붕색}
        double[][] house = {{-0.42, -0.12, 0.15, 0.12, 0.09, WALL, ROOF}, {-0.66, -0.02, 0.12, 0.13, 0.07, WALL2, ROOF2}, {-0.30, -0.36, 0.13, 0.12, 0.12, WALL3, ROOF},
                {-0.56, -0.34, 0.14, 0.11, 0.08, WALL, ROOF2}, {0.36, -0.14, 0.13, 0.14, 0.10, WALL2, ROOF}, {0.60, -0.10, 0.14, 0.12, 0.08, WALL, ROOF2},
                {0.24, -0.40, 0.14, 0.12, 0.09, WALL, ROOF}, {0.50, -0.38, 0.12, 0.13, 0.13, WALL3, ROOF2}, {0.0, -0.52, 0.18, 0.13, 0.10, WALL2, ROOF},
                {-0.24, 0.12, 0.12, 0.10, 0.07, WALL3, ROOF}, {0.30, 0.10, 0.12, 0.10, 0.07, WALL, ROOF2}};
        for (double[] h : house) house(l, h[0], h[1], h[2], h[3], h[4], (int) h[5], (int) h[6]);
        // 나무: 눈 얹은 가문비
        double[][] tree = {{-0.80, -0.30}, {-0.72, -0.46}, {-0.50, -0.58}, {-0.20, -0.66}, {0.22, -0.68}, {0.44, -0.60}, {0.70, -0.42}, {0.82, -0.22}, {0.10, -0.80}, {-0.36, -0.76}, {0.14, -0.30}, {-0.14, -0.28}};
        for (double[] t : tree) {
            double y = g + hill(t[0], t[1]);
            p(l, t[0] - 0.007, y - 0.02, t[1] - 0.007, t[0] + 0.007, y + 0.03, t[1] + 0.007, "jjan_wood", CasinoStyle.WALNUT_EDGE);
            for (int k = 0; k < 4; k++) {
                double r = 0.042 - k * 0.010, y0 = y + 0.025 + k * 0.03;
                p(l, t[0] - r, y0, t[1] - r, t[0] + r, y0 + 0.022, t[1] + r, "jjan_fabric", 0xFF2C5A41);
                p(l, t[0] - r + 0.004, y0 + 0.022, t[1] - r + 0.004, t[0] + r - 0.004, y0 + 0.03, t[1] + r - 0.004, "jjan_fabric", CasinoStyle.SNOW);
            }
        }
        // 부두와 등대, 배 두 척
        p(l, -0.04, g - 0.006, 0.26, 0.04, g + 0.012, 0.66, "jjan_plank", CasinoStyle.WALNUT_EDGE);
        for (double z = 0.34; z < 0.66; z += 0.1) for (int s = -1; s <= 1; s += 2) p(l, s * 0.04, 0.95, z, s * 0.052, g + 0.03, z + 0.014, "jjan_wood", CasinoStyle.WALNUT_DARK);
        double lx = 0.62, lz = 0.42;
        p(l, lx - 0.09, 0.95, lz - 0.09, lx + 0.09, g + 0.02, lz + 0.09, "jjan_white", 0xFF7C828C);
        for (int k = 0; k < 6; k++) {
            double r = 0.046 - k * 0.004;
            p(l, lx - r, g + 0.02 + k * 0.045, lz - r, lx + r, g + 0.065 + k * 0.045, lz + r, "jjan_white", k % 2 == 0 ? 0xFFF1EFE8 : 0xFFC0392F);
        }
        p(l, lx - 0.034, g + 0.29, lz - 0.034, lx + 0.034, g + 0.298, lz + 0.034, "jjan_metal", 0xFF3A3F48);
        p(LIGHTS, lx - 0.018, g + 0.298, lz - 0.018, lx + 0.018, g + 0.332, lz + 0.018, "jjan_white", 0xFFFFF0B8);
        p(l, lx - 0.028, g + 0.332, lz - 0.028, lx + 0.028, g + 0.35, lz + 0.028, "jjan_white", 0xFFC0392F);
        boat(l, -0.42, 0.52, 0xFF9C3A32);
        boat(l, 0.24, 0.70, 0xFF2F5C86);
        return List.copyOf(l);
    }

    /** 땅의 높이 (0 = 눈밭, 뒤쪽 가장자리는 언덕), -1 = 얼음 조각, -2 = 바다. */
    private static double ground(double x, double z) {
        double shore = 0.30 + 0.06 * Math.sin(x * 7) - Math.max(0, Math.abs(x) - 0.55) * 0.8;
        if (z > shore) return Math.sin(x * 23 + z * 9) * Math.cos(z * 31 - x * 5) > 0.72 ? -1 : -2;
        return Math.round(hill(x, z) * (z < 0.1 ? 1 : Math.max(0, 1 - (z - 0.1) * 4)) * 60) / 60.0;
    }

    private static double hill(double x, double z) {
        // 둥글게 이어진 둔덕 셋: 가장자리로 갈수록 높고, 사이는 낮다
        double a = Math.atan2(x, -z), bump = 0.30 + 0.70 * Math.pow(Math.cos(a * 1.9 + 0.5), 2);
        double r = Math.max(0, Math.hypot(x, z) - 0.60);
        return r * r * 1.15 * bump + r * 0.10 * bump;
    }

    private static void house(List<RouletteTable.Part> l, double x, double z, double w, double d, double h, int wall, int roof) {
        double g = GROUND, hw = w / 2, hd = d / 2, top = g + h;
        p(l, x - hw, g - 0.02, z - hd, x + hw, top, z + hd, "jjan_white", wall);
        int n = 5;
        for (int k = 0; k < n; k++) {
            double r = (hd + 0.014) * (1 - k / (double) n), y = top + k * 0.013;
            p(l, x - hw - 0.012, y, z - r, x + hw + 0.012, y + 0.013, z + r, "jjan_plank", roof);
            // 뒤쪽 경사에만 두껍게 쌓인 눈
            if (k > 0) p(l, x - hw - 0.013, y + 0.003, z - r - 0.004, x + hw + 0.013, y + 0.016, z - r + 0.02, "jjan_fabric", CasinoStyle.SNOW);
        }
        p(l, x - hw - 0.013, top + n * 0.013 - 0.002, z - 0.012, x + hw + 0.013, top + n * 0.013 + 0.008, z + 0.012, "jjan_fabric", CasinoStyle.SNOW);
        p(l, x + hw * 0.4, top + 0.02, z - 0.012, x + hw * 0.4 + 0.02, top + 0.095, z + 0.008, "jjan_white", 0xFF7A5247);
        for (int k = 0; k < 2; k++) {
            double wx = x - hw + w * (0.2 + 0.4 * k), y0 = g + h * 0.35;
            for (int s = -1; s <= 1; s += 2) p(LIGHTS, wx, y0, z + s * hd, wx + w * 0.2, y0 + h * 0.34, z + s * (hd + 0.002), "jjan_white", WINDOW);
        }
        for (int s = -1; s <= 1; s += 2) p(LIGHTS, x + s * hw, g + h * 0.35, z - d * 0.12, x + s * (hw + 0.002), g + h * 0.69, z + d * 0.12, "jjan_white", WINDOW);
    }

    private static void boat(List<RouletteTable.Part> l, double x, double z, int color) {
        double y = GROUND - 0.012;
        for (int k = 0; k < 3; k++) p(l, x - 0.05 - k * 0.012, y + k * 0.012, z - 0.02 - k * 0.006, x + 0.05 + k * 0.012, y + (k + 1) * 0.012, z + 0.02 + k * 0.006, "jjan_plank", color);
        p(l, x - 0.045, y + 0.036, z - 0.018, x + 0.005, y + 0.07, z + 0.018, "jjan_white", 0xFFF1EFE8);
        p(LIGHTS, x - 0.036, y + 0.046, z + 0.018, x - 0.006, y + 0.06, z + 0.02, "jjan_white", WINDOW);
        p(l, x + 0.022, y + 0.036, z - 0.003, x + 0.028, y + 0.14, z + 0.003, "jjan_wood", CasinoStyle.WALNUT_EDGE);
    }
}
