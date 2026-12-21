package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 블랙잭 테이블의 모양 (서버·클라이언트·에셋 생성기 공용). 좌표는 테이블 로컬 블록 단위로, 원점은 기준(마스터) 칸의 바닥 중심,
 * 정면(플레이어 쪽)이 +Z, 보는 사람 오른쪽이 +X 다.
 *
 * 반달(D) 모양 테이블: 곧은 변(Z = ZB)이 딜러 쪽, 둥근 변이 플레이어 쪽. 둥근 변을 따라 가죽 쿠션 난간이 두르고,
 * 펠트 위 둥근 줄에 자리 다섯(SEAT_DEG, 0 번이 딜러 왼쪽 = 보는 사람 오른쪽, 첫 번째로 카드를 받는 자리)이 있다.
 * 딜러 쪽에는 칩 받침(칩 교환소), 카드 슈(+X), 버린 카드 통(−X), 테이블 규칙 안내판(관리자가 누르면 규칙 화면)이 있고,
 * 그 뒤에 눈사람 딜러가 선다. 바닥 5 × 3 칸, 눈사람 칸만 한 칸 더 올라간다.
 *
 * 자리마다 쓰는 좌표계: 자리 중심에서 플레이어 쪽(바깥)이 out, 플레이어가 볼 때 오른쪽이 along.
 * 카드는 자리 안쪽(딜러 쪽)에, 칩은 베팅 동그라미에, 내 차례의 버튼은 동그라미와 난간 사이에 놓인다.
 */
public final class BlackjackTable {
    private BlackjackTable() {}

    public static final double PX = 1.0 / 32.0;
    /** 펠트 윗면, 쿠션 난간 윗면, 앞치마 아래 끝 높이. */
    public static final double TOP = 0.86, RAIL_TOP = 0.955, APRON_Y = 0.6;
    /** 곧은 변(딜러 쪽 펠트 끝)과 테이블 뒤끝. */
    public static final double ZB = -18 * PX, BACK = ZB - 0.075;
    /** 펠트(안쪽)·난간 바깥 반지름 (가로 a, 세로 b, 중심 (0, ZB)). */
    public static final double A_IN = 2.20, B_IN = 1.78, A_OUT = 2.42, B_OUT = 1.98;

    /** 펠트 그림: 1px = 1/64 블록, 안쪽 반달을 덮는 사각형 (밖은 투명). */
    public static final int FELT_PPB = 64;
    public static final int FELT_W = (int) Math.ceil(A_IN * 2 * FELT_PPB) + 2, FELT_H = (int) Math.ceil(B_IN * FELT_PPB) + 1;
    public static final double FX0 = -FELT_W / 2.0 / FELT_PPB, FX1 = -FX0, FZ0 = ZB, FZ1 = ZB + (double) FELT_H / FELT_PPB;

    // ------------------------------------------------------------------ 자리

    public static final int SEATS = 5;
    public static final double SEAT_A = 1.68, SEAT_B = 1.28;
    public static final double[] SEAT_DEG = {60, 30, 0, -30, -60};
    /** 베팅 동그라미 반지름 (펠트에 금 테로 인쇄). */
    public static final double CIRCLE_R = 0.12;
    /** 카드 크기와 자리 중심에서 첫 카드까지 (안쪽으로). */
    public static final double CARD_W = 0.15, CARD_H = 0.21, CARD_IN = 0.30;
    /** 다음 카드가 비켜 놓이는 양 (along, out). */
    public static final double CARD_STEP_ALONG = 0.036, CARD_STEP_OUT = -0.046;
    /** 손을 나누면 손 사이 간격 (along). */
    public static final double HAND_GAP = 0.25, HAND_GAP_MANY = 0.2;
    /** 버튼: 크기, 간격, 자리 중심에서 바깥으로. */
    public static final double BTN_W = 0.15, BTN_D = 0.095, BTN_STEP = 0.162, BTN_OUT = 0.265;
    /** 보험 칩 자리 (자리 중심에서 안쪽으로). */
    public static final double INSURANCE_IN = 0.17;

    private static final double[][] SEAT_POS = new double[SEATS][];
    private static final double[][] SEAT_OUT = new double[SEATS][];

    static {
        for (int i = 0; i < SEATS; i++) {
            double a = Math.toRadians(SEAT_DEG[i]);
            double x = SEAT_A * Math.sin(a), dz = SEAT_B * Math.cos(a);
            SEAT_POS[i] = new double[]{x, ZB + dz};
            double nx = x / (SEAT_A * SEAT_A), nz = dz / (SEAT_B * SEAT_B), len = Math.hypot(nx, nz);
            SEAT_OUT[i] = new double[]{nx / len, nz / len};
        }
    }

