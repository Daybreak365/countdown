package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 복권 판매대의 모양 (서버·클라이언트·에셋 생성기 공용). 좌표는 기준 블록 가운데 바닥이 원점, +z 가 앞(놓는 사람 쪽), +x 가 놓는 사람의 오른쪽.
 * 2칸 폭(x 0·1) · 2칸 깊이(z 0 앞줄 계산대, z -1 뒷줄 눈사람 점원) · 높이 3칸. 겨울 카지노 공통 생김새(CasinoStyle).
 *
 * <p>앞줄: 호두나무 계산대(앞면 버건디 가죽 판). 계산대 위 왼쪽부터 칩 받침(칩 교환소) · 비스듬한 유리 진열장(복권 셋, 눌러서 사기)
 * · 탁상 종(눌러서 당첨 확인·정산). 기둥 둘 사이에 전광판(1등 상금·남은 장수 표)이 매달려 있다.
 * <p>뒷줄: 벽으로 둘러싼 가게 안에 눈사람 점원이 받침 위에 서 있다. 뒤 벽 선반에 복권 묶음.
 * <p>위: 눈 쌓인 지붕, 앞 처마의 가죽 차양과 전구, 지붕 위 "복권" 간판(1등 당첨 명당 횟수).
 */
public final class LotteryBooth {
    private LotteryBooth() {}

    /** 가운데 x (두 칸 사이), 반폭, 뒤·앞 끝. */
    public static final double CX = 0.5, HW = 0.96, ZB = -1.46, ZF = 0.44;
    public static final double BASE_Y = 0.06;
    /** 계산대: 몸통 뒤·앞, 윗판 아래·위 높이, 윗판 뒤·앞. */
    public static final double CZ0 = -0.42, CZ1 = 0.36, TOP_Y0 = 0.98, TOP = 1.04, TOP_Z0 = -0.46, TOP_Z1 = 0.44;
    /** 진열장: x·z 범위, 앞·뒤 유리 높이, 칸 셋. */
    public static final double CASE_X0 = CX - 0.62, CASE_X1 = CX + 0.32, CASE_Z0 = -0.30, CASE_Z1 = 0.34;
    public static final double CASE_FRONT_Y = TOP + 0.07, CASE_BACK_Y = TOP + 0.30;
    public static final int SLOTS = LotteryRules.TYPES;
    public static final double SLOT_W = (CASE_X1 - CASE_X0) / SLOTS;
    /** 탁상 종 (가운데, 받침 반폭, 누름쇠 높이). */
    public static final double BELL_X = CX + 0.62, BELL_Z = 0.12, BELL_R = 0.07;
    /** 칩 받침. */
    public static final double TRAY_X0 = CX - 0.93, TRAY_X1 = CX - 0.67, TRAY_Z0 = -0.02, TRAY_Z1 = 0.32;
    /** 눈사람 점원 (블랙잭 딜러와 같은 눈사람을 LIFT 만큼 받침 위에 세운다). */
    public static final double SNOW_X = CX, SNOW_Z = -0.96, LIFT = 0.16;
    /** 매달린 전광판: 반폭, 아래·위, 앞면 z. */
    public static final double LED_X = 0.78, LED_Y0 = 1.86, LED_Y1 = 2.17, LED_Z = 0.37;
    /** 지붕 아래 높이·두께, 처마 띠 높이. */
    public static final double ROOF_Y = 2.30, ROOF_T = 0.10, FASCIA_H = 0.10;
    /** 지붕 위 간판: 반폭, 아래·위, 뒤·앞면. */
    public static final double SIGN_X = 0.70, SIGN_Y0 = ROOF_Y + ROOF_T, SIGN_Y1 = 2.94, SIGN_Z0 = 0.10, SIGN_Z = 0.20;
    /** 처마 전구 수. */
    public static final int BULBS = 11;

    // ------------------------------------------------------------------ 누른 자리

