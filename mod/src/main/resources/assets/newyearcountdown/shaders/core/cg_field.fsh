#version 330
#extension GL_ARB_separate_shader_objects : require

// 점검용: 유체의 한 단면을 화면에 겹쳐 본다. Counts.w = 10 온도, 11 밀도, 12 속도, 13 압력, 14 막힌 칸
#include <newyearcountdown:cg_smoke.glsl>

uniform sampler2D Vel0;
uniform sampler2D Vel1;
uniform sampler2D Den0;
uniform sampler2D Den1;
uniform sampler2D Pres0;
uniform sampler2D Pres1;
uniform sampler2D Wall;

layout(location = 0) in vec2 texCoord;
layout(location = 1) flat in mat4 invProj;
layout(location = 0) out vec4 fragColor;

vec3 heat(float x) {
    x = clamp(x, 0.0, 1.0);
    return clamp(vec3(3.0 * x - 0.6, 3.0 * x - 1.6, x < 0.35 ? 2.2 * x : 3.2 * x - 2.2 + 0.4 * (1.0 - x)), 0.0, 1.0);
}

vec3 sided(float x) {
    x = clamp(x, -1.0, 1.0);
    return x > 0.0 ? mix(vec3(0.05), vec3(1.0, 0.35, 0.1), x) : mix(vec3(0.05), vec3(0.15, 0.5, 1.0), -x);
}

void main() {
    vec3 d = smDir(texCoord, invProj), f = smDir(vec2(0.5), invProj), n = normalize(vec3(f.x, 1e-4, f.z));
    vec3 mid = Org[1].xyz + Org[1].w * vec3(GSize[1].xyz) * 0.5;
    if (Org[2].w > 0.0) mid = Org[2].xyz + Org[2].w * vec3(GSize[2].xyz) * vec3(0.5, 0.3, 0.5);     // 타는 끝을 지나는 단면
    float t = dot(mid, n) / dot(d, n);
    if (t <= 0.0) discard;
    vec3 p = d * t, c1 = (p - Org[1].xyz) / Org[1].w, c0 = (p - Org[0].xyz) / Org[0].w;
    bool in1 = Org[1].w > 0.0 && cgInside(c1, GSize[1]);
    if (!in1 && !cgInside(c0, GSize[0])) discard;
    vec4 v = in1 ? cgSample(Vel1, GSize[1], c1) : cgSample(Vel0, GSize[0], c0);
    vec4 q = in1 ? cgSample(Den1, GSize[1], c1) : cgSample(Den0, GSize[0], c0);
    float pr = in1 ? cgSample(Pres1, GSize[1], c1).r : cgSample(Pres0, GSize[0], c0).r;
    vec3 col = vec3(0.0);
    int m = Counts.w;
    if (m == 10) col = heat(log2(1.0 + max(v.w, 0.0) * 6.0) / 9.0);
    else if (m == 11) col = vec3(q.r, q.g, q.b) / (1.0 + dot(q.rgb, vec3(1.0))) + 0.04;
    else if (m == 12) col = (v.xyz * 0.5 / (0.15 + length(v.xyz)) + 0.5) * clamp(length(v.xyz) * 2.5, 0.06, 1.0);
    else if (m == 13) col = sided(pr * 1500.0);
    else col = texelFetch(Wall, cgAtlas(ivec3(clamp(c0, vec3(0.0), vec3(GSize[0].xyz) - 1.0)), GSize[0]), 0).r > 0.5 ? vec3(1.0, 0.3, 0.2) : vec3(0.05, 0.10, 0.08);
    // 격자의 겹과 칸
    vec3 e = in1 ? min(c1, vec3(GSize[1].xyz) - c1) : vec3(9.0);
    if (min(e.x, min(e.y, e.z)) < 0.7) col = vec3(1.0, 0.9, 0.2);
    fragColor = vec4(col, 0.78);
}
