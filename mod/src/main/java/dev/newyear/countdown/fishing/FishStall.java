package dev.newyear.countdown.fishing;

import dev.newyear.countdown.casino.BlackjackTable;
import dev.newyear.countdown.casino.CasinoStyle;
import dev.newyear.countdown.casino.RouletteTable;
import dev.newyear.countdown.casino.RouletteTable.Part;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 어판장의 모양 (서버·클라이언트·에셋 생성기 공용). 좌표는 기준 블록 가운데 바닥이 원점, +z 가 앞(놓는 사람 쪽), +x 가 놓는 사람의 오른쪽.
 * 2칸 폭(x 0·1) · 2칸 깊이(z 0 앞줄 진열대, z -1 뒷줄 눈사람 어부) · 높이 3칸.
 *
 * <p>앞줄: 짙은 나무 상자 위에 얼음을 채운 비스듬한 진열대(물고기 여섯 자리), 오른쪽에 놋쇠 저울. 뒷줄: 노란 방수모를 쓴 눈사람 어부와
 * 낚싯대 걸이. 위: 남색·흰 줄무늬 차양과 눈 쌓인 지붕, 그 위 간판. 처마 밑에 오늘의 귀한 물고기를 적는 판이 걸려 있다.
 */
public final class FishStall {
    private FishStall() {}

    public static final double CX = 0.5, HW = 0.96, ZB = -1.46, ZF = 0.44, BASE_Y = 0.06;
    /** 진열대: 앞·뒤 z, 앞·뒤 높이 (얼음 윗면). */
    public static final double ICE_X0 = CX - 0.90, ICE_X1 = CX + 0.44, ICE_Z0 = -0.40, ICE_Z1 = 0.36, ICE_FRONT = 0.80, ICE_BACK = 1.06;
    /** 저울: 가운데와 접시 높이. */
    public static final double SCALE_X = CX + 0.70, SCALE_Z = 0.02, COUNTER = 0.98, PAN_Y = COUNTER + 0.30;
    public static final double SNOW_X = CX, SNOW_Z = -0.96, LIFT = 0.10;
    public static final double NECK_Y = BlackjackTable.NECK_Y + LIFT, SHOULDER_Y = BlackjackTable.SHOULDER_Y + LIFT, SHOULDER_X = BlackjackTable.SHOULDER_X;
    public static final double ROOF_Y = 2.36, ROOF_T = 0.08;
    /** 처마 밑 판: 반폭, 아래·위, 앞면. */
    public static final double BOARD_X = 0.74, BOARD_Y0 = 1.80, BOARD_Y1 = 2.08, BOARD_Z = 0.30;
    /** 간판: 반폭, 아래·위, 앞면. */
    public static final double SIGN_X = 0.62, SIGN_Y0 = ROOF_Y + ROOF_T + 0.05, SIGN_Y1 = 2.90, SIGN_Z = 0.22;

    private static final int NAVY = 0xFF1E3F66, NAVY_DARK = 0xFF142C4A, CREAM = 0xFFF2EEE2, OILSKIN = 0xFFF0B92E, OILSKIN_DARK = 0xFFC98F16;

    // ------------------------------------------------------------------ 충돌 상자·칸

    public static final List<double[]> SOLID = new ArrayList<>();

