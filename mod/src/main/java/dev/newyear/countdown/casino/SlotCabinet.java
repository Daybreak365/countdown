package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 슬롯머신 캐비닛의 모양 (서버·클라이언트·에셋 생성기 공용). 좌표는 기준 블록 가운데 바닥이 원점, +z 가 앞(놓는 사람 쪽).
 * 1칸 폭·1칸 깊이에 높이 3칸(맨 위 칸은 잭팟 간판). 겨울 카지노 공통 생김새(CasinoStyle): 호두나무 몸체, 버건디 가죽 판,
 * 금 테, 검푸른 전광판, 간판 위의 눈과 호랑가시.
 *
 * 아래부터: 받침 → 가죽 판 몸통(가운데 아래 지급 칩 받침 = 칩 교환소) → 버튼 받침대(베팅 −·+, SPIN) → 릴 창(릴 셋, 금 칸막이)
 * → 전광판(판돈·당첨) → 금 왕관 몰딩 → 잭팟 간판(전구 테두리). 오른쪽 옆에 레버.
 */
public final class SlotCabinet {
    private SlotCabinet() {}

    public static final double PX = 1.0 / 32.0;
    /** 몸통 반폭·뒤·앞. */
    public static final double W = 0.40, BACK = -0.36, FRONT = 0.30;
    public static final double BASE_Y = 0.08;
    /** 버튼 받침대: 윗면 높이, 앞 끝. */
    public static final double DECK_Y0 = 0.90, DECK_Y = 1.0, DECK_Z1 = 0.47;
    /** 릴 창 (앞면 z = FRONT). */
    public static final double WIN_X = 0.30, WIN_Y0 = 1.10, WIN_Y1 = 1.58;
    /** 릴: 가운데 x, 반폭, 축 높이·깊이, 반지름, 한 칸 각도. */
    public static final double[] REEL_X = {-0.205, 0, 0.205};
    public static final double REEL_HW = 0.085, AXIS_Y = (WIN_Y0 + WIN_Y1) / 2, R_REEL = 0.24, AXIS_Z = FRONT - 0.03 - R_REEL;
    public static final double STEP = Math.toRadians(40);
    /** 무늬 한 칸의 높이 (릴 둘레 위 한 칸). */
    public static final double CELL_H = 2 * R_REEL * Math.sin(STEP / 2);
    /** 전광판. */
    public static final double LED_X = 0.30, LED_Y0 = 1.63, LED_Y1 = 1.78;
    /** 왕관 몰딩 위 = 간판 바닥. */
    public static final double CROWN_Y = 1.92;
    /** 잭팟 간판: 반폭, 아래·위, 앞면 z, 가운데 글자판. */
    public static final double SIGN_X = 0.38, SIGN_Y0 = 1.94, SIGN_Y1 = 2.34, SIGN_Z0 = -0.06, SIGN_Z = 0.07;
    public static final double SCREEN_X = 0.29, SCREEN_Y0 = 2.0, SCREEN_Y1 = 2.24;
    /** 간판 테두리 전구 수. */
    public static final int BULBS = 18;
    /** 지급 칩 받침 (몸통 앞 아래로 튀어나온 금 그릇): 반폭, 바닥·입구 위 높이, 그릇 깊이·벽 높이. */
    public static final double TRAY_X = 0.21, TRAY_Y0 = 0.24, TRAY_Y1 = 0.40, TRAY_D = 0.085, TRAY_H = 0.07;
    /** 버튼: {x0, x1}, 받침대 위 z 범위와 높이. 0 = 베팅 −, 1 = 베팅 +, 2 = SPIN. */
    public static final double[][] BTN = {{-0.31, -0.19}, {-0.16, -0.04}, {0.04, 0.31}};
    public static final double BTN_Z0 = 0.33, BTN_Z1 = 0.43, BTN_H = 0.022;
    public static final int MINUS = 0, PLUS = 1, SPIN = 2;
    /** 레버: 축 자리, 팔 길이, 손잡이 공 반지름, 쉬는 각도·끝까지 당긴 각도 (라디안, 앞으로 +). */
    public static final double LEVER_X = 0.452, LEVER_Y = 1.22, LEVER_Z = 0.02, LEVER_LEN = 0.40, LEVER_KNOB = 0.042;
    public static final double LEVER_REST = -0.21, LEVER_PULL = 1.31;

    // ------------------------------------------------------------------ 누른 자리

