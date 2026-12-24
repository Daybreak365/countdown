package dev.newyear.countdown.cigar;

/**
 * 시가 여덟 종류. 길이·굵기는 실제 규격(mm)이고 나머지는 잎의 성격이다.
 * 게임에서는 실물의 1.6배로 그린다 (1블록 = 625mm).
 */
public enum Vitola {
    PETIT_CORONA("petit_corona", 129, 16.7f, 8.5f, 0, 0, 1, 0x7A4A24, 0.95f, 1.12f, 0.80f, 0xC9C5BE, 0.85f, 0.35f),
    CORONA("corona", 142, 16.7f, 8.5f, 0, 0, 1, 0x6B3E1E, 1.00f, 1.05f, 0.88f, 0xC4C0BA, 0.95f, 0.45f),
    ROBUSTO("robusto", 124, 19.8f, 9.8f, 0, 0, 1, 0x57301A, 1.08f, 0.95f, 1.05f, 0xD2CFC9, 1.10f, 0.60f),
    TORO("toro", 152, 19.8f, 9.8f, 0, 0, 1, 0x4A2815, 1.10f, 0.92f, 1.10f, 0xD6D4CF, 1.15f, 0.65f),
    CHURCHILL("churchill", 178, 18.7f, 9.3f, 0, 0, 1, 0x64391C, 1.02f, 0.98f, 1.00f, 0xCBC8C1, 1.05f, 0.50f),
    TORPEDO("torpedo", 156, 20.6f, 38f, 1, 0, 1, 0x3C2114, 1.14f, 0.88f, 1.15f, 0xDAD8D4, 1.20f, 0.75f),
    DOUBLE_CORONA("double_corona", 194, 19.4f, 9.6f, 0, 0, 1, 0x704422, 1.00f, 0.96f, 1.08f, 0xC6C2BB, 1.00f, 0.40f),
    FIGURADO("figurado", 150, 20.0f, 34f, 0.85f, 30f, 0.52f, 0x2E1A11, 1.18f, 0.85f, 1.20f, 0xDEDCD8, 1.25f, 0.85f);

    public final String id;
    /** 길이, 지름 (mm). */
    public final float length, diameter;
    /** 머리가 좁아지는 길이, 뾰족한 정도, 발쪽이 좁아지는 길이와 발 반지름의 몫. */
    public final float headLen, point, footLen, footFrac;
    /** 래퍼 색 (sRGB). */
    public final int wrapper;
    /** 담뱃잎 밀도, 타는 빠르기, 연기 진하기. */
    public final float density, burnRate, smoke;
    public final int ash;
    /** 재가 버티는 힘, 잎의 기름기. */
    public final float cohesion, oil;

    Vitola(String id, float length, float diameter, float headLen, float point, float footLen, float footFrac, int wrapper, float density, float burnRate, float smoke, int ash,
            float cohesion, float oil) {
        this.id = id;
        this.length = length;
        this.diameter = diameter;
        this.headLen = headLen;
        this.point = point;
        this.footLen = footLen;
        this.footFrac = footFrac;
        this.wrapper = wrapper;
        this.density = density;
        this.burnRate = burnRate;
        this.smoke = smoke;
        this.ash = ash;
        this.cohesion = cohesion;
        this.oil = oil;
    }

    private static final Vitola[] ALL = values();

    public static Vitola of(int i) {
        return ALL[Math.clamp(i, 0, ALL.length - 1)];
    }

    /** 머리를 자르는 자리 (mm). */
    public float cut() {
        return point > 0.5f ? 9f : 3.2f;
    }

    /** 밴드 가운데 자리와 폭 (mm, 머리에서). */
    public float bandAt() {
        return point > 0.5f ? 44f : 27f;
    }

    public static final float BAND = 17f;

    /** 여기까지 타면 더 피울 수 없다 (손가락이 뜨겁다). */
    public float stub() {
        return 30f;
    }

    /** 축 자리 s(mm)에서의 반지름 (셰이더 cgProfile 과 같은 식). */
    public float radius(float s) {
        float x = Math.clamp(s / headLen, 0, 1);
        double round = Math.sqrt(Math.max(1 - (1 - x) * (1 - x), 0)), pt = Math.pow(x, 0.62) * 0.94 + 0.06 * x;
        double r = round + (pt - round) * point;
        if (footLen > 0) {
            double y = Math.clamp((length - s) / footLen, 0, 1);
            r *= footFrac + (1 - footFrac) * Math.sin(y * Math.PI / 2);
        }
        return (float) (diameter * 0.5 * r);
    }
}
