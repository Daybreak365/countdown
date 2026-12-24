package dev.newyear.countdown.client.cigar;

import java.util.HashMap;
import java.util.Map;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** 물건마다 손이 쥐는 모양: 관절각과, 손목에서 본 물건의 자리(미터). 왼손은 거울에 비추고 물건은 제 대칭면으로 되돌린다. */
final class Grips {
    /** held = 손목 좌표에서 본 물건 (물건 좌표는 mm → 0.001 배 안 함, 미터). flip = 왼손일 때 되돌릴 물건 축 (0 x, 1 y, 2 z). */
    record Grip(float[] angles, Matrix4f held, int flip) {
        /** 물건의 자리(배율 없는 행렬, 단위는 미터)에서 손목의 자리. */
        Matrix4f wrist(Matrix4f object, boolean left) {
            if (!left) return new Matrix4f(object).mul(new Matrix4f(held).invert());
            Matrix4f m = new Matrix4f().scaling(-1, 1, 1).mul(held).scale(flip == 0 ? -1 : 1, flip == 1 ? -1 : 1, flip == 2 ? -1 : 1);
            return new Matrix4f(object).mul(m.invert());
        }
    }

    private static final Hand H = new Hand();
    private static final Map<Integer, Grip> CIGAR = new HashMap<>();
    /** 개발 중 맞춰 보는 값. */
    static final float[] TUNE = new float[12];

    static void clear() {
        CIGAR.clear();
        lighter = lighterLid = lighterWheel = lighterDown = torch = torchPress = cutter = caseGrip = casePinch = vCutter = null;
    }

    /** 반지름 r mm 인 시가. */
    static Grip cigar(float r) {
        return CIGAR.computeIfAbsent(Math.round(r * 4), k -> {
            Hand.Grip g = H.gripCigar(k * 0.00025f, 0);
            return new Grip(g.angles(), g.held(), 2);
        });
    }

    private static Matrix4f frame(Vector3f x, Vector3f y, Vector3f o) {
        x.normalize();
        y.fma(-y.dot(x), x).normalize();
        Vector3f z = new Vector3f(x).cross(y);
        return new Matrix4f(x.x, x.y, x.z, 0, y.x, y.y, y.z, 0, z.x, z.y, z.z, 0, o.x, o.y, o.z, 1);
    }

    private static Grip lighter, lighterLid, lighterWheel, lighterDown, torch, torchPress, cutter, caseGrip, casePinch, vCutter;

    /** 주먹 쥐듯 감싼 라이터: 위(물건 y)가 엄지 쪽(-X), 바퀴 쪽(물건 -x)이 손목 쪽. */
    private static Matrix4f fist(double height, double back) {
        // 물건의 (0, height) 가 검지 위쪽에 온다
        Matrix4f m = frame(new Vector3f(0, 0.10f, -1), new Vector3f(-1, 0.05f, -0.10f), new Vector3f(-0.030f, -0.031f, (float) (-0.074 + back)));
        return m.translate(0, (float) (-height * 0.001), 0);
    }

    private static Grip thumbAt(float[] base, Matrix4f held, double x, double y, double z, double nx, double ny, double nz) {
        float[] a = base.clone();
        Vector3f t = new Vector3f((float) x, (float) y, (float) z).mul(0.001f).mulPosition(held), n = new Vector3f((float) nx, (float) ny, (float) nz).normalize().mulDirection(held);
        H.solveThumb(a, t, n);
        return new Grip(a, held, 2);
    }

    /** 0 뚜껑 옆에 엄지, 1 뚜껑을 밀어 올린 엄지, 2 바퀴 위, 3 바퀴를 굴린 뒤. */
    static Grip lighter(int k) {
        if (lighter == null) {
            Matrix4f h = fist(30, 0);
            lighter = thumbAt(Hand.LIGHTER, h, -19.5, 36, 0, -1, 0.1, 0);
            lighterLid = thumbAt(Hand.LIGHTER, h, -13, 58, 0, -0.8, 0.6, 0);
            lighterWheel = thumbAt(Hand.LIGHTER, h, -13.2, 47.5, 0, -0.5, 0.86, 0);
            lighterDown = thumbAt(Hand.LIGHTER, h, -20.5, 27, 1, -1, 0.05, 0);
        }
        return k == 0 ? lighter : k == 1 ? lighterLid : k == 2 ? lighterWheel : lighterDown;
    }

    static Grip torch(boolean press) {
        if (torch == null) {
            Matrix4f h = fist(44, 0);
            torch = thumbAt(Hand.LIGHTER, h, 6, 79, 0, 0.1, 1, 0);
            torchPress = thumbAt(Hand.LIGHTER, h, 8, 73, 0, 0.1, 1, 0);
        }
        return press ? torchPress : torch;
    }

    /** 두 고리에 엄지와 중지를 건다. */
    static Grip cutter() {
        if (cutter == null) {
            float[] a = Hand.CUTTER.clone();
            H.apply(a);
            Vector3f t = new Vector3f(), m = new Vector3f(), n = new Vector3f();
            H.pad(0, 0.5f, t, n);
            H.pad(2, 0.5f, m, n);
            Vector3f x = new Vector3f(m).sub(t);
            cutter = new Grip(a, frame(x, new Vector3f(0, 0, -1), new Vector3f(t).lerp(m, 0.5f)), 1);
        }
        return cutter;
    }

    /** 납작한 케이스를 손바닥에 얹어 쥔다: 앞면(물건 z)이 손바닥이 보는 쪽. */
    static Grip box() {
        if (caseGrip == null) {
            Matrix4f h = frame(new Vector3f(-0.45f, 0, 0.9f).negate(), new Vector3f(-0.9f, 0, -0.45f), new Vector3f(0.004f, -0.040f, -0.085f));
            caseGrip = new Grip(Hand.CUP, h.rotateY((float) Math.PI).translate(0, -0.058f, 0), 0);
        }
        return caseGrip;
    }

    /** 엄지와 검지·중지로 가볍게 집는다: 물건의 가운데가 손끝 사이. x 축 = 손끝을 잇는 쪽, y 축 = 손끝이 가리키는 쪽. */
    static Grip pinch() {
        if (casePinch == null) {
            float[] a = Hand.PINCH.clone();
            H.apply(a);
            Vector3f t = new Vector3f(), m = new Vector3f(), n = new Vector3f();
            H.pad(0, 0.7f, t, n);
            H.pad(1, 0.7f, m, n);
            casePinch = new Grip(a, frame(new Vector3f(m).sub(t), new Vector3f(0, -0.4f, -1), new Vector3f(t).lerp(m, 0.5f)), 1);
        }
        return casePinch;
    }
}