    /** 자리 i 의 베팅 동그라미 중심 {x, z}. */
    public static double[] seat(int i) {
        return SEAT_POS[i];
    }

    /** 자리 i 에서 플레이어 쪽(바깥) 단위 벡터 {x, z}. */
    public static double[] out(int i) {
        return SEAT_OUT[i];
    }

    /** 자리 i 의 플레이어가 볼 때 오른쪽 단위 벡터 {x, z}. */
    public static double[] along(int i) {
        return new double[]{SEAT_OUT[i][1], -SEAT_OUT[i][0]};
    }

    /** 자리 i 를 마주 보는 회전 (Y 축, 라디안): 로컬 +Z 가 바깥, +X 가 오른쪽이 된다. */
    public static double yaw(int i) {
        return Math.atan2(SEAT_OUT[i][0], SEAT_OUT[i][1]);
    }

    /** 자리 좌표계의 점 → 테이블 로컬 {x, z}. */
    public static double[] seatPoint(int i, double along, double out) {
        double[] c = SEAT_POS[i], o = SEAT_OUT[i];
        return new double[]{c[0] + along * o[1] + out * o[0], c[1] - along * o[0] + out * o[1]};
    }

    /** 테이블 로컬 (x, z) → 자리 i 좌표계 {along, out}. */
    public static double[] toSeat(int i, double x, double z) {
        double[] c = SEAT_POS[i], o = SEAT_OUT[i];
        double dx = x - c[0], dz = z - c[1];
        return new double[]{dx * o[1] - dz * o[0], dx * o[0] + dz * o[1]};
    }

    /** 손 h (모두 n 손) 의 가운데가 자리 중심에서 비켜난 양 (along). */
    public static double handAlong(int h, int n) {
        return (h - (n - 1) / 2.0) * (n <= 2 ? HAND_GAP : HAND_GAP_MANY);
    }

    /** 손 h 의 k 번째 카드 중심 {x, z}. */
    public static double[] cardPos(int seat, int h, int n, int k) {
        return seatPoint(seat, handAlong(h, n) + k * CARD_STEP_ALONG, -CARD_IN + k * CARD_STEP_OUT);
    }

    /** 손 h 의 칩 더미 자리 {x, z} (더블한 칩은 extra = 1 로 옆에). */
    public static double[] chipPos(int seat, int h, int n, int extra) {
        return seatPoint(seat, handAlong(h, n) + extra * 0.072, n > 1 ? 0.01 : 0);
    }

    /** 버튼 k (모두 n 개) 의 중심 {x, z}. */
    public static double[] buttonPos(int seat, int k, int n) {
        return seatPoint(seat, (k - (n - 1) / 2.0) * BTN_STEP, BTN_OUT);
    }

    /** (x, z) 가 자리 i 의 n 개 버튼 중 몇 번째 위인지 (아니면 -1). 펠트 높이 근처만. */
    public static int buttonAt(int seat, int n, double x, double y, double z) {
        if (n <= 0 || Math.abs(y - TOP) > 0.04) return -1;
        double[] s = toSeat(seat, x, z);
        if (Math.abs(s[1] - BTN_OUT) > BTN_D / 2 + 0.012) return -1;
        double k = s[0] / BTN_STEP + (n - 1) / 2.0;
        int i = (int) Math.round(k);
        if (i < 0 || i >= n || Math.abs(k - i) * BTN_STEP > BTN_W / 2 + 0.008) return -1;
        return i;
    }

    /** (x, z) 가 어느 자리의 베팅 동그라미(와 그 둘레) 위인지 (아니면 -1). */
    public static int seatAt(double x, double y, double z) {
        if (Math.abs(y - TOP) > 0.04) return -1;
        for (int i = 0; i < SEATS; i++) {
            double[] s = toSeat(i, x, z);
            if (Math.abs(s[0]) <= 0.21 && s[1] >= -0.42 && s[1] <= BTN_OUT - BTN_D / 2 - 0.01) return i;
        }
        return -1;
    }

    // ------------------------------------------------------------------ 딜러 쪽

