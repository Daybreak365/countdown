#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:projection.glsl>
#include <newyearcountdown:cg_lit.glsl>

layout(location = 0) in vec3 Position;
layout(location = 1) in vec4 Normal;
layout(location = 2) in vec2 UV0;
layout(location = 3) in vec4 Data;       // 가려짐, 재질, 모서리 닳음, 변화

layout(location = 0) out vec3 vP;
layout(location = 1) out vec3 vN;
layout(location = 2) out vec4 vC;        // uv(cm), 0, 0
layout(location = 3) out vec4 vD;
layout(location = 4) out vec3 vO;        // 물건 좌표(mm)

void main() {
    vP = (Model * vec4(Position, 1.0)).xyz;
    vN = mat3(Model) * Normal.xyz;
    vC = vec4(UV0, 0.0, 0.0);
    vD = vec4(Data.x, Data.y * 255.0, Data.z, Data.w);
    vO = Position;
    gl_Position = ProjMat * vec4(transpose(mat3(InvViewRot)) * vP, 1.0);
}
