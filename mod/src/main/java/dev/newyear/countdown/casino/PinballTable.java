package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.List;

/**
 * 핀볼 기계의 모양 (서버·클라이언트·에셋 생성기 공용). 원점은 앞칸 바닥 중심, 정면이 +Z. 폭 1칸·깊이 2칸·높이 2.6.
 * 비스듬한 놀이판은 제 좌표를 쓴다: x 오른쪽, 높이 h, z = -v (PinballSim 의 v), 원점은 놀이판 앞 끝 (0, FY, FZ), x 축으로 SLOPE 만큼 눕는다.
 */
public final class PinballTable {
    private PinballTable() {}

    public static final double HW = 0.47, BACK = -1.45, FRONT = 0.40, FY = 0.90, FZ = 0.31, SLOPE = Math.toRadians(9);
    /** 놀이판 위 유리의 높이 (놀이판에서). */
    public static final double GLASS_H = 0.105;
    /** 뒤 상자: 앞면, 아래·위, 화면. */
    public static final double BOX_Z = -1.17, BOX_Y0 = 1.10, BOX_Y1 = 2.50, SCREEN_Y0 = 1.42, SCREEN_Y1 = 2.10, SCREEN_X = 0.40;
    /** 앞면의 단추 줄과 칩 받침. */
    public static final double BTN_Y0 = 0.62, BTN_Y1 = 0.74, MINUS_X = -0.33, PLUS_X = 0.09, BTN_HW = 0.055, PLUNGER_X = 0.35, TRAY = 0.20, TRAY_Y0 = 0.24, TRAY_Y1 = 0.44;
    public static final int PLAY = 0, MINUS = 1, PLUS = 2, TRAYS = 3, SIGN = 4;
    /** 범퍼 셋의 색. */
    public static final int[] BUMPER = {0xFFD7263A, 0xFF2F9BD8, 0xFFE8A93A};

    public static int zone(double x, double y, double z) {
        if (y > 1.32 && z < BOX_Z + 0.08) return SIGN;
        if (z > FRONT - 0.04) {
            if (y > BTN_Y0 - 0.03 && y < BTN_Y1 + 0.03) {
                if (Math.abs(x - MINUS_X) < BTN_HW + 0.03) return MINUS;
                if (Math.abs(x - PLUS_X) < BTN_HW + 0.03) return PLUS;
            }
            if (y > TRAY_Y0 - 0.06 && y < TRAY_Y1 + 0.05 && Math.abs(x) < TRAY + 0.04) return TRAYS;
        }
        return PLAY;
    }

    public static final TableShape SHAPE = new TableShape(List.of(new double[]{-HW, 0, BACK, HW, 0.98, FRONT}, new double[]{-HW, 0.98, BACK, HW, 1.10, -0.35},
            new double[]{-HW, 1.10, BACK, HW, BOX_Y1, BOX_Z}, new double[]{-TRAY - 0.03, TRAY_Y0 - 0.03, FRONT, TRAY + 0.03, TRAY_Y0 + 0.07, 0.49}), new double[][]{{0, 0}, {0, -1}});
    public static final List<RouletteTable.Part> PARTS = parts();
    /** 놀이판 좌표의 부품: 옆 판과 앞치마 (나무·금). */
    public static final List<RouletteTable.Part> RAILS = rails();

    private static void p(List<RouletteTable.Part> l, double x0, double y0, double z0, double x1, double y1, double z1, String tex, int color) {
        CasinoStyle.p(l, x0, y0, z0, x1, y1, z1, tex, color);
    }

