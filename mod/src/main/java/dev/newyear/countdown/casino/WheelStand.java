package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 돌림판의 모양 (서버·클라이언트·에셋 생성기 공용). 네 돌림판(WheelGame)이 같은 받침대·휠·레버를 쓰고, 옻칠 색과 휠 그림만 다르다.
 * 좌표는 로컬 블록 단위로, 원점은 기준(마스터) 칸의 바닥 중심, 정면(플레이어 쪽)이 +Z, 오른쪽이 +X 다. 바닥에 세우는 구조물이라 벽이 필요 없다.
 *
 * 옻칠 받침대 위에 선 세로 휠(지름 약 2.2)과 그것을 두른 전구 틀, 맨 위의 가죽 바늘, 틀 오른쪽의 레버(당기면 휠이 돈다).
 * 휠 앞 한 칸에 작은 베팅 테이블이 있고 칩은 그 위에 쌓인다: 일반 돌림판은 펠트에 그린 배수 칸 여섯 중 하나에, 복불복은 사람마다 한 더미.
 * 받침대 앞쪽 윗면에는 왼쪽에 칩 받침, 오른쪽에 최근 결과 칸, 앞면에는 이름판. 테이블 왼쪽 칩 받침이나 받침대를 누르면 칩 교환소.
 * 테이블까지 3 x 2 칸(앞 줄은 가운데 한 칸만), 높이 3.
 */
public final class WheelStand {
    private WheelStand() {}

    public static final double PX = 1.0 / 32.0;

    // ------------------------------------------------------------------ 휠

    /** 휠 중심 (앞면 그림 기준). */
    public static final double WX = 0, WY = 1.70, WZ = -0.06;
    /** 그림이 있는 앞면 반지름, 금테 바깥 반지름, 못 반지름. */
    public static final double R_FACE = 1.04, R_RIM = 1.09, R_PEG = 0.995;
    /** 돌지 않는 전구 틀 (안쪽·바깥 반지름)과 전구가 박힌 반지름. */
    public static final double R_FRAME_IN = 1.14, R_FRAME_OUT = 1.28, R_BULB = 1.21;
    /** 휠 판 앞면·뒷면, 틀 앞뒤, 못 끝 z. */
    public static final double FACE_Z = WZ + 0.02, BACK_Z = WZ - 0.05;
    public static final double FRAME_Z0 = WZ - 0.10, FRAME_Z1 = WZ + 0.06;
    public static final double PEG = 0.022, PEG_Z1 = FACE_Z + 0.075;
    public static final int BULBS = 28;
    /** 바늘: 틀 꼭대기 안쪽의 경첩(피벗)에서 아래로 늘어진다. 끝은 못 반지름 안쪽까지 내려와 못에 걸린다. */
    public static final double PIVOT_Y = WY + R_FRAME_IN + 0.005, POINTER_LEN = 0.205;
    public static final double POINTER_Z0 = FACE_Z + 0.02, POINTER_Z1 = FACE_Z + 0.055;
    /** 일반 돌림판 휠의 가운데 원판(누르면 칸이 아니다)과 그 금 고리 반지름. */
    public static final double FORTUNE_HUB = 0.38, FORTUNE_HUB_RING = 0.40;
    /** 복불복 휠: 가운데 원판 반지름과 칸이 시작하는 반지름 (원판 둘레는 금 고리). 칸 바깥 끝은 R_FACE - 0.018. */
    public static final double LUCK_HUB = 0.33, LUCK_IN = 0.35;
    /** 휠 뒤 축 기둥. */
    public static final double AXLE_Z0 = WZ - 0.22, AXLE_Z1 = BACK_Z;

    /**
     * 로컬 점이 휠 앞면의 어느 칸 위인지 (휠 각도 angle 에서). 휠 밖이면 -1, 일반 돌림판의 가운데 원판이면 -2.
     * 복불복은 원판을 눌러도 칸 번호를 돌려준다 (어디를 눌러도 걸린다).
     */
    public static int faceSegment(WheelGame g, double x, double y, double z, double angle) {
        double dx = x - WX, dy = y - WY;
        double r = Math.hypot(dx, dy);
        if (r > R_FACE + 0.01 || z < BACK_Z - 0.02) return -1;
        if (!g.luck() && r < FORTUNE_HUB_RING) return -2;
        return WheelSpin.segmentAtPoint(dx, dy, angle, g.segments);
    }

    /** 틀(전구 고리)이나 휠 위인지. */
    public static boolean onWheel(double x, double y, double z) {
        return Math.hypot(x - WX, y - WY) <= R_FRAME_OUT + 0.02 && z >= FRAME_Z0 - 0.02;
    }

    // ------------------------------------------------------------------ 레버 (틀 오른쪽)

