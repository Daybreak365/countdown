#ifndef CG_BONES_GLSL
#define CG_BONES_GLSL

// 손뼈 25개. Bone = 바인드 자리(m) → 손 좌표(m) 의 3×4 행렬, 나머지는 바인드 자세의 관절 자리(mm)와 방향.
layout(std140) uniform Bones {
    vec4 Bone[75];
    vec4 JPos[25];      // w = 마디 길이
    vec4 JFwd[25];      // 손끝 쪽
    vec4 JUp[25];       // 손등 쪽
};

#endif
