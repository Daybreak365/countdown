#version 330
#extension GL_ARB_separate_shader_objects : require

// 불꽃이 땅·벽·사람을 비추는 빛 (최고·광선 추적 품질).
// 화면 깊이로 픽셀마다 위치와 면의 방향을 되살리고, 불꽃 쪽을 향한 면만 밝힌다.
// 그림자는 블록 격자를 따라 빛 쪽으로 광선을 쏘아(DDA) 가리는 블록이 있으면 지운다.
// 결과는 장면에 더한다(가산). 면의 본래 색(반사율)은 장면 색 ÷ 지금 하늘빛으로 어림한다.
// 물은 빛을 거의 거울처럼 되돌리므로(합성의 반사가 맡는다) 흩어지는 빛은 조금만 받는다.
// 여러 발이 겹쳐도 한낮처럼 하얗게 날아가지 않도록 더하는 빛을 부드럽게 눌러 준다.
#include <minecraft:globals.glsl>
#include <newyearcountdown:fw_frame.glsl>

uniform sampler2D SceneDepth;
uniform sampler2D SceneColor;
uniform sampler2D Voxels;
uniform sampler2D LightMap;
uniform sampler2D WaterMask;

layout(location = 0) in vec2 texCoord;
layout(location = 1) flat in mat4 invProj;

layout(location = 0) out vec4 fragColor;

vec3 posAt(ivec2 p, mat4 ip) {
    float d = texelFetch(SceneDepth, p, 0).r;
    return fwRelPos((vec2(p) + 0.5) / ScreenSize, d, ip);
}

void main() {
    ivec2 px = ivec2(gl_FragCoord.xy);
    float d = texelFetch(SceneDepth, px, 0).r;
    if (d <= 0.0) {
        discard;   // 하늘 (깊이를 0 으로 지운다)
    }
    vec3 rel = fwRelPos(texCoord, d, invProj);

    // 면의 방향: 이웃 픽셀 중 깊이가 덜 튀는 쪽으로 기울기를 잰다(모서리에서 엉뚱한 법선 방지)
    vec3 r = posAt(px + ivec2(1, 0), invProj) - rel;
    vec3 l = rel - posAt(px - ivec2(1, 0), invProj);
    vec3 u = posAt(px + ivec2(0, 1), invProj) - rel;
    vec3 dn = rel - posAt(px - ivec2(0, 1), invProj);
    vec3 ex = dot(r, r) < dot(l, l) ? r : l;
    vec3 ey = dot(u, u) < dot(dn, dn) ? u : dn;
    vec3 n = normalize(cross(ex, ey));
    if (dot(n, rel) > 0.0) {
        n = -n;
    }
    // 블록 면은 축에 나란하다: 거의 축 방향이면 축에 맞춘다
    vec3 an = abs(n);
    float m = max(an.x, max(an.y, an.z));
    if (m > 0.8) {
        n = an.x == m ? vec3(sign(n.x), 0.0, 0.0) : (an.y == m ? vec3(0.0, sign(n.y), 0.0) : vec3(0.0, 0.0, sign(n.z)));
    }

    // 반사율 어림: 하늘빛만 받는 면은 장면색 / 하늘빛, 횃불 등으로 밝은 면은 색조만
    vec3 scene = texelFetch(SceneColor, px, 0).rgb;
    float amb = max(fwLuma(texelFetch(LightMap, ivec2(0, 15), 0).rgb), 0.035);
    vec3 albedo = min(scene / max(amb, fwLuma(scene)), vec3(0.85));

    // 빛마다 닿는 양을 그림자 자리(빛 묶음)별로 모은 뒤, 닿는 양이 있는 묶음만 그 쪽으로 그림자 광선을 쏜다
    vec3 slotAdd[4] = vec3[4](vec3(0.0), vec3(0.0), vec3(0.0), vec3(0.0));
    int slots = max(Counts.y, 1);
    for (int i = 0; i < Counts.x; i++) {
        vec3 L = LightPos[i].xyz - rel;
        float dist2 = dot(L, L);
        float ndl = dot(n, L * inversesqrt(max(dist2, 1e-4)));
        if (ndl <= 0.0) {
            continue;
        }
        float R = LightPos[i].w;
        slotAdd[clamp(int(LightCol[i].w), 0, slots - 1)] += LightCol[i].rgb * (ndl * R * R / (R * R + dist2));
    }
    vec3 total = slotAdd[0] + slotAdd[1] + slotAdd[2] + slotAdd[3];
    if (max(total.r, max(total.g, total.b)) * Post.z < 0.004) {
        discard;
    }
    vec3 g = fwGridPos(rel + n * 0.05);
    bool grid = GridOrigin.w != 0 && fwInGrid(g);
    float outside = float(Counts.w) / 1000.0;
    // 격자 가장자리 16칸에서는 모르는 값(outside)으로 서서히 바꿔 경계가 띠로 보이지 않게
    vec3 dEdge = min(g, vec3(FW_GRID) - g);
    float edge = clamp((16.0 - min(dEdge.x, min(dEdge.y, dEdge.z))) / 16.0, 0.0, 1.0);
    vec3 add = vec3(0.0);
    for (int k = 0; k < slots; k++) {
        if (max(slotAdd[k].r, max(slotAdd[k].g, slotAdd[k].b)) < 1e-3) {
            continue;
        }
        float shadow = outside;
        if (Counts.y > 0 && grid) {
            vec3 to = ShadowPos[k].xyz - rel;
            float dist = length(to);
            shadow = fwTraceTo(Voxels, g, to / max(dist, 1e-4), Counts.z, dist);
            // 자리의 과녁이 막 바뀌었으면 이전 과녁의 그림자를 겹쳐 그리며 사라지게 한다 (순간이동하지 않게)
            float f = ShadowPrev[k].w;
            if (f > 0.001) {
                vec3 tp = ShadowPrev[k].xyz - rel;
                float dp = length(tp);
                shadow = mix(shadow, fwTraceTo(Voxels, g, tp / max(dp, 1e-4), Counts.z, dp), f);
            }
            shadow = mix(shadow, outside, edge);
        }
        add += slotAdd[k] * shadow;
    }

    // 물: 시선이 반사면을 지나 닿는 픽셀(수면, 또는 물 밑 바닥)이면 흩어지는 빛을 거의 지운다
    float wet = 1.0;
    if (Water.w > 0.5 && Water.x < 0.0 && rel.y <= Water.x + 0.3) {
        vec3 vd = rel / max(length(rel), 1e-4);
        if (vd.y < -0.002) {
            vec3 hit = vd * (Water.x / vd.y);
            ivec2 wc = ivec2(floor(hit.xz + CamFrac.xz)) + CamBlock.xz;
            ivec2 lc = wc - WaterOrigin.xy;
            if (all(greaterThanEqual(lc, ivec2(0))) && all(lessThan(lc, ivec2(512)))
                    && texelFetch(WaterMask, ivec2(wc.x & 511, wc.y & 511), 0).r > 0.5) {
                wet = 0.08;
            }
        }
    }
    vec3 c = albedo * add * (Post.z * wet);
    c = c / (1.0 + c);
    if (max(c.r, max(c.g, c.b)) < 0.002) {
        discard;
    }
    fragColor = vec4(c, 1.0);
}
