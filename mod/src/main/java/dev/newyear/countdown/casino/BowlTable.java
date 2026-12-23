package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/**
 * 볼링 레인의 모양 (서버·클라이언트·에셋 생성기 공용). 폭 3칸, 길이 13칸이고 던지는 쪽이 +Z.
 * 앞에서부터 어프로치(걸어 나가는 마루) 3칸, 레인 8칸, 핀 자리와 기계 2칸. 왼쪽 앞에 단추 판, 오른쪽에 공 받침대가 있다.
 */
public final class BowlTable {
    private BowlTable() {}

    /** 구조물의 반폭, 앞뒤 끝, 레인 면의 높이, 파울선. BowlSim 의 z 에 FOUL 을 더하면 테이블 좌표다. */
    public static final double HW = 1.49, FRONT = 0.49, REAR = -12.49, LANE_Y = 0.1875, FOUL = -2.5;
    /** 핀을 가리는 앞판의 앞면, 아래와 위. 여기에 화면이 붙는다. */
    public static final double MASK_Z = -10.05, MASK_Y = 0.98, TOP = 2.95;
    public static final double SCREEN_X = 1.32, SCREEN_Y0 = 1.06, SCREEN_Y1 = 2.62;
    /** 단추 판: 가운데 x, 앞면, 단추 세 줄의 {아래, 위}. */
    public static final double PANEL_X = -1.03, PANEL_Z = 0.44, PANEL_HW = 0.445;
    public static final double[][] ROW = {{1.045, 1.160}, {0.895, 1.010}, {0.760, 0.860}};
    /** 공 받침대 {x0, z0, x1, z1} 과 공이 놓이는 높이. */
    public static final double[] RACK = {1.00, -1.75, 1.46, -0.35};
    public static final double RACK_Y = 0.62;

    public static final int LANE = 0, MINUS = 1, PLUS = 2, MODE = 3, JOIN = 4, START = 5, TRAY = 6, RULES = 7;
    /** 단추마다 {줄, x0, x1} (PANEL_X 에서). */
    public static final double[][] BUTTON = {null, {0, -0.42, -0.32}, {0, -0.05, 0.05}, {0, 0.08, 0.42}, {1, -0.42, -0.02}, {1, 0.02, 0.42}, {2, -0.42, -0.02}, {2, 0.02, 0.42}};

    public static int zone(double x, double y, double z) {
        if (z > PANEL_Z - 0.06) for (int b = 1; b < BUTTON.length; b++) {
            double[] q = BUTTON[b], r = ROW[(int) q[0]];
            double u = x - PANEL_X;
            if (u > q[1] - 0.015 && u < q[2] + 0.015 && y > r[0] - 0.016 && y < r[1] + 0.016) return b;
        }
        return LANE;
    }

    // ------------------------------------------------------------------ 던지는 사람

    /** 공은 몸의 오른쪽에서 흔들린다: 발은 공보다 이만큼 왼쪽. 기다리는 자리의 z, 놓을 때의 z. */
    public static final double ASIDE = 0.27, STANCE_Z = -0.10, SLIDE_Z = -2.12;

    /** 걸어 나간 정도 u (0 = 준비, 1 = 놓는 때) 의 발 자리 z: 천천히 떼어 점점 빨라지다 미끄러지며 멈춘다. */
    public static double stepZ(double u) {
        u = Math.max(0, Math.min(1, u));
        double k = u * u * (1.9 - 0.9 * u);
        return STANCE_Z + (SLIDE_Z - STANCE_Z) * k;
    }

    /** 어프로치 위나 그 바로 앞에 서 있는지 (발 자리, 로컬 좌표). */
    public static boolean onApproach(Vec3 feet) {
        return Math.abs(feet.x) < 2.2 && feet.z > FOUL - 0.6 && feet.z < 3.2 && feet.y > -1.2 && feet.y < 1.6;
    }

    /** 받침대에서 공을 집는 발 자리. */
    public static double[] pick(int seat) {
        return new double[]{RACK[0] - 0.42, rackBall(seat)[2]};
    }

