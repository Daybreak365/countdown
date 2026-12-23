package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.List;

/**
 * 볼링의 움직임: 공 하나와 핀 열 개를 강체로 푼다. 크기와 무게는 진짜 볼링과 같고 레인만 짧다.
 *
 * 덧셈·뺄셈·곱셈·나눗셈·제곱근만 쓰므로 어느 컴퓨터에서나 결과가 같다: 서버가 끝까지 풀어 판정하고, 클라이언트는 같은 값에서 시작해 그대로 다시 본다.
 * 좌표: x = 오른쪽, y = 레인 면에서 위, z = 던지는 사람 쪽(파울선이 0, 핀은 음수). 단위는 블록(m)과 초.
 */
public final class BowlSim {
    /** 레인의 반폭, 거터 바깥의 벽, 거터와 피트의 깊이. */
    public static final double HALF = 0.53, WALL = 0.765, GUTTER = 0.09, PIT_DEEP = 0.13;
    /** 앞 핀의 자리, 핀 사이, 핀 자리가 끝나는 곳, 피트의 뒷벽. */
    public static final double HEAD = -8.1, SPACE = 0.3048, ROW = 0.264, DECK_END = HEAD - 3 * ROW - 0.15, BACK = -9.92;
    public static final int PINS = 10, SUB = 24;
    public static final double DT = 1.0 / (20 * SUB);
    public static final double R = 0.108, PIN_H = 0.381, COM = 0.147;
    /** 공의 빠르기, 회전이 가장 셀 때 마른 레인에서 옆으로 붙는 빠르기. */
    public static final double SPEED = 6.4, HOOK = 1.35;
    /** 판마다 다른 레인 기름 {기름이 끝나기 시작하는 자리, 다 마른 자리}: 짧으면 일찍 많이 휘고, 길면 늦게 조금 휜다. */
    public static final double[][] OIL = {{-1.4, -3.0}, {-2.6, -4.2}, {-3.9, -5.5}};
    /** 가장 오래 푸는 틱. */
    public static final int MAX_TICKS = 110;

    /** 핀 열 개의 자리 {x, z}: 1번이 앞, 뒤로 갈수록 왼쪽부터. */
    public static final double[][] SPOT = new double[PINS][];

    static {
        int n = 0;
        for (int row = 0; row < 4; row++) for (int k = 0; k <= row; k++) SPOT[n++] = new double[]{(k - row / 2.0) * SPACE, HEAD - row * ROW};
    }

    /** 핀을 이루는 구: {바닥에서 높이, 반지름}. 진짜 핀의 옆모습을 따른다. */
    static final double[][] BALLS = {{0.034, 0.033}, {0.072, 0.051}, {0.114, 0.0605}, {0.160, 0.053}, {0.205, 0.038}, {0.250, 0.0245}, {0.295, 0.0265}, {0.346, 0.0335}};
    private static final double BASE = 0.0270, MP = 1.53, MB = 6.8, IT = 0.0140, IA = 0.0019, IB = 0.4 * MB * R * R, G = 9.8;
    private static final double[][] RIM = new double[8][];

    static {
        double h = Math.sqrt(0.5);
        double[][] d = {{1, 0}, {h, h}, {0, 1}, {-h, h}, {-1, 0}, {-h, -h}, {0, -1}, {h, -h}};
        for (int i = 0; i < 8; i++) RIM[i] = new double[]{d[i][0] * BASE, d[i][1] * BASE};
    }

    /** 부딪침 (소리): 틱, 종류, 자리, 세기. */
    public record Hit(double at, int kind, double x, double z, double force) {}

    public static final int BALL_PIN = 0, PIN_PIN = 1, PIN_FLOOR = 2, GUTTER_IN = 3, PIT_IN = 4;

