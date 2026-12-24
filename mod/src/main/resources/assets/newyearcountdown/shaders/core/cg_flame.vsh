#version 330
#extension GL_ARB_separate_shader_objects : require

// 불꽃을 담은 상자. Q[0] 높이, 폭(블록), 종류(0 라이터, 1 토치), 세기 / Q[1] 끝이 휘는 쪽(블록), 시각 / Q[2] 씨앗
#include <minecraft:projection.glsl>
#include <newyearcountdown:cg_lit.glsl>

layout(location = 0) out vec3 vP;
layout(location = 1) out vec3 vO;

const int IDX[36] = int[36](0, 1, 3, 0, 3, 2, 4, 6, 7, 4, 7, 5, 0, 4, 5, 0, 5, 1, 2, 3, 7, 2, 7, 6, 0, 2, 6, 0, 6, 4, 1, 5, 7, 1, 7, 3);

void main() {
    int i = IDX[gl_VertexIndex];
    vec3 c = vec3(i & 1, (i >> 1) & 1, i >> 2);
    float w = Q[0].y * 1.6 + length(Q[1].xz);
    vO = vec3((c.x * 2.0 - 1.0) * w, (c.y * 1.25 - 0.12) * Q[0].x, (c.z * 2.0 - 1.0) * w);
    vP = (Model * vec4(vO, 1.0)).xyz;
    gl_Position = ProjMat * vec4(transpose(mat3(InvViewRot)) * vP, 1.0);
}