    /** 딜러 카드 줄의 가운데와 카드 간격 (보는 사람 쪽을 향해 놓인다). */
    public static final double DEALER_Z = ZB + 0.40, DEALER_STEP = 0.118;
    /** 카드 슈 (딜러 왼쪽 = +X). 카드는 MOUTH 에서 나온다. */
    public static final double SHOE_X0 = 1.34, SHOE_X1 = 1.64, SHOE_Z0 = ZB + 0.04, SHOE_Z1 = ZB + 0.36, SHOE_H = 0.105;
    public static final double MOUTH_X = 1.42, MOUTH_Y = TOP + 0.07, MOUTH_Z = ZB + 0.38;
    /** 버린 카드 통 (딜러 오른쪽 = −X). */
    public static final double DISCARD_X = -1.44, DISCARD_Z = ZB + 0.18;
    /** 딜러 칩 받침 (누르면 칩 교환소). */
    public static final double RACK_X0 = -0.52, RACK_X1 = 0.52, RACK_Z0 = ZB + 0.012, RACK_Z1 = ZB + 0.175, RACK_H = 0.04;
    /** 테이블 규칙 안내판 (뒤 왼쪽 구석, 관리자가 누르면 규칙 화면). */
    public static final double SIGN_X0 = -2.02, SIGN_X1 = -1.66, SIGN_Z0 = ZB + 0.045, SIGN_Z1 = ZB + 0.165, SIGN_FACE_Z = ZB + 0.112,
            SIGN_Y0 = TOP + 0.012, SIGN_Y1 = TOP + 0.13;

    public static double[] dealerCard(int k, int n) {
        return new double[]{(k - (n - 1) / 2.0) * DEALER_STEP, DEALER_Z};
    }

    public static boolean onRack(double x, double y, double z) {
        return x >= RACK_X0 - 0.02 && x <= RACK_X1 + 0.02 && z >= BACK - 0.02 && z <= RACK_Z1 + 0.03 && y >= TOP - 0.03 && y <= TOP + RACK_H + 0.03;
    }

    public static boolean onSign(double x, double y, double z) {
        return x >= SIGN_X0 - 0.02 && x <= SIGN_X1 + 0.02 && z >= SIGN_Z0 - 0.03 && z <= SIGN_Z1 + 0.03 && y >= TOP - 0.01 && y <= SIGN_Y1 + 0.03;
    }

    public static boolean onShoe(double x, double y, double z) {
        return x >= SHOE_X0 - 0.02 && x <= SHOE_X1 + 0.02 && z >= SHOE_Z0 - 0.02 && z <= SHOE_Z1 + 0.04 && y >= TOP - 0.01 && y <= TOP + SHOE_H + 0.03;
    }

    // ------------------------------------------------------------------ 눈사람 딜러

    public static final double SNOW_X = 0, SNOW_Z = -1.05;
    /** 공 셋 (아래·몸통·머리) 의 중심 높이와 반지름. */
    public static final double BALL1_Y = 0.36, BALL1_R = 0.36, BALL2_Y = 0.99, BALL2_R = 0.285, HEAD_Y = 1.43, HEAD_R = 0.2;
    /** 목 (머리가 도는 축 높이) 과 어깨 (팔 시작). */
    public static final double NECK_Y = 1.24, SHOULDER_X = 0.24, SHOULDER_Y = 1.07, ARM_LEN = 0.5;
    public static final double HAT_TOP = 1.9;

    public static boolean onSnowman(double x, double y, double z) {
        double dx = x - SNOW_X, dz = z - SNOW_Z;
        return y > TOP - 0.2 && dx * dx + dz * dz < 0.42 * 0.42;
    }

    // ------------------------------------------------------------------ 반달 모양

    /** (x, z) 가 반지름 (a, b) 반달 안인지 (곧은 변 뒤는 밖). */
    public static boolean inD(double x, double z, double a, double b) {
        if (z < ZB) return false;
        double u = x / a, v = (z - ZB) / b;
        return u * u + v * v <= 1;
    }

    public static boolean onFelt(double x, double z) {
        return inD(x, z, A_IN, B_IN);
    }

    /** 반달 (a, b) 를 step 간격 줄로 나눈 상자들 {x0, z0, x1, z1} (inner 가 있으면 그 안은 뺀 고리). back 이면 곧은 변 뒤 BACK 까지 사각형도. */
    public static List<double[]> dRows(double a, double b, double inA, double inB, double step, boolean back) {
        List<double[]> out = new ArrayList<>();
        int i0 = (int) Math.floor(-a / step) - 1, i1 = (int) Math.ceil(a / step) + 1;
        int rows = (int) Math.ceil(b / step) + 1;
        for (int j = 0; j < rows; j++) {
            double z0 = ZB + j * step, z1 = z0 + step, zc = (z0 + z1) / 2;
            int start = Integer.MIN_VALUE;
            for (int i = i0; i <= i1 + 1; i++) {
                double xc = (i + 0.5) * step;
                boolean in = i <= i1 && inD(xc, zc, a, b) && !(inA > 0 && inD(xc, zc, inA, inB));
                if (in && start == Integer.MIN_VALUE) start = i;
                if (!in && start != Integer.MIN_VALUE) {
                    out.add(new double[]{start * step, z0, i * step, z1});
                    start = Integer.MIN_VALUE;
                }
            }
        }
        if (back) out.add(new double[]{-a, BACK, a, ZB});
        return out;
    }