    static {
        double x0 = CX - HW, x1 = CX + HW;
        SOLID.add(new double[] {x0, 0, ZB, x1, BASE_Y, ZF});
        SOLID.add(new double[] {x0, 0, ICE_Z0 - 0.04, x1, ICE_FRONT, ZF - 0.04});
        SOLID.add(new double[] {x0, ICE_FRONT, ICE_Z0 - 0.04, x1, 0.94, 0.14});
        SOLID.add(new double[] {x0, 0.94, ICE_Z0 - 0.04, x1, ICE_BACK, -0.12});
        SOLID.add(new double[] {SCALE_X - 0.16, 0.9, SCALE_Z - 0.16, SCALE_X + 0.16, PAN_Y + 0.02, SCALE_Z + 0.16});
        SOLID.add(new double[] {SNOW_X - 0.38, 0, SNOW_Z - 0.38, SNOW_X + 0.38, LIFT + 1.95, SNOW_Z + 0.38});
        SOLID.add(new double[] {x0, 0, ZB, x1, ROOF_Y, ZB + 0.08});
        SOLID.add(new double[] {x0, 0, ZB, x0 + 0.06, ROOF_Y, ICE_Z0});
        SOLID.add(new double[] {x1 - 0.06, 0, ZB, x1, ROOF_Y, ICE_Z0});
        SOLID.add(new double[] {x0, 0.8, ZF - 0.14, x0 + 0.08, ROOF_Y, ZF - 0.04});
        SOLID.add(new double[] {x1 - 0.08, 0.8, ZF - 0.14, x1, ROOF_Y, ZF - 0.04});
        SOLID.add(new double[] {CX - BOARD_X, BOARD_Y0, BOARD_Z - 0.04, CX + BOARD_X, BOARD_Y1, BOARD_Z + 0.02});
        SOLID.add(new double[] {x0, ROOF_Y - 0.02, ZB, x1, ROOF_Y + ROOF_T, ZF + 0.05});
        SOLID.add(new double[] {CX - SIGN_X, ROOF_Y + ROOF_T, SIGN_Z - 0.09, CX + SIGN_X, SIGN_Y1, SIGN_Z + 0.02});
    }

    public static final int[][] FEET = {{0, 0}, {1, 0}, {0, -1}, {1, -1}};
    public static final int MIN_X = 0, MAX_X = 1, MIN_Z = -1, MAX_Z = 0, MAX_Y = 2;
    /** 부속 블록 상태의 칸 번호 = 로컬 좌표 + OFF. */
    public static final int OFF = 1;
    private static final List<int[]> CELLS = new ArrayList<>();
    private static final Map<Long, VoxelShape> SHAPES = new HashMap<>();

    static {
        for (int x = MIN_X; x <= MAX_X; x++)
            for (int y = 0; y <= MAX_Y; y++)
                for (int z = MIN_Z; z <= MAX_Z; z++) if (!(x == 0 && y == 0 && z == 0)) CELLS.add(new int[] {x, y, z});
    }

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

    // ------------------------------------------------------------------ 진열 자리

    /** 얼음 윗면 높이. */
    public static double iceY(double z) {
        double t = Math.max(0, Math.min(1, (z - ICE_Z1) / (ICE_Z0 - ICE_Z1)));
        return ICE_FRONT + (ICE_BACK - ICE_FRONT) * t;
    }

    /** 물고기 여섯 자리 {x, z}: 앞줄 셋, 뒷줄 셋. */
    public static final int SPOTS = 6;

    public static double[] spot(int i) {
        return new double[] {ICE_X0 + (ICE_X1 - ICE_X0) * (i % 3 + 0.5) / 3, i < 3 ? 0.17 : -0.19};
    }

    // ------------------------------------------------------------------ 겉모습

    public static final List<Part> PARTS = buildParts();
    /** 눈사람 머리 (방수모 포함): 렌더러가 목을 축으로 돌려 그린다. */
    public static final List<Part> HEAD = buildHead();

    private static void p(List<Part> l, double xa, double ya, double za, double xb, double yb, double zb, String tex, int color) {
        CasinoStyle.p(l, xa, ya, za, xb, yb, zb, tex, color);
    }

    private static void lift(List<Part> in, List<Part> out) {
        for (Part q : in) out.add(new Part(q.x0(), (float) (q.y0() + LIFT), q.z0(), q.x1(), (float) (q.y1() + LIFT), q.z1(), q.texture(), q.color(), q.translucent()));
    }

