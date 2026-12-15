package dev.newyear.countdown.casino;

import java.util.Random;
import org.junit.jupiter.api.Test;

import static dev.newyear.countdown.casino.LotteryRules.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 복권 규칙: 회차 구성과 환급률, 등수마다 만든 칸 배치를 다시 판정하면 같은 등수가 나오는지 (세 종류 모두, 여러 씨앗),
 * 긁는 칸 자리가 복권 안에서 겹치지 않는지.
 */
class LotteryRulesTest {
    @Test
    void seriesHoldsEveryPrizeOnce() {
        Random r = new Random(1);
        for (int t = 0; t < TYPES; t++) {
            int[] pool = newSeries(t, r);
            assertEquals(SERIES[t], pool.length, IDS[t]);
            int[] got = new int[TIERS + 1];
            for (int tier : pool) got[tier]++;
            for (int k = 0; k < TIERS; k++) assertEquals(COUNT[t][k], got[k], IDS[t] + " tier " + k);
            assertEquals(SERIES[t] - winners(t), got[LOSE]);
        }
    }

    @Test
    void returnToPlayerStaysInHouseRange() {
        for (int t = 0; t < TYPES; t++) {
            double rtp = rtp(t);
            assertTrue(rtp >= 0.90 && rtp <= 0.97, IDS[t] + " rtp " + rtp);
            // 1등이 한 회차 판매액보다 크면 안 된다 (판매대가 망하는 회차가 없게)
            assertTrue(PRIZE[t][0] < PRICE[t] * SERIES[t], IDS[t]);
        }
    }

    @Test
    void generatedLayoutJudgesToItsTier() {
        for (int t = 0; t < TYPES; t++) {
            for (int tier = 0; tier <= TIERS; tier++) {
                for (int seed = 0; seed < 400; seed++) {
                    int[] l = generate(t, tier, new Random(seed * 131L + tier * 7L + t));
                    assertEquals(tier, tierOf(t, l), IDS[t] + " tier " + tier + " seed " + seed);
                    assertEquals(prizeOfTier(t, tier), prizeOf(t, l));
                }
            }
        }
    }

    @Test
    void snowWinnerHasExactlyOneTriple() {
        Random r = new Random(9);
        for (int i = 0; i < 300; i++) {
            int[] l = generate(SNOW, i % TIERS, r);
            int[] c = new int[SNOW_AMOUNTS.length];
            for (int v : l) c[v]++;
            int triples = 0;
            for (int n : c) {
                assertTrue(n <= 3);
                if (n == 3) triples++;
            }
            assertEquals(1, triples);
        }
    }

    @Test
    void sheepHasAtMostOneSheepAndDistinctLuckyNumbers() {
        Random r = new Random(3);
        for (int i = 0; i < 600; i++) {
            int[] l = generate(SHEEP, i % (TIERS + 1), r);
            assertNotEquals(l[0], l[1]);
            assertTrue(l[0] >= 1 && l[0] <= SHEEP_MAX_NUMBER && l[1] >= 1 && l[1] <= SHEEP_MAX_NUMBER);
            int sheep = 0;
            long sum = 0;
            for (int k = 0; k < SHEEP_MY; k++) {
                if (sheepNumber(l[2 + k]) == 0) sheep++;
                sum += sheepCellWin(l, k);
            }
            assertTrue(sheep <= 1);
            assertEquals(prizeOf(SHEEP, l), sum);
        }
    }

    @Test
    void bingoLinesMatchTierAndCardIsValid() {
        Random r = new Random(5);
        for (int lines = 0; lines <= 5; lines++) {
            int tier = bingoTierOfLines(lines);
            for (int i = 0; i < 200; i++) {
                int[] l = generate(BELL, tier, r);
                assertEquals(0, l[FREE]);
                int marked = bingoMarked(l, (1 << BINGO_CALLS) - 1);
                assertEquals(lines, bingoLines(marked));
                // 다 드러나기 전에는 줄 수가 더 많을 수 없다
                assertTrue(bingoLines(bingoMarked(l, (1 << 10) - 1)) <= lines);
            }
        }
        // 가운데 무료 칸만으로는 줄이 없다
        assertEquals(0, bingoLines(0));
    }

    @Test
    void cellsFitInsideTicketWithoutOverlap() {
        for (int t = 0; t < TYPES; t++) {
            for (int i = 0; i < CELLS[t]; i++) {
                int[] a = cell(t, i);
                assertTrue(a[0] >= 2 && a[1] >= 2 && a[0] + a[2] <= W[t] - 2 && a[1] + a[3] <= H[t] - 2, IDS[t] + " cell " + i);
                for (int j = i + 1; j < CELLS[t]; j++) {
                    int[] b = cell(t, j);
                    boolean overlap = a[0] < b[0] + b[2] && b[0] < a[0] + a[2] && a[1] < b[1] + b[3] && b[1] < a[1] + a[3];
                    assertFalse(overlap, IDS[t] + " cells " + i + "," + j);
                }
            }
            assertTrue(CELLS[t] <= 31, "reveal mask must fit an int");
        }
        for (int c = 0; c < CARD; c++) {
            int[] a = bingoCell(c);
            for (int i = 0; i < CELLS[BELL]; i++) {
                int[] b = cell(BELL, i);
                assertFalse(a[0] < b[0] + b[2] && b[0] < a[0] + a[2] && a[1] < b[1] + b[3] && b[1] < a[1] + a[3], "card " + c + " call " + i);
            }
        }
    }
}