    // ------------------------------------------------------------------ 충돌 상자·칸

    /** 단단한 부분 {x0, y0, z0, x1, y1, z1}. */
    public static final List<double[]> SOLID = new ArrayList<>();
    /** 다리 중심 {x, z} — 설치할 때 이 아래가 단단해야 한다 (눈사람 자리도). */
    public static final double[][] LEGS = {{-1.55, -0.22}, {1.55, -0.22}, {-0.78, 0.95}, {0.78, 0.95}, {SNOW_X, SNOW_Z}};
    public static final double LEG = 0.085;

    static {
        double s = 1.0 / 16;
        for (double[] r : dRows(A_OUT, B_OUT, 0, 0, s, true)) SOLID.add(new double[]{r[0], APRON_Y, r[1], r[2], TOP, r[3]});
        for (double[] r : dRows(A_OUT, B_OUT, A_IN + 0.02, B_IN + 0.02, s, false)) SOLID.add(new double[]{r[0], TOP, r[1], r[2], RAIL_TOP, r[3]});
        for (int k = 0; k < 4; k++) {
            double[] l = LEGS[k];
            SOLID.add(new double[]{l[0] - LEG, 0, l[1] - LEG, l[0] + LEG, APRON_Y, l[1] + LEG});
        }
        SOLID.add(new double[]{SNOW_X - 0.34, 0, SNOW_Z - 0.34, SNOW_X + 0.34, HAT_TOP, SNOW_Z + 0.32});
        SOLID.add(new double[]{SHOE_X0, TOP, SHOE_Z0, SHOE_X1, TOP + SHOE_H, SHOE_Z1});
        SOLID.add(new double[]{RACK_X0, TOP, RACK_Z0, RACK_X1, TOP + RACK_H, RACK_Z1});
        SOLID.add(new double[]{SIGN_X0, TOP, SIGN_Z0, SIGN_X1, SIGN_Y1, SIGN_Z1});
    }

