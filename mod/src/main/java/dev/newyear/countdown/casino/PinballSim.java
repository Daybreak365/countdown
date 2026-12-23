package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;

/**
 * 핀볼 한 판의 공 (순수 계산). 씨앗·당긴 세기·불 켜진 길만 알면 공이 지나는 길과 맞힌 것이 모두 정해져, 서버와 클라이언트가 따로 셈해도 똑같다.
 *
 * <p>좌표는 놀이판 위의 평면 (블록): x 오른쪽, v 위쪽(안쪽), 플레이어 쪽 끝이 v = 0. 오른쪽 끝의 좁은 길로 쏘아 올린 공이 둥근 천장을 타고 넘어와
 * 위쪽의 네 길(2·0·2·7), 범퍼 셋, 옆 과녁, 고무 벽을 거쳐 내려온다. 플리퍼는 기계가 저절로 친다: 누르는 솜씨와 인터넷 지연이 돈을 가르지 않게,
 * 칠 때마다 다음에 놓칠 확률이 커진다.</p>
 */
public final class PinballSim {
    public static final float BALL = 0.021f, TOP = 1.49f, ARCH = 1.10f, HALF = 0.39f, LANE = 0.31f, CX = -0.04f;
    /** 한 틱에 남기는 자리 수, 자리 하나마다 셈하는 걸음 수. */
    public static final int SAMPLES = 4, STEPS = 5, MAX_TICKS = 1100;
    private static final float DT = 1f / (20 * SAMPLES * STEPS), G = 1.75f;

    /** 맞힌 것. */
    public static final int LANE_HIT = 0, BUMPER = 1, SLING = 2, TARGET = 3, FLIP = 4, MISS = 5, JACKPOT = 6, SKILL = 7, ALL_LANES = 8, ALL_TARGETS = 9, DRAIN = 10;
    /** 맞힐 때마다 더해지는 배수 × 100. 범퍼는 플리퍼가 공을 살릴 때마다 1 씩 비싸진다 (bumper). */
    private static final int[] ADD = {8, 0, 2, 7, 0, 0, 2000, 16, 200, 300, 0};
    public static final int BUMPER_MAX = 12;
    public static final int MAX_CENTS = 10000;

    /** 벽 한 줄: 두 끝, 튕김, 차는 힘(0 = 그냥 벽), 맞은 것의 종류와 번호. */
    public record Wall(float x0, float v0, float x1, float v1, float bounce, float kick, int kind, int id) {}

    public record Post(float x, float v, float r, float bounce, float kick, int kind, int id) {}

    /** 언제(자리 번호) 무엇을 맞혔고 그때까지 배수가 얼마인지. */
    public record Hit(int at, int kind, int id, int cents) {}

    /** 한 판: 자리마다의 공, 맞힌 것들, 끝난 자리 번호, 배수 × 100. */
    public record Run(float[] x, float[] v, List<Hit> hits, int end, int cents) {
        public int ticks() {
            return (end + SAMPLES - 1) / SAMPLES;
        }

        /** 기록 번호 i 의 공 자리. 공이 빠진 뒤에도 서버가 끝을 알리기까지 화면의 시각은 계속 가므로, 끝을 넘으면 마지막 자리다. */
        public float px(int i) {
            return x[Math.max(0, Math.min(end, i))];
        }

        public float pv(int i) {
            return v[Math.max(0, Math.min(end, i))];
        }
    }

    /** 네 길의 칸막이와 재는 높이. */
    public static final float LANE_W = 0.115f, LANE_V0 = 1.085f, LANE_V1 = 1.165f;
    /** 쏘는 길 벽의 위 끝 (길 양옆은 가운데로 비탈져, 공은 늘 네 길 가운데 하나로 떨어진다). */
    public static final float SHOULDER = 1.205f;
    /** 플리퍼: 축, 길이, 쉴 때와 친 때의 기울기. */
    public static final float PIVOT = 0.148f, PIVOT_V = 0.215f, FLIP_LEN = 0.126f, REST = -0.50f, UP = 0.52f;
    /** 잭팟 구멍. */
    public static final float HOLE_V = 0.985f, HOLE_R = 0.030f;
    private static final double HOLE_CHANCE = 0.018;
    public static final List<Wall> WALLS = walls();
    public static final List<Post> POSTS = posts();
    /** 쏘아 올리는 길의 문: 공이 놀이판에 들어온 뒤에만 막는다. */
    private static final Wall GATE = new Wall(LANE, SHOULDER, 0.345f, SHOULDER + 0.085f, 0.4f, 0, -1, 0);

    /** 벽마다 공이 닿을 수 있는 네모 (x 작은·큰 쪽, v 작은·큰 쪽): 먼 벽은 재지 않는다. */
    private static final float[] BOX = new float[WALLS.size() * 4];