    public static boolean onLever(double x, double y, double z) {
        return x > W - 0.01 && y > LEVER_Y - 0.08 && y < LEVER_Y + LEVER_LEN + 0.08 && z > -0.16 && z < 0.16;
    }

    /** 누른 버튼 (없으면 -1). */
    public static int buttonAt(double x, double y, double z) {
        if (y < DECK_Y - 0.01 || y > DECK_Y + 0.08 || z < BTN_Z0 - 0.02 || z > BTN_Z1 + 0.02) return -1;
        for (int k = 0; k < BTN.length; k++) if (x >= BTN[k][0] - 0.01 && x <= BTN[k][1] + 0.01) return k;
        return -1;
    }

    public static boolean onTray(double x, double y, double z) {
        return Math.abs(x) < TRAY_X + 0.02 && y > TRAY_Y0 - 0.03 && y < TRAY_Y1 + 0.03 && z > FRONT - 0.05;
    }

    public static boolean onReels(double x, double y, double z) {
        return Math.abs(x) < WIN_X + 0.03 && y > WIN_Y0 - 0.03 && y < WIN_Y1 + 0.03 && z > FRONT - 0.1;
    }

    // ------------------------------------------------------------------ 충돌 상자·칸

    public static final List<double[]> SOLID = new ArrayList<>();
    /** 설치할 때 이 아래가 단단해야 한다. */
    public static final double[][] LEGS = {{0, 0}};

    static {
        SOLID.add(new double[]{-W, 0, BACK, W, CROWN_Y, FRONT});
        SOLID.add(new double[]{-W, DECK_Y0, FRONT, W, DECK_Y + 0.03, DECK_Z1});
        SOLID.add(new double[]{-SIGN_X, CROWN_Y, SIGN_Z0, SIGN_X, SIGN_Y1 + 0.08, SIGN_Z + 0.02});
        SOLID.add(new double[]{W, LEVER_Y - 0.08, -0.14, 0.497, LEVER_Y + LEVER_LEN + 0.06, 0.14});
        SOLID.add(new double[]{-TRAY_X - 0.02, TRAY_Y0 - 0.02, FRONT, TRAY_X + 0.02, TRAY_Y0 + TRAY_H, FRONT + TRAY_D});
    }

    public static final int MAX_Y = 2;
    private static final List<int[]> CELLS = List.of(new int[]{0, 1, 0}, new int[]{0, 2, 0});
    private static final Map<Long, VoxelShape> SHAPES = new HashMap<>();

    /** 기준 칸을 뺀, 구조물이 차지하는 칸들 (위로 두 칸). */
    public static List<int[]> partCells() {
        return CELLS;
    }

    public static synchronized VoxelShape shape(int ly, Direction facing) {
        long key = ly * 4L + facing.get2DDataValue();
        return SHAPES.computeIfAbsent(key, k -> build(ly, facing));
    }

    private static VoxelShape build(int ly, Direction facing) {
        VoxelShape out = Shapes.empty();
        for (double[] b : SOLID) {
            double y0 = Math.max(b[1], ly), y1 = Math.min(b[4], ly + 1);
            if (y1 - y0 < 1e-4) continue;
            double[] r = RouletteTable.rotate(b[0] + 0.5, b[3] + 0.5, b[2] + 0.5, b[5] + 0.5, facing);
            out = Shapes.or(out, Shapes.box(r[0], y0 - ly, r[2], r[1], y1 - ly, r[3]));
        }
        return out.isEmpty() ? Shapes.box(0.3, 0, 0.3, 0.7, 0.1, 0.7) : out.optimize();
    }

    // ------------------------------------------------------------------ 겉모습 (움직이지 않는 부분)

    public static final int WALNUT = CasinoStyle.WALNUT, WALNUT_DARK = CasinoStyle.WALNUT_DARK, WALNUT_EDGE = CasinoStyle.WALNUT_EDGE;
    public static final int LEATHER = CasinoStyle.LEATHER, LEATHER_HI = CasinoStyle.LEATHER_HI, LEATHER_DARK = CasinoStyle.LEATHER_DARK;
    public static final int GOLD = CasinoStyle.GOLD, GOLD_DARK = CasinoStyle.GOLD_DARK, BRASS = CasinoStyle.BRASS, SCREEN = CasinoStyle.SCREEN;
    /** 릴 뒤 어두운 속, 버튼 색 (베팅 = 짙은 남색, SPIN = 붉은 옻칠). */
    public static final int CAVITY = 0xFF0E0B0A, BTN_BET = 0xFF2A3D6E, BTN_SPIN = 0xFFB0222C;