    /** 레버 축(피벗)과 팔 길이, 손잡이 공 반지름. 팔은 YZ 평면에서 돈다: 쉴 때 거의 곧게 서 있고(조금 뒤로), 당기면 앞(플레이어 쪽)으로 눕는다. */
    public static final double LEVER_X = 1.385, LEVER_Y = 1.30, LEVER_Z = -0.06, LEVER_LEN = 0.44, LEVER_KNOB = 0.056;
    /** 쉴 때와 끝까지 당겼을 때의 팔 각도 (라디안, 위에서 앞쪽으로 + ). */
    public static final double LEVER_REST = -0.21, LEVER_PULL = 1.31;
    /** 레버 받침(틀 옆에 붙은 상자). */
    public static final double BRACKET_X0 = 1.19, BRACKET_X1 = 1.36, BRACKET_Y0 = 1.23, BRACKET_Y1 = 1.37;

    public static boolean onLever(double x, double y, double z) {
        return x > BRACKET_X0 + 0.06 && y > BRACKET_Y0 - 0.06 && y < LEVER_Y + LEVER_LEN + LEVER_KNOB + 0.1;
    }

    // ------------------------------------------------------------------ 받침대

    /** 받침대 판 범위. */
    public static final double PLINTH_X = 0.92, PLINTH_Z0 = -0.45, PLINTH_Z1 = 0.46, PLINTH_Y = 0.16;
    /** 칩 받침 (받침대 윗면 앞 왼쪽에 파인 칩 통). 받침대를 누르면 칩 교환소. */
    public static final double TRAY_X0 = -0.86, TRAY_X1 = -0.44, TRAY_Z0 = 0.17, TRAY_Z1 = 0.42;
    /** 최근 결과 칸 (받침대 윗면 앞 오른쪽, 왼쪽이 가장 최근). */
    public static final int HISTORY_TILES = 8;
    public static final double HIST_X0 = -0.36, HIST_X1 = 0.86, HIST_Z0 = 0.19, HIST_Z1 = 0.41;
    /** 이름판 (받침대 앞면 가운데). */
    public static final double PLATE_X = 0.5, PLATE_Y0 = 0.025, PLATE_Y1 = 0.135;

    // ------------------------------------------------------------------ 베팅 테이블 (휠 앞 가운데 한 칸)

    /** 펠트 윗면 높이와 상판 범위 (둘레는 조금 높은 옻칠 난간). */
    public static final double TABLE_Y = 0.86, TABLE_X = 0.42, TABLE_Z0 = 0.64, TABLE_Z1 = 1.36, TABLE_RAIL = 0.03;
    /** 테이블 왼쪽의 칩 받침 (누르면 칩 교환소). */
    public static final double RACK_X0 = -0.385, RACK_X1 = -0.235, RACK_Z0 = 0.70, RACK_Z1 = 1.30;
    /** 복불복: 펠트에 금줄로 그린 베팅 자리. 그 앞(TABLE_TEXT_Z)에 휠 이름을 쓴다. */
    public static final double BET_X0 = -0.19, BET_X1 = 0.37, BET_Z0 = 0.69, BET_Z1 = 1.22, TABLE_TEXT_Z = 1.285;
    /** 복불복 테이블 칩은 룰렛 칩 크기. */
    public static final float TABLE_CHIP_SCALE = 1.0f;

    /**
     * 일반 돌림판: 펠트의 배수 칸 여섯 (3 x 2, 뒤 줄 ×2 백 · ×4 청 · ×8 황, 앞 줄 ×10 적 · ×20 흑 · ×40 복).
     * 칸마다 앞쪽 띠에 배수 글자, 뒤쪽에 칩 더미 네 자리 (2 x 2, 건 순서대로).
     */
    public static final double GRID_X0 = -0.205, GRID_X1 = 0.385, GRID_Z0 = 0.68, GRID_Z1 = 1.245;
    public static final double BOX_W = (GRID_X1 - GRID_X0) / 3, BOX_H = (GRID_Z1 - GRID_Z0) / 2, BOX_LABEL = 0.075;
    public static final float BOX_CHIP_SCALE = 0.68f;

    /** 배수 칸(kind) 범위 {x0, z0, x1, z1}. */
    public static double[] box(int kind) {
        double x0 = GRID_X0 + (kind % 3) * BOX_W, z0 = GRID_Z0 + (kind / 3) * BOX_H;
        return new double[]{x0, z0, x0 + BOX_W, z0 + BOX_H};
    }

    /** 테이블 윗면의 점이 어느 배수 칸인지 (칸 밖이나 상판 아래면 -1). */
    public static int boxAt(double x, double y, double z) {
        if (y < TABLE_Y - 0.03 || x < GRID_X0 || x >= GRID_X1 || z < GRID_Z0 || z >= GRID_Z1) return -1;
        int col = Math.min(2, (int) ((x - GRID_X0) / BOX_W)), row = Math.min(1, (int) ((z - GRID_Z0) / BOX_H));
        return row * 3 + col;
    }

