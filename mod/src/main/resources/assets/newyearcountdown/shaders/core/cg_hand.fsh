#version 330
#extension GL_ARB_separate_shader_objects : require

// 살갗: 손톱·마디 주름·손금·털구멍을 뼈 좌표에서 그린다. Q[0] 살갗 색, Q[1] 손톱 색, Q[2].x 불씨에 비친 정도
#include <newyearcountdown:cg_lit.glsl>
#include <newyearcountdown:cg_bones.glsl>

layout(location = 0) in vec3 vP;
layout(location = 1) in vec3 vN;
layout(location = 2) in vec4 vB;
layout(location = 3) in vec3 vBN;
layout(location = 0) out vec4 fragColor;

float hgt(vec3 p, vec3 bn, out float nail, out float red, out float gloss) {
    float h = 0.0;
    nail = 0.0;
    red = 0.0;
    gloss = 0.0;
    float dors = 0.0;
    // 가장 가까운 손가락 마디
    float best = 1e9;
    int bj = 0;
    for (int f = 0; f < 5; f++) {
        int a = f == 0 ? 1 : 5 * f, e = f == 0 ? 3 : 5 * f + 3;
        for (int i = a; i <= e; i++) {
            vec3 q = p - JPos[i].xyz;
            float t = clamp(dot(q, JFwd[i].xyz), 0.0, JPos[i].w);
            float d = length(q - JFwd[i].xyz * t) - (i == a ? 6.0 : 0.0);
            if (d < best) {
                best = d;
                bj = i;
            }
        }
    }
    vec3 q = p - JPos[bj].xyz, F = JFwd[bj].xyz, U = JUp[bj].xyz, L = cross(F, U);
    float t = dot(q, F), l = dot(q, L), len = JPos[bj].w;
    dors = dot(bn, U);
    bool thumb = bj <= 3;
    bool distal = thumb ? bj == 3 : (bj % 5) == 3;
    bool meta = thumb ? bj == 1 : (bj % 5) == 0;
    // 마디 주름: 관절 위아래로 가로지르는 골 몇 줄. 손등 쪽은 넓게, 바닥 쪽은 또렷한 한두 줄
    if (!meta) {
        float wob = litNoise(p * 0.35) * 1.6;
        float jt = t + wob - 0.8;
        float ds = smoothstep(-0.1, 0.5, dors), ps = smoothstep(0.1, -0.4, dors);
        float env = exp(-jt * jt / 17.0);
        h -= ds * env * (0.10 * pow(abs(sin(jt * 1.55 + litNoise(p * vec3(0.8)) * 1.5)), 0.6) - 0.05);
        h -= ps * (0.16 * exp(-jt * jt / 0.16) + 0.08 * exp(-(jt - 1.7) * (jt - 1.7) / 0.10));
        if (!distal) {
            float jn = t - len + wob - 0.8;
            h -= ds * exp(-jn * jn / 17.0) * (0.10 * pow(abs(sin(jn * 1.55 + 0.7)), 0.6) - 0.05);
            h -= ps * 0.13 * exp(-jn * jn / 0.16);
        }
        red += 0.35 * env * ds;
    } else {
        // 손바닥의 큰 손금
        float ps = smoothstep(0.1, -0.5, dors);
        float a = p.y - 2.0 + 0.10 * p.z + 6.0 * sin(p.z * 0.045), b = p.y + 9.0 - 0.012 * (p.z - 20.0) * (p.z - 20.0);
        h -= ps * (0.18 * exp(-a * a / 0.35) + 0.16 * exp(-b * b / 0.30));
    }
    // 손톱
    if (distal) {
        float W = thumb ? 6.6 : (bj == 23 ? 4.3 : 5.2), T0 = len * (thumb ? 0.06 : 0.10) + 1.0, T1 = len + (thumb ? 3.2 : 4.4);
        vec2 n2 = vec2(l / W, (t - mix(T0, T1, 0.5)) / (0.5 * (T1 - T0)));
        float sd = pow(pow(abs(n2.x), 3.2) + pow(abs(n2.y), 3.0), 0.31) - 1.0;      // 0 이 손톱 둘레
        float on = smoothstep(0.15, 0.45, dors);
        nail = smoothstep(0.035, -0.035, sd) * on;
        float groove = exp(-sd * sd / 0.004) * on * smoothstep(1.02, 0.75, n2.y);
        h -= 0.22 * groove;
        h += nail * (0.10 + 0.004 * sin(l * 9.0));
        // 반달과 흰 끝
        gloss = nail;
        red = mix(red, smoothstep(-0.78, -0.62, n2.y + 0.16 * n2.x * n2.x) - 2.0 * smoothstep(0.80, 0.88, n2.y + 0.12 * n2.x * n2.x), nail);
        // 손끝 지문
        float ps = smoothstep(0.0, -0.5, dors);
        float rr = length(vec2(l, (t - len * 0.75) * 0.8));
        h -= ps * 0.018 * sin(rr * 13.0 + 2.0 * sin(l * 0.8)) * (1.0 - nail);
        red += ps * 0.35;
    }
    red += 0.25 * smoothstep(0.0, -0.8, dors);
    float k = 1.0 - nail;
    // 살결과 털구멍
    h += k * (0.028 * litNoise(p * 2.3) + 0.030 * litNoise(p * 5.1) + 0.05 * litNoise(p * 0.9) * smoothstep(0.0, 0.6, dors));
    return h;
}

