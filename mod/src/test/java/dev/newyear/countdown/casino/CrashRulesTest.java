package dev.newyear.countdown.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class CrashRulesTest {
    /** 언제 내리기로 하든 오래 하면 97% 아래로 돌려받는다 (고르게 나눈 백만 판을 모두 센다). */
    @Test
    void everyCashOutPointReturnsTheSame() {
        int n = 1_000_000;
        for (int target : new int[]{101, 110, 150, 200, 300, 1000, 5000, 20000}) {
            int t = 0;
            while (CrashRules.cents(t) < target) t++;
            long back = 0;
            for (int i = 0; i < n; i++) if (CrashRules.flying(CrashRules.burstAt((i + 0.5) / n), t)) back += CrashRules.returned(1000, CrashRules.cents(t));
            double rtp = back / (1000.0 * n);
            assertTrue(rtp > 0.955 && rtp <= 0.9701, target + " " + rtp);
        }
    }

    @Test
    void curveAndTop() {
        assertEquals(100, CrashRules.cents(0));
        assertEquals(100, CrashRules.cents(-20));
        assertEquals(CrashRules.MAX * 100, CrashRules.cents(CrashRules.LAST));
        assertTrue(CrashRules.cents(CrashRules.LAST - 1) < CrashRules.MAX * 100);
        assertTrue(CrashRules.cents(140) >= 200 && CrashRules.cents(135) < 200);
        assertFalse(CrashRules.flying(CrashRules.burstAt(0), 0));   // 쏘자마자 터지는 판
        assertTrue(CrashRules.flying(CrashRules.burstAt(0.9999), CrashRules.LAST));
        assertEquals(247, CrashRules.returned(100, 247));
        assertEquals("2.47", CrashRules.format(247));
        assertEquals("200.00", CrashRules.format(20000));
        assertEquals("1.05", CrashRules.format(105));
    }

    @Test
    void rushStartsWhereTheLastRiderLeft() {
        assertEquals(50, CrashRules.flown(50, -1));
        assertEquals(50, CrashRules.flown(50, 50));
        assertEquals(50 + 10 * CrashRules.RUSH, CrashRules.flown(60, 50));
    }

    @Test
    void chipStacksOnTheRailNeverOverlap() {
        List<double[]> taken = new ArrayList<>();
        Random r = new Random(5);
        for (int i = 0; i < 40; i++) {
            double a = r.nextDouble() * 1.2;
            double[] s = CrashTable.stackSpot(Math.sin(a) * 1.2, Math.cos(a) * 1.2, taken);
            for (double[] t : taken) assertTrue(Math.hypot(t[0] - s[0], t[1] - s[1]) >= ChipSpots.STACK_GAP - 1e-3);
            assertEquals(CrashTable.RAIL, CrashTable.zone(s[0], CrashTable.TOP, s[1]));
            taken.add(s);
        }
        assertEquals(CrashTable.GLASS, CrashTable.zone(0, 2, 1.05));
        assertEquals(CrashTable.PANELS, CrashTable.zone(0, 0.5, 1.42));
    }
}
