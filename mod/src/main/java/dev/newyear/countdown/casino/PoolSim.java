package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 포켓볼 공의 움직임 (서버·클라이언트 공용). 한 번 칠 때의 공 자리와 큐의 방향·세기·당점이 같으면 어디서 계산해도 똑같이 굴러간다
 * (더하기·곱하기·나누기·제곱근만 쓴다). 서버는 결과로 판정하고, 클라이언트는 같은 계산으로 그린다.
 *
 * 좌표: 경기면 가운데가 원점, x 가 긴 쪽, z 가 짧은 쪽, y 가 위. 단위는 블록과 초 (실제 9피트 당구대와 거의 같은 크기).
 * 공은 미끄러지다가 구르고(당점에 따라 밀어치기·끌어치기), 쿠션에서는 옆회전만큼 꺾인다. 공끼리는 옆으로 끌리는 힘을 빼서 조준선대로 간다.
 */
public final class PoolSim {
    private PoolSim() {}

    public static final int BALLS = 16, CUE = 0, EIGHT = 8;
    /** 경기면의 반길이·반폭 (쿠션 코끝까지), 공의 반지름. */
    public static final double HX = 1.25, HZ = 0.625, R = 0.031;
    /** 큐가 맞힐 수 있는 가장 먼 당점 (반지름에 대한 비율). */
    public static final double TIP = 0.5;
    /** 큐볼을 놓는 줄, 공을 모으는 자리. */
    public static final double HEAD = -HX / 2, FOOT = HX / 2;
    public static final int RATE = 960, EVERY = 12, PER_TICK = RATE / 20 / EVERY;
    private static final double DT = 1.0 / RATE, G = 9.8, SLIDE = 0.16, ROLL = 0.013, SPIN = 0.03, STOP = 0.004;
    private static final double E_BALL = 0.96, E_RAIL = 0.80, MU_RAIL = 0.16;
    private static final int MAX_STEPS = 25 * RATE;

    /** 구석 구멍의 입 (쿠션이 끝나는 자리에서 구석까지), 가운데 구멍 입의 반폭. */
    public static final double CORNER = 0.105, SIDE = 0.082;
    /** 구멍 {x, z, 공이 떨어지는 반지름}: 왼쪽 위, 가운데 위, 오른쪽 위, 왼쪽 아래, 가운데 아래, 오른쪽 아래. */
    public static final double[][] POCKETS = new double[6][];
    /** 공이 닿는 쿠션: 코끝 여섯 줄과 구멍 양옆의 비스듬한 턱 {x0, z0, x1, z1}. */
    public static final double[][] RAILS;

    static {
        for (int k = 0; k < 6; k++) {
            int sx = k % 3 - 1, sz = k < 3 ? -1 : 1;
            POCKETS[k] = sx == 0 ? new double[]{0, sz * (HZ + 0.062), 0.066} : new double[]{sx * (HX + 0.030), sz * (HZ + 0.030), 0.074};
        }
        List<double[]> l = new ArrayList<>();
        for (int s = -1; s <= 1; s += 2) {
            for (int t = -1; t <= 1; t += 2) {
                l.add(new double[]{t * SIDE, s * HZ, t * (HX - CORNER), s * HZ});
                l.add(new double[]{t * SIDE, s * HZ, t * (SIDE - 0.018), s * (HZ + 0.09)});
                l.add(new double[]{t * (HX - CORNER), s * HZ, t * (HX - CORNER + 0.062), s * (HZ + 0.085)});
                l.add(new double[]{s * HX, t * (HZ - CORNER), s * (HX + 0.085), t * (HZ - CORNER + 0.062)});
            }
            l.add(new double[]{s * HX, -(HZ - CORNER), s * HX, HZ - CORNER});
        }
        RAILS = l.toArray(new double[0][]);
    }

