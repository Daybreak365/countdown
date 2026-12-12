#version 330
#extension GL_ARB_separate_shader_objects : require

// 불꽃 연기 (반투명). 부드러운 덩이에 값 잡음 두 겹으로 몽글몽글한 결을 준다.
// uv.x 에 덩이마다 다른 무늬 번호를 4 단위로 실어 온다: uv.x = 로컬 x + 4 * seed.
// 색(빛 받은 밝기)은 렌더러가 덩이마다 계산해 정점 색으로 넣는다.
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>

#ifdef SOFT
// 보통 품질부터: 지형과 닿는 가장자리를 부드럽게(깊이 차이만큼 옅게), 지형 뒤는 직접 가린다
#include <minecraft:projection.glsl>
uniform sampler2D SceneDepth;

float fwLinear(float dev) {
#ifndef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    dev = dev * 2.0 - 1.0;
#endif
    return ProjMat[3][2] / (dev + ProjMat[2][2]);
}
#endif

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in vec2 texCoord0;
layout(location = 2) in vec4 vertexColor;

layout(location = 0) out vec4 fragColor;

float hash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1.0, 0.0)), u.x), mix(hash(i + vec2(0.0, 1.0)), hash(i + vec2(1.0, 1.0)), u.x), u.y);
}

void main() {
    float s = floor((texCoord0.x + 2.0) / 4.0);
    vec2 q = vec2(texCoord0.x - s * 4.0, texCoord0.y);
    float r2 = dot(q, q);
    if (r2 >= 1.0) {
        discard;
    }
    vec2 o = vec2(s * 7.31, s * 3.17);
    float n = vnoise(q * 2.2 + o) * 0.62 + vnoise(q * 5.3 + o * 1.7) * 0.38;
    float d = smoothstep(1.0, 0.1, sqrt(r2) + (n - 0.5) * 0.6);
    float a = vertexColor.a * d * (0.5 + 0.5 * n);
    // 불꽃 빛과 같은 규칙: 코앞만 보이는 짧은 환경 안개에서만 가린다
    a *= FogEnvironmentalEnd < 48.0 ? 1.0 - linear_fog_value(sphericalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd) : 1.0;
#ifdef SOFT
    float sd = texelFetch(SceneDepth, ivec2(gl_FragCoord.xy), 0).r;
    if (sd > 0.0) {
        if (gl_FragCoord.z < sd) {
            discard;
        }
        a *= clamp((fwLinear(sd) - fwLinear(gl_FragCoord.z)) / 5.0, 0.0, 1.0);
    }
#endif
    if (a < 0.002) {
        discard;
    }
    fragColor = vec4(vertexColor.rgb * ColorModulator.rgb, a);
}
