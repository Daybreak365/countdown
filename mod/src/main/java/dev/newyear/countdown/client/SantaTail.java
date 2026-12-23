package dev.newyear.countdown.client;

import org.joml.Matrix3f;
import org.joml.Matrix3fc;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 산타 모자의 늘어진 꼬리 (순수 계산). 자리는 모자 좌표: 머리 회전축이 원점, 한 칸이 머리의 1/8 (픽셀), +y 위, +z 얼굴 쪽.
 * 꼬리는 마디 여덟의 사슬이다. 앞의 둘은 머리에 붙어 있고, 나머지는 타고난 모양으로 돌아가려 하면서 무게와 움직임에 늦게 따라온다.
 */
final class SantaTail {
    /** 가만히 서 있을 때의 마디 {x, y, z, 굵기}. 마지막은 방울의 가운데. */
    static final float[][] REST = {
            {0.4f, 11.5f, -0.3f, 3.00f}, {1.5f, 13.0f, -0.6f, 2.65f}, {3.2f, 13.9f, -0.9f, 2.32f}, {5.2f, 13.7f, -1.2f, 2.00f},
            {7.0f, 12.5f, -1.4f, 1.70f}, {8.3f, 10.8f, -1.5f, 1.40f}, {9.1f, 8.9f, -1.5f, 1.12f}, {9.4f, 7.0f, -1.45f, 0.85f}};
    static final int N = REST.length, FIXED = 2;
    /** 방울이 머리와 테에 닿지 않게 두는 거리. */
    static final float POM = 2.1f;
    /** 마디마다 돌아가려는 힘(1/초²)과 움직임이 잦아드는 빠르기(1/초). 끝으로 갈수록 헐겁다. */
    private static final float[] STIFF = {0, 0, 900, 520, 320, 210, 150, 115}, DAMP = {0, 0, 16, 12, 9, 7, 5.5f, 4.5f};
    /** 무게 (픽셀/초²), 몸과 머리의 움직임을 그대로 따라가는 비율. */
    private static final float WEIGHT = 420, CARRY = 0.72f, TURN = 0.55f;
    private static final float STEP = 1 / 90f;

    /** 마디의 자리와 빠르기: 월드 방향의 축, 머리 회전축이 원점. */
    private final Vector3f[] p = new Vector3f[N], v = new Vector3f[N];
    private final Quaternionf turned = new Quaternionf();
    private double time = Double.NaN, px, py, pz;

    SantaTail() {
        for (int i = 0; i < N; i++) {
            p[i] = new Vector3f();
            v[i] = new Vector3f();
        }
    }

    private static Vector3f rest(int i) {
        return new Vector3f(REST[i][0], REST[i][1], REST[i][2]);
    }

    /** 움직임을 셈하지 않는 모습 (아이템, 인벤토리 속 사람). down = 모자 좌표로 본 아래쪽. */
    static Vector3f[] still(Vector3f down) {
        Vector3f[] out = new Vector3f[N];
        for (int i = 0; i < N; i++) {
            out[i] = rest(i);
            if (i >= FIXED) out[i].add(new Vector3f(down).add(0, 1, 0).mul(WEIGHT / STIFF[i]));
        }
        for (int k = 0; k < 6; k++) constrain(out, null);
        return out;
    }

