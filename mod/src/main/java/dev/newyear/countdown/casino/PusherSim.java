package dev.newyear.countdown.casino;

import java.util.Arrays;
import java.util.Random;

/**
 * 칩 밀어내기 기계 속 칩 더미의 움직임 (순수 계산, 서버와 클라이언트가 똑같이 돌린다).
 *
 * <p>칩은 받침이 되는 판(움직이는 판 위 · 앞쪽 바닥)과 층을 가진 둥근 원판이다. 한 틱마다 판이 앞뒤로 움직이고, 뒷벽이 판 위의 칩을 긁어 앞으로
 * 떨어뜨리고, 판의 앞면이 바닥의 칩을 밀고, 같은 층에서 겹친 칩끼리 밀어낸다. 위층의 칩은 아래층을 따라가다 받칠 칩이 없어지면 한 층 내려앉는다.
 * 앞 끝을 넘으면 떨어져 나오고, 앞쪽 양옆의 틈으로 빠지면 기계가 갖는다.</p>
 *
 * <p>모두 float 와 정해진 차례로만 계산하므로, 같은 상태와 같은 투입에서 시작하면 어느 컴퓨터에서나 결과가 같다.
 * 좌표는 기계 로컬 (블록): x 오른쪽, z 앞쪽.</p>
 */
public final class PusherSim {
    /** 칩의 반지름·두께. */
    public static final float R = 0.05f, T = 0.016f;
    /** 안쪽 반폭, 뒷벽, 앞 끝, 양옆 틈이 시작하는 곳. */
    public static final float W = 0.38f, BACK = -1.14f, EDGE = 0.22f, GUTTER = 0.02f;
    /** 판 앞면이 오가는 가운데와 폭, 한 번 오가는 틱. */
    public static final float MID = -0.50f, SWING = 0.12f;
    public static final int PERIOD = 64;
    /** 칩이 떨어지는 줄 (뒤쪽), 넣은 뒤 판에 닿을 때까지. */
    public static final float CHUTE = -0.98f;
    public static final int DROP_TICKS = 8;
    public static final int MAX = 260, LAYERS = 4, SHELF = 0, FLOOR = 1;
    private static final float TOUCH = 2 * R, HOLD = 1.5f * R, SLACK = 0.0006f;
    private static final float[] FACE = new float[PERIOD];

    static {
        for (int i = 0; i < PERIOD; i++) FACE[i] = (float) (MID - SWING * StrictMath.cos(2 * Math.PI * i / PERIOD));
    }

    /** 한 칩이 기계를 떠난 일: 앞으로 떨어졌거나(won) 옆 틈으로 빠졌다. */
    public interface Out {
        void left(int kind, float x, float z, float y, boolean won);
    }

    public int n;
    /** 판 위의 칩은 z 를 판 앞면에서 잰다. */
    public final float[] x = new float[MAX], z = new float[MAX], y = new float[MAX];
    public final byte[] on = new byte[MAX], layer = new byte[MAX], kind = new byte[MAX];
    /** 그릴 때의 돌아간 각 (0..3, 22.5° 씩). */
    public final byte[] spin = new byte[MAX];
    /** 아직 떨어지는 중인 칩: 닿을 시각, 자리, 종류. */
    public int queued;
    public final long[] dropAt = new long[16];
    public final float[] dropX = new float[16];
    public final byte[] dropKind = new byte[16];
    public long tick;
    /** 마지막으로 무언가 눈에 띄게 움직인 틱. */
    public long moved;

    private final float[] wz = new float[MAX], ox = new float[MAX], oz = new float[MAX];
    private int[] pairs = new int[4096];

    public static float face(long tick) {
        return FACE[Math.floorMod(tick, PERIOD)];
    }

    /** 소수 틱의 판 앞면 (그리기용). */
    public static double face(double tick) {
        return MID - SWING * Math.cos(2 * Math.PI * tick / PERIOD);
    }

    public boolean asleep() {
        return queued == 0 && tick - moved > 2 * PERIOD;
    }

    public boolean drop(long at, float px, int k) {
        if (queued >= dropAt.length || n + queued >= MAX - 1) return false;
        dropAt[queued] = at;
        dropX[queued] = Math.max(-W + R, Math.min(W - R, px));
        dropKind[queued++] = (byte) k;
        moved = Math.max(moved, tick);
        return true;
    }

    /** 처음 칩을 놓을 때 쓴다 (판 위면 pz 는 판 앞면에서 잰 자리). */
    public void put(int surface, float px, float pz, int lay, int k) {
        if (n >= MAX) return;
        x[n] = px;
        z[n] = pz;
        on[n] = (byte) surface;
        layer[n] = (byte) lay;
        y[n] = lay * T;
        spin[n] = (byte) (Float.floatToRawIntBits(px * 7.3f) >> 9 & 3);
        kind[n++] = (byte) k;
    }

