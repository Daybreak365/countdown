package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.List;

/**
 * 칩 밀어내기 기계의 모양 (서버·클라이언트·에셋 생성기 공용). 원점은 앞칸 바닥 중심, 정면이 +Z. 폭 1칸·깊이 2칸·높이 3칸이라 슬롯머신처럼 나란히 세운다.
 *
 * 아래부터: 호두나무 몸통(가죽 판, 떨어진 칩이 나오는 금 받침) → 유리 속의 바닥·오가는 판·칩 더미와 금 투입구 → 전광판 → 간판.
 */
public final class PusherTable {
    private PusherTable() {}

    public static final double HW = 0.47, BACK = -1.45, FRONT = 0.40, GLASS_Z = 0.36, INNER = 0.42;
    /** 칩이 깔린 바닥, 오가는 판의 윗면, 유리 위 끝, 간판 위 끝. */
    public static final double FLOOR_Y = 1.0, SHELF_Y = 1.055, GLASS_Y0 = 1.02, GLASS_Y1 = 2.04, LED_Y0 = 2.09, LED_Y1 = 2.27, TOP = 2.72;
    /** 투입구 끝의 높이. */
    public static final double SPOUT_Y = 1.72;
    /** 떨어진 칩이 나오는 받침: 반폭, 아래·위. */
    public static final double TRAY = 0.26, TRAY_Y0 = 0.30, TRAY_Y1 = 0.52;

    public static final int NONE = 0, INSERT = 1, TRAYS = 2, SIGN = 3;

    public static int zone(double x, double y, double z) {
        if (y > GLASS_Y1 + 0.02) return SIGN;
        if (y > TRAY_Y0 - 0.06 && y < TRAY_Y1 + 0.05 && Math.abs(x) < TRAY + 0.04 && z > FRONT - 0.05) return TRAYS;
        return INSERT;
    }

    /** 눈(ex, ez)에서 누른 곳(hx, hz)을 지나 투입구 줄까지 뻗은 곳의 x. */
    public static double aim(double ex, double ez, double hx, double hz) {
        double x = ez - hz > 0.05 ? ex + (hx - ex) * (ez - PusherSim.CHUTE) / (ez - hz) : hx, w = PusherSim.W - PusherSim.R - 0.01;
        return Math.max(-w, Math.min(w, x));
    }

    public static final TableShape SHAPE = new TableShape(List.of(new double[]{-HW, 0, BACK, HW, FLOOR_Y, FRONT}, new double[]{-HW, FLOOR_Y, BACK, HW, GLASS_Y1, GLASS_Z},
            new double[]{-HW, GLASS_Y1, BACK, HW, TOP, FRONT}, new double[]{-TRAY - 0.03, TRAY_Y0 - 0.03, FRONT, TRAY + 0.03, TRAY_Y0 + 0.07, 0.49}), new double[][]{{0, 0}, {0, -1}});
    public static final List<RouletteTable.Part> PARTS = parts();
    /** 유리 속 (늘 환하다). */
    public static final List<RouletteTable.Part> INSIDE = inside();
    /** 오가는 판 (z = 0 이 판의 앞면). */
    public static final List<RouletteTable.Part> PLATE = plate();

    private static void p(List<RouletteTable.Part> l, double x0, double y0, double z0, double x1, double y1, double z1, String tex, int color) {
        CasinoStyle.p(l, x0, y0, z0, x1, y1, z1, tex, color);
    }

