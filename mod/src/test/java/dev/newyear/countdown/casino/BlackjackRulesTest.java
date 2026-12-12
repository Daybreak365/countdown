package dev.newyear.countdown.casino;

import dev.newyear.countdown.casino.BlackjackRules.Config;
import dev.newyear.countdown.casino.BlackjackRules.Hand;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static dev.newyear.countdown.casino.BlackjackRules.*;
import static org.junit.jupiter.api.Assertions.*;

/**
 * 블랙잭 규칙: 합·소프트·블랙잭, 딜러 S17/H17, 배당(3:2 끝전 버림), 더블·스플릿·서렌더 조건, 카드 묶음,
 * 그리고 기본 전략으로 수백만 판을 돌려 본 실제 하우스 이익이 규칙 화면에 보여 주는 근삿값(houseEdge)과 맞는지.
 */
class BlackjackRulesTest {
    // 카드: 무늬 0(♠) 의 끗수. A=0, 2..10 = 1..9, J=10, Q=11, K=12
    static final int A = 0, TWO = 1, THREE = 2, FOUR = 3, FIVE = 4, SIX = 5, SEVEN = 6, EIGHT = 7, NINE = 8, TEN = 9, J = 10, Q = 11, K = 12;

    static List<Integer> cards(int... c) {
        List<Integer> l = new ArrayList<>();
        for (int x : c) l.add(x);
        return l;
    }

    static Hand hand(long stake, int... c) {
        Hand h = new Hand();
        h.stake = stake;
        for (int x : c) h.add(x, 0);
        return h;
    }

    @Test
    void totalsAndSoftHands() {
        assertEquals(17, total(cards(A, SIX)));
        assertTrue(soft(cards(A, SIX)));
        assertEquals(17, total(cards(A, SIX, TEN)));
        assertFalse(soft(cards(A, SIX, TEN)));
        assertEquals(12, total(cards(A, A)));
        assertTrue(soft(cards(A, A)));
        assertEquals(21, total(cards(A, A, NINE)));
        assertEquals(22, total(cards(K, Q, TWO)));
        assertTrue(busted(cards(K, Q, TWO)));
        assertEquals(10, points(K));
        assertEquals(10, points(13 + J));   // 다른 무늬도 같다
        assertEquals(1, points(26 + A));
        assertEquals(0, points(HIDDEN));
        assertEquals(10, total(cards(TEN, HIDDEN)));
    }

    @Test
    void naturals() {
        assertTrue(natural(cards(A, K), false));
        assertTrue(natural(cards(TEN, A), false));
        assertFalse(natural(cards(A, K), true), "스플릿한 손의 21 은 블랙잭이 아니다");
        assertFalse(natural(cards(SEVEN, SEVEN, SEVEN), false));
        assertFalse(natural(cards(A, HIDDEN), false));
    }

    @Test
    void dealerSoft17() {
        Config s17 = Config.defaults(), h17 = s17.with(OPT_SOFT17, 1);
        assertFalse(dealerHits(cards(A, SIX), s17));
        assertTrue(dealerHits(cards(A, SIX), h17));
        assertFalse(dealerHits(cards(TEN, SEVEN), h17));
        assertTrue(dealerHits(cards(TEN, SIX), s17));
        assertFalse(dealerHits(cards(A, SEVEN), h17));
        assertTrue(peeks(A));
        assertTrue(peeks(Q));
        assertFalse(peeks(NINE));
    }

