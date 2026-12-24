package dev.newyear.countdown.client.cigar;

import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * 손 하나의 뼈대. 관절각(굽힘·벌림)에서 뼈 25개를 셈하고, 물건 표면에 손끝이 닿도록 손가락을 푼다.
 * 좌표는 손목 관절 기준(바인드 자세), 미터. 왼손은 오른손을 거울에 비춘 것이다.
 */
final class Hand {
    /** 관절각 묶음 (라디안): 손가락 넷 × {뿌리 굽힘, 벌림, 가운데 굽힘, 끝 굽힘}, 엄지 {뿌리 굽힘, 벌림, 비틂, 가운데, 끝}. */
    static final int N = 21;

    static float[] pose(double... deg) {
        float[] p = new float[N];
        for (int i = 0; i < N; i++) p[i] = (float) Math.toRadians(deg[i]);
        return p;
    }

    //                                       검지              중지              약지              새끼              엄지
    static final float[] RELAX = pose(16, 2, 26, 14, 20, 0, 32, 17, 25, -2, 37, 19, 30, -5, 38, 20, 8, 12, 0, 12, 14);
    /** 시가를 검지·중지로 얹어 쥐고 엄지로 받친다. */
    static final float[] CIGAR = pose(38, 5, 47, 20, 42, 0, 50, 24, 52, -3, 62, 34, 58, -8, 66, 36, 22, 20, 24, 16, 18);
    /** 라이터를 쥔다 (엄지는 위에서 뚜껑·바퀴를 민다). */
    static final float[] LIGHTER = pose(52, 2, 62, 34, 58, 0, 66, 36, 62, -2, 68, 38, 64, -5, 68, 40, 20, 34, 10, 30, 34);
    static final float[] LIGHTER_UP = pose(52, 2, 62, 34, 58, 0, 66, 36, 62, -2, 68, 38, 64, -5, 68, 40, 6, 42, 0, 4, 6);
    /** 가위(커터): 엄지와 중지로 양 날개를 쥔다. */
    static final float[] CUTTER = pose(2, 12, 24, 12, 40, 0, 44, 20, 58, -3, 60, 30, 62, -8, 60, 30, 18, 30, 26, 12, 10);
    /** 상자·담뱃갑을 받쳐 든다. */
    static final float[] CUP = pose(30, 7, 34, 18, 30, 1, 36, 20, 31, -4, 36, 20, 34, -10, 36, 20, 16, 36, 6, 14, 16);
    static final float[] PINCH = pose(46, 3, 44, 22, 44, 0, 46, 24, 40, -4, 44, 22, 38, -9, 42, 22, 26, 18, 34, 18, 20);
    static final float[] OPEN = pose(6, 5, 10, 6, 5, 0, 11, 6, 7, -5, 12, 7, 10, -12, 13, 8, 2, 22, 0, 4, 4);
    /** 검지로 재를 톡 친다. */
    static final float[] TAP = pose(12, 5, 22, 10, 42, 0, 50, 24, 52, -3, 62, 34, 58, -8, 66, 36, 22, 20, 24, 16, 18);

    static final float[] MIN = pose(-15, -18, 0, 0, -15, -12, 0, 0, -15, -14, 0, 0, -15, -20, 0, 0, -12, -5, -20, -8, -12);
    static final float[] MAX = pose(88, 18, 108, 72, 90, 12, 110, 74, 90, 12, 110, 74, 90, 14, 105, 74, 48, 58, 55, 58, 78);

    static final float R_FINGER = 0.0078f, R_THUMB = 0.0098f;

    final Mesh mesh = Mesh.get("hand");
    private final Matrix4f[] local = new Matrix4f[25], inv = new Matrix4f[25];
    final Matrix4f[] pose = new Matrix4f[25];
    private final float[] len = new float[25];
    static final int[] PARENT = new int[25];

    static {
        for (int i = 0; i < 25; i++) PARENT[i] = i == 0 ? -1 : i == 1 || i % 5 == 0 ? 0 : i - 1;
    }

    Hand() {
        for (int i = 0; i < 25; i++) {
            Matrix4f b = mesh.joints[i].bind();
            inv[i] = new Matrix4f(b).invert();
            local[i] = i == 0 ? new Matrix4f() : new Matrix4f(mesh.joints[PARENT[i]].bind()).invert().mul(b);
            pose[i] = new Matrix4f();
        }
        for (int i = 1; i < 24; i++) if (i != 4 && i % 5 != 4) len[i] = at(mesh.joints[i].bind()).distance(at(mesh.joints[i + 1].bind()));
        apply(RELAX);
    }

