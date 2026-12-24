#version 330
#extension GL_ARB_separate_shader_objects : require

#include <newyearcountdown:cg_lit.glsl>

uniform sampler2D BandC;     // rgb 색, a 금박
uniform sampler2D BandN;     // rg 기울기, b 높이, a 긁힘

layout(location = 0) in vec3 vP;
layout(location = 1) in vec3 vN;
layout(location = 2) in vec4 vC;
layout(location = 3) in vec3 vT;
layout(location = 0) out vec4 fragColor;

void main() {
    if (litHidden(vP, gl_FragCoord, Q[9].zw)) discard;
    vec3 N = normalize(vN), V = normalize(-vP), T = normalize(vT), B = cross(N, T);
    vec4 c = texture(BandC, vC.xy), n = texture(BandN, vC.xy);
    Surf f;
    f.p = vP;
    f.v = V;
    f.group = Q[8].x;
    f.ao = 1.0;
    f.wrap = 0.0;
    f.sss = vec3(1.0);
    f.t = T;
    f.aniso = 0.0;
    if (vC.z < 0.5) {
        // 종이 안쪽과 잘린 두께
        f.n = N;
        f.base = vec3(0.72, 0.68, 0.60) * (0.9 + 0.2 * litNoise(vec3(vC.xy * vec2(400.0, 90.0), 0.0)));
        f.f0 = vec3(0.04);
        f.rough = 0.85;
    } else {
        float fib = litNoise(vec3(vC.xy * vec2(900.0, 260.0), 1.0)) * 0.6 + litNoise(vec3(vC.xy * vec2(300.0, 1200.0), 4.0)) * 0.4;
        vec2 g = (n.rg - 0.5) * 2.4 + (fib - 0.5) * 0.10 * (1.0 - c.a);
        f.n = normalize(N - T * g.x - B * g.y);
        vec3 lin = pow(c.rgb, vec3(2.2));
        f.base = lin * (1.0 - c.a) * (0.92 + 0.16 * fib);
        f.f0 = mix(vec3(0.045), vec3(1.0, 0.71, 0.29) * 0.92, c.a);
        f.rough = mix(0.42 + 0.2 * fib, 0.24 + 0.25 * n.a + 0.08 * fib, c.a);
        f.ao = 0.75 + 0.25 * n.b;
    }
    vec3 o = litShade(f, 3);
    fragColor = vec4(o, 1.0);
}
