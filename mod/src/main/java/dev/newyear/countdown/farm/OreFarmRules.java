package dev.newyear.countdown.farm;

/**
 * 광물 농사 숫자 (서버와 테스트가 함께 쓴다). 서버를 4시간쯤 여는 행사라 그 안에 씨앗 값이 빨리 돌아오게 빨리 자라고,
 * 거두는 양에 상한은 없다 (주인이 정함: 벌면 버는 것). 씨앗은 그 광물 하나 + 밀 씨앗
 * (네더라이트는 다이아몬드 씨앗 + 금 주괴 4)이고, 심은 씨앗은 거둬도 남는다.
 *
 * <p>성장: 바닐라 무작위 틱(randomTickSpeed 3)이면 블록 하나가 평균 4096/3 틱 = 68.3초마다 한 번 틱을 받는다.
 * 그때 {@link Ore#growChance} 확률로 한 단계 자라고, 4단계(0~3)라 세 번 자라면 다 자란다.
 * 가까이에 사람이 있어 청크가 돌 때만 자라므로 네더라이트도 어느 차원에서나 자란다 (네더 밭은 아무도 없으면 멈춘다).
 * 마른 밭에서는 절반 확률 (영혼 흙·모래는 물이 필요 없다). 빛 9 이상이어야 자란다.
 *
 * <p>지금 칩 교환 비율로 젖은 밭 한 칸이 한 시간에 버는 칩: 철 약 33 · 금 약 83 · 다이아몬드 약 200 ·
 * 네더라이트 약 450 (파편 4 + 금 4 = 주괴 1,000칩, 금값 100을 뺀 값).
 * 자라는 족족 거둘 때의 값이라 5~10분마다 돌아보는 사람은 그 절반쯤이다.
 *
 * <p>맞춰 둔 기준: 다이아몬드 8개쯤으로 시작해 밭 12~24칸을 5~10분마다 돌보면 4시간 평균으로 시간당 약 2,400~4,500칩,
 * 보통 소원(약 210칩) 10~20번. 낚시도 같은 벌이로 맞춘다. 더 많이 비는 길은 도박이다 (주인이 정한 방향).
 * 네더라이트가 20분이면 같은 밭에서 시간당 17~34번이 되어 30분으로 늦췄다.
 */
public final class OreFarmRules {
    private OreFarmRules() {}

    public static final int MAX_AGE = 3;
    /** 바닐라 기본 randomTickSpeed 에서 한 블록이 무작위 틱을 받는 평균 간격(초). */
    public static final double TICK_INTERVAL_S = 4096.0 / 3 / 20;
    /** 마른 밭에서 자라는 빠르기. */
    public static final double DRY_FACTOR = 0.5;
    public static final int MIN_LIGHT = 9;

    public enum Ore {
        // 다 자라는 데 철 약 4분, 금 6분, 다이아몬드 10분, 네더라이트 30분 (젖은 밭, 가까이에 사람이 있을 때)
        // 씨앗 값이 돌아오는 데 철 약 9분, 금 18분, 다이아몬드 1시간 (조각 9개), 네더라이트 40분 (씨앗 300칩 = 다이아몬드 1 + 금 4)
        IRON("iron", 0.853, 3, 5),
        GOLD("gold", 0.569, 2, 4),
        DIAMOND("diamond", 0.341, 1, 2),
        NETHERITE("netherite", 0.1138, 1, 1);

        public final String id;
        /** 무작위 틱 한 번에 한 단계 자랄 확률. */
        public final double growChance;
        /** 한 번 거둘 때 나오는 개수 (철·금 조각, 다이아몬드 조각, 네더라이트 파편). */
        public final int yieldMin, yieldMax;
        Ore(String id, double growChance, int yieldMin, int yieldMax) {
            this.id = id;
            this.growChance = growChance;
            this.yieldMin = yieldMin;
            this.yieldMax = yieldMax;
        }

        /** 씨앗부터 다 자랄 때까지 평균 분 (젖은 밭). */
        public double growMinutes() {
            return MAX_AGE * TICK_INTERVAL_S / growChance / 60.0;
        }
    }

    /** 이번 무작위 틱에 자랄 확률. */
    public static double chance(Ore ore, boolean wet) {
        return ore.growChance * (wet ? 1.0 : DRY_FACTOR);
    }

    /** 한 번 거둔 양: roll 은 0 이상 (yieldMax - yieldMin) 이하의 무작위 수. */
    public static int roll(Ore ore, int roll) {
        int span = ore.yieldMax - ore.yieldMin;
        return ore.yieldMin + Math.max(0, Math.min(span, roll));
    }

    /** 한 번 거두는 개수 (설명용): "3~5" 또는 "1". */
    public static String yieldText(Ore ore) {
        return ore.yieldMin == ore.yieldMax ? Integer.toString(ore.yieldMin) : ore.yieldMin + "~" + ore.yieldMax;
    }
}
