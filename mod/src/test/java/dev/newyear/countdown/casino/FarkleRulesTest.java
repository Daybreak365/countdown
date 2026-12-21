package dev.newyear.countdown.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

class FarkleRulesTest {
    static int score(int... faces) {
        return FarkleRules.score(FarkleRules.counts(faces));
    }

    @Test
    void scoreTable() {
        assertEquals(100, score(1));
        assertEquals(50, score(5));
        assertEquals(1000, score(1, 1, 1));
        int[] three = {0, 1000, 200, 300, 400, 500, 600};
        for (int f = 1; f <= 6; f++) assertEquals(three[f], score(f, f, f), "셋 " + f);
        assertEquals(400, score(2, 2, 2, 2));
        assertEquals(800, score(2, 2, 2, 2, 2));
        assertEquals(1600, score(2, 2, 2, 2, 2, 2));
        assertEquals(8000, score(1, 1, 1, 1, 1, 1));
        assertEquals(1500, score(3, 1, 6, 2, 5, 4), "스트레이트");
        assertEquals(1000, score(2, 2, 3, 3, 6, 6), "세 쌍");
        assertEquals(1000, score(4, 4, 4, 4, 6, 6), "넷 + 둘도 세 쌍");
        assertEquals(2100, score(1, 1, 1, 1, 5, 5), "세 쌍보다 넷 + 5 둘이 높다");
        // 위키백과의 예: 1 2 3 3 3 5 → 셋 300, 또는 1 과 5 를 더해 450
        assertEquals(300, score(3, 3, 3));
        assertEquals(450, score(3, 3, 3, 1, 5));
        // 쓸모없는 주사위가 섞이면 고를 수 없다
        assertEquals(0, score(3, 3, 3, 2));
        assertEquals(0, score(2, 2));
        assertEquals(0, score());
    }

    @Test
    void farkleAndHelpers() {
        assertTrue(FarkleRules.farkled(new int[]{2, 3, 4, 6}));
        assertTrue(FarkleRules.farkled(new int[]{2, 2, 3, 3, 4, 6}));
        assertFalse(FarkleRules.farkled(new int[]{2, 2, 3, 3, 4, 4}));
        assertFalse(FarkleRules.farkled(new int[]{2, 3, 4, 5}));
        // 모든 굴림에서 파클 판정 = 고를 수 있는 것이 없음, usable = 고를 수 있는 조합들의 합집합
        for (int n = 1; n <= 6; n++) {
            int total = (int) Math.pow(6, n), bust = 0;
            for (int k = 0; k < total; k++) {
                int[] f = new int[n];
                for (int i = 0, v = k; i < n; i++, v /= 6) f[i] = v % 6 + 1;
                int union = 0;
                for (int m = 1; m < 1 << n; m++) if (FarkleRules.score(f, m) > 0) union |= m;
                assertEquals(union == 0, FarkleRules.farkled(f));
                assertEquals(union, FarkleRules.usable(f));
                if (union == 0) bust++;
            }
            assertEquals(bust / (double) total, FarkleRules.farkleChance(n), 1e-12);
        }
        assertEquals(2 / 3.0, FarkleRules.farkleChance(1), 1e-12);
        assertEquals(4, FarkleRules.left(6, 2));
        assertEquals(6, FarkleRules.left(3, 3), "핫 다이스");
        int[] f = {1, 4, 5, 4, 4, 2};
        assertEquals(550, FarkleRules.score(f, FarkleRules.bestMask(f)));
    }

    /** 사람 흉내: 점수가 가장 높은 조합을 고르고, stop 점 이상이면 멈춘다 (마지막 차례에는 넘을 때까지). */
    static int humanTurn(Random rng, int stop, int mine, int rival, int target, boolean last) {
        int turn = 0, n = 6;
        while (true) {
            int[] f = roll(rng, n);
            if (FarkleRules.farkled(f)) return 0;
            int m = FarkleRules.bestMask(f);
            turn += FarkleRules.score(f, m);
            n = FarkleRules.left(n, Integer.bitCount(m));
            if (last ? mine + turn > rival : turn >= stop || mine + turn >= target) return turn;
        }
    }

    /** decide 대로 두는 차례 (careless = 대충 두는 비율). */
    static int planTurn(Random rng, double careless, int mine, int rival, int target, boolean last) {
        int turn = 0, n = 6;
        boolean lazy = rng.nextDouble() < careless;
        while (true) {
            int[] f = roll(rng, n);
            FarkleRules.Choice c = FarkleRules.decide(f, turn, mine, rival, target, last, lazy);
            assertEquals(FarkleRules.farkled(f), c.mask() == 0);
            if (c.mask() == 0) return 0;
            int s = FarkleRules.score(f, c.mask());
            assertTrue(s > 0);
            turn += s;
            n = FarkleRules.left(n, Integer.bitCount(c.mask()));
            if (!c.roll()) return turn;
        }
    }

    static int[] roll(Random rng, int n) {
        int[] f = new int[n];
        for (int i = 0; i < n; i++) f[i] = 1 + rng.nextInt(6);
        return f;
    }

    /** 눈사람전의 기대 반환: stop > 0 이면 그 점수에서 멈추는 평범한 사람, 0 이면 가장 잘 두는 사람. */
    static double soloReturn(int stop, int games) {
        Random rng = new Random(2028);
        int target = FarkleRules.TARGETS[FarkleRules.DEFAULT_TARGET];
        double lazy = FarkleRules.careless(FarkleRules.DEFAULT_TARGET), back = 0;
        for (int g = 0; g < games; g++) {
            int[] total = new int[2];
            int who = rng.nextInt(2), reached = -1;
            while (who != reached) {
                boolean last = reached >= 0;
                total[who] += who == 1 ? planTurn(rng, lazy, total[1], total[0], target, last)
                        : stop > 0 ? humanTurn(rng, stop, total[0], total[1], target, last) : planTurn(rng, 0, total[0], total[1], target, last);
                if (reached < 0 && total[who] >= target) reached = who;
                who ^= 1;
            }
            back += total[0] > total[1] ? FarkleRules.soloReturn(100) : total[0] == total[1] ? 100 : 0;
        }
        return back / (games * 100.0);
    }

    @Test
    void soloReturn() {
        assertEquals(195, FarkleRules.soloReturn(100));
        assertEquals(19, FarkleRules.soloReturn(10), "가장 작은 판돈에서도 수수료가 0 이 되지 않는다");
        double plain = soloReturn(300, 8000), best = soloReturn(0, 8000);
        assertTrue(plain > 0.82 && plain < 0.95, "평범하게 두면 " + plain);
        assertTrue(best > plain && best < 1.12, "가장 잘 두면 " + best);
    }
}