    // 몸 0 = 공, 1 ~ 10 = 핀
    public final double[] x = new double[11], y = new double[11], z = new double[11];
    private final double[] vx = new double[11], vy = new double[11], vz = new double[11], wx = new double[11], wy = new double[11], wz = new double[11];
    /** 회전 {x, y, z, w}. */
    public final double[][] q = new double[11][4];
    public final boolean[] on = new boolean[11];
    private final boolean[] awake = new boolean[11];
    private final double[] still = new double[11], ax = new double[11], ay = new double[11], az = new double[11];
    private final double spin;
    private final double[] oil;
    public boolean gutter;
    private boolean pit;
    /** 공이 피트에 빠진 뒤의 걸음. */
    private int since;
    public int step;
    /** 다 멈춘 걸음 (-1 = 아직). */
    public int doneAt = -1;
    public final List<Hit> hits = new ArrayList<>();
    private final double[] lastSound = new double[11];

    /**
     * @param standing 서 있는 핀 (비트 0 = 1번 핀)
     * @param px pz    핀의 자리
     * @param bx       파울선에서 공의 x
     * @param dx       앞으로 1 갈 때 옆으로 가는 만큼
     * @param spin     -1(왼쪽으로 휨) ~ 1
     * @param oil      레인 기름 (OIL 의 번호)
     */
    public BowlSim(int standing, double[] px, double[] pz, double bx, double dx, double spin, double speed, int oil) {
        this.spin = spin;
        this.oil = OIL[oil];
        for (int i = 0; i < 11; i++) {
            q[i][3] = 1;
            ay[i] = 1;
            lastSound[i] = -99;
        }
        on[0] = awake[0] = true;
        x[0] = bx;
        y[0] = R;
        double l = Math.sqrt(1 + dx * dx);
        vx[0] = dx / l * speed;
        vz[0] = -speed / l;
        for (int i = 0; i < PINS; i++) {
            on[i + 1] = (standing >> i & 1) != 0;
            x[i + 1] = px[i];
            y[i + 1] = COM;
            z[i + 1] = pz[i];
        }
    }

    /** 공에 걸리는 옆 힘: 기름칠한 앞쪽에서는 거의 없고 마른 뒤쪽에서 붙는다. */
    private static double grip(double[] oil, double z) {
        return z > oil[0] ? 0.10 : z < oil[1] ? 1 : 0.10 + 0.90 * (oil[0] - z) / (oil[0] - oil[1]);
    }

    /** 핀이 없을 때 공이 지나가는 길 (조준선): 파울선에서 to 까지 n 칸의 x. */
    public static double[] path(double bx, double dx, double spin, int oil, double to, int n) {
        double[] out = new double[n + 1];
        double x = bx, z = 0, l = Math.sqrt(1 + dx * dx), vx = dx / l * SPEED, vz = -SPEED / l;
        out[0] = x;
        for (int k = 1; k <= n; ) {
            vx += spin * HOOK * grip(OIL[oil], z) * DT;
            x += vx * DT;
            z += vz * DT;
            while (k <= n && z <= to * k / n) out[k++] = x;
        }
        return out;
    }

    // ------------------------------------------------------------------ 한 걸음

    private static final int MAX = 220;
    private final int[] ca = new int[MAX], cb = new int[MAX];
    private final double[][] c = new double[MAX][20];
    private int contacts;