    /** 진열장의 몇 번째 칸인지 (= 복권 종류, 아니면 -1). */
    public static int slotAt(double x, double y, double z) {
        if (x < CASE_X0 - 0.01 || x > CASE_X1 + 0.01 || y < TOP - 0.02 || y > CASE_BACK_Y + 0.04 || z < CASE_Z0 - 0.02 || z > CASE_Z1 + 0.04) return -1;
        return Math.max(0, Math.min(SLOTS - 1, (int) Math.floor((x - CASE_X0) / SLOT_W)));
    }

    public static boolean onBell(double x, double y, double z) {
        return Math.abs(x - BELL_X) < 0.11 && Math.abs(z - BELL_Z) < 0.11 && y > TOP - 0.02 && y < TOP + 0.2;
    }

    public static boolean onTray(double x, double y, double z) {
        return x > TRAY_X0 - 0.02 && x < TRAY_X1 + 0.02 && z > TRAY_Z0 - 0.04 && z < TRAY_Z1 + 0.06 && y > TOP - 0.03 && y < TOP + 0.12;
    }

    public static boolean onSnowman(double x, double y, double z) {
        double dx = x - SNOW_X, dz = z - SNOW_Z;
        return y > TOP && dx * dx + dz * dz < 0.44 * 0.44;
    }

    /** 전광판이나 지붕 위 간판 (규칙·상금표 안내). */
    public static boolean onBoard(double x, double y, double z) {
        boolean led = Math.abs(x - CX) < LED_X + 0.04 && y > LED_Y0 - 0.04 && y < LED_Y1 + 0.04 && z > LED_Z - 0.06;
        boolean sign = Math.abs(x - CX) < SIGN_X + 0.04 && y > SIGN_Y0 && y < SIGN_Y1 + 0.1;
        return led || sign;
    }

    // ------------------------------------------------------------------ 충돌 상자·칸

    public static final List<double[]> SOLID = new ArrayList<>();

    static {
        double x0 = CX - HW, x1 = CX + HW;
        SOLID.add(new double[]{x0, 0, ZB, x1, BASE_Y, ZF});
        SOLID.add(new double[]{x0, 0, TOP_Z0, x1, TOP, TOP_Z1});                                  // 계산대
        SOLID.add(new double[]{CASE_X0, TOP, CASE_Z0, CASE_X1, CASE_FRONT_Y, CASE_Z1});           // 진열장 (낮은 앞)
        SOLID.add(new double[]{CASE_X0, TOP, CASE_Z0, CASE_X1, CASE_BACK_Y, (CASE_Z0 + CASE_Z1) / 2});
        SOLID.add(new double[]{BELL_X - BELL_R, TOP, BELL_Z - BELL_R, BELL_X + BELL_R, TOP + 0.13, BELL_Z + BELL_R});
        SOLID.add(new double[]{TRAY_X0, TOP, TRAY_Z0, TRAY_X1, TOP + 0.06, TRAY_Z1});
        SOLID.add(new double[]{SNOW_X - 0.38, 0, SNOW_Z - 0.38, SNOW_X + 0.38, LIFT + 1.95, SNOW_Z + 0.38});   // 눈사람
        SOLID.add(new double[]{x0, 0, ZB, x1, ROOF_Y, ZB + 0.08});                                // 뒤 벽
        SOLID.add(new double[]{x0, 0, ZB, x0 + 0.06, ROOF_Y, CZ0});                               // 옆 벽
        SOLID.add(new double[]{x1 - 0.06, 0, ZB, x1, ROOF_Y, CZ0});
        SOLID.add(new double[]{x0, TOP, ZF - 0.12, x0 + 0.08, ROOF_Y, ZF - 0.02});                // 앞 기둥
        SOLID.add(new double[]{x1 - 0.08, TOP, ZF - 0.12, x1, ROOF_Y, ZF - 0.02});
        SOLID.add(new double[]{CX - LED_X - 0.02, LED_Y0 - 0.02, LED_Z - 0.04, CX + LED_X + 0.02, LED_Y1 + 0.02, LED_Z + 0.01});
        SOLID.add(new double[]{x0, ROOF_Y - FASCIA_H, ZB, x1, ROOF_Y + ROOF_T, ZF + 0.06});       // 지붕
        SOLID.add(new double[]{CX - SIGN_X, SIGN_Y0, SIGN_Z0, CX + SIGN_X, SIGN_Y1, SIGN_Z + 0.02});
    }

