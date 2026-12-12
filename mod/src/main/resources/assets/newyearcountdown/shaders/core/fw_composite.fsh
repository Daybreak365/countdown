#version 330
#extension GL_ARB_separate_shader_objects : require

// 불꽃 HDR 버퍼 + 블룸 + 물 반사를 톤매핑해 장면에 합친다.
//  - 톤매핑: 1 - exp(-노출 × 빛). 아주 밝은 심은 색이 날아가 하얗게(사진·눈과 같다).
//  - 합치기: 스크린 혼합(결과 = 장면 + 빛 × (1 - 장면))이라 밝은 장면 위에서도 하얗게 뭉개지지 않는다.
//  - 하늘: 불꽃 둘레 하늘을 그 색으로 은은하게 물들인다.
//  - 물: 시선이 반사면과 만나는 점이 물이면, 거울에 비친 불꽃(따로 그린 버퍼)을 물결로 흔들고 세로로 늘여 더한다.
//        광선 추적 품질에서는 반사된 시선이 블록에 막히면(물가의 건물 등) 반사를 지운다.
#include <minecraft:globals.glsl>
#include <minecraft:projection.glsl>
#include <newyearcountdown:fw_frame.glsl>

uniform sampler2D HdrSampler;
uniform sampler2D BloomSampler;
uniform sampler2D ReflSampler;
uniform sampler2D SceneDepth;
uniform sampler2D WaterMask;
uniform sampler2D Voxels;

layout(location = 0) in vec2 texCoord;
layout(location = 1) flat in mat4 invProj;

layout(location = 0) out vec4 fragColor;

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(fwHash(i), fwHash(i + vec2(1.0, 0.0)), u.x), mix(fwHash(i + vec2(0.0, 1.0)), fwHash(i + vec2(1.0, 1.0)), u.x), u.y);
}

void main() {
    ivec2 px = ivec2(gl_FragCoord.xy);
    vec3 c = texelFetch(HdrSampler, px, 0).rgb + texture(BloomSampler, texCoord).rgb * Post.y;
    float d = texelFetch(SceneDepth, px, 0).r;
    vec3 dir = normalize(fwRelPos(texCoord, 0.5, invProj));

    // 하늘 물들이기
    if (d <= 0.0 && Post.w > 0.0) {
        for (int i = 0; i < Counts.x; i++) {
            float cs = max(dot(dir, normalize(LightPos[i].xyz)), 0.0);
            c += LightCol[i].rgb * ((pow(cs, 5.0) * 0.010 + pow(cs, 48.0) * 0.045) * Post.w);
        }
    }

    // 물 반사
    if (WaterOrigin.z != 0 && dir.y < -0.002 && Water.x < -0.05) {
        float t = Water.x / dir.y;
        // 보이는 면이 반사면보다 멀거나 그 높이 이하면 시선이 수면을 먼저 지난다(비스듬한 먼 수면은 높이로 판정)
        bool under = d <= 0.0;
        if (!under) {
            vec3 sp = fwRelPos(texCoord, d, invProj);
            under = t <= length(sp) + 0.75 || sp.y <= Water.x + 0.06;
        }
        if (under && t < 3000.0) {
            vec3 hit = dir * t;
            vec2 wxz = hit.xz + CamFrac.xz;
            ivec2 wc = ivec2(floor(wxz)) + CamBlock.xz;
            ivec2 lc = wc - WaterOrigin.xy;
            if (all(greaterThanEqual(lc, ivec2(0))) && all(lessThan(lc, ivec2(512)))
                    && texelFetch(WaterMask, ivec2(wc.x & 511, wc.y & 511), 0).r > 0.5) {
                float tm = CamFrac.w;
                vec2 wq = vec2(wc.x & 1023, wc.y & 1023) + fract(wxz);
                vec2 rip = vec2(vnoise(wq * 0.3 + vec2(tm * 0.5, 0.0)), vnoise(wq * 0.3 + vec2(17.0, tm * 0.45))) - 0.5;
                rip += (vec2(vnoise(wq * 1.1 - tm * 0.9), vnoise(wq * 1.1 + vec2(31.0, tm * 0.8))) - 0.5) * 0.4;
                // 물결: 수면 기울기만큼 반사된 시선이 틀어진다(각도는 거리와 상관없다).
                // 시선 방향 기울기는 반사를 세로로 늘이고, 옆 기울기는 비스듬히 볼수록 덜 흔든다 → 물 위 불빛이 세로 기둥이 된다.
                vec2 slope = rip * (0.025 * Water.z);
                vec2 vh = normalize(dir.xz + vec2(1e-5, 0.0));
                float along = dot(slope, vh);
                float across = dot(slope, vec2(-vh.y, vh.x));
                vec2 off = vec2(across * -dir.y * ProjMat[0][0], along * ProjMat[1][1]);
                vec3 refl = vec3(0.0);
                float wsum = 0.0;
                for (int k = -3; k <= 3; k++) {
                    float w = 1.0 - abs(float(k)) / 4.0;
                    refl += texture(ReflSampler, texCoord + off + vec2(0.0, float(k) * 0.0022 * (1.0 + abs(rip.y)))).rgb * w;
                    wsum += w;
                }
                refl /= wsum;
                float fres = 0.02 + 0.98 * pow(1.0 - clamp(-dir.y, 0.0, 1.0), 5.0);
                float occl = 1.0;
                if (WaterOrigin.w != 0 && GridOrigin.w != 0) {
                    vec3 gp = fwGridPos(hit + vec3(0.0, 0.15, 0.0));
                    if (fwInGrid(gp)) {
                        occl = fwTrace(Voxels, gp, reflect(dir, vec3(0.0, 1.0, 0.0)), Counts.z);
                    }
                }
                c += refl * ((0.25 + fres * 0.75) * Water.y * occl);
            }
        }
    }

    if (max(c.r, max(c.g, c.b)) < 1e-4) {
        discard;
    }
    vec3 x = c * Post.x;
    vec3 mapped = 1.0 - exp(-x);
    float peak = max(x.r, max(x.g, x.b));
    mapped = mix(mapped, vec3(1.0), clamp((peak - 2.0) * 0.06, 0.0, 0.5));
    mapped += (fwHash(gl_FragCoord.xy + fract(CamFrac.w) * 61.0) - 0.5) / 255.0;
    fragColor = vec4(max(mapped, vec3(0.0)), 1.0);
}
