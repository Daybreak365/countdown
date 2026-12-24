#ifndef CG_CIGAR_GLSL
#define CG_CIGAR_GLSL

// 시가 하나의 모양. 축 좌표 s 는 머리(무는 쪽)에서 발(타는 쪽)까지 mm.
// Q[0] 길이, 굵기 반지름, 머리에서 잘라 낸 길이, 발쪽 끝의 s
// Q[1] 머리 모양(둥근 길이), 뾰족함, 발쪽 좁아짐 길이, 발 반지름 몫
// Q[2] 씨앗 셋, 납작함
// Q[3] 불붙은 앞선 s, 재가 붙어 있는 끝, 탄 적 있음, 모락거림
// Q[4] 잎 색 rgb, 기름기
// Q[5] 재 색 rgb, 재 거칠기
// Q[6] 연소 격자의 칸 수(축, 둘레), mm 당 칸, 조각이면 시작 s (0 = 온전)
// Q[7] 침에 젖은 길이, 눌린 자국, 재떨이에 비벼 끈 정도, 금 자라남

uniform sampler2D BurnMap;       // 위 절반 겉, 아래 절반 속: r 온도/1000, g 재, b 숯, a 부풀음
uniform sampler2D AshTex;
uniform sampler2D LeafC;
uniform sampler2D LeafN;
uniform sampler2D FootTex;

vec4 cgBurn(float s, float th, float core) {
    vec2 n = Q[6].xy;
    float x = clamp(s * Q[6].z + 0.5, 0.5, n.x - 0.5) / n.x;
    float y = fract(th / 6.2831853) * n.y + 0.5;       // 둘레 끝에 첫 칸을 한 번 더 두었다
    return textureLod(BurnMap, vec2(x, (y + core * (n.y + 1.0)) / (2.0 * (n.y + 1.0))), 0.0);
}

float cgProfile(float s) {
    float L = Q[0].x, R = Q[0].y;
    float hl = Q[1].x, x = clamp(s / hl, 0.0, 1.0);
    // 머리: 둥근 뚜껑이거나 길게 뾰족한 모양
    float round_ = sqrt(max(1.0 - (1.0 - x) * (1.0 - x), 0.0)), point = pow(x, 0.62) * 0.94 + 0.06 * x;
    float r = mix(round_, point, Q[1].y);
    if (Q[1].z > 0.0) {
        float y = clamp((L - s) / Q[1].z, 0.0, 1.0);
        r *= mix(Q[1].w, 1.0, sin(y * 1.5707963));
    }
    return R * r;
}

// 손으로 만 불규칙함 (mm)
float cgLumps(float s, float th) {
    vec3 sd = Q[2].xyz * 31.0;
    float a = 0.0;
    a += 0.16 * sin(s * 0.052 + sd.x) * cos(th + sd.y) + 0.10 * sin(s * 0.11 + sd.y + th * 2.0);
    a += 0.075 * sin(s * 0.23 + sd.z + th * 3.0) * sin(s * 0.071 + sd.x * 2.0) + 0.045 * sin(s * 0.47 + th + sd.x) * cos(th * 4.0 + sd.y);
    return a;
}

// 래퍼가 감긴 자리: x 결 방향 mm, y 가로 mm, z 이음새까지 거리(mm), 가로 폭
const float CG_PITCH = 31.0;
vec4 cgWrap(float s, float th, float R, out vec2 dir) {
    float P = CG_PITCH, C = 6.2831853 * R;
    float raw = s + P * th / 6.2831853 + Q[2].x * P;
    float n = floor(raw / P), v = raw - n * P;
    float inv = inversesqrt(P * P + C * C);
    dir = vec2(-P, C) * inv;                 // (축, 둘레) 로 본 결의 방향
    float arc = th * R;
    float u = (arc * C - s * P) * inv + n * 0.0;
    u += (n * C) * C * inv;                  // 한 바퀴 돌 때마다 결이 이어지게
    return vec4(u + Q[2].y * 160.0, v * C * inv + Q[2].z * 40.0, v * C * inv, P * C * inv);
}

#endif
