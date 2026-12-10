#version 330
#extension GL_ARB_separate_shader_objects : require

// 불꽃·연기 공용 정점 셰이더. 위치는 카메라 기준(먼 것은 렌더러가 보이는 거리 안으로 당겨 둔다).
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec2 UV0;
layout(location = 2) in vec4 Color;

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out vec2 texCoord0;
layout(location = 2) out vec4 vertexColor;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    sphericalVertexDistance = fog_spherical_distance(Position);
    texCoord0 = UV0;
    vertexColor = Color;
}
