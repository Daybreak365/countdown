package dev.newyear.countdown.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class CrashRulesTest {
    private interface Out {
        boolean at(double mult, int dives, int sinceDive, double peak);
    }

    /** 한 틱 뒤의 배수의 평균은 지금보다 크지 않다: 어떤 꾀로 내려도 97% 를 넘을 수 없다. */
    @Test
    void nextTickIsNeverWorthMore() {
        double dive = (CrashFlight.DIVE_MIN + CrashFlight.DIVE_MAX) / 2000.0, surge = (CrashFlight.SURGE_MIN + CrashFlight.SURGE_MAX) / 2000.0;
        double next = (1 - CrashFlight.BURST) * CrashFlight.curve(200) / CrashFlight.curve(199) * (1 + CrashFlight.DIVE * (dive - 1) + CrashFlight.SURGE * (surge - 1));
        assertEquals(1, next, 1e-9);
        assertEquals(0.97, CrashFlight.curve(CrashFlight.RISE), 1e-9);
        assertEquals(0.5, CrashFlight.curve(0), 1e-9);
        assertTrue(CrashFlight.BURST > 0.002 && CrashFlight.BURST < 0.005, "" + CrashFlight.BURST);
    }

    /** 실제로 만든 비행 20만 번에 여러 꾀를 써 본다. */
    @Test
    void noStrategyBeatsTheHouse() {
        Out[] ways = {(m, d, s, p) -> m >= 1.1, (m, d, s, p) -> m >= 2, (m, d, s, p) -> m >= 10, (m, d, s, p) -> d > 0, (m, d, s, p) -> d > 0 && s > 40, (m, d, s, p) -> d > 0 && m >= 1.2,
                (m, d, s, p) -> m >= 1.5 || m < 0.6, (m, d, s, p) -> m < p * 0.7};
        double[] back = new double[ways.length];
        Random r = new Random(11);
        int n = 200_000, dives = 0, two = 0;
        for (int g = 0; g < n; g++) {
            CrashFlight f = CrashFlight.plan(r);
            boolean[] done = new boolean[ways.length];
            int left = ways.length, k = 0, dive = 0, last = 0;
            double m = 0.97, grow = Math.exp(0.005), peak = m;
            assertTrue(f.end() > CrashFlight.RISE);
            for (int t = CrashFlight.RISE; t <= f.end() && left > 0; t++) {
                if (t > CrashFlight.RISE) m *= grow;
                if (k < f.turns().length && CrashFlight.at(f.turns()[k]) == t) {
                    double by = CrashFlight.factor(f.turns()[k++]);
                    m *= by;
                    if (by < 1) {
                        dive++;
                        last = t;
                    }
                }
                peak = Math.max(peak, m);
                if (t == f.end() && !f.top()) break;
                for (int i = 0; i < ways.length; i++) if (!done[i] && (t == f.end() || ways[i].at(m, dive, t - last, peak))) {
                    done[i] = true;
                    left--;
                    back[i] += Math.floor(Math.min(CrashRules.MAX, m) * 100 + 1e-7) / 100;
                }
            }
            for (int turn : f.turns()) if (CrashFlight.factor(turn) < 1) {
                dives++;
                break;
            }
            if (CrashFlight.peak(f.turns(), f.end()) >= 200) two++;
        }
        for (int i = 0; i < ways.length; i++) assertTrue(back[i] / n < 0.985 && back[i] / n > 0.90, i + " " + back[i] / n);
        assertTrue(dives > n * 0.55 && dives < n * 0.75, "" + dives);
        assertTrue(two > n * 0.38 && two < n * 0.52, "" + two);
    }

    @Test
    void multiplierJumpsAtTheTurn() {
        int[] turns = {100 << 12 | 500, 160 << 12 | 1500};
        assertEquals(0.5, CrashFlight.mult(turns, 100) / CrashFlight.curve(100), 1e-9);
        assertEquals(CrashFlight.curve(99.9), CrashFlight.mult(turns, 99.9), 1e-9);
        assertEquals(0.75, CrashFlight.mult(turns, 300) / CrashFlight.curve(300), 1e-9);
        assertEquals(1, CrashFlight.known(turns, 159.9));
        assertEquals(2, CrashFlight.known(turns, 160));
        assertEquals((int) (CrashFlight.curve(100) * 100), CrashFlight.peak(turns, 120));
        assertEquals(50, CrashFlight.cents(turns, -20));
        assertEquals(CrashRules.MAX * 100, CrashFlight.cents(new int[0], 1500));
        assertEquals(247, CrashRules.returned(100, 247));
        assertEquals("0.62", CrashRules.format(62));
        assertEquals("200.00", CrashRules.format(20000));
        assertEquals("1.05", CrashRules.format(105));
    }

    /** 불꽃은 순간이동하지 않고, 돔 밖으로도 마을 아래로도 나가지 않는다. */
    @Test
    void rocketFliesSmoothlyInsideTheDome() {
        Random r = new Random(4);
        for (int g = 0; g < 400; g++) {
            CrashFlight f = CrashFlight.plan(r);
            int seed = r.nextInt(1 << 20);
            double[] was = CrashFlight.rocket(f.turns(), seed, 0);
            assertEquals(CrashTable.LAUNCH_Y, was[1], 1e-9);
            for (double t = 0.5; t <= f.end(); t += 0.5) {
                double[] p = CrashFlight.rocket(f.turns(), seed, t);
                assertTrue(Math.abs(p[0] - was[0]) + Math.abs(p[1] - was[1]) + Math.abs(p[2] - was[2]) < 0.09, "t " + t);
                assertTrue(Math.hypot(p[0], p[2]) < 0.36 && p[1] >= CrashTable.LAUNCH_Y - 1e-9 && p[1] < 2.36, p[1] + "");
                was = p;
            }
        }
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