    /** 한 번 치기: 방향 (dx, dz) 는 길이 1, power 0 ~ 1, 당점 side(오른쪽 +)·top(위 +) 은 -1 ~ 1. */
    public record Shot(double dx, double dz, double power, double side, double top) {}

    /** 일어난 일: at = 몇 번째 기록 때인지, a·b = 공 (쿠션이면 b = -1, 구멍이면 b = 구멍), speed = 부딪친 세기. */
    public record Hit(double at, int kind, int a, int b, double speed) {}

    public static final int BALL_HIT = 0, RAIL_HIT = 1, POCKET = 2;

    /** 치고 난 뒤의 길 전부. */
    public static final class Run {
        public final List<Hit> hits = new ArrayList<>();
        /** 기록마다 공 자리 x, z ... (공이 구멍에 빠진 뒤에는 그 자리에 남는다). */
        final List<float[]> at = new ArrayList<>();
        /** 기록마다 공의 돌아간 모습 (x, y, z, w). 그릴 때만 쓴다. */
        final List<float[]> turn = new ArrayList<>();
        /** 멈춘 뒤의 자리와 테이블에 남았는지. */
        public final double[] x = new double[BALLS], z = new double[BALLS];
        public final boolean[] on = new boolean[BALLS];
        /** 큐볼이 처음 맞힌 공 (-1 = 아무것도), 빠진 공의 차례, 공이 빠진 기록 번호 (-1 = 안 빠짐). */
        public int first = -1;
        public final List<Integer> sunk = new ArrayList<>();
        public final double[] sunkAt = new double[BALLS];
        public final int[] sunkIn = new int[BALLS];

        public int end() {
            return at.size() - 1;
        }

        /** 공이 모두 멈출 때까지의 틱. */
        public int ticks() {
            return (end() + PER_TICK - 1) / PER_TICK;
        }

        public double px(int ball, double t) {
            return sample(at, ball * 2, t);
        }

        public double pz(int ball, double t) {
            return sample(at, ball * 2 + 1, t);
        }

        private static double sample(List<float[]> l, int k, double t) {
            int n = l.size() - 1;
            t = Math.max(0, Math.min(n, t));
            int i = Math.min(n, (int) t), j = Math.min(n, i + 1);
            return l.get(i)[k] + (l.get(j)[k] - l.get(i)[k]) * (t - i);
        }

        /** 그 기록 때의 공 모습 (x, y, z, w), 사이는 가까운 쪽. */
        public float[] turn(double t) {
            return turn.isEmpty() ? null : turn.get(Math.max(0, Math.min(turn.size() - 1, (int) Math.round(t))));
        }
    }

    /** 세기 0 ~ 1 일 때 큐볼의 처음 빠르기. 약한 쪽을 넓게 나눈다. */
    public static double speed(double power) {
        double p = Math.max(0, Math.min(1, power));
        return 0.3 + 2.4 * p + 6.3 * p * p * p;
    }

    /** 삼각형으로 모은 공의 자리 {x0, z0, x1, ...}: 앞이 1번, 셋째 줄 가운데가 8번, 뒤 두 귀퉁이는 서로 다른 무늬. */
    public static void rack(double[] x, double[] z, long seed) {
        int[] order = new int[15];
        List<Integer> rest = new ArrayList<>();
        for (int b = 2; b <= 15; b++) if (b != EIGHT) rest.add(b);
        java.util.Collections.shuffle(rest, new java.util.Random(seed));
        int solid = rest.stream().filter(b -> b < 8).findFirst().orElse(2), stripe = rest.stream().filter(b -> b > 8).findFirst().orElse(9);
        rest.remove((Integer) solid);
        rest.remove((Integer) stripe);
        order[0] = 1;
        order[4] = EIGHT;
        boolean swap = (seed & 1) == 0;
        order[10] = swap ? solid : stripe;
        order[14] = swap ? stripe : solid;
        int n = 0;
        for (int i = 0; i < 15; i++) if (order[i] == 0) order[i] = rest.get(n++);
        double gap = 2 * R + 0.0004;
        int k = 0;
        for (int row = 0; row < 5; row++) for (int c = 0; c <= row; c++, k++) {
            x[order[k]] = FOOT + row * gap * 0.8660254037844386;
            z[order[k]] = (c - row / 2.0) * gap;
        }
        x[CUE] = HEAD;
        z[CUE] = 0;
    }