    /** 기다리는 사람의 자리 {x, z}: 왼쪽 단추 판 뒤에 차례로 선다. */
    public static double[] wait(int seat) {
        return new double[]{-1.16, -0.35 - 0.62 * seat};
    }

    // ------------------------------------------------------------------ 모양

    private static final double M0 = FOUL + BowlSim.DECK_END, M1 = FOUL + BowlSim.BACK, W = BowlSim.WALL, H = BowlSim.HALF;

    public static final TableShape SHAPE = new TableShape(List.of(
            new double[]{-HW, 0, FOUL, HW, LANE_Y, FRONT}, new double[]{-H, 0, M0, H, LANE_Y, FOUL},
            new double[]{-HW, 0, REAR, -W, 0.26, FOUL}, new double[]{W, 0, REAR, HW, 0.26, FOUL}, new double[]{-W, 0, REAR, W, 0.06, FOUL},
            new double[]{-HW, 0.26, REAR, -W, MASK_Y, MASK_Z}, new double[]{W, 0.26, REAR, HW, MASK_Y, MASK_Z}, new double[]{-HW, MASK_Y, REAR, HW, TOP, MASK_Z},
            new double[]{PANEL_X - PANEL_HW, LANE_Y, PANEL_Z - 0.16, PANEL_X + PANEL_HW, 1.20, PANEL_Z}, new double[]{RACK[0], LANE_Y, RACK[1], RACK[2], RACK_Y, RACK[3]}),
            new double[][]{{-1, 0}, {1, 0}, {0, 0}, {-1, -3}, {1, -3}, {-1, -6}, {1, -6}, {-1, -9}, {1, -9}, {-1, -12}, {1, -12}}, LongTablePartBlock.FAR);

    public static final List<RouletteTable.Part> PARTS = parts();
    /** 자주 색이 바뀌는 네온 띠: {x0, x1} (레인 옆 판 위). */
    public static final double[][] NEON = {{-W - 0.050, -W - 0.025}, {W + 0.025, W + 0.050}};