    static Vector3f at(Matrix4f m) {
        return m.getTranslation(new Vector3f());
    }

    /** 관절각을 적용한다. 결과 pose[i] 는 손목 좌표(-Z 손끝, +Y 손등, +X 는 오른손의 새끼 쪽)에서 본 관절. */
    void apply(float[] a) {
        pose[0].identity();
        for (int f = 0; f < 5; f++) {
            int base = f == 0 ? 1 : f * 5;
            for (int k = 0; k < (f == 0 ? 4 : 5); k++) {
                int i = base + k;
                Matrix4f m = pose[i].set(pose[PARENT[i]]).mul(local[i]);
                if (f == 0) {
                    if (k == 0) m.rotateY(-a[17]).rotateZ(-a[18]).rotateX(-a[16]);
                    else if (k == 1) m.rotateX(-a[19]);
                    else if (k == 2) m.rotateX(-a[20]);
                } else {
                    int o = (f - 1) * 4;
                    if (k == 0 && f >= 3) m.rotateX(-a[o] * (f == 4 ? 0.12f : 0.06f));     // 손바닥이 오므라든다
                    if (k == 1) m.rotateY(a[o + 1]).rotateX(-a[o]);
                    else if (k == 2) m.rotateX(-a[o + 2]);
                    else if (k == 3) m.rotateX(-a[o + 3]);
                }
            }
        }
    }

    /** 손끝 살의 자리와 방향: out = 살 표면의 점, n = 살이 바라보는 쪽. */
    void pad(int finger, float along, Vector3f out, Vector3f n) {
        int d = finger == 0 ? 3 : finger * 5 + 3;
        Matrix4f m = pose[d];
        float r = finger == 0 ? R_THUMB : finger == 4 ? 0.0066f : R_FINGER;
        n.set(m.m10(), m.m11(), m.m12()).normalize().negate();
        out.set(0, 0, -(len[d]) * along).mulPosition(m).fma(r, n);
    }

    /** 뼈 마디를 캡슐로: 연기를 밀고 그림자를 드리운다. */
    interface CapSink {
        void cap(Vector3f a, Vector3f b, float r);
    }

    void capsules(CapSink out) {
        for (int f = 0; f < 5; f++) {
            int base = f == 0 ? 1 : f * 5;
            float r = f == 0 ? R_THUMB : f == 4 ? 0.0068f : 0.0082f;
            for (int k = f == 0 ? 0 : 1; k < (f == 0 ? 3 : 4); k++) out.cap(at(pose[base + k]), at(pose[base + k + 1]), r * (k == 0 ? 1.15f : k == 1 ? 1.05f : 0.95f));
        }
        for (int f = 1; f < 5; f += 1) out.cap(at(pose[0]).lerp(at(pose[f * 5]), 0.6f), at(pose[f * 5 + 1]), 0.0135f);
    }

    /**
     * 엄지를 풀어 살 가운데가 target 에 닿고 살이 -n 을 보게 한다 (관절 제한 안에서 조금씩 내려가는 풀이).
     */
    void solveThumb(float[] a, Vector3fc target, Vector3fc n) {
        Vector3f p = new Vector3f(), q = new Vector3f();
        float step = 0.12f, best = thumbCost(a, target, n, p, q);
        for (int it = 0; it < 70 && step > 0.004f; it++) {
            boolean ok = false;
            for (int j = 16; j < 21; j++) for (int s = -1; s <= 1; s += 2) {
                float old = a[j];
                a[j] = Math.clamp(old + s * step, MIN[j], MAX[j]);
                float c = thumbCost(a, target, n, p, q);
                if (c < best - 1e-9f) {
                    best = c;
                    ok = true;
                } else a[j] = old;
            }
            if (!ok) step *= 0.5f;
        }
        apply(a);
    }

    private float thumbCost(float[] a, Vector3fc t, Vector3fc n, Vector3f p, Vector3f q) {
        apply(a);
        pad(0, 0.62f, p, q);
        float d = p.distanceSquared(t) * 1e4f;
        return d + (1 + q.dot(n)) * 0.10f + sq(a[19] - 0.3f) * 0.02f + sq(a[20] - 0.3f) * 0.02f;
    }

