package dev.newyear.countdown.gacha;

import java.util.random.RandomGenerator;

/**
 * 가챠의 칩 값 (순수 데이터). 한 번 돌리는 값과, 세뱃돈 봉투·복주머니에서 나오는 칩.
 * 나오는 칩의 기댓값은 언제나 돌리는 값보다 작다: 칩을 불리는 곳이 아니라 굿즈를 뽑는 곳이다 (GachaRulesTest).
 */
public final class GachaRules {
    private GachaRules() {}

    /** 캡슐 하나 값 (칩). 가운데 복권 한 장과 같다. */
    public static final int PRICE = 100;

    /** 세뱃돈 봉투 금액(원)과 열 가운데 몇 번 나오는지, 그때의 경험치. */
    public static final int[] WON = {10_000, 30_000, 50_000, 100_000, 1_000_000}, WON_WEIGHT = {3, 2, 2, 2, 1}, WON_XP = {15, 40, 80, 160, 600};
    /** 칩 하나가 세뱃돈 몇 원인지. */
    public static final int WON_PER_CHIP = 500;

    /** 복주머니에 전리품과 함께 든 칩과 백에 몇 번인지. */
    public static final int[] POUCH_CHIPS = {25, 75, 200, 1000}, POUCH_WEIGHT = {60, 30, 9, 1};

    /** 봉투에서 나올 금액의 번호. */
    public static int pickEnvelope(RandomGenerator r) {
        return pick(WON_WEIGHT, r);
    }

    public static int envelopeChips(int i) {
        return WON[i] / WON_PER_CHIP;
    }

    public static int pickPouch(RandomGenerator r) {
        return POUCH_CHIPS[pick(POUCH_WEIGHT, r)];
    }

    private static int pick(int[] weight, RandomGenerator r) {
        int sum = 0;
        for (int w : weight) sum += w;
        int roll = r.nextInt(sum);
        for (int i = 0; ; i++) if ((roll -= weight[i]) < 0) return i;
    }
}
