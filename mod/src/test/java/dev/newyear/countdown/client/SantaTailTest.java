package dev.newyear.countdown.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.joml.Matrix3f;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

/** 산타 모자 꼬리: 어떻게 움직여도 터지거나 늘어나지 않고, 멈추면 제자리로 돌아온다. */
class SantaTailTest {
    private static float far(Vector3f[] a, Vector3f[] b) {
        float m = 0;
        for (int i = 0; i < a.length; i++) m = Math.max(m, a[i].distance(b[i]));
        return m;
    }

    @Test
    void settlesBackAfterMoving() {
        SantaTail t = new SantaTail();
        double now = 0, x = 0;
        Vector3f[] still = SantaTail.still(new Vector3f(0, -1, 0)), p = null;
        for (int i = 0; i < 120; i++, now += 1 / 60.0, x += 1.6) p = t.move(now, x, 0, 0, new Matrix3f().rotateY(i * 0.1f));
        assertTrue(far(still, p) > 0.5f, "달리며 돌면 꼬리가 뒤처진다 " + far(still, p));
        for (int i = 0; i < 300; i++, now += 1 / 60.0) p = t.move(now, x, 0, 0, new Matrix3f());
        assertTrue(far(still, p) < 0.6f, "멈추면 돌아온다 " + far(still, p));
    }

    @Test
    void survivesWildMotionAndBadFrameTimes() {
        Random r = new Random(3);
        for (int g = 0; g < 40; g++) {
            SantaTail t = new SantaTail();
            double now = 100, x = 0, y = 60, z = 0;
            for (int i = 0; i < 600; i++) {
                double dt = switch (r.nextInt(12)) { case 0 -> 0; case 1 -> 0.3; case 2 -> -5; case 3 -> 4; default -> 0.002 + r.nextDouble() * 0.05; };
                now += dt;
                boolean jump = r.nextInt(60) == 0;
                x += r.nextGaussian() * (jump ? 4000 : 12);
                y += r.nextGaussian() * 12;
                z += r.nextGaussian() * 12;
                Vector3f[] p = t.move(now, x, y, z, new Matrix3f().rotateXYZ(r.nextFloat() * 6, r.nextFloat() * 6, r.nextFloat() * 6));
                for (int k = 0; k < SantaTail.N; k++) {
                    assertTrue(p[k].isFinite(), "숫자가 아니다");
                    assertTrue(p[k].length() < 45, "늘어났다 " + p[k].length());
                }
            }
        }
    }

    @Test
    void sameSpeedFeelsTheSameAtAnyFrameRate() {
        Vector3f[] slow = null, fast = null;
        SantaTail a = new SantaTail(), b = new SantaTail();
        for (int i = 0; i <= 90; i++) slow = a.move(i / 30.0, i * 3.0, 0, 0, new Matrix3f());
        for (int i = 0; i <= 720; i++) fast = b.move(i / 240.0, i * 3.0 / 8, 0, 0, new Matrix3f());
        assertEquals(0, far(slow, fast), 0.8f);
    }

    @Test
    void pomPomStaysOutOfTheHead() {
        Vector3f q = new Vector3f(3, 6, 1);
        assertTrue(SantaTail.push(q, SantaTail.POM));
        assertTrue(q.x >= 8.7f || q.y >= 10, q.toString());
    }
}
