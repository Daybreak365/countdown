package dev.newyear.countdown.fireworks;

/**
 * 불꽃이 한 프레임에 내놓는 것들을 받는 쪽. 클라이언트 렌더러가 구현하고, 시험은 개수·범위만 센다.
 * 좌표는 모두 세계 좌표. 색은 0..1 색조, intensity 는 밝기(1 = 보통 별, 겹치면 더해진다).
 */
public interface FwSink {
    /** 카메라를 바라보는 둥근 빛. size = 반지름(블록). */
    void glow(double x, double y, double z, float r, float g, float b, float intensity, float size);

    /** 두 점을 잇는 빛줄기(꼬리). 끝마다 밝기가 다르고, width = 반폭(블록). */
    void streak(double x0, double y0, double z0, double x1, double y1, double z1,
                float r, float g, float b, float i0, float i1, float width);

    /** 주변(연기·땅)을 비추는 빛. radius 는 빛이 닿는 거리의 기준. */
    void light(double x, double y, double z, float r, float g, float b, float intensity, float radius);

    /** 연기 한 덩이. shade = 스스로의 밝기(0..1, 발사 순간 빛을 받은 정도), seed = 모양 무늬. */
    void smoke(double x, double y, double z, float radius, float alpha, float shade, int seed);

    /** 섬광탄처럼 하늘 전체를 번쩍이게 하는 순간. */
    default void skyFlash(double x, double y, double z, float strength) {}
}
