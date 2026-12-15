package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 포커 테이블의 모양 (서버·클라이언트·에셋 생성기 공용). 좌표는 테이블 로컬 블록 단위로, 원점은 기준(마스터) 칸의 바닥 중심,
 * 정면(놓은 사람 쪽)이 +Z, 보는 사람 오른쪽이 +X 다.
 *
 * 타원 테이블: 긴 변 가운데 뒤(−Z)에 눈사람 딜러가 서고, 나머지 둘레에 자리 여섯(0 번이 딜러 왼쪽 = 보는 사람 오른쪽 뒤, 번호는 시계 방향).
 * 펠트 가운데에 공용 카드 다섯 자리, 그 앞에 팟, 딜러 앞에 카지노 홀덤 때 딜러가 받는 카드 두 자리.
 * 딜러 쪽 펠트에 칩 받침(칩 교환소), 카드 더미(+X), 버린 카드 통(−X)이 있고, 눈사람 왼쪽 뒤에 규칙판이 선다.
 * 바닥 5 × 3 칸에 딜러와 규칙판 칸이 뒤로 한 줄 더.
 *
 * 자리마다 쓰는 좌표계 (블랙잭과 같다): 자리 중심에서 플레이어 쪽(바깥)이 out, 플레이어가 볼 때 오른쪽이 along.
 * 개인 카드 두 장이 자리 중심에, 스택(가진 칩)은 오른쪽, 이번 줄 베팅은 안쪽, 내 차례의 버튼은 카드와 난간 사이에 놓인다.
 */
public final class PokerTable {
    private PokerTable() {}

    public static final double PX = 1.0 / 32.0;
    public static final double TOP = BlackjackTable.TOP, RAIL_TOP = BlackjackTable.RAIL_TOP, APRON_Y = BlackjackTable.APRON_Y;
    /** 펠트(안쪽)·난간 바깥 반지름 (가로 a, 세로 b, 중심 원점). */
    public static final double A_IN = 2.20, B_IN = 1.14, A_OUT = 2.42, B_OUT = 1.36;

    /** 펠트 그림: 1px = 1/64 블록, 타원을 덮는 사각형 (밖은 투명). */
    public static final int FELT_PPB = 64;
    public static final int FELT_W = (int) Math.ceil(A_IN * 2 * FELT_PPB) + 4, FELT_H = (int) Math.ceil(B_IN * 2 * FELT_PPB) + 4;
    public static final double FX0 = -FELT_W / 2.0 / FELT_PPB, FX1 = -FX0, FZ0 = -FELT_H / 2.0 / FELT_PPB, FZ1 = -FZ0;

    public static final double CARD_W = BlackjackTable.CARD_W, CARD_H = BlackjackTable.CARD_H;

    // ------------------------------------------------------------------ 자리

    public static final int SEATS = 6;
    /** 자리 줄 (자리 중심이 놓이는 타원). */
    public static final double SEAT_A = 1.80, SEAT_B = 0.84;
    /** 첫 자리와 마지막 자리의 각도 (+Z 에서 +X 쪽으로, 도). 딜러는 180°. */
    public static final double SEAT_SPAN = 140;
    /** 개인 카드: 자리 중심에서 안쪽으로, 두 장 사이 (along). */
    public static final double HOLE_OUT = -0.04, HOLE_GAP = 0.085;
    /** 스택 칩 (along, out) · 이번 줄 베팅 칩 (out) · 딜러 버튼 (along, out). */
    public static final double STACK_ALONG = 0.25, STACK_OUT = -0.02, BET_OUT = -0.32, DBTN_ALONG = -0.24, DBTN_OUT = -0.2;
    /** 버튼: 크기, 간격, 자리 중심에서 바깥으로. */
    public static final double BTN_W = 0.15, BTN_D = 0.095, BTN_STEP = 0.162, BTN_OUT = 0.185;

    private static final double[][] SEAT_POS = new double[SEATS][];
    private static final double[][] SEAT_OUT = new double[SEATS][];

