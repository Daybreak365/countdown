#ifndef CG_SMOKE_GLSL
#define CG_SMOKE_GLSL
#include <newyearcountdown:cg_grid.glsl>

// 연기 그리기 공용. 자리는 카메라 기준 세계 좌표(블록), 빛은 선형 값.
layout(std140) uniform Smoke {
    mat4 InvViewRot;
    mat4 PrevClip;       // 지난 프레임의 카메라 기준 좌표 → 지난 화면
    vec4 CamDelta;       // 카메라가 움직인 만큼, w = 지난 결과를 쓸 몫
    vec4 Org[3];         // 단계마다 격자 모서리(카메라 기준), w = 칸 크기 (0 이면 없음)
    ivec4 GSize[3];      // 밀도 격자
    ivec4 LSize[2];      // 빛 부피 (L0, L1). w = 가로 타일 수
    vec4 Opt;            // 최대 걸음, 흔들기, 시각, 걸음 배율
    vec4 SigT[3];        // 밀도 1 의 소멸 계수(1/블록): 곁연기, 내뿜은 연기, 수증기
    vec4 Alb[3];         // 산란 알베도, w = HG g
    vec4 AmbSky;         // 하늘빛 (트인 곳)
    vec4 AmbBlock;       // 블록 빛 (횃불 등)
    vec4 SunDir;         // 해·달 쪽, w = 1 이면 그림자를 블록 격자로 추적
    vec4 SunCol;
    ivec4 Counts;        // 빛 수, 그림자 걸음, 산란 옥타브, 디버그 보기
    vec4 Near[4];        // 격자보다 가까운 빛(불씨·라이터): 자리, 반지름
    vec4 NearCol[4];
    ivec4 VoxBlock;      // 카메라 블록 좌표
    vec4 VoxFrac;        // 카메라 블록 안 자리
    vec4 LPos[32];       // 자리, w = 빛의 크기(반지름)
    vec4 LCol[32];       // 색 × 세기, w = 닿는 거리
};

vec3 smRel(vec2 uv, float depth, mat4 invProj) {
#ifdef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    float z = depth;
#else
    float z = depth * 2.0 - 1.0;
#endif
    vec4 v = invProj * vec4(uv * 2.0 - 1.0, z, 1.0);
    return (InvViewRot * vec4(v.xyz / v.w, 0.0)).xyz;
}

vec3 smDir(vec2 uv, mat4 invProj) {
    vec4 v = invProj * vec4(uv * 2.0 - 1.0, 0.5, 1.0);
    return normalize((InvViewRot * vec4(v.xyz / v.w, 0.0)).xyz);
}

vec3 smCell(int l, vec3 p) {
    return (p - Org[l].xyz) / Org[l].w;
}

float smIgn(vec2 p) {
    return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}

float smHg(float c, float g) {
    float k = 1.0 + g * g - 2.0 * g * c;
    return (1.0 - g * g) / (k * sqrt(k));      // 등방이면 1 (4π 를 곱한 값)
}

float smLuma(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

// 격자보다 작은 소용돌이 (발산 없는 사인파 회전 세 겹)
vec3 smEddies(vec3 p, float t) {
    vec3 a = vec3(0.0);
    float g = 1.0;
    for (int i = 0; i < 3; i++) {
        vec3 q = p + vec3(1.7, 9.2, 4.1) * float(i) + vec3(0.31, -0.6, -0.39) * t;
        a += g * vec3(cos(q.y + 1.3 * sin(q.z * 0.7)) - sin(q.z + 1.1 * cos(q.x * 0.6)), cos(q.z + 1.2 * sin(q.x * 0.8)) - sin(q.x + 1.4 * cos(q.y * 0.7)),
                cos(q.x + 1.3 * sin(q.y * 0.9)) - sin(q.y + 1.2 * cos(q.z * 0.5)));
        p = p.yzx * 2.05 + a * 0.35;
        t *= 1.4;
        g *= 0.55;
    }
    return a;
}

#endif