    // ------------------------------------------------------------------ 굴리기

    /** @param draw 그릴 것까지 기록한다 (공의 돌아간 모습). turn0 = 치기 전의 모습 (없으면 바로 선 모습). */
    public static Run run(double[] x0, double[] z0, boolean[] on0, Shot shot, boolean draw, float[] turn0) {
        Run r = new Run();
        double[] x = x0.clone(), z = z0.clone(), vx = new double[BALLS], vz = new double[BALLS], wx = new double[BALLS], wy = new double[BALLS], wz = new double[BALLS];
        boolean[] on = on0.clone();
        Arrays.fill(r.sunkAt, -1);
        Arrays.fill(r.sunkIn, -1);
        double v = speed(shot.power), top = clampTip(shot.top) * TIP * 2.5 * v / R, side = clampTip(shot.side) * TIP * 2.5 * v / R;
        vx[CUE] = v * shot.dx;
        vz[CUE] = v * shot.dz;
        wx[CUE] = top * shot.dz;
        wz[CUE] = -top * shot.dx;
        wy[CUE] = side;
        float[] q = turn0 == null ? upright() : turn0.clone();
        record(r, x, z, q, draw);
        for (int step = 1; step <= MAX_STEPS; step++) {
            double now = (double) step / EVERY;
            boolean moving = false;
            for (int i = 0; i < BALLS; i++) {
                if (!on[i]) continue;
                cloth(i, vx, vz, wx, wy, wz);
                if (vx[i] == 0 && vz[i] == 0) continue;
                moving = true;
                x[i] += vx[i] * DT;
                z[i] += vz[i] * DT;
            }
            for (int pass = 0; pass < 4 && collide(r, now, x, z, vx, vz, on); pass++) { /* 붙어 있는 공들은 차례로 밀려난다 */ }
            for (int i = 0; i < BALLS; i++) {
                if (!on[i] || vx[i] == 0 && vz[i] == 0) continue;
                if (Math.abs(x[i]) < HX - R && Math.abs(z[i]) < HZ - R) continue;
                rails(r, now, i, x, z, vx, vz, wx, wy, wz);
                pocket(r, now, i, x, z, vx, vz, on);
            }
            if (draw) for (int i = 0; i < BALLS; i++) if (on[i]) spin(q, i, wx[i], wy[i], wz[i]);
            if (step % EVERY == 0) record(r, x, z, q, draw);
            if (!moving) {
                if (step % EVERY != 0) record(r, x, z, q, draw);
                break;
            }
        }
        System.arraycopy(x, 0, r.x, 0, BALLS);
        System.arraycopy(z, 0, r.z, 0, BALLS);
        System.arraycopy(on, 0, r.on, 0, BALLS);
        return r;
    }

    private static double clampTip(double v) {
        return Math.max(-1, Math.min(1, v));
    }

    public static float[] upright() {
        float[] q = new float[BALLS * 4];
        for (int i = 0; i < BALLS; i++) q[i * 4 + 3] = 1;
        return q;
    }

    private static void record(Run r, double[] x, double[] z, float[] q, boolean draw) {
        float[] p = new float[BALLS * 2];
        for (int i = 0; i < BALLS; i++) {
            p[i * 2] = (float) x[i];
            p[i * 2 + 1] = (float) z[i];
        }
        r.at.add(p);
        if (draw) r.turn.add(q.clone());
    }