    public static final List<RouletteTable.Part> PARTS = buildParts();

    private static void p(List<RouletteTable.Part> l, double xa, double ya, double za, double xb, double yb, double zb, String tex, int color) {
        CasinoStyle.p(l, xa, ya, za, xb, yb, zb, tex, color);
    }

    private static List<RouletteTable.Part> buildParts() {
        List<RouletteTable.Part> l = new ArrayList<>();
        double f = FRONT;
        // ---- 받침: 짙은 호두나무 받침과 금 띠
        p(l, -W - 0.02, 0, BACK - 0.02, W + 0.02, BASE_Y, f + 0.04, "jjan_wood", WALNUT_DARK);
        p(l, -W - 0.022, BASE_Y - 0.02, BACK - 0.022, W + 0.022, BASE_Y - 0.005, f + 0.042, "jjan_metal", GOLD);
        // ---- 아래 몸통: 호두나무 상자, 앞면 버건디 가죽 판(금 테, 금 상감 눈송이), 지급 칩 받침
        p(l, -W, BASE_Y, BACK, W, DECK_Y0, f - 0.02, "jjan_plank", WALNUT);
        for (double s : new double[]{-1, 1}) p(l, s * W, BASE_Y, f - 0.02, s * (W - 0.03), DECK_Y0, f, "jjan_plank", WALNUT_EDGE);
        double py0 = TRAY_Y1 + 0.05, py1 = DECK_Y0 - 0.05;
        p(l, -W + 0.03, BASE_Y, f - 0.022, W - 0.03, DECK_Y0, f - 0.01, "jjan_plank", WALNUT);
        p(l, -W + 0.055, py0 - 0.012, f - 0.01, W - 0.055, py1 + 0.012, f - 0.004, "jjan_metal", GOLD_DARK);
        p(l, -W + 0.067, py0, f - 0.004, W - 0.067, py1, f + 0.004, "jjan_fabric", LEATHER);
        // 가죽 판 단추 장식 (네 귀퉁이 금 못) 과 가운데 금 눈송이
        for (double sx : new double[]{-1, 1}) for (double y : new double[]{py0 + 0.03, py1 - 0.03})
            p(l, sx * (W - 0.1) - 0.012, y - 0.012, f + 0.004, sx * (W - 0.1) + 0.012, y + 0.012, f + 0.01, "jjan_metal", GOLD);
        snowflakeFront(l, 0, (py0 + py1) / 2, f + 0.004, 0.026, GOLD, GOLD_DARK);
        // 지급 칩 받침: 몸통 앞 아래로 튀어나온 금 그릇, 뒤의 어두운 칩 나오는 입구, 안에 칩 몇 더미
        p(l, -TRAY_X - 0.02, TRAY_Y0 - 0.02, f - 0.01, TRAY_X + 0.02, TRAY_Y1 + 0.02, f + 0.004, "jjan_metal", GOLD_DARK);
        p(l, -TRAY_X + 0.02, TRAY_Y0 + 0.02, f + 0.004, TRAY_X - 0.02, TRAY_Y1, f + 0.006, "jjan_white", CAVITY);
        p(l, -TRAY_X - 0.02, TRAY_Y0 - 0.02, f, TRAY_X + 0.02, TRAY_Y0, f + TRAY_D, "jjan_metal", GOLD_DARK);
        p(l, -TRAY_X - 0.02, TRAY_Y0, f + TRAY_D - 0.012, TRAY_X + 0.02, TRAY_Y0 + TRAY_H, f + TRAY_D, "jjan_metal", GOLD);
        for (double s : new double[]{-1, 1}) p(l, s * TRAY_X, TRAY_Y0, f, s * (TRAY_X + 0.02), TRAY_Y0 + TRAY_H, f + TRAY_D - 0.012, "jjan_metal", GOLD);
        double cw = (2 * TRAY_X - 0.04) / 5;
        for (int t = 0; t < CasinoChips.MATERIALS; t++) {
            double x0 = -TRAY_X + 0.02 + t * cw + 0.006, x1 = x0 + cw - 0.012;
            int stack = 1 + (t * 3 + 1) % 3;
            double cz = f + TRAY_D / 2 - 0.006;
            for (int c = 0; c < stack; c++) {
                int col = 0xFF000000 | (c % 2 == 0 ? CasinoChips.BODY[t] : CasinoChips.SHADE[t]);
                p(l, x0, TRAY_Y0 + c * 0.012, cz - (x1 - x0) / 2, x1, TRAY_Y0 + (c + 1) * 0.012, cz + (x1 - x0) / 2, "jjan_white", col);
            }
        }
        // ---- 버튼 받침대: 호두나무 판, 앞 끝 금 띠, 버튼 자리 금 테 (버튼 윗면 색과 글자는 렌더러가 그린다)
        p(l, -W, DECK_Y0, f - 0.02, W, DECK_Y, DECK_Z1, "jjan_plank", WALNUT_EDGE);
        p(l, -W - 0.004, DECK_Y0 + 0.02, DECK_Z1 - 0.004, W + 0.004, DECK_Y0 + 0.035, DECK_Z1 + 0.004, "jjan_metal", GOLD);
        p(l, -W + 0.02, DECK_Y - 0.004, f + 0.01, W - 0.02, DECK_Y + 0.002, DECK_Z1 - 0.02, "jjan_fabric", LEATHER_DARK);
        for (int k = 0; k < BTN.length; k++) {
            p(l, BTN[k][0] - 0.012, DECK_Y, BTN_Z0 - 0.012, BTN[k][1] + 0.012, DECK_Y + 0.008, BTN_Z1 + 0.012, "jjan_metal", GOLD_DARK);
            p(l, BTN[k][0], DECK_Y + 0.008, BTN_Z0, BTN[k][1], DECK_Y + BTN_H, BTN_Z1, "jjan_white", k == SPIN ? BTN_SPIN : BTN_BET);
        }
        // ---- 위 몸통: 릴 뒤 몸통, 양옆 벽, 릴 창 둘레 앞판, 금 창틀과 칸막이, 어두운 속
        double top = CROWN_Y;
        p(l, -W, DECK_Y, BACK, W, top, AXIS_Z - 0.08, "jjan_plank", WALNUT);
        for (double s : new double[]{-1, 1}) {
            p(l, s * (WIN_X + 0.03), DECK_Y, AXIS_Z - 0.08, s * W, top, f, "jjan_plank", WALNUT);
            p(l, s * (W - 0.012), DECK_Y, f - 0.004, s * (W + 0.004), top, f + 0.008, "jjan_metal", GOLD_DARK);
        }
        p(l, -WIN_X - 0.03, DECK_Y, AXIS_Z - 0.08, WIN_X + 0.03, WIN_Y0 - 0.03, f, "jjan_plank", WALNUT);
        p(l, -WIN_X - 0.03, WIN_Y1 + 0.03, AXIS_Z - 0.08, WIN_X + 0.03, top, f, "jjan_plank", WALNUT);
        p(l, -WIN_X - 0.03, WIN_Y0 - 0.03, AXIS_Z - 0.08, WIN_X + 0.03, WIN_Y1 + 0.03, AXIS_Z - 0.06, "jjan_wood", CAVITY);
        // 창틀 (금, 두 겹)
        double gx = WIN_X + 0.03, gy0 = WIN_Y0 - 0.03, gy1 = WIN_Y1 + 0.03;
        p(l, -gx, gy0, f, gx, gy0 + 0.03, f + 0.012, "jjan_metal", GOLD);
        p(l, -gx, gy1 - 0.03, f, gx, gy1, f + 0.012, "jjan_metal", GOLD);
        for (double s : new double[]{-1, 1}) p(l, s * WIN_X, gy0 + 0.03, f, s * gx, gy1 - 0.03, f + 0.012, "jjan_metal", GOLD);
        p(l, -gx - 0.012, gy0 - 0.012, f - 0.004, gx + 0.012, gy0, f + 0.004, "jjan_metal", GOLD_DARK);
        p(l, -gx - 0.012, gy1, f - 0.004, gx + 0.012, gy1 + 0.012, f + 0.004, "jjan_metal", GOLD_DARK);
        for (double s : new double[]{-1, 1}) p(l, s * gx, gy0, f - 0.004, s * (gx + 0.012), gy1, f + 0.004, "jjan_metal", GOLD_DARK);
        // 릴 사이 금 칸막이 (앞쪽만)
        for (double x : new double[]{(REEL_X[0] + REEL_X[1]) / 2, (REEL_X[1] + REEL_X[2]) / 2})
            p(l, x - 0.012, WIN_Y0, AXIS_Z + 0.1, x + 0.012, WIN_Y1, f + 0.004, "jjan_metal", GOLD_DARK);
        // 줄 표시 금 단추: 창 양옆, 줄 번호 자리 (1 가운데, 2 위, 3 아래, 4·5 대각선 시작)
        double[] rowY = {AXIS_Y + CELL_H, AXIS_Y, AXIS_Y - CELL_H};
        for (double s : new double[]{-1, 1}) {
            for (int r = 0; r < 3; r++) p(l, s * (WIN_X + 0.008) - 0.009, rowY[r] - 0.016, f + 0.012, s * (WIN_X + 0.008) + 0.009, rowY[r] + 0.016, f + 0.018, "jjan_metal", BRASS);
        }
        // ---- 전광판: 금 테 두른 검푸른 판 (글자는 렌더러)
        p(l, -LED_X - 0.02, LED_Y0 - 0.02, f, LED_X + 0.02, LED_Y1 + 0.02, f + 0.008, "jjan_metal", GOLD);
        p(l, -LED_X, LED_Y0, f + 0.008, LED_X, LED_Y1, f + 0.01, "jjan_white", SCREEN);
        // ---- 왕관 몰딩: 금 띠 두 줄과 호두나무 처마
        p(l, -W - 0.02, top - 0.06, BACK - 0.02, W + 0.02, top - 0.045, f + 0.022, "jjan_metal", GOLD);
        p(l, -W - 0.03, top - 0.045, BACK - 0.03, W + 0.03, top, f + 0.03, "jjan_plank", WALNUT_EDGE);
        p(l, -W - 0.032, top - 0.012, f + 0.024, W + 0.032, top - 0.002, f + 0.034, "jjan_metal", GOLD);
        // ---- 잭팟 간판: 가죽 판, 금 테, 가운데 검푸른 글자판, 둥근 어깨(계단), 전구 받침
        double sz0 = SIGN_Z0, sz = SIGN_Z;
        p(l, -SIGN_X, top, sz0, SIGN_X, SIGN_Y1 - 0.06, sz, "jjan_fabric", LEATHER);
        p(l, -SIGN_X + 0.06, SIGN_Y1 - 0.06, sz0, SIGN_X - 0.06, SIGN_Y1, sz, "jjan_fabric", LEATHER);
        p(l, -SIGN_X + 0.16, SIGN_Y1, sz0, SIGN_X - 0.16, SIGN_Y1 + 0.04, sz, "jjan_fabric", LEATHER);
        // 앞면 금 테 (바깥 둘레를 따라 계단)
        p(l, -SIGN_X - 0.008, top, sz - 0.004, -SIGN_X + 0.016, SIGN_Y1 - 0.06, sz + 0.006, "jjan_metal", GOLD);
        p(l, SIGN_X - 0.016, top, sz - 0.004, SIGN_X + 0.008, SIGN_Y1 - 0.06, sz + 0.006, "jjan_metal", GOLD);
        p(l, -SIGN_X - 0.008, SIGN_Y1 - 0.076, sz - 0.004, -SIGN_X + 0.076, SIGN_Y1 - 0.052, sz + 0.006, "jjan_metal", GOLD);
        p(l, SIGN_X - 0.076, SIGN_Y1 - 0.076, sz - 0.004, SIGN_X + 0.008, SIGN_Y1 - 0.052, sz + 0.006, "jjan_metal", GOLD);
        for (double s : new double[]{-1, 1}) {
            p(l, s * (SIGN_X - 0.06) - 0.012, SIGN_Y1 - 0.06, sz - 0.004, s * (SIGN_X - 0.06) + 0.012, SIGN_Y1, sz + 0.006, "jjan_metal", GOLD);
            p(l, s * (SIGN_X - 0.06), SIGN_Y1 - 0.016, sz - 0.004, s * (SIGN_X - 0.16), SIGN_Y1 + 0.008, sz + 0.006, "jjan_metal", GOLD);
            p(l, s * (SIGN_X - 0.16) - 0.012, SIGN_Y1, sz - 0.004, s * (SIGN_X - 0.16) + 0.012, SIGN_Y1 + 0.04, sz + 0.006, "jjan_metal", GOLD);
        }
        p(l, -SIGN_X + 0.16, SIGN_Y1 + 0.028, sz - 0.004, SIGN_X - 0.16, SIGN_Y1 + 0.052, sz + 0.006, "jjan_metal", GOLD);
        p(l, -SCREEN_X - 0.016, SCREEN_Y0 - 0.016, sz, SCREEN_X + 0.016, SCREEN_Y1 + 0.016, sz + 0.006, "jjan_metal", GOLD_DARK);
        p(l, -SCREEN_X, SCREEN_Y0, sz + 0.006, SCREEN_X, SCREEN_Y1, sz + 0.008, "jjan_white", SCREEN);
        // 전구 받침 (전구는 렌더러가 켜고 끈다)
        for (double[] b : bulbSpots()) p(l, b[0] - 0.022, b[1] - 0.022, sz + 0.004, b[0] + 0.022, b[1] + 0.022, sz + 0.01, "jjan_metal", BRASS);
        // 간판 위에 쌓인 눈, 처마 앞면 오른쪽의 호랑가시
        CasinoStyle.snow(l, -SIGN_X + 0.17, SIGN_Y1 + 0.04, sz0 - 0.01, SIGN_X - 0.17, sz + 0.01, 0.03);
        for (double s : new double[]{-1, 1}) CasinoStyle.snow(l, s * (SIGN_X - 0.035) - 0.028, SIGN_Y1 - 0.06, sz0 - 0.01, s * (SIGN_X - 0.035) + 0.028, sz + 0.01, 0.02);
        CasinoStyle.hollyFront(l, W - 0.1, top - 0.025, f + 0.034);
        // ---- 레버 받침: 몸통 오른쪽 옆의 가죽 상자, 금 테, 놋쇠 축 머리 (팔과 손잡이는 렌더러가 움직인다)
        p(l, W, LEVER_Y - 0.08, -0.1, W + 0.03, LEVER_Y + 0.08, 0.1, "jjan_fabric", LEATHER);
        p(l, W, LEVER_Y - 0.09, -0.11, W + 0.034, LEVER_Y - 0.075, 0.11, "jjan_metal", GOLD);
        p(l, W, LEVER_Y + 0.075, -0.11, W + 0.034, LEVER_Y + 0.09, 0.11, "jjan_metal", GOLD);
        p(l, W + 0.03, LEVER_Y - 0.04, LEVER_Z - 0.04, W + 0.04, LEVER_Y + 0.04, LEVER_Z + 0.04, "jjan_metal", BRASS);
        return List.copyOf(l);
    }

