#ifndef CG_LIT_GLSL
#define CG_LIT_GLSL
#include <newyearcountdown:cg_smoke.glsl>

// 물건의 빛 계산 (GGX, 둥근 빛, 캡슐 그림자). 단위: 블록, 선형 빛. 흰 벽이 빛을 다 받으면 1.
layout(std140) uniform Obj {
    mat4 Model;          // 물건(mm) → 카메라 기준 블록
    vec4 Q[12];          // 물건마다 다른 값
};

layout(std140) uniform Caps {
    ivec4 CapN;          // 캡슐 수
    vec4 CapA[64];       // 카메라 기준 자리, 반지름
    vec4 CapB[64];       // w = 묶음 번호 (자기 묶음의 그림자는 받지 않는다)
};

uniform sampler2D SceneBlur;     // 흐린 배경 (비치는 빛)
uniform sampler2D SceneDepth;

struct Surf {
    vec3 p, n, v;        // 자리, 법선, 눈 쪽
    vec3 base;           // 확산 색
    vec3 f0;
    float rough;
    float ao;
    float wrap;          // 속으로 스며 번지는 빛 (0~1)
    vec3 sss;            // 스며 나온 빛의 색
    vec3 t;              // 결의 방향 (비등방)
    float aniso;
    float group;
};

float litCapShadow(vec3 p, vec3 l, float dist, float size, float group) {
    // 캡슐마다 빛줄기에서 벗어난 각으로 부드러운 그림자를 셈한다
    float s = 1.0;
    float cone = clamp(size / max(dist, 0.05), 0.02, 0.6);
    for (int i = 0; i < CapN.x; i++) {
        if (CapB[i].w == group) continue;
        vec3 a = CapA[i].xyz - p, ab = CapB[i].xyz - CapA[i].xyz;
        // 빛줄기와 뼈대 선분이 가장 가까운 곳
        float dd = dot(ab, ab), e = dot(ab, l), f = dot(a, l), g = dot(a, ab);
        float den = max(dd - e * e, 1e-7);
        float u = clamp((f * e - g) / den, 0.0, 1.0);
        float t = clamp(f + e * u, 0.0, dist);
        u = clamp((t * e - g) / max(dd, 1e-7), 0.0, 1.0);
        t = clamp(f + e * u, 0.0, dist);
        float d = length(a + ab * u - l * t);
        if (t < 1e-4) continue;
        float w = max(cone * t, 0.0008);
        s *= mix(1.0, smoothstep(-0.8, 1.0, (d - CapA[i].w) / w), smoothstep(0.0, 0.004, t));
        if (s < 0.01) return 0.0;
    }
    return s;
}

float litCapAO(vec3 p, vec3 n, float group) {
    float occ = 0.0;
    for (int i = 0; i < CapN.x; i++) {
        if (CapB[i].w == group) continue;
        vec3 ab = CapB[i].xyz - CapA[i].xyz, ap = p - CapA[i].xyz;
        float u = clamp(dot(ap, ab) / max(dot(ab, ab), 1e-7), 0.0, 1.0);
        vec3 q = ab * u - ap;
        float d = length(q), r = CapA[i].w;
        float c = max(dot(n, q / max(d, 1e-5)) * 0.8 + 0.2, 0.0);
        occ += c * clamp(r * r / (d * d), 0.0, 1.0) * 0.9;
    }
    return exp(-occ);
}

float litD(float nh, float a) {
    float d = (nh * a - nh) * nh + 1.0;
    return a / (d * d);
}

// 빛 하나의 확산 + 반사 (빛의 세기 e 는 빛을 마주한 흰 면의 밝기)
vec3 litOne(Surf s, vec3 l, vec3 e, float spread) {
    float nl = dot(s.n, l), nv = max(dot(s.n, s.v), 0.02);
    float w = s.wrap;
    float dif = max(nl + w, 0.0) / ((1.0 + w) * (1.0 + w));
    vec3 scat = mix(vec3(max(nl, 0.0)), dif * mix(vec3(1.0), s.sss, clamp(1.0 - nl, 0.0, 1.0)), step(1e-4, w));
    vec3 o = s.base * scat * e;
    if (nl > 0.0) {
        vec3 h = normalize(l + s.v);
        float nh = max(dot(s.n, h), 0.0), vh = max(dot(s.v, h), 0.0);
        float a = max(s.rough * s.rough, 0.002);
        float a2 = min(a + spread * 0.5, 1.0);
        float norm = (a / a2) * (a / a2);
        float D;
        if (abs(s.aniso) > 0.01) {
            vec3 b = cross(s.n, s.t);
            float at = max(a2 * (1.0 + s.aniso), 0.002), ab = max(a2 * (1.0 - s.aniso), 0.002);
            float th = dot(s.t, h) / at, bh = dot(b, h) / ab;
            float q = th * th + bh * bh + nh * nh;
            D = 1.0 / (at * ab * q * q);
        } else {
            D = litD(nh, a2 * a2);
        }
        float k = a * 0.5;
        float V = 0.25 / ((nl * (1.0 - k) + k) * (nv * (1.0 - k) + k));
        vec3 F = s.f0 + (1.0 - s.f0) * pow(1.0 - vh, 5.0);
        o += F * min(D * norm * V, 60.0) * nl * e;      // π 는 빛의 단위에 들어 있다
    }
    return o;
}

