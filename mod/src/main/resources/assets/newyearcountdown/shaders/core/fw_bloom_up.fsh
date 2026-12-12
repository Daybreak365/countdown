#version 330
#extension GL_ARB_separate_shader_objects : require

// 블룸 키우기: 작은 단계를 3×3 텐트로 펼쳐 한 단계 큰 쪽에 더한다(가산 혼합)
uniform sampler2D InSampler;

layout(std140) uniform FwBloom {
    vec4 Texel;   // xy = 원본 한 칸 크기(uv), z = 이 단계의 무게, w = 펼침 반경(칸)
};

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

vec3 tap(vec2 o) {
    return texture(InSampler, texCoord + o * Texel.xy * Texel.w).rgb;
}

void main() {
    vec3 s = tap(vec2(-1.0, 1.0)) + tap(vec2(1.0, 1.0)) + tap(vec2(-1.0, -1.0)) + tap(vec2(1.0, -1.0));
    s += (tap(vec2(0.0, 1.0)) + tap(vec2(-1.0, 0.0)) + tap(vec2(1.0, 0.0)) + tap(vec2(0.0, -1.0))) * 2.0;
    s += tap(vec2(0.0)) * 4.0;
    fragColor = vec4(s / 16.0 * Texel.z, 1.0);
}
