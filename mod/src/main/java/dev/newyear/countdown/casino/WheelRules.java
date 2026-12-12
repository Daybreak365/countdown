package dev.newyear.countdown.casino;

/**
 * 일반 돌림판 규칙 (순수 로직, Minecraft 없이 단위 테스트로 검증한다).
 *
 * 휠은 42칸이고 칸마다 배수 하나(×2 · ×4 · ×8 · ×10 · ×20 · ×40)가 오방색(백·청·황·적·흑)과 색동으로 칠해져 있다.
 * 배수 × 칸 수 가 모두 40 이 되게(20·10·5·4·2·1 칸) 맞춰서, 어느 배수에 걸어도 기대 반환이 40/42 ≈ 95.2% 로 같다.
 * 배수는 건 칩까지 포함해 돌려받는 양이다: ×2 에 10 을 걸어 맞으면 20 을 받는다(순이익 10).
 * 결과는 서버가 42칸 중 하나를 고르게 뽑는다.
 */
public final class WheelRules {
    private WheelRules() {}

    public static final int KINDS = 6;
    /** 배수 종류마다: 돌려받는 배수, 휠 위 칸 수. */
    public static final int[] MULT = {2, 4, 8, 10, 20, 40};
    public static final int[] COUNT = {20, 10, 5, 4, 2, 1};
    /** 말(lang) 키 이름: 오방색 다섯 + 색동(복). */
    public static final String[] IDS = {"white", "blue", "yellow", "red", "black", "saekdong"};
    /** 가장 큰 배수(복). */
    public static final int JACKPOT = 5;

    /** 칸 바탕색과 글자색 (RGB). 색동 칸 바탕은 줄무늬라 대표색(금)만 둔다. */
    public static final int[] COLOR = {0xF3EBDA, 0x2C5DA8, 0xF0C23A, 0xC8323C, 0x23252D, 0xE8C46A};
    public static final int[] INK = {0x6A2A22, 0xF7F3EA, 0x4A3410, 0xFFF1D6, 0xE8C46A, 0x8E1B26};
    /** 색동 줄 색 (휠의 복 칸·베팅판 복 칸): 빨강 · 노랑 · 초록 · 파랑 · 분홍 · 흰색 · 남색. */
    public static final int[] SAEKDONG = {0xD2343C, 0xF2C230, 0x3E9A4E, 0x2F64B5, 0xF08AA8, 0xF6F1E6, 0x3A3F8F};

    /**
     * 휠 칸 순서: 칸 0 이 처음(설치했을 때) 바늘 아래에 있고, 앞에서 볼 때 시계 방향으로 번호가 커진다.
     * ×2 가 다른 배수 사이사이에 끼고, 큰 배수끼리는 고르게 흩어져 있다(같은 배수는 이웃하지 않는다).
     */
    public static final int[] WHEEL = {5, 0, 2, 1, 0, 3, 0, 1, 0, 2, 0, 1, 0, 4, 0, 1, 0, 3, 0, 2, 0, 1,
            0, 1, 2, 0, 3, 0, 1, 0, 4, 0, 1, 0, 2, 0, 1, 0, 3, 0, 1, 0};
    public static final int SEGMENTS = WHEEL.length;

    /** 칸의 배수 종류. */
    public static int kindAt(int segment) {
        return WHEEL[Math.floorMod(segment, SEGMENTS)];
    }

    /** 이 종류에 건 칩이 이 결과 칸에서 맞았는지. */
    public static boolean wins(int kind, int segment) {
        return segment >= 0 && kindAt(segment) == kind;
    }

    /** 돌려받는 칩 (건 칩 포함). 지면 0. */
    public static long returnFor(int kind, long stake, int segment) {
        return wins(kind, segment) ? stake * MULT[kind] : 0;
    }

    /** 기대 반환율 (건 칩 1 당 돌려받는 양의 기댓값). */
    public static double rtp(int kind) {
        return (double) COUNT[kind] * MULT[kind] / SEGMENTS;
    }

    public static boolean validKind(int kind) {
        return kind >= 0 && kind < KINDS;
    }
}