    private static List<RouletteTable.Part> parts() {
        List<RouletteTable.Part> l = new ArrayList<>();
        double f = FRONT, w = HW - 0.012;
        // 네 다리와 몸통
        for (int s = -1; s <= 1; s += 2) for (double z : new double[]{f - 0.10, BACK + 0.03}) {
            p(l, s * (w - 0.075), 0.03, z, s * (w - 0.005), 0.55, z + 0.07, "jjan_wood", CasinoStyle.WALNUT_DARK);
            p(l, s * (w - 0.082), 0, z - 0.007, s * (w + 0.002), 0.035, z + 0.077, "jjan_metal", CasinoStyle.GOLD_DARK);
        }
        p(l, -w, 0.14, BACK + 0.02, w, 0.86, f - 0.02, "jjan_plank", CasinoStyle.WALNUT);
        p(l, -w - 0.006, 0.50, BACK + 0.015, w + 0.006, 0.515, f - 0.014, "jjan_metal", CasinoStyle.GOLD);
        // 앞면: 가죽 판, 단추 줄의 화면, 발사 손잡이 자리, 칩 받침
        p(l, -w, 0.52, f - 0.02, w, 0.90, f, "jjan_plank", CasinoStyle.WALNUT_EDGE);
        p(l, -w + 0.03, 0.575, f, w - 0.03, 0.785, f + 0.006, "jjan_metal", CasinoStyle.GOLD_DARK);
        p(l, -w + 0.04, 0.585, f + 0.006, w - 0.04, 0.775, f + 0.010, "jjan_fabric", CasinoStyle.LEATHER);
        p(l, -0.255, BTN_Y0, f + 0.010, 0.015, BTN_Y1, f + 0.013, "jjan_white", CasinoStyle.SCREEN);
        p(l, PLUNGER_X - 0.045, 0.635, f + 0.010, PLUNGER_X + 0.045, 0.725, f + 0.022, "jjan_metal", CasinoStyle.GOLD);
        double t = TRAY, y0 = TRAY_Y0, y1 = TRAY_Y1;
        p(l, -t - 0.03, y0 - 0.03, f - 0.02, t + 0.03, y1 + 0.03, f - 0.006, "jjan_metal", CasinoStyle.GOLD);
        p(l, -t, y0, f - 0.006, t, y1, f - 0.003, "jjan_white", SlotCabinet.CAVITY);
        p(l, -t - 0.03, y0 - 0.03, f - 0.006, t + 0.03, y0, 0.485, "jjan_metal", CasinoStyle.GOLD_DARK);
        p(l, -t - 0.03, y0, 0.468, t + 0.03, y0 + 0.055, 0.485, "jjan_metal", CasinoStyle.GOLD);
        for (int s = -1; s <= 1; s += 2) p(l, s * t, y0, f - 0.003, s * (t + 0.03), y0 + 0.055, 0.468, "jjan_metal", CasinoStyle.GOLD);
        // 뒤 상자: 화면과 간판
        double z = BOX_Z;
        p(l, -HW, 0.86, BACK, HW, BOX_Y1 - 0.06, z, "jjan_plank", CasinoStyle.WALNUT);
        for (int s = -1; s <= 1; s += 2) p(l, s * (HW + 0.004), 1.16, BACK + 0.02, s * (HW - 0.035), BOX_Y1 - 0.05, z + 0.012, "jjan_metal", CasinoStyle.GOLD);
        p(l, -SCREEN_X - 0.014, SCREEN_Y0 - 0.014, z, SCREEN_X + 0.014, SCREEN_Y1 + 0.014, z + 0.008, "jjan_metal", CasinoStyle.GOLD_DARK);
        p(l, -SCREEN_X, SCREEN_Y0, z + 0.008, SCREEN_X, SCREEN_Y1, z + 0.012, "jjan_white", CasinoStyle.SCREEN);
        p(l, -HW + 0.05, SCREEN_Y1 + 0.04, z, HW - 0.05, BOX_Y1 - 0.09, z + 0.010, "jjan_fabric", CasinoStyle.LEATHER);
        p(l, -HW - 0.008, BOX_Y1 - 0.06, BACK - 0.008, HW + 0.008, BOX_Y1 - 0.035, z + 0.022, "jjan_metal", CasinoStyle.GOLD);
        CasinoStyle.snow(l, -HW + 0.01, BOX_Y1 - 0.035, BACK + 0.01, HW - 0.01, z + 0.012, 0.035);
        CasinoStyle.hollyFront(l, HW - 0.14, SCREEN_Y1 + 0.02, z + 0.012);
        return List.copyOf(l);
    }

    private static List<RouletteTable.Part> rails() {
        List<RouletteTable.Part> l = new ArrayList<>();
        double end = -PinballSim.TOP - 0.01;
        for (int s = -1; s <= 1; s += 2) {
            p(l, s * 0.397, -0.12, end, s * HW, GLASS_H + 0.004, 0.09, "jjan_plank", CasinoStyle.WALNUT);
            p(l, s * 0.402, GLASS_H + 0.004, end, s * (HW + 0.004), GLASS_H + 0.018, 0.094, "jjan_metal", CasinoStyle.GOLD);
        }
        // 앞 끝의 금 막대, 앞치마 (공이 빠지는 곳을 덮는다)
        p(l, -0.397, -0.10, 0.03, 0.397, GLASS_H + 0.004, 0.088, "jjan_plank", CasinoStyle.WALNUT_EDGE);
        p(l, -0.402, GLASS_H + 0.004, 0.026, 0.402, GLASS_H + 0.017, 0.092, "jjan_metal", CasinoStyle.GOLD);
        p(l, -0.390, 0.050, -0.085, PinballSim.LANE - 0.008, 0.058, 0.03, "jjan_fabric", CasinoStyle.LEATHER);
        p(l, -0.390, 0.046, -0.095, PinballSim.LANE - 0.008, 0.060, -0.085, "jjan_metal", CasinoStyle.GOLD);
        return List.copyOf(l);
    }
}
