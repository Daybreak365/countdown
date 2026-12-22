#ifndef NYC_DECOR_ANIM
#define NYC_DECOR_ANIM

// 꾸미기 조명의 깜빡임. UV1.x = 방식(0~15) | 빠르기(1~7)<<4 | 무지개<<7 | 선 모양 빛<<8, UV1.y = 전구 번호.
// 시각(초)은 ColorModulator.x 로 받는다: 정점은 그대로 두고 여기서만 밝기를 바꾸므로 매 프레임 다시 만들 것이 없다.
float decor_hash(float n) {
    return fract(sin(n * 12.9898) * 43758.5453);
}

float decor_level(ivec2 anim, float time) {
    int mode = anim.x & 15;
    float s = 0.4 + 0.3 * float((anim.x >> 4) & 7), n = float(anim.y), t = time * s;
    if (mode == 2) return 0.5 + 0.5 * (0.5 - 0.5 * cos(t * 1.6));                                              // 천천히 숨쉬기
    if (mode == 3) {                                                                                          // 제각각 반짝임
        float h = decor_hash(n + 1.0);
        return 0.22 + 0.78 * smoothstep(-0.35, 0.55, sin(t * (1.6 + 2.2 * h) + h * 60.0));
    }
    if (mode == 4) return mod(n - floor(t * 3.0), 3.0) < 0.5 ? 1.0 : 0.16;                                     // 차례로
    if (mode == 5) { float w = 0.5 + 0.5 * sin(n * 0.5 - t * 3.0); return 0.15 + 0.85 * w * w; }                // 파도
    if (mode == 6) return fract(t * 0.55) < 0.6 ? 1.0 : 0.06;                                                 // 깜빡임
    if (mode == 7) return mod(n + floor(t * 1.4), 2.0) < 0.5 ? 1.0 : 0.16;                                     // 홀짝
    if (mode == 8) { float h = decor_hash(n + 7.0); return 0.62 + 0.38 * pow(max(0.0, sin(t * (0.5 + h) + h * 40.0)), 10.0); }   // 크리스털 반짝임
    return 1.0;
}

vec3 decor_color(vec3 color, ivec2 anim, float time) {
    if (((anim.x >> 7) & 1) == 0) return color;
    float s = 0.4 + 0.3 * float((anim.x >> 4) & 7), h = fract(float(anim.y) * 0.045 - time * s * 0.09);
    vec3 p = abs(fract(vec3(h) + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0) - 1.0;
    return mix(vec3(1.0), clamp(p, 0.0, 1.0), 0.82);
}
#endif
