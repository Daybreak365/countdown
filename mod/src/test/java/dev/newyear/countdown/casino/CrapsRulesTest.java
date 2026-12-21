package dev.newyear.countdown.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class CrapsRulesTest {
    private static final long W = CrapsRules.WAIT;

    @Test
    void comeOut() {
        long[] pass = {0, 0, W, W, W, 200, W, W, W, 200, 0}, dont = {200, 200, W, W, W, 0, W, W, W, 0, 100};
        for (int s = 2; s <= 12; s++) {
            assertEquals(pass[s - 2], CrapsRules.returned(CrapsRules.PASS, 100, 0, s), "pass " + s);
            assertEquals(dont[s - 2], CrapsRules.returned(CrapsRules.DONT, 100, 0, s), "dont " + s);
        }
    }

    @Test
    void point() {
        for (int s = 2; s <= 12; s++) {
            assertEquals(s == 8 ? 200 : s == 7 ? 0 : W, CrapsRules.returned(CrapsRules.PASS, 100, 8, s));
            assertEquals(s == 7 ? 200 : s == 8 ? 0 : W, CrapsRules.returned(CrapsRules.DONT, 100, 8, s));
        }
        assertEquals(6, CrapsRules.next(0, 6));
        assertEquals(0, CrapsRules.next(0, 7));
        assertEquals(0, CrapsRules.next(0, 12));
        assertEquals(6, CrapsRules.next(6, 8));
        assertEquals(0, CrapsRules.next(6, 6));
        assertEquals(0, CrapsRules.next(6, 7));
        assertTrue(CrapsRules.sevenOut(6, 7));
        assertFalse(CrapsRules.sevenOut(0, 7));
    }

    @Test
    void numbersStayAndRoundDown() {
        assertEquals(280, CrapsRules.returned(CrapsRules.NUMBER, 100, 0, 4));
        assertEquals(215, CrapsRules.returned(CrapsRules.NUMBER + 2, 100, 5, 6));
        assertEquals(2, CrapsRules.returned(CrapsRules.NUMBER + 3, 1, 5, 8));
        assertEquals(0, CrapsRules.returned(CrapsRules.NUMBER + 3, 100, 0, 7));
        assertEquals(W, CrapsRules.returned(CrapsRules.NUMBER + 3, 100, 0, 9));
        assertEquals("×2.8", CrapsRules.mult(CrapsRules.NUMBER));
        assertEquals("×2.4", CrapsRules.mult(CrapsRules.NUMBER + 1));
        assertEquals("×2.15", CrapsRules.mult(CrapsRules.NUMBER + 2));
    }

    private static int ways(int sum) {
        return 6 - Math.abs(sum - 7);
    }

    /** 결과가 날 때까지 굴렸을 때 한 칩이 돌아오는 몫. */
    private static double rtp(int zone, int point) {
        double back = 0, wait = 0, all = 0;
        for (int s = 2; s <= 12; s++) {
            long r = CrapsRules.returned(zone, 100, point, s);
            all += ways(s);
            if (r != W) back += ways(s) * r / 100.0;
            else if (zone <= CrapsRules.DONT && point == 0) back += ways(s) * rtp(zone, s);
            else wait += ways(s);
        }
        return back / (all - wait);
    }

    @Test
    void returnsStayBelowOne() {
        assertEquals(0.98586, rtp(CrapsRules.PASS, 0), 1e-5);
        assertEquals(0.98636, rtp(CrapsRules.DONT, 0), 1e-5);
        assertEquals(35 / 36.0, rtp(CrapsRules.FIELD, 0), 1e-9);
        for (int i = 0; i < 6; i++) {
            double r = rtp(CrapsRules.NUMBER + i, 0);
            assertTrue(r > 0.93 && r < 0.98, "number " + CrapsRules.NUMBERS[i] + " " + r);
        }
    }

    @Test
    void zonesHoldChips() {
        for (int zone = 0; zone < CrapsRules.ZONES; zone++) {
            List<double[]> taken = new ArrayList<>();
            double[] r = CrapsTable.rect(zone);
            for (int i = 0; i < 6; i++) {
                double[] p = CrapsTable.stackSpot(zone, (r[0] + r[2]) / 2, (r[1] + r[3]) / 2, taken);
                assertEquals(zone, CrapsTable.zoneAt(p[0], p[1]), "zone " + zone);
                for (double[] t : taken) assertTrue(Math.hypot(t[0] - p[0], t[1] - p[1]) >= ChipSpots.STACK_GAP - 1e-6, "zone " + zone + " #" + i);
                taken.add(p);
            }
        }
    }

    /** 주사위는 벽 안쪽에 멈추고, 칩이 몇 없으면 칩과 서로를 피한다. */
    @Test
    void diceLandClear() {
        Random rng = new Random(5);
        List<double[]> taken = new ArrayList<>();
        for (int zone = 0; zone < CrapsRules.ZONES; zone++) taken.add(CrapsTable.stackSpot(zone, 0, 0, List.of()));
        for (int n = 0; n < 500; n++) {
            double[][] p = CrapsTable.spots(rng, taken);
            assertTrue(Math.hypot(p[0][0] - p[1][0], p[0][1] - p[1][1]) > CrapsTable.DIE * 1.42);
            for (double[] d : p) {
                assertTrue(d[0] < CrapsTable.WALL_X && Math.abs(d[1] - CrapsTable.CZ) < 0.75);
                for (double[] t : taken) assertTrue(Math.hypot(d[0] - t[0], d[1] - t[1]) > 0.12);
            }
        }
    }

    /** 서 있는 사람의 눈에서 패스 줄과 버튼으로 가는 시선이 앞 난간의 판정에 걸리지 않는다. */
    @Test
    void frontRailDoesNotBlockTheEye() {
        double eyeY = 1.62, eyeZ = 1.95, inner = 0.925, rail = CrapsTable.TOP + 0.05;
        for (double z : new double[]{0.62, 0.7, CrapsTable.BTN_Z, 0.8}) {
            double y = CrapsTable.TOP + (eyeY - CrapsTable.TOP) * (inner - z) / (eyeZ - z);
            assertTrue(y > rail, "z " + z);
        }
    }
}