    /** 접촉 하나를 적는다. n 은 b 에서 a 쪽. b = -1 은 움직이지 않는 것. */
    private void contact(int a, int b, double px, double py, double pz, double nx, double ny, double nz, double pen, double bounce, double friction, int kind) {
        if (contacts >= MAX) return;
        double rx = px - x[a], ry = py - y[a], rz = pz - z[a];
        double ux = vx[a] + wy[a] * rz - wz[a] * ry, uy = vy[a] + wz[a] * rx - wx[a] * rz, uz = vz[a] + wx[a] * ry - wy[a] * rx;
        double sx = 0, sy = 0, sz = 0;
        if (b >= 0) {
            sx = px - x[b];
            sy = py - y[b];
            sz = pz - z[b];
            ux -= vx[b] + wy[b] * sz - wz[b] * sy;
            uy -= vy[b] + wz[b] * sx - wx[b] * sz;
            uz -= vz[b] + wx[b] * sy - wy[b] * sx;
        }
        double vn = ux * nx + uy * ny + uz * nz;
        if (vn > 0.5 && pen < 0.002) return;
        int k = contacts++;
        ca[k] = a;
        cb[k] = b;
        double[] e = c[k];
        e[0] = rx;
        e[1] = ry;
        e[2] = rz;
        e[3] = sx;
        e[4] = sy;
        e[5] = sz;
        e[6] = nx;
        e[7] = ny;
        e[8] = nz;
        double tx = ux - vn * nx, ty = uy - vn * ny, tz = uz - vn * nz, tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
        if (tl > 1e-6) {
            tx /= tl;
            ty /= tl;
            tz /= tl;
        } else tx = ty = tz = 0;
        e[9] = tx;
        e[10] = ty;
        e[11] = tz;
        e[12] = 1 / (inv(a, rx, ry, rz, nx, ny, nz) + (b >= 0 ? inv(b, sx, sy, sz, nx, ny, nz) : 0));
        e[13] = tl > 1e-6 ? 1 / (inv(a, rx, ry, rz, tx, ty, tz) + (b >= 0 ? inv(b, sx, sy, sz, tx, ty, tz) : 0)) : 0;
        // 튕김은 빠르게 부딪칠 때만, 겹친 만큼은 천천히 밀어낸다
        e[14] = Math.max(vn < -0.25 ? -bounce * vn : 0, Math.min(1.2, Math.max(0, pen - 0.0006) * 0.18 / DT));
        e[15] = friction;
        e[16] = e[17] = 0;
        if (kind >= 0 && vn < -0.35) sound(a, kind, px, pz, -vn);
    }

    private void sound(int body, int kind, double px, double pz, double force) {
        double at = step / (double) SUB;
        if (at - lastSound[body] < 1.5) return;
        lastSound[body] = at;
        hits.add(new Hit(at, kind, px, pz, force));
    }

    /** 자리 r 에 방향 n 으로 밀 때의 1 / 질량. */
    private double inv(int i, double rx, double ry, double rz, double nx, double ny, double nz) {
        double cx = ry * nz - rz * ny, cy = rz * nx - rx * nz, cz = rx * ny - ry * nx;
        if (i == 0) return 1 / MB + (cx * cx + cy * cy + cz * cz) / IB;
        double a = cx * ax[i] + cy * ay[i] + cz * az[i];
        return 1 / MP + (cx * cx + cy * cy + cz * cz - a * a) / IT + a * a / IA;
    }

    private void push(int i, double rx, double ry, double rz, double px, double py, double pz) {
        double m = i == 0 ? 1 / MB : 1 / MP;
        vx[i] += px * m;
        vy[i] += py * m;
        vz[i] += pz * m;
        double cx = ry * pz - rz * py, cy = rz * px - rx * pz, cz = rx * py - ry * px;
        if (i == 0) {
            wx[i] += cx / IB;
            wy[i] += cy / IB;
            wz[i] += cz / IB;
            return;
        }
        double a = cx * ax[i] + cy * ay[i] + cz * az[i], t = 1 / IT, s = a * (1 / IA - 1 / IT);
        wx[i] += cx * t + ax[i] * s;
        wy[i] += cy * t + ay[i] * s;
        wz[i] += cz * t + az[i] * s;
    }

    /** 핀의 자기 좌표 (축에서 u, 높이 h, 축에서 w) 를 세계로. */
    private double[] point(int i, double u, double h, double w, double[] out) {
        double[] r = q[i];
        double tx = 2 * (r[1] * w - r[2] * h), ty = 2 * (r[2] * u - r[0] * w), tz = 2 * (r[0] * h - r[1] * u);
        out[0] = x[i] + u + r[3] * tx + r[1] * tz - r[2] * ty;
        out[1] = y[i] + h + r[3] * ty + r[2] * tx - r[0] * tz;
        out[2] = z[i] + w + r[3] * tz + r[0] * ty - r[1] * tx;
        return out;
    }

