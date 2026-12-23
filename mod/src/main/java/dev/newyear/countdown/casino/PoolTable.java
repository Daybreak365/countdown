package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.List;

/**
 * 당구대의 모양과 치는 사람이 설 자리 (서버·클라이언트·에셋 생성기 공용). 3×2 칸이고, 경기면 가운데가 로컬 (0, TOP, CZ).
 * 경기면 좌표(PoolSim)의 x 는 로컬 x, z 는 로컬 z - CZ 다.
 */
public final class PoolTable {
    private PoolTable() {}

    public static final double CZ = -0.5, TOP = 0.72, RAIL_TOP = 0.768, APRON = 0.50;
    /** 바깥 반길이·반폭과 모서리, 쿠션의 두께, 구멍의 반지름. */
    public static final double OX = 1.45, OZ = 0.83, ROUND = 0.10, CUSHION = 0.05, HOLE = 0.080;
    private static final double STEP = 1.0 / 64;

    // ------------------------------------------------------------------ 난간 위의 단추 (긴 쪽 둘에 똑같이)

    public static final int NONE = 0, MINUS = 1, PLUS = 2, JOIN = 3, START = 4, TRAY = 5, RULES = 6;
    /** 단추마다 {가운데 x, 폭}: 긴 난간 앞에 선 사람의 왼쪽이 -x. */
    public static final double[][] BUTTON = {null, {-0.80, 0.11}, {-0.39, 0.11}, {0.36, 0.31}, {0.70, 0.31}, {1.03, 0.18}, {-1.03, 0.18}};
    public static final double STAKE_X = -0.595, BTN_Z = 0.755, BTN_D = 0.105;

    public static int zone(double x, double y, double z) {
        double dz = z - CZ, side = dz < 0 ? -1 : 1;
        if (y < RAIL_TOP - 0.03 || Math.abs(dz * side - BTN_Z) > BTN_D / 2 + 0.03) return NONE;
        for (int b = 1; b < BUTTON.length; b++) if (Math.abs(x * side - BUTTON[b][0]) < BUTTON[b][1] / 2 + 0.012) return b;
        return NONE;
    }

    // ------------------------------------------------------------------ 치는 사람

    /** 당구대 둘레에서 몸이 떨어져 있어야 하는 거리, 큐볼에서 발까지의 알맞은 거리, 어깨가 큐 위에 오게 몸이 왼쪽으로 비켜 서는 거리. */
    public static final double CLEAR = 0.34, STANCE = 1.12, ASIDE = 0.08;

    /** 큐볼 (cx, cz) 를 방향 (dx, dz) 로 칠 때 발의 자리 {x, z} (경기면 좌표). */
    public static double[] stand(double cx, double cz, double dx, double dz) {
        double x = cx + dz * ASIDE, z = cz - dx * ASIDE;   // 치는 쪽을 볼 때 왼쪽
        double tx = dx == 0 ? 99 : ((dx > 0 ? -1 : 1) * (OX + CLEAR) - x) / -dx, tz = dz == 0 ? 99 : ((dz > 0 ? -1 : 1) * (OZ + CLEAR) - z) / -dz;
        double t = Math.max(STANCE, Math.min(tx, tz));
        return new double[]{x - dx * t, z - dz * t};
    }

    private static boolean blocked(double x0, double z0, double x1, double z1) {
        double hx = OX + CLEAR - 0.03, hz = OZ + CLEAR - 0.03, t0 = 0, t1 = 1;
        double[] o = {x0, z0}, d = {x1 - x0, z1 - z0}, h = {hx, hz};
        for (int a = 0; a < 2; a++) {
            if (Math.abs(d[a]) < 1e-9) {
                if (Math.abs(o[a]) >= h[a]) return false;
                continue;
            }
            double p = (-h[a] - o[a]) / d[a], q = (h[a] - o[a]) / d[a];
            t0 = Math.max(t0, Math.min(p, q));
            t1 = Math.min(t1, Math.max(p, q));
        }
        return t1 - t0 > 1e-6;
    }

    /** 당구대를 돌아서 from 에서 to 로 한 걸음(step) 간 자리. */
    public static double[] walk(double[] from, double[] to, double step) {
        double[] next = to;
        if (blocked(from[0], from[1], to[0], to[1])) {
            double hx = OX + CLEAR, hz = OZ + CLEAR, best = 1e9;
            double[][] c = {{-hx, -hz}, {hx, -hz}, {hx, hz}, {-hx, hz}};
            for (int i = 0; i < 4; i++) {
                double first = Math.hypot(c[i][0] - from[0], c[i][1] - from[1]);
                if (first < 1e-3 || blocked(from[0], from[1], c[i][0], c[i][1])) continue;
                for (int turn = -1; turn <= 1; turn += 2) {
                    double len = first;
                    int k = i;
                    for (int n = 0; n < 3 && blocked(c[k][0], c[k][1], to[0], to[1]); n++) {
                        int j = Math.floorMod(k + turn, 4);
                        len += Math.hypot(c[j][0] - c[k][0], c[j][1] - c[k][1]);
                        k = j;
                    }
                    len += Math.hypot(to[0] - c[k][0], to[1] - c[k][1]);
                    if (len < best) {
                        best = len;
                        next = c[i];
                    }
                }
            }
        }
        double dx = next[0] - from[0], dz = next[1] - from[1], l = Math.hypot(dx, dz);
        if (l <= step) {
            if (next == to || l < 1e-6) return to.clone();
            return walk(next.clone(), to, step - l);
        }
        return new double[]{from[0] + dx / l * step, from[1] + dz / l * step};
    }

