package dev.newyear.countdown.casino;

import java.util.Arrays;

/**
 * 친치로(チンチロリン) 규칙 (순수 계산). 주사위 셋을 대접에 던져 나온 눈(役)으로 부모와 겨룬다. 눈이 나올 때까지 세 번까지 던진다.
 *
 * 센 순서: 핀조로(1·1·1, 다섯 배) > 조로(같은 눈 셋, 세 배, 큰 눈이 위) > 시고로(4·5·6, 두 배) > 눈 6 … 1 (짝을 뺀 나머지 하나) > 눈 없음 > 히후미(1·2·3, 두 배로 짐).
 * 쇼벤(주사위가 대접 밖으로 튐)은 그 자리에서 눈 없음이다. 같으면 비기고, 둘 다 눈이 없으면 부모가 이긴다.
 * 배수는 이긴 쪽 눈의 배수이고, 진 쪽이 히후미면 적어도 두 배다.
 */
public final class ChinchiroRules {
    private ChinchiroRules() {}

    public static final int DICE = 3, THROWS = 3;
    /** 한 사람이 거는 칩. */
    public static final long MIN_STAKE = 20, MAX_STAKE = 2000;
    /** 눈사람이 부모일 때 딴 칩에서 떼는 수수료 (%). 사람이 부모면 없다. */
    public static final int FEE = 5;
    /** 한 번 던질 때 주사위 하나가 대접 밖으로 튈 확률 (쇼벤). */
    public static final double OUT_CHANCE = 0.012;
    /** 가장 큰 배수: 판을 시작할 때 건 칩의 이만큼까지 맡아 둔다. */
    public static final int MAX_MULT = 5;

    /** 눈의 종류 (센 것부터). */
    public static final int PINZORO = 0, ZOROME = 1, SHIGORO = 2, POINT = 3, NONE = 4, HIFUMI = 5, OUT = 6;
    public static final String[] IDS = {"pinzoro", "zorome", "shigoro", "point", "none", "hifumi", "out"};

    /** 나온 눈. value = 조로의 눈이나 POINT 의 눈 (나머지는 0). */
    public record Hand(int type, int value) {
        /** 비교하는 세기. */
        public int rank() {
            return switch (type) {
                case PINZORO -> 30;
                case ZOROME -> 20 + value;
                case SHIGORO -> 10;
                case POINT -> value;
                case HIFUMI -> -1;
                default -> 0;
            };
        }

        /** 이겼을 때의 배수. */
        public int wins() {
            return type == PINZORO ? 5 : type == ZOROME ? 3 : type == SHIGORO ? 2 : 1;
        }

        /** 졌을 때의 배수. */
        public int loses() {
            return type == HIFUMI ? 2 : 1;
        }

        /** 눈이 나와서 (또는 쇼벤이라) 더 던지지 않는다. */
        public boolean ends() {
            return type != NONE;
        }

        public boolean special() {
            return type == PINZORO || type == ZOROME || type == SHIGORO;
        }
    }

    public static Hand hand(int[] dice, boolean out) {
        if (out) return new Hand(OUT, 0);
        int[] a = dice.clone();
        Arrays.sort(a);
        if (a[0] == a[2]) return a[0] == 1 ? new Hand(PINZORO, 0) : new Hand(ZOROME, a[0]);
        if (a[0] == 4 && a[1] == 5 && a[2] == 6) return new Hand(SHIGORO, 0);
        if (a[0] == 1 && a[1] == 2 && a[2] == 3) return new Hand(HIFUMI, 0);
        if (a[0] == a[1]) return new Hand(POINT, a[2]);
        if (a[1] == a[2]) return new Hand(POINT, a[0]);
        return new Hand(NONE, 0);
    }

    /** 자식이 받을 배수: 양수면 이긴 배수, 음수면 진 배수, 0 이면 비김. */
    public static int compare(Hand child, Hand parent) {
        int c = child.rank(), p = parent.rank();
        if (c > p) return Math.max(child.wins(), parent.loses());
        if (c < p || c == 0) return -Math.max(parent.wins(), child.loses());
        return 0;
    }

    /** 딴 칩 (수수료를 뗀 뒤). */
    public static long gain(long stake, int mult, boolean house) {
        long g = stake * mult;
        return house ? g - g * FEE / 100 : g;
    }

    /** 가진 칩으로 감당할 수 있는 배수 (0 ~ MAX_MULT): 따는 것도 잃는 것도 이 배수까지다. */
    public static int cover(long stake, long chips) {
        return stake <= 0 ? 0 : (int) Math.max(0, Math.min(MAX_MULT, chips / stake));
    }
}
