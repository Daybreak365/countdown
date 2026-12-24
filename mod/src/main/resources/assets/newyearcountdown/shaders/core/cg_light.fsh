#version 330
#extension GL_ARB_separate_shader_objects : require

// 빛 부피: 칸마다 연기 알갱이가 눈 쪽으로 튕겨 보낼 빛을 모은다.
// 빛마다 연기를 지나며 옅어지는 양(자기 그림자)과 벽에 가리는지를 걸어가며 재고, 헤니에이-그린스타인 위상으로 역광을 살린다.
// 다중 산란은 옥타브 근사: 깊이 들어갈수록 덜 옅어지고 덜 치우친 빛을 겹친다 (Wrenninge 외 2013).
#include <newyearcountdown:cg_smoke.glsl>

uniform sampler2D Den0;
uniform sampler2D Den1;
uniform sampler2D Wall;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

float tau(vec3 p) {
    vec3 c = smCell(1, p);
    vec4 d;
    if (Org[1].w > 0.0 && all(greaterThan(c, vec3(1.0))) && all(lessThan(c, vec3(GSize[1].xyz) - 1.0))) {
        d = cgSample(Den1, GSize[1], c);
    } else {
        c = smCell(0, p);
        if (!cgInside(c, GSize[0])) {
            return 0.0;
        }
        d = cgSample(Den0, GSize[0], c);
    }
    return d.r * SigT[0].g + d.g * SigT[1].g + d.b * SigT[2].g;
}

float wall(vec3 p) {
    vec3 c = smCell(0, p);
    return cgInside(c, GSize[0]) ? cgFetch(Wall, GSize[0], ivec3(c)).r : 0.0;
}

// 옅어짐 → 옥타브 합
vec3 scatter(float t, float cosA, float g) {
    float a = 1.0, b = 1.0, k = 1.0, s = 0.0;
    for (int i = 0; i < Counts.z; i++) {
        s += b * exp(-t * a) * mix(smHg(cosA, g * k), smHg(cosA, -0.22 * k), 0.25);
        a *= 0.42;
        b *= 0.5;
        k *= 0.5;
    }
    return vec3(s);
}

void main() {
    int L = LEVEL;
    ivec3 ci = cgCell(ivec2(gl_FragCoord.xy), LSize[L]);
    fragColor = vec4(0.0);
    if (ci.z >= LSize[L].z) {
        return;
    }
    float h = Org[L].w * float(GSize[L].x) / float(LSize[L].x);
    vec3 p = Org[L].xyz + (vec3(ci) + 0.5) * h;
    vec4 w = cgFetch(Wall, GSize[0], ivec3(smCell(0, p)));
    vec3 view = normalize(p);
    float g = Alb[1].w;

    // 둘레 빛: 하늘빛과 블록 빛. 짙은 연기 속은 조금 어둡다
    float here = tau(p) * h;
    vec3 sum = (AmbSky.rgb * w.g * w.g + AmbBlock.rgb * w.b * w.b) * (0.35 + 0.65 * exp(-here * 2.0));

    int n = Counts.y;
    for (int i = 0; i < Counts.x; i++) {
        vec3 d = LPos[i].xyz - p;
        float dist = length(d);
        float reach = LCol[i].w;
        if (dist > reach) {
            continue;
        }
        vec3 dir = d / max(dist, 1e-4);
        float R = LPos[i].w;
        float fall = R * R / (R * R + dist * dist);
        float edge = 1.0 - dist / reach;
        vec3 e = LCol[i].rgb * (fall * edge * edge);
        if (max(e.r, max(e.g, e.b)) < 0.002) {
            continue;
        }
        float far = max(dist - R * 0.6 - 0.1, 0.0), t = 0.0, s0 = 0.0, lit = 1.0;
        for (int k = 0; k < n; k++) {
            float f = float(k + 1) / float(n);
            float s1 = min(far, max(6.0 * h * f, far * f * f));
            vec3 q = p + dir * mix(s0, s1, 0.5);
            t += tau(q) * (s1 - s0);
            if (wall(q) > 0.5 && s1 > 0.2) {
                lit = 0.0;
                break;
            }
            s0 = s1;
        }
        if (lit > 0.0) {
            sum += e * scatter(t, dot(dir, view), g) * 0.25;
        }
    }
    // 해·달
    if (max(SunCol.r, SunCol.b) > 0.001) {
        float t = 0.0, lit = 1.0;
        float s = 0.5 * h;
        for (int k = 0; k < n + 6; k++) {
            vec3 q = p + SunDir.xyz * s;
            vec3 c = smCell(0, q);
            if (!cgInside(c, GSize[0])) {
                lit = cgFetch(Wall, GSize[0], ivec3(clamp(c, vec3(0.0), vec3(GSize[0].xyz) - 1.0))).g > 0.95 ? 1.0 : 0.0;
                break;
            }
            float ds = 0.06 + 0.12 * float(k);
            t += tau(q) * ds;
            if (wall(q) > 0.5) {
                lit = 0.0;
                break;
            }
            s += ds;
        }
        sum += SunCol.rgb * lit * scatter(t, dot(SunDir.xyz, view), g) * 0.25;
    }
    // 눈은 방의 빛에 적응한다: 물건과 견주어 연기만 누렇게 뜨지 않게 색을 조금 덜어 낸다
    fragColor = vec4(mix(vec3(dot(sum, vec3(0.2126, 0.7152, 0.0722))), sum, 0.66), 1.0);
}
