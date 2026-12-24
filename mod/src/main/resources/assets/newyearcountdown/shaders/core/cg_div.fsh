#version 330
#extension GL_ARB_separate_shader_objects : require

// 발산(r)과 이웃 여섯 칸이 막혔는지(g 의 비트), 자신이 막혔으면 b = 1
#include <newyearcountdown:cg_fluid.glsl>

uniform sampler2D Vel;
uniform sampler2D Solid;
uniform sampler2D VelParent;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

float solidAt(ivec3 c) {
    if (any(lessThan(c, ivec3(0))) || any(greaterThanEqual(c, Size.xyz))) {
        return 0.0;
    }
    return step(0.5, cgWall(Solid, vec3(c) + 0.5).r);
}

// 이웃 칸의 속도 성분. 막힌 이웃은 거울처럼 뒤집어 벽면을 지나는 흐름을 0 으로 만든다: 압력 기울기(막힌 이웃 = 자기 압력)와
// 정확히 짝이 맞아야 투영이 에너지를 보태지 않는다. 격자 밖은 부모 격자의 (투영하기 전) 속도다.
float side(ivec3 c, int a, float self, float solid) {
    if (solid > 0.5) return -self;
    if (any(lessThan(c, ivec3(0))) || any(greaterThanEqual(c, Size.xyz))) {
        return Cell.w > 0.5 ? cgSample(VelParent, PSize, (vec3(c) + 0.5) * ToParent.w + ToParent.xyz)[a] : 0.0;
    }
    return cgFetch(Vel, Size, c)[a];
}

void main() {
    ivec3 c = cgCell(ivec2(gl_FragCoord.xy), Size);
    if (c.z >= Size.z || solidAt(c) > 0.5) {
        fragColor = vec4(0.0, 0.0, 1.0, 0.0);
        return;
    }
    vec3 self = cgFetch(Vel, Size, c).xyz;
    float bits = 0.0, div = 0.0, bit = 1.0;
    for (int a = 0; a < 3; a++) {
        ivec3 e = ivec3(a == 0 ? 1 : 0, a == 1 ? 1 : 0, a == 2 ? 1 : 0);
        float hi = solidAt(c + e), lo = solidAt(c - e);
        div += side(c + e, a, self[a], hi) - side(c - e, a, self[a], lo);
        bits += bit * hi + 2.0 * bit * lo;
        bit *= 4.0;
    }
    fragColor = vec4(div * 0.5 * Cell.x, bits, 0.0, 0.0);
}