    /** 이 상태를 o 와 똑같이. */
    public void copy(PusherSim o) {
        n = o.n;
        System.arraycopy(o.x, 0, x, 0, n);
        System.arraycopy(o.z, 0, z, 0, n);
        System.arraycopy(o.y, 0, y, 0, n);
        System.arraycopy(o.on, 0, on, 0, n);
        System.arraycopy(o.layer, 0, layer, 0, n);
        System.arraycopy(o.kind, 0, kind, 0, n);
        System.arraycopy(o.spin, 0, spin, 0, n);
        queued = o.queued;
        System.arraycopy(o.dropAt, 0, dropAt, 0, queued);
        System.arraycopy(o.dropX, 0, dropX, 0, queued);
        System.arraycopy(o.dropKind, 0, dropKind, 0, queued);
        tick = o.tick;
        moved = o.moved;
        still();
    }

    /** 바로 앞 틱의 자리를 지금 자리로 둔다 (불러온 뒤, 건너뛴 뒤). */
    public void still() {
        float p = face(tick);
        for (int i = 0; i < n; i++) {
            ox[i] = x[i];
            oz[i] = wz[i] = on[i] == SHELF ? z[i] + p : z[i];
        }
    }

    /** 그릴 자리: 바로 앞 틱과 지금 틱 사이 (partial 0..1). 판 위에서 쉬는 칩은 판(plate = 판 앞면)을 따라간다. */
    public double drawX(int i, double partial) {
        return ox[i] + (x[i] - ox[i]) * partial;
    }

    public double drawZ(int i, double partial, double plate) {
        return on[i] == SHELF && asleep() ? z[i] + plate : oz[i] + (wz[i] - oz[i]) * partial;
    }

    /** now 까지 한 틱씩. 잠들어 있던 동안은 건너뛴다. */
    public void advance(long now, Out out) {
        if (asleep()) {
            long idle = tick - moved;
            tick = now;
            moved = now - idle;
            still();
            return;
        }
        while (tick < now) {
            step(out);
            if (asleep() && tick < now) {
                advance(now, out);
                return;
            }
        }
    }

    /** 새 기계: 여러 번 넣어 본 것처럼 쌓인 더미 (다이아 셋, 네더라이트 하나가 섞여 있다). */
    static void fill(PusherSim s, Random r) {
        long t = 0;
        for (int i = 0; i < 230; i++) {
            int kind = i == 150 || i == 185 || i == 212 ? 1 : i == 200 ? 2 : 0;
            s.drop(t + DROP_TICKS, (float) ((r.nextDouble() * 2 - 1) * 0.3), kind);
            s.advance(t += 9, (k, x, z, y, w) -> {});
        }
        while (!s.asleep()) s.advance(++t, (k, x, z, y, w) -> {});
    }

    private void step(Out out) {
        float before = face(tick), p = face(++tick);
        for (int q = 0; q < queued; ) {
            if (dropAt[q] > tick) {
                q++;
                continue;
            }
            land(dropX[q], CHUTE, SHELF, dropKind[q], p, 0.02f);
            queued--;
            for (int k = q; k < queued; k++) {
                dropAt[k] = dropAt[k + 1];
                dropX[k] = dropX[k + 1];
                dropKind[k] = dropKind[k + 1];
            }
            moved = tick;
        }
        for (int i = 0; i < n; i++) {
            ox[i] = x[i];
            wz[i] = on[i] == SHELF ? z[i] + p : z[i];
            oz[i] = on[i] == SHELF ? z[i] + p : z[i];
        }
        for (int s = SHELF; s <= FLOOR; s++) for (int l = 0; l < LAYERS; l++) {
            if (l > 0) carry(s, l);
            solve(s, l, p);
        }
        settle(p);
        for (int i = 0; i < n; i++) {
            float ground = layer[i] * T;
            if (y[i] > ground) y[i] = Math.max(ground, y[i] - 0.02f);
            if (Math.abs(x[i] - ox[i]) + Math.abs(wz[i] - oz[i]) > 0.0015f || y[i] > ground) moved = tick;
        }
        // 떠나는 칩: 앞 끝, 앞쪽 양옆의 틈
        for (int i = n - 1; i >= 0; i--) {
            boolean won = on[i] == FLOOR && wz[i] > EDGE, side = on[i] == FLOOR && !won && wz[i] > GUTTER && Math.abs(x[i]) > W;
            if (won || side) {
                out.left(kind[i], x[i], wz[i], y[i], won);
                remove(i);
                moved = tick;
            }
        }
        for (int i = 0; i < n; i++) z[i] = on[i] == SHELF ? wz[i] - p : wz[i];
    }