    private static List<RouletteTable.Part> parts() {
        List<RouletteTable.Part> l = new ArrayList<>();
        double f = FRONT;
        p(l, -HW - 0.01, 0, BACK - 0.01, HW + 0.01, 0.08, f + 0.03, "jjan_wood", CasinoStyle.WALNUT_DARK);
        p(l, -HW - 0.012, 0.062, BACK - 0.012, HW + 0.012, 0.076, f + 0.032, "jjan_metal", CasinoStyle.GOLD);
        p(l, -HW, 0.08, BACK, HW, 0.93, f - 0.02, "jjan_plank", CasinoStyle.WALNUT);
        for (int s = -1; s <= 1; s += 2) p(l, s * HW, 0.08, f - 0.02, s * (HW - 0.05), 0.93, f, "jjan_plank", CasinoStyle.WALNUT_EDGE);
        // 앞면: 가죽 판(금 테)과 그 아래 칩 받침
        p(l, -HW + 0.07, 0.60, f - 0.02, HW - 0.07, 0.88, f - 0.008, "jjan_metal", CasinoStyle.GOLD_DARK);
        p(l, -HW + 0.082, 0.612, f - 0.008, HW - 0.082, 0.868, f, "jjan_fabric", CasinoStyle.LEATHER);
        double t = TRAY, y0 = TRAY_Y0, y1 = TRAY_Y1;
        p(l, -t - 0.03, y0 - 0.03, f - 0.02, t + 0.03, y1 + 0.03, f - 0.006, "jjan_metal", CasinoStyle.GOLD);
        p(l, -t, y0, f - 0.006, t, y1, f - 0.003, "jjan_white", SlotCabinet.CAVITY);
        p(l, -t - 0.03, y0 - 0.03, f - 0.006, t + 0.03, y0, 0.485, "jjan_metal", CasinoStyle.GOLD_DARK);
        p(l, -t - 0.03, y0, 0.468, t + 0.03, y0 + 0.055, 0.485, "jjan_metal", CasinoStyle.GOLD);
        for (int s = -1; s <= 1; s += 2) p(l, s * t, y0, f - 0.003, s * (t + 0.03), y0 + 0.055, 0.468, "jjan_metal", CasinoStyle.GOLD);
        // 유리 아래 턱, 네 모서리 기둥, 뒷벽
        p(l, -HW, 0.93, GLASS_Z - 0.02, HW, GLASS_Y0 - 0.02, f, "jjan_plank", CasinoStyle.WALNUT_EDGE);
        p(l, -HW - 0.004, GLASS_Y0 - 0.02, GLASS_Z - 0.024, HW + 0.004, GLASS_Y0, f + 0.004, "jjan_metal", CasinoStyle.GOLD);
        for (int s = -1; s <= 1; s += 2) {
            p(l, s * INNER, 0.93, BACK, s * HW, 1.14, GLASS_Z - 0.024, "jjan_plank", CasinoStyle.WALNUT);
            p(l, s * (INNER - 0.002), 1.14, BACK + 0.02, s * (HW + 0.002), 1.155, GLASS_Z - 0.024, "jjan_metal", CasinoStyle.GOLD);
            p(l, s * (HW - 0.035), GLASS_Y0, GLASS_Z - 0.035, s * HW, GLASS_Y1, GLASS_Z, "jjan_metal", CasinoStyle.GOLD_DARK);
            p(l, s * (HW - 0.035), 1.155, BACK, s * HW, GLASS_Y1, BACK + 0.06, "jjan_plank", CasinoStyle.WALNUT);
        }
        p(l, -HW, 0.93, BACK, HW, GLASS_Y1, BACK + 0.02, "jjan_plank", CasinoStyle.WALNUT);
        // 위 상자: 전광판과 간판
        p(l, -HW, GLASS_Y1, BACK, HW, 2.32, f - 0.02, "jjan_plank", CasinoStyle.WALNUT);
        p(l, -HW - 0.006, GLASS_Y1, f - 0.02, HW + 0.006, GLASS_Y1 + 0.02, f, "jjan_metal", CasinoStyle.GOLD);
        p(l, -HW - 0.006, 2.30, f - 0.02, HW + 0.006, 2.32, f, "jjan_metal", CasinoStyle.GOLD);
        p(l, -HW, GLASS_Y1 + 0.02, f - 0.02, HW, 2.30, f - 0.012, "jjan_plank", CasinoStyle.WALNUT_EDGE);
        p(l, -HW + 0.04, LED_Y0 - 0.012, f - 0.012, HW - 0.04, LED_Y1 + 0.012, f - 0.006, "jjan_metal", CasinoStyle.GOLD_DARK);
        p(l, -HW + 0.052, LED_Y0, f - 0.006, HW - 0.052, LED_Y1, f - 0.002, "jjan_white", CasinoStyle.SCREEN);
        double sz = f - 0.06;
        p(l, -HW + 0.02, 2.32, sz - 0.12, HW - 0.02, 2.66, sz, "jjan_fabric", CasinoStyle.LEATHER);
        p(l, -HW + 0.10, 2.66, sz - 0.12, HW - 0.10, 2.70, sz, "jjan_fabric", CasinoStyle.LEATHER);
        for (int s = -1; s <= 1; s += 2) p(l, s * (HW - 0.012), 2.32, sz - 0.13, s * (HW - 0.034), 2.67, sz + 0.008, "jjan_metal", CasinoStyle.GOLD);
        p(l, -HW + 0.012, 2.655, sz - 0.004, HW - 0.012, 2.672, sz + 0.008, "jjan_metal", CasinoStyle.GOLD);
        CasinoStyle.snow(l, -HW + 0.12, 2.70, sz - 0.12, HW - 0.12, sz, 0.026);
        for (int s = -1; s <= 1; s += 2) CasinoStyle.snow(l, s * (HW - 0.06) - 0.036, 2.672, sz - 0.12, s * (HW - 0.06) + 0.036, sz, 0.018);
        CasinoStyle.hollyFront(l, HW - 0.12, 0.90, f);
        return List.copyOf(l);
    }

