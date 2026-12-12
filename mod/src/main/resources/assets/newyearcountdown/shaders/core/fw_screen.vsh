#version 330
#extension GL_ARB_separate_shader_objects : require

// 화면 전체 삼각형 하나 + 투영의 역행렬 (깊이에서 위치를 되살리는 데 쓴다).
// 투영에는 화면 흔들림(걸을 때 출렁임)이 들어 있어 셰이더에서 그대로 뒤집는다.
#include <minecraft:projection.glsl>

layout(location = 0) out vec2 texCoord;
layout(location = 1) flat out mat4 invProj;

void main() {
    vec2 uv = vec2((gl_VertexIndex << 1) & 2, gl_VertexIndex & 2);
    gl_Position = vec4(uv * 2.0 - 1.0, 0.0, 1.0);
    texCoord = uv;
    invProj = inverse(ProjMat);
}
