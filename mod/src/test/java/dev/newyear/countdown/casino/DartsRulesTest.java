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
        for (int t = 1; t <= DartsRules.SETTLE; t++) assertTrue(DartsRules.spread(t) < DartsRules.spread(t - 1));
        assertEquals(DartsRules.BEST, DartsRules.spread(DartsRules.HOLD), 1e-9);
        assertTrue(DartsRules.spread(DartsRules.HOLD + 30) > DartsRules.BEST);
        for (int t = 0; t < 2000; t++) assertTrue(DartsRules.spread(t) <= DartsRules.LOOSE);
    }

    /** 숨을 고르고 던지면 서둘러 던진 것보다 확실히 낫고, 그래도 늘 최고점은 아니다. */
    @Test
    void patienceIsRewarded() {
        double calm = mean(DartsRules.spread(DartsRules.SETTLE)), hasty = mean(DartsRules.spread(2));
        assertTrue(calm > hasty * 1.15, calm + " / " + hasty);
        assertTrue(calm < 50, "" + calm);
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