    private final double[] tmp = new double[3];

    /** 구 하나(반지름 r)와 레인·거터·피트·벽. */
    private void ground(int i, double px, double py, double pz, double r, boolean flat) {
        double side = px < 0 ? -1 : 1, out = px * side;
        boolean over = out <= HALF && pz >= DECK_END, fell = py < -0.012 && !flat;
        if (over && fell) {
            // 레인보다 아래에서 안쪽으로 들어왔다: 레인의 옆면이나 끝에 막힌다
            double dx = HALF - out, dz = pz - DECK_END;
            if (dx < dz) contact(i, -1, px, py, pz, side, 0, 0, dx + r, 0.2, 0.3, -1);
            else contact(i, -1, px, py, pz, 0, 0, -1, dz + r, 0.2, 0.3, -1);
        } else {
            double floor = over ? 0 : pz >= DECK_END ? -GUTTER : -PIT_DEEP, pen = floor + r - py;
            if (pen > 0) contact(i, -1, px, py - r, pz, 0, 1, 0, pen, flat ? 0.05 : 0.32, pz < DECK_END ? 0.6 : 0.26, flat ? -1 : PIN_FLOOR);
        }
        if (flat) return;
        if (out + r > WALL) contact(i, -1, side * WALL, py, pz, -side, 0, 0, out + r - WALL, 0.45, 0.25, PIN_FLOOR);
        if (pz - r < BACK) contact(i, -1, px, py, BACK, 0, 0, 1, BACK - pz + r, 0.08, 0.5, -1);
    }

    private void collide() {
        contacts = 0;
        double[] a = new double[3], b = new double[3];
        for (int i = 1; i < 11; i++) {
            if (!on[i]) continue;
            // 공
            double dx = x[0] - x[i], dz = z[0] - z[i], dy = y[0] - y[i];
            if (dx * dx + dy * dy + dz * dz < 0.40 * 0.40) ballPin(i, a);
            for (int j = i + 1; j < 11; j++) {
                if (!on[j] || !awake[i] && !awake[j]) continue;
                double ex = x[i] - x[j], ey = y[i] - y[j], ez = z[i] - z[j];
                if (ex * ex + ey * ey + ez * ez < 0.45 * 0.45) pinPin(i, j, a, b);
            }
            if (!awake[i]) continue;
            for (double[] s : BALLS) {
                point(i, 0, s[0] - COM, 0, tmp);
                ground(i, tmp[0], tmp[1], tmp[2], s[1], false);
            }
            if (ay[i] > 0.6) for (double[] r : RIM) {
                point(i, r[0], -COM, r[1], tmp);
                ground(i, tmp[0], tmp[1], tmp[2], 0, true);
            }
        }
        // 공과 바닥
        double floor = pit ? -PIT_DEEP : gutter ? -GUTTER : 0, pen = floor + R - y[0];
        if (pen > -0.0005) contact(0, -1, x[0], y[0] - R, z[0], 0, 1, 0, pen, pit ? 0.1 : 0, 0, -1);
        if (z[0] - R < BACK) contact(0, -1, x[0], y[0], BACK, 0, 0, 1, BACK - z[0] + R, 0.05, 0.4, -1);
        if (x[0] > WALL - R || x[0] < R - WALL) contact(0, -1, x[0], y[0], z[0], x[0] > 0 ? -1 : 1, 0, 0, (x[0] > 0 ? x[0] : -x[0]) + R - WALL, 0.2, 0.2, -1);
    }

