#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:projection.glsl>
#include <newyearcountdown:cg_lit.glsl>
#include <newyearcountdown:cg_bones.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Normal;
layout(location = 2) in vec2 UV0;
layout(location = 3) in vec4 Data;
layout(location = 4) in vec4 Joints;
layout(location = 5) in vec4 Weights;

layout(location = 0) out vec3 vP;
layout(location = 1) out vec3 vN;
layout(location = 2) out vec4 vB;       // 바인드 자리(mm), 가려짐
layout(location = 3) out vec3 vBN;

void main() {
    ivec4 j = ivec4(Joints * 255.0 + 0.5);
    vec4 p = vec4(Position, 1.0);
    vec3 a = vec3(0.0), n = vec3(0.0);
    for (int i = 0; i < 4; i++) {
        float w = Weights[i];
        if (w <= 0.0) continue;
        int b = j[i] * 3;
        a += w * vec3(dot(Bone[b], p), dot(Bone[b + 1], p), dot(Bone[b + 2], p));
        n += w * vec3(dot(Bone[b].xyz, Normal.xyz), dot(Bone[b + 1].xyz, Normal.xyz), dot(Bone[b + 2].xyz, Normal.xyz));
    }
    vP = (Model * vec4(a, 1.0)).xyz;
    vN = mat3(Model) * n;
    vB = vec4(Position * 1000.0, Data.x);
    vBN = Normal.xyz;
    gl_Position = ProjMat * vec4(transpose(mat3(InvViewRot)) * vP, 1.0);
}
