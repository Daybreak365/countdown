#version 330
#extension GL_ARB_separate_shader_objects : require

#include <newyearcountdown:cg_lit.glsl>

layout(location = 0) in vec3 vP;
layout(location = 1) in vec2 vUv;
layout(location = 2) flat in float vHeat;
layout(location = 0) out vec4 fragColor;

void main() {
    if (litHidden(vP, gl_FragCoord, Q[9].zw)) discard;
    float g = exp(-vUv.x * vUv.x * 5.0) * smoothstep(1.0, 0.6, abs(vUv.y)) * (0.35 + 0.65 * smoothstep(1.0, -0.8, vUv.y));
    vec3 c = litHeat(vHeat) * g * 1.6;
    if (max(c.r, c.g) < 0.004) discard;
    fragColor = vec4(c, clamp(c.r * 0.35, 0.0, 1.0));
}
