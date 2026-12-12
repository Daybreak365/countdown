package dev.newyear.countdown.client.fireworks;

/**
 * 그림자 광선을 쏠 곳(그림자 자리)을 프레임 사이에 이어 간다.
 *
 * <p>매 프레임 처음부터 고르면 새 포탄이 터질 때마다 그림자가 한꺼번에 순간이동한다: 자리 하나(최고)는 빛들의 가운데가
 * 새 빛 쪽으로 확 쏠리고, 자리 넷(광선 추적)은 순위가 바뀌며 자리가 뒤섞인다. 그래서
 * <ul>
 *   <li>자리는 한 빛(세계 위치)에 붙어, 그 빛이 살아 있는 동안 따라간다 (올라가는 발사 불빛처럼 움직이는 빛도).</li>
 *   <li>새 빛은 빈 자리에 들어가고, 빈 자리가 없으면 자리 주인보다 {@link #GAIN} 배 넘게 셀 때만 가장 약한 자리를 빼앗는다.</li>
 *   <li>자리의 과녁이 바뀌면 그 자리를 쓰던 빛들의 그림자가 튀지 않도록, 이전 과녁의 그림자를 {@link #FADE} 초 동안 겹쳐
 *       그리며 사라지게 한다 (그동안만 광선이 하나 더 든다).</li>
 *   <li>빛마다 묶이는 자리도 지난 프레임 것을 이어 쓴다: 다른 자리가 방향이 충분히 더 가까울 때만 옮긴다.</li>
 * </ul>
 * 위치는 모두 세계 좌표다.
 */
final class FwShadowSlots {
    static final int MAX = 4;
    /** 빈 자리가 없을 때 새 빛이 자리를 빼앗으려면 가장 약한 자리 주인보다 이만큼 세야 한다. */
    static final float GAIN = 1.6f;
    /** 이전 과녁의 그림자가 사라지는 시간(초). */
    static final float FADE = 0.3f;
    /** 같은 빛으로 볼 거리(블록): 한 프레임에 움직이는 발사 불빛도 따라갈 만큼. */
    private static final double MATCH = 6.0;
    /** 묶인 자리를 옮기려면 새 자리가 방향(cos)으로 이만큼 더 가까워야 한다. */
    private static final float REBIND = 0.08f;
    private static final int MAX_LIGHTS = 64;

    private int slots;
    /** 자리별 과녁(세계). has: 과녁이 있음, live: 주인 빛이 살아 있음. */
    final double[] tx = new double[MAX], ty = new double[MAX], tz = new double[MAX];
    final boolean[] has = new boolean[MAX];
    private final boolean[] live = new boolean[MAX];
    /** 자리별 이전 과녁(세계)과 그 그림자를 겹쳐 그릴 몫(1 → 0). */
    final double[] px = new double[MAX], py = new double[MAX], pz = new double[MAX];
    final float[] fade = new float[MAX];
    private final int[] owner = new int[MAX];
    private final int[] used = new int[MAX];

    /** 이번 프레임 빛마다 묶인 자리. */
    final int[] bind = new int[MAX_LIGHTS];
    private final boolean[] taken = new boolean[MAX_LIGHTS];

    /** 지난 프레임 빛 위치와 묶인 자리 (빛을 위치로 이어 본다). */
    private final double[] lastX = new double[MAX_LIGHTS], lastY = new double[MAX_LIGHTS], lastZ = new double[MAX_LIGHTS];
    private final int[] lastBind = new int[MAX_LIGHTS];
    private int lastN;

    int slots() {
        return slots;
    }

    void reset() {
        for (int k = 0; k < MAX; k++) {
            has[k] = false;
            live[k] = false;
            fade[k] = 0;
            used[k] = 0;
        }
        lastN = 0;
    }

