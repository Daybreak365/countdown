package dev.newyear.countdown.casino;

/**
 * 불꽃 크래시의 계산 (순수 함수). 배수는 100 을 곱한 정수(2.47배 = 247)로 다룬다.
 *
 * <p>불꽃이 x 배를 넘길 확률은 97% ÷ x 다. 그래서 1.1배에서 내리든 50배까지 버티든 오래 하면 건 칩의 97% 를 돌려받는다
 * (1.1배는 열 번에 아홉 번쯤 성공하지만, 한 번 놓치면 앞서 딴 것보다 조금 더 잃는다). 백 판에 세 판은 쏘자마자 터진다.</p>
 */
public final class CrashRules {
    private CrashRules() {}

    public static final double RETURN = 0.97;
    /** 끝까지 오른 불꽃: 이 배수에 닿으면 남은 사람 모두가 받고 끝난다. */
    public static final int MAX = 200;
    /** 한 틱에 배수가 자라는 빠르기 (2배까지 7초, 10배까지 23초, 200배까지 53초). */
    private static final double GROWTH = 0.005;
    /** 배수가 MAX 에 닿는 틱. */
    public static final int LAST = (int) Math.ceil(Math.log(MAX) / GROWTH);
    /** 모두 내린 뒤 남은 길을 보여 주는 빠르기. */
    public static final int RUSH = 4;

    /** 떠난 지 t 틱의 배수. */
    public static double mult(double t) {
        return t <= 0 ? 1 : Math.min(MAX, Math.exp(GROWTH * t));
    }

    /** 화면에 보이고 실제로 받는 배수 × 100 (소수 셋째 자리부터 버린다). */
    public static int cents(double t) {
        return (int) Math.floor(mult(t) * 100 + 1e-7);
    }

    /** 고른 난수 u (0 ≤ u < 1) 로 정하는, 터지는 배수. */
    public static double burstAt(double u) {
        return RETURN / (1 - u);
    }

    /** t 틱에 아직 날고 있는지. */
    public static boolean flying(double burst, long t) {
        return burst > Math.min(MAX, Math.exp(GROWTH * Math.max(0, t)));
    }

    public static long returned(long stake, int cents) {
        return stake * cents / 100;
    }

    /** 모두 내린 때(rushAt, 없으면 음수)부터는 빨리 감긴 틱. */
    public static double flown(double t, long rushAt) {
        return rushAt < 0 || t <= rushAt ? t : rushAt + (t - rushAt) * RUSH;
    }

    /** 마지막 불꽃의 크기: 0 푸시식(2배 아래), 1 둥근 불꽃, 2 금빛 버들(10배부터), 3 피날레(50배부터). */
    public static int tier(int cents) {
        return cents < 200 ? 0 : cents < 1000 ? 1 : cents < 5000 ? 2 : 3;
    }

    public static String format(int cents) {
        return cents / 100 + "." + (cents / 10 % 10) + (cents % 10);
    }
}