    /** 설치할 때 이 칸들 아래가 단단해야 한다 {x, z}. */
    public static final int[][] FEET = {{0, 0}, {1, 0}, {0, -1}, {1, -1}};
    public static final int MIN_X = 0, MAX_X = 1, MIN_Z = -1, MAX_Z = 0, MAX_Y = 2;
    /** 부속 블록 상태의 칸 번호 = 로컬 좌표 + OFF. */
    public static final int OFF = 1;
    private static final List<int[]> CELLS = new ArrayList<>();
    private static final Map<Long, VoxelShape> SHAPES = new HashMap<>();

    static {
        for (int x = MIN_X; x <= MAX_X; x++)
            for (int y = 0; y <= MAX_Y; y++)
                for (int z = MIN_Z; z <= MAX_Z; z++)
                    if (!(x == 0 && y == 0 && z == 0)) CELLS.add(new int[]{x, y, z});
    }

    /** 기준 칸을 뺀, 판매대가 차지하는 칸들 (2 × 3 × 2 - 1). */
    public static List<int[]> partCells() {
        return CELLS;
    }

    /** 이 칸의 충돌·선택 모양 (블록 좌표 0..1, facing 으로 회전). */
    public static synchronized VoxelShape shape(int lx, int ly, int lz, Direction facing) {
        long key = (((long) (lx + 8) * 8 + ly) * 16 + (lz + 8)) * 4 + facing.get2DDataValue();
        return SHAPES.computeIfAbsent(key, k -> build(lx, ly, lz, facing));
    }

    private static VoxelShape build(int lx, int ly, int lz, Direction facing) {
        VoxelShape out = Shapes.empty();
        for (double[] b : SOLID) {
            double x0 = Math.max(b[0], lx - 0.5), x1 = Math.min(b[3], lx + 0.5);
            double z0 = Math.max(b[2], lz - 0.5), z1 = Math.min(b[5], lz + 0.5);
            double y0 = Math.max(b[1], ly), y1 = Math.min(b[4], ly + 1);
            if (x1 - x0 < 1e-4 || z1 - z0 < 1e-4 || y1 - y0 < 1e-4) continue;
            double[] r = RouletteTable.rotate(x0 - (lx - 0.5), x1 - (lx - 0.5), z0 - (lz - 0.5), z1 - (lz - 0.5), facing);
            out = Shapes.or(out, Shapes.box(r[0], y0 - ly, r[2], r[1], y1 - ly, r[3]));
        }
        return out.isEmpty() ? Shapes.box(0.3, 0, 0.3, 0.7, 0.1, 0.7) : out.optimize();
    }

    // ------------------------------------------------------------------ 겉모습 (움직이지 않는 부분)

    public static final int WALNUT = CasinoStyle.WALNUT, WALNUT_DARK = CasinoStyle.WALNUT_DARK, WALNUT_EDGE = CasinoStyle.WALNUT_EDGE;
    public static final int LEATHER = CasinoStyle.LEATHER, LEATHER_HI = CasinoStyle.LEATHER_HI, LEATHER_DARK = CasinoStyle.LEATHER_DARK;
    public static final int GOLD = CasinoStyle.GOLD, GOLD_DARK = CasinoStyle.GOLD_DARK, BRASS = CasinoStyle.BRASS, SCREEN = CasinoStyle.SCREEN;
    /** 복권 묶음 색 (눈꽃 남색 · 붉은 양 빨강 · 빙고 금). */
    public static final int[] TICKET_COLOR = {0xFF233A6E, 0xFFC0303A, 0xFFE0B341};

    public static final List<RouletteTable.Part> PARTS = buildParts();
    /** 눈사람 머리 (모자·얼굴 포함): 렌더러가 목을 축으로 돌려 그린다. */
    public static final List<RouletteTable.Part> HEAD = lift(BlackjackTable.snowmanHead(SNOW_X, SNOW_Z));
    /** 눈사람 목 높이 (머리가 도는 축)와 어깨. */
    public static final double NECK_Y = BlackjackTable.NECK_Y + LIFT, SHOULDER_Y = BlackjackTable.SHOULDER_Y + LIFT, SHOULDER_X = BlackjackTable.SHOULDER_X;

