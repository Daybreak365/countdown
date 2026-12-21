package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 룰렛 테이블의 모양 (서버·클라이언트·에셋 생성기 공용). 좌표는 테이블 로컬 블록 단위로,
 * 원점은 기준(마스터) 칸의 바닥 중심, 정면(플레이어 쪽)이 +Z, 긴 축이 X 다. 휠은 −X 끝, 베팅판은 +X 쪽.
 * 바닥 7 x 3 칸, 휠 가운데 칸과 왼쪽 뒤 구석의 결과 전광판만 위로 한두 칸 더 올라간다.
 *
 * 펠트(베팅판이 인쇄된 천)는 1px = 1/32 블록인 206 x 72 텍스처 한 장(roulette_felt.png)이고,
 * 그 위 (LAYOUT_PX, LAYOUT_PZ) 에 RouletteRules 의 베팅판(134 x 64 px)이 놓인다.
 */
public final class RouletteTable {
    private RouletteTable() {}

    public static final double PX = 1.0 / 32.0;
    /** 펠트 윗면 높이와 쿠션 난간 윗면 높이. */
    public static final double TOP = 0.875, RAIL_TOP = 1.0;
    public static final int FELT_W = 206, FELT_H = 72;
    public static final double FX0 = -FELT_W / 2.0 * PX, FZ0 = -FELT_H / 2.0 * PX;
    public static final double FX1 = -FX0, FZ1 = -FZ0;
    public static final double RAIL = 7 * PX;
    public static final double OX = FX1 + RAIL, OZ = FZ1 + RAIL;   // 바깥 끝 (±)

    /** 휠 중심 (펠트 px (31.5, 36)) 과 반지름들. */
    public static final double WX = FX0 + 31.5 * PX, WZ = 0;
    public static final double R_BOWL = 0.92, R_WALL_IN = 0.82, R_TRACK_IN = 0.70, R_ROTOR = 0.58, R_NUM_IN = 0.46, R_POCKET_IN = 0.34;
    public static final double Y_TRACK = TOP + 0.09, Y_APRON = TOP + 0.06, Y_ROTOR = TOP + 0.045, Y_POCKET = TOP + 0.04;
    /** 공: 트랙 위·칸 안 반지름과 중심 높이. */
    public static final double BALL = 0.032, BALL_R_TRACK = 0.76, BALL_R_POCKET = 0.40;
    public static final double BALL_Y_TRACK = Y_TRACK + BALL, BALL_Y_POCKET = Y_POCKET + BALL;

    /** 베팅판 원점(펠트 px). */
    public static final int LAYOUT_PX = 66, LAYOUT_PZ = 4;
    public static final double LX0 = FX0 + LAYOUT_PX * PX, LZ0 = FZ0 + LAYOUT_PZ * PX;

    /** 칩 받침(딜러 쪽 난간에 박힌 칩 통): 우클릭하면 칩을 받는다. */
    public static final double TRAY_X0 = -1.0, TRAY_X1 = 0.4, TRAY_Z0 = -OZ, TRAY_Z1 = FZ0, TRAY_Y = TOP + 0.065;

    /** 결과 전광판 (왼쪽 뒤 구석 난간 위, 정면을 본다). */
    public static final double BOARD_X0 = -3.42, BOARD_X1 = -2.82, BOARD_Z = -1.18, BOARD_Y0 = 1.5, BOARD_Y1 = 2.36;

    // ------------------------------------------------------------------ 좌표 변환

    public static double layoutToX(double u) {
        return LX0 + u * PX;
    }

    public static double layoutToZ(double v) {
        return LZ0 + v * PX;
    }

    /** 로컬 (x, z) → 베팅판 (u, v) 펠트 px. */
    public static double[] toLayout(double x, double z) {
        return new double[]{(x - LX0) / PX, (z - LZ0) / PX};
    }