    private static List<RouletteTable.Part> parts() {
        List<RouletteTable.Part> l = new ArrayList<>();
        double y = LANE_Y;
        // 어프로치: 세로로 긴 단풍나무 널
        CasinoStyle.p(l, -HW, 0, FOUL, HW, y - 0.030, FRONT, "jjan_wood", CasinoStyle.WALNUT_DARK);
        CasinoStyle.p(l, -HW - 0.004, y - 0.060, FRONT - 0.02, HW + 0.004, y - 0.004, FRONT + 0.004, "jjan_metal", CasinoStyle.GOLD);
        int boards = 26;
        int[] maple = {0xFFD9A868, 0xFFD2A05F, 0xFFDEB074, 0xFFCF9A58};
        for (int i = 0; i < boards; i++) {
            double x0 = -HW + 2 * HW * i / boards, x1 = -HW + 2 * HW * (i + 1) / boards, cut = FOUL + 0.5 + (i * 7 % 5) * 0.42;
            CasinoStyle.p(l, x0, y - 0.030, FOUL + 0.022, x1 - 0.002, y, cut, "jjan_plank_z", maple[i * 5 % 4]);
            CasinoStyle.p(l, x0, y - 0.030, cut + 0.002, x1 - 0.002, y, FRONT - 0.004, "jjan_plank_z", maple[(i * 3 + 1) % 4]);
        }
        // 파울선과 서는 자리의 점
        CasinoStyle.p(l, -HW, y - 0.03, FOUL - 0.018, HW, y + 0.001, FOUL + 0.022, "jjan_white", 0xFF16181F);
        for (int k = -2; k <= 2; k++) for (double z : new double[]{FOUL + 0.35, STANCE_Z - 0.32}) dot(l, k * 0.2, y, z, 0.013, CasinoStyle.WALNUT_DARK);
        // 레인: 널 스물, 앞뒤 색이 다르고 이음매가 엇갈린다
        CasinoStyle.p(l, -H, 0, M0, H, y - 0.030, FOUL - 0.018, "jjan_wood", CasinoStyle.WALNUT_DARK);
        int n = 20;
        int[] pine = {0xFFE6C084, 0xFFE0B878, 0xFFEAC98F, 0xFFDDB26F}, dark = {0xFFC58E4E, 0xFFBE8746, 0xFFCB9757, 0xFFB98140};
        for (int i = 0; i < n; i++) {
            double x0 = -H + 2 * H * i / n, x1 = -H + 2 * H * (i + 1) / n, a = FOUL - 2.2 - (i % 2) * 0.34, b = FOUL - 6.6 - (i % 2) * 0.34;
            CasinoStyle.p(l, x0, y - 0.030, a, x1 - 0.0016, y, FOUL - 0.018, "jjan_plank_z", dark[i * 3 % 4]);
            CasinoStyle.p(l, x0, y - 0.030, b, x1 - 0.0016, y, a - 0.0016, "jjan_plank_z", pine[i * 5 % 4]);
            CasinoStyle.p(l, x0, y - 0.030, M0, x1 - 0.0016, y, b - 0.0016, "jjan_plank_z", dark[(i * 3 + 2) % 4]);
        }
        // 겨누는 화살표 일곱: 가운데가 가장 멀다
        for (int k = -3; k <= 3; k++) {
            double x = k * 2 * H / 8, z = FOUL - 2.55 + Math.abs(k) * 0.16;
            for (int s = 0; s < 7; s++) CasinoStyle.p(l, x - 0.0035 - s * 0.0035, y, z + s * 0.018, x + 0.0035 + s * 0.0035, y + 0.0012, z + (s + 1) * 0.018, "jjan_white", CasinoStyle.LEATHER);
        }
        for (int k = 1; k <= 5; k++) for (int s = -1; s <= 1; s += 2) dot(l, s * (0.10 + k * 0.066), y, FOUL - 1.1, 0.009, CasinoStyle.LEATHER);
        // 거터와 피트, 옆 판
        for (int s = -1; s <= 1; s += 2) {
            CasinoStyle.p(l, s * H, 0, REAR + 0.02, s * W, y - BowlSim.GUTTER - 0.012, FOUL - 0.018, "jjan_wood", 0xFF2A3038);
            CasinoStyle.p(l, s * (H + 0.045), y - BowlSim.GUTTER - 0.012, M0, s * (W - 0.045), y - BowlSim.GUTTER, FOUL - 0.018, "jjan_white", 0xFF343C47);
            for (int e = 0; e < 2; e++) {
                double a = e == 0 ? H : W - 0.022;
                CasinoStyle.p(l, s * a, y - BowlSim.GUTTER - 0.012, M0, s * (a + 0.022), y - 0.045, FOUL - 0.018, "jjan_white", 0xFF3D4653);
                CasinoStyle.p(l, s * (a + (e == 0 ? 0.022 : -0.022)), y - BowlSim.GUTTER - 0.012, M0, s * (a + (e == 0 ? 0.044 : 0)), y - 0.072, FOUL - 0.018, "jjan_white", 0xFF38414D);
            }
            CasinoStyle.p(l, s * W, 0, REAR, s * HW, 0.245, FOUL - 0.018, "jjan_plank_z", CasinoStyle.WALNUT);
            CasinoStyle.p(l, s * W, 0.245, MASK_Z, s * HW, 0.26, FOUL - 0.018, "jjan_plank_z", CasinoStyle.WALNUT_EDGE);
            CasinoStyle.p(l, s * (HW - 0.03), 0.26, MASK_Z, s * HW, 0.268, FOUL - 0.018, "jjan_metal", CasinoStyle.GOLD);
            // 핀 옆의 벽
            CasinoStyle.p(l, s * W, 0.245, REAR, s * HW, MASK_Y, MASK_Z, "jjan_plank", CasinoStyle.WALNUT_DARK);
            CasinoStyle.p(l, s * W, y - 0.10, M1, s * (W + 0.006), MASK_Y, MASK_Z + 0.01, "jjan_white", 0xFF1C2430);
        }
        CasinoStyle.p(l, -W, 0, REAR, W, y - BowlSim.PIT_DEEP, M0, "jjan_wood", 0xFF14181E);
        CasinoStyle.p(l, -W, 0.02, REAR, W, MASK_Y, M1 - 0.02, "jjan_fabric", 0xFF10141B);
        // 핀을 가리는 기계: 속은 비어 있다 (핀을 들어 올리는 곳)
        CasinoStyle.p(l, -HW, MASK_Y, MASK_Z - 0.05, HW, TOP - 0.10, MASK_Z, "jjan_plank", CasinoStyle.WALNUT);
        CasinoStyle.p(l, -HW, MASK_Y, REAR, HW, TOP - 0.10, REAR + 0.05, "jjan_plank", CasinoStyle.WALNUT_DARK);
        for (int s = -1; s <= 1; s += 2) CasinoStyle.p(l, s * (HW - 0.05), MASK_Y, REAR + 0.05, s * HW, TOP - 0.10, MASK_Z - 0.05, "jjan_plank", CasinoStyle.WALNUT_DARK);
        CasinoStyle.p(l, -HW - 0.004, MASK_Y - 0.006, MASK_Z - 0.05, HW + 0.004, MASK_Y + 0.030, MASK_Z + 0.012, "jjan_metal", CasinoStyle.GOLD);
        CasinoStyle.p(l, -SCREEN_X - 0.03, SCREEN_Y0 - 0.03, MASK_Z, SCREEN_X + 0.03, SCREEN_Y1 + 0.03, MASK_Z + 0.016, "jjan_metal", CasinoStyle.GOLD_DARK);
        CasinoStyle.p(l, -SCREEN_X, SCREEN_Y0, MASK_Z + 0.016, SCREEN_X, SCREEN_Y1, MASK_Z + 0.022, "jjan_white", CasinoStyle.SCREEN);
        CasinoStyle.p(l, -HW - 0.006, TOP - 0.10, REAR, HW + 0.006, TOP - 0.06, MASK_Z + 0.04, "jjan_metal", CasinoStyle.GOLD);
        CasinoStyle.p(l, -HW, TOP - 0.06, REAR, HW, TOP - 0.03, MASK_Z + 0.03, "jjan_plank", CasinoStyle.WALNUT_DARK);
        CasinoStyle.snow(l, -HW + 0.03, TOP - 0.03, MASK_Z - 0.42, HW - 0.03, MASK_Z + 0.025, 0.035);
        for (int s = -1; s <= 1; s += 2) CasinoStyle.hollyFront(l, s * (HW - 0.12), TOP - 0.155, MASK_Z + 0.002);
        panel(l, y);
        rack(l, y);
        return List.copyOf(l);
    }