    /** 간판 테두리 전구 자리 {x, y} (앞면): 양옆 아래에서 위로, 어깨를 지나 꼭대기. */
    public static List<double[]> bulbSpots() {
        List<double[]> out = new ArrayList<>();
        int side = 5;
        for (int i = 0; i < side; i++) {
            double y = CROWN_Y + 0.06 + i * (SIGN_Y1 - 0.12 - CROWN_Y - 0.06) / (side - 1);
            out.add(new double[]{-SIGN_X + 0.03, y});
        }
        int topN = BULBS - 2 * side;
        for (int i = 0; i < topN; i++) {
            double x = -SIGN_X + 0.1 + i * (2 * SIGN_X - 0.2) / (topN - 1);
            double y = Math.abs(x) > SIGN_X - 0.16 ? SIGN_Y1 - 0.03 : SIGN_Y1 + 0.01;
            out.add(new double[]{x, y});
        }
        for (int i = side - 1; i >= 0; i--) {
            double y = CROWN_Y + 0.06 + i * (SIGN_Y1 - 0.12 - CROWN_Y - 0.06) / (side - 1);
            out.add(new double[]{SIGN_X - 0.03, y});
        }
        return out;
    }

    /** 앞(+z)을 보는 7x7 픽셀 눈송이 상감. */
    private static void snowflakeFront(List<RouletteTable.Part> l, double cx, double cy, double z, double k, int color, int center) {
        String[] pat = {"...#...", ".#.#.#.", "..###..", "#######", "..###..", ".#.#.#.", "...#..."};
        for (int r = 0; r < 7; r++) {
            for (int c = 0; c < 7; c++) {
                if (pat[r].charAt(c) != '#') continue;
                double x0 = cx + (c - 3.5) * k, y0 = cy + (3.5 - r - 1) * k;
                p(l, x0, y0, z - 0.001, x0 + k, y0 + k, z + 0.005, "jjan_metal", r == 3 && c == 3 ? center : color);
            }
        }
    }
}