    /** 손가락 하나를 굽히거나 펴서 축 (o, d) 둘레 반지름 r 인 원기둥 표면에 살을 댄다. 닿으면 true. */
    boolean touch(float[] a, int finger, Vector3fc o, Vector3fc d, float r) {
        int b = (finger - 1) * 4;
        float m = a[b], p = a[b + 2], t = a[b + 3], lo = -0.5f, hi = 0.9f;
        for (int it = 0; it < 14; it++) {
            float x = (lo + hi) * 0.5f;
            set(a, b, m, p, t, x);
            apply(a);
            if (gap(finger, o, d) > r) lo = x; else hi = x;
        }
        set(a, b, m, p, t, lo);
        apply(a);
        return Math.abs(gap(finger, o, d) - r) < 0.003f;
    }

    private static void set(float[] a, int b, float m, float p, float t, float x) {
        a[b] = Math.clamp(m + x * 0.7f, MIN[b], MAX[b]);
        a[b + 2] = Math.clamp(p + x, MIN[b + 2], MAX[b + 2]);
        a[b + 3] = Math.clamp(t + x * 0.6f, MIN[b + 3], MAX[b + 3]);
    }

    private float gap(int finger, Vector3fc o, Vector3fc d) {
        Vector3f p = new Vector3f(), n = new Vector3f();
        float best = 1;
        for (float s = 0.2f; s < 1; s += 0.3f) {
            pad(finger, s, p, n);
            p.sub(o);
            best = Math.min(best, p.fma(-p.dot(d), d).length());
        }
        return best;
    }

    private static float sq(float v) {
        return v * v;
    }

    /** 셰이더 상수 Bones. */
    void write(Gpu.Ubo u) {
        u.begin();
        Matrix4f m = new Matrix4f();
        for (int i = 0; i < 25; i++) {
            m.set(pose[i]).mul(inv[i]);
            u.v(m.m00(), m.m10(), m.m20(), m.m30()).v(m.m01(), m.m11(), m.m21(), m.m31()).v(m.m02(), m.m12(), m.m22(), m.m32());
        }
        for (int i = 0; i < 25; i++) {
            Matrix4f b = mesh.joints[i].bind();
            u.v(b.m30() * 1000, b.m31() * 1000, b.m32() * 1000, len[i] * 1000);
        }
        for (int i = 0; i < 25; i++) {
            Matrix4f b = mesh.joints[i].bind();
            u.v(-b.m20(), -b.m21(), -b.m22(), 0);
        }
        for (int i = 0; i < 25; i++) {
            Matrix4f b = mesh.joints[i].bind();
            u.v(b.m10(), b.m11(), b.m12(), 0);
        }
    }

    static float[] mix(float[] a, float[] b, float t) {
        float[] o = new float[N];
        for (int i = 0; i < N; i++) o[i] = a[i] + (b[i] - a[i]) * t;
        return o;
    }

    /** 시가를 쥔 손: 관절각과, 손목 좌표에서 본 시가(x 축 = 머리에서 발 쪽, 원점 = 쥔 자리)의 자리. */
    record Grip(float[] angles, Matrix4f held) {}

    /** 검지·중지 살이 시가 윗면에 닿는 자리로 시가 축을 정하고, 엄지를 풀어 아래에서 받친다. r 은 시가 반지름(m). */
    Grip gripCigar(float r, float spread) {
        float[] a = CIGAR.clone();
        a[1] += spread;
        apply(a);
        Vector3f p1 = new Vector3f(), n1 = new Vector3f(), p2 = new Vector3f(), n2 = new Vector3f();
        pad(1, 0.55f, p1, n1);
        pad(2, 0.55f, p2, n2);
        Vector3f c1 = new Vector3f(p1).fma(r * 0.97f, n1), c2 = new Vector3f(p2).fma(r * 0.97f, n2);
        // 검지가 머리(입) 쪽, 중지가 발(불) 쪽
        Vector3f x = new Vector3f(c2).sub(c1).normalize(), mid = new Vector3f(c1).lerp(c2, 0.5f), up = new Vector3f(n1).add(n2).negate();
        up.fma(-up.dot(x), x).normalize();
        Vector3f z = new Vector3f(x).cross(up);
        solveThumb(a, new Vector3f(mid).fma(-r * 0.97f, up), new Vector3f(up).negate());
        touch(a, 1, mid, x, r * 0.98f);
        touch(a, 2, mid, x, r * 0.98f);
        apply(a);
        return new Grip(a, new Matrix4f(x.x, x.y, x.z, 0, up.x, up.y, up.z, 0, z.x, z.y, z.z, 0, mid.x, mid.y, mid.z, 1));
    }
}
