package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 파클 테이블의 모양 (서버·클라이언트·에셋 생성기 공용). 좌표는 테이블 로컬 블록 단위로, 원점은 기준(마스터) 칸의 바닥 중심,
 * 정면(놓은 사람 쪽)이 +Z, 보는 사람 오른쪽이 +X 다.
 *
 * 둥근 테이블: 가운데 금 테를 두른 주사위 판(TRAY)에 주사위가 굴러 멈추고, 둘레에 자리 넷과 눈사람(SNOW, 뒤쪽)이 같은 간격으로 앉는다.
 * 자리마다 안쪽에 골라 둔 주사위 줄, 그 바깥에 버튼, 오른쪽에 주사위 컵, 왼쪽에 판돈이 놓인다. 눈사람 왼쪽 뒤에 점수판(누르면 목표 점수),
 * 눈사람 앞 난간 안쪽에 칩 받침(칩 교환소)이 있다. 바닥 3 × 3 칸에 눈사람과 점수판 칸이 뒤로 한 줄 더.
 *
 * 자리마다 쓰는 좌표계 (블랙잭·포커와 같다): 자리 중심에서 플레이어 쪽(바깥)이 out, 플레이어가 볼 때 오른쪽이 along.
 */
public final class FarkleTable {
    private FarkleTable() {}

    public static final double PX = 1.0 / 32.0;
    public static final double TOP = BlackjackTable.TOP, RAIL_TOP = BlackjackTable.RAIL_TOP, APRON_Y = BlackjackTable.APRON_Y;
    /** 펠트(안쪽)·난간 바깥 반지름. */
    public static final double R_IN = 1.26, R_OUT = 1.46;
    /** 주사위 판: 안쪽 반지름, 금 테 바깥 반지름과 높이. */
    public static final double TRAY_R = 0.73, TRAY_OUT = 0.765, TRAY_H = 0.016;

    /** 펠트 그림: 1px = 1/64 블록, 원을 덮는 사각형 (밖은 투명). */
    public static final int FELT_PPB = 64;
    public static final int FELT_PX = (int) Math.ceil(R_IN * 2 * FELT_PPB) + 4;
    public static final double F0 = -FELT_PX / 2.0 / FELT_PPB, F1 = -F0;

    // ------------------------------------------------------------------ 자리

    /** 플레이어 자리 수와, 자리 번호로 친 눈사람. 차례는 0, 1, 2, 3, 눈사람 순서 (위에서 볼 때 시계 방향). */
    public static final int SEATS = 4, SNOW = 4, ALL = 5;
    private static final double[] DEG = {108, 36, -36, -108, 180};
    /** 골라 둔 주사위 줄의 가운데가 놓이는 반지름. */
    public static final double SEAT_R = 0.92;
    /** 버튼: 크기, 간격, 자리 중심에서 바깥으로. */
    public static final double BTN_W = 0.235, BTN_D = 0.1, BTN_STEP = 0.25, BTN_OUT = 0.185;
    /** 주사위 컵 (along, out) 과 크기, 판돈 칩 (along, out). */
    public static final double CUP_ALONG = 0.45, CUP_OUT = 0.03, CUP_R = 0.068, CUP_H = 0.15, STAKE_ALONG = -0.46, STAKE_OUT = 0.03;

    private static final double[][] OUT = new double[ALL][];

    static {
        for (int i = 0; i < ALL; i++) {
            double a = Math.toRadians(DEG[i]);
            OUT[i] = new double[]{Math.sin(a), Math.cos(a)};
        }
    }

    public static double[] seat(int i) {
        return seatPoint(i, 0, 0);
    }

    /** 자리 i 를 마주 보는 회전 (Y 축, 라디안): 로컬 +Z 가 바깥, +X 가 오른쪽이 된다. */
    public static double yaw(int i) {
        return Math.toRadians(DEG[i]);
    }

    /** 자리 좌표계의 점 → 테이블 로컬 {x, z}. */
    public static double[] seatPoint(int i, double along, double out) {
        double[] o = OUT[i];
        double r = SEAT_R + out;
        return new double[]{along * o[1] + r * o[0], -along * o[0] + r * o[1]};
    }

    /** 테이블 로컬 (x, z) → 자리 i 좌표계 {along, out}. */
    public static double[] toSeat(int i, double x, double z) {
        double[] o = OUT[i];
        return new double[]{x * o[1] - z * o[0], x * o[0] + z * o[1] - SEAT_R};
    }