// 비치는 배경: 화면에 보이는 것이면 흐린 화면에서, 아니면 둘레 빛에서
vec3 litEnv(vec3 p, vec3 r, float rough) {
    vec3 amb = AmbSky.rgb * (0.35 + 0.65 * max(r.y, 0.0)) + AmbBlock.rgb * (0.75 + 0.25 * r.y);
    vec3 q = p + r * 2.5;
    vec3 v = transpose(mat3(InvViewRot)) * q;
    vec3 c = amb;
    if (v.z < -0.05) {
        vec4 cl = PrevClip * vec4(q + CamDelta.xyz, 1.0);
        vec2 uv = cl.xy / cl.w * 0.5 + 0.5;
        vec2 e = smoothstep(vec2(0.0), vec2(0.12), uv) * smoothstep(vec2(0.0), vec2(0.12), 1.0 - uv);
        c = mix(amb, pow(textureLod(SceneBlur, clamp(uv, 0.0, 1.0), 0.0).rgb, vec3(2.2)), e.x * e.y);
    }
    return c;
}

vec3 litShade(Surf s, int shadows) {
    float cap = litCapAO(s.p, s.n, s.group);
    float ao = s.ao * cap;
    vec3 sum = vec3(0.0);
    for (int i = 0; i < Counts.x; i++) {
        vec3 d = LPos[i].xyz - s.p;
        float dist = length(d), R = LPos[i].w;
        if (dist > LCol[i].w) continue;
        vec3 l = d / max(dist, 1e-4);
        float edge = 1.0 - dist / LCol[i].w;
        vec3 e = LCol[i].rgb * (R * R / (R * R + dist * dist) * edge * edge);
        float top = max(e.r, max(e.g, e.b));
        if (top < 0.003) continue;
        e /= 1.0 + 0.38 * top;          // 바로 옆의 등불에도 하얗게 타지 않게 눈이 익는다
        float sh = i < shadows ? litCapShadow(s.p, l, dist, 0.35, s.group) : cap;
        sum += litOne(s, l, e * 0.36, clamp(0.35 / dist, 0.0, 0.5)) * sh * mix(1.0, s.ao, 0.6);
    }
    for (int i = 0; i < 4; i++) {
        if (NearCol[i].r + NearCol[i].g + NearCol[i].b <= 0.0) continue;
        vec3 d = Near[i].xyz - s.p;
        float dist = length(d), R = Near[i].w;
        vec3 l = d / max(dist, 1e-4);
        sum += litOne(s, l, NearCol[i].rgb * (R * R / (R * R + dist * dist)), clamp(R / dist, 0.0, 0.8)) * litCapShadow(s.p, l, dist, R, s.group);
    }
    if (max(SunCol.r, SunCol.b) > 0.001 && SunDir.w > 0.0) {
        sum += litOne(s, SunDir.xyz, SunCol.rgb * SunDir.w * 0.4, 0.02) * litCapShadow(s.p, SunDir.xyz, 3.0, 0.03, s.group);
    }
    vec3 amb = AmbSky.rgb * (0.6 + 0.4 * s.n.y) + AmbBlock.rgb * (0.85 + 0.15 * s.n.y);
    sum += s.base * amb * ao * mix(vec3(1.0), s.sss, s.wrap * 0.3);
    // 둘레의 빛이 넓게 비친다
    float nv = max(dot(s.n, s.v), 0.0);
    vec3 F = s.f0 + (max(vec3(1.0 - s.rough), s.f0) - s.f0) * pow(1.0 - nv, 5.0);
    float so = clamp(pow(nv + ao, exp2(-16.0 * s.rough - 1.0)) - 1.0 + ao, 0.0, 1.0);
    sum += litEnv(s.p, reflect(-s.v, s.n), s.rough) * F * so * mix(1.0, 0.45, s.rough);
    return sum;
}

// 달아오른 것의 빛 (섭씨 → 선형 색). 약 500°C 부터 검붉게, 900°C 에서 주황
vec3 litHeat(float c) {
    float x = max(c - 480.0, 0.0) / 420.0;
    vec3 hue = mix(vec3(1.0, 0.045, 0.004), vec3(1.0, 0.30, 0.055), smoothstep(0.0, 1.0, x));
    hue = mix(hue, vec3(1.0, 0.46, 0.13), smoothstep(1.0, 1.8, x));
    return hue * x * x * 3.4 / (1.0 + 0.62 * x * x);
}

bool litHidden(vec3 p, vec4 frag, vec2 size) {
    vec2 uv = frag.xy / size;
    return textureLod(SceneDepth, uv, 0.0).r > frag.z + 1e-7;     // 앞에 블록이 있다 (먼 쪽이 0)
}

float litNoise(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    vec4 k = vec4(0.0, 1.0, 57.0, 113.0);
    float n = dot(i, vec3(1.0, 57.0, 113.0));
    vec4 a = fract(sin(vec4(n, n + 1.0, n + 57.0, n + 58.0)) * 43758.5453), b = fract(sin(vec4(n, n + 1.0, n + 57.0, n + 58.0) + 113.0) * 43758.5453);
    vec4 z = mix(a, b, f.z);
    vec2 y = mix(z.xy, z.zw, f.y);
    return mix(y.x, y.y, f.x);
}

#endif