    /** 배수 칸 kind 에서 k 번째(그 칸에 건 순서) 사람의 칩 더미 자리 {x, z}. 다섯 번째부터는 다시 처음 자리. */
    public static double[] boxSlot(int kind, int k) {
        double[] b = box(kind);
        double cx = (b[0] + b[2]) / 2, cz = (b[1] + b[3] - BOX_LABEL) / 2;
        int i = Math.floorMod(k, 4);
        return new double[]{cx + (i % 2 == 0 ? -0.047 : 0.047), cz + (i < 2 ? 0.047 : -0.047)};
    }
    /** 사람마다 칩 더미 자리 (베팅 자리 가운데부터 아홉 자리, 열 번째부터는 다시 처음). */
    private static final double[][] TABLE_SLOTS = {
            {0.09, 0.955}, {-0.09, 0.955}, {0.27, 0.955}, {0.09, 0.785}, {-0.09, 0.785}, {0.27, 0.785},
            {0.09, 1.125}, {-0.09, 1.125}, {0.27, 1.125}};

    /** k 번째(베팅한 순서) 사람의 칩 더미 자리 {x, z}. */
    public static double[] tableSlot(int k) {
        return TABLE_SLOTS[Math.floorMod(k, TABLE_SLOTS.length)];
    }

    /** 테이블 칸(휠 앞 줄) 위인지. */
    public static boolean onTable(double x, double y, double z) {
        return z > 0.5;
    }

    public static boolean onRack(double x, double y, double z) {
        return onTable(x, y, z) && x <= RACK_X1 + 0.03 && y > TABLE_Y - 0.08;
    }

    /** 받침대(칩 교환소) 쪽인지: 틀 아래 높이. */
    public static boolean onBase(double x, double y, double z) {
        return y < WY - R_FRAME_OUT && !onLever(x, y, z);
    }

    public static boolean onTray(double x, double y, double z) {
        return y < PLINTH_Y + 0.08 && x >= TRAY_X0 - 0.03 && x <= TRAY_X1 + 0.03 && z >= TRAY_Z0 - 0.03 && z <= TRAY_Z1 + 0.04;
    }

    // ------------------------------------------------------------------ 충돌 상자·칸

    /** 단단한 부분 {x0, y0, z0, x1, y1, z1}. */
    public static final List<double[]> SOLID = new ArrayList<>();
    /** 베팅 테이블의 단단한 부분 (앞 줄 가운데 칸에만 있다). */
    public static final List<double[]> TABLE_SOLID = List.of(
            new double[]{-0.24, 0, 0.76, 0.24, 0.05, 1.24},
            new double[]{-0.07, 0.05, 0.93, 0.07, 0.78, 1.07},
            new double[]{-TABLE_X, 0.76, TABLE_Z0, TABLE_X, TABLE_Y + 0.016, TABLE_Z1});
    /** 설치할 때 아래가 단단해야 하는 칸 {x, z}. */
    public static final int[][] FEET = {{-1, 0}, {0, 0}, {1, 0}, {0, 1}};

    static {
        // 받침대·기둥·축
        SOLID.add(new double[]{-PLINTH_X, 0, PLINTH_Z0, PLINTH_X, PLINTH_Y, PLINTH_Z1});
        SOLID.add(new double[]{-0.34, PLINTH_Y, -0.32, 0.34, 0.55, 0.12});
        for (double s : new double[]{-1, 1}) SOLID.add(new double[]{s * 0.74, PLINTH_Y, -0.17, s * 0.88, 0.95, 0.01});
        SOLID.add(new double[]{-0.09, 0.55, AXLE_Z0, 0.09, WY + 0.12, AXLE_Z1});
        // 휠과 틀: 가로 띠 16개로 원을 덮는다
        int strips = 16;
        double h = 2 * R_FRAME_OUT / strips;
        for (int k = 0; k < strips; k++) {
            double y0 = WY - R_FRAME_OUT + k * h, y1 = y0 + h;
            double d = Math.min(Math.abs(y0 - WY), Math.abs(y1 - WY));
            if (y0 < WY && y1 > WY) d = 0;
            double half = Math.sqrt(Math.max(0, R_FRAME_OUT * R_FRAME_OUT - d * d));
            SOLID.add(new double[]{WX - half, y0, FRAME_Z0, WX + half, y1, PEG_Z1});
        }
        // 레버: 받침 상자와 쉬고 있는 팔·손잡이
        SOLID.add(new double[]{BRACKET_X0, BRACKET_Y0, -0.14, BRACKET_X1 + 0.06, BRACKET_Y1, 0.02});
        SOLID.add(new double[]{LEVER_X - 0.06, LEVER_Y, -0.22, LEVER_X + LEVER_KNOB, LEVER_Y + LEVER_LEN + LEVER_KNOB, 0.0});
    }

