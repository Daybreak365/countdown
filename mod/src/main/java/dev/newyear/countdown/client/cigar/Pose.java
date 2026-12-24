package dev.newyear.countdown.client.cigar;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 자리와 방향. 눈 좌표(x 오른쪽, y 위, -z 앞, 블록)를 쓴다. */
final class Pose {
    final Vector3f p = new Vector3f();
    final Quaternionf q = new Quaternionf();

    Pose() {}

    Pose(Pose o) {
        set(o);
    }

    /** yaw = 물건의 x 축을 앞(-z)으로 돌린 각, pitch = x 축을 위로 든 각, roll = x 축 둘레 (도). */
    static Pose of(double x, double y, double z, double yaw, double pitch, double roll) {
        Pose o = new Pose();
        o.p.set((float) x, (float) y, (float) z);
        o.q.rotateY((float) Math.toRadians(yaw)).rotateZ((float) Math.toRadians(pitch)).rotateX((float) Math.toRadians(roll));
        return o;
    }

    Pose set(Pose o) {
        p.set(o.p);
        q.set(o.q);
        return this;
    }

    static Pose of(Matrix4f m) {
        Pose o = new Pose();
        m.getTranslation(o.p);
        m.getUnnormalizedRotation(o.q);
        return o;
    }

    Matrix4f matrix() {
        return new Matrix4f().translationRotate(p.x, p.y, p.z, q);
    }

    /** 0~1 로 섞는다. lift 는 가운데에서 위로 뜨는 만큼. */
    static Pose mix(Pose a, Pose b, float u, float lift) {
        Pose o = new Pose();
        a.p.lerp(b.p, u, o.p);
        o.p.y += lift * (float) Math.sin(Math.PI * Math.clamp(u, 0, 1));
        a.q.slerp(b.q, u, o.q);
        return o;
    }

    static Pose mix(Pose a, Pose b, float u) {
        return mix(a, b, u, 0);
    }

    Pose move(double x, double y, double z) {
        p.add((float) x, (float) y, (float) z);
        return this;
    }

    // ---- 시간 곡선

    /** t 가 a 에서 b 로 가는 동안 0 → 1 (부드럽게 시작하고 멈춘다). */
    static float s(float t, float a, float b) {
        float x = Math.clamp((t - a) / (b - a), 0, 1);
        return x * x * x * (x * (x * 6 - 15) + 10);
    }

    /** 빠르게 떠나 천천히 멈추며 아주 조금 지나쳤다 돌아온다 (사람 팔). */
    static float reach(float t, float a, float b) {
        float x = Math.clamp((t - a) / (b - a), 0, 1);
        double e = 1 - Math.pow(1 - x, 3), soft = x * x * (3 - 2 * x);
        return (float) (soft + (e - soft) * 0.45 + 0.045 * Math.sin(Math.PI * Math.min(1, x * 1.0)) * x * x);
    }

    /** a 에서 올라 b 까지 머물다 c 로 내려온다. */
    static float bump(float t, float a, float b, float c, float d) {
        return s(t, a, b) * (1 - s(t, c, d));
    }

    /** 매끈한 잡음 (-1 ~ 1). */
    static float noise(double t, int seed) {
        int i = (int) Math.floor(t);
        float f = (float) (t - i);
        f = f * f * f * (f * (f * 6 - 15) + 10);
        return h(i, seed) * (1 - f) + h(i + 1, seed) * f;
    }

    private static float h(int i, int seed) {
        int n = i * 374761393 + seed * 668265263;
        n = (n ^ n >>> 13) * 1274126177;
        return ((n ^ n >>> 16) & 0xFFFF) / 32767.5f - 1;
    }
}
