package dev.newyear.countdown.casino;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class SicboRulesTest {
    private static long back(int zone, int a, int b, int c) {
        return SicboRules.returned(zone, 100, new int[]{a, b, c});
    }

    @Test
    void smallAndBigLoseToTriples() {
        assertEquals(200, back(SicboRules.SMALL, 1, 3, 6));
        assertEquals(0, back(SicboRules.BIG, 1, 3, 6));
        assertEquals(200, back(SicboRules.BIG, 6, 4, 1));
        assertEquals(0, back(SicboRules.SMALL, 2, 2, 2));
        assertEquals(0, back(SicboRules.BIG, 5, 5, 5));
    }

    @Test
    void triplesTotalsAndSingles() {
        assertEquals(3400, back(SicboRules.ANY, 4, 4, 4));
        assertEquals(0, back(SicboRules.ANY, 4, 4, 5));
        assertEquals(20000, back(SicboRules.TRIPLE + 3, 4, 4, 4));
        assertEquals(0, back(SicboRules.TRIPLE + 2, 4, 4, 4));
        assertEquals(6800, back(SicboRules.TOTAL, 1, 1, 2));
        assertEquals(6800, back(SicboRules.TOTAL + 13, 6, 6, 5));
        assertEquals(750, back(SicboRules.TOTAL + 6, 3, 3, 4));
        assertEquals(750, back(SicboRules.TOTAL + 7, 3, 4, 4));
        assertEquals(950, back(SicboRules.TOTAL + 4, 2, 2, 4));
        assertEquals(1400, back(SicboRules.TOTAL + 3, 2, 2, 3));
        assertEquals(0, back(SicboRules.SINGLE, 2, 3, 4));
        assertEquals(200, back(SicboRules.SINGLE + 1, 2, 3, 4));
        assertEquals(300, back(SicboRules.SINGLE + 1, 2, 2, 4));
        assertEquals(400, back(SicboRules.SINGLE + 1, 2, 2, 2));
    }

    @Test
    void multipliersReadWell() {
        assertEquals("×9.5", SicboRules.mult(SicboRules.tenths(SicboRules.TOTAL + 4)));
        assertEquals("×68", SicboRules.mult(SicboRules.tenths(SicboRules.TOTAL + 13)));
        assertEquals("×200", SicboRules.mult(SicboRules.tenths(SicboRules.TRIPLE)));
    }

    /** 어느 칸이든 오래 걸면 92 ~ 97.3% 를 돌려받는다 (216 가지를 모두 센다). */
    @Test
    void returnsStayBelowOne() {
        for (int zone = 0; zone < SicboRules.ZONES; zone++) {
            long sum = 0;
            for (int a = 1; a <= 6; a++) for (int b = 1; b <= 6; b++) for (int c = 1; c <= 6; c++) sum += back(zone, a, b, c);
            double rtp = sum / 21600.0;
            assertTrue(rtp > 0.92 && rtp < 0.973, "zone " + zone + " " + rtp);
        }
    }

    @Test
    void recordsRoundTrip() {
        assertArrayEquals(new int[]{6, 1, 5}, SicboRules.dice(SicboRules.record(new int[]{6, 1, 5})));
    }

    /** 칸마다 가운데가 그 칸이고, 칩 더미는 칸 안에 서로 겹치지 않게 놓인다. */
    @Test
    void zonesHoldChips() {
        for (int zone = 0; zone < SicboRules.ZONES; zone++) {
            List<double[]> taken = new ArrayList<>();
            double[] r = SicboTable.rect(zone);
            int n = zone < SicboRules.TRIPLE ? 5 : zone < SicboRules.SINGLE ? 2 : 1;
            for (int i = 0; i < n; i++) {
                double[] p = SicboTable.stackSpot(zone, (r[0] + r[2]) / 2, (r[1] + r[3]) / 2, taken);
                assertEquals(zone, SicboTable.zoneAt(p[0], p[1]), "zone " + zone);
                for (double[] t : taken) assertTrue(Math.hypot(t[0] - p[0], t[1] - p[1]) >= ChipSpots.STACK_GAP - 1e-6, "zone " + zone + " #" + i);
                taken.add(p);
            }
        }
    }
}