    public static final int MIN_X = -2, MAX_X = 2, MIN_Z = -1, MAX_Z = 1, MAX_Y = 1;
    /** 부속 블록 상태의 칸 번호 = 로컬 좌표 + OFF. */
    public static final int OFF = 2;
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
            double[] r = RouletteTable.rotate(x0 - (lx - 0.5), x1 - (lx - 0.5), z0 - (lz - 0.5), z1 - (lz - 0.5), facing);
            out = Shapes.or(out, Shapes.box(r[0], y0 - ly, r[2], r[1], y1 - ly, r[3]));
        }
        return out.isEmpty() ? Shapes.box(0.3, 0, 0.3, 0.7, 0.1, 0.7) : out.optimize();
    }

    // ------------------------------------------------------------------ 겉모습 (움직이지 않는 부분)

    // 겨울 카지노 공통 팔레트 (CasinoStyle): 짙은 호두나무, 버건디 가죽 쿠션, 금 장식, 눈. 펠트는 상록
    public static final int WALNUT = CasinoStyle.WALNUT, WALNUT_DARK = CasinoStyle.WALNUT_DARK, WALNUT_EDGE = CasinoStyle.WALNUT_EDGE;
    public static final int LEATHER = CasinoStyle.LEATHER, LEATHER_HI = CasinoStyle.LEATHER_HI, LEATHER_DARK = CasinoStyle.LEATHER_DARK;
    public static final int GOLD = CasinoStyle.GOLD, GOLD_DARK = CasinoStyle.GOLD_DARK, FELT = CasinoStyle.FELT_BLACKJACK, FELT_DARK = 0xFF16452F;
    public static final int SNOW = CasinoStyle.SNOW, SNOW_SHADE = CasinoStyle.SNOW_SHADE, COAL = 0xFF1E1E22, CARROT = 0xFFE8771E, HAT = 0xFF1A1A1F,
            HAT_BAND = 0xFFB0222C, STICK = 0xFF5B3A22, BOW = 0xFFC2202E, HOLLY = CasinoStyle.HOLLY, BERRY = CasinoStyle.BERRY;
    public static final int SHOE_RED = 0xFF6B1820, CARD_BACK = 0xFF1C2E5C, CARD_EDGE = 0xFFF4EFE3;

    /** 그릴 조각 (RouletteTable.Part 와 같은 꼴). */
    public static final List<RouletteTable.Part> PARTS = buildParts();
    /** 눈사람 머리 (모자·얼굴 포함): 렌더러가 목을 축으로 돌려 그린다. */
    public static final List<RouletteTable.Part> HEAD = snowmanHead(SNOW_X, SNOW_Z);

    static void p(List<RouletteTable.Part> l, double xa, double ya, double za, double xb, double yb, double zb, String tex, int color) {
        l.add(new RouletteTable.Part((float) Math.min(xa, xb), (float) Math.min(ya, yb), (float) Math.min(za, zb),
                (float) Math.max(xa, xb), (float) Math.max(ya, yb), (float) Math.max(za, zb), tex, color, false));
    }

    /** 복셀 공: step 두께 판마다 팔각형 (세 상자). 아래쪽일수록 눈 그늘. */
    static void ball(List<RouletteTable.Part> l, double cx, double cy, double cz, double r, double step, double yMin) {
        int n = (int) Math.round(2 * r / step);
        for (int i = 0; i < n; i++) {
            double y0 = cy - r + i * step, y1 = y0 + step;
            if (y1 <= yMin) continue;
            double dy = (y0 + y1) / 2 - cy;
            double rr = Math.sqrt(Math.max(0, r * r - dy * dy));
            if (rr < step * 0.6) rr = step * 0.6;
            double k = (double) i / n;
            int c = mix(SNOW_SHADE, SNOW, Math.min(1, 0.35 + k));
            p(l, cx - rr, y0, cz - rr * 0.58, cx + rr, y1, cz + rr * 0.58, "jjan_white", c);
            p(l, cx - rr * 0.58, y0, cz - rr, cx + rr * 0.58, y1, cz + rr, "jjan_white", c);
            p(l, cx - rr * 0.86, y0, cz - rr * 0.86, cx + rr * 0.86, y1, cz + rr * 0.86, "jjan_white", c);
        }
    }

    static int mix(int a, int b, double t) {
        int r = (int) Math.round((a >> 16 & 255) * (1 - t) + (b >> 16 & 255) * t);
        int g = (int) Math.round((a >> 8 & 255) * (1 - t) + (b >> 8 & 255) * t);
        int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    private static List<RouletteTable.Part> buildParts() {
        List<RouletteTable.Part> l = new ArrayList<>();
        double px = PX;
        // 다리: 호두나무 기둥 + 짙은 받침 + 금 띠 (눈사람 자리는 다리가 아니다)
        for (int k = 0; k < 4; k++) {
            double[] g = LEGS[k];
            p(l, g[0] - LEG - 0.025, 0, g[1] - LEG - 0.025, g[0] + LEG + 0.025, 0.06, g[1] + LEG + 0.025, "jjan_wood", WALNUT_DARK);
            p(l, g[0] - LEG, 0.06, g[1] - LEG, g[0] + LEG, APRON_Y, g[1] + LEG, "jjan_plank", WALNUT);
            p(l, g[0] - LEG - 0.006, 0.44, g[1] - LEG - 0.006, g[0] + LEG + 0.006, 0.47, g[1] + LEG + 0.006, "jjan_metal", GOLD);
        }
        // 앞치마 (몸통): 안으로 조금 들어간 짙은 나무, 위쪽은 금 띠
        for (double[] r : dRows(A_OUT - 0.07, B_OUT - 0.07, 0, 0, px, true)) p(l, r[0], APRON_Y, r[1], r[2], TOP - 0.075, r[3], "jjan_plank", WALNUT_DARK);
        for (double[] r : dRows(A_OUT - 0.02, B_OUT - 0.02, A_OUT - 0.075, B_OUT - 0.075, px, false))
            p(l, r[0], TOP - 0.075, r[1], r[2], TOP - 0.058, r[3], "jjan_metal", GOLD_DARK);
        // 상판 (펠트 밑 나무판) 과 딜러 쪽 나무 끝
        for (double[] r : dRows(A_OUT - 0.02, B_OUT - 0.02, 0, 0, px * 2, false)) p(l, r[0], TOP - 0.058, r[1], r[2], TOP - 0.004, r[3], "jjan_plank", WALNUT);
        p(l, -A_OUT, TOP - 0.075, BACK, A_OUT, TOP + 0.012, ZB, "jjan_plank_z", WALNUT_EDGE);
        p(l, -A_OUT + 0.06, TOP + 0.012, BACK + 0.028, A_OUT - 0.06, TOP + 0.016, BACK + 0.04, "jjan_metal", GOLD);
        // 쿠션 난간: 안쪽 말린 턱은 밝게, 가운데가 가장 높고, 바깥은 조금 낮게
        double mid0 = 0.2, mid1 = 0.82;
        double aSpan = A_OUT - A_IN, bSpan = B_OUT - B_IN;
        double[][] bands = {{0, mid0, RAIL_TOP - 0.022}, {mid0, mid1, RAIL_TOP}, {mid1, 1, RAIL_TOP - 0.018}};
        int[] colors = {LEATHER_HI, LEATHER, LEATHER_DARK};
        for (int b = 0; b < 3; b++) {
            double ia = A_IN + aSpan * bands[b][0], ib = B_IN + bSpan * bands[b][0];
            double oa = A_IN + aSpan * bands[b][1], ob = B_IN + bSpan * bands[b][1];
            for (double[] r : dRows(oa, ob, ia, ib, px, false)) p(l, r[0], TOP - 0.03, r[1], r[2], bands[b][2], r[3], "jjan_fabric", colors[b]);
        }
        // 쿠션 바깥 끝 금 줄
        for (double[] r : dRows(A_OUT + 0.004, B_OUT + 0.004, A_OUT - 0.012, B_OUT - 0.012, px, false))
            p(l, r[0], TOP - 0.045, r[1], r[2], TOP - 0.03, r[3], "jjan_metal", GOLD);
        // 난간의 두 끝(곧은 변) 마개
        for (double sx : new double[]{-1, 1}) p(l, sx * A_IN, TOP - 0.03, ZB - 0.004, sx * (A_OUT + 0.004), RAIL_TOP - 0.01, ZB + 0.03, "jjan_metal", GOLD_DARK);

        // 딜러 칩 받침: 나무 틀 안에 칩 줄 열 개 (누우면 막대처럼 보인다)
        p(l, RACK_X0, TOP - 0.004, RACK_Z0, RACK_X1, TOP + 0.012, RACK_Z1, "jjan_plank", WALNUT_DARK);
        p(l, RACK_X0, TOP + 0.012, RACK_Z0, RACK_X1, TOP + RACK_H, RACK_Z0 + 0.012, "jjan_plank", WALNUT_EDGE);
        p(l, RACK_X0, TOP + 0.012, RACK_Z1 - 0.012, RACK_X1, TOP + RACK_H, RACK_Z1, "jjan_plank", WALNUT_EDGE);
        p(l, RACK_X0, TOP + 0.012, RACK_Z0, RACK_X0 + 0.012, TOP + RACK_H, RACK_Z1, "jjan_plank", WALNUT_EDGE);
        p(l, RACK_X1 - 0.012, TOP + 0.012, RACK_Z0, RACK_X1, TOP + RACK_H, RACK_Z1, "jjan_plank", WALNUT_EDGE);
        int[] rolls = {4, 4, 3, 3, 2, 2, 1, 1, 0, 0};
        double w = (RACK_X1 - RACK_X0 - 0.024) / rolls.length;
        for (int k = 0; k < rolls.length; k++) {
            double x0 = RACK_X0 + 0.012 + k * w + 0.006, x1 = x0 + w - 0.012;
            int t = rolls[k];
            p(l, x0, TOP + 0.012, RACK_Z0 + 0.018, x1, TOP + 0.034, RACK_Z1 - 0.018, "jjan_white", 0xFF000000 | CasinoChips.BODY[t]);
            for (double z = RACK_Z0 + 0.03; z < RACK_Z1 - 0.03; z += 0.024)
                p(l, x0 - 0.0005, TOP + 0.02, z, x1 + 0.0005, TOP + 0.0345, z + 0.006, "jjan_white", 0xFF000000 | CasinoChips.SPOT[t]);
        }

        // 카드 슈: 붉은 옻칠 상자, 위에 엎어 둔 카드 더미, 앞쪽 비스듬한 입, 금 테
        p(l, SHOE_X0, TOP - 0.004, SHOE_Z0, SHOE_X1, TOP + 0.016, SHOE_Z1, "jjan_plank", SHOE_RED);
        p(l, SHOE_X0, TOP + 0.016, SHOE_Z0, SHOE_X0 + 0.02, TOP + SHOE_H, SHOE_Z1 - 0.06, "jjan_plank", SHOE_RED);
        p(l, SHOE_X1 - 0.02, TOP + 0.016, SHOE_Z0, SHOE_X1, TOP + SHOE_H, SHOE_Z1 - 0.06, "jjan_plank", SHOE_RED);
        p(l, SHOE_X0, TOP + 0.016, SHOE_Z0, SHOE_X1, TOP + SHOE_H, SHOE_Z0 + 0.02, "jjan_plank", SHOE_RED);
        p(l, SHOE_X0 + 0.02, TOP + 0.016, SHOE_Z0 + 0.02, SHOE_X1 - 0.02, TOP + SHOE_H - 0.012, SHOE_Z1 - 0.07, "jjan_white", CARD_EDGE);
        p(l, SHOE_X0 + 0.022, TOP + SHOE_H - 0.012, SHOE_Z0 + 0.022, SHOE_X1 - 0.022, TOP + SHOE_H - 0.006, SHOE_Z1 - 0.072, "jjan_white", CARD_BACK);
        for (int k = 0; k < 4; k++) {
            double z0 = SHOE_Z1 - 0.07 + k * 0.0175, y1 = TOP + SHOE_H - 0.012 - k * 0.022;
            p(l, SHOE_X0 + 0.02, TOP + 0.016, z0, SHOE_X1 - 0.02, y1, z0 + 0.0175, "jjan_plank", SHOE_RED);
        }
        p(l, SHOE_X0 - 0.004, TOP + SHOE_H - 0.004, SHOE_Z0 - 0.004, SHOE_X1 + 0.004, TOP + SHOE_H, SHOE_Z0 + 0.024, "jjan_metal", GOLD);
        p(l, SHOE_X0 - 0.004, TOP + 0.012, SHOE_Z1 - 0.004, SHOE_X1 + 0.004, TOP + 0.02, SHOE_Z1 + 0.004, "jjan_metal", GOLD);

        // 버린 카드 통: 낮은 나무 틀 (안의 카드는 렌더러가 그린다)
        double dx0 = DISCARD_X - 0.11, dx1 = DISCARD_X + 0.11, dz0 = DISCARD_Z - 0.14, dz1 = DISCARD_Z + 0.14;
        p(l, dx0, TOP - 0.004, dz0, dx1, TOP + 0.006, dz1, "jjan_plank", WALNUT_DARK);
        p(l, dx0, TOP + 0.006, dz0, dx0 + 0.014, TOP + 0.05, dz1, "jjan_plank", WALNUT_EDGE);
        p(l, dx1 - 0.014, TOP + 0.006, dz0, dx1, TOP + 0.05, dz1, "jjan_plank", WALNUT_EDGE);
        p(l, dx0, TOP + 0.006, dz0, dx1, TOP + 0.05, dz0 + 0.014, "jjan_plank", WALNUT_EDGE);
        p(l, dx0 - 0.003, TOP + 0.046, dz0 - 0.003, dx1 + 0.003, TOP + 0.052, dz0 + 0.017, "jjan_metal", GOLD);

        // 테이블 규칙 안내판: 금 받침 위에 선 검은 판 (글은 렌더러가 쓴다)
        p(l, SIGN_X0, TOP - 0.004, SIGN_Z0, SIGN_X1, SIGN_Y0, SIGN_Z1, "jjan_metal", GOLD_DARK);
        p(l, SIGN_X0 + 0.008, SIGN_Y0, SIGN_FACE_Z - 0.016, SIGN_X1 - 0.008, SIGN_Y1, SIGN_FACE_Z, "jjan_metal", GOLD);
        p(l, SIGN_X0 + 0.016, SIGN_Y0 + 0.008, SIGN_FACE_Z - 0.004, SIGN_X1 - 0.016, SIGN_Y1 - 0.008, SIGN_FACE_Z + 0.001, "jjan_white", CasinoStyle.SCREEN);

        // 딜러 쪽 두 구석의 호랑가시 장식
        for (double sx : new double[]{-1, 1}) {
            double cx = sx * (A_OUT - 0.2), cz = BACK + 0.035;
            for (int k = 0; k < 3; k++) {
                double a = Math.toRadians(-60 + k * 60);
                double lx = cx + Math.sin(a) * 0.05 * sx, lz = cz + 0.02 + Math.cos(a) * 0.015;
                p(l, lx - 0.035, TOP + 0.016, lz - 0.014, lx + 0.035, TOP + 0.024, lz + 0.014, "jjan_white", HOLLY);
            }
            p(l, cx - 0.012, TOP + 0.022, cz - 0.004, cx + 0.004, TOP + 0.036, cz + 0.012, "jjan_white", BERRY);
            p(l, cx + 0.004, TOP + 0.022, cz - 0.008, cx + 0.02, TOP + 0.036, cz + 0.008, "jjan_white", BERRY);
        }

        // 딜러 쪽 두 끝 난간 위에 쌓인 눈 (다른 카지노 블록과 같은 겨울 표시)
        for (double sx : new double[]{-1, 1}) CasinoStyle.snow(l, sx * 2.19, RAIL_TOP - 0.004, ZB + 0.04, sx * 2.37, ZB + 0.24, 0.026);

        snowmanBody(l, SNOW_X, SNOW_Z);
        return l;
    }

    /** 눈사람 몸 (아래 공·몸통·석탄 단추·나비넥타이·금 이름표). 포커 테이블 딜러도 같은 눈사람이다. */
    public static void snowmanBody(List<RouletteTable.Part> l, double sx, double sz) {
        // 눈사람 몸: 아래 공(테이블 뒤로 거의 가린다), 몸통, 석탄 단추, 붉은 나비넥타이
        ball(l, sx, BALL1_Y, sz, BALL1_R, 1.0 / 20, 0);
        ball(l, sx, BALL2_Y, sz, BALL2_R, 1.0 / 24, BALL1_Y + BALL1_R - 0.06);
        for (double y : new double[]{1.12, 0.99, 0.86}) {
            double dy = y - BALL2_Y, zf = sz + Math.sqrt(BALL2_R * BALL2_R - dy * dy) - 0.01;
            p(l, sx - 0.024, y - 0.024, zf, sx + 0.024, y + 0.024, zf + 0.026, "jjan_white", COAL);
        }
        double bz = sz + 0.17;
        p(l, sx - 0.022, NECK_Y - 0.03, bz, sx + 0.022, NECK_Y + 0.012, bz + 0.05, "jjan_white", 0xFF8E1520);
        p(l, sx - 0.085, NECK_Y - 0.045, bz + 0.01, sx - 0.022, NECK_Y + 0.028, bz + 0.042, "jjan_white", BOW);
        p(l, sx + 0.022, NECK_Y - 0.045, bz + 0.01, sx + 0.085, NECK_Y + 0.028, bz + 0.042, "jjan_white", BOW);
        // 금 이름표 (딜러)
        double tz = sz + Math.sqrt(BALL2_R * BALL2_R - 0.01) - 0.004;
        p(l, sx + 0.1, 1.04, tz - 0.06, sx + 0.19, 1.085, tz - 0.035, "jjan_metal", GOLD);
    }

    /** 눈사람 머리 (모자·얼굴 포함, 목 높이 NECK_Y 를 축으로 돈다). 포커 테이블 딜러도 같은 눈사람이다. */
    public static List<RouletteTable.Part> snowmanHead(double sx, double sz) {
        List<RouletteTable.Part> l = new ArrayList<>();
        ball(l, sx, HEAD_Y, sz, HEAD_R, 1.0 / 28, NECK_Y - 0.02);
        double fz = sz + HEAD_R;
        // 석탄 눈과 웃는 입
        for (double side : new double[]{-1, 1}) p(l, sx + side * 0.068 - 0.022, HEAD_Y + 0.045, fz - 0.03, sx + side * 0.068 + 0.022, HEAD_Y + 0.09, fz + 0.012, "jjan_white", COAL);
        double[][] smile = {{-0.09, -0.045}, {-0.05, -0.075}, {0, -0.088}, {0.05, -0.075}, {0.09, -0.045}};
        for (double[] s : smile) {
            double zf = sz + Math.sqrt(Math.max(0, HEAD_R * HEAD_R - s[0] * s[0] - s[1] * s[1])) - 0.012;
            p(l, sx + s[0] - 0.014, HEAD_Y + s[1] - 0.014, zf, sx + s[0] + 0.014, HEAD_Y + s[1] + 0.014, zf + 0.022, "jjan_white", COAL);
        }
        // 당근 코: 앞으로 갈수록 가늘게
        double ny = HEAD_Y + 0.0;
        p(l, sx - 0.03, ny - 0.03, fz - 0.03, sx + 0.03, ny + 0.03, fz + 0.04, "jjan_white", CARROT);
        p(l, sx - 0.021, ny - 0.021, fz + 0.04, sx + 0.021, ny + 0.021, fz + 0.1, "jjan_white", 0xFFF08A2E);
        p(l, sx - 0.012, ny - 0.012, fz + 0.1, sx + 0.012, ny + 0.012, fz + 0.15, "jjan_white", 0xFFF59A3E);
        // 검은 실크해트: 챙, 몸통, 붉은 띠, 호랑가시 한 가지
        double hy = HEAD_Y + HEAD_R - 0.035;
        p(l, sx - 0.215, hy, sz - 0.215, sx + 0.215, hy + 0.028, sz + 0.215, "jjan_white", HAT);
        p(l, sx - 0.135, hy + 0.028, sz - 0.135, sx + 0.135, HAT_TOP, sz + 0.135, "jjan_white", HAT);
        p(l, sx - 0.139, hy + 0.034, sz - 0.139, sx + 0.139, hy + 0.078, sz + 0.139, "jjan_white", HAT_BAND);
        p(l, sx + 0.06, hy + 0.05, sz + 0.139, sx + 0.13, hy + 0.072, sz + 0.147, "jjan_white", HOLLY);
        p(l, sx + 0.045, hy + 0.06, sz + 0.141, sx + 0.065, hy + 0.08, sz + 0.152, "jjan_white", BERRY);
        return l;
    }
}
