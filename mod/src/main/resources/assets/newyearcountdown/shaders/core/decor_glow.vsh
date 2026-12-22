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
    bool moving = dot(ModelOffset, ModelOffset) == 0.0;
    float dist = length(view.xyz), size = float(UV2.x) / 256.0, fade = 1.0, time = ColorModulator.x;
    halfLength = 0.0;
    corner = UV0;
    if ((UV1.x & 512) != 0) {
        // 서치라이트: 축(Normal)을 따라가며 보는 쪽으로 펼친 원뿔. UV0 = (옆 -1~1, 길이 0~1)
        vec3 axis = mat3(ModelViewMat) * Normal, side = cross(axis, view.xyz);
        float l = length(side);
        view.xyz += (l > 1e-4 ? side / l : vec3(1.0, 0.0, 0.0)) * UV0.x * size;
        halfLength = -1.0 - UV0.y;
        fade = smoothstep(TextureMat[2].z + 0.001, TextureMat[2].z * 0.8, UV0.y) * smoothstep(0.02, 0.3, l / max(dist, 1e-3)) * smoothstep(0.5, 4.0, dist);
    } else if ((UV1.x & 256) == 0) {
        // 멀어져도 화면에서 한 점은 남게 하되, 커진 만큼 옅게
        float s = max(size, dist * 0.0055);
        fade = mix(1.0, size / s, 0.75);
        view.xyz *= 1.0 - min(0.4, size * 0.6) / max(dist, 0.5);   // 전구 유리 앞으로 조금 당긴다
        view.xy += UV0 * s;
    } else {
        halfLength = float(UV2.y) / 256.0;
    }
    gl_Position = ProjMat * view;
    float fog = total_fog_value(moving ? dist : fog_spherical_distance(pos), moving ? dist : fog_cylindrical_distance(pos), FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd);
    float mixed = TextureMat[0].w, b = mix(decor_steady(UV1, time, ColorModulator.y), 1.0, mixed * 0.75), show = mix(1.0, decor_event_level(UV1, time, TextureMat), mixed);
    if ((UV1.x & 15) == 9) show *= mixed;                                       // 블록 모델 조명의 번짐은 행사 때만
    glow = mix(decor_color(Color.rgb, UV1, time), decor_event(UV1, time, TextureMat), (UV1.x & 15) == 15 ? 0.0 : mixed) * Color.a * b * b * show * fade * TextureMat[2].w * (1.0 - fog);
}