    private static void panel(List<RouletteTable.Part> l, double y) {
        double c = PANEL_X, w = PANEL_HW, f = PANEL_Z;
        CasinoStyle.p(l, c - 0.13, y, f - 0.13, c + 0.13, 0.72, f - 0.03, "jjan_plank", CasinoStyle.WALNUT);
        CasinoStyle.p(l, c - 0.24, y, f - 0.16, c + 0.24, y + 0.05, f, "jjan_wood", CasinoStyle.WALNUT_DARK);
        CasinoStyle.p(l, c - 0.24, y + 0.05, f - 0.16, c + 0.24, y + 0.062, f, "jjan_metal", CasinoStyle.GOLD_DARK);
        CasinoStyle.p(l, c - w, 0.72, f - 0.12, c + w, 1.19, f - 0.014, "jjan_plank", CasinoStyle.WALNUT_EDGE);
        CasinoStyle.p(l, c - w - 0.003, 1.19, f - 0.124, c + w + 0.003, 1.204, f - 0.008, "jjan_metal", CasinoStyle.GOLD);
        CasinoStyle.p(l, c - w - 0.003, 0.712, f - 0.124, c + w + 0.003, 0.726, f - 0.008, "jjan_metal", CasinoStyle.GOLD);
        CasinoStyle.p(l, c - w + 0.012, 0.735, f - 0.014, c + w - 0.012, 1.182, f - 0.008, "jjan_white", CasinoStyle.SCREEN);
        CasinoStyle.p(l, c + BUTTON[MINUS][2] + 0.012, ROW[0][0], f - 0.008, c + BUTTON[PLUS][1] - 0.012, ROW[0][1], f - 0.004, "jjan_white", 0xFF26303C);
        CasinoStyle.snow(l, c - w + 0.02, 1.204, f - 0.115, c + w - 0.02, f - 0.02, 0.018);
    }

