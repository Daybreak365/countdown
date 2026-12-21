package dev.newyear.countdown.casino;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SlotRulesTest {
    /** 무늬 문자 (B M L R S F) 로 릴의 멈춤 자리를 찾는다: 가운데 줄이 그 무늬인 첫 칸. */
    static int stopFor(int reel, char sym) {
        int want = "BMLRSF".indexOf(sym);
        for (int s = 0; s < SlotRules.stops(reel); s++) if (SlotRules.STRIP[reel][s] == want) return s;
        throw new AssertionError("no " + sym + " on reel " + reel);
    }

    @Test
    void stripsHaveEveryRequiredSymbolAndOneFlake() {
        for (int r = 0; r < SlotRules.REELS; r++) {
            int[] count = new int[SlotRules.SYMBOLS];
            for (int s : SlotRules.STRIP[r]) count[s]++;
            for (int k = 0; k < SlotRules.SYMBOLS; k++) assertTrue(count[k] > 0, "reel " + r + " lacks " + SlotRules.IDS[k]);
            assertEquals(1, count[SlotRules.FLAKE], "one flake per reel keeps the jackpot on a single line");
            int[] st = SlotRules.STRIP[r];
            for (int i = 0; i < st.length; i++) assertTrue(st[i] != st[(i + 1) % st.length], "same symbol side by side on reel " + r);
        }
    }

    @Test
    void windowRowsFollowTheStrip() {
        int[] s = SlotRules.STRIP[0];
        int n = s.length;
        assertEquals(s[3], SlotRules.symbol(0, 3, 1));
        assertEquals(s[4], SlotRules.symbol(0, 3, 0));
        assertEquals(s[2], SlotRules.symbol(0, 3, 2));
        assertEquals(s[0], SlotRules.symbol(0, n - 1, 0));
        assertEquals(s[n - 1], SlotRules.symbol(0, 0, 2));
    }

    @Test
    void linePays() {
        assertEquals(250, SlotRules.linePay(SlotRules.FLAKE, SlotRules.FLAKE, SlotRules.FLAKE));
        assertEquals(100, SlotRules.linePay(SlotRules.SEVEN, SlotRules.SEVEN, SlotRules.SEVEN));
        assertEquals(8, SlotRules.linePay(SlotRules.BERRY, SlotRules.BERRY, SlotRules.BERRY));
        assertEquals(2, SlotRules.linePay(SlotRules.BERRY, SlotRules.BERRY, SlotRules.BELL));
        assertEquals(0, SlotRules.linePay(SlotRules.BERRY, SlotRules.BELL, SlotRules.BERRY));
        assertEquals(0, SlotRules.linePay(SlotRules.BELL, SlotRules.BELL, SlotRules.BAR));
    }

    @Test
    void middleLineJackpot() {
        int[] st = {stopFor(0, 'F'), stopFor(1, 'F'), stopFor(2, 'F')};
        assertEquals(0, SlotRules.jackpotLine(st));
        int[] mult = SlotRules.lineMultipliers(st);
        assertEquals(250, mult[0]);
        assertTrue(SlotRules.fixedWin(st, 10) >= 2500);
    }

    @Test
    void diagonalJackpot() {
        // 위 줄(0) - 가운데(1) - 아래(2): 첫 릴은 눈꽃이 위 줄에 오게 한 칸 앞에서 멈춘다
        int[] st = {Math.floorMod(stopFor(0, 'F') - 1, SlotRules.stops(0)), stopFor(1, 'F'), Math.floorMod(stopFor(2, 'F') + 1, SlotRules.stops(2))};
        assertEquals(SlotRules.FLAKE, SlotRules.symbol(0, st[0], 0));
        assertEquals(SlotRules.FLAKE, SlotRules.symbol(2, st[2], 2));
        assertEquals(3, SlotRules.jackpotLine(st));
    }

    @Test
    void jackpotShareScalesWithLineBet() {
        long pool = 10_000_00;   // 10,000 칩
        assertEquals(10_000, SlotRules.jackpotShare(pool, SlotRules.MAX_LINE_BET));
        assertEquals(500, SlotRules.jackpotShare(pool, 10));
        assertEquals(100, SlotRules.jackpotShare(pool, 2));
    }

    @Test
    void returnToPlayerIsAroundNinetyThreePercent() {
        double rtp = SlotRules.rtp();
        assertTrue(rtp > 0.90 && rtp < 0.95, "rtp " + rtp);
        double hit = SlotRules.hitRate();
        assertTrue(hit > 0.25 && hit < 0.5, "hit rate " + hit);
        System.out.printf("slot rtp %.4f (+%d%% jackpot), hit rate %.3f%n", rtp, SlotRules.JACKPOT_PERCENT, hit);
    }

    @Test
    void totalBetCoversFiveLines() {
        assertArrayEquals(new int[]{2, 5, 10, 20, 50, 100, 200}, SlotRules.LINE_BETS);
        assertEquals(500, SlotRules.totalBet(100));
    }
}
