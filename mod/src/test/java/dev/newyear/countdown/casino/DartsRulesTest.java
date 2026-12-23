package dev.newyear.countdown.casino;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import org.junit.jupiter.api.Test;

class DartsRulesTest {
    private static DartsRules.Spot at(double deg, double r) {
        return DartsRules.spot(r * Math.sin(Math.toRadians(deg)), r * Math.cos(Math.toRadians(deg)));
    }

    @Test
    void spotsFollowTheBoard() {
        double single = 0.31, treble = (DartsRules.TRIPLE_IN + DartsRules.TRIPLE_OUT) / 2, dbl = (DartsRules.DOUBLE_IN + DartsRules.OUT) / 2;
        for (int k = 0; k < 20; k++) for (double off : new double[]{-8.5, 0, 8.5}) {
            assertEquals(new DartsRules.Spot(DartsRules.ORDER[k], 1), at(k * 18 + off, single));
            assertEquals(new DartsRules.Spot(DartsRules.ORDER[k], 3), at(k * 18 + off, treble));
            assertEquals(new DartsRules.Spot(DartsRules.ORDER[k], 2), at(k * 18 + off, dbl));
        }
        assertEquals(6, at(90, single).base());
        assertEquals(3, at(180, single).base());
        assertEquals(11, at(270, single).base());
        assertEquals(50, DartsRules.spot(0, 0).points());
        assertEquals(25, DartsRules.spot(0.035, 0).points());
        assertEquals(0, DartsRules.spot(0.41, 0).points());
    }

    @Test
    void countUpAddsAndZeroOneBusts() {
        assertEquals(60, DartsRules.add(DartsRules.COUNT_UP, 0, 60));
        assertEquals(241, DartsRules.add(DartsRules.ZERO_ONE, 301, 60));
        assertEquals(0, DartsRules.add(DartsRules.ZERO_ONE, 40, 40));
        assertEquals(-1, DartsRules.add(DartsRules.ZERO_ONE, 40, 41));
        assertTrue(DartsRules.ahead(DartsRules.COUNT_UP, 10, 9));
        assertTrue(DartsRules.ahead(DartsRules.ZERO_ONE, 9, 10));
    }

    @Test
    void aimTightensThenTrembles() {
        double half = DartsRules.BREATH / 2.0;
        for (int k = 0; k * DartsRules.BREATH + half < DartsRules.HOLD; k++) {
            double t = k * DartsRules.BREATH + half;
            assertEquals(DartsRules.BEST, DartsRules.spread(t), 1e-9);
            assertEquals(DartsRules.LOOSE, DartsRules.spread(t + half), 1e-9);
            assertTrue(DartsRules.spread(t - 1) > DartsRules.BEST * 2 && DartsRules.spread(t + 1) > DartsRules.BEST * 2);
        }
        assertTrue(DartsRules.spread(DartsRules.HOLD + 30 + half) > DartsRules.BEST * 2);
        for (int t = 0; t < 2000; t++) assertTrue(DartsRules.spread(t) <= DartsRules.LOOSE);
    }

    /** 고리가 작을 때 놓으면 거의 겨눈 곳에, 클 때 놓으면 아무 데나 꽂힌다. */
    @Test
    void patienceIsRewarded() {
        double best = mean(DartsRules.spread(DartsRules.BREATH / 2.0)), worst = mean(DartsRules.spread(DartsRules.BREATH));
        assertTrue(best > 55, "" + best);
        assertTrue(worst < 20, "" + worst);
    }

    private static double mean(double spread) {
        Random r = new Random(5);
        double sum = 0;
        int n = 40_000;
        double ty = (DartsRules.TRIPLE_IN + DartsRules.TRIPLE_OUT) / 2;
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble()) * spread;
            sum += DartsRules.spot(d * Math.cos(a), ty + d * Math.sin(a)).points();
        }
        return sum / n;
    }
}
