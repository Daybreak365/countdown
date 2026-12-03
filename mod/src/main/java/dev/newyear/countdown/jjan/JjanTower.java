package dev.newyear.countdown.jjan;

/**
 * 짠 샴페인 타워의 시간표와 모양 (모드 전용, Minecraft 와 무관한 순수 계산). 테이블 가운데에 쿠프 잔을 네모 피라미드로
 * 쌓고(위에서부터 1 · 4 · 9 잔) 꼭대기에 샴페인을 부으면, 넘친 술이 층마다 아래 잔들로 흘러내린다.
 * 다 차면 탑에서 흘러나온 샴페인이 둘러앉은 모두의 잔으로 가고, 탑은 사라진다.
 * 서버는 주문한 사람과 그때 손이 빈 모든 자리를 같은 시각에 "준비 중"으로 두고, 클라이언트는 이 시간표로 탑·병·물줄기를 그린다.
 */
public final class JjanTower {
    /** 전체 길이(초). */
    public static final double SECONDS = 9.6;
    /** 층 수 (위에서부터 0층). n 층에는 한 변에 n+1 잔, 모두 (n+1)² 잔. */
    public static final int LEVELS = 3;
    /** 탑 잔 크기: 앉은 자리 잔의 이 배. */
    public static final double SCALE = 0.72;
    /** 병: 나타남, 코르크 펑, 기울여 붓기 시작·끝, 치움. */
    public static final double BOTTLE_IN = 0.7, CORK = 1.35, POUR0 = 1.8, POUR1 = 6.6, BOTTLE_OUT = 7.2;
    /** 층마다 차는 시간 {시작, 끝}: 위층이 다 차 갈 무렵 넘쳐 아래층이 차기 시작한다. */
    private static final double[][] FILL = {{1.9, 3.1}, {2.9, 4.7}, {4.5, 6.6}};
    /** 탑에서 앉은 자리 잔들로 흘러가는 시간, 그리고 탑이 사라지기 시작하는 시각. */
    public static final double SERVE0 = 6.4, SERVE1 = 8.0, FADE0 = 8.4;

    private JjanTower() {}

    public static double smooth(double t) {
        t = t < 0 ? 0 : t > 1 ? 1 : t;
        return t * t * (3 - 2 * t);
    }

    /** 서버가 "준비 중"으로 두는 틱 수. */
    public static int ticks() {
        return (int) Math.ceil(SECONDS * 20 - 1e-6);
    }

    /** level 층의 잔 수. */
    public static int count(int level) {
        return (level + 1) * (level + 1);
    }

    /** t 초에 level 층 잔들이 찬 정도 0..1. */
    public static double levelFill(int level, double t) {
        double[] f = FILL[Math.max(0, Math.min(LEVELS - 1, level))];
        return smooth((t - f[0]) / (f[1] - f[0]));
    }

    /** t 초에 level 층에서 아래층으로 술이 넘쳐흐르는 중인지 (아래층이 차는 동안). */
    public static boolean overflowing(int level, double t) {
        if (level < 0 || level >= LEVELS - 1) return false;
        double[] below = FILL[level + 1];
        return t > below[0] && t < below[1];
    }

    /** 병에서 꼭대기 잔으로 따르는 중인지. */
    public static boolean pouring(double t) {
        return t > POUR0 && t < POUR1;
    }

    /** t 초에 앉은 자리 잔이 찬 정도 0..1 (탑에서 흘러온 샴페인). */
    public static double seatFill(double t) {
        return smooth((t - SERVE0) / (SERVE1 - SERVE0));
    }

    /** 탑에서 앉은 자리 잔들로 물줄기가 이어져 있는지. */
    public static boolean serving(double t) {
        return t > SERVE0 && t < SERVE1 - 0.15;
    }

    /** level 층 잔의 크기 0..1: 아래층부터 차례로 쌓여 나타나고, 다 나눠 준 뒤 모두 작아지며 사라진다. */
    public static double appear(int level, double t) {
        double start = (LEVELS - 1 - level) * 0.18;
        double in = smooth((t - start) / 0.35);
        double out = 1 - smooth((t - FADE0 - level * 0.08) / 0.7);
        return in * out;
    }

    /** 병의 크기 0..1. */
    public static double bottle(double t) {
        return smooth((t - BOTTLE_IN) / 0.3) * (1 - smooth((t - BOTTLE_OUT) / 0.35));
    }

    /** 병이 기운 정도 0..1 (따르는 동안 기울어 있다). */
    public static double tilt(double t) {
        return smooth((t - (POUR0 - 0.4)) / 0.4) * (1 - smooth((t - POUR1) / 0.4));
    }

    /**
     * level 층 i 번째 잔의 자리 {x, z} (잔 반지름 pitch 단위로 이미 곱한 값). 한 변 n = level+1 잔이 pitch 간격으로 놓여,
     * 위층 잔은 아래층 네 잔이 만나는 곳 위에 얹힌다.
     */
    public static double[] spot(int level, int i, double pitch) {
        int n = level + 1;
        int ix = i % n, iz = i / n;
        return new double[]{(ix - (n - 1) / 2.0) * pitch, (iz - (n - 1) / 2.0) * pitch};
    }
}
