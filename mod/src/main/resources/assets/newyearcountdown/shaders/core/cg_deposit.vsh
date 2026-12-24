#version 330
#extension GL_ARB_separate_shader_objects : require

// 막이 잃은 연기를 그 자리의 격자 칸에 더한다 (점마다 화소 하나, 더하기 섞기).
#include <newyearcountdown:cg_nodes.glsl>

uniform sampler2D Node;
uniform sampler2D Atlas;      // 크기만 읽는다

layout(location = 0) flat out float mass;

void main() {
    ivec2 id = ivec2(gl_VertexIndex % Ring.x, gl_VertexIndex / Ring.x);
    vec4 p = texelFetch(Node, id, 0);
    float age = float((Ring.z - id.x + Ring.x) % Ring.x) / 60.0;
    gl_Position = vec4(-4.0, -4.0, 0.0, 1.0);
    gl_PointSize = 1.0;
    mass = 0.0;
    if (p.a <= 0.0) {
        return;
    }
    vec3 c = ndCell(LEVEL, p.xyz);
    if (!cgInside(c, GSz[LEVEL])) {
        return;
    }
#if LEVEL == 0
    if (ndInner(1, ndCell(1, p.xyz)) > 0.0) {
        return;
    }
#endif
    float h = GOrg[LEVEL].w;
    mass = p.a * (exp(Step.x * ndRate(age)) - 1.0) / (h * h * h);
    vec2 sz = vec2(textureSize(Atlas, 0));
    gl_Position = vec4((vec2(cgAtlas(ivec3(c), GSz[LEVEL])) + 0.5) / sz * 2.0 - 1.0, 0.0, 1.0);
}
