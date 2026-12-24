#version 330
#extension GL_ARB_separate_shader_objects : require

// 연기를 화면의 광선마다 걸어가며 쌓는다 (Beer–Lambert, 걸음 안의 산란은 해석적으로 적분: Hillaire 2015).
// 출력 0 = 산란한 빛, 1 = 색마다 투과율 + 연기의 평균 거리, 2 = 뜨거운 공기가 뒤 배경을 휘게 하는 양.
#include <newyearcountdown:cg_smoke.glsl>

uniform sampler2D SceneDepth;
uniform sampler2D Den0;
uniform sampler2D Den1;
uniform sampler2D Den2;
uniform sampler2D Light0;
uniform sampler2D Light1;
uniform sampler2D Vel2;
uniform sampler2D BlueNoise;

// 카메라가 움직여도 결이 세계에 붙어 있게 하는 자리
#define WORLD(p) ((p) + VoxFrac.xyz)

layout(location = 0) in vec2 texCoord;
layout(location = 1) flat in mat4 invProj;
layout(location = 0) out vec4 outL;
layout(location = 1) out vec4 outT;
layout(location = 2) out vec4 outW;

bool box(vec3 dir, vec3 lo, vec3 hi, out float a, out float b) {
    vec3 inv = 1.0 / mix(dir, vec3(1e-6), lessThan(abs(dir), vec3(1e-6)));
    vec3 t0 = lo * inv, t1 = hi * inv;
    vec3 mn = min(t0, t1), mx = max(t0, t1);
    a = max(max(mn.x, mn.y), max(mn.z, 0.0));
    b = min(mx.x, min(mx.y, mx.z));
    return b > a;
}

float inner(vec3 c, ivec4 sz) {
    vec3 e = min(c, vec3(sz.xyz) - c);
    return clamp(min(e.x, min(e.y, e.z)) * 0.25 - 0.4, 0.0, 1.0);    // 가장자리 네 칸에서 부모 격자로 넘어간다
}

