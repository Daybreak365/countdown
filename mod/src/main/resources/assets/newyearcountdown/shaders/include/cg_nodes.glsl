#ifndef CG_NODES_GLSL
#define CG_NODES_GLSL
#include <newyearcountdown:cg_grid.glsl>

// 연기 막(streak surface): 시가 끝 둘레에서 1/60 초마다 고리 하나를 내보내고, 고리의 점들을 유체 격자의 속도로 흘려 보낸다.
// 가로 = 나이 고리 버퍼, 세로 = 발생원 × 가닥. 자리는 NodeOrg 기준 블록 좌표(32비트), a = 점 하나의 연기량.
layout(std140) uniform Nodes {
    ivec4 Ring;       // 나이 칸 수, 가닥 수, 가장 새 칸, 프레임
    vec4 Step;        // dt, 시각, 0, 그릴 때 앞당길 시간
    vec4 Rebase;
    vec4 GOrg[3];     // 단계마다 격자 모서리(NodeOrg 기준), w = 칸 크기 (0 = 없음)
    ivec4 GSz[3];
    vec4 EmP[12];      // 고리 가운데, w 반지름
    vec4 EmX[12];      // 고리의 두 축, w = 점마다 연기량
    vec4 EmY[12];      // w = 처음 떠오르는 빠르기
    vec4 EmV[12];      // 발생원의 속도, w = 1 이면 이번에 이 줄을 비운다, 0.25 면 거센 입김
};

// 막에서 격자로 넘어가는 빠르기(1/초): 늙을수록 빨리 번져 없어진다
float ndRate(float age) {
    return 0.015 + 1.0 * smoothstep(0.7, 3.6, age) + 3.5 * smoothstep(0.72, 0.97, age / (float(Ring.x) / 60.0));
}

vec3 ndCell(int l, vec3 p) {
    return (p - GOrg[l].xyz) / GOrg[l].w;
}

float ndInner(int l, vec3 c) {
    if (GOrg[l].w <= 0.0) {
        return 0.0;
    }
    vec3 e = min(c, vec3(GSz[l].xyz) - c);
    return clamp(min(e.x, min(e.y, e.z)) * 0.25 - 0.4, 0.0, 1.0);
}

#endif