    private static void p(List<RouletteTable.Part> l, double xa, double ya, double za, double xb, double yb, double zb, String tex, int color) {
        CasinoStyle.p(l, xa, ya, za, xb, yb, zb, tex, color);
    }

    private static List<RouletteTable.Part> lift(List<RouletteTable.Part> in) {
        List<RouletteTable.Part> out = new ArrayList<>();
        for (RouletteTable.Part q : in) out.add(new RouletteTable.Part(q.x0(), (float) (q.y0() + LIFT), q.z0(), q.x1(), (float) (q.y1() + LIFT), q.z1(),
                q.texture(), q.color(), q.translucent()));
        return List.copyOf(out);
    }

    private static List<RouletteTable.Part> buildParts() {
        List<RouletteTable.Part> l = new ArrayList<>();
        double x0 = CX - HW, x1 = CX + HW;
        // ---- 바닥 판: 짙은 호두나무, 앞 끝 금 띠
        p(l, x0 - 0.02, 0, ZB - 0.02, x1 + 0.02, BASE_Y, ZF + 0.02, "jjan_wood", WALNUT_DARK);
        p(l, x0 - 0.022, BASE_Y - 0.02, ZF, x1 + 0.022, BASE_Y - 0.005, ZF + 0.024, "jjan_metal", GOLD);

        // ---- 계산대 몸통: 호두나무 상자, 양 끝 기둥, 앞면 버건디 가죽 판(금 테·단추·금 눈송이 둘), 발판
        double fz = CZ1;
        p(l, x0, BASE_Y, CZ0, x1, TOP_Y0, fz - 0.02, "jjan_plank", WALNUT);
        for (double s : new double[]{-1, 1}) {
            double e = CX + s * HW, ei = CX + s * (HW - 0.09);
            p(l, e, BASE_Y, fz - 0.02, ei, TOP_Y0, fz + 0.012, "jjan_plank", WALNUT_EDGE);
            p(l, e, 0.5, fz + 0.012, ei, 0.53, fz + 0.018, "jjan_metal", GOLD);
        }
        p(l, x0, BASE_Y, fz - 0.02, x1, 0.14, fz + 0.016, "jjan_plank", WALNUT_DARK);
        p(l, x0, 0.14, fz + 0.004, x1, 0.152, fz + 0.02, "jjan_metal", GOLD);
        double py0 = 0.2, py1 = 0.9, px = HW - 0.12;
        p(l, CX - px - 0.014, py0 - 0.014, fz - 0.02, CX + px + 0.014, py1 + 0.014, fz - 0.004, "jjan_metal", GOLD_DARK);
        p(l, CX - px, py0, fz - 0.004, CX + px, py1, fz + 0.004, "jjan_fabric", LEATHER);
        for (double sx : new double[]{-1, 1}) for (double y : new double[]{py0 + 0.035, py1 - 0.035})
            p(l, CX + sx * (px - 0.04) - 0.012, y - 0.012, fz + 0.004, CX + sx * (px - 0.04) + 0.012, y + 0.012, fz + 0.01, "jjan_metal", GOLD);
        for (double sx : new double[]{-1, 1}) snowflakeFront(l, CX + sx * (px - 0.2), (py0 + py1) / 2 + 0.06, fz + 0.004, 0.024, GOLD, GOLD_DARK);
        CasinoStyle.hollyFront(l, CX - px + 0.08, py1 - 0.08, fz + 0.006);
        // ---- 윗판: 호두나무 판, 앞 끝 금 띠, 정산 자리의 짙은 가죽 깔판
        p(l, x0 - 0.02, TOP_Y0, TOP_Z0, x1 + 0.02, TOP, TOP_Z1, "jjan_plank", WALNUT_EDGE);
        p(l, x0 - 0.022, TOP_Y0 + 0.016, TOP_Z1 - 0.004, x1 + 0.022, TOP_Y0 + 0.032, TOP_Z1 + 0.004, "jjan_metal", GOLD);
        p(l, BELL_X - 0.15, TOP, -0.08, BELL_X + 0.12, TOP + 0.004, TOP_Z1 - 0.05, "jjan_fabric", LEATHER_DARK);

        // ---- 진열장: 짙은 호두나무 받침, 버건디 벨벳 바닥, 뒤 벽, 계단진 옆 벽, 앞 턱, 칸막이 (유리와 복권은 렌더러)
        p(l, CASE_X0, TOP, CASE_Z0, CASE_X1, TOP + 0.04, CASE_Z1, "jjan_plank", WALNUT_DARK);
        p(l, CASE_X0 + 0.02, TOP + 0.04, CASE_Z0 + 0.02, CASE_X1 - 0.02, TOP + 0.046, CASE_Z1 - 0.03, "jjan_fabric", LEATHER_DARK);
        p(l, CASE_X0, TOP + 0.04, CASE_Z0, CASE_X1, CASE_BACK_Y, CASE_Z0 + 0.025, "jjan_plank", WALNUT);
        p(l, CASE_X0 - 0.006, CASE_BACK_Y, CASE_Z0 - 0.006, CASE_X1 + 0.006, CASE_BACK_Y + 0.014, CASE_Z0 + 0.03, "jjan_metal", GOLD);
        int steps = 6;
        for (int i = 0; i < steps; i++) {
            double za = CASE_Z0 + (CASE_Z1 - CASE_Z0) * i / steps, zb = CASE_Z0 + (CASE_Z1 - CASE_Z0) * (i + 1) / steps;
            double yy = CASE_BACK_Y + (CASE_FRONT_Y - CASE_BACK_Y) * (i + 0.5) / steps;
            for (double xx : new double[]{CASE_X0, CASE_X1 - 0.022}) p(l, xx, TOP + 0.04, za, xx + 0.022, yy, zb, "jjan_plank", WALNUT_EDGE);
        }
        p(l, CASE_X0, TOP + 0.04, CASE_Z1 - 0.03, CASE_X1, CASE_FRONT_Y, CASE_Z1, "jjan_plank", WALNUT_EDGE);
        p(l, CASE_X0 - 0.004, CASE_FRONT_Y - 0.012, CASE_Z1 - 0.004, CASE_X1 + 0.004, CASE_FRONT_Y, CASE_Z1 + 0.004, "jjan_metal", GOLD);
        for (int k = 1; k < SLOTS; k++) {
            double xx = CASE_X0 + k * SLOT_W;
            p(l, xx - 0.006, TOP + 0.04, CASE_Z0 + 0.025, xx + 0.006, TOP + 0.09, CASE_Z1 - 0.03, "jjan_metal", GOLD_DARK);
        }

        // ---- 칩 받침: 금 쟁반, 칩 다섯 더미
        p(l, TRAY_X0, TOP, TRAY_Z0, TRAY_X1, TOP + 0.012, TRAY_Z1, "jjan_metal", GOLD_DARK);
        p(l, TRAY_X0, TOP + 0.012, TRAY_Z0, TRAY_X1, TOP + 0.04, TRAY_Z0 + 0.014, "jjan_metal", GOLD);
        p(l, TRAY_X0, TOP + 0.012, TRAY_Z1 - 0.014, TRAY_X1, TOP + 0.04, TRAY_Z1, "jjan_metal", GOLD);
        for (double xx : new double[]{TRAY_X0, TRAY_X1 - 0.014}) p(l, xx, TOP + 0.012, TRAY_Z0, xx + 0.014, TOP + 0.04, TRAY_Z1, "jjan_metal", GOLD);
        for (int t = 0; t < CasinoChips.MATERIALS; t++) {
            double cx = TRAY_X0 + 0.05 + (t % 3) * 0.08, cz = TRAY_Z0 + 0.08 + (t / 3) * 0.14 + (t % 2) * 0.02;
            int stack = 2 + (t * 2 + 1) % 4;
            for (int c = 0; c < stack; c++) {
                int col = 0xFF000000 | (c % 2 == 0 ? CasinoChips.BODY[t] : CasinoChips.SHADE[t]);
                p(l, cx - 0.032, TOP + 0.012 + c * 0.012, cz - 0.032, cx + 0.032, TOP + 0.012 + (c + 1) * 0.012, cz + 0.032, "jjan_white", col);
            }
        }

        // ---- 탁상 종 받침 (놋쇠 종 몸통과 누름쇠는 렌더러가 눌림을 그린다)
        p(l, BELL_X - BELL_R - 0.01, TOP + 0.004, BELL_Z - BELL_R - 0.01, BELL_X + BELL_R + 0.01, TOP + 0.022, BELL_Z + BELL_R + 0.01, "jjan_wood", WALNUT_DARK);

        // ---- 가게 안: 뒤 벽(호두나무, 가운데 가죽 판), 선반과 복권 묶음, 옆 벽(바깥 가죽 판·금 테·호랑가시), 눈사람 받침과 몸
        p(l, x0, BASE_Y, ZB, x1, ROOF_Y, ZB + 0.08, "jjan_plank", WALNUT);
        p(l, CX - 0.6, 0.9, ZB + 0.08, CX + 0.6, 2.2, ZB + 0.09, "jjan_metal", GOLD_DARK);
        p(l, CX - 0.585, 0.915, ZB + 0.09, CX + 0.585, 2.185, ZB + 0.096, "jjan_fabric", LEATHER_DARK);
        for (double s : new double[]{-1, 1}) {
            double sx0 = CX + s * 0.46, sx1 = CX + s * 0.88;
            p(l, Math.min(sx0, sx1), 1.46, ZB + 0.08, Math.max(sx0, sx1), 1.49, ZB + 0.26, "jjan_plank", WALNUT_EDGE);
            p(l, Math.min(sx0, sx1), 1.44, ZB + 0.25, Math.max(sx0, sx1), 1.46, ZB + 0.262, "jjan_metal", GOLD);
            for (int k = 0; k < 3; k++) {
                double bx = CX + s * (0.52 + k * 0.12);
                int col = TICKET_COLOR[(k + (s > 0 ? 1 : 0)) % 3];
                for (int j = 0; j < 3 - (k % 2); j++)
                    p(l, bx - 0.05, 1.49 + j * 0.024, ZB + 0.11, bx + 0.05, 1.49 + (j + 1) * 0.024 - 0.003, ZB + 0.22, "jjan_white", j % 2 == 0 ? col : 0xFFF4EFE3);
            }
        }
        for (double s : new double[]{-1, 1}) {
            double e = CX + s * HW, ei = CX + s * (HW - 0.06);
            p(l, Math.min(e, ei), BASE_Y, ZB, Math.max(e, ei), ROOF_Y, CZ0, "jjan_plank", WALNUT);
            double out = e + s * 0.006;
            p(l, Math.min(e, out), 0.3, ZB + 0.1, Math.max(e, out), 2.05, CZ0 - 0.08, "jjan_metal", GOLD_DARK);
            double out2 = e + s * 0.01;
            p(l, Math.min(e, out2), 0.32, ZB + 0.12, Math.max(e, out2), 2.03, CZ0 - 0.1, "jjan_fabric", LEATHER);
            p(l, Math.min(e, ei) - 0.004, BASE_Y, CZ0 - 0.02, Math.max(e, ei) + 0.004, ROOF_Y, CZ0 + 0.004, "jjan_metal", GOLD_DARK);   // 벽 끝면보다 살짝 앞 (같은 면이면 그리는 순서에 따라 나무가 보인다)
        }
        p(l, SNOW_X - 0.42, BASE_Y, SNOW_Z - 0.38, SNOW_X + 0.42, LIFT, SNOW_Z + 0.38, "jjan_wood", WALNUT_DARK);
        List<RouletteTable.Part> body = new ArrayList<>();
        BlackjackTable.snowmanBody(body, SNOW_X, SNOW_Z);
        l.addAll(lift(body));

        // ---- 앞 기둥 둘: 호두나무, 금 띠 셋
        for (double s : new double[]{-1, 1}) {
            double e = CX + s * HW, ei = CX + s * (HW - 0.08);
            p(l, Math.min(e, ei), TOP, ZF - 0.12, Math.max(e, ei), ROOF_Y - FASCIA_H, ZF - 0.02, "jjan_plank", WALNUT_EDGE);
            for (double y : new double[]{TOP + 0.05, 1.68, ROOF_Y - FASCIA_H - 0.05})
                p(l, Math.min(e, ei) - 0.006, y - 0.012, ZF - 0.126, Math.max(e, ei) + 0.006, y + 0.012, ZF - 0.014, "jjan_metal", GOLD);
        }

        // ---- 매달린 전광판: 금 사슬 둘, 금 테, 검푸른 판 (글자는 렌더러)
        for (double s : new double[]{-1, 1}) p(l, CX + s * 0.6 - 0.008, LED_Y1 + 0.02, LED_Z - 0.024, CX + s * 0.6 + 0.008, ROOF_Y - FASCIA_H, LED_Z - 0.008, "jjan_metal", GOLD_DARK);
        p(l, CX - LED_X - 0.02, LED_Y0 - 0.02, LED_Z - 0.04, CX + LED_X + 0.02, LED_Y1 + 0.02, LED_Z, "jjan_metal", GOLD);
        p(l, CX - LED_X, LED_Y0, LED_Z, CX + LED_X, LED_Y1, LED_Z + 0.003, "jjan_white", SCREEN);

        // ---- 지붕: 짙은 호두나무 판, 앞 처마 가죽 띠(금 테 둘), 처마 밑 가죽 차양 물결, 눈
        p(l, x0 - 0.04, ROOF_Y, ZB - 0.04, x1 + 0.04, ROOF_Y + ROOF_T, ZF + 0.08, "jjan_plank", WALNUT_DARK);
        p(l, x0 - 0.04, ROOF_Y - FASCIA_H, ZF - 0.02, x1 + 0.04, ROOF_Y, ZF + 0.08, "jjan_fabric", LEATHER);
        p(l, x0 - 0.044, ROOF_Y - 0.012, ZF + 0.076, x1 + 0.044, ROOF_Y, ZF + 0.086, "jjan_metal", GOLD);
        p(l, x0 - 0.044, ROOF_Y - FASCIA_H, ZF + 0.076, x1 + 0.044, ROOF_Y - FASCIA_H + 0.012, ZF + 0.086, "jjan_metal", GOLD);
        int tabs = 12;
        double tw = (x1 - x0 + 0.08) / tabs;
        for (int k = 0; k < tabs; k++) {
            double a = x0 - 0.04 + k * tw;
            p(l, a + 0.006, ROOF_Y - FASCIA_H - 0.05, ZF + 0.05, a + tw - 0.006, ROOF_Y - FASCIA_H, ZF + 0.07, "jjan_fabric", k % 2 == 0 ? LEATHER_HI : LEATHER);
            p(l, a + tw * 0.3, ROOF_Y - FASCIA_H - 0.07, ZF + 0.05, a + tw * 0.7, ROOF_Y - FASCIA_H - 0.05, ZF + 0.07, "jjan_fabric", k % 2 == 0 ? LEATHER_HI : LEATHER);
        }
        CasinoStyle.snow(l, x0, ROOF_Y + ROOF_T, ZB - 0.02, x1, ZF + 0.06, 0.03);
        // 전구 받침 (전구는 렌더러가 켜고 끈다)
        for (double[] b : bulbSpots()) p(l, b[0] - 0.02, b[1] - 0.02, ZF + 0.084, b[0] + 0.02, b[1] + 0.02, ZF + 0.09, "jjan_metal", BRASS);

        // ---- 간판: 가죽 판, 금 테, 가운데 검푸른 글자판, 둥근 어깨, 위에 쌓인 눈과 호랑가시
        double sz0 = SIGN_Z0, sz = SIGN_Z, sy0 = SIGN_Y0 + 0.03;
        p(l, CX - SIGN_X, sy0 - 0.03, sz0, CX + SIGN_X, SIGN_Y1 - 0.06, sz, "jjan_fabric", LEATHER);
        p(l, CX - SIGN_X + 0.08, SIGN_Y1 - 0.06, sz0, CX + SIGN_X - 0.08, SIGN_Y1, sz, "jjan_fabric", LEATHER);
        for (double s : new double[]{-1, 1}) {
            double e = CX + s * SIGN_X;
            p(l, Math.min(e, e - s * 0.024), sy0 - 0.03, sz - 0.004, Math.max(e, e - s * 0.024), SIGN_Y1 - 0.06, sz + 0.006, "jjan_metal", GOLD);
            double a = CX + s * (SIGN_X - 0.08);
            p(l, Math.min(e, a), SIGN_Y1 - 0.075, sz - 0.004, Math.max(e, a), SIGN_Y1 - 0.051, sz + 0.006, "jjan_metal", GOLD);
            p(l, a - 0.012, SIGN_Y1 - 0.06, sz - 0.004, a + 0.012, SIGN_Y1, sz + 0.006, "jjan_metal", GOLD);
        }
        p(l, CX - SIGN_X + 0.08, SIGN_Y1 - 0.016, sz - 0.004, CX + SIGN_X - 0.08, SIGN_Y1 + 0.008, sz + 0.006, "jjan_metal", GOLD);
        p(l, CX - SIGN_X, sy0 - 0.03, sz - 0.004, CX + SIGN_X, sy0 - 0.006, sz + 0.006, "jjan_metal", GOLD);
        p(l, CX - SIGN_X + 0.05, sy0 + 0.02, sz, CX + SIGN_X - 0.05, SIGN_Y1 - 0.09, sz + 0.006, "jjan_metal", GOLD_DARK);
        p(l, CX - SIGN_X + 0.066, sy0 + 0.036, sz + 0.006, CX + SIGN_X - 0.066, SIGN_Y1 - 0.106, sz + 0.008, "jjan_white", SCREEN);
        CasinoStyle.snow(l, CX - SIGN_X + 0.09, SIGN_Y1 + 0.008, sz0 - 0.01, CX + SIGN_X - 0.09, sz + 0.01, 0.028);
        CasinoStyle.hollyFront(l, CX + SIGN_X - 0.1, SIGN_Y1 - 0.11, sz + 0.008);
        return List.copyOf(l);
    }

