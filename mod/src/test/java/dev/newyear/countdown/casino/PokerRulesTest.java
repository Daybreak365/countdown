package dev.newyear.countdown.casino;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.newyear.countdown.casino.PokerRules.Betting;
import dev.newyear.countdown.casino.PokerRules.Pot;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class PokerRulesTest {
    /** "As Kd 9h" → 카드 번호들. */
    static List<Integer> cards(String s) {
        List<Integer> out = new ArrayList<>();
        for (String t : s.trim().split("\\s+")) {
            int r = "A23456789TJQK".indexOf(t.charAt(0));
            int u = "shdc".indexOf(t.charAt(1));
            out.add(u * 13 + r);
        }
        return out;
    }

    static int score(String s) {
        return PokerRules.best(cards(s)).score();
    }

    @Test
    void handOrder() {
        String[] ladder = {
                "As Ks Qs Js Ts",       // 로열
                "9h 8h 7h 6h 5h",       // 스트레이트 플러시
                "Qd Qh Qs Qc 2d",       // 포카드
                "Kd Kh Ks 3c 3d",       // 풀하우스
                "Ah 9h 7h 4h 2h",       // 플러시
                "Td 9s 8h 7c 6d",       // 스트레이트
                "5c 4d 3h 2s Ad",       // A-5 스트레이트 (가장 낮은 스트레이트)
                "8s 8d 8h Kc 2d",       // 트리플
                "Js Jd 4h 4c Ad",       // 투 페어
                "Js Jd 4h 3c Ad",       // 원 페어
                "As Qd 9h 7c 4d"};      // 하이 카드
        for (int i = 0; i + 1 < ladder.length; i++) {
            assertTrue(score(ladder[i]) > score(ladder[i + 1]), ladder[i] + " > " + ladder[i + 1]);
        }
        assertEquals(PokerRules.ROYAL, PokerRules.named(score(ladder[0])));
        assertEquals(PokerRules.STRAIGHT_FLUSH, PokerRules.named(score(ladder[1])));
        assertEquals(5, PokerRules.kicker(score(ladder[6]), 0), "휠의 가장 높은 끗수는 5");
        // 키커: 같은 원 페어면 다음 끗수로
        assertTrue(score("Ks Kd Ah 7c 2d") > score("Ks Kd Qh Jc Td"));
        assertEquals(score("Ks Kd Ah 7c 2d"), score("Kh Kc Ad 7s 2c"), "무늬는 상관없다");
    }

    @Test
    void bestOfSeven() {
        // 스트레이트와 플러시가 함께 있으면 플러시
        PokerRules.Best b = PokerRules.best(cards("9h 8h 7s 6h 5d 2h Kh"));
        assertEquals(PokerRules.FLUSH, PokerRules.category(b.score()));
        assertEquals(5, b.five().length);
        // 보드가 그대로 가장 좋으면 나눈다
        List<Integer> board = cards("As Ks Qs Js Ts");
        assertEquals(PokerRules.score(cards("2d 3c"), board), PokerRules.score(cards("4d 5c"), board));
        // 다섯 장이 안 되면 없음
        assertEquals(null, PokerRules.best(cards("As Kd")));
        assertEquals(PokerRules.PAIR, PokerRules.category(PokerRules.partialScore(cards("9s 9d"))));
        assertEquals(14, PokerRules.kicker(PokerRules.partialScore(cards("As 9d")), 0));
    }

    @Test
    void casinoHoldem() {
        int fours = score("4s 4d Ah 9c 2d"), threes = score("3s 3d Ah 9c 2d"), aceHigh = score("As Qd 9h 7c 4d");
        assertTrue(PokerRules.qualifies(fours));
        assertFalse(PokerRules.qualifies(threes));
        assertFalse(PokerRules.qualifies(aceHigh));
        int flush = score("Ah 9h 7h 4h 2h"), royal = score("As Ks Qs Js Ts");
        assertEquals(2, PokerRules.antePays(flush));
        assertEquals(100, PokerRules.antePays(royal));
        assertEquals(1, PokerRules.antePays(fours));
        long ante = 10;
        assertEquals(0, PokerRules.casinoReturn(ante, false, flush, threes), "폴드는 앤티를 잃는다");
        assertEquals(10 + 20 + 20, PokerRules.casinoReturn(ante, true, flush, threes), "딜러 자격 없음: 앤티 2:1, 콜은 그대로");
        assertEquals(10 + 20 + 40, PokerRules.casinoReturn(ante, true, flush, fours), "이김: 앤티 2:1, 콜 1:1");
        assertEquals(10 + 20, PokerRules.casinoReturn(ante, true, fours, fours), "비김");
        assertEquals(0, PokerRules.casinoReturn(ante, true, fours, flush), "짐");
    }

    @Test
    void sidePots() {
        // A 50 올인, B 100, C 100, D 30 내고 폴드
        long[] total = {50, 100, 100, 30};
        boolean[] live = {true, true, true, false};
        List<Pot> pots = PokerRules.pots(total, live);
        assertEquals(2, pots.size());
        assertEquals(50 * 3 + 30, pots.get(0).amount());
        assertArrayEquals(new int[]{0, 1, 2}, pots.get(0).eligible());
        assertEquals(100, pots.get(1).amount());
        assertArrayEquals(new int[]{1, 2}, pots.get(1).eligible());
        // A 가 가장 좋고, B 가 C 보다 좋으면: A 메인, B 사이드
        long[] won = PokerRules.award(pots, new int[]{900, 500, 400, 0}, 0);
        assertArrayEquals(new long[]{180, 100, 0, 0}, won);
        // 아무도 따라오지 않은 베팅은 낸 사람에게 돌아간다
        List<Pot> uncalled = PokerRules.pots(new long[]{200, 80}, new boolean[]{true, true});
        long[] back = PokerRules.award(uncalled, new int[]{1, 2}, 0);
        assertArrayEquals(new long[]{120, 160}, back);
        // 모두 폴드하고 한 명만 남으면 전부
        List<Pot> fold = PokerRules.pots(new long[]{10, 40, 25}, new boolean[]{false, true, false});
        assertArrayEquals(new long[]{0, 75, 0}, PokerRules.award(fold, new int[3], 0));
    }

    @Test
    void splitAndOddChip() {
        // 25 를 둘이 나누면 13 · 12: 남는 칩은 버튼 왼쪽(first) 부터
        List<Pot> pots = List.of(new Pot(25, new int[]{0, 2}));
        assertArrayEquals(new long[]{12, 0, 13}, PokerRules.award(pots, new int[]{7, 0, 7}, 2));
        assertArrayEquals(new long[]{13, 0, 12}, PokerRules.award(pots, new int[]{7, 0, 7}, 0));
    }

    @Test
    void rakeOnlyFromContestedPots() {
        List<Pot> pots = new ArrayList<>(List.of(new Pot(1000, new int[]{0, 1}), new Pot(300, new int[]{1})));
        assertEquals(30, PokerRules.rake(pots, 3, 1000));
        assertEquals(970, pots.get(0).amount());
        assertEquals(300, pots.get(1).amount(), "돌려받는 베팅에는 수수료가 없다");
        List<Pot> capped = new ArrayList<>(List.of(new Pot(10_000, new int[]{0, 1})));
        assertEquals(50, PokerRules.rake(capped, 5, 50));
    }

    static Betting table(long... stacks) {
        Betting b = new Betting(stacks.length);
        boolean[] dealt = new boolean[stacks.length];
        java.util.Arrays.fill(dealt, true);
        b.start(0, 5, 10, dealt, stacks);
        return b;
    }

    @Test
    void headsUpOrder() {
        Betting b = table(1000, 1000);
        assertEquals(0, b.sbSeat, "둘이면 버튼이 작은 블라인드");
        assertEquals(1, b.bbSeat);
        assertEquals(0, b.toAct, "플랍 전에는 버튼이 먼저");
        assertTrue(b.act(0, PokerRules.CALL, 0));
        assertEquals(1, b.toAct, "큰 블라인드에게 선택권");
        assertTrue(b.act(1, PokerRules.CHECK, 0));
        assertTrue(b.streetDone());
        b.nextStreet();
        assertEquals(1, b.toAct, "플랍부터는 큰 블라인드가 먼저");
        assertEquals(20, b.collected());
    }

    @Test
    void raisesAndShortAllIn() {
        // 셋: 버튼 0, 작은 1, 큰 2. 0 번은 칩이 적다
        Betting b = table(60, 1000, 1000);
        assertEquals(0, b.toAct);
        assertFalse(b.act(0, PokerRules.RAISE, 15), "최소 레이즈는 20 까지");
        assertFalse(b.act(0, PokerRules.CHECK, 0));
        assertTrue(b.act(0, PokerRules.CALL, 0));
        assertEquals(1, b.toAct);
        assertTrue(b.act(1, PokerRules.RAISE, 40), "10 → 40 (30 올림)");
        assertEquals(30, b.minRaise);
        assertTrue(b.act(2, PokerRules.CALL, 0));
        assertEquals(0, b.toAct);
        assertEquals(70, b.current + b.minRaise, "다음 최소 레이즈는 70 이지만");
        assertEquals(60, b.minRaiseTo(0), "칩이 모자라면 올인 금액");
        assertTrue(b.act(0, PokerRules.ALL_IN, 0), "60 올인 = 20 만 올린 모자란 레이즈");
        assertEquals(1, b.toAct);
        assertFalse(b.mayRaise(1), "모자란 올인은 이미 움직인 사람에게 레이즈 권리를 다시 주지 않는다");
        assertTrue(b.act(1, PokerRules.CALL, 0));
        assertFalse(b.mayRaise(2));
        assertTrue(b.act(2, PokerRules.CALL, 0));
        assertTrue(b.streetDone());
        assertFalse(b.closed(), "둘이 아직 칩이 있다");
        b.nextStreet();
        assertEquals(1, b.toAct, "올인한 버튼을 건너뛴다");
        assertEquals(180, b.collected());
    }

    @Test
    void allInRunout() {
        Betting b = table(100, 100, 1000);
        assertTrue(b.act(0, PokerRules.ALL_IN, 0));
        assertTrue(b.act(1, PokerRules.ALL_IN, 0));
        assertTrue(b.act(2, PokerRules.CALL, 0));
        assertTrue(b.streetDone());
        assertTrue(b.closed(), "한 사람만 칩이 남으면 더 베팅하지 않는다");
        b.nextStreet();
        assertEquals(-1, b.toAct);
    }

    @Test
    void foldToWinAndForceFold() {
        Betting b = table(1000, 1000, 1000);
        assertTrue(b.act(0, PokerRules.FOLD, 0));
        assertTrue(b.act(1, PokerRules.FOLD, 0));
        assertEquals(1, b.liveCount());
        assertTrue(b.streetDone() && b.closed());
        Betting c = table(1000, 1000, 1000);
        c.forceFold(2);   // 차례가 아닌 큰 블라인드가 자리를 떠난다
        assertEquals(0, c.toAct);
        assertTrue(c.act(0, PokerRules.CALL, 0));
        assertTrue(c.act(1, PokerRules.CHECK, 0) || c.act(1, PokerRules.CALL, 0));
        assertTrue(c.streetDone());
    }

    /** 아무렇게나 둔 수천 판에서 칩이 늘거나 줄지 않는다. */
    @Test
    void chipsAreConserved() {
        Random rng = new Random(7);
        for (int game = 0; game < 4000; game++) {
            int n = 2 + rng.nextInt(5);
            long[] stacks = new long[n];
            long start = 0;
            for (int i = 0; i < n; i++) start += stacks[i] = 1 + rng.nextInt(400);
            Betting b = new Betting(n);
            boolean[] dealt = new boolean[n];
            java.util.Arrays.fill(dealt, true);
            b.start(rng.nextInt(n), 5, 10, dealt, stacks);
            for (int street = 0; street < 4 && b.liveCount() > 1; street++) {
                int guard = 0;
                while (!b.streetDone() && guard++ < 200) {
                    int s = b.toAct;
                    int pick = rng.nextInt(10);
                    boolean ok;
                    if (pick == 0) ok = b.act(s, PokerRules.FOLD, 0);
                    else if (pick < 4 && b.mayRaise(s)) {
                        long lo = b.minRaiseTo(s), hi = b.maxRaiseTo(s);
                        ok = b.act(s, PokerRules.RAISE, lo + (hi > lo ? rng.nextLong(hi - lo + 1) : 0));
                    } else if (pick == 4) ok = b.act(s, PokerRules.ALL_IN, 0);
                    else ok = b.act(s, b.canCheck(s) ? PokerRules.CHECK : PokerRules.CALL, 0);
                    if (!ok) assertTrue(b.act(s, b.canCheck(s) ? PokerRules.CHECK : PokerRules.CALL, 0), "체크나 콜은 늘 할 수 있다");
                }
                assertTrue(b.streetDone(), "줄이 끝난다");
                if (b.closed()) break;
                b.nextStreet();
            }
            long inPlay = 0;
            for (int i = 0; i < n; i++) {
                inPlay += b.stack[i];
                assertTrue(b.stack[i] >= 0);
            }
            List<Pot> pots = PokerRules.pots(b.total, b.live);
            long potSum = 0;
            for (Pot p : pots) potSum += p.amount();
            assertEquals(b.potTotal(), potSum, "팟 합 = 낸 칩 합");
            int[] scores = new int[n];
            for (int i = 0; i < n; i++) scores[i] = rng.nextInt(3);
            long[] won = PokerRules.award(pots, scores, b.nextLive(b.button));
            long paid = 0;
            for (long w : won) paid += w;
            assertEquals(start, inPlay + paid, "칩 보존");
            long most = 0;
            for (int i = 0; i < n; i++) if (b.live[i]) most = Math.max(most, b.total[i]);
            for (int i = 0; i < n; i++) if (!b.live[i]) assertEquals(Math.max(0, b.total[i] - most), won[i], "폴드한 사람은 아무도 따라오지 않은 몫만 돌려받는다");
        }
    }

    /** 가장 많이 건 사람이 일어나도, 아무도 따라오지 않은 몫은 남은 사람의 덤이 되지 않고 그 사람에게 돌아간다. */
    @Test
    void uncalledPartGoesBackToWhoStoodUp() {
        long[] total = {100, 500, 0};
        List<Pot> pots = PokerRules.pots(total, new boolean[]{true, false, false});
        assertArrayEquals(new long[]{200, 400, 0}, PokerRules.award(pots, new int[3], 0));
        // 셋이 할 때: 옆 팟의 마지막 사람이 일어나면 옆 팟의 칩은 낸 사람들에게
        long[] three = {100, 300, 300};
        long[] won = PokerRules.award(PokerRules.pots(three, new boolean[]{true, false, false}), new int[3], 0);
        assertArrayEquals(new long[]{300, 200, 200}, won);
    }
}