    public static double[] cup(int seat) {
        return seatPoint(seat, CUP_ALONG, CUP_OUT);
    }

    public static double[] stake(int seat) {
        return seatPoint(seat, STAKE_ALONG, STAKE_OUT);
    }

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
        return i < 0 || i >= n ? -1 : i;
    }

    /** (x, z) 가 어느 플레이어 자리 앞(주사위 줄부터 난간 바깥 옆면까지)인지 (아니면 -1). */
    public static int seatAt(double x, double y, double z) {
        if (y < TOP - 0.16 || y > RAIL_TOP + 0.04) return -1;
        double r = Math.hypot(x, z);
        if (r < TRAY_OUT + 0.02 || r > R_OUT + 0.03) return -1;
        for (int i = 0; i < SEATS; i++) if (x * OUT[i][0] + z * OUT[i][1] > r * Math.cos(Math.toRadians(36))) return i;
        return -1;
    }

    /** 눈에서 hit 을 지나는 시선이 자리 seat 의 컵을 지나는지 (컵은 충돌 상자가 없어서 hit 은 컵 뒤의 펠트나 난간이다). */
    public static boolean cupHit(int seat, double[] eye, double[] hit) {
        double dx = hit[0] - eye[0], dy = hit[1] - eye[1], dz = hit[2] - eye[2], len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double[] c = cup(seat);
        for (double d = 0; d < 1.2 && d < len; d += 0.015) {
            double t = 1 - d / len, y = eye[1] + dy * t;
            if (y >= TOP - 0.01 && y <= TOP + CUP_H + 0.01 && Math.hypot(eye[0] + dx * t - c[0], eye[2] + dz * t - c[1]) < CUP_R + 0.015) return true;
        }
        return false;
    }

    public static boolean onTray(double x, double y, double z) {
        return Math.hypot(x, z) < TRAY_OUT && Math.abs(y - TOP) < 0.05;
    }

    // ------------------------------------------------------------------ 주사위

    /** 주사위 한 변, 골라 둔 줄의 간격. */
    public static final double DIE = 0.105, KEPT_STEP = 0.122;

    /** 골라 둔 k 번째 주사위의 중심 {x, z}. */
    public static double[] keptPos(int seat, int k) {
        return seatPoint(seat, (k - (FarkleRules.DICE - 1) / 2.0) * KEPT_STEP, 0);
    }

    /** 주사위 n 개가 판에서 멈추는 자리 {x, z, 도는 각} (씨앗이 같으면 늘 같다: 서버의 누름 판정과 클라이언트 그림이 함께 쓴다). */
    public static double[][] spots(long seed, int n) {
        Random rng = new Random(seed);
        double[][] out = new double[n][];
        double max = 0.54, gap = DIE * 1.95;
        for (int i = 0; i < n; i++) {
            for (int tries = 0; ; tries++) {
                double r = Math.sqrt(rng.nextDouble()) * max, a = rng.nextDouble() * Math.PI * 2;
                double x = r * Math.sin(a), z = r * Math.cos(a);
                boolean ok = true;
                for (int j = 0; j < i && ok; j++) ok = Math.hypot(out[j][0] - x, out[j][1] - z) >= gap;
                if (ok || tries > 300) {
                    out[i] = new double[]{x, z, (rng.nextDouble() - 0.5) * 1.5};
                    break;
                }
            }
        }
        return out;
    }

    /** 눈에서 hit 을 지나는 시선이 (x, z) 에 놓인 주사위 가운데에서 얼마나 비켜 가는지 (블록). */
    public static double miss(double[] eye, double[] hit, double x, double z) {
        double dx = hit[0] - eye[0], dy = hit[1] - eye[1], dz = hit[2] - eye[2], len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-6) return 1e9;
        double cx = x - eye[0], cy = TOP + DIE / 2 - eye[1], cz = z - eye[2];
        double t = (cx * dx + cy * dy + cz * dz) / (len * len);
        if (t < 0 || t * len > len + 0.4) return 1e9;
        return Math.sqrt(sq(cx - t * dx) + sq(cy - t * dy) + sq(cz - t * dz));
    }

    private static double sq(double v) {
        return v * v;
    }

    // ------------------------------------------------------------------ 눈사람·점수판·칩 받침

    public static final double SNOW_X = 0, SNOW_Z = -1.80;
    public static final double HEAD_Y = BlackjackTable.HEAD_Y, NECK_Y = BlackjackTable.NECK_Y, SHOULDER_X = BlackjackTable.SHOULDER_X,
            SHOULDER_Y = BlackjackTable.SHOULDER_Y, HAT_TOP = BlackjackTable.HAT_TOP;

    public static boolean onSnowman(double x, double y, double z) {
        double dx = x - SNOW_X, dz = z - SNOW_Z;
        return y > TOP - 0.2 && dx * dx + dz * dz < 0.42 * 0.42;
    }

    /** 점수판 (눈사람 왼쪽 뒤에 선 이젤): 판의 좌우·높이, 앞면 z. */
    public static final double SIGN_X0 = -1.46, SIGN_X1 = -0.62, SIGN_Y0 = 0.98, SIGN_Y1 = 1.86, SIGN_Z = -1.6, SIGN_T = 0.04;

    public static boolean onSign(double x, double y, double z) {
        return x >= SIGN_X0 - 0.03 && x <= SIGN_X1 + 0.03 && y >= SIGN_Y0 - 0.05 && y <= SIGN_Y1 + 0.05 && z >= SIGN_Z - SIGN_T - 0.04 && z <= SIGN_Z + 0.06;
    }

    /** 칩 받침 (눈사람 앞 난간 안쪽, 누르면 칩 교환소). */
    public static final double RACK_X0 = -0.26, RACK_X1 = 0.26, RACK_Z0 = -1.215, RACK_Z1 = -1.065, RACK_H = 0.04;

    public static boolean onRack(double x, double y, double z) {
        return x >= RACK_X0 - 0.02 && x <= RACK_X1 + 0.02 && z >= RACK_Z0 - 0.04 && z <= RACK_Z1 + 0.03 && y >= TOP - 0.03 && y <= TOP + RACK_H + 0.03;
    }

    // ------------------------------------------------------------------ 충돌 상자·칸

    public static final List<double[]> SOLID = new ArrayList<>();
    /** 다리 중심 {x, z} — 설치할 때 이 아래가 단단해야 한다 (눈사람·점수판 자리도). */
    public static final double[][] LEGS = {{-0.78, -0.78}, {0.78, -0.78}, {-0.78, 0.78}, {0.78, 0.78}, {SNOW_X, SNOW_Z}, {(SIGN_X0 + SIGN_X1) / 2, SIGN_Z}};
    public static final double LEG = 0.085;

    private static List<double[]> disc(double r, double inner, double step) {
        return PokerTable.eRows(r, r, inner, inner, step);
    }

    static {
        double s = 1.0 / 16;
        for (double[] r : disc(R_OUT, 0, s)) SOLID.add(new double[]{r[0], APRON_Y, r[1], r[2], TOP, r[3]});
        for (double[] r : disc(R_OUT, R_IN + 0.02, s)) SOLID.add(new double[]{r[0], TOP, r[1], r[2], RAIL_TOP, r[3]});
        for (int k = 0; k < 4; k++) {
            double[] l = LEGS[k];
            SOLID.add(new double[]{l[0] - LEG, 0, l[1] - LEG, l[0] + LEG, APRON_Y, l[1] + LEG});
        }
        SOLID.add(new double[]{SNOW_X - 0.34, 0, SNOW_Z - 0.34, SNOW_X + 0.34, HAT_TOP, SNOW_Z + 0.32});
        SOLID.add(new double[]{SIGN_X0, 0, SIGN_Z - SIGN_T - 0.06, SIGN_X1, SIGN_Y1, SIGN_Z});
        SOLID.add(new double[]{RACK_X0, TOP, RACK_Z0, RACK_X1, TOP + RACK_H, RACK_Z1});
    }

    public static final int MIN_X = -1, MAX_X = 1, MIN_Z = -2, MAX_Z = 1, MAX_Y = 1;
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

    // 겨울 카지노 공통 팔레트 (CasinoStyle): 호두나무·버건디 가죽·금, 펠트는 깊은 남보라
    public static final int WALNUT = CasinoStyle.WALNUT, WALNUT_DARK = CasinoStyle.WALNUT_DARK, WALNUT_EDGE = CasinoStyle.WALNUT_EDGE;
    public static final int LEATHER = CasinoStyle.LEATHER, LEATHER_HI = CasinoStyle.LEATHER_HI, LEATHER_DARK = CasinoStyle.LEATHER_DARK;
    public static final int GOLD = CasinoStyle.GOLD, GOLD_DARK = CasinoStyle.GOLD_DARK, FELT = CasinoStyle.FELT_FARKLE;

    public static final List<RouletteTable.Part> PARTS = buildParts();
    public static final List<RouletteTable.Part> HEAD = BlackjackTable.snowmanHead(SNOW_X, SNOW_Z);
    /** 주사위 컵 (바닥 가운데가 원점, 입이 +Y): 가죽 통, 금 테 둘, 어두운 속. */
    public static final List<RouletteTable.Part> CUP = buildCup();

    private static void p(List<RouletteTable.Part> l, double xa, double ya, double za, double xb, double yb, double zb, String tex, int color) {
        BlackjackTable.p(l, xa, ya, za, xb, yb, zb, tex, color);
    }

    /** 세로 팔각 기둥 (상자 셋). */
    private static void oct(List<RouletteTable.Part> l, double r, double y0, double y1, String tex, int color) {
        p(l, -r, y0, -r * 0.42, r, y1, r * 0.42, tex, color);
        p(l, -r * 0.42, y0, -r, r * 0.42, y1, r, tex, color);
        p(l, -r * 0.74, y0, -r * 0.74, r * 0.74, y1, r * 0.74, tex, color);
    }

    private static List<RouletteTable.Part> buildCup() {
        List<RouletteTable.Part> l = new ArrayList<>();
        oct(l, CUP_R * 0.9, 0, 0.012, "jjan_fabric", LEATHER_DARK);
        oct(l, CUP_R * 0.94, 0.012, 0.03, "jjan_metal", GOLD_DARK);
        oct(l, CUP_R * 0.96, 0.03, CUP_H - 0.02, "jjan_fabric", LEATHER);
        oct(l, CUP_R * 1.04, CUP_H - 0.02, CUP_H, "jjan_metal", GOLD);
        oct(l, CUP_R * 0.84, CUP_H, CUP_H + 0.0015, "jjan_white", 0xFF1C0D0F);
        return l;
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
        for (double[] r : disc(R_OUT - 0.07, 0, px)) p(l, r[0], APRON_Y, r[1], r[2], TOP - 0.075, r[3], "jjan_plank", WALNUT_DARK);
        for (double[] r : disc(R_OUT - 0.02, R_OUT - 0.075, px)) p(l, r[0], TOP - 0.075, r[1], r[2], TOP - 0.058, r[3], "jjan_metal", GOLD_DARK);
        for (double[] r : disc(R_OUT - 0.02, 0, px * 2)) p(l, r[0], TOP - 0.058, r[1], r[2], TOP - 0.004, r[3], "jjan_plank", WALNUT);
        // 쿠션 난간: 안쪽 턱은 밝게, 가운데가 가장 높고, 바깥은 조금 낮게
        double span = R_OUT - R_IN;
        double[][] bands = {{0, 0.2, RAIL_TOP - 0.022}, {0.2, 0.82, RAIL_TOP}, {0.82, 1, RAIL_TOP - 0.018}};
        int[] colors = {LEATHER_HI, LEATHER, LEATHER_DARK};
        for (int b = 0; b < 3; b++) {
            for (double[] r : disc(R_IN + span * bands[b][1], R_IN + span * bands[b][0], px))
                p(l, r[0], TOP - 0.03, r[1], r[2], bands[b][2], r[3], "jjan_fabric", colors[b]);
        }
        for (double[] r : disc(R_OUT + 0.004, R_OUT - 0.012, px)) p(l, r[0], TOP - 0.045, r[1], r[2], TOP - 0.03, r[3], "jjan_metal", GOLD);
        // 주사위 판을 두른 낮은 금 테
        for (double[] r : disc(TRAY_OUT, TRAY_R, px / 2)) p(l, r[0], TOP - 0.004, r[1], r[2], TOP + TRAY_H, r[3], "jjan_metal", GOLD_DARK);

        // 칩 받침: 나무 틀 안에 칩 줄 여섯
        p(l, RACK_X0, TOP - 0.004, RACK_Z0, RACK_X1, TOP + 0.012, RACK_Z1, "jjan_plank", WALNUT_DARK);
        p(l, RACK_X0, TOP + 0.012, RACK_Z0, RACK_X1, TOP + RACK_H, RACK_Z0 + 0.012, "jjan_plank", WALNUT_EDGE);
        p(l, RACK_X0, TOP + 0.012, RACK_Z1 - 0.012, RACK_X1, TOP + RACK_H, RACK_Z1, "jjan_plank", WALNUT_EDGE);
        p(l, RACK_X0, TOP + 0.012, RACK_Z0 + 0.012, RACK_X0 + 0.012, TOP + RACK_H, RACK_Z1 - 0.012, "jjan_plank", WALNUT_EDGE);
        p(l, RACK_X1 - 0.012, TOP + 0.012, RACK_Z0 + 0.012, RACK_X1, TOP + RACK_H, RACK_Z1 - 0.012, "jjan_plank", WALNUT_EDGE);
        int[] rolls = {4, 3, 2, 2, 1, 0};
        double w = (RACK_X1 - RACK_X0 - 0.024) / rolls.length;
        for (int k = 0; k < rolls.length; k++) {
            double x0 = RACK_X0 + 0.012 + k * w + 0.006, x1 = x0 + w - 0.012;
            int t = rolls[k];
            p(l, x0, TOP + 0.012, RACK_Z0 + 0.018, x1, TOP + 0.034, RACK_Z1 - 0.018, "jjan_white", 0xFF000000 | CasinoChips.BODY[t]);
            for (double z = RACK_Z0 + 0.03; z < RACK_Z1 - 0.03; z += 0.024)
                p(l, x0 - 0.0005, TOP + 0.02, z, x1 + 0.0005, TOP + 0.0345, z + 0.006, "jjan_white", 0xFF000000 | CasinoChips.SPOT[t]);
        }

        // 점수판: 호두나무 이젤 두 다리, 금 테 두른 검은 판 (글은 렌더러가 쓴다)
        double sx0 = SIGN_X0, sx1 = SIGN_X1, sz = SIGN_Z;
        for (double lx : new double[]{sx0 + 0.07, sx1 - 0.07}) {
            p(l, lx - 0.022, 0.04, sz - SIGN_T - 0.05, lx + 0.022, SIGN_Y0 + 0.02, sz - SIGN_T - 0.006, "jjan_plank", WALNUT);
            p(l, lx - 0.03, 0, sz - SIGN_T - 0.06, lx + 0.03, 0.04, sz - SIGN_T + 0.004, "jjan_wood", WALNUT_DARK);
        }
        p(l, sx0 + 0.04, SIGN_Y0 - 0.03, sz - SIGN_T - 0.01, sx1 - 0.04, SIGN_Y0 + 0.002, sz - 0.004, "jjan_plank", WALNUT_EDGE);
        p(l, sx0, SIGN_Y0, sz - SIGN_T, sx1, SIGN_Y1, sz - 0.008, "jjan_metal", GOLD);
        p(l, sx0 + 0.016, SIGN_Y0 + 0.016, sz - 0.009, sx1 - 0.016, SIGN_Y1 - 0.016, sz, "jjan_white", CasinoStyle.SCREEN);
        CasinoStyle.holly(l, sx1 - 0.1, SIGN_Y1, sz - 0.02, 1);
        CasinoStyle.snow(l, sx0 + 0.02, SIGN_Y1, sz - 0.038, sx0 + 0.4, sz - 0.01, 0.018);

        // 눈사람 양옆 난간 위: 호랑가시와 쌓인 눈 (다른 카지노 블록과 같은 겨울 표시)
        double mid = (R_IN + R_OUT) / 2;
        for (double sx : new double[]{-1, 1}) {
            double a = Math.toRadians(152);
            CasinoStyle.holly(l, sx * mid * Math.sin(a), RAIL_TOP, mid * Math.cos(a), sx);
            double b = Math.toRadians(138);
            double cx = sx * mid * Math.sin(b), cz = mid * Math.cos(b);
            CasinoStyle.snow(l, cx - 0.07, RAIL_TOP - 0.004, cz - 0.06, cx + 0.07, cz + 0.06, 0.026);
        }
        BlackjackTable.snowmanBody(l, SNOW_X, SNOW_Z);
        return l;
    }
}
