package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 블랙잭 규칙 (순수 계산, 서버·클라이언트·테스트 공용).
 *
 * 카드는 0 ~ 51 정수: 끗수 rank = c % 13 (0 = A, 1 = 2 … 9 = 10, 10 = J, 11 = Q, 12 = K), 무늬 suit = c / 13 (♠ ♥ ♦ ♣).
 * 엎어 둔(아직 안 보이는) 카드는 HIDDEN.
 *
 * 테이블 규칙(Config)은 선택지 번호 배열이라 저장·메뉴 동기화·화면이 모두 같은 표를 쓴다. 관리자가 규칙 화면에서 바꾼다.
 * 딜러는 첫 두 장을 받은 뒤 A 나 10 이 보이면 엎은 카드를 몰래 확인(피크)해 블랙잭이면 바로 공개한다(미국식).
 * 블랙잭 배당의 끝전(예: 5 를 3:2 로 걸면 7.5)은 버린다.
 */
public final class BlackjackRules {
    private BlackjackRules() {}

    public static final int HIDDEN = -1;
    public static final int DECK = 52;

    public static int rank(int card) {
        return card % 13;
    }

    public static int suit(int card) {
        return card / 13;
    }

    /** 한 장의 점수 (A = 1, 그림 카드 = 10). 엎은 카드는 0. */
    public static int points(int card) {
        if (card < 0) return 0;
        int r = rank(card);
        return r == 0 ? 1 : Math.min(10, r + 1);
    }

    /** 손의 합 (A 하나는 버스트하지 않는 한 11). */
    public static int total(List<Integer> cards) {
        int sum = 0;
        boolean ace = false;
        for (int c : cards) {
            sum += points(c);
            ace |= c >= 0 && rank(c) == 0;
        }
        return ace && sum + 10 <= 21 ? sum + 10 : sum;
    }

    /** A 를 11 로 세고 있는 손인지 (소프트). */
    public static boolean soft(List<Integer> cards) {
        int sum = 0;
        boolean ace = false;
        for (int c : cards) {
            sum += points(c);
            ace |= c >= 0 && rank(c) == 0;
        }
        return ace && sum + 10 <= 21;
    }

    public static boolean busted(List<Integer> cards) {
        return total(cards) > 21;
    }

    /** 첫 두 장 21 (스플릿한 손은 21 이어도 블랙잭이 아니다). */
    public static boolean natural(List<Integer> cards, boolean fromSplit) {
        return !fromSplit && cards.size() == 2 && !cards.contains(HIDDEN) && total(cards) == 21;
    }

    /** 딜러가 한 장 더 받아야 하는지: 16 이하, 또는 H17 규칙에서 소프트 17. */
    public static boolean dealerHits(List<Integer> cards, Config cfg) {
        int t = total(cards);
        return t < 17 || t == 17 && cfg.h17() && soft(cards);
    }

    /** 딜러의 보이는 카드가 피크해야 하는 카드인지 (A 또는 10 점). */
    public static boolean peeks(int upcard) {
        return upcard >= 0 && (rank(upcard) == 0 || points(upcard) == 10);
    }

    // ------------------------------------------------------------------ 한 손

    /** 플레이어의 한 손. times 는 카드마다 놓인 게임 시각 (날아오는 연출용). */
    public static final class Hand {
        public final List<Integer> cards = new ArrayList<>();
        public final List<Long> times = new ArrayList<>();
        /** 이 손에 걸린 금액 (더블하면 두 배). */
        public long stake;
        public boolean doubled, fromSplit, surrendered, done;
        /** 정산 뒤 돌려받는 금액 (-1 = 아직). */
        public long returned = -1;

        public int total() {
            return BlackjackRules.total(cards);
        }

        public boolean busted() {
            return BlackjackRules.busted(cards);
        }

        public boolean natural() {
            return BlackjackRules.natural(cards, fromSplit);
        }

        /** A 를 스플릿해서 만든 손 (규칙에 따라 한 장만 받는다). */
        public boolean splitAces() {
            return fromSplit && !cards.isEmpty() && cards.get(0) >= 0 && rank(cards.get(0)) == 0;
        }

        public void add(int card, long time) {
            cards.add(card);
            times.add(time);
        }
    }

    public static boolean canHit(Hand h, Config cfg) {
        if (h.done || h.cards.size() < 2 || h.total() >= 21) return false;
        return !h.splitAces() || cfg.hitSplitAces();
    }

