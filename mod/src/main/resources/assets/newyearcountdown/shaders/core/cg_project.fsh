#version 330
#extension GL_ARB_separate_shader_objects : require

// 투영: 압력 기울기를 빼 발산을 없앤다. 막힌 쪽으로 드나드는 성분은 지운다.
#include <newyearcountdown:cg_fluid.glsl>

uniform sampler2D Vel;
uniform sampler2D Pres;
uniform sampler2D Div;
uniform sampler2D PresParent;
uniform sampler2D VelParent;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;
layout(location = 1) out vec4 outMac;

float at(ivec3 c, float self, bool blocked) {
    if (blocked) {
        return self;
    }
    if (any(lessThan(c, ivec3(0))) || any(greaterThanEqual(c, Size.xyz))) {
        return Cell.w > 0.5 ? cgSample(PresParent, PSize, (vec3(c) + 0.5) * ToParent.w + ToParent.xyz).r : 0.0;
    }
    return texelFetch(Pres, cgAtlas(c, Size), 0).r;
}

void main() {
    ivec2 px = ivec2(gl_FragCoord.xy);
    vec4 dv = texelFetch(Div, px, 0);
    if (dv.b > 0.5) {
        fragColor = outMac = vec4(0.0);
        return;
    }
    ivec3 c = cgCell(px, Size);
    vec4 v = texelFetch(Vel, px, 0);
    // 면을 지나는 흐름
    float p0 = texelFetch(Pres, px, 0).r;
    vec3 m = vec3(0.0);
    for (int a = 0; a < 3; a++) {
        ivec3 e = c - ivec3(a == 0 ? 1 : 0, a == 1 ? 1 : 0, a == 2 ? 1 : 0);
        if ((int(dv.g + 0.5) >> (2 * a + 1) & 1) != 0) continue;
        float u = e[a] >= 0 ? cgFetch(Vel, Size, e)[a] : Cell.w > 0.5 ? cgSample(VelParent, PSize, (vec3(e) + 0.5) * ToParent.w + ToParent.xyz)[a] : 0.0;
        m[a] = 0.5 * (v[a] + u) - (p0 - at(e, p0, false)) / Cell.x;
    }
    outMac = vec4(m, 0.0);
    float p = texelFetch(Pres, px, 0).r;
    int b = int(dv.g + 0.5);
    vec3 g = vec3(at(c + ivec3(1, 0, 0), p, (b & 1) != 0) - at(c - ivec3(1, 0, 0), p, (b & 2) != 0),
            at(c + ivec3(0, 1, 0), p, (b & 4) != 0) - at(c - ivec3(0, 1, 0), p, (b & 8) != 0),
            at(c + ivec3(0, 0, 1), p, (b & 16) != 0) - at(c - ivec3(0, 0, 1), p, (b & 32) != 0));
    v.xyz -= g * (0.5 / Cell.x);
    if ((b & 1) != 0) v.x = min(v.x, 0.0);
    if ((b & 2) != 0) v.x = max(v.x, 0.0);
    if ((b & 4) != 0) v.y = min(v.y, 0.0);
    if ((b & 8) != 0) v.y = max(v.y, 0.0);
    if ((b & 16) != 0) v.z = min(v.z, 0.0);
    if ((b & 32) != 0) v.z = max(v.z, 0.0);
    fragColor = v;
}
