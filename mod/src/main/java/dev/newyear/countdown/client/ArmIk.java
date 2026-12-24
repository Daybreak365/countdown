package dev.newyear.countdown.client;

/**
 * 두 마디 팔(위팔 4px, 아래팔 6px)을 손이 원하는 자리에 닿게 구부린다. 좌표는 플레이어 모델의 px (x = 몸의 왼쪽, y = 아래, z = 뒤).
 * 큐나 다트를 쥔 손처럼 자리가 정해진 자세에 쓴다.
 */
public final class ArmIk {
    static final double UPPER = 4, LOWER = 6;

    private ArmIk() {}

    /** 몸을 기준으로 한 자리 (오른쪽, 위, 앞 · 블록) 를 모델 px 로. */
    public static double[] px(double right, double up, double fwd) {
        double s = 0.9375 / 16;
        return new double[]{-right / s, 24.016 - up / s, -fwd / s};
    }

    /** ZYX 순서의 회전 행렬 (ModelPart 와 같다). */
    static double[][] matrix(double x, double y, double z) {
        double cx = Math.cos(x), sx = Math.sin(x), cy = Math.cos(y), sy = Math.sin(y), cz = Math.cos(z), sz = Math.sin(z);
        return new double[][]{{cz * cy, cz * sy * sx - sz * cx, cz * sy * cx + sz * sx}, {sz * cy, sz * sy * sx + cz * cx, sz * sy * cx - cz * sx}, {-sy, cy * sx, cy * cx}};
    }

    /** 회전 행렬에서 {xRot, yRot, zRot}. */
    static float[] euler(double[][] r) {
        return new float[]{(float) Math.atan2(r[2][1], r[2][2]), (float) Math.asin(Math.max(-1, Math.min(1, -r[2][0]))), (float) Math.atan2(r[1][0], r[0][0])};
    }

    static double[] mul(double[][] r, double x, double y, double z) {
        return new double[]{r[0][0] * x + r[0][1] * y + r[0][2] * z, r[1][0] * x + r[1][1] * y + r[1][2] * z, r[2][0] * x + r[2][1] * y + r[2][2] * z};
    }

    /**
     * 어깨 s 에서 손 h 로. pole = 팔꿈치가 향할 쪽. side = 팔 상자의 가운데가 어깨에서 벗어난 px (오른팔 -1, 왼팔 +1).
     * @return {xRot, yRot, zRot, 팔꿈치}
     */
    public static float[] solve(double[] s, double[] h, double[] pole, double side) {
        double[] target = h.clone();
        float[] out = new float[4];
        for (int pass = 0; pass < 3; pass++) {
            double dx = target[0] - s[0], dy = target[1] - s[1], dz = target[2] - s[2], d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double reach = Math.max(2.6, Math.min(9.97, d));
            double[] f1 = d < 1e-6 ? new double[]{0, 1, 0} : new double[]{dx / d, dy / d, dz / d};
            double cos = Math.max(-1, Math.min(1, (reach * reach - UPPER * UPPER - LOWER * LOWER) / (2 * UPPER * LOWER))), bend = -Math.acos(cos);
            // 팔의 자기 좌표에서 손과 팔꿈치 (굽힘은 x 축)
            double hy = UPPER + LOWER * cos, hz = LOWER * Math.sin(bend), l = Math.hypot(hy, hz);
            double[] e1 = {0, hy / l, hz / l};
            double along = UPPER * e1[1], uy = UPPER - along * e1[1], uz = -along * e1[2], ul = Math.hypot(uy, uz);
            double[] e2 = ul < 1e-6 ? new double[]{0, -e1[2], e1[1]} : new double[]{0, uy / ul, uz / ul};
            double k = pole[0] * f1[0] + pole[1] * f1[1] + pole[2] * f1[2];
            double[] f2 = {pole[0] - k * f1[0], pole[1] - k * f1[1], pole[2] - k * f1[2]};
            double fl = Math.sqrt(f2[0] * f2[0] + f2[1] * f2[1] + f2[2] * f2[2]);
            if (fl < 1e-6) f2 = new double[]{f1[1], -f1[0], 0};
            else for (int i = 0; i < 3; i++) f2[i] /= fl;
            double[] e3 = cross(e1, e2), f3 = cross(f1, f2);
            double[][] r = new double[3][3];
            for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) r[i][j] = f1[i] * e1[j] + f2[i] * e2[j] + f3[i] * e3[j];
            float[] a = euler(r);
            out = new float[]{a[0], a[1], a[2], (float) bend};
            // 손의 가운데는 팔의 축에서 옆으로 1px 비켜 있다
            for (int i = 0; i < 3; i++) target[i] = h[i] - r[i][0] * side;
        }
        return out;
    }

    private static double[] cross(double[] a, double[] b) {
        return new double[]{a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0]};
    }

    /** 푼 자세에서 아래팔이 뻗은 쪽 (팔꿈치 → 손, 단위 벡터). */
    public static double[] fore(float[] a) {
        return mul(matrix(a[0], a[1], a[2]), 0, Math.cos(a[3]), Math.sin(a[3]));
    }

    /** 푼 자세에서 손의 가운데 (검사용). */
    static double[] hand(double[] s, float[] a, double side) {
        double[] p = mul(matrix(a[0], a[1], a[2]), side, UPPER + LOWER * Math.cos(a[3]), LOWER * Math.sin(a[3]));
        return new double[]{s[0] + p[0], s[1] + p[1], s[2] + p[2]};
    }
}
