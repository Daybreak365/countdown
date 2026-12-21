package dev.newyear.countdown.casino;

/**
 * 크랩스 규칙 (순수 계산): 주사위 둘의 합.
 *
 * 포인트가 없을 때(첫 굴림) 7 · 11 은 패스 승, 2 · 3 · 12 는 패스 패(12 는 돈패스와 비김), 나머지는 그 수가 포인트가 된다.
 * 포인트가 있으면 7 보다 포인트가 먼저 나오면 패스, 7 이 먼저면 돈패스가 이기고, 7 이면 던지는 사람이 바뀐다.
 * 필드는 한 번 굴릴 때마다, 숫자 칸(4 5 6 8 9 10)은 그 수나 7 이 나올 때까지 간다. 숫자 칸은 이겨도 건 칩이 그 자리에 남는다.
 */
public final class CrapsRules {
    private CrapsRules() {}

    public static final int DICE = 2;
    public static final int PASS = 0, DONT = 1, FIELD = 2, NUMBER = 3, ZONES = 9;
    /** 숫자 칸의 수와, 맞았을 때 따는 칩의 비율 (건 칩의 백분율, 건 칩은 빼고). */
    public static final int[] NUMBERS = {4, 5, 6, 8, 9, 10};
    private static final int[] PROFIT = {180, 140, 115, 115, 140, 180};
    /** 아직 가려지지 않은 칩. */
    public static final long WAIT = -1;

    /** 숫자 칸의 번호 (포인트가 될 수 없는 수면 -1). */
    public static int number(int sum) {
        for (int i = 0; i < NUMBERS.length; i++) if (NUMBERS[i] == sum) return NUMBER + i;
        return -1;
    }

    /** 합이 sum 인 굴림에서 zone 에 건 stake 가 돌려받는 칩 (건 것 포함, 0 = 잃음, WAIT = 다음 굴림까지 간다). point 0 = 첫 굴림. */
    public static long returned(int zone, long stake, int point, int sum) {
        return switch (zone) {
            case PASS -> point == 0 ? sum == 7 || sum == 11 ? stake * 2 : sum == 2 || sum == 3 || sum == 12 ? 0 : WAIT : sum == point ? stake * 2 : sum == 7 ? 0 : WAIT;
            case DONT -> point == 0 ? sum == 7 || sum == 11 ? 0 : sum == 2 || sum == 3 ? stake * 2 : sum == 12 ? stake : WAIT : sum == 7 ? stake * 2 : sum == point ? 0 : WAIT;
            case FIELD -> stake * field(sum);
            default -> sum == NUMBERS[zone - NUMBER] ? stake + stake * PROFIT[zone - NUMBER] / 100 : sum == 7 ? 0 : WAIT;
        };
    }

    /** 필드의 배수 (0 = 꽝). */
    public static int field(int sum) {
        return switch (sum) {
            case 2 -> 3;
            case 12 -> 4;
            case 3, 4, 9, 10, 11 -> 2;
            default -> 0;
        };
    }

    /** 숫자 칸의 배수를 적는 글: ×2.8, ×2.15 (건 칩까지 합친 몫). */
    public static String mult(int zone) {
        String s = "×2." + PROFIT[zone - NUMBER] % 100;
        return s.endsWith("0") ? s.substring(0, s.length() - 1) : s;
    }

    /** 굴린 뒤의 포인트 (0 = 없음). */
    public static int next(int point, int sum) {
        if (point == 0) return number(sum) < 0 ? 0 : sum;
        return sum == point || sum == 7 ? 0 : point;
    }

    /** 던지는 사람이 바뀌는 굴림인지 (포인트를 노리다 7). */
    public static boolean sevenOut(int point, int sum) {
        return point > 0 && sum == 7;
    }

    public static int record(int[] dice) {
        return dice[0] | dice[1] << 3;
    }

    public static int[] dice(int record) {
        return new int[]{record & 7, record >> 3 & 7};
    }
}