    /** 처마 전구 자리 {x, y} (앞면 z = ZF + 0.09). */
    public static List<double[]> bulbSpots() {
        List<double[]> out = new ArrayList<>();
        double x0 = CX - HW + 0.04, x1 = CX + HW - 0.04, y = ROOF_Y - FASCIA_H / 2;
        for (int i = 0; i < BULBS; i++) out.add(new double[]{x0 + (x1 - x0) * i / (BULBS - 1), y});
        return out;
    }

    /** 진열장 칸 k 에 비스듬히 기대 놓인 복권의 네 귀 (앞 아래 → 뒤 위): {x0, x1, 앞 y, 앞 z, 뒤 y, 뒤 z}. */
    public static double[] displayTicket(int k) {
        double xc = CASE_X0 + (k + 0.5) * SLOT_W;
        double aspect = LotteryRules.H[k] / (double) LotteryRules.W[k];
        double w = SLOT_W - 0.04, len = w * aspect;
        double fy = TOP + 0.05, fzz = CASE_Z1 - 0.12;
        double ang = Math.toRadians(25);
        return new double[]{xc - w / 2, xc + w / 2, fy, fzz, fy + Math.sin(ang) * len, fzz - Math.cos(ang) * len};
    }

    /** 앞(+z)을 보는 7x7 픽셀 눈송이 상감. */
    private static void snowflakeFront(List<RouletteTable.Part> l, double cx, double cy, double z, double k, int color, int center) {
        String[] pat = {"...#...", ".#.#.#.", "..###..", "#######", "..###..", ".#.#.#.", "...#..."};
        for (int r = 0; r < 7; r++) {
            for (int c = 0; c < 7; c++) {
                if (pat[r].charAt(c) != '#') continue;
                double xx = cx + (c - 3.5) * k, yy = cy + (3.5 - r - 1) * k;
                p(l, xx, yy, z - 0.001, xx + k, yy + k, z + 0.005, "jjan_metal", r == 3 && c == 3 ? center : color);
            }
        }
    }
}