void main() {
    ivec2 full = textureSize(SceneDepth, 0);
    ivec2 sp = min(ivec2(texCoord * vec2(full)), full - 1);
    float dz = texelFetch(SceneDepth, sp, 0).r;
    vec2 uv = (vec2(sp) + 0.5) / vec2(full);
    vec3 dir = smDir(uv, invProj);
    float tMax = dz <= 0.0 ? 1e4 : length(smRel(uv, dz, invProj));
    outL = vec4(0.0, 0.0, 0.0, tMax);
    outT = vec4(1.0, 1.0, 1.0, 0.0);
    outW = vec4(0.0);
    float a, b;
    if (Org[0].w <= 0.0 || !box(dir, Org[0].xyz, Org[0].xyz + vec3(GSize[0].xyz) * Org[0].w, a, b)) {
        return;
    }
    b = min(b, tMax);
    if (b <= a) {
        return;
    }
    float noise = fract(texelFetch(BlueNoise, ivec2(gl_FragCoord.xy) & 127, 0).r + Opt.y);
    vec3 T = vec3(1.0), sum = vec3(0.0);
    float wd = 0.0, wt = 0.0;
    vec2 bend = vec2(0.0);
    vec3 right = (InvViewRot * vec4(1.0, 0.0, 0.0, 0.0)).xyz, up = (InvViewRot * vec4(0.0, 1.0, 0.0, 0.0)).xyz;
    float t = a, prev = Org[0].w * Opt.w;
    t += prev * noise;
    int maxSteps = int(Opt.x);
    for (int i = 0; i < maxSteps && t < b; i++) {
        vec3 p = dir * t;
        vec4 d0 = cgSample(Den0, GSize[0], smCell(0, p));
        float h = Org[0].w;
        float w1 = 0.0, w2 = 0.0;
        vec3 c1 = vec3(0.0), c2 = vec3(0.0);
        if (Org[1].w > 0.0) {
            c1 = smCell(1, p);
            w1 = inner(c1, GSize[1]);
            if (w1 > 0.0) h = Org[1].w;
        }
        if (Org[2].w > 0.0) {
            c2 = smCell(2, p);
            w2 = inner(c2, GSize[2]);
            if (w2 > 0.0) h = Org[2].w;
        }
        if (d0.r + d0.g + d0.b < 2e-5 && w2 <= 0.0) {
            t += Org[0].w * 0.8;                 // 빈 곳은 크게 건너뛴다 (L0 에는 아이 격자의 평균도 들어 있다)
            continue;
        }
        float ds = max(h * Opt.w, t * 0.0035);
        vec4 d = d0;
        vec3 e = smEddies(WORLD(p) * 9.0, Opt.z * 0.7);
        d = cgSample(Den0, GSize[0], smCell(0, p) + e * 0.42);
        if (w1 > 0.0) d = mix(d, cgSample(Den1, GSize[1], c1 + (smEddies(WORLD(p) * 26.0, Opt.z * 1.6) * 0.8 + e * 0.9)), w1);
        if (w2 > 0.0) {
            // 입김의 겉은 격자 칸보다 잘게 뭉게뭉게 갈라진다 (곁연기는 막이 결을 맡으므로 그대로)
            vec3 bil = smEddies(WORLD(p) * 34.0, Opt.z * 3.0);
            vec4 d2 = cgSample(Den2, GSize[2], c2), d3 = cgSample(Den2, GSize[2], c2 + bil * 2.2 + e * 2.4);
            d2.g = d3.g;
            d = mix(d, d2, w2);
            float k = ds * w2;
            vec3 r = right / Org[2].w, u = up / Org[2].w;
            bend += k * vec2(cgSample(Vel2, GSize[2], c2 + r).w - cgSample(Vel2, GSize[2], c2 - r).w,
                    cgSample(Vel2, GSize[2], c2 + u).w - cgSample(Vel2, GSize[2], c2 - u).w);
        }
        if (d.g > 0.02) {
            // 옅은 겉부터 깎아 덩이마다 골이 지게 한다 (평균 농도는 거의 그대로)
            vec3 n = smEddies(WORLD(p) * 17.0 + e * 0.35, Opt.z * 1.8);
            float cut = clamp(0.5 + 0.24 * (n.x + 0.6 * n.y), 0.0, 1.0);
            d.g *= mix(mix(0.25, 1.45, cut), 1.0, smoothstep(6.0, 40.0, d.g) * 0.5);
        }
        vec3 s0 = SigT[0].rgb * d.r, s1 = SigT[1].rgb * d.g, s2 = SigT[2].rgb * d.b;
        vec3 sig = s0 + s1 + s2;
        float sm = max(sig.r, max(sig.g, sig.b));
        if (sm > 1e-4) {
            vec3 lit;
            vec3 l0 = cgSample(Light0, LSize[0], (p - Org[0].xyz) / (Org[0].w * float(GSize[0].x)) * float(LSize[0].x)).rgb;
            lit = l0;
            if (w1 > 0.0) {
                lit = mix(l0, cgSample(Light1, LSize[1], (p - Org[1].xyz) / (Org[1].w * float(GSize[1].x)) * float(LSize[1].x)).rgb, w1);
            }
            for (int k = 0; k < 4; k++) {
                vec3 q = Near[k].xyz - p;
                float R = Near[k].w, q2 = dot(q, q);
                lit += NearCol[k].rgb * (R * R / (R * R + q2)) * smHg(dot(q, dir) * inversesqrt(max(q2, 1e-8)), 0.45) * 0.25;
            }
            vec3 S = lit * (s0 * Alb[0].rgb + s1 * Alb[1].rgb + s2 * Alb[2].rgb);
            vec3 tr = exp(-sig * ds);
            vec3 add = S * (1.0 - tr) / max(sig, vec3(1e-6));
            sum += T * add;
            float wgt = T.g * (1.0 - tr.g);
            wd += wgt * t;
            wt += wgt;
            T *= tr;
            if (T.g < 0.01) {
                break;
            }
        }
        t += ds;
    }
    outL = vec4(sum, tMax);
    outT = vec4(T, wt > 1e-5 ? wd / wt : 0.0);
    outW = vec4(bend, 0.0, 0.0);
}