    private void ballPin(int i, double[] a) {
        double best = 0, bx = 0, by = 0, bz = 0, bd = 1, br = 0;
        for (double[] s : BALLS) {
            point(i, 0, s[0] - COM, 0, a);
            double dx = a[0] - x[0], dy = a[1] - y[0], dz = a[2] - z[0], d = Math.sqrt(dx * dx + dy * dy + dz * dz), p = R + s[1] - d;
            if (p > best && d > 1e-9) {
                best = p;
                bx = dx;
                by = dy;
                bz = dz;
                bd = d;
                br = s[1];
            }
        }
        if (best <= 0) return;
        wake(i);
        double nx = bx / bd, ny = by / bd, nz = bz / bd;
        contact(i, 0, x[0] + nx * R, y[0] + ny * R, z[0] + nz * R, nx, ny, nz, best, 0.68, 0.12, BALL_PIN);
    }

    private void pinPin(int i, int j, double[] a, double[] b) {
        double best = 0, bx = 0, by = 0, bz = 0, bd = 1, px = 0, py = 0, pz = 0;
        for (double[] s : BALLS) {
            point(i, 0, s[0] - COM, 0, a);
            for (double[] t : BALLS) {
                point(j, 0, t[0] - COM, 0, b);
                double dx = a[0] - b[0], dy = a[1] - b[1], dz = a[2] - b[2], r = s[1] + t[1], dd = dx * dx + dy * dy + dz * dz;
                if (dd >= r * r) continue;
                double d = Math.sqrt(dd), p = r - d;
                if (p <= best || d < 1e-9) continue;
                best = p;
                bx = dx;
                by = dy;
                bz = dz;
                bd = d;
                double k = t[1] / d;
                px = b[0] + dx * k;
                py = b[1] + dy * k;
                pz = b[2] + dz * k;
            }
        }
        if (best <= 0) return;
        wake(i);
        wake(j);
        contact(i, j, px, py, pz, bx / bd, by / bd, bz / bd, best, 0.62, 0.14, PIN_PIN);
    }

    private void wake(int i) {
        if (awake[i]) return;
        awake[i] = true;
        still[i] = 0;
    }

    private void solve() {
        for (int it = 0; it < 10; it++) for (int k = 0; k < contacts; k++) {
            int a = ca[k], b = cb[k];
            double[] e = c[k];
            double ux = vx[a] + wy[a] * e[2] - wz[a] * e[1], uy = vy[a] + wz[a] * e[0] - wx[a] * e[2], uz = vz[a] + wx[a] * e[1] - wy[a] * e[0];
            if (b >= 0) {
                ux -= vx[b] + wy[b] * e[5] - wz[b] * e[4];
                uy -= vy[b] + wz[b] * e[3] - wx[b] * e[5];
                uz -= vz[b] + wx[b] * e[4] - wy[b] * e[3];
            }
            double vn = ux * e[6] + uy * e[7] + uz * e[8], old = e[16], p = Math.max(0, old + (e[14] - vn) * e[12]), d = p - old;
            e[16] = p;
            double limit = e[15] * p, f = e[17] - (ux * e[9] + uy * e[10] + uz * e[11]) * e[13];
            f = f > limit ? limit : f < -limit ? -limit : f;
            double t = f - e[17];
            e[17] = f;
            double jx = e[6] * d + e[9] * t, jy = e[7] * d + e[10] * t, jz = e[8] * d + e[11] * t;
            if (jx == 0 && jy == 0 && jz == 0) continue;
            push(a, e[0], e[1], e[2], jx, jy, jz);
            if (b >= 0) push(b, e[3], e[4], e[5], -jx, -jy, -jz);
        }
    }

    private void ball() {
        if (!pit && z[0] < DECK_END) {
            pit = true;
            hits.add(new Hit(step / (double) SUB, PIT_IN, x[0], z[0], 1));
        }
        if (!gutter && !pit && (x[0] > HALF || x[0] < -HALF)) {
            gutter = true;
            hits.add(new Hit(step / (double) SUB, GUTTER_IN, x[0], z[0], 1));
        }
        if (gutter && !pit) {
            double to = (x[0] > 0 ? 1 : -1) * (HALF + WALL) / 2;
            vx[0] = (to - x[0]) * 7;
        } else if (!pit) vx[0] += spin * HOOK * grip(oil, z[0]) * DT;
        if (pit) {
            double k = 1 - 3.2 * DT;
            vx[0] *= k;
            vz[0] *= k;
        }
        // 구르는 모습 (움직임에는 영향을 주지 않는다)
        wx[0] = vz[0] / R;
        wz[0] = -vx[0] / R;
        wy[0] = -spin * 9;
    }

