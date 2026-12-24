#version 330
#extension GL_ARB_separate_shader_objects : require

// 소품의 재질 (tools/cigar/props.py 의 번호). GLASS 면 비치는 것만, 아니면 비치지 않는 것만 그린다.
#include <newyearcountdown:cg_lit.glsl>

uniform sampler2D Scene;

layout(location = 0) in vec3 vP;
layout(location = 1) in vec3 vN;
layout(location = 2) in vec4 vC;
layout(location = 3) in vec4 vD;
layout(location = 4) in vec3 vO;
layout(location = 0) out vec4 fragColor;

float fbm(vec3 p) {
    return litNoise(p) * 0.5 + litNoise(p * 2.03 + 1.7) * 0.25 + litNoise(p * 4.1 + 3.1) * 0.125 + litNoise(p * 8.3) * 0.0625;
}

vec3 screen(vec3 p) {
    vec4 cl = PrevClip * vec4(p + CamDelta.xyz, 1.0);
    vec2 uv = clamp(cl.xy / max(cl.w, 1e-4) * 0.5 + 0.5, vec2(0.002), vec2(0.998));
    return pow(textureLod(Scene, uv, 0.0).rgb, vec3(2.2));
}

void main() {
    if (litHidden(vP, gl_FragCoord, Q[9].zw)) discard;
    int m = int(vD.y + 0.5);
    bool glass = m == 5 || m == 13;
#ifdef GLASS
    if (!glass) discard;
#else
    if (glass) discard;
#endif
    vec3 N = normalize(vN), V = normalize(-vP);
    if (dot(N, V) < 0.0) N = -N;
    vec2 uv = vC.xy;
    vec3 dp1 = dFdx(vP), dp2 = dFdy(vP);
    vec2 du1 = dFdx(uv), du2 = dFdy(uv);
    vec3 T = dp1 * du2.y - dp2 * du1.y;
    T = dot(T, T) > 1e-20 ? normalize(T - N * dot(N, T)) : normalize(cross(N, vec3(0.0, 1.0, 0.01)));
    vec3 B = cross(N, T);
    Surf f;
    f.p = vP;
    f.v = V;
    f.ao = vD.x;
    f.group = Q[8].x;
    f.wrap = 0.0;
    f.sss = vec3(1.0);
    f.t = T;
    f.aniso = 0.0;
    float edge = vD.z, var = vD.w;
    vec3 emit = vec3(0.0);
    vec2 g = vec2(0.0);
#ifdef GLASS
    // 유리: 앞면에서 꺾여 들어간 빛이 뒤 배경을 비춘다. 무거운 납유리는 색이 살짝 갈라진다
    float thick = m == 5 ? 0.045 : 0.004;
    float nv = max(dot(N, V), 0.0);
    vec3 col;
    for (int i = 0; i < 3; i++) {
        vec3 r = refract(-V, N, 1.0 / (1.50 + (m == 5 ? 0.025 * float(i) : 0.0)));
        col[i] = screen(vP + r * thick * (1.0 + 2.0 * (1.0 - nv)))[i];
    }
    col *= m == 5 ? vec3(0.93, 0.96, 0.965) : vec3(0.95, 0.98, 0.97);
    f.n = N;
    f.base = vec3(0.004);
    f.f0 = vec3(m == 5 ? 0.055 : 0.04);
    f.rough = 0.045 + 0.06 * edge;
    vec3 s = litShade(f, 2);
    // 안쪽 면에서 되비치는 반짝임 (깎인 면마다 다른 쪽을 본다)
    if (m == 5) {
        // 깎인 면 사이에서 여러 번 되튄 빛: 면마다 다른 곳의 등불과 방을 비춰 조각조각 반짝인다
        vec3 cellP = vO * 0.11 + N * 1.3, id = floor(cellP);
        for (int i = 0; i < 4; i++) {
            float k = float(i) * 7.3;
            vec3 h3 = vec3(litNoise(id + k), litNoise(id + k + 19.1), litNoise(id + k + 41.7)) * 2.0 - 1.0;
            Surf b = f;
            vec3 bn = normalize(h3 * 1.1 + N * 0.55 + V * 0.55);
            b.n = dot(bn, V) < 0.05 ? normalize(bn + V * (0.1 - dot(bn, V))) : bn;
            b.f0 = vec3(0.34, 0.37, 0.39) + 0.10 * vec3(sin(k + vO.x * 0.2), sin(k + 2.1 + vO.z * 0.2), sin(k + 4.2 + vO.y * 0.3));
            b.rough = 0.10;
            b.ao = 1.0;
            s += litShade(b, 0) * 0.17;
        }
        s += (AmbBlock.rgb + AmbSky.rgb) * (0.05 + 0.30 * edge);
        // 두꺼운 납유리 속: 뒤쪽 깎인 면에서 온통 되비쳐, 밝은 조각과 어두운 조각이 맞물린다
        vec3 rd = refract(-V, N, 0.645), q = vO * 0.075 + rd * 2.6, ci = floor(q), best = vec3(0.0);
        float d1 = 9.0;
        for (int i = 0; i < 27; i++) {
            vec3 o = vec3(i % 3, (i / 3) % 3, i / 9) - 1.0, c = ci + o;
            vec3 h = fract(sin(vec3(dot(c, vec3(127.1, 311.7, 74.7)), dot(c, vec3(269.5, 183.3, 246.1)), dot(c, vec3(113.5, 271.9, 124.6)))) * 43758.5);
            vec3 e = o + h - fract(q);
            float d = dot(e, e);
            if (d < d1) {
                d1 = d;
                best = h;
            }
        }
        vec3 back = reflect(rd, normalize(best * 2.0 - 1.0 + vec3(0.0, 0.35, 0.0)));
        float up = smoothstep(-0.1, 0.95, back.y), wall = 1.0 - abs(N.y);
        vec3 amb = AmbBlock.rgb + AmbSky.rgb, L = LPos[0].xyz - vP;
        amb += LCol[0].rgb * (0.30 / (0.6 + dot(L, L)));
        float R = length(vO.xz), side = smoothstep(0.45, 0.20, abs(N.y));
        float bowl = step(vO.y, 43.5) * step(R, 60.0) * step(0.0, N.y), slope = bowl * smoothstep(0.985, 0.80, N.y);
        // 옆면: 깎인 조각마다 방의 밝은 곳과 어두운 곳을 따로 비춘다
        vec3 cut = amb * (0.06 + 2.2 * up * up);
        // 그릇의 비탈: 등불을 마주 보는 쪽에 초승달 같은 빛이 모이고, 반대쪽은 가라앉는다
        vec2 nx = N.xz / max(length(N.xz), 1e-3), lx = L.xz / max(length(L.xz), 1e-3);
        float c = dot(nx, lx), moon = 0.10 + 1.5 * pow(max(c, 0.0), 3.0) + 0.7 * pow(max(-c, 0.0), 8.0);
        moon *= 0.8 + 0.4 * up;
        // 바닥 밑에 새긴 열여섯 갈래 별이 두꺼운 유리를 지나 어긋나 보인다
        vec2 sp = vO.xz - (V.xz / max(V.y, 0.35)) * 9.0;
        float an = atan(sp.y, sp.x) * 2.5465, ray = abs(fract(an) * 2.0 - 1.0), sr = length(sp);
        float star = mix(0.55, 1.65, smoothstep(0.30, 0.70, ray)) * smoothstep(74.0, 60.0, sr) + smoothstep(74.0, 80.0, sr);
        float line = exp(-pow((ray - 0.5) * sr * 0.055, 2.0) * 60.0) * smoothstep(70.0, 40.0, sr);
        col *= mix(mix(0.80, star, 0.55), 0.7, slope);
        col = mix(col, cut * vec3(0.90, 0.95, 0.97), 0.52 * side);
        col = mix(col, amb * moon * vec3(0.92, 0.97, 1.0), 0.55 * slope);
        s += amb * 0.35 * line * (1.0 - side) * (1.0 - slope);
        // 테두리: 모서리마다 빛을 모은 가는 선
        s += amb * 0.55 * exp(-pow((R - 58.0) / 1.1, 2.0)) * step(40.0, vO.y) * (0.5 + 0.8 * max(c, 0.0));
    }
    if (m == 5) col *= 0.30 + 0.70 * vD.x;
    float fr = f.f0.x + (1.0 - f.f0.x) * pow(1.0 - nv, 5.0);
    fragColor = vec4(col * (1.0 - fr) + s, 1.0);
#else
    float br = 0.0;
    vec3 base = vec3(0.5), f0 = vec3(0.04);
    float ro = 0.5;
    float smudge = fbm(vO * 0.12 + 4.0), scr = pow(litNoise(vec3(uv.x * 3.0 + uv.y * 2.0, uv.y * 210.0, var * 9.0)), 6.0);
    if (m == 0) {
        br = litNoise(vec3(uv.x * 2.5, uv.y * 260.0, 1.0)) * 0.6 + litNoise(vec3(uv.x * 9.0, uv.y * 700.0, 3.0)) * 0.4;
        f0 = vec3(0.56, 0.54, 0.52) * (0.86 + 0.22 * br) * mix(1.0, 1.25, edge);
        base = vec3(0.0);
        ro = 0.30 + 0.16 * br + 0.10 * smudge - 0.12 * edge;
        f.aniso = 0.72;
        g.y = (br - 0.5) * 0.05;
    } else if (m == 1) {
        f0 = vec3(0.60, 0.59, 0.58);
        base = vec3(0.0);
        ro = 0.09 + 0.16 * smudge * smudge + 0.12 * scr;
    } else if (m == 2) {
        float t = fbm(vO * 0.09);
        f0 = mix(vec3(0.95, 0.66, 0.30), vec3(0.52, 0.34, 0.17), smoothstep(0.45, 0.70, t) * (1.0 - edge) * 0.8) * (0.65 + 0.35 * vD.x);
        base = vec3(0.0);
        ro = 0.20 + 0.26 * t + 0.1 * scr - 0.06 * edge;
    } else if (m == 3) {
        // 가죽: 잔 알갱이 무늬, 모서리는 닳아 밝다
        vec2 q = uv * 5.5;
        vec2 ip = floor(q), fp = fract(q);
        float d1 = 9.0, d2 = 9.0;
        for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
            vec2 o = vec2(x, y);
            vec2 c = o + 0.5 + 0.42 * sin(6.28 * fract(sin(vec2(dot(ip + o, vec2(127.1, 311.7)), dot(ip + o, vec2(269.5, 183.3)))) * 43758.5)) - fp;
            float d = dot(c, c);
            if (d < d1) { d2 = d1; d1 = d; } else if (d < d2) d2 = d;
        }
        float cell = smoothstep(0.0, 0.35, sqrt(d2) - sqrt(d1));
        base = vec3(0.090, 0.038, 0.018) * (0.72 + 0.5 * fbm(vO * 0.05)) * (0.7 + 0.3 * cell) * mix(1.0, 1.9, edge * 0.8);
        ro = 0.40 + 0.22 * (1.0 - cell) + 0.15 * smudge;
        g = vec2(dFdx(cell), dFdy(cell)) * 0.0;
        f.n = N;
        float hc = cell * 0.00012;
        vec3 r1 = cross(dp2, N), r2 = cross(N, dp1);
        float det = dot(dp1, r1);
        N = normalize(abs(det) * N - (r1 * dFdx(hc) + r2 * dFdy(hc)) * sign(det) * 1.0);
    } else if (m == 4 || m == 12) {
        // 나뭇결: 늘어난 잡음으로 나이테와 물관을 만든다
        vec3 q = vec3(uv.x * 0.35, uv.y * 2.4, var * 3.0);
        float w = fbm(q + vec3(0.0, fbm(q * 0.6) * 1.8, 0.0)), rings = 0.5 + 0.5 * sin(w * 42.0), pore = pow(litNoise(vec3(uv.x * 3.0, uv.y * 95.0, 2.0)), 5.0);
        if (m == 4) {
            base = mix(vec3(0.060, 0.019, 0.008), vec3(0.150, 0.055, 0.020), rings * 0.6 + 0.4 * w) * (1.0 - 0.6 * pore);
            ro = 0.13 + 0.10 * smudge;
            f0 = vec3(0.05);
        } else {
            base = mix(vec3(0.42, 0.20, 0.10), vec3(0.58, 0.32, 0.17), rings * 0.5 + 0.5 * w) * (1.0 - 0.35 * pore);
            ro = 0.78;
        }
    } else if (m == 6) {
        float cr = fbm(vO * 0.35);
        base = mix(vec3(0.028, 0.050, 0.062), vec3(0.10, 0.15, 0.16), smoothstep(0.35, 0.75, cr)) * (0.8 + 0.5 * edge);
        base = mix(base, vec3(0.20, 0.13, 0.08), edge * 0.55);
        ro = 0.10 + 0.08 * cr;
        f0 = vec3(0.055);
    } else if (m == 7) {
        base = vec3(0.022);
        ro = 0.55 + 0.1 * smudge;
    } else if (m == 8) {
        br = litNoise(vec3(uv.x * 160.0, uv.y * 4.0, 1.0));
        f0 = vec3(0.62, 0.62, 0.63);
        base = vec3(0.0);
        ro = 0.14 + 0.10 * br + 0.08 * smudge;
        f.aniso = -0.5;
    } else if (m == 9) {
        base = vec3(0.075, 0.006, 0.012) * (0.7 + 0.5 * litNoise(vO * 1.7));
        base += vec3(0.10, 0.012, 0.02) * pow(1.0 - max(dot(N, V), 0.0), 2.5);
        ro = 0.95;
        f.wrap = 0.3;
    } else if (m == 10 && Q[2].x < 0.5) {
        // 상자 안 라벨의 종이와 금박 (무늬는 모양으로 새겨져 있다)
        base = mix(vec3(0.72, 0.62, 0.44), vec3(0.62, 0.50, 0.32), fbm(vO * 0.06)) * (0.90 + 0.14 * litNoise(vec3(uv * 90.0, 1.0)));
        ro = 0.62;
    } else if (m == 10) {
        // 인쇄된 종이/눈금판: 가운데에서 도는 눈금
        vec2 c = uv - 0.5;
        float r = length(c) * 2.0, a = atan(c.x, c.y);
        base = vec3(0.80, 0.75, 0.62) * (0.92 + 0.12 * litNoise(vec3(uv * 60.0, 1.0)));
        float deg = a / 6.2831853 * 100.0, tick = abs(fract(deg * 0.5 + 0.5) - 0.5) * 2.0, big = abs(fract(deg * 0.1 + 0.5) - 0.5) * 10.0;
        float in_ = step(abs(a), 2.45);
        float ink = in_ * (smoothstep(0.35, 0.15, tick) * step(0.80, r) * step(r, 0.88) + smoothstep(0.30, 0.18, big) * step(0.72, r) * step(r, 0.88));
        ink += smoothstep(0.012, 0.004, abs(r - 0.90)) + smoothstep(0.02, 0.005, abs(r - 0.42));
        base = mix(base, vec3(0.03, 0.02, 0.02), clamp(ink, 0.0, 1.0));
        float ok = in_ * step(0.60, r) * step(r, 0.66) * step(abs(a - 0.95), 0.42);
        base = mix(base, vec3(0.10, 0.28, 0.12), ok);
        ro = 0.6;
    } else if (m == 11) {
        base = mix(vec3(0.03), vec3(0.45, 0.40, 0.32), smoothstep(0.0, 1.0, var));
        ro = 0.95;
    } else if (m == 14) {
        base = vec3(0.42, 0.012, 0.012);
        ro = 0.25;
    } else {
        base = vec3(0.50, 0.40, 0.26) * (0.7 + 0.5 * litNoise(vec3(uv * 40.0, 0.0)));
        ro = 0.8;
    }
    // 그을음·재: Q[1] = 재떨이 바닥에 쌓인 재의 색과 양
    f.n = normalize(N - T * g.x - B * g.y);
    if (dot(f.n, V) < 0.02) f.n = normalize(f.n + V * (0.02 - dot(f.n, V)));
    f.base = base;
    f.f0 = f0;
    f.rough = clamp(ro, 0.05, 1.0);
    // 달궈진 쇠 (토치 노즐): Q[0].x = 온도, Q[0].yzw = 자리(mm)
    if (Q[0].x > 0.0) emit = litHeat(Q[0].x - 26.0 * length(vO - Q[0].yzw)) * 0.8;
    fragColor = vec4(litShade(f, 3) + emit, 1.0);
#endif
}