    static {
        float m = BALL + 0.008f;
        for (int i = 0; i < WALLS.size(); i++) {
            Wall w = WALLS.get(i);
            BOX[i * 4] = Math.min(w.x0, w.x1) - m;
            BOX[i * 4 + 1] = Math.max(w.x0, w.x1) + m;
            BOX[i * 4 + 2] = Math.min(w.v0, w.v1) - m;
            BOX[i * 4 + 3] = Math.max(w.v0, w.v1) + m;
        }
    }

    private PinballSim() {}

    private static void wall(List<Wall> l, double x0, double v0, double x1, double v1, double bounce, double kick, int kind, int id) {
        l.add(new Wall((float) x0, (float) v0, (float) x1, (float) v1, (float) bounce, (float) kick, kind, id));
    }

    private static List<Wall> walls() {
        List<Wall> l = new ArrayList<>();
        wall(l, -HALF, 0, -HALF, ARCH, 0.45, 0, -1, 0);
        wall(l, HALF, 0, HALF, ARCH, 0.45, 0, -1, 0);
        wall(l, LANE, 0, LANE, SHOULDER, 0.45, 0, -1, 0);
        wall(l, -HALF, SHOULDER + 0.03, CX - 2 * LANE_W, LANE_V1, 0.25, 0, -1, 1);
        wall(l, LANE, SHOULDER, CX + 2 * LANE_W, LANE_V1, 0.25, 0, -1, 1);
        int n = 28;
        for (int i = 0; i < n; i++) {
            double a = Math.PI * i / n, b = Math.PI * (i + 1) / n;
            wall(l, HALF * StrictMath.cos(a), ARCH + HALF * StrictMath.sin(a), HALF * StrictMath.cos(b), ARCH + HALF * StrictMath.sin(b), 0.25, 0, -1, 1);
        }
        for (int i = 0; i <= 4; i++) {
            double x = CX + (i - 2) * LANE_W;
            wall(l, x, LANE_V0, x, LANE_V1, 0.4, 0, -1, 2);
        }
        for (int s = -1; s <= 1; s += 2) {
            // 바깥 길과 안쪽 길을 가르는 레일, 플리퍼로 이어지는 비탈
            wall(l, CX + s * 0.288, 0.44, CX + s * 0.288, 0.315, 0.35, 0, -1, 3);
            wall(l, CX + s * 0.288, 0.315, CX + s * PIVOT, PIVOT_V + 0.012, 0.2, 0, -1, 3);
            // 고무 벽 (세모)
            wall(l, CX + s * 0.205, 0.475, CX + s * 0.135, 0.345, 0.5, 1.15, SLING, s < 0 ? 0 : 1);
            wall(l, CX + s * 0.205, 0.475, CX + s * 0.205, 0.375, 0.4, 0, -1, 4);
            wall(l, CX + s * 0.205, 0.375, CX + s * 0.135, 0.345, 0.4, 0, -1, 4);
        }
        // 과녁: 왼쪽 벽 셋, 오른쪽 벽 셋
        for (int k = 0; k < 6; k++) {
            boolean left = k < 3;
            double x = left ? -HALF + 0.014 : LANE - 0.014, v = 0.60 + (k % 3) * 0.085;
            wall(l, x, v, x, v + 0.055, 0.6, 0.35, TARGET, k);
        }
        return List.copyOf(l);
    }

    private static List<Post> posts() {
        List<Post> l = new ArrayList<>();
        l.add(new Post(CX - 0.150f, 0.840f, 0.052f, 0.5f, 1.45f, BUMPER, 0));
        l.add(new Post(CX + 0.150f, 0.860f, 0.052f, 0.5f, 1.45f, BUMPER, 1));
        l.add(new Post(CX + 0.010f, 0.690f, 0.052f, 0.5f, 1.45f, BUMPER, 2));
        // 위쪽의 핀 둘과 레일 끝의 고무
        l.add(new Post(CX - 0.255f, 0.985f, 0.010f, 0.5f, 0, -1, 0));
        l.add(new Post(CX + 0.255f, 0.985f, 0.010f, 0.5f, 0, -1, 0));
        return List.copyOf(l);
    }

    private static final float LOW = 2.12f, HIGH = 2.37f;

    /** 당긴 세기 0..1 → 쏘는 빠르기. 가장 약해도 천장을 넘는다. */
    static float speed(float power) {
        return LOW + (HIGH - LOW) * power;
    }

    private static final class State {
        float x, v, dx, dv;
        boolean in, near;
        int cents, lanes, targets, saves;
        final List<Hit> hits = new ArrayList<>();
        final long[] quiet = new long[16];
        long step;
    }