void main() {
    if (litHidden(vP, gl_FragCoord, Q[9].zw)) discard;
    vec3 N = normalize(vN), V = normalize(-vP), bn = normalize(vBN);
    float nail, red, gloss, a, b, c;
    float h = hgt(vB.xyz, bn, nail, red, gloss);
    // 화면에서 이웃 화소와의 차이로 살결의 기울기를 얻는다
    vec3 dp1 = dFdx(vP), dp2 = dFdy(vP);
    float mm = 1.0 / length(Model[0].xyz * 0.001);
    float h1 = dFdx(h) * 0.001 / mm * 1.0, h2 = dFdy(h) * 0.001 / mm * 1.0;
    vec3 r1 = cross(dp2, N), r2 = cross(N, dp1);
    float det = dot(dp1, r1);
    vec3 g = (r1 * h1 + r2 * h2) * sign(det);
    vec3 n = normalize(abs(det) * N - g * 1.0);
    if (dot(n, V) < 0.02) n = normalize(n + V * (0.02 - dot(n, V)));

    vec3 skin = Q[0].rgb;
    float mot = litNoise(vB.xyz * 0.11) * 0.5 + litNoise(vB.xyz * 0.33) * 0.3 + litNoise(vB.xyz * 1.1) * 0.2;
    skin *= 0.88 + 0.24 * mot;
    float dors = bn.x;
    // 손등에 비치는 핏줄
    float vein = exp(-pow((litNoise(vB.xyz * vec3(0.05, 0.035, 0.085) + 3.0) - 0.5) / 0.035, 2.0)) * smoothstep(0.2, 0.8, dors) * smoothstep(-40.0, -10.0, vB.y);
    skin *= mix(vec3(1.0), vec3(0.86, 0.95, 1.0), vein * 0.5);
    skin *= mix(vec3(1.0), vec3(1.10, 0.86, 0.80), clamp(red, 0.0, 1.0) * (1.0 - nail) * 0.8);
    vec3 nc = Q[1].rgb * mix(vec3(1.10, 1.06, 1.02), vec3(1.0, 0.86, 0.82), clamp(red, 0.0, 1.0));
    nc = mix(nc, vec3(0.80, 0.76, 0.68), clamp(-red, 0.0, 1.0));
    Surf f;
    f.p = vP;
    f.n = n;
    f.v = V;
    f.base = mix(skin, nc, nail);
    f.f0 = vec3(mix(0.030, 0.045, nail));
    f.rough = mix(0.46 + 0.16 * litNoise(vB.xyz * 1.7), 0.20, nail);
    f.ao = mix(0.35, 1.0, vB.w) * (1.0 - 0.0 * h);
    f.wrap = mix(0.32, 0.15, nail);
    f.sss = vec3(1.0, 0.50, 0.36);
    f.t = vec3(0.0);
    f.aniso = 0.0;
    f.group = Q[8].x;
    vec3 col = litShade(f, 3);
    fragColor = vec4(col, 1.0);
}