    private static List<RouletteTable.Part> inside() {
        List<RouletteTable.Part> l = new ArrayList<>();
        double y = FLOOR_Y, in = INNER, w = PusherSim.W, b = PusherSim.BACK, e = PusherSim.EDGE, g = PusherSim.GUTTER;
        p(l, -in, 0.93, BACK + 0.02, in, 0.94, GLASS_Z - 0.024, "jjan_white", 0xFF0C1016);
        p(l, -w, 0.94, b, w, y, e, "jjan_fabric", 0xFF1D4F73);
        p(l, -w, y - 0.02, e, w, y + 0.0005, e + 0.012, "jjan_metal", CasinoStyle.GOLD);
        // 옆벽(뒤쪽만)과 금 띠, 앞쪽 양옆은 틈
        for (int s = -1; s <= 1; s += 2) {
            p(l, s * w, 0.94, b, s * in, y + 0.13, g, "jjan_plank", CasinoStyle.WALNUT_EDGE);
            p(l, s * w, y + 0.13, b, s * in, y + 0.14, g, "jjan_metal", CasinoStyle.GOLD);
        }
        // 뒷벽: 눈 내린 밤 산과 달, 아래는 칩을 긁는 금 띠
        p(l, -in, SHELF_Y + 0.002, b - 0.06, in, GLASS_Y1, b, "jjan_white", 0xFF14233F);
        p(l, -w, SHELF_Y + 0.002, b, w, SHELF_Y + 0.05, b + 0.004, "jjan_metal", CasinoStyle.GOLD);
        int cols = 42;
        double c = 2 * in / cols;
        for (int i = 0; i < cols; i++) {
            double x = -in + i * c, u = (i + 0.5) / cols, y0 = SHELF_Y + 0.05;
            // 먼 산줄기와 그 앞의 낮은 산줄기. 봉우리 위쪽에만 눈
            double far = ridge(u, 0.27, 0.40, 0.62, 0.52, 0.30), near = ridge(u, 0.12, 0.24, 0.40, 0.17, 0.26);
            p(l, x, y0, b, x + c, y0 + far, b + 0.004, "jjan_white", 0xFF3A567F);
            if (far > 0.30) p(l, x, y0 + 0.30 + 0.03 * (i % 3), b + 0.004, x + c, y0 + far + 0.012, b + 0.007, "jjan_fabric", CasinoStyle.SNOW);
            p(l, x, y0, b + 0.007, x + c, y0 + near, b + 0.012, "jjan_white", 0xFF223A5C);
        }
        p(l, 0.18, 1.78, b, 0.28, 1.88, b + 0.004, "jjan_white", 0xFFFFF0C4);
        for (int i = 0; i < 26; i++) {
            double x = -0.38 + (i * 0.6180339 % 1) * 0.76, h = 1.52 + (i * 0.7548776 % 1) * 0.46;
            p(l, x, h, b, x + 0.007, h + 0.007, b + 0.003, "jjan_white", 0xFFDDE7F1);
        }
        // 투입구가 매달려 오가는 금 가로대, 천장 등
        p(l, -in, SPOUT_Y + 0.20, PusherSim.CHUTE - 0.012, in, SPOUT_Y + 0.224, PusherSim.CHUTE + 0.012, "jjan_metal", CasinoStyle.GOLD);
        p(l, -in + 0.05, GLASS_Y1 - 0.03, -0.75, in - 0.05, GLASS_Y1 - 0.005, 0.1, "jjan_white", 0xFFFFF4DC);
        return List.copyOf(l);
    }

    /** 두 봉우리 (자리 a, d · 높이 h) 를 가진 산줄기의 높이. */
    private static double ridge(double u, double a, double ha, double d, double hd, double slope) {
        double k = slope * 5.2;
        return Math.max(0.05, Math.round(Math.max(ha - Math.abs(u - a) * k, hd - Math.abs(u - d) * k) * 50) / 50.0);
    }

    private static List<RouletteTable.Part> plate() {
        List<RouletteTable.Part> l = new ArrayList<>();
        double w = PusherSim.W - 0.004, d = PusherSim.BACK - PusherSim.MID - PusherSim.SWING, y0 = FLOOR_Y + 0.002, y1 = SHELF_Y;
        p(l, -w, y0, d, w, y1, -0.012, "jjan_fabric", 0xFF2E6A94);
        p(l, -w, y0, -0.012, w, y1 + 0.0005, 0, "jjan_metal", CasinoStyle.GOLD);
        return List.copyOf(l);
    }
}
