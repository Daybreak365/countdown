#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:fog.glsl>

uniform sampler2D Sampler0;

layout(location = 0) in float sphericalVertexDistance;
layout(location = 1) in float cylindricalVertexDistance;
layout(location = 2) in vec2 texCoord0;
layout(location = 3) in vec4 vertexColor;
layout(location = 4) flat in int overlay;
layout(location = 5) in vec4 shine;

layout(location = 0) out vec4 fragColor;

void main() {
    vec4 color = texture(Sampler0, texCoord0);
    // 행사 색 덧칠은 재질의 무늬(밝기)만 남기고 색은 온전히 바꾼다
    if (overlay == 1) color.rgb = vec3(mix(1.0, max(color.r, max(color.g, color.b)), 0.6));
    color *= vertexColor;
    if (shine.r > 0.0) color.rgb += shine.rgb * (pow(max(0.0, sin(shine.a)), 24.0) + 0.45 * pow(max(0.0, sin(shine.a - 0.45)), 60.0));
    if (color.a < 0.1) discard;
    fragColor = apply_fog(color, sphericalVertexDistance, cylindricalVertexDistance, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