    public static final int MIN_X = -1, MAX_X = 1, MIN_Z = 0, MAX_Z = 1, MAX_Y = 2;
    /** 부속 블록 상태의 칸 번호 = 로컬 좌표 + OFF. */
    public static final int OFF = 1;
    private static final List<int[]> CELLS = new ArrayList<>();
    private static final Map<Long, VoxelShape> SHAPES = new HashMap<>();

    static {
        for (int x = MIN_X; x <= MAX_X; x++)
            for (int y = 0; y <= MAX_Y; y++)
                for (int z = MIN_Z; z <= MAX_Z; z++)
                    if (!(x == 0 && y == 0 && z == 0) && occupies(x, y, z)) CELLS.add(new int[]{x, y, z});
        CELLS.add(new int[]{0, 0, 1});   // 베팅 테이블
    }

    /** 기준 칸을 뺀, 구조물이 차지하는 칸들 (앞 줄 가운데 테이블 칸까지). */
    public static List<int[]> partCells() {
        return CELLS;
    }

    public static boolean occupies(int x, int y, int z) {
        for (double[] b : SOLID) {
            if (Math.min(b[3], x + 0.5) - Math.max(b[0], x - 0.5) > 1e-4 && Math.min(b[4], y + 1) - Math.max(b[1], y) > 1e-4
                    && Math.min(b[5], z + 0.5) - Math.max(b[2], z - 0.5) > 1e-4) return true;
        }
        return false;
    }

    /** 이 칸의 충돌·선택 모양 (블록 좌표 0..1, facing 으로 회전). */
    public static synchronized VoxelShape shape(int lx, int ly, int lz, Direction facing) {
        long key = (((long) (lx + 8) * 8 + ly) * 16 + (lz + 8)) * 4 + facing.get2DDataValue();
        return SHAPES.computeIfAbsent(key, k -> build(lx, ly, lz, facing));
    }

