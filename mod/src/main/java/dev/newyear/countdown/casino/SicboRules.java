package dev.newyear.countdown.casino;

import java.util.Arrays;

/**
 * 다이사이(식보) 규칙 (순수 계산): 주사위 셋의 결과를 맞힌다.
 *
 * 칸: 소(합 4 ~ 10) · 대(합 11 ~ 17, 둘 다 트리플이면 진다), 아무 트리플, 정해진 트리플 여섯, 합계 4 ~ 17, 숫자 하나(1 ~ 6, 나온 개수만큼).
 * 배수는 건 칩까지 합쳐 돌려받는 몫이고, 소수점이 있어 열 배로 적는다. 칸마다 기대 반환이 92 ~ 97% 가 되도록 카지노 배당보다 트리플을 후하게 쳤다.
 */
public final class SicboRules {
    private SicboRules() {}

    public static final int DICE = 3;
    /** 칸 번호: TRIPLE + (눈 - 1), TOTAL + (합 - 4), SINGLE + (눈 - 1). */
    public static final int SMALL = 0, BIG = 1, ANY = 2, TRIPLE = 3, TOTAL = 9, SINGLE = 23, ZONES = 29;
    /** 합계 4 ~ 10 의 배수 × 10 (11 ~ 17 은 거울처럼 같다). */
    private static final int[] TOTAL_TENTHS = {680, 340, 200, 140, 95, 80, 75};

    public static int sum(int[] dice) {
        return Arrays.stream(dice).sum();
    }

    public static boolean triple(int[] dice) {
        return dice[0] == dice[1] && dice[1] == dice[2];
    }

    /** 이 칸이 맞았을 때의 배수 × 10 (숫자 하나는 한 개 나왔을 때). */
    public static int tenths(int zone) {
        if (zone >= SINGLE) return 20;
        if (zone >= TOTAL) return TOTAL_TENTHS[Math.min(zone - TOTAL, 13 - (zone - TOTAL))];
        return zone >= TRIPLE ? 2000 : zone == ANY ? 340 : 20;
    }

    /** 배수를 적는 글: ×34, ×9.5. */
    public static String mult(int tenths) {
        return "×" + tenths / 10 + (tenths % 10 == 0 ? "" : "." + tenths % 10);
    }

    /** zone 에 stake 를 걸었을 때 돌려받는 칩 (건 것 포함, 0 = 잃음, 소수점 아래는 버린다). */
    public static long returned(int zone, long stake, int[] dice) {
        int s = sum(dice);
        boolean t = triple(dice);
        int tenths;
        if (zone >= SINGLE) {
            int n = 0;
            for (int d : dice) if (d == zone - SINGLE + 1) n++;
            tenths = n == 0 ? 0 : (n + 1) * 10;
        } else {
            boolean won = zone >= TOTAL ? s == zone - TOTAL + 4 : zone >= TRIPLE ? t && dice[0] == zone - TRIPLE + 1 : zone == ANY ? t : !t && (zone == SMALL ? s <= 10 : s >= 11);
            tenths = won ? tenths(zone) : 0;
        }
        return stake * tenths / 10;
    }

    /** 지난 결과 하나를 수 하나로. */
    public static int record(int[] dice) {
        return dice[0] | dice[1] << 3 | dice[2] << 6;
    }

    public static int[] dice(int record) {
        return new int[]{record & 7, record >> 3 & 7, record >> 6 & 7};
    }
}