    /** 천과의 마찰: 미끄러지는 동안은 회전이 빠르기를 바꾸고, 구르기 시작하면 천천히 느려진다. */
    private static void cloth(int i, double[] vx, double[] vz, double[] wx, double[] wy, double[] wz) {
        double ux = vx[i] + R * wz[i], uz = vz[i] - R * wx[i], u = Math.sqrt(ux * ux + uz * uz), cut = 3.5 * SLIDE * G * DT;
        if (u > 1e-9) {
            double k = Math.min(1, cut / u) / 3.5, fx = -ux * k, fz = -uz * k;
            vx[i] += fx;
            vz[i] += fz;
            wx[i] -= 2.5 / R * fz;
            wz[i] += 2.5 / R * fx;
        }
        if (u <= cut) {
            double v = Math.sqrt(vx[i] * vx[i] + vz[i] * vz[i]), k = v <= STOP ? 0 : Math.max(0, 1 - ROLL * G * DT / v);
            vx[i] *= k;
            vz[i] *= k;
            wx[i] = vz[i] / R;
            wz[i] = -vx[i] / R;
        }
        double d = 2.5 * SPIN * G / R * DT;
        wy[i] = Math.abs(wy[i]) <= d ? 0 : wy[i] - Math.signum(wy[i]) * d;
    }

    private static boolean collide(Run r, double now, double[] x, double[] z, double[] vx, double[] vz, boolean[] on) {
        boolean any = false;
        for (int i = 0; i < BALLS; i++) {
            if (!on[i]) continue;
            for (int j = i + 1; j < BALLS; j++) {
                if (!on[j]) continue;
                double dx = x[j] - x[i], dz = z[j] - z[i], d2 = dx * dx + dz * dz;
                if (d2 >= 4 * R * R) continue;
                double rx = vx[i] - vx[j], rz = vz[i] - vz[j], toward = rx * dx + rz * dz;
                if (toward <= 1e-12) continue;
                // 겹친 만큼 시간을 되돌려 꼭 닿은 순간의 방향으로 튕긴다: |d - r t|... 를 2R 로 놓고 푼다
                double a = rx * rx + rz * rz, b = toward, c = d2 - 4 * R * R, back = (-b + Math.sqrt(Math.max(0, b * b - a * c))) / a;
                back = Math.max(0, Math.min(DT, back));
                x[i] -= vx[i] * back;
                z[i] -= vz[i] * back;
                x[j] -= vx[j] * back;
                z[j] -= vz[j] * back;
                dx = x[j] - x[i];
                dz = z[j] - z[i];
                double d = Math.sqrt(dx * dx + dz * dz), nx = dx / d, nz = dz / d, hit = rx * nx + rz * nz, p = (1 + E_BALL) / 2 * hit;
                vx[i] -= p * nx;
                vz[i] -= p * nz;
                vx[j] += p * nx;
                vz[j] += p * nz;
                x[i] += vx[i] * back;
                z[i] += vz[i] * back;
                x[j] += vx[j] * back;
                z[j] += vz[j] * back;
                any = true;
                if (i == CUE && r.first < 0) r.first = j;
                if (hit > 0.02) r.hits.add(new Hit(now, BALL_HIT, i, j, hit));
            }
        }
        return any;
    }

    private static void rails(Run r, double now, int i, double[] x, double[] z, double[] vx, double[] vz, double[] wx, double[] wy, double[] wz) {
        for (double[] s : RAILS) {
            double sx = s[2] - s[0], sz = s[3] - s[1], t = ((x[i] - s[0]) * sx + (z[i] - s[1]) * sz) / (sx * sx + sz * sz);
            t = Math.max(0, Math.min(1, t));
            double nx = x[i] - s[0] - sx * t, nz = z[i] - s[1] - sz * t, d = Math.sqrt(nx * nx + nz * nz);
            if (d >= R || d < 1e-9) continue;
            nx /= d;
            nz /= d;
            double vn = vx[i] * nx + vz[i] * nz;
            if (vn >= 0) continue;
            x[i] += nx * (R - d);
            z[i] += nz * (R - d);
            double tx = -nz, tz = nx, slip = vx[i] * tx + vz[i] * tz + wy[i] * R, p = (1 + E_RAIL) * -vn;   // 닿은 점의 옆 빠르기
            double f = -Math.signum(slip) * Math.min(MU_RAIL * p, Math.abs(slip) / 3.5);
            vx[i] += p * nx + f * tx;
            vz[i] += p * nz + f * tz;
            wy[i] += 2.5 / R * f;
            wx[i] *= 0.4;
            wz[i] *= 0.4;
            if (-vn > 0.03) r.hits.add(new Hit(now, RAIL_HIT, i, -1, -vn));
        }
    }