    private static VoxelShape build(int lx, int ly, int lz, Direction facing) {
        VoxelShape out = Shapes.empty();
        List<double[]> boxes = new ArrayList<>(SOLID);
        boxes.addAll(TABLE_SOLID);
        for (double[] b : boxes) {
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

    // 겨울 카지노 공통 팔레트 (CasinoStyle): 받침대·테이블은 호두나무, 난간은 버건디 가죽, 장식은 금, 위에는 눈.
    // 휠 틀과 기둥의 옻칠 색만 돌림판마다 다르다: 일반은 붉은 옻칠, 복불복은 위험에 따라 남색·소나무 초록·검붉은 옻칠
    public static final int WALNUT = CasinoStyle.WALNUT, WALNUT_DARK = CasinoStyle.WALNUT_DARK, WALNUT_EDGE = CasinoStyle.WALNUT_EDGE;
    public static final int LEATHER = CasinoStyle.LEATHER, LEATHER_HI = CasinoStyle.LEATHER_HI, SCREEN = CasinoStyle.SCREEN;
    public static final int LACQUER = 0xFF7A2420, LACQUER_DARK = 0xFF4E1715;
    public static final int NAVY = 0xFF22336A, NAVY_DARK = 0xFF151F45;
    public static final int PINE = 0xFF1E4A38, PINE_DARK = 0xFF12301F;
    public static final int WINE = 0xFF3E101A, WINE_DARK = 0xFF24090F;
    public static final int GOLD = CasinoStyle.GOLD, BRASS = CasinoStyle.BRASS, SNOW = CasinoStyle.SNOW, SNOW_SHADE = CasinoStyle.SNOW_SHADE;
    public static final int RIM_WOOD = CasinoStyle.WALNUT, BULB_OFF = 0xFF8A7A5A;

    public static int lacquer(WheelGame g) {
        return switch (g) {
            case FORTUNE -> LACQUER;
            case LUCK_LOW -> NAVY;
            case LUCK_MID -> PINE;
            case LUCK_HIGH -> WINE;
        };
    }

    public static int lacquerDark(WheelGame g) {
        return switch (g) {
            case FORTUNE -> LACQUER_DARK;
            case LUCK_LOW -> NAVY_DARK;
            case LUCK_MID -> PINE_DARK;
            case LUCK_HIGH -> WINE_DARK;
        };
    }

    private static final Map<WheelGame, List<RouletteTable.Part>> PARTS = new java.util.EnumMap<>(WheelGame.class);

    static {
        for (WheelGame g : WheelGame.values()) PARTS.put(g, buildParts(g));
    }

    /** 움직이지 않는 부분 전부 (렌더러·설치 홀로그램·아이템 모델). 레버 팔은 렌더러가 움직여 그린다. */
    public static List<RouletteTable.Part> parts(WheelGame g) {
        return PARTS.get(g);
    }

    private static void p(List<RouletteTable.Part> l, double xa, double ya, double za, double xb, double yb, double zb, String tex, int color) {
        l.add(new RouletteTable.Part((float) Math.min(xa, xb), (float) Math.min(ya, yb), (float) Math.min(za, zb),
                (float) Math.max(xa, xb), (float) Math.max(ya, yb), (float) Math.max(za, zb), tex, color, false));
    }

    private static List<RouletteTable.Part> buildParts(WheelGame g) {
        List<RouletteTable.Part> l = new ArrayList<>();
        int lacquer = lacquer(g), lacquerDark = lacquerDark(g);
        // ---- 받침대: 짙은 호두나무 판, 금테, 옻칠 받침, 양옆 기둥(금 머리), 휠 뒤 축 기둥
        p(l, -PLINTH_X, 0, PLINTH_Z0, PLINTH_X, PLINTH_Y - 0.03, PLINTH_Z1, "jjan_wood", WALNUT_DARK);
        p(l, -PLINTH_X - 0.01, PLINTH_Y - 0.03, PLINTH_Z0 - 0.01, PLINTH_X + 0.01, PLINTH_Y, PLINTH_Z1 + 0.01, "jjan_metal", GOLD);
        p(l, -PLINTH_X + 0.03, 0.012, PLINTH_Z1, PLINTH_X - 0.03, PLINTH_Y - 0.042, PLINTH_Z1 + 0.004, "jjan_plank", lacquerDark);
        p(l, -0.34, PLINTH_Y, -0.32, 0.34, 0.5, 0.12, "jjan_plank", lacquer);
        p(l, -0.35, 0.22, -0.33, 0.35, 0.25, 0.13, "jjan_metal", GOLD);
        p(l, -0.36, 0.5, -0.34, 0.36, 0.55, 0.14, "jjan_metal", GOLD);
        for (double s : new double[]{-1, 1}) {
            p(l, s * 0.74, PLINTH_Y, -0.17, s * 0.88, 0.9, 0.01, "jjan_plank", lacquer);
            p(l, s * 0.73, 0.9, -0.18, s * 0.89, 0.95, 0.02, "jjan_metal", GOLD);
            p(l, s * 0.73, PLINTH_Y, -0.18, s * 0.89, PLINTH_Y + 0.04, 0.02, "jjan_metal", GOLD);
        }
        p(l, -0.09, 0.55, AXLE_Z0, 0.09, WY + 0.12, AXLE_Z1, "jjan_plank", lacquerDark);
        p(l, -0.07, WY - 0.07, AXLE_Z1 - 0.005, 0.07, WY + 0.07, AXLE_Z1 + 0.01, "jjan_metal", BRASS);
        // 이름판 (받침대 앞면 가운데, 글자는 렌더러가 쓴다): 금 테 안에 검푸른 판
        double pz = PLINTH_Z1 + 0.004;
        p(l, -PLATE_X - 0.015, PLATE_Y0 - 0.012, pz, PLATE_X + 0.015, PLATE_Y1 + 0.012, pz + 0.004, "jjan_metal", GOLD);
        p(l, -PLATE_X, PLATE_Y0, pz + 0.004, PLATE_X, PLATE_Y1, pz + 0.007, "jjan_white", SCREEN);
        // ---- 전구 틀: 옻칠 고리, 안팎 금테
        ringXY(l, R_FRAME_IN + 0.015, R_FRAME_OUT - 0.015, FRAME_Z0, FRAME_Z1 - 0.004, "jjan_plank", lacquer);
        ringXY(l, R_FRAME_IN, R_FRAME_IN + 0.02, FRAME_Z0 + 0.01, FRAME_Z1, "jjan_metal", GOLD);
        ringXY(l, R_FRAME_OUT - 0.02, R_FRAME_OUT, FRAME_Z0, FRAME_Z1, "jjan_metal", GOLD);
        // 전구 받침(소켓): 전구 자체는 렌더러가 켜고 끈다
        for (int i = 0; i < BULBS; i++) {
            double a = (i + 0.5) * WheelSpin.TAU / BULBS;
            double x = WX + Math.sin(a) * R_BULB, y = WY + Math.cos(a) * R_BULB;
            p(l, x - 0.034, y - 0.034, FRAME_Z1 - 0.004, x + 0.034, y + 0.034, FRAME_Z1 + 0.006, "jjan_metal", BRASS);
        }
        // 바늘 받침 (틀 꼭대기 안쪽의 금 경첩 받침)
        p(l, -0.07, PIVOT_Y - 0.015, FRAME_Z0 + 0.02, 0.07, WY + R_FRAME_IN + 0.04, POINTER_Z1 + 0.01, "jjan_metal", GOLD);
        // ---- 휠 판의 돌지 않는 부분: 뒷판(나무)과 테두리 금테 (둥글어서 돌아도 같아 보인다)
        ringXY(l, 0, R_FACE, BACK_Z, FACE_Z - 0.003, "jjan_wood", RIM_WOOD);
        ringXY(l, R_FACE - 0.004, R_RIM, BACK_Z - 0.005, FACE_Z + 0.012, "jjan_metal", GOLD);
        // ---- 레버 받침: 틀 오른쪽에 붙은 옻칠 상자, 금 테, 놋쇠 축 머리 (팔과 손잡이는 렌더러가 움직인다)
        p(l, BRACKET_X0, BRACKET_Y0, -0.14, BRACKET_X1, BRACKET_Y1, 0.02, "jjan_plank", lacquer);
        p(l, BRACKET_X0 + 0.02, BRACKET_Y0 - 0.008, -0.145, BRACKET_X1 + 0.004, BRACKET_Y0 + 0.012, 0.025, "jjan_metal", GOLD);
        p(l, BRACKET_X0 + 0.02, BRACKET_Y1 - 0.012, -0.145, BRACKET_X1 + 0.004, BRACKET_Y1 + 0.008, 0.025, "jjan_metal", GOLD);
        p(l, BRACKET_X1, LEVER_Y - 0.045, LEVER_Z - 0.045, BRACKET_X1 + 0.012, LEVER_Y + 0.045, LEVER_Z + 0.045, "jjan_metal", BRASS);
        // ---- 틀 위에 쌓인 눈
        for (int k = -3; k <= 3; k++) {
            double a = k * 0.16, len = 0.17 - Math.abs(k) * 0.015;
            double x = WX + Math.sin(a) * R_FRAME_OUT, y = WY + Math.cos(a) * R_FRAME_OUT;
            if (Math.abs(k) <= 1) continue;   // 꼭대기 가운데는 바늘 받침 위라 비워 둔다
            p(l, x - len / 2, y - 0.02, FRAME_Z0 + 0.01, x + len / 2, y + 0.025 - Math.abs(k) * 0.003, FRAME_Z1 - 0.01, "jjan_fabric", SNOW);
        }
        // ---- 칩 받침: 받침대 윗면에 파인 호두나무 통, 금 테, 칩 줄 (칩 종류마다 두 줄)
        double ty = PLINTH_Y;
        p(l, TRAY_X0 - 0.02, ty, TRAY_Z0 - 0.02, TRAY_X1 + 0.02, ty + 0.006, TRAY_Z1 + 0.02, "jjan_metal", GOLD);
        p(l, TRAY_X0, ty + 0.006, TRAY_Z0, TRAY_X1, ty + 0.008, TRAY_Z1, "jjan_wood", WALNUT_DARK);
        double w = (TRAY_X1 - TRAY_X0 - 0.02) / 10.0;
        for (int k = 0; k < 10; k++) {
            int t = k / 2;
            double x0 = TRAY_X0 + 0.01 + k * w + 0.004, x1 = x0 + w - 0.008;
            int chips = 4;
            double len = (TRAY_Z1 - TRAY_Z0 - 0.02) / chips;
            for (int c = 0; c < chips; c++) {
                double z0 = TRAY_Z0 + 0.01 + c * len;
                int col = 0xFF000000 | (c % 2 == 0 ? CasinoChips.BODY[t] : CasinoChips.SHADE[t]);
                p(l, x0, ty + 0.008, z0, x1, ty + 0.008 + (x1 - x0), z0 + len, "jjan_white", col);
            }
        }
        // ---- 최근 결과 칸 자리: 금 테 두른 검푸른 판 (칸 색은 렌더러가 칠한다)
        p(l, HIST_X0 - 0.02, ty, HIST_Z0 - 0.02, HIST_X1 + 0.02, ty + 0.006, HIST_Z1 + 0.02, "jjan_metal", GOLD);
        p(l, HIST_X0, ty + 0.006, HIST_Z0, HIST_X1, ty + 0.008, HIST_Z1, "jjan_white", SCREEN);
        table(l, g);
        // ---- 받침대 뒤 모서리에 쌓인 눈
        for (double s : new double[]{-1, 1}) {
            double x = s * PLINTH_X;
            p(l, x - s * 0.2, ty, PLINTH_Z0 - 0.005, x + s * 0.012, ty + 0.03, PLINTH_Z0 + 0.12, "jjan_fabric", SNOW);
            p(l, x - s * 0.11, ty + 0.03, PLINTH_Z0, x, ty + 0.05, PLINTH_Z0 + 0.07, "jjan_fabric", SNOW_SHADE);
            p(l, x - s * 0.08, ty, PLINTH_Z1 - 0.06, x + s * 0.012, ty + 0.022, PLINTH_Z1 + 0.012, "jjan_fabric", SNOW);
        }
        return List.copyOf(l);
    }

    /**
     * 베팅 테이블: 금 고리 두른 호두나무 받침과 기둥, 버건디 가죽 난간 안의 휠 색 펠트, 왼쪽에 칩 받침, 뒤 난간 위에 눈과 호랑가시.
     * 펠트에는 복불복이면 금줄 베팅 자리 하나, 일반 돌림판이면 배수 색 칸 여섯. 글자(휠 이름·배수)는 렌더러가 쓴다.
     */
    private static void table(List<RouletteTable.Part> l, WheelGame g) {
        int lacquer = lacquer(g), lacquerDark = lacquerDark(g);
        double cz = (TABLE_Z0 + TABLE_Z1) / 2, ty = TABLE_Y, rail = TABLE_RAIL;
        // 받침: 넓은 발판, 금 테, 호두나무 기둥과 금 고리
        p(l, -0.24, 0, cz - 0.24, 0.24, 0.04, cz + 0.24, "jjan_wood", WALNUT_DARK);
        p(l, -0.25, 0.03, cz - 0.25, 0.25, 0.05, cz + 0.25, "jjan_metal", GOLD);
        p(l, -0.16, 0.05, cz - 0.16, 0.16, 0.08, cz + 0.16, "jjan_plank", WALNUT);
        p(l, -0.06, 0.08, cz - 0.06, 0.06, 0.76, cz + 0.06, "jjan_plank", WALNUT);
        for (double y : new double[]{0.28, 0.70}) p(l, -0.07, y, cz - 0.07, 0.07, y + 0.03, cz + 0.07, "jjan_metal", GOLD);
        p(l, -0.20, 0.74, cz - 0.20, 0.20, 0.78, cz + 0.20, "jjan_plank", WALNUT_DARK);
        // 상판: 호두나무 판과 금 띠, 그 위 버건디 가죽 난간 네 쪽
        p(l, -TABLE_X, 0.78, TABLE_Z0, TABLE_X, ty - 0.012, TABLE_Z1, "jjan_wood", WALNUT);
        p(l, -TABLE_X - 0.006, 0.80, TABLE_Z0 - 0.006, TABLE_X + 0.006, 0.815, TABLE_Z1 + 0.006, "jjan_metal", GOLD);
        double top = ty + 0.016;
        p(l, -TABLE_X, ty - 0.012, TABLE_Z0, TABLE_X, top, TABLE_Z0 + rail, "jjan_fabric", LEATHER);
        p(l, -TABLE_X, ty - 0.012, TABLE_Z1 - rail, TABLE_X, top, TABLE_Z1, "jjan_fabric", LEATHER);
        p(l, -TABLE_X, ty - 0.012, TABLE_Z0 + rail, -TABLE_X + rail, top, TABLE_Z1 - rail, "jjan_fabric", LEATHER);
        p(l, TABLE_X - rail, ty - 0.012, TABLE_Z0 + rail, TABLE_X, top, TABLE_Z1 - rail, "jjan_fabric", LEATHER);
        // 난간 안쪽 금줄
        double gi = TABLE_X - rail, g0 = TABLE_Z0 + rail, g1 = TABLE_Z1 - rail;
        p(l, -gi, top, g0 - 0.008, gi, top + 0.004, g0, "jjan_metal", GOLD);
        p(l, -gi, top, g1, gi, top + 0.004, g1 + 0.008, "jjan_metal", GOLD);
        p(l, -gi - 0.008, top, g0, -gi, top + 0.004, g1, "jjan_metal", GOLD);
        p(l, gi, top, g0, gi + 0.008, top + 0.004, g1, "jjan_metal", GOLD);
        // 펠트 (휠 색)
        p(l, -gi, ty - 0.012, g0, gi, ty, g1, "jjan_fabric", lacquer);
        double w = 0.008, fy = ty + 0.0015;
        if (g.luck()) {
            // 베팅 자리: 금줄 네모
            p(l, BET_X0, ty, BET_Z0, BET_X1, fy, BET_Z0 + w, "jjan_metal", GOLD);
            p(l, BET_X0, ty, BET_Z1 - w, BET_X1, fy, BET_Z1, "jjan_metal", GOLD);
            p(l, BET_X0, ty, BET_Z0, BET_X0 + w, fy, BET_Z1, "jjan_metal", GOLD);
            p(l, BET_X1 - w, ty, BET_Z0, BET_X1, fy, BET_Z1, "jjan_metal", GOLD);
        } else {
            // 배수 칸 여섯: 칸 색 판 (복은 색동 줄), 칸 사이와 둘레는 금줄
            for (int k = 0; k < WheelRules.KINDS; k++) {
                double[] b = box(k);
                double x0 = b[0] + w, x1 = b[2] - w, z0 = b[1] + w, z1 = b[3] - w;
                if (k == WheelRules.JACKPOT) {
                    // 색동 줄, 앞쪽 글자 띠는 금색 (줄 위에서는 글자가 안 읽힌다)
                    int n = WheelRules.SAEKDONG.length;
                    double zl = b[3] - BOX_LABEL;
                    for (int i = 0; i < n; i++) {
                        double a = x0 + (x1 - x0) * i / n, c = x0 + (x1 - x0) * (i + 1) / n;
                        p(l, a, ty, z0, c, ty + 0.001, zl, "jjan_white", 0xFF000000 | WheelRules.SAEKDONG[i]);
                    }
                    p(l, x0, ty, zl, x1, ty + 0.001, z1, "jjan_white", GOLD);
                } else {
                    p(l, x0, ty, z0, x1, ty + 0.001, z1, "jjan_white", 0xFF000000 | WheelRules.COLOR[k]);
                }
            }
            for (int c = 0; c <= 3; c++) {
                double x = GRID_X0 + c * BOX_W;
                p(l, x - w / 2, ty, GRID_Z0 - w / 2, x + w / 2, fy, GRID_Z1 + w / 2, "jjan_metal", GOLD);
            }
            for (int r = 0; r <= 2; r++) {
                double z = GRID_Z0 + r * BOX_H;
                p(l, GRID_X0 - w / 2, ty, z - w / 2, GRID_X1 + w / 2, fy, z + w / 2, "jjan_metal", GOLD);
            }
        }
        // 칩 받침: 금 테, 호두나무 통, 칩 줄 (칩 종류마다 두 줄)
        p(l, RACK_X0 - 0.012, ty, RACK_Z0 - 0.012, RACK_X1 + 0.012, ty + 0.006, RACK_Z1 + 0.012, "jjan_metal", GOLD);
        p(l, RACK_X0, ty + 0.006, RACK_Z0, RACK_X1, ty + 0.008, RACK_Z1, "jjan_wood", WALNUT_DARK);
        double rowLen = (RACK_Z1 - RACK_Z0 - 0.02) / 10.0;
        for (int k = 0; k < 10; k++) {
            int t = k / 2;
            double z0 = RACK_Z0 + 0.01 + k * rowLen + 0.004, z1 = z0 + rowLen - 0.008;
            int chips = 3;
            double len = (RACK_X1 - RACK_X0 - 0.02) / chips;
            for (int c = 0; c < chips; c++) {
                double x0 = RACK_X0 + 0.01 + c * len;
                int col = 0xFF000000 | (c % 2 == 0 ? CasinoChips.BODY[t] : CasinoChips.SHADE[t]);
                p(l, x0, ty + 0.008, z0, x0 + len, ty + 0.008 + (z1 - z0), z1, "jjan_white", col);
            }
        }
        // 뒤 난간 모서리에 눈, 뒤 난간 가운데에 호랑가시
        p(l, TABLE_X - 0.16, top, TABLE_Z0 - 0.004, TABLE_X + 0.004, top + 0.018, TABLE_Z0 + 0.035, "jjan_fabric", SNOW);
        p(l, -TABLE_X - 0.004, top, TABLE_Z0 - 0.004, -TABLE_X + 0.1, top + 0.014, TABLE_Z0 + 0.03, "jjan_fabric", SNOW_SHADE);
        CasinoStyle.holly(l, 0.1, top, TABLE_Z0 + rail / 2, 1);
    }

    /** 휠 중심을 둘러싼 고리를 1/32 블록 픽셀 원으로 쌓는다 (앞을 보는 XY 면, 행마다 한두 개의 상자). */
    private static void ringXY(List<RouletteTable.Part> l, double rIn, double rOut, double z0, double z1, String tex, int color) {
        double step = PX;
        int rows = (int) Math.ceil(rOut / step);
        for (int j = -rows; j < rows; j++) {
            double yc = (j + 0.5) * step;
            if (Math.abs(yc) >= rOut) continue;
            double xo = Math.round(Math.sqrt(rOut * rOut - yc * yc) / step) * step;
            if (xo <= 0) continue;
            double xi = Math.abs(yc) < rIn ? Math.round(Math.sqrt(rIn * rIn - yc * yc) / step) * step : 0;
            if (xi <= 0) {
                p(l, WX - xo, WY + j * step, z0, WX + xo, WY + (j + 1) * step, z1, tex, color);
            } else if (xo > xi) {
                p(l, WX - xo, WY + j * step, z0, WX - xi, WY + (j + 1) * step, z1, tex, color);
                p(l, WX + xi, WY + j * step, z0, WX + xo, WY + (j + 1) * step, z1, tex, color);
            }
        }
    }
}