    public static boolean canDouble(Hand h, Config cfg) {
        if (h.done || h.cards.size() != 2 || h.doubled) return false;
        if (h.fromSplit && !cfg.das()) return false;
        if (h.splitAces() && !cfg.hitSplitAces()) return false;
        int t = h.total();
        return switch (cfg.get(OPT_DOUBLE)) {
            case 0 -> t < 21;
            case 1 -> !BlackjackRules.soft(h.cards) && t >= 9 && t <= 11;
            case 2 -> !BlackjackRules.soft(h.cards) && t >= 10 && t <= 11;
            default -> false;
        };
    }

    /** 같은 점수 두 장(10·J·Q·K 끼리도)이면 나눌 수 있다. A 를 나눈 손은 다시 나누지 않는다. */
    public static boolean canSplit(Hand h, int handsInSeat, Config cfg) {
        if (h.done || h.cards.size() != 2 || handsInSeat >= cfg.maxHands()) return false;
        int a = h.cards.get(0), b = h.cards.get(1);
        if (a < 0 || b < 0 || points(a) != points(b)) return false;
        return !(h.fromSplit && rank(a) == 0);
    }

    /** 레이트 서렌더: 처음 두 장에서 첫 결정으로만, 나누지 않은 손. */
    public static boolean canSurrender(Hand h, int handsInSeat, Config cfg) {
        return cfg.surrender() && !h.done && h.cards.size() == 2 && handsInSeat == 1 && !h.fromSplit && !h.doubled;
    }

    /** 보험료: 건 금액의 절반 (끝전은 버림). 0 이면 보험을 들 수 없다. */
    public static long insuranceCost(long stake) {
        return stake / 2;
    }

    /** 결과 종류. */
    public static final int LOSE = 0, PUSH = 1, WIN = 2, BLACKJACK = 3, SURRENDER = 4, BUST = 5;

    public static int outcome(Hand h, List<Integer> dealer) {
        if (h.surrendered) return SURRENDER;
        if (h.busted()) return BUST;
        boolean dealerBj = natural(dealer, false);
        if (h.natural()) return dealerBj ? PUSH : BLACKJACK;
        if (dealerBj) return LOSE;
        int d = total(dealer), p = h.total();
        if (d > 21 || p > d) return WIN;
        return p == d ? PUSH : LOSE;
    }

    /** 이 손이 돌려받는 금액 (건 금액 포함). */
    public static long returnFor(Hand h, List<Integer> dealer, Config cfg) {
        return switch (outcome(h, dealer)) {
            case BLACKJACK -> h.stake + h.stake * cfg.payoutNum() / cfg.payoutDen();
            case WIN -> h.stake * 2;
            case PUSH -> h.stake;
            case SURRENDER -> h.stake / 2;
            default -> 0;
        };
    }

    // ------------------------------------------------------------------ 카드 묶음

    /** 덱 수만큼 섞은 새 카드 묶음 (빼야 할 카드는 뺀다: 테이블 위에 나와 있는 카드). */
    public static List<Integer> shuffled(int decks, List<Integer> exclude, Random rng) {
        int[] count = new int[DECK];
        for (int c = 0; c < DECK; c++) count[c] = decks;
        if (exclude != null) for (int c : exclude) if (c >= 0 && c < DECK && count[c] > 0) count[c]--;
        List<Integer> out = new ArrayList<>(decks * DECK);
        for (int c = 0; c < DECK; c++) for (int i = 0; i < count[c]; i++) out.add(c);
        for (int i = out.size() - 1; i > 0; i--) {
            int j = rng.nextInt(i + 1);
            int t = out.get(i);
            out.set(i, out.get(j));
            out.set(j, t);
        }
        return out;
    }

    /** 판을 시작하기 전에 새로 섞을지: 남은 카드가 전체의 1/4 (적어도 26장) 보다 적으면. */
    public static boolean needsShuffle(int left, int decks) {
        return left < Math.max(decks * DECK / 4, 26);
    }

    // ------------------------------------------------------------------ 테이블 규칙

