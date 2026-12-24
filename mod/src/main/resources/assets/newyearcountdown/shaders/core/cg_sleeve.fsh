#version 330
#extension GL_ARB_separate_shader_objects : require

#include <newyearcountdown:cg_lit.glsl>

uniform sampler2D Skin;

layout(location = 0) in vec3 vP;
layout(location = 1) in vec3 vN;
layout(location = 2) in vec4 vC;
layout(location = 0) out vec4 fragColor;

void main() {
    if (litHidden(vP, gl_FragCoord, Q[9].zw)) discard;
    vec3 N = normalize(vN), V = normalize(-vP);
    vec3 ax = normalize(mat3(Model) * vec3(1.0, 0.0, 0.0)), ct = normalize(cross(ax, N));
    Surf f;
    f.p = vP;
    f.v = V;
    f.group = Q[8].x;
    f.ao = 1.0;
    f.t = ax;
    f.aniso = 0.0;
    if (vC.z > 0.5) {
        // 옷감: 스킨의 팔 무늬를 실로 짠 천에 옮긴다
        vec2 uv = mix(Q[1].xy, Q[1].zw, vec2(fract(vC.y), clamp(1.0 - (vC.x - Q[2].x) / 430.0, 0.02, 0.98)));
        vec3 c = pow(texture(Skin, uv).rgb, vec3(2.2));
        vec2 w = vec2(vC.x * 2.4, vC.y * 6.2831853 * 34.0 * 2.4);
        float tw = sin(w.x * 3.14159) * sin(w.y * 3.14159), thr = 0.5 + 0.5 * sin((w.x + w.y) * 3.14159);
        float lod = clamp(1.0 - length(fwidth(w)) * 0.9, 0.0, 1.0);
        float hem = exp(-pow((vC.x - Q[2].x - 15.0) / 0.7, 2.0)) * (0.5 + 0.5 * sin(w.y * 0.9));
        c *= 1.0 - lod * (0.22 * thr) - 0.25 * hem;
        c *= 0.86 + 0.28 * litNoise(vP * 40.0);
        f.base = c;
        f.n = normalize(N + (ax * cos(w.x * 3.14159) + ct * cos(w.y * 3.14159)) * 0.16 * lod);
        f.f0 = vec3(0.03);
        f.rough = 0.88;
        f.wrap = 0.25;
        f.sss = mix(vec3(1.0), c / max(max(c.r, max(c.g, c.b)), 1e-3), 0.6);
        f.ao = 0.6 + 0.4 * smoothstep(0.0, 5.0, vC.x - Q[2].x);
    } else {
        f.base = Q[2].yzw * (0.88 + 0.24 * (litNoise(vC.xyz * vec3(0.11, 14.0, 0.0)) * 0.5 + litNoise(vC.xyz * vec3(0.33, 40.0, 0.0)) * 0.3 + 0.1));
        f.n = N;
        f.f0 = vec3(0.03);
        f.rough = 0.5;
        f.wrap = 0.32;
        f.sss = vec3(1.0, 0.42, 0.27);
        f.ao = 0.3 + 0.7 * smoothstep(0.0, 12.0, Q[2].x - vC.x);     // 소매 속은 어둡다
    }
    if (dot(f.n, V) < 0.02) f.n = normalize(f.n + V * (0.02 - dot(f.n, V)));
    fragColor = vec4(litShade(f, 3), 1.0);
}