    /** lit = 불이 켜진 길 (0..3): 처음 지나는 길이 그 길이면 덤. */
    public static Run run(long seed, float power, int lit) {
        SplittableRandom r = new SplittableRandom(seed);
        power = Math.max(0, Math.min(1, power));
        State s = new State();
        s.x = (LANE + HALF) / 2;
        s.v = 0.16f;
        s.dv = speed(power) * (1 + 0.012f * (float) (r.nextDouble() * 2 - 1));
        int max = MAX_TICKS * SAMPLES, n = 0;
        float[] xs = new float[max + 1], vs = new float[max + 1];
        int first = -1, side = 0, plan = 0;
        float at = 0, stillX = s.x, stillV = s.v;
        long still = 0;
        for (; n < max; n++) {
            xs[n] = s.x;
            vs[n] = s.v;
            boolean over = false;
            for (int q = 0; q < STEPS && !over; q++) {
                s.step++;
                float was = s.v;
                s.dv -= G * DT;
                float drag = 1 - 0.10f * DT;
                s.dx *= drag;
                s.dv *= drag;
                s.x += s.dx * DT;
                s.v += s.dv * DT;
                for (int i = 0, b = 0; i < WALLS.size(); i++, b += 4)
                    if (s.x > BOX[b] && s.x < BOX[b + 1] && s.v > BOX[b + 2] && s.v < BOX[b + 3]) wall(s, WALLS.get(i), r, n);
                if (s.in) wall(s, GATE, r, n);
                else if (s.x < LANE - 0.03f) s.in = true;
                for (int i = 0; i < POSTS.size(); i++) post(s, POSTS.get(i), r, n);
                if (!s.in && s.v < 0.16f) {
                    // 넘지 못하고 돌아온 공은 기계가 다시 쏜다
                    s.v = 0.16f;
                    s.dv = speed(0.5f);
                }
                // 네 길
                float mid = (LANE_V0 + LANE_V1) / 2;
                if (was > mid && s.v <= mid) {
                    int k = (int) Math.floor((s.x - CX) / LANE_W + 2);
                    if (k >= 0 && k < 4) {
                        if (first < 0 && k == lit) hit(s, SKILL, k, n);
                        else hit(s, LANE_HIT, k, n);
                        s.lanes |= 1 << k;
                        if (s.lanes == 15) {
                            s.lanes = 0;
                            hit(s, ALL_LANES, 0, n);
                        }
                    }
                    first = Math.max(first, k);
                    if (first < 0) first = 4;
                }
                // 잭팟 구멍: 가운데를 천천히 지나는 공이 드물게 빠진다
                float hx = s.x - CX, hv = s.v - HOLE_V;
                boolean above = hx * hx + hv * hv < HOLE_R * HOLE_R * 0.36f && s.dx * s.dx + s.dv * s.dv < 1.4f;
                if (above && !s.near && r.nextDouble() < HOLE_CHANCE) {
                    hit(s, JACKPOT, 0, n);
                    over = true;
                }
                s.near = above;
                // 플리퍼: 닿으면 칠지 놓칠지를 정하고, 칠 공은 정한 자리까지 굴러오면 친다
                for (int f = -1; f <= 1 && !over; f += 2) {
                    float c = (float) StrictMath.cos(REST), sn = (float) StrictMath.sin(REST), px = CX + f * PIVOT, ex = -f * c;
                    float t = (s.x - px) * ex + (s.v - PIVOT_V) * sn, d = -(s.x - px) * sn * ex / c * c + (s.v - PIVOT_V) * c;
                    if (t < 0 || t > FLIP_LEN + 0.004f || d > BALL + 0.010f || d < -0.02f) continue;
                    if (d < BALL + 0.008f) {
                        float push = BALL + 0.008f - d, nx = -sn * ex / c * c, nv = c, vn = s.dx * nx + s.dv * nv;
                        s.x += nx * push;
                        s.v += nv * push;
                        if (vn < 0) {
                            s.dx -= vn * 1.15f * nx;
                            s.dv -= vn * 1.15f * nv;
                        }
                    }
                    if (side != f) {
                        side = f;
                        double save = Math.max(0.15, 0.90 - 0.09 * s.saves);
                        plan = r.nextDouble() < save ? 1 : 2;
                        at = FLIP_LEN * (0.45f + 0.45f * (float) r.nextDouble());
                    }
                    if (plan == 1 && t >= at) {
                        s.saves++;
                        // 끝 쪽에서 칠수록 옆으로, 안쪽에서 칠수록 곧게 솟는다
                        double a = Math.PI / 2 + f * (-0.30 + 0.75 * t / FLIP_LEN) + (r.nextDouble() - 0.5) * 0.30, sp = 2.05 + 0.75 * r.nextDouble();
                        s.dx = (float) (StrictMath.cos(a) * sp);
                        s.dv = (float) (StrictMath.sin(a) * sp);
                        s.v += 0.012f;
                        hit(s, FLIP, f < 0 ? 0 : 1, n);
                        side = 0;
                        plan = 0;
                    }
                }
                if (side != 0 && s.v < PIVOT_V - FLIP_LEN * 0.62f) {
                    hit(s, MISS, side < 0 ? 0 : 1, n);
                    side = 0;
                } else if (side != 0 && s.v > PIVOT_V + 0.08f) side = 0;
                if (s.in && s.v < 0.03f) {
                    hit(s, DRAIN, 0, n);
                    over = true;
                }
                // 어디엔가 얹혀 멈춘 공은 살짝 건드린다
                if (Math.abs(s.x - stillX) + Math.abs(s.v - stillV) > 0.02f) {
                    stillX = s.x;
                    stillV = s.v;
                    still = s.step;
                } else if (s.step - still > 0.5f / DT) {
                    s.dx += (float) (r.nextDouble() - 0.5) * 1.2f;
                    s.dv += 0.4f + 0.4f * (float) r.nextDouble();
                    still = s.step;
                }
            }
            if (over) {
                n++;
                break;
            }
        }
        xs[n] = s.x;
        vs[n] = s.v;
        return new Run(Arrays.copyOf(xs, n + 1), Arrays.copyOf(vs, n + 1), List.copyOf(s.hits), n, Math.min(MAX_CENTS, s.cents));
    }

