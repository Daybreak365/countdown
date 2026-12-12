package dev.newyear.countdown.casino;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 돌림판 규칙: 칸 수·배수, 모든 배수의 기대 반환이 같고, 칸 배치가 고르게 흩어져 있다. */
class WheelRulesTest {
    @Test
    void segmentCountsMatchTheWheel() {
        int[] seen = new int[WheelRules.KINDS];
        for (int k : WheelRules.WHEEL) seen[k]++;
        assertArrayEquals(WheelRules.COUNT, seen);
        int total = 0;
        for (int c : WheelRules.COUNT) total += c;
        assertEquals(WheelRules.SEGMENTS, total);
        assertEquals(WheelRules.KINDS, WheelRules.MULT.length);
        assertEquals(WheelRules.KINDS, WheelRules.IDS.length);
        assertEquals(WheelRules.KINDS, WheelRules.COLOR.length);
        assertEquals(WheelRules.KINDS, WheelRules.INK.length);
        assertEquals(1, WheelRules.COUNT[WheelRules.JACKPOT]);
    }

    @Test
    void everyBetHasTheSameExpectedReturn() {
        for (int k = 0; k < WheelRules.KINDS; k++) {
            assertEquals(40.0 / 42.0, WheelRules.rtp(k), 1e-12, "×" + WheelRules.MULT[k]);
            // 42칸을 하나씩 다 돌려 본 평균도 같다
            long back = 0;
            for (int s = 0; s < WheelRules.SEGMENTS; s++) back += WheelRules.returnFor(k, 100, s);
            assertEquals(100 * 40, back);
        }
    }

    @Test
    void payoutIncludesTheStake() {
        int x10 = -1;
        for (int s = 0; s < WheelRules.SEGMENTS; s++) if (WheelRules.kindAt(s) == 3) x10 = s;
        assertEquals(250, WheelRules.returnFor(3, 25, x10));
        assertEquals(0, WheelRules.returnFor(0, 25, x10));
        assertEquals(0, WheelRules.returnFor(3, 25, -1));
        assertEquals(WheelRules.JACKPOT, WheelRules.kindAt(0));
        assertEquals(WheelRules.kindAt(1), WheelRules.kindAt(1 + WheelRules.SEGMENTS));
    }

    @Test
    void bigMultipliersAreSpreadOut() {
        int n = WheelRules.SEGMENTS;
        for (int s = 0; s < n; s++) {
            int a = WheelRules.kindAt(s), b = WheelRules.kindAt(s + 1);
            if (a != 0) assertNotEquals(a, b, "같은 배수가 이웃한다: 칸 " + s);
        }
        // ×2 가 세 칸 넘게 이어지지 않는다
        for (int s = 0; s < n; s++) {
            int run = 0;
            while (run < n && WheelRules.kindAt(s + run) == 0) run++;
            assertTrue(run <= 2, "×2 가 너무 길게 이어진다: 칸 " + s);
        }
    }
}
