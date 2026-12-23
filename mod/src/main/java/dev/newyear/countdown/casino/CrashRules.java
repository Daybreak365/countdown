package dev.newyear.countdown.casino;

/** 불꽃 크래시의 계산 (순수 함수). 배수는 100 을 곱한 정수(2.47배 = 247)로 다룬다. 배수가 오르내리는 길은 {@link CrashFlight}. */
public final class CrashRules {
    private CrashRules() {}

    public static final double RETURN = 0.97;
    /** 끝까지 오른 불꽃: 이 배수에 닿으면 남은 사람 모두가 받고 끝난다. */
    public static final int MAX = 200;
    /** 한 사람이 한 판에 걸 수 있는 칩 (200배면 백만). */
    public static final long MAX_STAKE = 5000;
    /** 모두 내린 뒤 남은 길을 보여 주는 빠르기. */
    public static final int RUSH = 4;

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
