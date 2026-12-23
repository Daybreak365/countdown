package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** 다트 기계의 모양 (서버·클라이언트·에셋 생성기 공용). 한 칸 바닥에 선 캐비닛이고 정면이 +Z. 던지는 선은 기계 앞 바닥에 그려진다. */
public final class DartsTable {
    private DartsTable() {}

    public static final double HW = 0.49, BACK = -0.49, FRONT = -0.16, TOP = 2.97;
    /** 다트판의 가운데 높이와 앞면. */
    public static final double BOARD_Y = 1.66, BOARD_Z = -0.13;
    public static final double SCREEN_X = 0.43, SCREEN_Y0 = 2.20, SCREEN_Y1 = 2.78;
    /** 단추 판의 앞면, 단추 세 줄의 {아래, 위}. */
    public static final double PANEL_Z = 0.03;
    public static final double[][] ROW = {{1.005, 1.125}, {0.845, 0.965}, {0.700, 0.805}};
    /** 던지는 선 (기계 앞 바닥). */
    public static final double LINE_Z = 2.35, LANE = 0.60;

    public static final int BOARD = 0, MINUS = 1, PLUS = 2, MODE = 3, JOIN = 4, START = 5, TRAY = 6, RULES = 7;
    /** 단추마다 {줄, x0, x1}. */
    public static final double[][] BUTTON = {null, {0, -0.46, -0.35}, {0, -0.07, 0.04}, {0, 0.08, 0.46}, {1, -0.46, -0.02}, {1, 0.02, 0.46}, {2, -0.46, -0.02}, {2, 0.02, 0.46}};

    public static int zone(double x, double y, double z) {
        if (z > PANEL_Z - 0.06) for (int b = 1; b < BUTTON.length; b++) {
            double[] q = BUTTON[b], r = ROW[(int) q[0]];
            if (x > q[1] - 0.015 && x < q[2] + 0.015 && y > r[0] - 0.018 && y < r[1] + 0.018) return b;
        }
        return BOARD;
    }

    /** 던지는 선 뒤, 다트판 앞에 서 있는지 (발 자리, 로컬 좌표). */
    public static boolean behindLine(Vec3 feet) {
        return feet.z >= LINE_Z - 0.10 && feet.z <= LINE_Z + 2.4 && Math.abs(feet.x) <= 1.7 && feet.y > -1.2 && feet.y < 1.6;
    }

    /** 눈에서 look 방향으로 다트판 면의 어디를 보는지 {x, y} (다트판 가운데가 0, 0). 판을 등졌으면 null. */
    public static double[] target(Vec3 eye, Vec3 look) {
        if (look.z > -0.05) return null;
        double t = (BOARD_Z - eye.z) / look.z;
        return t <= 0 ? null : new double[]{eye.x + look.x * t, eye.y + look.y * t - BOARD_Y};
    }

    public static final TableShape SHAPE = new TableShape(List.of(new double[]{-HW, 0, BACK, HW, TOP, BOARD_Z}, new double[]{-HW, 0.62, BOARD_Z, HW, 1.16, PANEL_Z}), new double[][]{{0, 0}});
    public static final List<RouletteTable.Part> PARTS = parts();

    private static List<RouletteTable.Part> parts() {
        List<RouletteTable.Part> l = new ArrayList<>();
        double f = FRONT, w = HW - 0.01;
        CasinoStyle.p(l, -HW, 0, BACK, HW, 0.08, f + 0.05, "jjan_wood", CasinoStyle.WALNUT_DARK);
        CasinoStyle.p(l, -HW - 0.004, 0.08, BACK - 0.004, HW + 0.004, 0.10, f + 0.054, "jjan_metal", CasinoStyle.GOLD_DARK);
        CasinoStyle.p(l, -w, 0.10, BACK + 0.01, w, TOP - 0.10, f, "jjan_plank", CasinoStyle.WALNUT);
        // 아랫도리의 가죽 판
        CasinoStyle.p(l, -w + 0.06, 0.16, f, w - 0.06, 0.56, f + 0.006, "jjan_metal", CasinoStyle.GOLD_DARK);
        CasinoStyle.p(l, -w + 0.075, 0.175, f + 0.006, w - 0.075, 0.545, f + 0.012, "jjan_fabric", CasinoStyle.LEATHER);
        // 단추 판
        CasinoStyle.p(l, -HW, 0.64, f, HW, 1.150, PANEL_Z - 0.014, "jjan_plank", CasinoStyle.WALNUT_EDGE);
        CasinoStyle.p(l, -HW - 0.003, 1.150, f, HW + 0.003, 1.164, PANEL_Z - 0.006, "jjan_metal", CasinoStyle.GOLD);
        CasinoStyle.p(l, -HW - 0.003, 0.630, f, HW + 0.003, 0.645, PANEL_Z - 0.006, "jjan_metal", CasinoStyle.GOLD);
        CasinoStyle.p(l, -HW + 0.012, 0.655, PANEL_Z - 0.014, HW - 0.012, 1.143, PANEL_Z - 0.008, "jjan_white", CasinoStyle.SCREEN);
        CasinoStyle.p(l, BUTTON[MINUS][2] + 0.015, ROW[0][0], PANEL_Z - 0.008, BUTTON[PLUS][1] - 0.015, ROW[0][1], PANEL_Z - 0.004, "jjan_white", 0xFF26303C);
        // 다트판 뒤의 검은 벽 (빗나간 다트가 꽂히는 곳)과 둥근 금 테
        CasinoStyle.p(l, -HW + 0.006, 1.168, f, HW - 0.006, 2.15, f + 0.012, "jjan_fabric", CasinoStyle.LEATHER_DARK);
        for (int s = -1; s <= 1; s += 2) CasinoStyle.p(l, s * (HW + 0.004), 1.164, BACK, s * (HW - 0.012), TOP - 0.10, f + 0.022, "jjan_metal", CasinoStyle.GOLD);
        for (double[] q : PokerTable.eRows(DartsRules.FACE + 0.012, DartsRules.FACE + 0.012, 0, 0, 1.0 / 48)) CasinoStyle.p(l, q[0], BOARD_Y + q[1], f + 0.012, q[2], BOARD_Y + q[3], BOARD_Z - 0.006, "jjan_metal", CasinoStyle.GOLD_DARK);
        // 화면
        CasinoStyle.p(l, -SCREEN_X - 0.014, SCREEN_Y0 - 0.014, f, SCREEN_X + 0.014, SCREEN_Y1 + 0.014, f + 0.016, "jjan_metal", CasinoStyle.GOLD_DARK);
        CasinoStyle.p(l, -SCREEN_X, SCREEN_Y0, f + 0.016, SCREEN_X, SCREEN_Y1, f + 0.022, "jjan_white", CasinoStyle.SCREEN);
        // 지붕: 금 띠, 눈, 호랑가시
        CasinoStyle.p(l, -HW - 0.006, TOP - 0.10, BACK, HW + 0.006, TOP - 0.07, f + 0.06, "jjan_metal", CasinoStyle.GOLD);
        CasinoStyle.p(l, -HW, TOP - 0.07, BACK, HW, TOP - 0.035, f + 0.05, "jjan_plank", CasinoStyle.WALNUT_DARK);
        CasinoStyle.snow(l, -HW + 0.02, TOP - 0.035, BACK + 0.02, HW - 0.02, f + 0.045, 0.028);
        CasinoStyle.hollyFront(l, HW - 0.13, TOP - 0.13, f + 0.012);
        CasinoStyle.hollyFront(l, -HW + 0.13, TOP - 0.13, f + 0.012);
        return List.copyOf(l);
    }
}