    /** 로컬 점이 베팅판에서 어느 자리인지 (아니면 -1). 윗면(펠트) 높이 근처만 본다. */
    public static int spotAtLocal(double x, double y, double z) {
        if (Math.abs(y - TOP) > 0.03) return -1;
        double[] uv = toLayout(x, z);
        return RouletteRules.spotAt(uv[0], uv[1]);
    }

    public static boolean onWheel(double x, double z) {
        double dx = x - WX, dz = z - WZ;
        return dx * dx + dz * dz <= (R_BOWL + 0.04) * (R_BOWL + 0.04);
    }

    public static boolean onTray(double x, double z) {
        return x >= TRAY_X0 - 0.03 && x <= TRAY_X1 + 0.03 && z >= TRAY_Z0 - 0.03 && z <= TRAY_Z1 + 0.06;
    }

    // ------------------------------------------------------------------ 충돌 상자·칸

    /** 단단한 부분 {x0, y0, z0, x1, y1, z1}: 상판(앞치마 포함), 난간, 다리, 휠 그릇, 휠 손잡이, 전광판. */
    public static final List<double[]> SOLID = new ArrayList<>();
    /** 다리 중심 {x, z} — 설치할 때 이 아래가 단단해야 한다. */
    public static final double[][] LEGS = {{-3.15, -1.05}, {-3.15, 1.05}, {0, -1.05}, {0, 1.05}, {3.15, -1.05}, {3.15, 1.05}};
    public static final double LEG = 0.11;
    public static final double APRON_Y = 0.5;

    static {
        SOLID.add(new double[]{-OX, APRON_Y, -OZ, OX, TOP, OZ});
        SOLID.add(new double[]{-OX, TOP, -OZ, OX, RAIL_TOP, FZ0});
        SOLID.add(new double[]{-OX, TOP, FZ1, OX, RAIL_TOP, OZ});
        SOLID.add(new double[]{-OX, TOP, FZ0, FX0, RAIL_TOP, FZ1});
        SOLID.add(new double[]{FX1, TOP, FZ0, OX, RAIL_TOP, FZ1});
        for (double[] l : LEGS) SOLID.add(new double[]{l[0] - LEG, 0, l[1] - LEG, l[0] + LEG, APRON_Y, l[1] + LEG});
        SOLID.add(new double[]{WX - R_BOWL, TOP, WZ - R_BOWL, WX + R_BOWL, RAIL_TOP, WZ + R_BOWL});
        SOLID.add(new double[]{WX - 0.2, RAIL_TOP, WZ - 0.2, WX + 0.2, 1.2, WZ + 0.2});
        SOLID.add(new double[]{-3.16, RAIL_TOP, -1.24, -3.08, BOARD_Y0, -1.16});
        SOLID.add(new double[]{BOARD_X0, BOARD_Y0, BOARD_Z - 0.08, BOARD_X1, BOARD_Y1 + 0.05, BOARD_Z});
    }

    public static final int MIN_X = -3, MAX_X = 3, MIN_Z = -1, MAX_Z = 1, MAX_Y = 2;
    /** 부속 블록 상태의 칸 번호 = 로컬 좌표 + OFF. */
    public static final int OFF = 3;
    private static final List<int[]> CELLS = new ArrayList<>();
    private static final Map<Long, VoxelShape> SHAPES = new HashMap<>();

    static {
        for (int x = MIN_X; x <= MAX_X; x++)
            for (int y = 0; y <= MAX_Y; y++)
                for (int z = MIN_Z; z <= MAX_Z; z++)
                    if (!(x == 0 && y == 0 && z == 0) && occupies(x, y, z)) CELLS.add(new int[]{x, y, z});
    }

