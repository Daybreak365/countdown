#version 330
#extension GL_ARB_separate_shader_objects : require

// 불꽃 빛 (가산 혼합). 텍스처 없이 수식으로 그린다.
//  - 가운데: 하얗게 타는 작은 심 (실제 사진처럼 중심은 색이 날아가 흰빛)
//  - 둘레: 색이 번지는 넓은 무리 (블룸을 흉내)
// 둥근 빛은 uv 가 (-1..1, -1..1), 꼬리 줄기는 (0, -1..1) 이라 같은 식이 단면의 가우스 분포가 된다.
// 밝기는 정점 색의 알파에 1/4 로 담아 온다(최대 4배).
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in vec2 texCoord0;
layout(location = 2) in vec4 vertexColor;

layout(location = 0) out vec4 fragColor;

void main() {
    float r2 = dot(texCoord0, texCoord0);
    if (r2 >= 1.0) {
        discard;
    }
    float edge = 1.0 - r2;
    float core = exp(-r2 * 30.0);
    float halo = exp(-r2 * 5.5) * edge * edge;
    float intensity = vertexColor.a * 4.0;
    vec3 hue = vertexColor.rgb;
    vec3 c = (mix(hue, vec3(1.0), 0.55) * core * 1.2 + hue * halo * 0.3) * intensity;
    // 시야 거리 안개는 무시한다(하늘 높이 먼 불꽃이 보이도록). 환경 안개는 용암·가루눈·실명·어둠처럼
    // 코앞만 보이는 짧은 안개일 때만 따른다. 비(끝 96블록)·물속은 렌더러가 밝기를 낮춰 따로 다룬다.
    float fog = FogEnvironmentalEnd < 48.0 ? linear_fog_value(sphericalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd) : 0.0;
    fragColor = vec4(c * ColorModulator.rgb * (1.0 - fog), 0.0);
}
