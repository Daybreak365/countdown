#version 330
#extension GL_ARB_separate_shader_objects : require

// 불빛 번짐. 점 모양은 Position 이 가운데이고 UV0 의 귀퉁이 쪽으로 화면을 보며 펼친다. 선 모양은 정점이 이미 펼쳐져 있다.
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <newyearcountdown:decor_anim.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec3 Normal;

layout(location = 0) out vec2 corner;
layout(location = 1) out float halfLength;
layout(location = 2) out vec3 glow;

void main() {
    vec3 pos = Position + ModelOffset;
    vec4 view = ModelViewMat * vec4(pos, 1.0);
    float dist = length(pos), size = float(UV2.x) / 256.0, fade = 1.0;
    halfLength = 0.0;
    corner = UV0;
    if ((UV1.x & 256) == 0) {
        // 멀어져도 화면에서 한 점은 남게 하되, 커진 만큼 옅게
        float s = max(size, dist * 0.0055);
        fade = mix(1.0, size / s, 0.75);
        view.xyz *= 1.0 - min(0.4, size * 0.6) / max(dist, 0.5);   // 전구 유리 앞으로 조금 당긴다
        view.xy += UV0 * s;
    } else {
        halfLength = float(UV2.y) / 256.0;
    }
    gl_Position = ProjMat * view;
    float fog = total_fog_value(fog_spherical_distance(pos), fog_cylindrical_distance(pos), FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
    float b = decor_level(UV1, ColorModulator.x);
    glow = decor_color(Color.rgb, UV1, ColorModulator.x) * Color.a * b * b * fade * (1.0 - fog);
}