    private static void pocket(Run r, double now, int i, double[] x, double[] z, double[] vx, double[] vz, boolean[] on) {
        for (int k = 0; k < 6; k++) {
            double[] p = POCKETS[k];
            double dx = x[i] - p[0], dz = z[i] - p[1];
            boolean out = Math.abs(x[i]) > HX + 0.10 || Math.abs(z[i]) > HZ + 0.12;
            if (dx * dx + dz * dz > p[2] * p[2] && !(out && nearest(x[i], z[i]) == k)) continue;
            r.hits.add(new Hit(now, POCKET, i, k, Math.sqrt(vx[i] * vx[i] + vz[i] * vz[i])));
            r.sunk.add(i);
            r.sunkAt[i] = now;
            r.sunkIn[i] = k;
            on[i] = false;
            vx[i] = vz[i] = 0;
            return;
        }
    }

    private static int nearest(double x, double z) {
        int best = 0;
        for (int k = 1; k < 6; k++) if (dist2(POCKETS[k], x, z) < dist2(POCKETS[best], x, z)) best = k;
        return best;
    }

    private static double dist2(double[] p, double x, double z) {
        return (p[0] - x) * (p[0] - x) + (p[1] - z) * (p[1] - z);
    }

    private static void spin(float[] q, int i, double wx, double wy, double wz) {
        double hx = wx * DT / 2, hy = wy * DT / 2, hz = wz * DT / 2;
        if (hx == 0 && hy == 0 && hz == 0) return;
        int k = i * 4;
        double x = q[k], y = q[k + 1], z = q[k + 2], w = q[k + 3];
        double nx = x + hx * w + hy * z - hz * y, ny = y + hy * w + hz * x - hx * z, nz = z + hz * w + hx * y - hy * x, nw = w - hx * x - hy * y - hz * z;
        double l = 1 / Math.sqrt(nx * nx + ny * ny + nz * nz + nw * nw);
        q[k] = (float) (nx * l);
        q[k + 1] = (float) (ny * l);
        q[k + 2] = (float) (nz * l);
        q[k + 3] = (float) (nw * l);
    }

    // ------------------------------------------------------------------ 조준선

    /** 큐볼이 곧장 가다 처음 닿는 곳: 큐볼 가운데 (x, z), 맞힌 공 (-1 = 쿠션), 그 공이 갈 방향, 큐볼이 비껴갈 방향, 얇게 맞을수록 작은 full 0 ~ 1. */
    public record Aim(double x, double z, int ball, double ox, double oz, double cx, double cz, double full) {}

    public static Aim aim(double[] x, double[] z, boolean[] on, double dx, double dz) {
        return aim(x, z, on, CUE, dx, dz);
    }