    /**
     * 시각 t(초)까지 움직인다. (x y z) = 몸의 자리(픽셀), r = 모자 좌표를 월드 방향으로 돌리는 회전. 돌려주는 것은 모자 좌표의 마디들.
     */
    Vector3f[] move(double t, double x, double y, double z, Matrix3fc r) {
        double dt = t - time;
        Quaternionf q = new Quaternionf().setFromNormalized(r);
        float mx = (float) (x - px), my = (float) (y - py), mz = (float) (z - pz);
        if (!(dt >= 0 && dt < 1) || mx * mx + my * my + mz * mz > 80 * 80) {
            Vector3f[] s = still(new Matrix3f(r).transpose().transform(new Vector3f(0, -1, 0)));
            for (int i = 0; i < N; i++) {
                r.transform(s[i], p[i]);
                v[i].zero();
            }
        } else if (dt > 0) {
            // 몸이 옮겨 가고 고개가 돌아간 만큼 조금 뒤처진다
            Quaternionf part = new Quaternionf().slerp(new Quaternionf(q).mul(new Quaternionf(turned).conjugate()), TURN);
            for (int i = FIXED; i < N; i++) {
                part.transform(p[i]);
                part.transform(v[i]);
                p[i].sub(mx * (1 - CARRY), my * (1 - CARRY), mz * (1 - CARRY));
            }
            int n = Math.max(1, (int) Math.ceil(dt / STEP));
            float h = (float) (dt / n);
            Vector3f[] goal = new Vector3f[N], old = new Vector3f[N];
            // 타고난 모양은 똑바로 선 채 무게를 이미 받은 것이므로, 기울어진 만큼의 차이만 더한다
            Vector3f lean = r.transform(new Vector3f(0, 1, 0)).add(0, -1, 0).mul(WEIGHT);
            for (int i = 0; i < N; i++) goal[i] = r.transform(rest(i));
            for (int k = 0; k < n; k++) {
                float breeze = (float) Math.sin((time + k * h) * 1.7) * 14;
                for (int i = 0; i < N; i++) {
                    if (i < FIXED) {
                        p[i].set(goal[i]);
                        old[i] = p[i];
                        continue;
                    }
                    old[i] = new Vector3f(p[i]);
                    v[i].add(new Vector3f(goal[i]).sub(p[i]).mul(STIFF[i]).add(lean).add(breeze, 0, breeze * 0.6f).mul(h)).mul((float) Math.exp(-DAMP[i] * h));
                    p[i].fma(h, v[i]);
                }
                constrain(p, r);
                for (int i = FIXED; i < N; i++) v[i].set(p[i]).sub(old[i]).div(h);
            }
        }
        time = t;
        px = x;
        py = y;
        pz = z;
        turned.set(q);
        Vector3f[] out = new Vector3f[N];
        Matrix3f back = new Matrix3f(r).transpose();
        for (int i = 0; i < N; i++) out[i] = i < FIXED ? rest(i) : back.transform(p[i], new Vector3f());
        return out;
    }

    /** 마디 사이의 길이를 지키고, 머리와 털 테 속으로 들어가지 않게 민다. r = null 이면 이미 모자 좌표. */
    private static void constrain(Vector3f[] p, Matrix3fc r) {
        for (int k = 0; k < 3; k++) for (int i = FIXED; i < N; i++) {
            float want = rest(i).distance(rest(i - 1));
            Vector3f d = new Vector3f(p[i]).sub(p[i - 1]);
            float len = Math.max(1e-3f, d.length()), pull = (len - want) / len;
            if (i > FIXED) {
                p[i - 1].fma(pull * 0.35f, d);
                p[i].fma(-pull * 0.65f, d);
            } else p[i].fma(-pull, d);
        }
        Matrix3f back = r == null ? null : new Matrix3f(r).transpose();
        for (int i = FIXED + 1; i < N; i++) {
            Vector3f q = back == null ? p[i] : back.transform(new Vector3f(p[i]));
            if (push(q, i == N - 1 ? POM : REST[i][3]) && r != null) r.transform(q, p[i]);
        }
    }

    /** 굵기 rad 인 마디를 머리(테 포함) 밖으로 민다. */
    static boolean push(Vector3f q, float rad) {
        float top = 8.9f + rad * 0.7f, side = (q.y > 3.6f ? 6.7f : 4.8f) + rad;
        if (q.y >= top || q.y < -1) return false;
        float ax = Math.abs(q.x), az = Math.abs(q.z);
        if (ax >= side || az >= side) return false;
        float up = top - q.y, ox = side - ax, oz = side - az;
        if (up <= ox && up <= oz) q.y = top;
        else if (ox <= oz) q.x = Math.copySign(side, q.x);
        else q.z = Math.copySign(side, q.z);
        return true;
    }
}
