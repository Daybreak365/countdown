#version 330
#extension GL_ARB_separate_shader_objects : require

// 꾸미기 블록의 움직이지 않는 모양 (줄조명·네온·샹들리에·전광판). 빛나는 부분만 밝기가 시간에 따라 바뀐다.
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>
#include <newyearcountdown:decor_anim.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec3 Normal;

uniform sampler2D Sampler2;

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
layout(location = 2) out vec2 texCoord0;
layout(location = 3) out vec4 vertexColor;
layout(location = 4) flat out int overlay;
layout(location = 5) out vec4 shine;

void main() {
    vec3 pos = Position + ModelOffset;
    vec4 view = ModelViewMat * vec4(pos, 1.0);
    gl_Position = ProjMat * view;
    // 돌아가는 부분은 자리가 행렬에 들어 있어(ModelOffset = 0) 안개 거리를 화면 좌표에서 잰다
    bool moving = dot(ModelOffset, ModelOffset) == 0.0;
    sphericalVertexDistance = moving ? length(view.xyz) : fog_spherical_distance(pos);
    cylindricalVertexDistance = moving ? length(view.xyz) : fog_cylindrical_distance(pos);
    texCoord0 = UV0;
    int mode = UV1.x & 15;
    overlay = mode == 9 ? 1 : 0;
    shine = vec4(0.0);
    float time = ColorModulator.x;
    vec4 light = sample_lightmap(Sampler2, UV2);
    if (mode == 0) {
        // 월드 블록과 비슷한 면 밝기
        float shade = dot(Normal * Normal, vec3(0.62, Normal.y > 0.0 ? 1.0 : 0.52, 0.82));
        vertexColor = vec4(Color.rgb * shade, Color.a) * light;
    } else if (mode == 14) {
        float s = 0.4 + 0.3 * float((UV1.x >> 4) & 7), w = 0.5 + 0.5 * sin(mod(float(UV1.y), 64.0) * 0.9 - time * s * 4.0);
        vertexColor = vec4(Color.rgb * (0.78 + 0.22 * w), Color.a * (0.75 + 0.25 * w)) * light;
        vertexColor.rgb = mix(vertexColor.rgb, decor_event(UV1, time, TextureMat) * min(1.2, decor_event_level(UV1, time, TextureMat)), TextureMat[0].w * 0.6);
    } else if (mode == 9) {
        // 블록 모델의 빛나는 면 위에 덧칠하는 행사 색
        vertexColor = vec4(decor_event(UV1, time, TextureMat) * min(1.0, decor_event_level(UV1, time, TextureMat)), Color.a * TextureMat[0].w);
    } else if (mode == 10) {
        // 거울: 보는 방향의 되비친 쪽을 흉내 낸다 (위 = 하늘빛, 아래 = 바닥빛, 사선으로 흐르는 하이라이트)
        vec3 r = reflect(normalize(pos), normalize(Normal));
        float up = smoothstep(-0.35, 0.55, r.y), amount = float(UV1.y) / 100.0;
        vec3 sky = mix(vec3(0.62, 0.66, 0.72), FogColor.rgb, 0.45), ground = vec3(0.30, 0.28, 0.27);
        vec3 c = mix(ground, sky, up) * (0.35 + 0.65 * light.rgb);
        // 하이라이트 띠는 픽셀마다 (fsh)
        shine = vec4(vec3(1.0, 0.98, 0.94) * 0.5 * amount * (0.25 + 0.75 * light.rgb), (r.x + r.z) * 5.0 + r.y * 7.0 + (Position.x + Position.y + Position.z) * 0.9);
        vertexColor = vec4(c * Color.rgb, Color.a);
    } else {
        float mixed = TextureMat[0].w * (mode == 8 ? 0.45 : mode == 15 ? 0.0 : 1.0);
        float b = mix(decor_steady(UV1, time, ColorModulator.y), mode == 8 ? decor_steady(UV1, time, ColorModulator.y) : 1.0, mixed * 0.75);
        float shade = 0.86 + 0.14 * abs(Normal.y);
        vec3 c = mix(decor_color(Color.rgb, UV1, time), mix(decor_event(UV1, time, TextureMat), vec3(1.0), 0.25), mixed);
        float show = mix(1.0, decor_event_level(UV1, time, TextureMat), TextureMat[0].w);
        vertexColor = vec4(min(vec3(1.0), c * mix(0.24, 1.0, b) * mix(0.16, 1.0, show) * shade), Color.a);
    }
}
