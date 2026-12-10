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
