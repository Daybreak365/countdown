package dev.newyear.countdown.casino;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 복불복 돌림판 규칙: 기대 반환은 위험 낮음 90%·보통 95%·높음 93.75%, 위험이 높을수록 크게 오르내리고, 배수는 0.1 단위로 딱 떨어진다. */
class LuckRulesTest {
    @Test
    void returnPerWheel() {
        assertEquals(LuckRules.RINGS, LuckRules.TENTHS.length);
        double[] rtp = {0.90, 0.95, 0.9375};
        int[] segments = {20, 20, 32};
        for (int r = 0; r < LuckRules.RINGS; r++) {
            assertEquals(segments[r], LuckRules.segments(r));
            assertEquals(segments[r], WheelGame.byRing(r).segments);
            assertEquals(rtp[r], LuckRules.rtp(r), 1e-12, LuckRules.IDS[r]);
            // 10 의 배수로 걸면 소수점 없이 딱 떨어진다: 칸을 한 번씩 다 돌려 본 합
            long back = 0;
            for (int s = 0; s < segments[r]; s++) back += LuckRules.returnFor(r, 100, s);
            assertEquals(Math.round(100 * segments[r] * rtp[r]), back);
        }
    }

    @Test
    void lowRiskHasNoBreakEvenAndOneHalfTier() {
        int half = 0, even = 0, wins = 0;
        for (int t : LuckRules.TENTHS[LuckRules.LOW]) {
            if (t == 5) half++;
            if (t == LuckRules.UNIT) even++;
            if (t > LuckRules.UNIT) wins++;
        }
        assertEquals(4, half);
        assertEquals(0, even);
        assertEquals(9, wins);
        assertEquals(9, LuckRules.evenOrBetter(LuckRules.LOW));
    }

    @Test
    void riskGrowsOutward() {
        double prev = -1;
        for (int r = 0; r < LuckRules.RINGS; r++) {
            double mean = LuckRules.rtp(r), var = 0;
            for (int t : LuckRules.TENTHS[r]) var += Math.pow(t / (double) LuckRules.UNIT - mean, 2);
            var /= LuckRules.segments(r);
            assertTrue(var > prev, "바깥 고리일수록 분산이 크다: " + LuckRules.IDS[r]);
            prev = var;
        }
        // 위험 낮음은 꽝이 없고, 위험 높음은 이기는 칸이 ×30 하나뿐
        for (int t : LuckRules.TENTHS[LuckRules.LOW]) assertTrue(t > 0);
        assertEquals(1, LuckRules.evenOrBetter(LuckRules.HIGH));
        assertEquals(LuckRules.TOP, LuckRules.best(LuckRules.HIGH));
        assertEquals("30", LuckRules.number(LuckRules.TOP));
    }

    @Test
    void highRiskIsOneJackpotAmongBlanks() {
        int found = 0;
        for (int s = 0; s < LuckRules.segments(LuckRules.HIGH); s++) {
            int t = LuckRules.tenths(LuckRules.HIGH, s);
            if (LuckRules.jackpot(s)) {
                found++;
                assertEquals(LuckRules.TOP, t);
            } else assertEquals(0, t);
        }
        assertEquals(1, found);
        assertFalse(LuckRules.jackpot(-1));
        // 다른 휠에는 ×30 칸이 없다
        assertTrue(LuckRules.best(LuckRules.LOW) < LuckRules.TOP);
        assertTrue(LuckRules.best(LuckRules.MID) < LuckRules.TOP);
    }

    @Test
    void sameValuesAreNotNeighbours() {
        for (int r = 0; r < LuckRules.RINGS; r++) {
            for (int s = 0; s < LuckRules.segments(r); s++) {
                int a = LuckRules.tenths(r, s), b = LuckRules.tenths(r, s + 1);
                if (a != 0) assertNotEquals(a, b, LuckRules.IDS[r] + " 칸 " + s);
            }
        }
    }