    /** 플리퍼가 공을 saves 번 살린 뒤의 범퍼 값. */
    public static int bumper(int saves) {
        return Math.min(BUMPER_MAX, 1 + saves);
    }

    public static int value(int kind, int saves) {
        return kind == BUMPER ? bumper(saves) : ADD[kind];
    }

    private static void hit(State s, int kind, int id, int n) {
        s.cents += value(kind, s.saves);
        s.hits.add(new Hit(n, kind, id, Math.min(MAX_CENTS, s.cents)));
    }

    private static void wall(State s, Wall w, SplittableRandom r, int n) {
        float ex = w.x1 - w.x0, ev = w.v1 - w.v0, len2 = ex * ex + ev * ev;
        float t = Math.max(0, Math.min(1, ((s.x - w.x0) * ex + (s.v - w.v0) * ev) / len2));
        touch(s, w.x0 + ex * t, w.v0 + ev * t, 0.006f, w.bounce, w.kick, w.kind, w.id, r, n);
    }

    private static void post(State s, Post p, SplittableRandom r, int n) {
        touch(s, p.x, p.v, p.r, p.bounce, p.kick, p.kind, p.id, r, n);
    }

    /** (cx, cv) 둘레 rad 안으로 들어온 공을 밀어내고 튕긴다. */
    private static void touch(State s, float cx, float cv, float rad, float bounce, float kick, int kind, int id, SplittableRandom r, int n) {
        float dx = s.x - cx, dv = s.v - cv, d2 = dx * dx + dv * dv, min = rad + BALL;
        if (d2 >= min * min || d2 < 1e-10f) return;
        float d = (float) Math.sqrt(d2), nx = dx / d, nv = dv / d, vn = s.dx * nx + s.dv * nv;
        s.x = cx + nx * min;
        s.v = cv + nv * min;
        if (vn >= 0) return;
        s.dx -= vn * (1 + bounce) * nx;
        s.dv -= vn * (1 + bounce) * nv;
        if (vn < -0.15f) {
            // 고무와 공이 조금씩 다르다
            float j = (float) (r.nextDouble() - 0.5) * 0.10f, x = s.dx;
            s.dx -= s.dv * j;
            s.dv += x * j;
        }
        if (kind < 0) return;
        if (kick > 0 && (kind != SLING || vn < -0.25f)) {
            float k = kick * (0.85f + 0.3f * (float) r.nextDouble());
            s.dx += nx * k;
            s.dv += nv * k;
        } else if (kind == SLING) return;
        int slot = kind * 4 + id & 15;
        if (kind == TARGET) {
            if ((s.targets >> id & 1) != 0) return;
            s.targets |= 1 << id;
            hit(s, TARGET, id, n);
            if (s.targets == 63) {
                s.targets = 0;
                hit(s, ALL_TARGETS, 0, n);
            }
            return;
        }
        if (s.step < s.quiet[slot]) return;
        s.quiet[slot] = s.step + (long) (0.06f / DT);
        hit(s, kind, id, n);
    }
}