    // ------------------------------------------------------------------ 모양

    /** 카메라와 몸이 부딪치는 단단한 부분. */
    public static final TableShape SHAPE = new TableShape(List.of(new double[]{-OX, APRON, CZ - OZ, OX, RAIL_TOP, CZ + OZ},
            new double[]{-1.30, 0, CZ - 0.68, -1.06, APRON, CZ - 0.44}, new double[]{1.06, 0, CZ - 0.68, 1.30, APRON, CZ - 0.44},
            new double[]{-1.30, 0, CZ + 0.44, -1.06, APRON, CZ + 0.68}, new double[]{1.06, 0, CZ + 0.44, 1.30, APRON, CZ + 0.68}), new double[][]{{-1, -1}, {1, -1}, {-1, 0}, {1, 0}});
    public static final List<RouletteTable.Part> PARTS = parts();

    private interface In {
        boolean at(double x, double z);
    }

    private static boolean outer(double x, double z, double grow) {
        double ax = Math.abs(x) - (OX + grow - ROUND), az = Math.abs(z) - (OZ + grow - ROUND);
        return ax <= 0 && az <= ROUND || az <= 0 && ax <= ROUND || ax * ax + az * az <= ROUND * ROUND;
    }

    private static double hole(double x, double z) {
        double d = 9;
        for (double[] p : PoolSim.POCKETS) d = Math.min(d, Math.hypot(x - p[0], z - p[1]));
        return d;
    }

    /** in 이 참인 곳을 z 방향 줄로 채운다. 같은 모양이 이어지는 줄은 하나로 잇는다. */
    private static void fill(List<RouletteTable.Part> l, In in, double y0, double y1, String tex, int color) {
        int nx = (int) Math.ceil((OX + 0.05) / STEP), nz = (int) Math.ceil((OZ + 0.05) / STEP);
        List<int[]> open = List.of();
        int from = 0;
        for (int j = -nz; j <= nz; j++) {
            List<int[]> runs = new ArrayList<>();
            for (int i = -nx; j < nz && i < nx; i++) {
                if (!in.at((i + 0.5) * STEP, (j + 0.5) * STEP)) continue;
                int a = i;
                while (i < nx && in.at((i + 0.5) * STEP, (j + 0.5) * STEP)) i++;
                runs.add(new int[]{a, i});
            }
            boolean same = runs.size() == open.size();
            for (int k = 0; same && k < runs.size(); k++) same = runs.get(k)[0] == open.get(k)[0] && runs.get(k)[1] == open.get(k)[1];
            if (same) continue;
            for (int[] r : open) CasinoStyle.p(l, r[0] * STEP, y0, CZ + from * STEP, r[1] * STEP, y1, CZ + j * STEP, tex, color);
            open = runs;
            from = j;
        }
    }