    @Test
    void partialReturnsRoundDown() {
        int partial = -1;
        int half = -1;
        for (int s = 0; s < LuckRules.segments(LuckRules.LOW); s++) {
            if (LuckRules.tenths(LuckRules.LOW, s) == 2) partial = s;
            if (LuckRules.tenths(LuckRules.LOW, s) == 5) half = s;
        }
        assertEquals(10, LuckRules.returnFor(LuckRules.LOW, 50, partial));   // ×0.2
        assertEquals(0, LuckRules.returnFor(LuckRules.LOW, 1, partial));     // 1 칩의 0.2 는 버림
        assertEquals(25, LuckRules.returnFor(LuckRules.LOW, 50, half));      // ×0.5
        assertEquals(2, LuckRules.returnFor(LuckRules.LOW, 5, half));        // 2.5 는 버림
        assertEquals(0, LuckRules.returnFor(LuckRules.LOW, 50, -1));
        assertEquals("0.2", LuckRules.number(2));
        assertEquals("0.5", LuckRules.number(5));
        assertEquals("1.2", LuckRules.number(12));
        assertEquals("2", LuckRules.number(20));
        assertEquals("12", LuckRules.number(120));
    }

    @Test
    void gameDispatch() {
        assertEquals(20, WheelGame.LUCK_LOW.segments);
        assertEquals(32, WheelGame.LUCK_HIGH.segments);
        assertEquals(42, WheelGame.FORTUNE.segments);
        assertEquals(WheelGame.LUCK_HIGH, WheelGame.byRing(LuckRules.HIGH));
        int jack = -1;
        for (int s = 0; s < WheelGame.LUCK_HIGH.segments; s++) if (LuckRules.jackpot(s)) jack = s;
        // 복불복은 휠 전체에 건 것이라 자리와 상관없이 휠의 배수만큼 돌려받는다
        assertEquals(3000, WheelGame.LUCK_HIGH.returnFor(0, 100, jack));
        assertEquals(LuckRules.returnFor(LuckRules.LOW, 100, jack), WheelGame.LUCK_LOW.returnFor(0, 100, jack));
        assertTrue(WheelGame.LUCK_HIGH.jackpot(jack));
        assertTrue(WheelGame.LUCK_HIGH.hitsJackpot(0, jack));
        assertFalse(WheelGame.LUCK_LOW.jackpot(jack));
        assertFalse(WheelGame.LUCK_MID.hitsJackpot(0, jack));
        // 일반 돌림판: 자리는 배수 종류다. 휠이 그 배수의 어느 칸에 서도 이긴다 (칸 0 은 ×40 복)
        assertTrue(WheelGame.FORTUNE.validSpot(WheelRules.JACKPOT));
        assertFalse(WheelGame.FORTUNE.validSpot(WheelRules.KINDS));
        assertTrue(WheelGame.FORTUNE.hitsJackpot(WheelRules.JACKPOT, 0));
        assertEquals(4000, WheelGame.FORTUNE.returnFor(WheelRules.JACKPOT, 100, 0));
        int hits = 0;
        for (int s = 0; s < WheelRules.SEGMENTS; s++) if (WheelGame.FORTUNE.returnFor(0, 100, s) == 200) hits++;
        assertEquals(WheelRules.COUNT[0], hits);   // ×2 백 은 휠의 ×2 칸 스무 곳 어디에 서도 이긴다
        assertEquals(0, WheelGame.FORTUNE.returnFor(0, 100, 0));
    }

    @Test
    void bigSegmentsPerWheel() {
        for (WheelGame g : new WheelGame[]{WheelGame.LUCK_LOW, WheelGame.LUCK_MID, WheelGame.LUCK_HIGH}) {
            int big = 0;
            for (int s = 0; s < g.segments; s++) if (g.big(s)) big++;
            assertTrue(big > 0, g + " 에 축하할 칸이 없다");
        }
    }
}