    static {
        // 자리 줄 타원을 따라 같은 간격 (호의 길이) 으로
        int steps = 4000;
        double t0 = Math.toRadians(SEAT_SPAN), t1 = -t0;
        double[] len = new double[steps + 1];
        for (int i = 1; i <= steps; i++) {
            double a = t0 + (t1 - t0) * (i - 1) / steps, b = t0 + (t1 - t0) * i / steps;
            len[i] = len[i - 1] + Math.hypot(SEAT_A * (Math.sin(b) - Math.sin(a)), SEAT_B * (Math.cos(b) - Math.cos(a)));
        }
        for (int s = 0; s < SEATS; s++) {
            double target = len[steps] * s / (SEATS - 1);
            int k = 0;
            while (k < steps && len[k] < target) k++;
            double th = t0 + (t1 - t0) * k / steps;
            double x = SEAT_A * Math.sin(th), z = SEAT_B * Math.cos(th);
            SEAT_POS[s] = new double[]{x, z};
            double nx = x / (SEAT_A * SEAT_A), nz = z / (SEAT_B * SEAT_B), l = Math.hypot(nx, nz);
            SEAT_OUT[s] = new double[]{nx / l, nz / l};
        }
    }

    public static double[] seat(int i) {
        return SEAT_POS[i];
    }