    static Aim aim(double[] x, double[] z, boolean[] on, int from, double dx, double dz) {
        double best = 9;
        int ball = -1;
        for (int j = 0; j < BALLS; j++) {
            if (j == from || !on[j]) continue;
            double t = touch(x[j] - x[from], z[j] - z[from], dx, dz, 2 * R);
            if (t >= 0 && t < best) {
                best = t;
                ball = j;
            }
        }
        double wall = railDistance(x[from], z[from], dx, dz);
        if (wall < best) {
            best = wall;
            ball = -1;
        }
        double gx = x[from] + dx * best, gz = z[from] + dz * best;
        if (ball < 0) return new Aim(gx, gz, -1, 0, 0, 0, 0, 0);
        double ox = (x[ball] - gx) / (2 * R), oz = (z[ball] - gz) / (2 * R), full = dx * ox + dz * oz, cx = dx - full * ox, cz = dz - full * oz, l = Math.sqrt(cx * cx + cz * cz);
        return new Aim(gx, gz, ball, ox, oz, l < 1e-6 ? 0 : cx / l, l < 1e-6 ? 0 : cz / l, full);
    }

    /** 원점에서 방향 (dx, dz) 로 갈 때 (px, pz) 와 거리가 r 이 되는 때 (안 닿으면 -1). */
    private static double touch(double px, double pz, double dx, double dz, double r) {
        double b = px * dx + pz * dz, c = px * px + pz * pz - r * r, d = b * b - c;
        if (b <= 0 || d < 0) return -1;
        return Math.max(0, b - Math.sqrt(d));
    }

    private static double railDistance(double x, double z, double dx, double dz) {
        double best = 9;
        for (double[] s : RAILS) {
            // 줄에서 R 떨어진 나란한 줄 둘과 양 끝의 원
            double sx = s[2] - s[0], sz = s[3] - s[1], len = Math.sqrt(sx * sx + sz * sz), nx = -sz / len, nz = sx / len;
            for (int side = -1; side <= 1; side += 2) {
                double vn = (dx * nx + dz * nz) * side;
                if (vn >= -1e-9) continue;
                double gap = ((x - s[0]) * nx + (z - s[1]) * nz) * side - R, t = gap / -vn;
                if (gap < -1e-6 || t >= best) continue;
                double u = ((x + dx * t - s[0]) * sx + (z + dz * t - s[1]) * sz) / (len * len);
                if (u >= 0 && u <= 1) best = Math.max(0, t);
            }
            for (int e = 0; e < 4; e += 2) {
                double t = touch(s[e] - x, s[e + 1] - z, dx, dz, R);
                if (t >= 0 && t < best) best = t;
            }
        }
        // 구멍으로 곧장 들어가면 그 안에서 끝난다
        for (double[] p : POCKETS) {
            double t = touch(p[0] - x, p[1] - z, dx, dz, p[2]);
            if (t >= 0 && t < best) best = t;
        }
        return best;
    }

    /** 두 점 사이를 공이 지나갈 수 있는지 (skip 은 빼고). */
    static boolean clear(double[] x, double[] z, boolean[] on, double x0, double z0, double x1, double z1, int skipA, int skipB) {
        double dx = x1 - x0, dz = z1 - z0, l2 = dx * dx + dz * dz;
        for (int j = 0; j < BALLS; j++) {
            if (!on[j] || j == skipA || j == skipB) continue;
            double t = l2 == 0 ? 0 : Math.max(0, Math.min(1, ((x[j] - x0) * dx + (z[j] - z0) * dz) / l2)), ex = x0 + dx * t - x[j], ez = z0 + dz * t - z[j];
            if (ex * ex + ez * ez < 4.05 * R * R) return false;
        }
        return true;
    }

    /** 큐볼을 (px, pz) 에 놓을 수 있는지. kitchen = 처음 치기: 머리 줄 뒤에만. */
    public static boolean canPlace(double[] x, double[] z, boolean[] on, double px, double pz, boolean kitchen) {
        if (!(Math.abs(px) <= HX - R - 0.002 && Math.abs(pz) <= HZ - R - 0.002) || kitchen && px > HEAD) return false;
        for (int j = 1; j < BALLS; j++) if (on[j] && (x[j] - px) * (x[j] - px) + (z[j] - pz) * (z[j] - pz) < 4.02 * R * R) return false;
        return true;
    }
}
