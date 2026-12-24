#version 330
#extension GL_ARB_separate_shader_objects : require

// 압력 포아송 방정식의 야코비 반복. 막힌 이웃은 자기 압력(노이만), 격자 밖은 부모 격자의 압력(디리클레).
#include <newyearcountdown:cg_fluid.glsl>

layout(std140) uniform Iter {
    vec4 W;       // x = 체비쇼프 가중치
};
uniform sampler2D Pres;
uniform sampler2D PresOld;
uniform sampler2D Div;
uniform sampler2D PresParent;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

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
        fragColor = vec4(0.0);
        return;
    }
    ivec3 c = cgCell(px, Size);
    float p = texelFetch(Pres, px, 0).r;
    int b = int(dv.g + 0.5);
    float s = at(c + ivec3(1, 0, 0), p, (b & 1) != 0) + at(c - ivec3(1, 0, 0), p, (b & 2) != 0)
            + at(c + ivec3(0, 1, 0), p, (b & 4) != 0) + at(c - ivec3(0, 1, 0), p, (b & 8) != 0)
            + at(c + ivec3(0, 0, 1), p, (b & 16) != 0) + at(c - ivec3(0, 0, 1), p, (b & 32) != 0);
    fragColor = vec4(mix(texelFetch(PresOld, px, 0).r, (s - dv.r) / 6.0, W.x), 0.0, 0.0, 0.0);
}
