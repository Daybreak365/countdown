package dev.newyear.countdown.casino;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BowlTest {
    // ------------------------------------------------------------------ 점수

    private static int total(int frames, int... r) {
        BowlRules.Frame[] f = BowlRules.frames(r, r.length, frames);
        for (BowlRules.Frame x : f) assertTrue(x.done());
        assertEquals(frames, BowlRules.current(r, r.length, frames));
        assertEquals(f[frames - 1].total(), BowlRules.score(r, r.length, frames));
        return f[frames - 1].total();
    }

    @Test
    void scoresLikeRealBowling() {
        assertEquals(300, total(10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10, 10));
        assertEquals(150, total(5, 10, 10, 10, 10, 10, 10, 10));
        assertEquals(150, total(10, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 5));
        assertEquals(133, total(10, 1, 4, 4, 5, 6, 4, 5, 5, 10, 0, 1, 7, 3, 6, 4, 10, 2, 8, 6));
        assertEquals(0, total(5, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0));
        // 마지막 프레임: 스페어면 한 번 더, 아니면 두 번으로 끝
        assertEquals(17, total(5, 0, 0, 0, 0, 0, 0, 0, 0, 3, 7, 7));
        assertEquals(9, total(5, 0, 0, 0, 0, 0, 0, 0, 0, 3, 6));
    }

    @Test
    void waitsForBonusBallsAndKnowsWhenToRack() {
        int[] r = {10, 3};
        BowlRules.Frame[] f = BowlRules.frames(r, 2, 5);
        assertEquals(-1, f[0].total());
        assertEquals(13, BowlRules.score(r, 2, 5));
        assertTrue(BowlRules.fresh(r, 1, 5));
        assertFalse(BowlRules.fresh(r, 2, 5));
        int[] last = {0, 0, 0, 0, 0, 0, 0, 0, 10, 4, 6};
        assertTrue(BowlRules.fresh(last, 9, 5));
        assertFalse(BowlRules.fresh(last, 10, 5));
        assertEquals(5, BowlRules.current(last, 11, 5));
        int[] spare = {0, 0, 0, 0, 0, 0, 0, 0, 4, 6, 10};
        assertTrue(BowlRules.fresh(spare, 10, 5));
    }

    @Test
    void marksReadLikeAScoreSheet() {
        int[] r = {10, 7, 3, 0, 10, 0, 0, 10, 4, 6};
        BowlRules.Frame[] f = BowlRules.frames(r, r.length, 5);
        assertEquals("X", BowlRules.mark(r, f[0], 0));
        assertEquals("7", BowlRules.mark(r, f[1], 0));
        assertEquals("/", BowlRules.mark(r, f[1], 1));
        assertEquals("-", BowlRules.mark(r, f[2], 0));
        assertEquals("/", BowlRules.mark(r, f[2], 1));
        assertEquals("X4/", BowlRules.mark(r, f[4], 0) + BowlRules.mark(r, f[4], 1) + BowlRules.mark(r, f[4], 2));
        int[] t = {0, 0, 0, 0, 0, 0, 0, 0, 10, 10, 10};
        BowlRules.Frame l = BowlRules.frames(t, 11, 5)[4];
        assertEquals("XXX", BowlRules.mark(t, l, 0) + BowlRules.mark(t, l, 1) + BowlRules.mark(t, l, 2));
        assertEquals(3, BowlRules.streak(t, 11, 5));
        int[] s = {0, 0, 0, 0, 0, 0, 0, 0, 4, 6, 10};
        assertEquals("X", BowlRules.mark(s, BowlRules.frames(s, 11, 5)[4], 2));
    }

    @Test
    void everyGameEnds() {
        Random rng = new Random(4);
        for (int g = 0; g < 4000; g++) {
            int frames = BowlRules.FRAMES[g % 2], n = 0, up = 10;
            int[] r = new int[BowlRules.MAX_ROLLS];
            while (BowlRules.current(r, n, frames) < frames) {
                assertTrue(n < BowlRules.MAX_ROLLS);
                if (BowlRules.fresh(r, n, frames)) up = 10;
                int v = rng.nextInt(3) == 0 ? up : rng.nextInt(up + 1);
                up -= v;
                r[n++] = v;
            }
            int s = BowlRules.score(r, n, frames);
            assertTrue(s >= 0 && s <= frames * 30);
        }
    }

    // ------------------------------------------------------------------ 공과 핀

    private static BowlSim rack(Random rng, double x, double slope, double spin, int oil) {
        double[] px = new double[10], pz = new double[10];
        for (int i = 0; i < 10; i++) {
            px[i] = BowlSim.SPOT[i][0] + (rng.nextDouble() - 0.5) * 0.004;
            pz[i] = BowlSim.SPOT[i][1] + (rng.nextDouble() - 0.5) * 0.004;
        }
        return new BowlSim(BowlRules.ALL, px, pz, x, slope, spin, BowlSim.SPEED, oil);
    }

    @Test
    void sameThrowGivesTheSameResultHoweverItIsStepped() {
        BowlSim a = rack(new Random(9), 0.1, -0.006, -0.5, 0), b = rack(new Random(9), 0.1, -0.006, -0.5, 0);
        a.finish();
        for (double t = 0; b.doneAt < 0; t += 0.37) b.advance(t);
        assertEquals(a.doneAt, b.doneAt);
        assertArrayEquals(a.x, b.x);
        assertArrayEquals(a.y, b.y);
        assertArrayEquals(a.z, b.z);
        assertEquals(a.standing(), b.standing());
        assertEquals(a.hits, b.hits);
    }

    @Test
    void goodPocketHitsStrikeOftenButNotAlways() {
        Random rng = new Random(1);
        int strikes = 0, n = 160, longest = 0;
        for (int k = 0; k < n; k++) {
            double j = (rng.nextDouble() + rng.nextDouble() - 1) * BowlRules.JITTER;
            BowlSim s = rack(rng, 0.07, j, 0, 1);
            longest = Math.max(longest, s.finish());
            for (int i = 0; i < 11; i++) assertTrue(Double.isFinite(s.x[i]) && Double.isFinite(s.y[i]) && Math.abs(s.x[i]) < 1.0 && s.y[i] > -0.3 && s.y[i] < 3 && s.z[i] > BowlSim.BACK - 0.2, "body " + i + " " + s.x[i] + " " + s.y[i] + " " + s.z[i]);
            if (s.standing() == 0) strikes++;
        }
        System.out.println("bowling: pocket strikes " + strikes * 100 / n + "%, longest " + longest + " ticks");
        assertTrue(strikes > n * 0.50 && strikes < n * 0.92, "strikes " + strikes);
        assertTrue(longest <= BowlSim.MAX_TICKS);
    }

    @Test
    void gutterBallTouchesNothing() {
        BowlSim s = rack(new Random(2), 0.4, 0.05, 0, 1);
        s.finish();
        assertTrue(s.gutter);
        assertEquals(BowlRules.ALL, s.standing());
    }

    @Test
    void spinCurvesAndTimingDrifts() {
        assertTrue(BowlSim.path(0, 0, 1, 1, BowlSim.HEAD, 8)[8] > 0.2);
        assertEquals(-BowlSim.path(0, 0, 1, 1, BowlSim.HEAD, 8)[8], BowlSim.path(0, 0, -1, 1, BowlSim.HEAD, 8)[8], 1e-12);
        assertEquals(0, BowlRules.drift(0.3));
        assertTrue(BowlRules.drift(-4) > 0 && BowlRules.drift(4) < 0);
        assertEquals(0, BowlRules.timing(-0.3));
        assertEquals(-2, BowlRules.timing(-5));
    }

    /** 기름이 짧을수록 많이 휘고, 화살표까지는 어느 기름이나 거의 같아 보인다. */
    @Test
    void shortOilHooksMore() {
        double[] end = new double[3], arrows = new double[3];
        for (int o = 0; o < 3; o++) {
            end[o] = -BowlSim.path(0, 0, -0.7, o, BowlSim.HEAD, 1)[1];
            arrows[o] = -BowlSim.path(0, 0, -0.7, o, -2.7, 1)[1];
        }
        assertTrue(end[0] > end[1] + 0.05 && end[1] > end[2] + 0.05, end[0] + " " + end[1] + " " + end[2]);
        assertTrue(arrows[0] - arrows[2] < 0.05);
    }

    /** 스트라이크는 솜씨를 탄다: 휘는 공을 정확히 놓으면 거의 되고, 놓는 때가 흔들리면 뚝 떨어진다. */
    @Test
    void strikesNeedGoodRelease() {
        double sharp = strikes(0, 0), good = strikes(0.8, 0.0035), casual = strikes(1.5, 0.006);
        System.out.printf("bowling: hook strikes sharp %.0f%%, good %.0f%%, casual %.0f%%%n", sharp * 100, good * 100, casual * 100);
        assertTrue(sharp > 0.85);
        assertTrue(good > 0.30 && good < 0.62, "" + good);
        assertTrue(casual > 0.12 && casual < 0.42, "" + casual);
    }

    /** 놓는 때(틱)와 겨눈 기울기가 그만큼 흔들리는 사람의 스트라이크 비율. */
    private static double strikes(double timing, double aim) {
        Random r = new Random(3);
        int n = 200, k = 0;
        for (int i = 0; i < n; i++) {
            BowlSim s = rack(r, 0.25, 0.016 + r.nextGaussian() * aim + BowlRules.drift(r.nextGaussian() * timing) + (r.nextDouble() + r.nextDouble() - 1) * BowlRules.JITTER, -0.7, 1);
            s.finish();
            if (s.standing() == 0) k++;
        }
        return k / (double) n;
    }

    /** 남은 핀 하나만 다시 세워도 공이 지나가면 넘어지고, 비켜 가면 그대로 서 있다. */
    @Test
    void singlePinSpare() {
        for (int pin = 0; pin < 10; pin++) {
            double[] px = new double[10], pz = new double[10];
            px[pin] = BowlSim.SPOT[pin][0];
            pz[pin] = BowlSim.SPOT[pin][1];
            BowlSim hit = new BowlSim(1 << pin, px, pz, px[pin] * 0.4, px[pin] * 0.6 / -pz[pin], 0, BowlSim.SPEED, 1);
            hit.finish();
            assertEquals(0, hit.standing(), "pin " + pin);
            double miss = px[pin] > 0 ? -0.3 : 0.3;
            BowlSim by = new BowlSim(1 << pin, px, pz, miss, 0, 0, BowlSim.SPEED, 1);
            by.finish();
            assertEquals(1 << pin, by.standing(), "pin " + pin);
        }
    }

    // ------------------------------------------------------------------ 모양

    @Test
    void laneCellsFitTheLongPartBlock() {
        Set<Integer> depth = new HashSet<>();
        for (int[] c : BowlTable.SHAPE.partCells()) {
            assertTrue(c[2] >= LongTablePartBlock.FAR && c[2] <= TableShape.MAX_Z);
            assertTrue(Math.abs(c[0]) <= 1 && c[1] >= 0 && c[1] <= 2);
            depth.add(c[2]);
        }
        for (int z = LongTablePartBlock.FAR; z <= 0; z++) assertTrue(depth.contains(z), "row " + z);
    }

    @Test
    void buttonsAreFoundAndTheLaneIsNotAButton() {
        for (int b = 1; b < BowlTable.BUTTON.length; b++) {
            double[] q = BowlTable.BUTTON[b], r = BowlTable.ROW[(int) q[0]];
            assertEquals(b, BowlTable.zone(BowlTable.PANEL_X + (q[1] + q[2]) / 2, (r[0] + r[1]) / 2, BowlTable.PANEL_Z));
        }
        assertEquals(BowlTable.LANE, BowlTable.zone(0, BowlTable.LANE_Y, -1));
        assertEquals(BowlTable.STANCE_Z, BowlTable.stepZ(0), 1e-9);
        assertEquals(BowlTable.SLIDE_Z, BowlTable.stepZ(1), 1e-9);
        for (double u = 0; u < 1; u += 0.05) assertTrue(BowlTable.stepZ(u + 0.05) < BowlTable.stepZ(u));
    }
}