    @Test
    void outcomesAndPayouts() {
        Config c = Config.defaults();
        List<Integer> dealer20 = cards(K, TEN), dealerBj = cards(A, Q), dealerBust = cards(TEN, SIX, K);
        assertEquals(BLACKJACK, outcome(hand(25, A, K), dealer20));
        assertEquals(25 + 37, returnFor(hand(25, A, K), dealer20, c), "3:2 의 끝전은 버린다");
        assertEquals(10 + 15, returnFor(hand(10, A, K), dealer20, c));
        assertEquals(25 + 30, returnFor(hand(25, A, K), dealer20, c.with(OPT_PAYOUT, 1)), "6:5");
        assertEquals(50, returnFor(hand(25, A, K), dealer20, c.with(OPT_PAYOUT, 2)), "1:1");
        assertEquals(75, returnFor(hand(25, A, K), dealer20, c.with(OPT_PAYOUT, 3)), "2:1");
        assertEquals(PUSH, outcome(hand(25, A, K), dealerBj));
        assertEquals(LOSE, outcome(hand(25, SEVEN, SEVEN, SEVEN), dealerBj), "딜러 블랙잭은 세 장 21 을 이긴다");
        assertEquals(WIN, outcome(hand(25, TEN, TWO), dealerBust));
        assertEquals(BUST, outcome(hand(25, TEN, TWO, K), dealerBust), "플레이어가 먼저 버스트하면 딜러가 버스트해도 진다");
        assertEquals(PUSH, outcome(hand(25, K, Q), dealer20));
        assertEquals(LOSE, outcome(hand(25, K, NINE), dealer20));
        assertEquals(50, returnFor(hand(25, K, FIVE, SIX), dealer20, c), "세 장 21 승");
        assertEquals(25, returnFor(hand(25, K, A, NINE), dealer20, c), "K+A+9 = 20 무승부");
        Hand split21 = hand(25, A, K);
        split21.fromSplit = true;
        assertEquals(WIN, outcome(split21, dealer20), "스플릿 21 은 보통 승리");
        assertEquals(50, returnFor(split21, dealer20, c));
        Hand gaveUp = hand(25, TEN, SIX);
        gaveUp.surrendered = true;
        assertEquals(12, returnFor(gaveUp, dealer20, c), "서렌더는 절반 (끝전 버림)");
        assertEquals(12, insuranceCost(25));
    }

    @Test
    void doubleRules() {
        Config any = Config.defaults();
        assertTrue(canDouble(hand(10, A, SEVEN), any));
        assertTrue(canDouble(hand(10, FIVE, SIX), any));
        assertFalse(canDouble(hand(10, FIVE, SIX, TWO), any), "두 장일 때만");
        Config nine = any.with(OPT_DOUBLE, 1), ten = any.with(OPT_DOUBLE, 2), none = any.with(OPT_DOUBLE, 3);
        assertTrue(canDouble(hand(10, FOUR, FIVE), nine));
        assertFalse(canDouble(hand(10, FOUR, FIVE), ten));
        assertTrue(canDouble(hand(10, FOUR, SIX), ten));
        assertFalse(canDouble(hand(10, A, EIGHT), nine), "소프트 19 는 하드가 아니다");
        assertFalse(canDouble(hand(10, FIVE, SIX), none));
        Hand split = hand(10, FIVE, SIX);
        split.fromSplit = true;
        assertTrue(canDouble(split, any));
        assertFalse(canDouble(split, any.with(OPT_DAS, 1)), "스플릿 후 더블 금지");
        Hand aces = hand(10, A, FIVE);
        aces.fromSplit = true;
        assertFalse(canDouble(aces, any), "A 스플릿 손은 한 장만 받는다");
        assertFalse(canHit(aces, any));
        assertTrue(canHit(aces, any.with(OPT_SPLIT_ACES, 1)));
    }

    @Test
    void splitAndSurrenderRules() {
        Config c = Config.defaults();
        assertTrue(canSplit(hand(10, EIGHT, 13 + EIGHT), 1, c));
        assertTrue(canSplit(hand(10, K, Q), 1, c), "10 점 카드끼리도 나눈다");
        assertFalse(canSplit(hand(10, K, NINE), 1, c));
        assertTrue(canSplit(hand(10, EIGHT, EIGHT), 3, c));
        assertFalse(canSplit(hand(10, EIGHT, EIGHT), 4, c), "네 손까지");
        assertFalse(canSplit(hand(10, EIGHT, EIGHT), 2, c.with(OPT_SPLIT, 1)), "한 번만");
        assertFalse(canSplit(hand(10, EIGHT, EIGHT), 1, c.with(OPT_SPLIT, 0)), "스플릿 금지");
        Hand aces = hand(10, A, A);
        aces.fromSplit = true;
        assertFalse(canSplit(aces, 2, c), "A 는 다시 나누지 않는다");
        Config sur = c.with(OPT_SURRENDER, 1);
        assertFalse(canSurrender(hand(10, TEN, SIX), 1, c));
        assertTrue(canSurrender(hand(10, TEN, SIX), 1, sur));
        assertFalse(canSurrender(hand(10, TEN, SIX), 2, sur));
        assertFalse(canSurrender(hand(10, TEN, THREE, THREE), 1, sur));
    }

