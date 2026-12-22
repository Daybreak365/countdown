#ifndef NYC_DECOR_ANIM
#define NYC_DECOR_ANIM

// 꾸미기 조명의 깜빡임. UV1.x = 방식(0~15) | 빠르기(1~7)<<4 | 무지개<<7 | 선 모양 빛<<8, UV1.y = 전구 번호.
// 시각(초)은 ColorModulator.x 로 받는다: 정점은 그대로 두고 여기서만 밝기를 바꾸므로 매 프레임 다시 만들 것이 없다.
// 카운트다운 연출(LightShow)은 TextureMat 에 실려 온다:
//   [0] = 짝수 전구 색 + 덮는 정도, [1] = 홀수 전구 색 + 밝기, [2] = 반짝임, 무지개, 광선이 막힌 곳(0~1), 불꽃놀이 때 줄임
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
    // 커튼 LED: 번호 = 줄 * 64 + 위에서부터의 자리
    float col = floor(n / 64.0), row = mod(n, 64.0);
    if (mode == 11) { float h = decor_hash(col + 3.0), at = fract(t * (0.16 + 0.1 * h) + h) * 80.0, d = at - row; return d >= 0.0 && d < 7.0 ? 1.0 - d * 0.12 : 0.1; }   // 강설
    if (mode == 12) { float w = 0.5 + 0.5 * sin(row * 0.55 - t * 3.4); return 0.14 + 0.86 * w * w; }            // 아래로 흐름
    if (mode == 13) { float w = 0.5 + 0.5 * sin(col * 0.5 - t * 2.6 + sin(row * 0.3)); return 0.16 + 0.84 * w * w; }   // 물결
    return 1.0;
}

// 접근성 설정: amount 가 작을수록 깜빡임이 얕다 (0 = 늘 켜져 있음)
float decor_steady(ivec2 anim, float time, float amount) {
    return mix(1.0, decor_level(anim, time), amount);
}

vec3 decor_rainbow(float h) {
    vec3 p = abs(fract(vec3(h) + vec3(0.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0) - 1.0;
    return mix(vec3(1.0), clamp(p, 0.0, 1.0), 0.82);
}

vec3 decor_color(vec3 color, ivec2 anim, float time) {
    if (((anim.x >> 7) & 1) == 0) return color;
    float s = 0.4 + 0.3 * float((anim.x >> 4) & 7);
    return decor_rainbow(fract(float(anim.y) * 0.045 - time * s * 0.09));
}

// 행사 색: 전구 번호의 짝홀로 두 색을 나눠 쓴다
vec3 decor_event(ivec2 anim, float time, mat4 show) {
    if (show[2].y > 0.5) return decor_rainbow(fract(float(anim.y) * 0.061 - time * 0.12));
    return (anim.y & 1) == 0 ? show[0].rgb : show[1].rgb;
}

float decor_event_level(ivec2 anim, float time, mat4 show) {
    float h = decor_hash(float(anim.y) + 5.0);
    return show[1].w * (1.0 - show[2].x * 0.6 * (0.5 + 0.5 * sin(time * (3.0 + 4.0 * h) + h * 50.0)));
}
#endif
