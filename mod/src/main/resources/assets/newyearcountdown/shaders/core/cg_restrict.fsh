#version 330
#extension GL_ARB_separate_shader_objects : require

// 아이 격자의 평균을 부모 격자에 되돌린다 (상수는 아이 것, 그리는 곳은 부모).
#include <newyearcountdown:cg_fluid.glsl>

uniform sampler2D Vel;
uniform sampler2D Den;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 outV;
layout(location = 1) out vec4 outD;

void main() {
    ivec3 pc = cgCell(ivec2(gl_FragCoord.xy), PSize);
    if (pc.z >= PSize.z) {
        discard;
    }
    float r = 1.0 / ToParent.w;
    vec3 c = (vec3(pc) + 0.5 - ToParent.xyz) * r;
    if (any(lessThan(c, vec3(1.5 * r))) || any(greaterThan(c, vec3(Size.xyz) - 1.5 * r))) {
        discard;
    }
    vec4 v = vec4(0.0), d = vec4(0.0);
    for (int i = 0; i < 8; i++) {
        vec3 q = c + (vec3(i & 1, (i >> 1) & 1, i >> 2) - 0.5) * (0.5 * r);
        v += cgSample(Vel, Size, q);
        d += cgSample(Den, Size, q);
    }
    outV = v / 8.0;
    outD = d / 8.0;
}