    @Test
    void shoeHasEveryCardPerDeck() {
        List<Integer> shoe = shuffled(6, cards(A, K, K), new Random(1));
        assertEquals(6 * 52 - 3, shoe.size());
        int[] count = new int[52];
        for (int c : shoe) count[c]++;
        assertEquals(5, count[A]);
        assertEquals(4, count[K]);
        assertEquals(6, count[Q]);
        assertTrue(needsShuffle(70, 6));
        assertFalse(needsShuffle(80, 6));
        assertTrue(needsShuffle(25, 1));
    }

    @Test
    void configWrapsAndDefaults() {
        Config d = Config.defaults();
        assertArrayEquals(DEFAULTS, d.values());
        assertEquals(6, d.decks());
        assertEquals(4, d.maxHands());
        assertEquals(3, d.payoutNum());
        assertEquals(2, d.payoutDen());
        assertEquals(1, d.minBet());
        assertEquals(10_000, d.maxBet());
        assertTrue(d.insurance());
        assertFalse(d.h17());
        assertEquals(0, d.with(OPT_PAYOUT, 4).get(OPT_PAYOUT));
        assertEquals(3, d.with(OPT_PAYOUT, -1).get(OPT_PAYOUT));
        assertEquals(d, new Config(d.values()));
        assertEquals(new Config(new int[]{99}), d, "범위 밖 값은 기본값");
        assertEquals(0.41, houseEdge(d), 1e-9);
        assertEquals(99.59, rtp(d), 1e-9);
        assertTrue(houseEdge(d.with(OPT_PAYOUT, 1)) > 1.5, "6:5 는 하우스가 크게 유리");
        assertTrue(houseEdge(d.with(OPT_PAYOUT, 3)) < 0, "2:1 은 플레이어가 유리");
        assertEquals(OPTIONS, OPT_COUNT.length);
        assertEquals(OPTIONS, DEFAULTS.length);
    }

    // ------------------------------------------------------------------ 기본 전략 시뮬레이션

    static final int HIT = 0, STAND = 1, DOUBLE = 2, SPLIT = 3, SURRENDER_ACT = 4;

    /** 다덱 기본 전략 (S17 기준, H17 이면 11 vs A·소프트 19 vs 6·소프트 18 vs 2 더블). 보험은 들지 않는다. */
    static int strategy(Hand h, int up, int hands, Config c) {
        int d = points(up) == 1 ? 11 : points(up);
        boolean h17 = c.h17();
        if (canSurrender(h, hands, c)) {
            int t = h.total();
            boolean pair8 = h.cards.size() == 2 && points(h.cards.get(0)) == 8 && points(h.cards.get(1)) == 8;
            if (!soft(h.cards) && !pair8 && (t == 16 && d >= 9 || t == 15 && d == 10 || h17 && t == 15 && d == 11)) return SURRENDER_ACT;
        }
        if (canSplit(h, hands, c)) {
            int p = points(h.cards.get(0));
            boolean das = c.das();
            boolean split = switch (p) {
                case 1, 8 -> true;
                case 10, 5 -> false;
                case 9 -> d >= 2 && d <= 9 && d != 7;
                case 7 -> d <= 7;
                case 6 -> das ? d <= 6 : d >= 3 && d <= 6;
                case 4 -> das && (d == 5 || d == 6);
                default -> das ? d <= 7 : d >= 4 && d <= 7;   // 2, 3
            };
            if (split) return SPLIT;
        }
        int t = h.total();
        boolean dbl = canDouble(h, c);
        if (soft(h.cards)) {
            if (t >= 20) return STAND;
            if (t == 19) return h17 && d == 6 && dbl ? DOUBLE : STAND;
            if (t == 18) {
                if (d >= 3 && d <= 6 || h17 && d == 2) return dbl ? DOUBLE : STAND;
                return d <= 8 ? STAND : HIT;
            }
            if (t == 17) return d >= 3 && d <= 6 && dbl ? DOUBLE : HIT;
            if (t >= 15) return d >= 4 && d <= 6 && dbl ? DOUBLE : HIT;
            return d >= 5 && d <= 6 && dbl ? DOUBLE : HIT;
        }
        if (t >= 17) return STAND;
        if (t >= 13) return d <= 6 ? STAND : HIT;
        if (t == 12) return d >= 4 && d <= 6 ? STAND : HIT;
        if (t == 11) return dbl && (d <= 10 || h17) ? DOUBLE : HIT;
        if (t == 10) return dbl && d <= 9 ? DOUBLE : HIT;
        if (t == 9) return dbl && d >= 3 && d <= 6 ? DOUBLE : HIT;
        return HIT;
    }

