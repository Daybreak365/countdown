#ifndef CG_FLUID_GLSL
#define CG_FLUID_GLSL
#include <newyearcountdown:cg_grid.glsl>

// 유체 한 단계의 상수. 속도는 블록/초, 온도는 둘레보다 뜨거운 정도(K), 발생원·캡슐은 격자 모서리 기준 블록 좌표.
layout(std140) uniform Fluid {
    ivec4 Size;       // nx ny nz, 가로 타일 수
    ivec4 Shift;      // 이번에 격자가 옮겨 간 칸 수, w = 단계
    vec4 Cell;        // 칸 크기(블록), dt, 시각(초), 1 이면 부모 격자 있음
    vec4 ToParent;    // 부모 칸 좌표 = c * w + xyz
    ivec4 PSize;
    vec4 ToRoot;      // L0 칸 좌표 = c * w + xyz (벽 지도는 L0 한 장뿐이다)
    ivec4 RSize;
    vec4 Wind;        // 바깥 바람, w = 바람을 따라가는 빠르기(1/초)
    vec4 Phys;        // 부력(블록/s² 매 K), 와도 보존, 밀도 감쇠(1/초), 식는 빠르기(1/초)
    vec4 Air;         // 세계에 붙은 결의 자리, w = 방 공기가 일렁이는 빠르기(블록/s)
    ivec4 Counts;     // 발생원, 캡슐, 프레임, 0
    vec4 SrcA[16];    // xyz 처음, w 반지름
    vec4 SrcB[16];    // xyz 끝, w 열 (K/초)
    vec4 SrcV[16];    // xyz 속도, w 속도를 맞추는 빠르기(1/초)
    vec4 SrcD[16];    // 밀도/초: 곁연기, 내뿜은 연기, 수증기, 맥동 세기
    vec4 CapA[24];    // xyz, 반지름 (몸·팔·손·탁자 위 물건)
    vec4 CapB[24];    // xyz, w = 1 이면 안쪽을 완전히 막음
    vec4 CapV[24];    // 속도
};

// 벽 지도: r = 막힘, g = 하늘이 트인 정도, b = 블록 빛
vec4 cgWall(sampler2D wall, vec3 c) {
    return cgFetch(wall, RSize, ivec3(floor(c * ToRoot.w + ToRoot.xyz)));
}

// 바람이 드는 정도: 하늘 빛이 온전히 닿는 곳만 바깥이다 (창가의 하늘 빛은 바람이 아니다)
float cgOpen(vec4 wall) {
    return smoothstep(0.72, 0.98, wall.g);
}

float cgSegment(vec3 p, vec3 a, vec3 b, out float t) {
    vec3 ab = b - a;
    t = clamp(dot(p - a, ab) / max(dot(ab, ab), 1e-9), 0.0, 1.0);
    return length(p - a - ab * t);
}

vec3 cgHash3(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.xxy + p.yxx) * p.zyx);
}

#endif