    public void tick() {
        if (doneAt >= 0) return;
        ball();
        for (int i = 0; i < 11; i++) if (on[i] && awake[i]) vy[i] -= G * DT;
        collide();
        solve();
        boolean moving = !pit;
        for (int i = 0; i < 11; i++) {
            if (!on[i] || !awake[i]) continue;
            x[i] += vx[i] * DT;
            y[i] += vy[i] * DT;
            z[i] += vz[i] * DT;
            turn(i);
            if (i == 0) continue;
            double v = vx[i] * vx[i] + vy[i] * vy[i] + vz[i] * vz[i], w = wx[i] * wx[i] + wy[i] * wy[i] + wz[i] * wz[i];
            double k = 1 - 0.35 * DT;
            wx[i] *= k;
            wy[i] *= k;
            wz[i] *= k;
            still[i] = v < 0.0025 && w < 0.12 ? still[i] + DT : 0;
            if (still[i] > 0.22) {
                awake[i] = false;
                vx[i] = vy[i] = vz[i] = wx[i] = wy[i] = wz[i] = 0;
            } else if (z[i] > DECK_END && (ay[i] > 0.35 || v > 0.10)) moving = true;   // 피트에 빠졌거나 누워서 거의 멈춘 핀은 기다리지 않는다
        }
        step++;
        if (pit && ++since >= 14 * SUB && !moving || step >= MAX_TICKS * SUB) doneAt = step;
    }

    private void turn(int i) {
        double[] r = q[i];
        double h = DT * 0.5, a = wx[i] * h, b = wy[i] * h, d = wz[i] * h;
        double nx = r[0] + a * r[3] + b * r[2] - d * r[1], ny = r[1] + b * r[3] + d * r[0] - a * r[2], nz = r[2] + d * r[3] + a * r[1] - b * r[0], nw = r[3] - a * r[0] - b * r[1] - d * r[2];
        double l = 1 / Math.sqrt(nx * nx + ny * ny + nz * nz + nw * nw);
        r[0] = nx * l;
        r[1] = ny * l;
        r[2] = nz * l;
        r[3] = nw * l;
        // 핀의 축 (자기 위쪽)
        ax[i] = 2 * (r[0] * r[1] - r[3] * r[2]);
        ay[i] = 1 - 2 * (r[0] * r[0] + r[2] * r[2]);
        az[i] = 2 * (r[1] * r[2] + r[3] * r[0]);
    }

    /** 시각 at(틱)까지 푼다. */
    public void advance(double at) {
        int to = (int) Math.min(at * SUB, MAX_TICKS * SUB);
        while (step < to && doneAt < 0) tick();
    }

    /** 끝까지 풀고 걸린 틱을 돌려준다. */
    public int finish() {
        while (doneAt < 0) tick();
        return (doneAt + SUB - 1) / SUB;
    }

    /** 이 핀이 레인 위에 서 있는지 (처음부터 없던 핀은 false). */
    public boolean stands(int pin) {
        int i = pin + 1;
        return on[i] && ay[i] > 0.93 && y[i] > COM - 0.02 && z[i] > DECK_END && x[i] < HALF && x[i] > -HALF;
    }

    public int standing() {
        int m = 0;
        for (int i = 0; i < PINS; i++) if (stands(i)) m |= 1 << i;
        return m;
    }

    /** 아직 한 번도 건드려지지 않은 핀인지 (제자리에 그대로 그린다). */
    public boolean untouched(int pin) {
        return ay[pin + 1] == 1 && z[pin + 1] > DECK_END;
    }
}