    /** 기준 칸을 뺀, 구조물이 차지하는 칸들. */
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
        for (double[] b : SOLID) {
            double x0 = Math.max(b[0], lx - 0.5), x1 = Math.min(b[3], lx + 0.5);
            double z0 = Math.max(b[2], lz - 0.5), z1 = Math.min(b[5], lz + 0.5);
            double y0 = Math.max(b[1], ly), y1 = Math.min(b[4], ly + 1);
            if (x1 - x0 < 1e-4 || z1 - z0 < 1e-4 || y1 - y0 < 1e-4) continue;
            double[] r = rotate(x0 - (lx - 0.5), x1 - (lx - 0.5), z0 - (lz - 0.5), z1 - (lz - 0.5), facing);
            out = Shapes.or(out, Shapes.box(r[0], y0 - ly, r[2], r[1], y1 - ly, r[3]));
        }
        return out.isEmpty() ? Shapes.box(0.3, 0, 0.3, 0.7, 0.1, 0.7) : out.optimize();
    }

    /** 칸 안 (x, z) 구간을 칸 중심 기준으로 facing 에 맞춰 돌린다 (BellLayout.cell 과 같은 규칙). */
    public static double[] rotate(double x0, double x1, double z0, double z1, Direction f) {
        double cx0 = x0 - 0.5, cx1 = x1 - 0.5, cz0 = z0 - 0.5, cz1 = z1 - 0.5;
        double a0, a1, c0, c1;
        switch (f) {
            case SOUTH -> { a0 = cx0; a1 = cx1; c0 = cz0; c1 = cz1; }
            case WEST -> { a0 = -cz1; a1 = -cz0; c0 = cx0; c1 = cx1; }
            case NORTH -> { a0 = -cx1; a1 = -cx0; c0 = -cz1; c1 = -cz0; }
            default -> { a0 = cz0; a1 = cz1; c0 = -cx1; c1 = -cx0; }
        }
        return new double[]{a0 + 0.5, a1 + 0.5, c0 + 0.5, c1 + 0.5};
    }

    // ------------------------------------------------------------------ 겉모습 (움직이지 않는 부분)

    /** 그릴 조각. texture 는 textures/block 아래 이름 (jjan_ 결 텍스처 또는 바닐라), color 는 곱할 ARGB. */
    public record Part(float x0, float y0, float z0, float x1, float y1, float z1, String texture, int color, boolean translucent) {}

    // 겨울 카지노 공통 팔레트 (CasinoStyle): 호두나무 몸체, 버건디 가죽 난간, 금·놋쇠 장식, 눈과 고드름. 펠트는 겨울밤 파랑
    public static final int WALNUT = CasinoStyle.WALNUT, WALNUT_DARK = CasinoStyle.WALNUT_DARK, WALNUT_EDGE = CasinoStyle.WALNUT_EDGE;
    public static final int LEATHER = CasinoStyle.LEATHER, LEATHER_HI = CasinoStyle.LEATHER_HI, LEATHER_DARK = CasinoStyle.LEATHER_DARK;
    public static final int SNOW = CasinoStyle.SNOW, SNOW_SHADE = CasinoStyle.SNOW_SHADE, ICE = CasinoStyle.ICE;
    public static final int GOLD = CasinoStyle.GOLD, GOLD_DARK = CasinoStyle.GOLD_DARK, BRASS = CasinoStyle.BRASS;
    public static final int FELT = CasinoStyle.FELT_ROULETTE, BOARD_SCREEN = CasinoStyle.SCREEN;

    /** 뒤 난간 위 호랑가시 장식의 x (±). */
    static final double HOLLY_X = 2.35;

    public static final List<Part> PARTS = buildParts();

    /** 조각 하나 (모서리 순서는 상관없다). */
    private static void p(List<Part> l, double xa, double ya, double za, double xb, double yb, double zb, String tex, int color) {
        l.add(new Part((float) Math.min(xa, xb), (float) Math.min(ya, yb), (float) Math.min(za, zb),
                (float) Math.max(xa, xb), (float) Math.max(ya, yb), (float) Math.max(za, zb), tex, color, false));
    }

    /** 자리마다 늘 같은 값 [0, 1). */
    public static double hash(int a, int b) {
        int h = a * 374761393 + b * 668265263;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (double) 0x1000000;
    }

    private static List<Part> buildParts() {
        List<Part> l = new ArrayList<>();
        // 다리: 호두나무 기둥 + 짙은 받침 + 금 띠
        for (double[] g : LEGS) {
            p(l, g[0] - LEG - 0.02, 0, g[1] - LEG - 0.02, g[0] + LEG + 0.02, 0.07, g[1] + LEG + 0.02, "jjan_wood", WALNUT_DARK);
            p(l, g[0] - LEG, 0.07, g[1] - LEG, g[0] + LEG, APRON_Y, g[1] + LEG, "jjan_plank", WALNUT);
            p(l, g[0] - LEG - 0.005, 0.40, g[1] - LEG - 0.005, g[0] + LEG + 0.005, 0.43, g[1] + LEG + 0.005, "jjan_metal", GOLD);
        }
        // 다리를 잇는 가로대와 발 받침(놋쇠)
        for (double z : new double[]{-1.05, 1.05}) p(l, -3.05, 0.12, z - 0.04, 3.05, 0.2, z + 0.04, "jjan_plank", WALNUT_DARK);
        for (double x : new double[]{-3.15, 0, 3.15}) p(l, x - 0.04, 0.12, -0.95, x + 0.04, 0.2, 0.95, "jjan_plank", WALNUT_DARK);
        for (double s : new double[]{-1, 1}) {
            double z = s * 1.27;
            p(l, -3.3, 0.22, z - 0.03, 3.3, 0.27, z + 0.03, "jjan_metal", BRASS);
            for (double x : new double[]{-3.15, 0, 3.15}) p(l, x - 0.025, 0.22, Math.min(z, s * 1.16), x + 0.025, 0.27, Math.max(z, s * 1.16), "jjan_metal", BRASS);
        }
        // 앞치마(상판 아래 판)와 금빛 몰딩
        double ax = OX - 0.07, az = OZ - 0.07;
        p(l, -ax, APRON_Y, -az, ax, 0.70, az, "jjan_plank", WALNUT_DARK);
        p(l, -ax - 0.01, 0.675, -az - 0.01, ax + 0.01, 0.70, az + 0.01, "jjan_metal", GOLD);
        // 상판 테두리 (나무) 와 버건디 가죽 쿠션 난간: 안쪽 턱은 밝게, 가운데가 가장 높고, 바깥은 조금 낮게
        // 나무 상판은 펠트(TOP) 보다 살짝 아래에서 끝나야 펠트 그림과 겹쳐 깜빡이지 않는다
        double under = TOP - 0.004;
        p(l, -OX, 0.70, -OZ, OX, under, OZ, "jjan_wood", WALNUT);
        double[][] bands = {{0, 0.2, RAIL_TOP - 0.022}, {0.2, 0.82, RAIL_TOP}, {0.82, 1, RAIL_TOP - 0.018}};
        int[] leather = {LEATHER_HI, LEATHER, LEATHER_DARK};
        for (int b = 0; b < 3; b++) {
            double i0 = RAIL * bands[b][0], i1 = RAIL * bands[b][1];
            railRing(l, FX1 + i0, FZ1 + i0, FX1 + i1, FZ1 + i1, under, bands[b][2], leather[b]);
        }
        // 난간 바깥 끝 금 줄
        railRing(l, OX - 0.012, OZ - 0.012, OX + 0.004, OZ + 0.004, TOP - 0.045, TOP - 0.03, GOLD);
        // 펠트와 난간이 만나는 금 선
        p(l, FX0, TOP, FZ1 - 0.012, FX1, TOP + 0.02, FZ1, "jjan_metal", GOLD_DARK);
        p(l, FX0, TOP, FZ0, FX1, TOP + 0.02, FZ0 + 0.012, "jjan_metal", GOLD_DARK);
        // 칩 받침: 난간에 박힌 짙은 나무 통
        p(l, TRAY_X0, under, TRAY_Z0, TRAY_X1, TRAY_Y, TRAY_Z1, "jjan_wood", WALNUT_DARK);
        p(l, TRAY_X0 - 0.03, TRAY_Y - 0.01, TRAY_Z0, TRAY_X0, RAIL_TOP + 0.01, TRAY_Z1, "jjan_metal", GOLD);
        p(l, TRAY_X1, TRAY_Y - 0.01, TRAY_Z0, TRAY_X1 + 0.03, RAIL_TOP + 0.01, TRAY_Z1, "jjan_metal", GOLD);
        // 칩 받침의 칩 줄: 종류마다 두 줄씩, 칩 한 장 한 장이 보이게 무늬 색을 번갈아
        double w = (TRAY_X1 - TRAY_X0 - 0.04) / 10.0;
        for (int k = 0; k < 10; k++) {
            int t = k / 2;
            double x0 = TRAY_X0 + 0.02 + k * w + 0.008, x1 = x0 + w - 0.016;
            int chips = 7;
            double len = (TRAY_Z1 - TRAY_Z0 - 0.04) / chips;
            for (int c = 0; c < chips; c++) {
                double z0 = TRAY_Z0 + 0.02 + c * len;
                int col = 0xFF000000 | (c % 2 == 0 ? CasinoChips.BODY[t] : CasinoChips.SHADE[t]);
                p(l, x0, TRAY_Y, z0, x1, TRAY_Y + (x1 - x0), z0 + len, "jjan_white", col);
            }
        }
        // 눈 덮인 난간 모서리와 군데군데 쌓인 눈
        double[][] lumps = {{-OX, -OZ}, {OX, -OZ}, {-OX, OZ}, {OX, OZ}};
        for (double[] c : lumps) {
            double sx = Math.signum(c[0]), sz = Math.signum(c[1]);
            p(l, c[0] - sx * 0.34, RAIL_TOP, c[1] - sz * 0.22, c[0] + sx * 0.015, RAIL_TOP + 0.045, c[1] + sz * 0.015, "jjan_fabric", SNOW);
            p(l, c[0] - sx * 0.2, RAIL_TOP + 0.045, c[1] - sz * 0.14, c[0], RAIL_TOP + 0.075, c[1], "jjan_fabric", SNOW_SHADE);
        }
        for (int i = 0; i < 6; i++) {
            double x = -2.6 + i * 1.05 + hash(i, 7) * 0.3;
            double z = (i % 2 == 0 ? 1 : -1) * (OZ - RAIL / 2);
            if (z < 0 && x > TRAY_X0 - 0.2 && x < TRAY_X1 + 0.2) continue;
            if (z < 0 && Math.abs(Math.abs(x) - HOLLY_X) < 0.32) continue;   // 호랑가시 자리
            double len = 0.12 + hash(i, 9) * 0.16;
            p(l, x - len / 2, RAIL_TOP, z - 0.07, x + len / 2, RAIL_TOP + 0.025 + hash(i, 3) * 0.02, z + 0.07, "jjan_fabric", SNOW);
        }
        // 고드름: 상판 바깥 아래 가장자리에 길이가 제각각
        int n = 0;
        for (double x = -OX + 0.18; x < OX - 0.1; x += 0.37) {
            for (double s : new double[]{-1, 1}) icicle(l, x + hash(n, 1) * 0.12, s * (OZ - 0.025), n++);
        }
        for (double z = -OZ + 0.25; z < OZ - 0.1; z += 0.4) {
            for (double s : new double[]{-1, 1}) icicle(l, s * (OX - 0.025), z + hash(n, 1) * 0.1, n++);
        }
        // 딜러 쪽(뒤) 난간 위 호랑가시 장식 두 가지
        for (double sx : new double[]{-1, 1}) CasinoStyle.holly(l, sx * HOLLY_X, RAIL_TOP, -OZ + RAIL / 2, sx);
        // 앞뒤 앞치마의 금 상감 눈송이 무늬
        for (double s : new double[]{-1, 1}) {
            for (double x : new double[]{-2.4, -0.8, 0.8, 2.4}) snowflake(l, x, 0.59, s * az, s);
        }
        // 휠 그릇 (움직이지 않는 부분): 픽셀 원으로 쌓은 바닥·나무 벽, 서리 낀 공 트랙, 아래 경사면
        ring(l, 0, R_ROTOR + 0.01, TOP, TOP + 0.02, "jjan_wood", WALNUT_DARK);
        ring(l, R_WALL_IN, R_BOWL, TOP, RAIL_TOP, "jjan_wood", WALNUT);
        ring(l, R_WALL_IN, R_WALL_IN + 0.035, RAIL_TOP, RAIL_TOP + 0.012, "jjan_metal", GOLD);
        ring(l, R_TRACK_IN, R_WALL_IN, TOP, Y_TRACK, "jjan_plain", 0xFFE4EEF7);
        ring(l, R_ROTOR + 0.01, R_TRACK_IN, TOP, Y_APRON, "jjan_wood", WALNUT_EDGE);
        // 공을 튕기는 놋쇠 마름모(디플렉터) 8개
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4 + Math.PI / 8, r = (R_ROTOR + R_TRACK_IN) / 2 + 0.01;
            double cx = WX + Math.cos(a) * r, cz = WZ - Math.sin(a) * r;
            p(l, cx - 0.022, Y_APRON, cz - 0.022, cx + 0.022, Y_APRON + 0.025, cz + 0.022, "jjan_metal", BRASS);
        }
        // 결과 전광판: 놋쇠 기둥, 짙은 호두나무 틀과 금 테, 어두운 화면, 눈 덮인 지붕과 작은 금별
        p(l, -3.16, RAIL_TOP, -1.24, -3.08, BOARD_Y0, -1.16, "jjan_metal", BRASS);
        p(l, BOARD_X0, BOARD_Y0, BOARD_Z - 0.08, BOARD_X1, BOARD_Y1, BOARD_Z, "jjan_wood", WALNUT_DARK);
        // 화면 둘레 금 테 (화면과 겹치지 않는 네 줄)
        double gx0 = BOARD_X0 + 0.025, gx1 = BOARD_X1 - 0.025, gy0 = BOARD_Y0 + 0.025, gy1 = BOARD_Y1 - 0.075;
        double sx0 = BOARD_X0 + 0.04, sx1 = BOARD_X1 - 0.04, sy0 = BOARD_Y0 + 0.04, sy1 = BOARD_Y1 - 0.1;
        p(l, gx0, gy0, BOARD_Z - 0.002, gx1, sy0, BOARD_Z + 0.002, "jjan_metal", GOLD);
        p(l, gx0, sy1, BOARD_Z - 0.002, gx1, gy1, BOARD_Z + 0.002, "jjan_metal", GOLD);
        p(l, gx0, sy0, BOARD_Z - 0.002, sx0, sy1, BOARD_Z + 0.002, "jjan_metal", GOLD);
        p(l, sx1, sy0, BOARD_Z - 0.002, gx1, sy1, BOARD_Z + 0.002, "jjan_metal", GOLD);
        p(l, BOARD_X0 + 0.04, BOARD_Y0 + 0.04, BOARD_Z - 0.002, BOARD_X1 - 0.04, BOARD_Y1 - 0.1, BOARD_Z + 0.002, "jjan_white", BOARD_SCREEN);
        p(l, BOARD_X0 - 0.03, BOARD_Y1, BOARD_Z - 0.1, BOARD_X1 + 0.03, BOARD_Y1 + 0.05, BOARD_Z + 0.02, "jjan_fabric", SNOW);
        p(l, BOARD_X0 + 0.06, BOARD_Y1 - 0.025, BOARD_Z + 0.002, BOARD_X0 + 0.2, BOARD_Y1, BOARD_Z + 0.03, "jjan_fabric", SNOW_SHADE);
        double sx = (BOARD_X0 + BOARD_X1) / 2, sy = BOARD_Y1 + 0.09;
        p(l, sx - 0.05, sy - 0.015, BOARD_Z - 0.05, sx + 0.05, sy + 0.015, BOARD_Z - 0.03, "jjan_metal", GOLD);
        p(l, sx - 0.015, sy - 0.05, BOARD_Z - 0.05, sx + 0.015, sy + 0.05, BOARD_Z - 0.03, "jjan_metal", GOLD);
        p(l, sx - 0.006, BOARD_Y1 + 0.05, BOARD_Z - 0.046, sx + 0.006, sy - 0.015, BOARD_Z - 0.034, "jjan_metal", GOLD);
        return List.copyOf(l);
    }

    /** 난간 띠 하나: 안쪽 (±xi, ±zi) 와 바깥 (±xo, ±zo) 사이의 네모 고리, 뒤쪽은 칩 받침 자리를 비운다. */
    private static void railRing(List<Part> l, double xi, double zi, double xo, double zo, double y0, double y1, int color) {
        String tex = color == GOLD ? "jjan_metal" : "jjan_fabric";
        p(l, -xo, y0, zi, xo, y1, zo, tex, color);
        if (y1 <= TOP - 0.004) {
            p(l, -xo, y0, -zo, xo, y1, -zi, tex, color);   // 칩 받침보다 낮은 띠는 끊기지 않는다
        } else {
            p(l, -xo, y0, -zo, TRAY_X0, y1, -zi, tex, color);
            p(l, TRAY_X1, y0, -zo, xo, y1, -zi, tex, color);
        }
        p(l, -xo, y0, -zi, -xi, y1, zi, tex, color);
        p(l, xi, y0, -zi, xo, y1, zi, tex, color);
    }

    private static void icicle(List<Part> l, double x, double z, int n) {
        double len = 0.05 + hash(n, 5) * 0.17;
        double top = 0.70;
        l.add(new Part((float) (x - 0.025), (float) (top - len * 0.5), (float) (z - 0.025), (float) (x + 0.025), (float) top, (float) (z + 0.025), "jjan_white", ICE, true));
        l.add(new Part((float) (x - 0.012), (float) (top - len), (float) (z - 0.012), (float) (x + 0.012), (float) (top - len * 0.5), (float) (z + 0.012), "jjan_white", ICE, true));
    }

    /** 7x7 픽셀 눈송이: 앞치마 면(z) 위에 아주 얇게 붙인다. s = 면이 보는 방향(±Z). */
    private static void snowflake(List<Part> l, double cx, double cy, double z, double s) {
        String[] pat = {"...#...", ".#.#.#.", "..###..", "#######", "..###..", ".#.#.#.", "...#..."};
        double k = 0.024;
        for (int r = 0; r < 7; r++) {
            for (int c = 0; c < 7; c++) {
                if (pat[r].charAt(c) != '#') continue;
                double x0 = cx + (c - 3.5) * k, y0 = cy + (3.5 - r - 1) * k;
                p(l, x0, y0, z - s * 0.001, x0 + k, y0 + k, z + s * 0.005, "jjan_metal", r == 3 && c == 3 ? GOLD_DARK : GOLD);
            }
        }
    }

    /** 휠 중심을 둘러싼 고리를 1/32 블록 픽셀 원으로 쌓는다 (행마다 한두 개의 상자). */
    private static void ring(List<Part> l, double rIn, double rOut, double y0, double y1, String tex, int color) {
        double step = PX;
        int rows = (int) Math.ceil(rOut / step);
        for (int j = -rows; j < rows; j++) {
            double zc = (j + 0.5) * step;
            if (Math.abs(zc) >= rOut) continue;
            double xo = Math.sqrt(rOut * rOut - zc * zc);
            xo = Math.round(xo / step) * step;
            if (xo <= 0) continue;
            double xi = Math.abs(zc) < rIn ? Math.round(Math.sqrt(rIn * rIn - zc * zc) / step) * step : 0;
            if (xi <= 0) {
                p(l, WX - xo, y0, WZ + j * step, WX + xo, y1, WZ + (j + 1) * step, tex, color);
            } else if (xo > xi) {
                p(l, WX - xo, y0, WZ + j * step, WX - xi, y1, WZ + (j + 1) * step, tex, color);
                p(l, WX + xi, y0, WZ + j * step, WX + xo, y1, WZ + (j + 1) * step, tex, color);
            }
        }
    }
}
