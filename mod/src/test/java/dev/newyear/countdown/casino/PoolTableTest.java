package dev.newyear.countdown.casino;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import org.junit.jupiter.api.Test;

class PoolTableTest {
    private static boolean onTable(double[] p) {
        return Math.abs(p[0]) < PoolTable.OX + 0.28 && Math.abs(p[1]) < PoolTable.OZ + 0.28;
    }

    @Test
    void shooterNeverStandsInTheTable() {
        Random r = new Random(1);
        for (int i = 0; i < 50_000; i++) {
            double a = r.nextDouble() * Math.PI * 2, x = (r.nextDouble() * 2 - 1) * PoolSim.HX, z = (r.nextDouble() * 2 - 1) * PoolSim.HZ;
            double[] s = PoolTable.stand(x, z, Math.cos(a), Math.sin(a));
            assertFalse(onTable(s), s[0] + " " + s[1]);
        }
        for (double[] d : new double[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) assertFalse(onTable(PoolTable.stand(0, 0, d[0], d[1])));
    }

    /** 당구대를 뚫지 않고 돌아서, 정해진 걸음 안에 도착한다. */
    @Test
    void walkingGoesRoundTheTable() {
        Random r = new Random(2);
        for (int i = 0; i < 3_000; i++) {
            double[] at = around(r), to = around(r);
            int n = 0;
            while (Math.hypot(at[0] - to[0], at[1] - to[1]) > 1e-6) {
                double[] next = PoolTable.walk(at, to, 0.15);
                assertTrue(Math.hypot(next[0] - at[0], next[1] - at[1]) <= 0.1501);
                assertFalse(onTable(next), next[0] + " " + next[1]);
                at = next;
                assertTrue(++n < 60, "stuck");
            }
        }
    }

    private static double[] around(Random r) {
        double a = r.nextDouble() * Math.PI * 2;
        return PoolTable.stand((r.nextDouble() * 2 - 1) * PoolSim.HX, (r.nextDouble() * 2 - 1) * PoolSim.HZ, Math.cos(a), Math.sin(a));
    }

    @Test
    void railButtonsWorkFromBothSides() {
        for (int b = 1; b < PoolTable.BUTTON.length; b++) for (int side = -1; side <= 1; side += 2)
            assertEquals(b, PoolTable.zone(PoolTable.BUTTON[b][0] * side, PoolTable.RAIL_TOP, PoolTable.CZ + PoolTable.BTN_Z * side));
        assertEquals(PoolTable.NONE, PoolTable.zone(0, PoolTable.TOP, PoolTable.CZ));
    }
}
