package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * 섯다의 패와 족보 (순수 계산). 화투 1월부터 10월까지 두 장씩 스무 장을 쓴다.
 * 카드 번호 = (월 − 1) × 2 + (0 이면 광·열끗, 1 이면 띠; 8월은 0 이 광, 1 이 열끗).
 */
public final class SeotdaRules {
    private SeotdaRules() {}

    public static final int CARDS = 20, HIDDEN = -1;
    /** 세장섯다: 한 사람이 받는 장수와, 그 가운데 쓸 두 장을 고르는 세 가지. */
    public static final int HAND = 3;
    public static final int[][] PAIRS = {{0, 1}, {0, 2}, {1, 2}};
    /** 판돈으로 고를 수 있는 칩, 참가하려면 판돈의 몇 배를 가져야 하는지, 한 판에 한 사람이 낼 수 있는 가장 많은 배수. */
    public static final int[] ANTES = {5, 10, 25, 50, 100, 250, 500};
    public static final int NEED = 10, CAP = 40;
    /** 눈사람과 둘이 할 때: 눈사람이 이 끗보다 낮으면 콜로 낸 칩은 그대로 돌려받는다. 삼팔광땡이면 판돈의 몇 배를 더 받는지. */
    public static final int SNOW_MIN = 8, BONUS_38 = 3;

    /** 족보의 이름 (lang: casino.newyearcountdown.seotda.hand.*). */
    public static final int KKEUT = 0, SERYUK = 1, JANGSA = 2, JANGPPING = 3, GUPPING = 4, DOKSA = 5, ALI = 6, TTAENG = 7, GWANG = 8, GWANG38 = 9;
    public static final String[] IDS = {"kkeut", "seryuk", "jangsa", "jangpping", "gupping", "doksa", "ali", "ttaeng", "gwang", "gwang38"};
    /** 특별한 패: 상대에 따라 달라진다. */
    public static final int PLAIN = 0, AMHAENG = 1, TTAENGJABI = 2, GUSA = 3, GUSA_BIG = 4;
    public static final String[] SPECIAL = {"", "amhaeng", "ttaengjabi", "gusa", "gusa_big"};

    /** 점수가 클수록 세다. */
    private static final int S_ALI = 70, S_TTAENG = 80, S_GWANG = 99, S_38 = 100;

    public static int month(int card) {
        return card / 2 + 1;
    }

    /** 광이거나 열끗인 장 (1·3·8월은 광). */
    public static boolean main(int card) {
        return card % 2 == 0;
    }

    private static boolean pair(int a, int b, int m, int n) {
        return month(a) == m && month(b) == n || month(a) == n && month(b) == m;
    }

    public static int score(int a, int b) {
        boolean both = main(a) && main(b);
        if (both && pair(a, b, 3, 8)) return S_38;
        if (both && (pair(a, b, 1, 3) || pair(a, b, 1, 8))) return S_GWANG;
        if (month(a) == month(b)) return S_TTAENG + month(a);
        int[][] named = {{1, 2}, {1, 4}, {1, 9}, {1, 10}, {4, 10}, {4, 6}};
        for (int i = 0; i < named.length; i++) if (pair(a, b, named[i][0], named[i][1])) return S_ALI - i;
        return (month(a) + month(b)) % 10;
    }

    /** 세 장 가운데 고르기 pick (PAIRS 의 번호) 의 두 장. */
    public static int[] pair(int[] cards, int pick) {
        int[] p = PAIRS[pick];
        return new int[]{cards[p[0]], cards[p[1]]};
    }

    /** 점수가 가장 높은 고르기. 암행어사·땡잡이·구사는 상대에 따라 달라지므로 여기서는 끗으로만 친다. */
    public static int best(int[] cards) {
        int b = 0;
        for (int i = 1; i < PAIRS.length; i++) if (score(cards[PAIRS[i][0]], cards[PAIRS[i][1]]) > score(cards[PAIRS[b][0]], cards[PAIRS[b][1]])) b = i;
        return b;
    }

    public static int special(int a, int b) {
        boolean both = main(a) && main(b);
        if (both && pair(a, b, 4, 7)) return AMHAENG;
        if (both && pair(a, b, 3, 7)) return TTAENGJABI;
        if (pair(a, b, 4, 9)) return both ? GUSA_BIG : GUSA;
        return PLAIN;
    }

    /** 점수의 {족보, 값}: 끗은 0 ~ 9, 땡은 1 ~ 10, 광땡은 0. */
    public static int[] name(int score) {
        if (score == S_38) return new int[]{GWANG38, 0};
        if (score == S_GWANG) return new int[]{GWANG, 0};
        if (score > S_TTAENG) return new int[]{TTAENG, score - S_TTAENG};
        if (score >= S_ALI - 5) return new int[]{ALI - (S_ALI - score), 0};
        return new int[]{KKEUT, score};
    }

    /** hands[i] = 살아 있는 사람 i 가 고른 두 장 (null = 없거나 죽음). 이긴 사람들 (비기면 여럿), 구사로 다시 해야 하면 빈 목록. */
    public static List<Integer> winners(int[][] hands, boolean rematch) {
        int top = -1;
        for (int[] h : hands) if (h != null) top = Math.max(top, score(h[0], h[1]));
        int caught = -1;
        for (int i = 0; i < hands.length; i++) {
            int[] h = hands[i];
            if (h == null) continue;
            int s = special(h[0], h[1]);
            if (rematch && (s == GUSA && top <= S_ALI || s == GUSA_BIG && top < S_TTAENG + 10)) return List.of();
            // 암행어사는 광땡(삼팔 빼고)을, 땡잡이는 구땡까지를 잡는다
            if (s == AMHAENG && top == S_GWANG || s == TTAENGJABI && top > S_TTAENG && top < S_TTAENG + 10) caught = i;
        }
        List<Integer> out = new ArrayList<>();
        if (caught >= 0) {
            out.add(caught);   // 네 월·일곱 월의 열끗은 한 장뿐이라 둘일 수 없다
            return out;
        }
        for (int i = 0; i < hands.length; i++) if (hands[i] != null && score(hands[i][0], hands[i][1]) == top) out.add(i);
        return out;
    }

    /** 눈사람과 둘이: 돌려받는 칩 (건 칩 포함). called = 콜로 판돈만큼 더 냈는지. */
    public static long solo(int[] me, int[] snow, long ante, boolean called) {
        if (!called) return 0;
        List<Integer> w = winners(new int[][]{me, snow}, true);
        long bonus = score(me[0], me[1]) == S_38 ? ante * BONUS_38 : 0;
        if (w.size() != 1) return ante * 2 + bonus;
        if (w.get(0) == 1) return 0;
        return ante * 2 + ante + (qualifies(snow) ? ante : 0) + bonus;
    }

    /** 눈사람이 콜까지 받아 주는 패인지. */
    public static boolean qualifies(int[] h) {
        int s = special(h[0], h[1]);
        return score(h[0], h[1]) >= SNOW_MIN || s == AMHAENG || s == TTAENGJABI;
    }

    public static int[] shuffled(RandomGenerator r) {
        int[] d = new int[CARDS];
        for (int i = 0; i < d.length; i++) d[i] = i;
        for (int i = d.length - 1; i > 0; i--) {
            int j = r.nextInt(i + 1), t = d[i];
            d[i] = d[j];
            d[j] = t;
        }
        return d;
    }
}