    private static List<RouletteTable.Part> parts() {
        List<RouletteTable.Part> l = new ArrayList<>();
        // 네 다리: 받침, 기둥, 금 띠
        for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2) {
            double x = sx * 1.18, z = CZ + sz * 0.56;
            CasinoStyle.p(l, x - 0.14, 0, z - 0.14, x + 0.14, 0.06, z + 0.14, "jjan_wood", CasinoStyle.WALNUT_DARK);
            CasinoStyle.p(l, x - 0.10, 0.06, z - 0.10, x + 0.10, APRON, z + 0.10, "jjan_plank", CasinoStyle.WALNUT);
            CasinoStyle.p(l, x - 0.107, 0.36, z - 0.107, x + 0.107, 0.39, z + 0.107, "jjan_metal", CasinoStyle.GOLD);
        }
        fill(l, (x, z) -> outer(x, z, -0.04), APRON, TOP - 0.10, "jjan_plank", CasinoStyle.WALNUT);
        fill(l, (x, z) -> outer(x, z, -0.04) && !outer(x, z, -0.10), TOP - 0.10, RAIL_TOP - 0.05, "jjan_plank", CasinoStyle.WALNUT);
        fill(l, (x, z) -> outer(x, z, -0.028) && !outer(x, z, -0.08), APRON - 0.002, APRON + 0.028, "jjan_metal", CasinoStyle.GOLD_DARK);
        // 구멍 속의 어둠과 천
        CasinoStyle.p(l, -OX + 0.11, TOP - 0.0995, CZ - OZ + 0.11, OX - 0.11, TOP - 0.095, CZ + OZ - 0.11, "jjan_white", 0xFF06080B);
        fill(l, (x, z) -> Math.abs(x) < PoolSim.HX + CUSHION && Math.abs(z) < PoolSim.HZ + CUSHION && hole(x, z) > HOLE - 0.004, TOP - 0.02, TOP, "jjan_fabric", CasinoStyle.FELT_POOL);
        // 난간: 나무와 금빛 구멍 테
        In wood = (x, z) -> outer(x, z, 0) && (Math.abs(x) >= PoolSim.HX + CUSHION || Math.abs(z) >= PoolSim.HZ + CUSHION) && hole(x, z) > HOLE + 0.014;
        fill(l, wood, RAIL_TOP - 0.055, RAIL_TOP, "jjan_plank", CasinoStyle.WALNUT_EDGE);
        fill(l, (x, z) -> outer(x, z, 0.004) && !outer(x, z, -0.012), RAIL_TOP - 0.045, RAIL_TOP - 0.028, "jjan_metal", CasinoStyle.GOLD);
        In rim = (x, z) -> hole(x, z) <= HOLE + 0.014 && hole(x, z) > HOLE && (Math.abs(x) >= PoolSim.HX + 0.018 || Math.abs(z) >= PoolSim.HZ + 0.018);
        fill(l, rim, TOP - 0.06, RAIL_TOP - 0.010, "jjan_fabric", CasinoStyle.LEATHER_DARK);
        fill(l, rim, RAIL_TOP - 0.010, RAIL_TOP + 0.004, "jjan_metal", CasinoStyle.GOLD);
        cushions(l);
        sights(l);
        return List.copyOf(l);
    }

    /** 쿠션 여섯: 코끝에서 바깥으로 갈수록 구멍 쪽으로 넓어진다 (PoolSim.RAILS 의 턱 그대로). */
    private static void cushions(List<RouletteTable.Part> l) {
        int n = 5;
        double c = PoolSim.CORNER, y0 = TOP, y1 = RAIL_TOP - 0.004;
        for (int k = 0; k < n; k++) {
            double a = CUSHION * k / n, b = CUSHION * (k + 1) / n, m = (a + b) / 2, corner = m * 0.062 / 0.085, side = m * 0.018 / 0.09;
            int color = k == 0 ? 0xFF3C81AE : CasinoStyle.FELT_POOL;
            double low = k == 0 ? y0 + 0.016 : y0;   // 코끝 아래는 조금 패어 있다
            for (int s = -1; s <= 1; s += 2) {
                for (int t = -1; t <= 1; t += 2)
                    CasinoStyle.p(l, t * (PoolSim.SIDE - side), low, CZ + s * (PoolSim.HZ + a), t * (PoolSim.HX - c + corner), y1, CZ + s * (PoolSim.HZ + b), "jjan_fabric", color);
                CasinoStyle.p(l, s * (PoolSim.HX + a), low, CZ - (PoolSim.HZ - c + corner), s * (PoolSim.HX + b), y1, CZ + PoolSim.HZ - c + corner, "jjan_fabric", color);
            }
        }
    }

    /** 난간에 박힌 겨냥 점 (다이아몬드): 긴 쪽 여섯, 짧은 쪽 셋. 천의 머리 줄과 발 자리. */
    private static void sights(List<RouletteTable.Part> l) {
        double e = 0.0012;
        for (int s = -1; s <= 1; s += 2) {
            for (int i = -3; i <= 3; i++) if (i != 0) dot(l, i * PoolSim.HX / 4, RAIL_TOP, CZ + s * (PoolSim.HZ + 0.072), 0.009, e, CasinoStyle.SNOW);
            for (int i = -1; i <= 1; i++) dot(l, s * (PoolSim.HX + 0.075), RAIL_TOP, CZ + i * PoolSim.HZ / 2, 0.009, e, CasinoStyle.SNOW);
        }
        CasinoStyle.p(l, PoolSim.HEAD - 0.0015, TOP, CZ - PoolSim.HZ, PoolSim.HEAD + 0.0015, TOP + 0.0006, CZ + PoolSim.HZ, "jjan_white", 0xFF7FB4D6);
        dot(l, PoolSim.FOOT, TOP, CZ, 0.008, 0.0008, 0xFFDDEBF5);
    }

    private static void dot(List<RouletteTable.Part> l, double x, double y, double z, double r, double h, int color) {
        CasinoStyle.p(l, x - r, y, z - r * 0.5, x + r, y + h, z + r * 0.5, "jjan_white", color);
        CasinoStyle.p(l, x - r * 0.5, y, z - r, x + r * 0.5, y + h, z + r, "jjan_white", color);
    }
}