    public static double[] out(int i) {
        return SEAT_OUT[i];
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

    /** 개인 카드 k (0, 1) 의 중심 {x, z}. */
    public static double[] holePos(int seat, int k) {
        return seatPoint(seat, (k - 0.5) * HOLE_GAP, HOLE_OUT);
    }

    public static double[] stackPos(int seat) {
        return seatPoint(seat, STACK_ALONG, STACK_OUT);
    }

    /** 베팅 칩 자리: extra = 1 은 카지노 홀덤 콜 칩 (앤티 옆). */
    public static double[] betPos(int seat, int extra) {
        return seatPoint(seat, extra * 0.09, BET_OUT);
    }

    public static double[] dealerButtonPos(int seat) {
        return seatPoint(seat, DBTN_ALONG, DBTN_OUT);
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

    /** (x, z) 가 어느 자리 앞(카드·스택·베팅 칩 둘레)인지 (아니면 -1). */
    public static int seatAt(double x, double y, double z) {
        if (Math.abs(y - TOP) > 0.06) return -1;
        for (int i = 0; i < SEATS; i++) {
            double[] s = toSeat(i, x, z);
            if (Math.abs(s[0]) <= 0.36 && s[1] >= -0.44 && s[1] <= 0.4) return i;
        }
        return -1;
    }

    // ------------------------------------------------------------------ 가운데·딜러 쪽

    /** 공용 카드 다섯 줄의 가운데와 간격. */
    public static final double BOARD_Z = -0.16, BOARD_STEP = 0.2;
    /** 팟 칩 자리. */
    public static final double POT_X = 0, POT_Z = 0.2;
    /** 카지노 홀덤 딜러 카드 두 장. */
    public static final double DEALER_Z = -0.6, DEALER_STEP = 0.17;
    /** 카드 더미 (딜러 왼쪽 = +X): 카드는 MOUTH 에서 나온다. */
    public static final double DECK_X = 0.58, DECK_Z = -0.86, DECK_H = 0.03;
    public static final double MOUTH_X = DECK_X, MOUTH_Y = TOP + 0.05, MOUTH_Z = DECK_Z + 0.05;
    /** 버린 카드 통 (−X). */
    public static final double DISCARD_X = -0.58, DISCARD_Z = -0.86;
    /** 딜러 칩 받침 (누르면 칩 교환소). */
    public static final double RACK_X0 = -0.36, RACK_X1 = 0.36, RACK_Z0 = -1.11, RACK_Z1 = -0.95, RACK_H = 0.04;

    public static double[] boardPos(int k) {
        return new double[]{(k - 2) * BOARD_STEP, BOARD_Z};
    }

    public static double[] dealerCard(int k) {
        return new double[]{(k - 0.5) * DEALER_STEP, DEALER_Z};
    }

    public static boolean onRack(double x, double y, double z) {
        return x >= RACK_X0 - 0.02 && x <= RACK_X1 + 0.02 && z >= RACK_Z0 - 0.04 && z <= RACK_Z1 + 0.03 && y >= TOP - 0.03 && y <= TOP + RACK_H + 0.03;
    }

    public static boolean onDeck(double x, double y, double z) {
        return Math.abs(x - DECK_X) < CARD_H / 2 + 0.03 && Math.abs(z - DECK_Z) < CARD_W / 2 + 0.03 && y >= TOP - 0.01 && y <= TOP + DECK_H + 0.03;
    }

    // ------------------------------------------------------------------ 눈사람 딜러·규칙판

    public static final double SNOW_X = 0, SNOW_Z = -1.68;
    public static final double HEAD_Y = BlackjackTable.HEAD_Y, NECK_Y = BlackjackTable.NECK_Y, SHOULDER_X = BlackjackTable.SHOULDER_X,
            SHOULDER_Y = BlackjackTable.SHOULDER_Y, ARM_LEN = BlackjackTable.ARM_LEN, HAT_TOP = BlackjackTable.HAT_TOP;

    public static boolean onSnowman(double x, double y, double z) {
        double dx = x - SNOW_X, dz = z - SNOW_Z;
        return y > TOP - 0.2 && dx * dx + dz * dz < 0.42 * 0.42;
    }

    /** 규칙판 (눈사람 왼쪽 뒤에 선 이젤): 판의 좌우·높이, 앞면 z. 관리자가 누르면 규칙 화면. */
    public static final double SIGN_X0 = -1.42, SIGN_X1 = -0.78, SIGN_Y0 = 0.98, SIGN_Y1 = 1.62, SIGN_Z = -1.6, SIGN_T = 0.04;

    public static boolean onSign(double x, double y, double z) {
        return x >= SIGN_X0 - 0.03 && x <= SIGN_X1 + 0.03 && y >= SIGN_Y0 - 0.05 && y <= SIGN_Y1 + 0.05 && z >= SIGN_Z - SIGN_T - 0.04 && z <= SIGN_Z + 0.06;
    }

    // ------------------------------------------------------------------ 타원

    public static boolean inE(double x, double z, double a, double b) {
        double u = x / a, v = z / b;
        return u * u + v * v <= 1;
    }

    public static boolean onFelt(double x, double z) {
        return inE(x, z, A_IN, B_IN);
    }

    /** 타원 (a, b) 를 step 간격 줄로 나눈 상자들 {x0, z0, x1, z1} (inner 가 있으면 그 안은 뺀 고리). */
    public static List<double[]> eRows(double a, double b, double inA, double inB, double step) {
        List<double[]> out = new ArrayList<>();
        int i0 = (int) Math.floor(-a / step) - 1, i1 = (int) Math.ceil(a / step) + 1;
        int j0 = (int) Math.floor(-b / step) - 1, j1 = (int) Math.ceil(b / step) + 1;
        for (int j = j0; j <= j1; j++) {
            double z0 = j * step, z1 = z0 + step, zc = (z0 + z1) / 2;
            int start = Integer.MIN_VALUE;
            for (int i = i0; i <= i1 + 1; i++) {
                double xc = (i + 0.5) * step;
                boolean in = i <= i1 && inE(xc, zc, a, b) && !(inA > 0 && inE(xc, zc, inA, inB));
                if (in && start == Integer.MIN_VALUE) start = i;
                if (!in && start != Integer.MIN_VALUE) {
                    out.add(new double[]{start * step, z0, i * step, z1});
                    start = Integer.MIN_VALUE;
                }
            }
        }
        return out;
    }

    // ------------------------------------------------------------------ 충돌 상자·칸

    public static final List<double[]> SOLID = new ArrayList<>();
    /** 다리 중심 {x, z} — 설치할 때 이 아래가 단단해야 한다 (눈사람·규칙판 자리도). */
    public static final double[][] LEGS = {{-1.45, -0.55}, {1.45, -0.55}, {-1.45, 0.55}, {1.45, 0.55}, {SNOW_X, SNOW_Z}, {(SIGN_X0 + SIGN_X1) / 2, SIGN_Z}};
    public static final double LEG = 0.085;

    static {
        double s = 1.0 / 16;
        for (double[] r : eRows(A_OUT, B_OUT, 0, 0, s)) SOLID.add(new double[]{r[0], APRON_Y, r[1], r[2], TOP, r[3]});
        for (double[] r : eRows(A_OUT, B_OUT, A_IN + 0.02, B_IN + 0.02, s)) SOLID.add(new double[]{r[0], TOP, r[1], r[2], RAIL_TOP, r[3]});
        for (int k = 0; k < 4; k++) {
            double[] l = LEGS[k];
            SOLID.add(new double[]{l[0] - LEG, 0, l[1] - LEG, l[0] + LEG, APRON_Y, l[1] + LEG});
        }
        SOLID.add(new double[]{SNOW_X - 0.34, 0, SNOW_Z - 0.34, SNOW_X + 0.34, HAT_TOP, SNOW_Z + 0.32});
        SOLID.add(new double[]{SIGN_X0, 0, SIGN_Z - SIGN_T - 0.06, SIGN_X1, SIGN_Y1, SIGN_Z});
        SOLID.add(new double[]{RACK_X0, TOP, RACK_Z0, RACK_X1, TOP + RACK_H, RACK_Z1});
    }

    public static final int MIN_X = -2, MAX_X = 2, MIN_Z = -2, MAX_Z = 1, MAX_Y = 1;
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

    // 겨울 카지노 공통 팔레트 (CasinoStyle): 호두나무·버건디 가죽·금, 펠트는 깊은 청록
    public static final int WALNUT = CasinoStyle.WALNUT, WALNUT_DARK = CasinoStyle.WALNUT_DARK, WALNUT_EDGE = CasinoStyle.WALNUT_EDGE;
    public static final int LEATHER = CasinoStyle.LEATHER, LEATHER_HI = CasinoStyle.LEATHER_HI, LEATHER_DARK = CasinoStyle.LEATHER_DARK;
    public static final int GOLD = CasinoStyle.GOLD, GOLD_DARK = CasinoStyle.GOLD_DARK, FELT = CasinoStyle.FELT_POKER;
    public static final int CARD_BACK = BlackjackTable.CARD_BACK, CARD_EDGE = BlackjackTable.CARD_EDGE;
    public static final int SIGN_BOARD = CasinoStyle.SCREEN;

    public static final List<RouletteTable.Part> PARTS = buildParts();
    public static final List<RouletteTable.Part> HEAD = BlackjackTable.snowmanHead(SNOW_X, SNOW_Z);

    private static void p(List<RouletteTable.Part> l, double xa, double ya, double za, double xb, double yb, double zb, String tex, int color) {
        BlackjackTable.p(l, xa, ya, za, xb, yb, zb, tex, color);
    }

    private static List<RouletteTable.Part> buildParts() {
        List<RouletteTable.Part> l = new ArrayList<>();
        double px = PX;
        // 다리: 호두나무 기둥 + 짙은 받침 + 금 띠
        for (int k = 0; k < 4; k++) {
            double[] g = LEGS[k];
            p(l, g[0] - LEG - 0.025, 0, g[1] - LEG - 0.025, g[0] + LEG + 0.025, 0.06, g[1] + LEG + 0.025, "jjan_wood", WALNUT_DARK);
            p(l, g[0] - LEG, 0.06, g[1] - LEG, g[0] + LEG, APRON_Y, g[1] + LEG, "jjan_plank", WALNUT);
            p(l, g[0] - LEG - 0.006, 0.44, g[1] - LEG - 0.006, g[0] + LEG + 0.006, 0.47, g[1] + LEG + 0.006, "jjan_metal", GOLD);
        }
        // 앞치마와 금 띠, 펠트 밑 나무판
        for (double[] r : eRows(A_OUT - 0.07, B_OUT - 0.07, 0, 0, px)) p(l, r[0], APRON_Y, r[1], r[2], TOP - 0.075, r[3], "jjan_plank", WALNUT_DARK);
        for (double[] r : eRows(A_OUT - 0.02, B_OUT - 0.02, A_OUT - 0.075, B_OUT - 0.075, px))
            p(l, r[0], TOP - 0.075, r[1], r[2], TOP - 0.058, r[3], "jjan_metal", GOLD_DARK);
        for (double[] r : eRows(A_OUT - 0.02, B_OUT - 0.02, 0, 0, px * 2)) p(l, r[0], TOP - 0.058, r[1], r[2], TOP - 0.004, r[3], "jjan_plank", WALNUT);
        // 쿠션 난간: 안쪽 턱은 밝게, 가운데가 가장 높고, 바깥은 조금 낮게
        double aSpan = A_OUT - A_IN, bSpan = B_OUT - B_IN;
        double[][] bands = {{0, 0.2, RAIL_TOP - 0.022}, {0.2, 0.82, RAIL_TOP}, {0.82, 1, RAIL_TOP - 0.018}};
        int[] colors = {LEATHER_HI, LEATHER, LEATHER_DARK};
        for (int b = 0; b < 3; b++) {
            double ia = A_IN + aSpan * bands[b][0], ib = B_IN + bSpan * bands[b][0];
            double oa = A_IN + aSpan * bands[b][1], ob = B_IN + bSpan * bands[b][1];
            for (double[] r : eRows(oa, ob, ia, ib, px)) p(l, r[0], TOP - 0.03, r[1], r[2], bands[b][2], r[3], "jjan_fabric", colors[b]);
        }
        for (double[] r : eRows(A_OUT + 0.004, B_OUT + 0.004, A_OUT - 0.012, B_OUT - 0.012, px))
            p(l, r[0], TOP - 0.045, r[1], r[2], TOP - 0.03, r[3], "jjan_metal", GOLD);

        // 딜러 칩 받침: 나무 틀 안에 칩 줄 여덟
        p(l, RACK_X0, TOP - 0.004, RACK_Z0, RACK_X1, TOP + 0.012, RACK_Z1, "jjan_plank", WALNUT_DARK);
        p(l, RACK_X0, TOP + 0.012, RACK_Z0, RACK_X1, TOP + RACK_H, RACK_Z0 + 0.012, "jjan_plank", WALNUT_EDGE);
        p(l, RACK_X0, TOP + 0.012, RACK_Z1 - 0.012, RACK_X1, TOP + RACK_H, RACK_Z1, "jjan_plank", WALNUT_EDGE);
        p(l, RACK_X0, TOP + 0.012, RACK_Z0, RACK_X0 + 0.012, TOP + RACK_H, RACK_Z1, "jjan_plank", WALNUT_EDGE);
        p(l, RACK_X1 - 0.012, TOP + 0.012, RACK_Z0, RACK_X1, TOP + RACK_H, RACK_Z1, "jjan_plank", WALNUT_EDGE);
        int[] rolls = {4, 3, 3, 2, 2, 1, 1, 0};
        double w = (RACK_X1 - RACK_X0 - 0.024) / rolls.length;
        for (int k = 0; k < rolls.length; k++) {
            double x0 = RACK_X0 + 0.012 + k * w + 0.006, x1 = x0 + w - 0.012;
            int t = rolls[k];
            p(l, x0, TOP + 0.012, RACK_Z0 + 0.018, x1, TOP + 0.034, RACK_Z1 - 0.018, "jjan_white", 0xFF000000 | CasinoChips.BODY[t]);
            for (double z = RACK_Z0 + 0.03; z < RACK_Z1 - 0.03; z += 0.024)
                p(l, x0 - 0.0005, TOP + 0.02, z, x1 + 0.0005, TOP + 0.0345, z + 0.006, "jjan_white", 0xFF000000 | CasinoChips.SPOT[t]);
        }

        // 카드 더미 받침과 버린 카드 통 (안의 카드는 렌더러가 그린다)
        double hw = CARD_H / 2 + 0.02, hd = CARD_W / 2 + 0.02;
        p(l, DECK_X - hw, TOP - 0.004, DECK_Z - hd, DECK_X + hw, TOP + 0.004, DECK_Z + hd, "jjan_plank", BlackjackTable.SHOE_RED);
        p(l, DECK_X - hw - 0.004, TOP + 0.004, DECK_Z - hd - 0.004, DECK_X + hw + 0.004, TOP + 0.008, DECK_Z - hd + 0.01, "jjan_metal", GOLD);
        double dx0 = DISCARD_X - hw, dx1 = DISCARD_X + hw, dz0 = DISCARD_Z - hd, dz1 = DISCARD_Z + hd;
        p(l, dx0, TOP - 0.004, dz0, dx1, TOP + 0.006, dz1, "jjan_plank", WALNUT_DARK);
        p(l, dx0, TOP + 0.006, dz0, dx0 + 0.014, TOP + 0.04, dz1, "jjan_plank", WALNUT_EDGE);
        p(l, dx1 - 0.014, TOP + 0.006, dz0, dx1, TOP + 0.04, dz1, "jjan_plank", WALNUT_EDGE);
        p(l, dx0, TOP + 0.006, dz0, dx1, TOP + 0.04, dz0 + 0.014, "jjan_plank", WALNUT_EDGE);
        p(l, dx0 - 0.003, TOP + 0.036, dz0 - 0.003, dx1 + 0.003, TOP + 0.042, dz0 + 0.017, "jjan_metal", GOLD);

        // 규칙판: 호두나무 이젤 두 다리, 금 테 두른 검은 판 (글은 렌더러가 쓴다)
        double sx0 = SIGN_X0, sx1 = SIGN_X1, sz = SIGN_Z;
        for (double lx : new double[]{sx0 + 0.07, sx1 - 0.07}) {
            p(l, lx - 0.022, 0, sz - SIGN_T - 0.05, lx + 0.022, SIGN_Y0 + 0.02, sz - SIGN_T - 0.006, "jjan_plank", WALNUT);
            p(l, lx - 0.03, 0, sz - SIGN_T - 0.06, lx + 0.03, 0.04, sz - SIGN_T + 0.004, "jjan_wood", WALNUT_DARK);
        }
        p(l, sx0 + 0.04, SIGN_Y0 - 0.03, sz - SIGN_T - 0.01, sx1 - 0.04, SIGN_Y0 + 0.002, sz - 0.004, "jjan_plank", WALNUT_EDGE);
        p(l, sx0, SIGN_Y0, sz - SIGN_T, sx1, SIGN_Y1, sz - 0.008, "jjan_metal", GOLD);
        p(l, sx0 + 0.016, SIGN_Y0 + 0.016, sz - 0.009, sx1 - 0.016, SIGN_Y1 - 0.016, sz, "jjan_white", SIGN_BOARD);
        // 판 위 호랑가시 장식
        double hx = sx1 - 0.08, hy = SIGN_Y1 + 0.004;
        for (int k = 0; k < 3; k++) {
            double a = Math.toRadians(-60 + k * 60);
            double lx = hx + Math.sin(a) * 0.05;
            p(l, lx - 0.035, hy, sz - 0.03, lx + 0.035, hy + 0.012, sz - 0.004, "jjan_white", BlackjackTable.HOLLY);
        }
        p(l, hx - 0.012, hy + 0.008, sz - 0.024, hx + 0.008, hy + 0.026, sz - 0.002, "jjan_white", BlackjackTable.BERRY);

        // 딜러 쪽 난간 위 호랑가시 장식 (눈사람 양옆)
        for (double sx : new double[]{-1, 1}) {
            double cx = sx * 0.62, cz = -B_OUT + 0.11;
            for (int k = 0; k < 3; k++) {
                double a = Math.toRadians(-60 + k * 60);
                double lx = cx + Math.sin(a) * 0.05 * sx, lz = cz + Math.cos(a) * 0.015;
                p(l, lx - 0.035, RAIL_TOP, lz - 0.014, lx + 0.035, RAIL_TOP + 0.008, lz + 0.014, "jjan_white", BlackjackTable.HOLLY);
            }
            p(l, cx - 0.012, RAIL_TOP + 0.006, cz - 0.004, cx + 0.004, RAIL_TOP + 0.02, cz + 0.012, "jjan_white", BlackjackTable.BERRY);
            p(l, cx + 0.004, RAIL_TOP + 0.006, cz - 0.008, cx + 0.02, RAIL_TOP + 0.02, cz + 0.008, "jjan_white", BlackjackTable.BERRY);
        }

        // 딜러 쪽 비스듬한 난간 위에 쌓인 눈 (다른 카지노 블록과 같은 겨울 표시)
        for (double sx : new double[]{-1, 1}) {
            double a = Math.toRadians(118), ma = (A_IN + A_OUT) / 2, mb = (B_IN + B_OUT) / 2;
            double cx = sx * ma * Math.sin(a), cz = mb * Math.cos(a);
            CasinoStyle.snow(l, cx - 0.08, RAIL_TOP - 0.004, cz - 0.06, cx + 0.08, cz + 0.06, 0.026);
        }

        BlackjackTable.snowmanBody(l, SNOW_X, SNOW_Z);
        return l;
    }
}
