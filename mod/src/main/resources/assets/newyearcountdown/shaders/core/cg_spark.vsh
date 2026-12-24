#version 330
#extension GL_ARB_separate_shader_objects : require

// 불티: 움직인 만큼 늘어난 빛줄기. Spk[2i] = 자리(카메라 기준), 온도 / Spk[2i+1] = 늘어난 만큼, 굵기
#include <minecraft:projection.glsl>
#include <newyearcountdown:cg_lit.glsl>

layout(std140) uniform Sparks {
    vec4 Spk[192];
};

layout(location = 0) out vec3 vP;
layout(location = 1) out vec2 vUv;
layout(location = 2) flat out float vHeat;

void main() {
    vec4 a = Spk[gl_InstanceIndex * 2], b = Spk[gl_InstanceIndex * 2 + 1];
    vec2 q = vec2((gl_VertexIndex == 1 || gl_VertexIndex == 2 || gl_VertexIndex == 4) ? 1.0 : -1.0, (gl_VertexIndex == 2 || gl_VertexIndex == 4 || gl_VertexIndex == 5) ? 1.0 : -1.0);
    vec3 d = b.xyz, side = cross(d, a.xyz);
    float l = length(side);
    side = l > 1e-9 ? side / l : normalize(cross(a.xyz, vec3(0.0, 1.0, 0.01)));
    vec3 al = length(d) > 1e-6 ? normalize(d) : normalize(cross(side, a.xyz));
    // 멀어져도 한 점보다 가늘어지지 않게
    float w = max(b.w, length(a.xyz) * 0.0011);
    vP = a.xyz - d * (q.y * 0.5 + 0.5) + side * q.x * w * 2.2 + al * q.y * w * 2.2;
    vUv = q;
    vHeat = a.w * b.w / w;
    gl_Position = ProjMat * vec4(transpose(mat3(InvViewRot)) * vP, 1.0);
}