    public static final int OPT_PAYOUT = 0, OPT_DECKS = 1, OPT_SOFT17 = 2, OPT_DOUBLE = 3, OPT_SPLIT = 4, OPT_DAS = 5,
            OPT_SPLIT_ACES = 6, OPT_SURRENDER = 7, OPT_INSURANCE = 8, OPT_MIN = 9, OPT_MAX = 10;
    public static final String[] OPT_IDS = {"payout", "decks", "soft17", "double", "split", "das", "split_aces", "surrender", "insurance", "min_bet", "max_bet"};
    public static final int OPTIONS = OPT_IDS.length;
    /** 선택지 개수와 기본값 (3:2, 6덱, S17, 아무 두 장 더블, 네 손까지 스플릿, 스플릿 뒤 더블, A 스플릿은 한 장, 서렌더 없음, 보험 있음, 2 ~ 20,000). */
    public static final int[] OPT_COUNT = {4, 5, 2, 4, 3, 2, 2, 2, 2, 4, 4};
    public static final int[] DEFAULTS = {0, 3, 0, 0, 2, 0, 0, 0, 0, 0, 3};
    public static final int[] PAYOUT_NUM = {3, 6, 1, 2}, PAYOUT_DEN = {2, 5, 1, 1};
    public static final int[] DECKS = {1, 2, 4, 6, 8};
    public static final int[] MAX_HANDS = {1, 2, 4};
    public static final long[] MIN_BETS = {2, 10, 50, 200};
    public static final long[] MAX_BETS = {1000, 2000, 10_000, 20_000};

    /** 테이블 규칙 한 벌 (선택지 번호들). 바꾸지 않는 값으로 다룬다: 바꿀 때는 with(). */
    public static final class Config {
        private final int[] o;

        public Config(int[] values) {
            o = new int[OPTIONS];
            for (int i = 0; i < OPTIONS; i++) {
                int v = values != null && i < values.length ? values[i] : DEFAULTS[i];
                o[i] = v >= 0 && v < OPT_COUNT[i] ? v : DEFAULTS[i];
            }
        }

        public static Config defaults() {
            return new Config(DEFAULTS);
        }

        public int get(int opt) {
            return o[opt];
        }

        public int[] values() {
            return o.clone();
        }

        public Config with(int opt, int value) {
            int[] v = o.clone();
            v[opt] = Math.floorMod(value, OPT_COUNT[opt]);
            return new Config(v);
        }

        public int payoutNum() {
            return PAYOUT_NUM[o[OPT_PAYOUT]];
        }

        public int payoutDen() {
            return PAYOUT_DEN[o[OPT_PAYOUT]];
        }

        public int decks() {
            return DECKS[o[OPT_DECKS]];
        }

        public boolean h17() {
            return o[OPT_SOFT17] == 1;
        }

        public int maxHands() {
            return MAX_HANDS[o[OPT_SPLIT]];
        }

        public boolean das() {
            return o[OPT_DAS] == 0;
        }

        public boolean hitSplitAces() {
            return o[OPT_SPLIT_ACES] == 1;
        }

        public boolean surrender() {
            return o[OPT_SURRENDER] == 1;
        }

        public boolean insurance() {
            return o[OPT_INSURANCE] == 0;
        }

        public long minBet() {
            return MIN_BETS[o[OPT_MIN]];
        }

        public long maxBet() {
            return Math.max(minBet(), MAX_BETS[o[OPT_MAX]]);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Config c && java.util.Arrays.equals(o, c.o);
        }

        @Override
        public int hashCode() {
            return java.util.Arrays.hashCode(o);
        }
    }

    /**
     * 기본 전략으로 칠 때의 카지노 이익(%) 근삿값: 6덱 · S17 · 아무 두 장 더블 · 스플릿 뒤 더블 · 네 손까지 스플릿 · 3:2 를 0.41% 로 두고
     * 규칙마다 널리 알려진 효과를 더한다 (보험은 기본 전략에서 들지 않으니 영향 없음). 규칙 화면에 "기대 반환 약 99.6%" 로 보여 준다.
     */
    public static double houseEdge(Config c) {
        double e = 0.41;
        e += new double[]{-0.48, -0.19, -0.06, 0, 0.03}[c.get(OPT_DECKS)];
        if (c.h17()) e += 0.21;
        int dbl = c.get(OPT_DOUBLE);
        e += new double[]{0, 0.09, 0.18, 1.55}[dbl];
        int split = c.get(OPT_SPLIT);
        if (split == 0) e += 0.57;
        else {
            if (split == 1) e += 0.04;
            if (!c.das() && dbl != 3) e += 0.14;
            if (c.hitSplitAces()) e -= 0.17;
        }
        if (c.surrender()) e -= c.h17() ? 0.09 : 0.07;
        e += new double[]{0, 1.39, 2.27, -2.27}[c.get(OPT_PAYOUT)];
        return e;
    }

    /** 기대 반환 (%, 기본 전략 근삿값). */
    public static double rtp(Config c) {
        return 100 - houseEdge(c);
    }
}