    private static List<Part> buildHead() {
        List<Part> head = BlackjackTable.snowmanHead(SNOW_X, SNOW_Z), out = new ArrayList<>();
        // 마지막 다섯은 실크해트와 호랑가시: 노란 방수모로 바꾼다
        lift(head.subList(0, head.size() - 5), out);
        double y = BlackjackTable.HEAD_Y + BlackjackTable.HEAD_R - 0.075 + LIFT, x = SNOW_X, z = SNOW_Z;
        p(out, x - 0.25, y - 0.012, z - 0.27, x + 0.25, y + 0.022, z + 0.22, "jjan_fabric", OILSKIN_DARK);     // 챙 (뒤가 길다)
        p(out, x - 0.20, y - 0.045, z - 0.30, x + 0.20, y - 0.005, z - 0.20, "jjan_fabric", OILSKIN_DARK);
        p(out, x - 0.185, y + 0.022, z - 0.185, x + 0.185, y + 0.075, z + 0.185, "jjan_fabric", OILSKIN);
        p(out, x - 0.155, y + 0.075, z - 0.155, x + 0.155, y + 0.125, z + 0.155, "jjan_fabric", OILSKIN);
        p(out, x - 0.10, y + 0.125, z - 0.10, x + 0.10, y + 0.15, z + 0.10, "jjan_fabric", OILSKIN);
        p(out, x - 0.189, y + 0.026, z - 0.189, x + 0.189, y + 0.044, z + 0.189, "jjan_fabric", OILSKIN_DARK);
        return List.copyOf(out);
    }

