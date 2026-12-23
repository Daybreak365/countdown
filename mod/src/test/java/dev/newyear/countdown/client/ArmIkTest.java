package dev.newyear.countdown.client;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import org.junit.jupiter.api.Test;

class ArmIkTest {
    @Test
    void handReachesItsPlace() {
        Random r = new Random(3);
        for (int i = 0; i < 20_000; i++) {
            double side = i % 2 == 0 ? 1 : -1, a = r.nextDouble() * Math.PI * 2, y = r.nextDouble() * 2 - 1, k = Math.sqrt(1 - y * y), d = 4 + r.nextDouble() * 5;
            double[] s = {5 * side, 2, 0}, h = {s[0] + d * k * Math.cos(a), s[1] + d * y, s[2] + d * k * Math.sin(a)};
            double[] pole = {side, 0.4, 0.3};
            // 팔꿈치가 향할 쪽과 손의 쪽이 겹치면 팔꿈치의 방향이 정해지지 않는다: 그런 자세는 쓰지 않는다
            double along = ((h[0] - s[0]) * pole[0] + (h[1] - s[1]) * pole[1] + (h[2] - s[2]) * pole[2]) / (d * Math.sqrt(1.25));
            if (Math.abs(along) > 0.9) continue;
            float[] arm = ArmIk.solve(s, h, pole, side);
            for (float f : arm) assertTrue(Float.isFinite(f));
            double[] at = ArmIk.hand(s, arm, side);
            assertTrue(Math.sqrt(sq(at[0] - h[0]) + sq(at[1] - h[1]) + sq(at[2] - h[2])) < 0.5, i + ": " + d);
        }
    }

    @Test
    void farTargetsOnlyStretchTheArm() {
        float[] arm = ArmIk.solve(new double[]{-5, 2, 0}, new double[]{-5, 2, -40}, new double[]{0, 1, 0}, -1);
        for (float f : arm) assertTrue(Float.isFinite(f));
        assertEquals(0, arm[3], 0.35);
    }

    @Test
    void eulerUndoesMatrix() {
        float[] e = ArmIk.euler(ArmIk.matrix(0.4, -0.7, 1.1));
        assertArrayEquals(new float[]{0.4f, -0.7f, 1.1f}, e, 1e-5f);
    }

    private static double sq(double v) {
        return v * v;
    }
}
