package dev.newyear.countdown.client.fireworks;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 그림자 자리: 새 포탄이 터져도 그림자가 순간이동하지 않도록 자리를 이어 가는지. */
class FwShadowSlotsTest {
    private static final double CX = 0, CY = 64, CZ = 0;
    private static final float DT = 1 / 60f;

    /** 빛 (x, y, z, 점수) 들로 한 프레임. 점수 큰 순서로 넘긴다. */
    private static void frame(FwShadowSlots s, int want, double[]... lights) {
        int n = lights.length;
        double[] x = new double[n], y = new double[n], z = new double[n];
        float[] sc = new float[n];
        for (int i = 0; i < n; i++) {
            x[i] = lights[i][0];
            y[i] = lights[i][1];
            z[i] = lights[i][2];
            sc[i] = (float) lights[i][3];
        }
        s.update(want, n, x, y, z, sc, CX, CY, CZ, DT);
    }

    private static double[] light(double x, double z, double score) {
        return new double[] {x, 150, z, score};
    }

    @Test
    void singleSlotKeepsItsLightUntilAClearlyStrongerOneArrives() {
        FwShadowSlots s = new FwShadowSlots();
        double[] a = light(-40, 100, 1.0);
        frame(s, 1, a);
        assertEquals(-40, s.tx[0], 1e-9);
        assertEquals(0f, s.fade[0], "처음 생긴 빛의 그림자는 바로 나타난다");

        // 비슷한 세기의 새 포탄: 자리를 빼앗지 않는다 (그림자가 그대로)
        double[] b = light(60, 100, 1.4);
        frame(s, 1, b, a);
        assertEquals(-40, s.tx[0], 1e-9);
        assertEquals(0, s.bind[0], "둘 다 하나뿐인 자리에 묶인다");
        assertEquals(0, s.bind[1]);

        // 훨씬 센 포탄: 자리를 넘겨받고 이전 그림자를 겹쳐 그리며 사라지게 한다
        double[] c = light(60, 100, 3.0);
        frame(s, 1, c, a);
        assertEquals(60, s.tx[0], 1e-9);
        assertEquals(-40, s.px[0], 1e-9);
        assertEquals(1f, s.fade[0], 1e-6);
        // 0.3 초면 다 사라진다
        for (int i = 0; i < 20; i++) frame(s, 1, c, a);
        assertEquals(0f, s.fade[0], 1e-6);
        assertEquals(60, s.tx[0], 1e-9);
    }

    @Test
    void ranksShufflingDoesNotMoveSlots() {
        FwShadowSlots s = new FwShadowSlots();
        double[] a = light(-60, 100, 1.0), b = light(0, 120, 0.9), c = light(60, 100, 0.8), d = light(20, 60, 0.7);
        frame(s, 4, a, b, c, d);
        double[] before = {s.tx[0], s.tx[1], s.tx[2], s.tx[3]};
        // 순서(세기)만 뒤바뀐다: 자리는 그대로, 빛마다 제 자리에 묶인 채
        double[] a2 = light(-60, 100, 0.5), b2 = light(0, 120, 0.6), c2 = light(60, 100, 1.2), d2 = light(20, 60, 0.9);
        frame(s, 4, c2, d2, b2, a2);
        assertArrayEquals(before, new double[] {s.tx[0], s.tx[1], s.tx[2], s.tx[3]});
        for (int k = 0; k < 4; k++) assertEquals(0f, s.fade[k]);
        assertEquals(2, s.bind[0], "c 는 처음 들어간 셋째 자리에 그대로");
        assertEquals(0, s.bind[3], "a 는 첫째 자리에 그대로");
    }

    @Test
    void slotFollowsAMovingLightIntoItsBurst() {
        FwShadowSlots s = new FwShadowSlots();
        // 올라가는 발사 불빛 → 그 자리에서 터진 빛
        for (int i = 0; i < 30; i++) frame(s, 1, new double[] {10, 70 + i * 0.7, 80, 0.3});
        double y = s.ty[0];
        frame(s, 1, new double[] {10, y + 1.5, 80, 2.5});
        assertEquals(y + 1.5, s.ty[0], 1e-9);
        assertEquals(0f, s.fade[0], "같은 빛이 이어진 것이라 겹쳐 그릴 그림자가 없다");
    }

    @Test
    void deadLightsSlotIsReusedAndOthersKeepTheirBinding() {
        FwShadowSlots s = new FwShadowSlots();
        double[] a = light(-60, 100, 1.0), b = light(60, 100, 0.9), w = light(-55, 105, 0.2);
        frame(s, 2, a, b, w);
        int wSlot = s.bind[2];
        assertEquals(s.bind[0], wSlot, "약한 빛 w 는 방향이 가까운 a 의 자리에 묶인다");
        // a 가 사라지고 새 빛 c 가 b 쪽에 터진다: a 의 자리는 c 가 쓰고, 그 자리를 쓰던 w 의 그림자는 겹쳐 사라진다
        double[] c = light(70, 90, 1.5);
        frame(s, 2, c, b, w);
        assertEquals(70, s.tx[wSlot], 1e-9);
        assertEquals(1f, s.fade[wSlot], 1e-6);
    }

    @Test
    void zeroSlotsDoesNothing() {
        FwShadowSlots s = new FwShadowSlots();
        frame(s, 0, light(0, 100, 1));
        assertEquals(0, s.slots());
        assertFalse(s.has[0]);
    }
}