    private static List<Part> buildParts() {
        List<Part> l = new ArrayList<>();
        double x0 = CX - HW, x1 = CX + HW;
        int walnut = CasinoStyle.WALNUT, dark = CasinoStyle.WALNUT_DARK, edge = CasinoStyle.WALNUT_EDGE, gold = CasinoStyle.GOLD, brass = CasinoStyle.BRASS;
        // ---- 바닥 판
        p(l, x0 - 0.02, 0, ZB - 0.02, x1 + 0.02, BASE_Y, ZF + 0.02, "jjan_wood", dark);

        // ---- 진열대 몸통: 널빤지 상자, 앞면은 세로 널, 남색 띠에 금 물고기
        double fz = ZF - 0.06;
        p(l, x0, BASE_Y, ICE_Z0 - 0.04, x1, ICE_FRONT - 0.06, fz - 0.02, "jjan_plank", walnut);
        int boards = 12;
        for (int i = 0; i < boards; i++) {
            double a = x0 + 2 * HW * i / boards, b = x0 + 2 * HW * (i + 1) / boards;
            p(l, a + 0.003, BASE_Y, fz - 0.02, b - 0.003, ICE_FRONT - 0.04, fz + (i % 2 == 0 ? 0.004 : 0), "jjan_plank", i % 3 == 0 ? edge : walnut);
        }
        p(l, x0, 0.30, fz, x1, 0.58, fz + 0.014, "jjan_plank", NAVY);
        for (double y : new double[] {0.29, 0.58}) p(l, x0 - 0.002, y, fz, x1 + 0.002, y + 0.012, fz + 0.02, "jjan_metal", gold);
        for (double s : new double[] {-0.62, 0, 0.62}) fishInlay(l, CX + s, 0.44, fz + 0.014, 0.022, gold);
        p(l, x0 - 0.004, BASE_Y, fz - 0.02, x1 + 0.004, 0.12, fz + 0.018, "jjan_wood", dark);

        // ---- 얼음 진열: 계단진 얼음, 앞 턱, 옆 판
        int steps = 10;
        for (int i = 0; i < steps; i++) {
            double za = ICE_Z1 - (ICE_Z1 - ICE_Z0) * i / steps, zb = ICE_Z1 - (ICE_Z1 - ICE_Z0) * (i + 1) / steps;
            double y = iceY((za + zb) / 2) - 0.012;
            p(l, ICE_X0, ICE_FRONT - 0.12, zb, ICE_X1, y, za, "jjan_white", i % 2 == 0 ? 0xFFD8EEF8 : 0xFFCBE6F4);
        }
        // 얼음 조각
        for (int i = 0; i < 46; i++) {
            int h = i * 7919 + 13;
            double x = ICE_X0 + 0.04 + (h % 97) / 97.0 * (ICE_X1 - ICE_X0 - 0.1), z = ICE_Z0 + 0.04 + (h / 97 % 89) / 89.0 * (ICE_Z1 - ICE_Z0 - 0.1);
            double r = 0.014 + (h % 5) * 0.004, y = iceY(z) - 0.02;
            p(l, x - r, y, z - r, x + r, y + 0.02 + r, z + r, "jjan_white", i % 3 == 0 ? 0xFFF6FCFF : i % 3 == 1 ? 0xFFBFE2F4 : 0xFFE4F4FC);
        }
        p(l, ICE_X0 - 0.03, ICE_FRONT - 0.14, ICE_Z1, ICE_X1 + 0.03, ICE_FRONT + 0.05, ICE_Z1 + 0.03, "jjan_plank", edge);
        p(l, ICE_X0 - 0.034, ICE_FRONT + 0.05, ICE_Z1 - 0.004, ICE_X1 + 0.034, ICE_FRONT + 0.062, ICE_Z1 + 0.034, "jjan_metal", gold);
        p(l, ICE_X0 - 0.03, ICE_FRONT - 0.14, ICE_Z0 - 0.03, ICE_X1 + 0.03, ICE_BACK + 0.05, ICE_Z0, "jjan_plank", edge);
        for (double x : new double[] {ICE_X0 - 0.03, ICE_X1}) {
            for (int i = 0; i < 6; i++) {
                double za = ICE_Z1 - (ICE_Z1 - ICE_Z0) * i / 6, zb = ICE_Z1 - (ICE_Z1 - ICE_Z0) * (i + 1) / 6;
                p(l, x, ICE_FRONT - 0.14, zb, x + 0.03, iceY((za + zb) / 2) + 0.05, za, "jjan_plank", edge);
            }
        }

        // ---- 저울 자리: 높은 받침, 놋쇠 저울 (접시·바늘은 렌더러)
        p(l, ICE_X1 + 0.03, BASE_Y, ICE_Z0 - 0.04, x1, COUNTER - 0.03, fz - 0.02, "jjan_plank", walnut);
        p(l, ICE_X1 + 0.02, COUNTER - 0.03, ICE_Z0 - 0.05, x1 + 0.01, COUNTER, fz + 0.01, "jjan_plank", edge);
        p(l, SCALE_X - 0.13, COUNTER, SCALE_Z - 0.10, SCALE_X + 0.13, COUNTER + 0.035, SCALE_Z + 0.10, "jjan_metal", CasinoStyle.GOLD_DARK);
        p(l, SCALE_X - 0.09, COUNTER + 0.035, SCALE_Z - 0.05, SCALE_X + 0.09, COUNTER + 0.24, SCALE_Z + 0.05, "jjan_metal", brass);
        p(l, SCALE_X - 0.10, COUNTER + 0.07, SCALE_Z + 0.05, SCALE_X + 0.10, COUNTER + 0.23, SCALE_Z + 0.058, "jjan_metal", gold);
        p(l, SCALE_X - 0.082, COUNTER + 0.085, SCALE_Z + 0.058, SCALE_X + 0.082, COUNTER + 0.215, SCALE_Z + 0.062, "jjan_white", CREAM);
        for (int i = 0; i < 7; i++) {
            double a = Math.PI * (0.12 + 0.76 * i / 6), xx = SCALE_X - Math.cos(a) * 0.066, yy = COUNTER + 0.105 + Math.sin(a) * 0.085;
            p(l, xx - 0.004, yy - 0.006, SCALE_Z + 0.062, xx + 0.004, yy + 0.006, SCALE_Z + 0.064, "jjan_white", 0xFF3A3A40);
        }

        // ---- 가게 안: 뒤 벽(세로 널), 낚싯대 걸이와 대 셋, 그물, 옆 벽
        for (int i = 0; i < 10; i++) {
            double a = x0 + 2 * HW * i / 10, b = x0 + 2 * HW * (i + 1) / 10;
            p(l, a, BASE_Y, ZB, b, ROOF_Y, ZB + (i % 2 == 0 ? 0.08 : 0.074), "jjan_plank", i % 3 == 1 ? edge : walnut);
        }
        for (double y : new double[] {1.30, 1.86}) p(l, x0 + 0.08, y, ZB + 0.08, x1 - 0.08, y + 0.03, ZB + 0.13, "jjan_wood", dark);
        int[] rodColor = {0xFF8A5A32, 0xFF2F6E8E, 0xFF8E2A34};
        for (int i = 0; i < 3; i++) {
            double x = CX + 0.50 + i * 0.13;
            p(l, x - 0.016, 1.10, ZB + 0.13, x + 0.016, 1.36, ZB + 0.16, "jjan_wood", 0xFFC79A64);
            p(l, x - 0.009, 1.36, ZB + 0.135, x + 0.009, 1.80, ZB + 0.153, "jjan_white", rodColor[i]);
            p(l, x - 0.005, 1.80, ZB + 0.139, x + 0.005, 2.22, ZB + 0.149, "jjan_white", rodColor[i]);
            p(l, x - 0.026, 1.30, ZB + 0.155, x + 0.026, 1.35, ZB + 0.19, "jjan_metal", i == 2 ? gold : brass);
        }
        for (int i = 0; i < 6; i++) {                                    // 벽에 건 그물
            double x = CX - 0.82 + i * 0.075;
            p(l, x, 1.34 + Math.abs(i - 2.5) * 0.03, ZB + 0.10, x + 0.008, 1.86, ZB + 0.106, "jjan_white", 0xFFCFC3A6);
            p(l, CX - 0.83, 1.40 + i * 0.075, ZB + 0.10, CX - 0.43, 1.408 + i * 0.075, ZB + 0.106, "jjan_white", 0xFFBFB292);
        }
        for (double s : new double[] {-1, 1}) {
            double e = CX + s * HW, ei = CX + s * (HW - 0.06);
            p(l, e, BASE_Y, ZB, ei, ROOF_Y, ICE_Z0, "jjan_plank", walnut);
            p(l, e, 0.62, ZB + 0.1, e + s * 0.008, 0.90, ICE_Z0 - 0.08, "jjan_plank", NAVY);
            p(l, e, 0.61, ZB + 0.1, e + s * 0.012, 0.62, ICE_Z0 - 0.08, "jjan_metal", gold);
            p(l, e, 0.90, ZB + 0.1, e + s * 0.012, 0.91, ICE_Z0 - 0.08, "jjan_metal", gold);
        }

        // ---- 눈사람 어부: 받침, 몸, 남색 앞치마
        p(l, SNOW_X - 0.42, BASE_Y, SNOW_Z - 0.38, SNOW_X + 0.42, LIFT, SNOW_Z + 0.38, "jjan_wood", dark);
        List<Part> body = new ArrayList<>();
        BlackjackTable.snowmanBody(body, SNOW_X, SNOW_Z);
        lift(body, l);
        double az = SNOW_Z + BlackjackTable.BALL2_R + 0.012;
        p(l, SNOW_X - 0.17, 0.86 + LIFT, az - 0.05, SNOW_X + 0.17, 1.10 + LIFT, az + 0.012, "jjan_fabric", NAVY);
        p(l, SNOW_X - 0.17, 1.085 + LIFT, az - 0.05, SNOW_X + 0.17, 1.10 + LIFT, az + 0.016, "jjan_fabric", NAVY_DARK);

        // ---- 앞 기둥, 매달린 판, 지붕, 차양
        for (double s : new double[] {-1, 1}) {
            double e = CX + s * HW, ei = CX + s * (HW - 0.08);
            p(l, e, ICE_FRONT - 0.04, ZF - 0.14, ei, ROOF_Y, ZF - 0.04, "jjan_plank", edge);
            for (double y : new double[] {1.24, 1.70}) p(l, e + s * 0.006, y, ZF - 0.146, ei - s * 0.006, y + 0.02, ZF - 0.034, "jjan_metal", gold);
            p(l, CX + s * 0.6 - 0.008, BOARD_Y1 + 0.02, BOARD_Z - 0.024, CX + s * 0.6 + 0.008, ROOF_Y, BOARD_Z - 0.008, "jjan_metal", CasinoStyle.GOLD_DARK);
        }
        p(l, CX - BOARD_X - 0.02, BOARD_Y0 - 0.02, BOARD_Z - 0.04, CX + BOARD_X + 0.02, BOARD_Y1 + 0.02, BOARD_Z, "jjan_plank", edge);
        p(l, CX - BOARD_X, BOARD_Y0, BOARD_Z, CX + BOARD_X, BOARD_Y1, BOARD_Z + 0.003, "jjan_white", 0xFF1E2A2C);
        p(l, x0 - 0.03, ROOF_Y, ZB - 0.03, x1 + 0.03, ROOF_Y + ROOF_T, ZF + 0.02, "jjan_plank", dark);
        int stripes = 14;
        double sw = (2 * HW + 0.08) / stripes;
        for (int i = 0; i < stripes; i++) {
            double a = x0 - 0.04 + i * sw;
            int c = i % 2 == 0 ? NAVY : CREAM;
            p(l, a, ROOF_Y - 0.05, ZF + 0.02, a + sw, ROOF_Y + 0.02, ZF + 0.10, "jjan_fabric", c);
            p(l, a, ROOF_Y - 0.12, ZF + 0.06, a + sw, ROOF_Y - 0.05, ZF + 0.12, "jjan_fabric", c);
            p(l, a + sw * 0.15, ROOF_Y - 0.16, ZF + 0.08, a + sw * 0.85, ROOF_Y - 0.12, ZF + 0.12, "jjan_fabric", c);
        }
        CasinoStyle.snow(l, x0, ROOF_Y + ROOF_T, ZB - 0.02, x1, ZF + 0.02, 0.035);

        // ---- 간판: 나무 판에 남색 바탕, 금 테, 눈과 호랑가시 (글과 물고기는 렌더러)
        double sz = SIGN_Z;
        p(l, CX - SIGN_X, ROOF_Y + ROOF_T, sz - 0.08, CX + SIGN_X, SIGN_Y1, sz, "jjan_plank", edge);
        p(l, CX - SIGN_X + 0.03, SIGN_Y0 + 0.02, sz, CX + SIGN_X - 0.03, SIGN_Y1 - 0.04, sz + 0.006, "jjan_metal", gold);
        p(l, CX - SIGN_X + 0.045, SIGN_Y0 + 0.035, sz + 0.006, CX + SIGN_X - 0.045, SIGN_Y1 - 0.055, sz + 0.009, "jjan_plank", NAVY);
        CasinoStyle.snow(l, CX - SIGN_X + 0.02, SIGN_Y1, sz - 0.09, CX + SIGN_X - 0.02, sz + 0.012, 0.03);
        CasinoStyle.hollyFront(l, CX + SIGN_X - 0.1, SIGN_Y1 - 0.07, sz + 0.01);
        // 등불 받침 (등은 렌더러가 밤에 더 환하게)
        for (double s : new double[] {-1, 1}) p(l, CX + s * 0.86 - 0.01, ROOF_Y - 0.10, ZF + 0.02, CX + s * 0.86 + 0.01, ROOF_Y, ZF + 0.04, "jjan_metal", CasinoStyle.GOLD_DARK);
        return List.copyOf(l);
    }

    /** 앞을 보는 금 물고기 상감 (11 × 5 칸). */
    private static void fishInlay(List<Part> l, double cx, double cy, double z, double k, int color) {
        String[] pat = {"..####...#.", ".#######.##", "#.#########", ".#######.##", "..####...#."};
        for (int r = 0; r < pat.length; r++) {
            for (int c = 0; c < pat[r].length(); c++) {
                if (pat[r].charAt(c) != '#') continue;
                double x = cx + (c - pat[r].length() / 2.0) * k, y = cy + (pat.length / 2.0 - r - 1) * k;
                p(l, x, y, z - 0.001, x + k, y + k, z + 0.006, "jjan_metal", color);
            }
        }
    }
}
