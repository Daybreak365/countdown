package dev.newyear.countdown.casino;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class PoolSimTest {
    private final double[] x = new double[PoolSim.BALLS], z = new double[PoolSim.BALLS];
    private final boolean[] on = new boolean[PoolSim.BALLS];

    private PoolSim.Run shoot(double dx, double dz, double power, double side, double top) {
        double l = Math.hypot(dx, dz);
        return PoolSim.run(x, z, on, new PoolSim.Shot(dx / l, dz / l, power, side, top), false, null);
    }

    private void put(int ball, double px, double pz) {
        x[ball] = px;
        z[ball] = pz;
        on[ball] = true;
    }

    @Test
    void breakSpreadsTheRackAndEverythingStaysOnTheTable() {
        int sunk = 0, longest = 0;
        for (int seed = 0; seed < 40; seed++) {
            Arrays.fill(on, true);
            PoolSim.rack(x, z, seed);
            Random rng = new Random(seed);
            z[0] = (rng.nextDouble() - 0.5) * 0.4;
            PoolSim.Run r = shoot(PoolSim.FOOT - PoolSim.HEAD, -z[0], 1, 0, 0);
            sunk += (int) r.sunk.stream().filter(b -> b != 0).count();
            longest = Math.max(longest, r.ticks());
            assertTrue(r.first > 0);
            int moved = 0;
            for (int b = 0; b < PoolSim.BALLS; b++) {
                if (!r.on[b]) continue;
                assertTrue(Math.abs(r.x[b]) <= PoolSim.HX + 0.09 && Math.abs(r.z[b]) <= PoolSim.HZ + 0.11, "ball " + b + " at " + r.x[b] + ", " + r.z[b]);
                for (int c = 0; c < b; c++) if (r.on[c]) assertTrue(Math.hypot(r.x[b] - r.x[c], r.z[b] - r.z[c]) > 2 * PoolSim.R - 0.002, "overlap " + b + " " + c);
                if (Math.hypot(r.x[b] - x[b], r.z[b] - z[b]) > 0.1) moved++;
            }
            assertTrue(moved >= 7, "break moved only " + moved);
        }
        System.out.println("break: " + sunk / 40.0 + " balls per break, longest " + longest / 20.0 + " s");
        assertTrue(sunk > 15 && sunk < 130);
        assertTrue(longest < 16 * 20);
    }

    @Test
    void sameShotGivesTheSameResult() {
        Arrays.fill(on, true);
        PoolSim.rack(x, z, 5);
        PoolSim.Run a = shoot(1, 0.03, 0.9, 0.4, -0.5), b = PoolSim.run(x, z, on, new PoolSim.Shot(1 / Math.hypot(1, 0.03), 0.03 / Math.hypot(1, 0.03), 0.9, 0.4, -0.5), true, null);
        assertArrayEquals(a.x, b.x);
        assertArrayEquals(a.z, b.z);
        assertEquals(a.hits, b.hits);
        assertEquals(b.at.size(), b.turn.size());
    }

    @Test
    void straightShotFollowsStopsOrDrawsByTheTip() {
        put(0, -0.4, 0);
        put(3, 0, 0);
        double stun = shoot(1, 0, 0.4, 0, -0.3).x[0], follow = shoot(1, 0, 0.4, 0, 0.6).x[0], draw = shoot(1, 0, 0.4, 0, -1).x[0], hit = -2 * PoolSim.R;
        System.out.println("cue ball after a straight hit: follow " + follow + ", low " + stun + ", draw " + draw);
        assertTrue(follow > hit + 0.15);
        assertTrue(draw < hit - 0.10);
        assertTrue(Math.abs(stun - hit) < 0.25);
    }

    @Test
    void aimLineTellsWhereTheObjectBallGoes() {
        Random rng = new Random(3);
        for (int i = 0; i < 200; i++) {
            Arrays.fill(on, false);
            put(0, -0.7, (rng.nextDouble() - 0.5) * 0.8);
            put(5, 0.1, (rng.nextDouble() - 0.5) * 0.6);
            double a = Math.atan2(z[5] - z[0], x[5] - x[0]) + (rng.nextDouble() - 0.5) * 0.10, dx = Math.cos(a), dz = Math.sin(a);
            PoolSim.Aim m = PoolSim.aim(x, z, on, dx, dz);
            if (m.ball() != 5 || m.full() < 0.2) continue;
            PoolSim.Run r = PoolSim.run(x, z, on, new PoolSim.Shot(dx, dz, 0.3, 0, 0), false, null);
            assertEquals(5, r.first);
            double t = r.hits.get(0).at() + 6, ex = r.px(5, t) - x[5], ez = r.pz(5, t) - z[5], l = Math.hypot(ex, ez);
            assertEquals(1, (ex * m.ox() + ez * m.oz()) / l, 2e-4, "object ball direction");
        }
    }

    @Test
    void sideSpinTurnsTheReboundTheRightWay() {
        put(0, 0, 0);
        // 오른쪽 쿠션으로 곧장: 오른쪽 당점이면 보는 쪽에서 오른쪽(+z)으로 튄다
        assertTrue(shoot(1, 0, 0.5, 1, 0).z[0] > 0.1);
        assertTrue(shoot(1, 0, 0.5, -1, 0).z[0] < -0.1);
        assertEquals(0, shoot(1, 0, 0.5, 0, 0).z[0], 1e-6);
    }

    @Test
    void ballsRollIntoEveryPocket() {
        for (int k = 0; k < 6; k++) {
            double[] p = PoolSim.POCKETS[k];
            Arrays.fill(on, false);
            put(0, p[0] * 0.3, p[1] * 0.3);
            assertEquals(List.of(0), shoot(p[0] * 0.7, p[1] * 0.7, 0.35, 0, 0).sunk, "pocket " + k);
            assertEquals(k, shoot(p[0] * 0.7, p[1] * 0.7, 0.35, 0, 0).sunkIn[0]);
        }
    }

    @Test
    void rackHoldsEveryBallOnce() {
        for (int s = 0; s < 20; s++) {
            PoolSim.rack(x, z, s);
            for (int b = 1; b < 16; b++) for (int c = 1; c < b; c++) assertTrue(Math.hypot(x[b] - x[c], z[b] - z[c]) >= 2 * PoolSim.R);
            assertEquals(0, z[8], 1e-9);
            assertEquals(PoolSim.FOOT, x[1], 1e-9);
        }
    }

    @Test
    void judgesTheEightBall() {
        Arrays.fill(on, false);
        put(0, 0.6, 0);
        put(8, 0.9, 0.3125);
        put(12, -0.5, 0);
        PoolSim.Run r = pot(8);
        assertTrue(PoolRules.judge(on, PoolRules.SOLID, false, r).won());
        assertTrue(PoolRules.judge(on, PoolRules.STRIPE, false, r).lost());
        assertTrue(PoolRules.judge(on, PoolRules.OPEN, true, r).spot());
        put(9, 0.9, 0.3125);
        on[8] = false;
        r = pot(9);
        assertEquals(new PoolRules.Verdict(PoolRules.CLEAN, true, PoolRules.STRIPE, false, false, false), PoolRules.judge(on, PoolRules.OPEN, false, r));
        assertEquals(PoolRules.WRONG, PoolRules.judge(on, PoolRules.SOLID, false, r).foul());
        assertEquals(PoolRules.OPEN, PoolRules.judge(on, PoolRules.OPEN, true, r).group());
    }

    /** 오른쪽 아래 구석 구멍에 곧장 넣는다. */
    private PoolSim.Run pot(int ball) {
        double[] p = PoolSim.POCKETS[5];
        double ox = p[0] - x[ball], oz = p[1] - z[ball], l = Math.hypot(ox, oz), gx = x[ball] - ox / l * 2 * PoolSim.R, gz = z[ball] - oz / l * 2 * PoolSim.R;
        PoolSim.Run r = shoot(gx - x[0], gz - z[0], 0.3, 0, -0.6);
        assertEquals(List.of(ball), r.sunk);
        return r;
    }

    @Test
    void snowmanFinishesGamesAtAFriendlyLevel() {
        int shots = 0, turns = 0, potted = 0, games = 24, fouls = 0;
        long nanos = 0;
        for (int g = 0; g < games; g++) {
            Random rng = new Random(g);
            Arrays.fill(on, true);
            PoolSim.rack(x, z, g);
            int[] group = new int[2];
            int who = 0, n = 0;
            boolean breaking = true, hand = true;
            while (true) {
                assertTrue(++n < 250, "game never ends");
                long t = System.nanoTime();
                PoolAi.Plan p = PoolAi.plan(x, z, on, group[who], breaking, hand, rng);
                nanos += System.nanoTime() - t;
                assertTrue(PoolSim.canPlace(x, z, on, p.x(), p.z(), false) || !hand);
                x[0] = p.x();
                z[0] = p.z();
                PoolSim.Run r = PoolSim.run(x, z, on, p.shot(), false, null);
                PoolRules.Verdict v = PoolRules.judge(on, group[who], breaking, r);
                shots++;
                potted += v.again() ? 1 : 0;
                fouls += v.foul() == 0 ? 0 : 1;
                if (v.won() || v.lost()) break;
                System.arraycopy(r.x, 0, x, 0, 16);
                System.arraycopy(r.z, 0, z, 0, 16);
                System.arraycopy(r.on, 0, on, 0, 16);
                if (v.spot()) put(8, PoolSim.FOOT, 0.4);
                if (v.group() != group[who]) {
                    group[who] = v.group();
                    group[1 - who] = 3 - v.group();
                }
                breaking = false;
                hand = v.foul() != 0;
                on[0] = true;
                if (hand) {
                    x[0] = PoolSim.HEAD;
                    z[0] = 0;
                }
                if (!v.again()) {
                    who = 1 - who;
                    turns++;
                }
            }
        }
        System.out.printf("snowman: %.1f shots a game, pots %.0f%%, fouls %.0f%%, %.1f ms a plan%n", shots / (double) games, 100.0 * potted / shots, 100.0 * fouls / shots, nanos / 1e6 / shots);
        assertTrue(potted > shots * 0.25 && potted < shots * 0.75);
    }
}
