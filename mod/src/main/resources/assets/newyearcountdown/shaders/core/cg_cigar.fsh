#version 330
#extension GL_ARB_separate_shader_objects : require

#include <newyearcountdown:cg_lit.glsl>
#include <newyearcountdown:cg_cigar.glsl>

layout(location = 0) in vec3 vP;
layout(location = 1) in vec3 vN;
layout(location = 2) in vec4 vC;
layout(location = 3) in vec4 vK;
layout(location = 0) out vec4 fragColor;

void main() {
    if (litHidden(vP, gl_FragCoord, Q[9].zw)) discard;
    float s = vC.x, th = atan(vC.z, vC.y), rr = vC.w;
    if (th < 0.0) th += 6.2831853;
    float R = max(vK.y, 1.0);
    vec3 N = normalize(vN), V = normalize(-vP);
    if (dot(N, V) < 0.0) N = reflect(N, V) * 1.0;
    vec3 ax = normalize(mat3(Model) * vec3(1.0, 0.0, 0.0));
    vec3 ct = normalize(cross(ax, N) + 1e-5);          // 둘레 방향
    vec3 sd = normalize(cross(N, ct));                  // 축 방향
    float face = vK.x;
    vec4 bs = cgBurn(s, th, 0.0), bc = cgBurn(s, th, 1.0);
    float lit = Q[3].z;

    Surf f;
    f.p = vP;
    f.v = V;
    f.group = Q[8].x;
    f.t = sd;
    f.aniso = 0.0;
    vec3 emit = vec3(0.0);

    // ---- 잎
    vec2 dir;
    vec4 w = cgWrap(s, th, R, dir);
    vec2 uv = vec2(w.x / 160.0, w.y / 40.0);
    vec4 lc = texture(LeafC, uv), ln = texture(LeafN, uv);
    vec2 slope = (ln.rg - 0.5) / 0.9;
    vec3 leaf = Q[4].rgb * lc.rgb * 2.0;
    // 이음새: 위에 겹친 잎의 가장자리가 한 겹 솟는다
    float e = w.z, seam = exp(-e * e / 0.010), lip = exp(-(e - 0.55) * (e - 0.55) / 0.16);
    slope.y += -seam * 0.55 + exp(-(w.w - e) * (w.w - e) / 0.02) * 0.10;
    leaf *= 1.0 - 0.45 * seam + 0.05 * lip;
    // 머리에는 뚜껑 잎이 한 장 덧대어 있다
    float cap = s - 9.5 - 0.5 * sin(th * 2.0 + Q[2].x * 9.0);
    if (Q[1].y < 0.5) leaf *= 1.0 - 0.30 * exp(-cap * cap / 0.012);
    vec2 g = dir * slope.x + vec2(dir.y, -dir.x) * slope.y;          // (축, 둘레) 기울기
    float ro = mix(ln.b, 0.30, Q[4].w * 0.55), wet = Q[7].x > 0.0 ? smoothstep(Q[7].x, Q[7].x - 4.0, s - Q[0].z) : 0.0;
    leaf *= 1.0 - 0.38 * wet;
    ro = mix(ro, 0.20, wet * 0.7);
    vec3 base = leaf;
    float hc = lc.a, ao = 0.72 + 0.28 * smoothstep(0.15, 0.6, hc);

    // ---- 숯: 타기 직전의 잎은 검게 오그라들고 기름이 밴다
    float ch = bs.b;
    float toast = smoothstep(0.02, 0.5, ch);
    base = mix(base, base * vec3(0.42, 0.33, 0.28), toast);
    base = mix(base, vec3(0.012, 0.010, 0.009), smoothstep(0.35, 0.95, ch));
    ro = mix(ro, 0.5, toast * 0.6);
    ro = mix(ro, 0.82, smoothstep(0.6, 1.0, ch));

    // ---- 재
    vec2 au = vec2(s / 40.0 + Q[2].x, th / 6.2831853);
    vec4 at = texture(AshTex, au), a1 = texture(AshTex, au + vec2(0.0024, 0.0)), a2 = texture(AshTex, au + vec2(0.0, 0.0016)), fine = texture(AshTex, au * vec2(3.0, 3.0) + 0.37);
    float ash = smoothstep(0.35, 0.75, bs.g + (at.g - 0.5) * 0.35) * lit;
    float old = smoothstep(0.5, 9.0, s - Q[3].x);           // 앞선에서 멀수록 식어 하얗다
    float crack = clamp(at.b * (0.75 + Q[7].w * 1.2) + Q[7].w * smoothstep(0.55, 0.9, at.b) * 0.6, 0.0, 1.0);
    vec3 ac = Q[5].rgb * (0.30 + 0.95 * at.r) * (0.82 + 0.36 * fine.r);
    ac = mix(ac * vec3(0.42, 0.40, 0.39), ac, 0.25 + 0.75 * old);
    ac = mix(ac, vec3(0.03, 0.028, 0.027), crack * 0.75);
    vec2 ag = vec2(a1.g - at.g, a2.g - at.g) * vec2(1.9 / (0.0024 * 40.0), 1.9 / (0.0016 * 60.0)) * 0.55 + (fine.gb - 0.5) * 0.25;
    base = mix(base, ac, ash);
    ro = mix(ro, 0.97, ash);
    g = mix(g * (1.0 + toast * 1.5), ag, ash);
    ao *= mix(1.0, 0.62 + 0.5 * at.g, ash);

    // ---- 불씨: 겉의 온도 + 재 틈으로 새어 나오는 속의 온도
    float hot = bs.r * 1000.0 + (at.g - 0.5) * 190.0;
    emit += litHeat(hot) * (1.0 - 0.72 * ash) * (0.65 + 0.7 * at.r);
    emit += litHeat(bc.r * 1000.0 + (fine.r - 0.5) * 160.0) * crack * ash * 0.9;

    if (face < 0.5) {
        // 머리 단면: 잘린 속잎
        vec2 q = vec2(vC.y, vC.z) * rr * 0.5 / 1.1 + 0.5;
        vec4 ft = texture(FootTex, q + 0.0);
        float dx = texture(FootTex, q + vec2(0.0015, 0.0)).a - ft.a, dy = texture(FootTex, q + vec2(0.0, 0.0015)).a - ft.a;
        if (Q[6].w > 0.0) {
            base = ac * 0.7;
            ro = 0.98;
            emit = litHeat(bc.r * 1000.0 - 60.0 + (fine.r - 0.5) * 300.0) * (0.4 + crack);
        } else if (Q[0].z > 0.01) {
            base = ft.rgb * Q[4].rgb * 4.4 * (1.0 - 0.45 * wet);
            ro = mix(0.8, 0.4, wet);
            emit = vec3(0.0);
            ao = 0.35 + 0.75 * ft.a;
        }
        if (Q[0].z > 0.01 || Q[6].w > 0.0) {
            vec3 u = normalize(cross(ax, vec3(0.31, 0.9, 0.2))), v2 = cross(ax, u);
            N = normalize(N - (u * dx + v2 * dy) * 3.0);
            g = vec2(0.0);
        }
    } else if (face > 1.5) {
        // 발 단면: 붙이기 전의 잎 단면 → 재로 덮인 불덩이
        vec2 q = vec2(vC.y, vC.z) * rr * 0.5 / 1.1 + 0.5;
        vec4 ft = texture(FootTex, q);
        float dx = texture(FootTex, q + vec2(0.0015, 0.0)).a - ft.a, dy = texture(FootTex, q + vec2(0.0, 0.0015)).a - ft.a;
        vec4 tip = cgBurn(Q[0].w - 0.6, th, step(rr, 0.72));
        float bare = 1.0 - smoothstep(0.8, 6.0, Q[3].y - Q[3].x);
        float n1 = litNoise(vec3(q * 34.0, Q[2].x * 50.0)), n2 = litNoise(vec3(q * 90.0, 3.0));
        float cover = clamp(0.36 + 1.9 * (n1 - 0.47) + 0.9 * (n2 - 0.5) + (1.0 - bare) * 0.75, 0.0, 1.0);
        float burnt = max(tip.g, tip.b) * lit;
        vec3 raw = ft.rgb * Q[4].rgb * 4.0;
        vec3 coal = vec3(0.016, 0.013, 0.012), aa = Q[5].rgb * (0.35 + 0.75 * n2) * (0.5 + 0.7 * ft.a);
        base = mix(mix(raw, coal, smoothstep(0.05, 0.6, max(tip.b, tip.g) * lit)), aa, cover * tip.g * lit);
        ro = 0.9;
        ao = 0.35 + 0.7 * ft.a;
        float T = tip.r * 1000.0 + (ft.a - 0.55) * 230.0 + (n1 - 0.5) * 260.0;
        emit = litHeat(T - 90.0 * n2) * (1.0 - 0.93 * cover) * (0.35 + 0.9 * ft.a);
        vec3 u = normalize(cross(ax, vec3(0.31, 0.9, 0.2))), v2 = cross(ax, u);
        N = normalize(N - (u * dx + v2 * dy) * 5.0);
        g = vec2(0.0);
    }
    float bump = 1.0;
    N = normalize(N - (sd * g.x + ct * g.y) * bump);
    if (dot(N, V) < 0.02) N = normalize(N + V * (0.02 - dot(N, V)));
    f.n = N;
    f.base = base;
    f.f0 = vec3(0.042) * (1.0 - 0.6 * ash);
    f.rough = clamp(ro, 0.12, 1.0);
    f.ao = ao;
    f.wrap = 0.12 + 0.10 * ash;
    f.sss = vec3(1.0, 0.55, 0.32);
    // 잎결을 따라 반짝임이 길게 눕는다
    vec3 fib = normalize(sd * dir.x + ct * dir.y);
    f.t = fib;
    f.aniso = 0.30 * (1.0 - toast) * (face > 0.5 && face < 1.5 ? 1.0 : 0.0);
    vec3 c = litShade(f, 3);
    fragColor = vec4(c + emit, 1.0);
    // 점검용: 연소 격자 (빨강 = 겉잎, 초록 = 속). 20 온도, 21 숯
    if (Counts.w == 20) fragColor.rgb = 0.02 + vec3(bs.r, bc.r, 0.0) * 1.2;
    if (Counts.w == 21) fragColor.rgb = 0.02 + vec3(bs.b, bc.b, 0.15);
}
