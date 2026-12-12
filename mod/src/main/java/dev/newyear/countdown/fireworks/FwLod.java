package dev.newyear.countdown.fireworks;

/**
 * 그리는 양(세밀도). 시뮬레이션 결과는 같고 "얼마나 그리는지"만 바꾼다.
 * 별을 뺄 때는 별마다 정해진 순위(rank)로 늘 같은 별만 빼서, 세밀도가 바뀌어도 깜빡이지 않는다.
 */
public final class FwLod {
    /** 그릴 별의 비율 0..1. */
    public float detail = 1f;
    /** 꼬리를 나누는 최대 마디 수. */
    public int trailSegments = 6;
    /** 별 하나가 흘리는 반짝이 불티 수. */
    public int glitter = 3;
    /** 타닥 별 하나가 터뜨리는 작은 섬광 수. */
    public int crackle = 6;
    /** 오르는 포탄 꼬리 불티 비율 0..1. */
    public float liftSparks = 1f;
    /** 연기 덩이 비율 0..1 (0 = 연기 없음). */
    public float smoke = 1f;
    /**
     * 별 색의 온도 변화: 켜지는 순간은 거의 흰색, 타는 동안 고유색, 다 탈 무렵 주황·빨간 불씨로 식는다.
     * 꼬리도 머리 쪽은 희고 끝으로 갈수록 붉게 식는다. 끄면 한 색으로 타다 밝기만 준다(예전 모습).
     */
    public boolean temperature;
    /** 연기가 옅어지는 곡선의 지수. 작을수록 오래 짙게 남아 쇼 후반에 연기층이 쌓인다(기본 1.4). */
    public float smokeFade = 1.4f;
    /** 연기 덩이가 퍼지는 크기 배율. */
    public float smokeGrow = 1f;

    public boolean keep(float rank) {
        return rank < detail;
    }

    /** 별을 뺀 만큼 남은 별을 조금 밝힌다(전체 밝기 유지). */
    public float compensation() {
        return detail >= 0.999f ? 1f : (float) Math.min(1.8, 1.0 / Math.sqrt(Math.max(0.05, detail)));
    }

    public static FwLod full() {
        FwLod l = new FwLod();
        l.trailSegments = 9;
        l.glitter = 4;
        l.crackle = 8;
        return l;
    }
}
