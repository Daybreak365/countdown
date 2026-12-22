#version 330
#extension GL_ARB_separate_shader_objects : require

// 카지노 기기·탁자처럼 모양이 그대로인 것 (MeshGpu). 바닐라 entity.vsh 의 entity_cutout 과 같은 결과를 내되,
// 놓인 자리와 밝기를 기기마다 하나씩 받는다: 같은 기기 여러 대를 한 번에 그린다.
#include <minecraft:light.glsl>
#include <minecraft:fog.glsl>
#include <minecraft:dynamictransforms.glsl>
#include <minecraft:projection.glsl>
#include <minecraft:sample_lightmap.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Color;
layout(location = 2) in vec2 UV0;
layout(location = 3) in ivec2 UV1;
layout(location = 4) in ivec2 UV2;
layout(location = 5) in vec3 Normal;
// 모델 → 카메라를 원점으로 한 세계 (행렬의 가로줄 셋)
layout(location = 6) in vec4 InstanceX;
layout(location = 7) in vec4 InstanceY;
layout(location = 8) in vec4 InstanceZ;
layout(location = 9) in ivec2 InstanceLight;

uniform sampler2D Sampler2;

layout(location = 0) out float sphericalVertexDistance;
layout(location = 1) out float cylindricalVertexDistance;
layout(location = 2) out vec4 vertexColor;
layout(location = 3) out vec2 texCoord0;
#ifdef TWO_SIDED
layout(location = 4) out vec4 vertexColorBack;
#endif

void main() {
    vec4 p = vec4(Position, 1.0);
    vec3 pos = vec3(dot(InstanceX, p), dot(InstanceY, p), dot(InstanceZ, p));
    gl_Position = ProjMat * ModelViewMat * vec4(pos, 1.0);
    sphericalVertexDistance = fog_spherical_distance(pos);
    cylindricalVertexDistance = fog_cylindrical_distance(pos);

    // 법선 행렬 = 여인수 행렬 (한쪽으로만 늘린 변환에도 맞다). CPU 로 그릴 때처럼 1/127 단위로 자른다
    vec3 n = normalize(vec3(dot(cross(InstanceY.xyz, InstanceZ.xyz), Normal), dot(cross(InstanceZ.xyz, InstanceX.xyz), Normal), dot(cross(InstanceX.xyz, InstanceY.xyz), Normal)));
    n = trunc(n * 127.0 + sign(n) * 0.001) / 127.0;
    vec2 light = minecraft_compute_light(Light0_Direction, Light1_Direction, n);
    // 스스로 빛나는 면만 만들 때의 밝기를 담고 있다 (GeoBuffers.Layer.LIT = 놓인 자리의 밝기)
    vec4 lit = sample_lightmap(Sampler2, UV2.x == 0x7FFF ? InstanceLight : UV2);
    vertexColor = minecraft_mix_light_separate(light, Color) * lit;
#ifdef TWO_SIDED
    vertexColorBack = minecraft_mix_light_separate(-light, Color) * lit;
#endif
    texCoord0 = UV0;
}
