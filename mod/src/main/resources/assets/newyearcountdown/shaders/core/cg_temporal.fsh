#version 330
#extension GL_ARB_separate_shader_objects : require

// 시간 누적: 지난 결과를 연기의 평균 거리로 옮겨 와 섞는다. 이웃 아홉 칸의 범위를 벗어난 값은 잘라 잔상을 막는다.
#include <newyearcountdown:cg_smoke.glsl>

uniform sampler2D CurL;
uniform sampler2D CurT;
uniform sampler2D HistL;
uniform sampler2D HistT;

layout(location = 0) in vec2 texCoord;
layout(location = 1) flat in mat4 invProj;
layout(location = 0) out vec4 outL;
layout(location = 1) out vec4 outT;

void main() {
    ivec2 px = ivec2(gl_FragCoord.xy), sz = textureSize(CurL, 0);
    vec4 l = texelFetch(CurL, px, 0), t = texelFetch(CurT, px, 0);
    outL = l;
    outT = t;
    if (CamDelta.w <= 0.0) {
        return;
    }
    vec4 lo = l, hi = l, tlo = t, thi = t, ml = vec4(0.0), mt = vec4(0.0);
    float dist = t.a, dw = t.a > 0.0 ? 1.0 : 0.0;
    for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
        ivec2 q = clamp(px + ivec2(x, y), ivec2(0), sz - 1);
        vec4 a = texelFetch(CurL, q, 0), b = texelFetch(CurT, q, 0);
        lo = min(lo, a);
        hi = max(hi, a);
        tlo = min(tlo, b);
        thi = max(thi, b);
        ml += a / 9.0;
        mt += b / 9.0;
        if (dw == 0.0 && b.a > 0.0) {
            dist = b.a;
        }
    }
    if (dist <= 0.0) {
        return;
    }
    vec3 rel = smDir(texCoord, invProj) * dist + CamDelta.xyz;
    vec4 c = PrevClip * vec4(rel, 1.0);
    vec2 uv = c.xy / c.w * 0.5 + 0.5;
    if (c.w <= 0.0 || any(lessThan(uv, vec2(0.0))) || any(greaterThan(uv, vec2(1.0)))) {
        return;
    }
    vec4 hl = textureLod(HistL, uv, 0.0), ht = textureLod(HistT, uv, 0.0);
    if (abs(hl.a - l.a) > 0.15 * l.a + 0.05) {
        return;    // 뒤 배경이 바뀐 자리
    }
    hl.rgb = clamp(hl.rgb, mix(ml.rgb, lo.rgb, 1.15), mix(ml.rgb, hi.rgb, 1.15));
    ht.rgb = clamp(ht.rgb, mix(mt.rgb, tlo.rgb, 1.15), mix(mt.rgb, thi.rgb, 1.15));
    float moved = length((uv - texCoord) * vec2(sz));
    float k = CamDelta.w * (1.0 - clamp(moved * 0.02, 0.0, 0.35));
    outL = vec4(mix(l.rgb, hl.rgb, k), l.a);
    outT = vec4(mix(t.rgb, ht.rgb, k), t.a > 0.0 && ht.a > 0.0 ? mix(t.a, ht.a, k) : max(t.a, ht.a));
}
