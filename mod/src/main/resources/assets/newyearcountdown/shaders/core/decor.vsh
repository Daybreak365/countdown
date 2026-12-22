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

void main() {
    vec3 pos = Position + ModelOffset;
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
    sphericalVertexDistance = fog_spherical_distance(pos);
    cylindricalVertexDistance = fog_cylindrical_distance(pos);
    texCoord0 = UV0;
    if ((UV1.x & 15) == 0) {
        // 월드 블록과 비슷한 면 밝기
        float shade = dot(Normal * Normal, vec3(0.62, Normal.y > 0.0 ? 1.0 : 0.52, 0.82));
        vertexColor = vec4(Color.rgb * shade, Color.a) * sample_lightmap(Sampler2, UV2);
    } else {
        float b = decor_level(UV1, ColorModulator.x);
        float shade = 0.86 + 0.14 * abs(Normal.y);
        vertexColor = vec4(decor_color(Color.rgb, UV1, ColorModulator.x) * mix(0.24, 1.0, b) * shade, Color.a);
    }
}