    /** (px, pz) 에 떨어진 칩을 받치는 가장 높은 칩 위에 놓는다. */
    private void land(float px, float pz, int surface, int k, float p, float up) {
        int top = -1;
        for (int i = 0; i < n; i++) {
            if (on[i] != surface) continue;
            float iz = surface == SHELF ? z[i] + p : wz[i], dx = x[i] - px, dz = iz - pz;
            if (dx * dx + dz * dz < HOLD * HOLD) top = Math.max(top, layer[i]);
        }
        put(surface, px, surface == SHELF ? pz - p : pz, Math.min(LAYERS - 1, top + 1), k);
        y[n - 1] += up;
        wz[n - 1] = pz;
    }

    /** 위층 칩은 받치는 칩들이 움직인 만큼 따라간다. */
    private void carry(int s, int l) {
        for (int i = 0; i < n; i++) {
            if (on[i] != s || layer[i] != l) continue;
            float sx = 0, sz = 0;
            int c = 0;
            for (int j = 0; j < n; j++) {
                if (on[j] != s || layer[j] != l - 1) continue;
                float dx = ox[j] - ox[i], dz = oz[j] - oz[i];
                if (dx * dx + dz * dz < HOLD * HOLD) {
                    sx += x[j] - ox[j];
                    sz += wz[j] - oz[j];
                    c++;
                }
            }
            if (c > 0) {
                x[i] += sx / c;
                wz[i] += sz / c;
            }
        }
    }

    private void bound(int i, int s, float p) {
        if (s == SHELF) {
            if (wz[i] < BACK + R) wz[i] = BACK + R;
            if (x[i] > W - R) x[i] = W - R;
            if (x[i] < R - W) x[i] = R - W;
            return;
        }
        if (wz[i] < p + R) wz[i] = p + R;
        if (wz[i] < GUTTER) {
            if (x[i] > W - R) x[i] = W - R;
            if (x[i] < R - W) x[i] = R - W;
        }
    }

    private void solve(int s, int l, float p) {
        int m = 0;
        for (int i = 0; i < n; i++) {
            if (on[i] != s || layer[i] != l) continue;
            bound(i, s, p);
            for (int j = i + 1; j < n; j++) {
                if (on[j] != s || layer[j] != l) continue;
                float dx = x[j] - x[i], dz = wz[j] - wz[i];
                if (dx * dx + dz * dz > 1.7f * TOUCH * TOUCH) continue;
                if (m + 2 > pairs.length) pairs = Arrays.copyOf(pairs, pairs.length * 2);
                pairs[m++] = i;
                pairs[m++] = j;
            }
        }
        for (int it = 0; it < 14; it++) {
            boolean any = false;
            for (int k = 0; k < m; k += 2) {
                int i = pairs[k], j = pairs[k + 1];
                float dx = x[j] - x[i], dz = wz[j] - wz[i], d2 = dx * dx + dz * dz;
                if (d2 >= (TOUCH - SLACK) * (TOUCH - SLACK)) continue;
                float d = (float) Math.sqrt(d2);
                if (d < 1e-4f) {
                    dx = 0;
                    dz = 1e-4f;
                    d = 1e-4f;
                }
                float push = (TOUCH - SLACK * 0.5f - d) * 0.5f / d;
                x[i] -= dx * push;
                wz[i] -= dz * push;
                x[j] += dx * push;
                wz[j] += dz * push;
                bound(i, s, p);
                bound(j, s, p);
                any = true;
            }
            if (!any) break;
        }
    }

    /** 판 끝을 넘은 칩은 바닥으로, 받침을 잃은 칩은 한 층 아래로. */
    private void settle(float p) {
        for (int i = 0; i < n; i++) {
            if (on[i] == SHELF && wz[i] > p + 0.004f) {
                float px = x[i], pz = Math.max(wz[i], p + R * 0.7f);
                int k = kind[i];
                float up = 0.05f;
                remove(i);
                land(px, pz, FLOOR, k, p, up);
                ox[n - 1] = px;
                oz[n - 1] = pz;
                moved = tick;
                i--;
            }
        }
        for (int i = 0; i < n; i++) {
            if (layer[i] == 0) continue;
            boolean held = false;
            for (int j = 0; j < n && !held; j++) {
                if (on[j] != on[i] || layer[j] != layer[i] - 1) continue;
                float dx = x[j] - x[i], dz = wz[j] - wz[i];
                held = dx * dx + dz * dz < HOLD * HOLD;
            }
            if (!held) layer[i]--;
        }
    }

    private void remove(int i) {
        n--;
        x[i] = x[n];
        z[i] = z[n];
        y[i] = y[n];
        on[i] = on[n];
        layer[i] = layer[n];
        kind[i] = kind[n];
        spin[i] = spin[n];
        wz[i] = wz[n];
        ox[i] = ox[n];
        oz[i] = oz[n];
    }
}
