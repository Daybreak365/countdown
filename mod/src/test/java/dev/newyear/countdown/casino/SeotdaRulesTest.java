package dev.newyear.countdown.casino;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class SeotdaRulesTest {
    /** 월과 광·열끗(true)·띠(false) 로 카드 번호. */
    private static int c(int month, boolean main) {
        return (month - 1) * 2 + (main ? 0 : 1);
    }

    private static int[] h(int a, boolean x, int b, boolean y) {
        return new int[]{c(a, x), c(b, y)};
    }

    private static int s(int[] h) {
        return SeotdaRules.score(h[0], h[1]);
    }

    @Test
    void ranking() {
        int[][] order = {h(3, true, 8, true), h(1, true, 8, true), h(10, true, 10, false), h(9, true, 9, false), h(1, true, 1, false), h(1, false, 2, true), h(1, true, 4, false),
                h(9, false, 1, true), h(1, false, 10, true), h(10, true, 4, true), h(4, false, 6, true), h(2, true, 7, false), h(3, false, 5, true), h(5, true, 6, false), h(2, true, 8, true)};
        for (int i = 1; i < order.length; i++) assertTrue(s(order[i - 1]) > s(order[i]), i + "");
        assertEquals(s(h(1, true, 3, true)), s(h(1, true, 8, true)));
        assertEquals(9, s(h(2, true, 7, false)));
        assertEquals(0, s(h(2, true, 8, true)));
        assertEquals(1, s(h(3, false, 8, false)));   // 광이 아니면 그냥 한 끗
        assertArrayEquals(new int[]{SeotdaRules.TTAENG, 10}, SeotdaRules.name(s(order[2])));
        assertArrayEquals(new int[]{SeotdaRules.ALI, 0}, SeotdaRules.name(s(order[5])));
        assertArrayEquals(new int[]{SeotdaRules.SERYUK, 0}, SeotdaRules.name(s(order[10])));
        assertArrayEquals(new int[]{SeotdaRules.KKEUT, 9}, SeotdaRules.name(s(order[11])));
        for (int a = 0; a < 20; a++) for (int b = 0; b < 20; b++) if (a != b) assertEquals(SeotdaRules.score(a, b), SeotdaRules.score(b, a));
    }

    @Test
    void specialHands() {
        int[] am = h(4, true, 7, true), jab = h(3, true, 7, true), gusa = h(4, false, 9, true), big = h(4, true, 9, true);
        int[] g18 = h(1, true, 8, true), g38 = h(3, true, 8, true), t9 = h(9, true, 9, false), t10 = h(10, true, 10, false), ali = h(1, false, 2, true), k5 = h(2, true, 3, false);
        assertEquals(List.of(0), SeotdaRules.winners(new int[][]{am, g18, k5}, true));
        assertEquals(List.of(1), SeotdaRules.winners(new int[][]{am, g38}, true));
        assertEquals(List.of(1), SeotdaRules.winners(new int[][]{am, k5}, true));
        assertEquals(List.of(0), SeotdaRules.winners(new int[][]{jab, t9}, true));
        assertEquals(List.of(1), SeotdaRules.winners(new int[][]{jab, t10}, true));
        assertEquals(List.of(1), SeotdaRules.winners(new int[][]{jab, k5}, true));
        assertEquals(List.of(), SeotdaRules.winners(new int[][]{gusa, ali}, true));
        assertEquals(List.of(1), SeotdaRules.winners(new int[][]{gusa, h(5, true, 5, false)}, true));
        assertEquals(List.of(), SeotdaRules.winners(new int[][]{big, h(8, true, 8, false)}, true));
        assertEquals(List.of(1), SeotdaRules.winners(new int[][]{big, t10}, true));
        assertEquals(List.of(1), SeotdaRules.winners(new int[][]{gusa, ali}, false));
        assertEquals(List.of(0, 2), SeotdaRules.winners(new int[][]{h(2, true, 3, false), null, h(6, true, 9, false)}, true));
    }

    @Test
    void bestTwoOfThree() {
        assertEquals(0, SeotdaRules.best(new int[]{c(3, true), c(8, true), c(8, false)}));   // 삼팔광땡 > 팔땡
        assertEquals(1, SeotdaRules.best(new int[]{c(5, true), c(4, true), c(5, false)}));
        assertEquals(2, SeotdaRules.best(new int[]{c(6, true), c(1, false), c(2, false)}));
        for (int a = 0; a < 20; a++) for (int b = 0; b < 20; b++) for (int d = 0; d < 20; d++) {
            if (a == b || b == d || a == d) continue;
            int[] h = {a, b, d}, w = SeotdaRules.pair(h, SeotdaRules.best(h));
            assertEquals(Math.max(SeotdaRules.score(a, b), Math.max(SeotdaRules.score(a, d), SeotdaRules.score(b, d))), s(w));
        }
    }

    @Test
    void handPacketKeepsEverything() {
        for (int a = -1; a < 20; a++) for (int shown = -1; shown < 2; shown++) for (int pick = -1; pick < 3; pick++) {
            int[] cards = {a, 19 - Math.max(0, a), a < 0 ? -1 : 7};
            assertArrayEquals(new int[]{cards[0], cards[1], cards[2], shown, pick}, new SeotdaPackets.HandS2C(null, 1, 2, SeotdaPackets.HandS2C.pack(cards, shown, pick)).unpack());
        }
    }

    /** 늘 가장 좋은 쪽(다이·콜, 쓸 두 장)을 고르는 사람도 97% 를 넘지 못한다 (모든 경우를 센다). */
    @Test
    void soloPerfectPlayStillLoses() {
        double back = 0, stake = 0;
        for (int a = 0; a < 20; a++) for (int b = a + 1; b < 20; b++) for (int up = 0; up < 20; up++) {
            if (up == a || up == b) continue;
            double call = 0;
            for (int d = 0; d < 20; d++) {
                if (d == a || d == b || d == up) continue;
                long[] sum = new long[3];
                int[] me = {a, b, d};
                int n = 0;
                for (int e = 0; e < 20; e++) for (int g = e + 1; g < 20; g++) {
                    if (e == a || e == b || e == d || e == up || g == a || g == b || g == d || g == up) continue;
                    int[] snow = {up, e, g}, sh = SeotdaRules.pair(snow, SeotdaRules.best(snow));
                    n++;
                    for (int k = 0; k < 3; k++) sum[k] += SeotdaRules.solo(SeotdaRules.pair(me, k), sh, 100, true);
                }
                call += Math.max(sum[0], Math.max(sum[1], sum[2])) / (double) n;
            }
            call /= 17;
            boolean go = call - 200 > -100;
            back += go ? call : 0;
            stake += go ? 200 : 100;
        }
        double rtp = back / stake;
        System.out.println("섯다 (혼자, 가장 잘 고를 때) " + rtp);
        assertTrue(rtp > 0.94 && rtp < 0.97, "" + rtp);
    }

    @Test
    void bettingRound() {
        SeotdaBets b = new SeotdaBets(6);
        b.start(new boolean[]{true, false, true, true, false, false}, 10, 400);
        assertEquals(30, b.pot);
        b.street(1);
        assertEquals(2, b.turn);
        assertArrayEquals(new int[]{SeotdaBets.DIE, SeotdaBets.CHECK, SeotdaBets.PPING, SeotdaBets.HALF, SeotdaBets.ALLIN}, b.actions(2));
        assertEquals(10, b.act(2, SeotdaBets.PPING));
        assertEquals(20, b.act(3, SeotdaBets.DDADANG));
        assertEquals(-1, b.act(2, SeotdaBets.CALL));   // 차례가 아니다
        assertEquals(20, b.act(0, SeotdaBets.CALL));
        assertEquals(10, b.act(2, SeotdaBets.CALL));
        assertEquals(-1, b.turn);
        assertEquals(90, b.pot);
        b.street(3);
        assertEquals(0, b.act(3, SeotdaBets.CHECK));
        assertEquals(45, b.act(0, SeotdaBets.HALF));
        assertEquals(0, b.act(2, SeotdaBets.DIE));
        assertEquals(370, b.act(3, SeotdaBets.ALLIN));
        assertArrayEquals(new int[]{SeotdaBets.DIE, SeotdaBets.CALL}, b.actions(0));
        b.act(0, SeotdaBets.CALL);
        assertEquals(-1, b.turn);
        assertEquals(400 + 400 + 30, b.pot);
        b.street(0);
        assertEquals(-1, b.turn);   // 모두 한도까지 냈다
    }

    /** 아무렇게나 천 판: 칩의 합이 늘 맞고, 베팅이 끝나면 산 사람은 모두 같은 칩을 냈다. */
    @Test
    void randomBettingAlwaysEndsEven() {
        Random r = new Random(5);
        for (int g = 0; g < 3000; g++) {
            SeotdaBets b = new SeotdaBets(6);
            boolean[] in = new boolean[6];
            for (int i = 0; i < 6; i++) in[i] = i < 2 || r.nextBoolean();
            long cap = 100 + r.nextInt(400);
            b.start(in, 10, cap);
            for (int s = 0; s < 2 && b.alive() > 1; s++) {
                b.street(r.nextInt(6));
                int guard = 0;
                while (b.turn >= 0) {
                    int[] a = b.actions(b.turn);
                    assertTrue(a.length >= 2 && ++guard < 100);
                    b.act(b.turn, a[r.nextInt(a.length)]);
                }
                long sum = 0;
                List<Long> live = new ArrayList<>();
                for (int i = 0; i < 6; i++) {
                    sum += b.paid[i];
                    assertTrue(b.paid[i] <= cap);
                    if (b.live[i]) live.add(b.paid[i]);
                }
                assertEquals(b.pot, sum);
                assertTrue(live.size() >= 1);
                if (live.size() > 1) assertEquals(1, live.stream().distinct().count());
            }
        }
    }
}