    /** 공 받침대: 가죽 옆판 사이에 공이 두 줄 레일에 놓인다. */
    private static void rack(List<RouletteTable.Part> l, double y) {
        double x0 = RACK[0], z0 = RACK[1], x1 = RACK[2], z1 = RACK[3], cx = (x0 + x1) / 2;
        CasinoStyle.p(l, x0 + 0.03, y, z0 + 0.03, x1 - 0.03, y + 0.06, z1 - 0.03, "jjan_wood", CasinoStyle.WALNUT_DARK);
        CasinoStyle.p(l, x0 + 0.05, y + 0.06, z0 + 0.05, x1 - 0.05, RACK_Y - 0.10, z1 - 0.05, "jjan_plank", CasinoStyle.WALNUT);
        CasinoStyle.p(l, x0, RACK_Y - 0.10, z0, x1, RACK_Y - 0.075, z1, "jjan_metal", CasinoStyle.GOLD);
        CasinoStyle.p(l, x0 + 0.04, RACK_Y - 0.075, z0 + 0.04, x1 - 0.04, RACK_Y - 0.060, z1 - 0.04, "jjan_fabric", CasinoStyle.LEATHER_DARK);
        for (int s = -1; s <= 1; s += 2) {
            CasinoStyle.p(l, cx + s * 0.075 - 0.012, RACK_Y - 0.060, z0 + 0.06, cx + s * 0.075 + 0.012, RACK_Y - 0.030, z1 - 0.06, "jjan_metal", 0xFFC9D2DA);
            CasinoStyle.p(l, cx + s * 0.215 - 0.015, RACK_Y - 0.075, z0 + 0.01, cx + s * 0.215 + 0.015, RACK_Y, z1 - 0.01, "jjan_fabric", CasinoStyle.LEATHER);
        }
        // 공이 올라오는 덮개
        CasinoStyle.p(l, x0 + 0.02, RACK_Y - 0.075, z0 + 0.01, x1 - 0.02, RACK_Y + 0.19, z0 + 0.27, "jjan_plank", CasinoStyle.WALNUT);
        CasinoStyle.p(l, x0 + 0.015, RACK_Y + 0.19, z0 + 0.005, x1 - 0.015, RACK_Y + 0.205, z0 + 0.28, "jjan_metal", CasinoStyle.GOLD);
        CasinoStyle.p(l, cx - 0.13, RACK_Y - 0.03, z0 + 0.27, cx + 0.13, RACK_Y + 0.165, z0 + 0.274, "jjan_white", 0xFF0C0F14);
        CasinoStyle.snow(l, x0 + 0.05, RACK_Y + 0.205, z0 + 0.03, x1 - 0.05, z0 + 0.25, 0.018);
    }

    private static void dot(List<RouletteTable.Part> l, double x, double y, double z, double r, int color) {
        CasinoStyle.p(l, x - r, y, z - r * 0.45, x + r, y + 0.0012, z + r * 0.45, "jjan_white", color);
        CasinoStyle.p(l, x - r * 0.45, y, z - r, x + r * 0.45, y + 0.0012, z + r, "jjan_white", color);
    }

    /** 받침대에 놓인 k 번째 공의 가운데. */
    public static double[] rackBall(int k) {
        return new double[]{(RACK[0] + RACK[2]) / 2, RACK_Y - 0.030 + Math.sqrt(BowlSim.R * BowlSim.R - 0.063 * 0.063), RACK[3] - 0.17 - k * 0.235};
    }
}