    /** 한 사람이 rounds 판을 기본 전략으로 쳤을 때의 하우스 이익 (%, 처음 건 금액 기준). */
    static double simulate(Config c, int rounds, long seed) {
        Random rng = new Random(seed);
        int[] shoe = new int[0];
        int[] pos = {0};
        long net = 0;
        for (int r = 0; r < rounds; r++) {
            if (needsShuffle(shoe.length - pos[0], c.decks())) {
                shoe = shuffled(c.decks(), null, rng).stream().mapToInt(Integer::intValue).toArray();
                pos[0] = 0;
            }
            int[] s = shoe;
            java.util.function.IntSupplier draw = () -> s[pos[0]++];
            Hand first = new Hand();
            first.stake = 100;
            List<Integer> dealer = new ArrayList<>();
            first.add(draw.getAsInt(), 0);
            dealer.add(draw.getAsInt());
            first.add(draw.getAsInt(), 0);
            dealer.add(draw.getAsInt());
            List<Hand> hands = new ArrayList<>(List.of(first));
            boolean dealerBj = natural(dealer, false);
            if (!dealerBj && !first.natural()) {
                for (int i = 0; i < hands.size(); i++) play(hands, i, dealer.get(0), c, draw);
                boolean live = hands.stream().anyMatch(h -> !h.busted() && !h.surrendered);
                if (live) while (dealerHits(dealer, c)) dealer.add(draw.getAsInt());
            }
            for (Hand h : hands) net += returnFor(h, dealer, c) - h.stake;
        }
        return -100.0 * net / (100.0 * rounds);
    }

    static void play(List<Hand> hands, int i, int up, Config c, java.util.function.IntSupplier draw) {
        Hand h = hands.get(i);
        if (h.cards.size() == 1) {
            h.add(draw.getAsInt(), 0);
            if (h.splitAces() && !c.hitSplitAces()) return;
        }
        while (true) {
            if (h.total() >= 21) return;
            int a = strategy(h, up, hands.size(), c);
            switch (a) {
                case SPLIT -> {
                    Hand other = new Hand();
                    other.stake = h.stake;
                    other.fromSplit = true;
                    other.add(h.cards.remove(1), 0);
                    h.times.remove(1);
                    h.fromSplit = true;
                    hands.add(i + 1, other);
                    h.add(draw.getAsInt(), 0);
                    if (h.splitAces() && !c.hitSplitAces()) return;
                }
                case DOUBLE -> {
                    h.stake *= 2;
                    h.doubled = true;
                    h.add(draw.getAsInt(), 0);
                    return;
                }
                case SURRENDER_ACT -> {
                    h.surrendered = true;
                    return;
                }
                case HIT -> h.add(draw.getAsInt(), 0);
                default -> {
                    return;
                }
            }
        }
    }

    @Test
    void basicStrategyMatchesShownEdge() {
        // 기본 규칙 (6덱 · S17 · 3:2 · 스플릿 4손 · DAS): 표준 오차 약 0.08%, 허용 ±0.35%
        Config d = Config.defaults();
        double edge = simulate(d, 2_000_000, 20270101L);
        assertEquals(houseEdge(d), edge, 0.35, "기본 규칙 실제 이익 " + edge);
        // 6:5 · H17 · 서렌더: 화면 값 2.0%
        Config bad = d.with(OPT_PAYOUT, 1).with(OPT_SOFT17, 1).with(OPT_SURRENDER, 1);
        double edgeBad = simulate(bad, 1_500_000, 20270102L);
        assertEquals(houseEdge(bad), edgeBad, 0.4, "6:5 H17 실제 이익 " + edgeBad);
        System.out.printf("blackjack edge: default %.3f%% (shown %.2f%%), 6:5 H17 LS %.3f%% (shown %.2f%%)%n",
                edge, houseEdge(d), edgeBad, houseEdge(bad));
        assertTrue(Arrays.stream(new double[]{edge, edgeBad}).allMatch(e -> e > -1 && e < 4));
    }
}