    /**
     * @param want  쓸 자리 수 (0..4)
     * @param n     빛 수. 빛 i 의 위치는 (x[i], y[i], z[i]), 세기 점수는 score[i] — 점수가 큰 순서로 넘긴다.
     * @param camX  카메라 위치 (묶을 자리를 방향으로 고를 때)
     * @param dt    지난 프레임부터 흐른 시간(초)
     */
    void update(int want, int n, double[] x, double[] y, double[] z, float[] score, double camX, double camY, double camZ, float dt) {
        want = Math.max(0, Math.min(MAX, want));
        n = Math.min(n, MAX_LIGHTS);
        if (want != slots) {
            slots = want;
            reset();
        }
        float step = dt > 0 ? Math.min(1f, dt / FADE) : 0f;
        for (int k = 0; k < MAX; k++) fade[k] = Math.max(0f, fade[k] - step);
        if (slots == 0) {
            lastN = 0;
            return;
        }

        // 1. 살아 있던 자리는 가장 가까운 빛을 이어 따라간다 (없으면 주인이 사라진 것: 과녁은 그대로 두고 비운다)
        for (int i = 0; i < n; i++) taken[i] = false;
        for (int k = 0; k < slots; k++) {
            owner[k] = -1;
            if (!live[k]) continue;
            int best = -1;
            double bestD = MATCH * MATCH;
            for (int i = 0; i < n; i++) {
                if (taken[i]) continue;
                double dx = x[i] - tx[k], dy = y[i] - ty[k], dz = z[i] - tz[k];
                double d = dx * dx + dy * dy + dz * dz;
                if (d < bestD) {
                    bestD = d;
                    best = i;
                }
            }
            if (best >= 0) {
                owner[k] = best;
                taken[best] = true;
                tx[k] = x[best];
                ty[k] = y[best];
                tz[k] = z[best];
            } else {
                live[k] = false;
            }
        }

        // 2. 주인 없는 센 빛: 빈 자리에, 없으면 충분히 약한 자리를 빼앗는다 (점수 큰 순서)
        for (int i = 0; i < n; i++) {
            if (taken[i]) continue;
            int k = -1;
            for (int s = 0; s < slots; s++) {
                if (!live[s]) {
                    k = s;
                    break;
                }
            }
            if (k < 0) {
                int weak = -1;
                for (int s = 0; s < slots; s++) {
                    if (weak < 0 || score[owner[s]] < score[owner[weak]]) weak = s;
                }
                if (score[i] <= GAIN * score[owner[weak]]) break;   // 뒤의 빛은 더 약하다
                k = weak;
            }
            retarget(k, x[i], y[i], z[i]);
            live[k] = true;
            owner[k] = i;
            taken[i] = true;
        }

        // 3. 빛마다 자리에 묶는다: 주인이면 제 자리, 아니면 카메라에서 본 방향이 가까운 자리 (지난 묶음을 되도록 이어서)
        for (int k = 0; k < MAX; k++) used[k] = 0;
        for (int i = 0; i < n; i++) {
            int mine = -1;
            for (int k = 0; k < slots; k++) {
                if (owner[k] == i) {
                    mine = k;
                    break;
                }
            }
            if (mine < 0) {
                double lx = x[i] - camX, ly = y[i] - camY, lz = z[i] - camZ;
                double ll = Math.sqrt(lx * lx + ly * ly + lz * lz) + 1e-4;
                int best = -1;
                double bestCos = -2;
                for (int k = 0; k < slots; k++) {
                    if (!has[k]) continue;
                    double c = cosTo(k, lx, ly, lz, ll, camX, camY, camZ);
                    if (c > bestCos) {
                        bestCos = c;
                        best = k;
                    }
                }
                int prev = lastBindOf(x[i], y[i], z[i]);
                if (prev >= 0 && prev < slots && has[prev] && cosTo(prev, lx, ly, lz, ll, camX, camY, camZ) >= bestCos - REBIND) best = prev;
                mine = Math.max(best, 0);
            }
            bind[i] = mine;
            used[mine]++;
        }

        lastN = n;
        for (int i = 0; i < n; i++) {
            lastX[i] = x[i];
            lastY[i] = y[i];
            lastZ[i] = z[i];
            lastBind[i] = bind[i];
        }
    }

    /** 자리 k 의 과녁을 옮긴다. 그 자리를 쓰던 빛이 있었으면 이전 과녁의 그림자를 겹쳐 그리며 사라지게 한다. */
    private void retarget(int k, double x, double y, double z) {
        if (has[k] && used[k] > 0) {
            px[k] = tx[k];
            py[k] = ty[k];
            pz[k] = tz[k];
            fade[k] = 1f;
        } else {
            fade[k] = 0f;
        }
        tx[k] = x;
        ty[k] = y;
        tz[k] = z;
        has[k] = true;
    }

    private double cosTo(int k, double lx, double ly, double lz, double ll, double camX, double camY, double camZ) {
        double sx = tx[k] - camX, sy = ty[k] - camY, sz = tz[k] - camZ;
        double sl = Math.sqrt(sx * sx + sy * sy + sz * sz) + 1e-4;
        return (lx * sx + ly * sy + lz * sz) / (ll * sl);
    }

    private int lastBindOf(double x, double y, double z) {
        int best = -1;
        double bestD = MATCH * MATCH;
        for (int i = 0; i < lastN; i++) {
            double dx = x - lastX[i], dy = y - lastY[i], dz = z - lastZ[i];
            double d = dx * dx + dy * dy + dz * dz;
            if (d < bestD) {
                bestD = d;
                best = lastBind[i];
            }
        }
        return best;
    }
}
