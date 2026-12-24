#version 330
#extension GL_ARB_separate_shader_objects : require

// 안쪽 격자의 압력을 바깥 격자가 이미 푼 압력에서 시작한다. 큰 규모의 압력은 물려받고 작은 규모만 새로 풀므로 가장자리에 턱이 생기지 않는다.
#include <newyearcountdown:cg_fluid.glsl>

uniform sampler2D PresParent;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    ivec3 c = cgCell(ivec2(gl_FragCoord.xy), Size);
    fragColor = c.z >= Size.z ? vec4(0.0) : vec4(cgSample(PresParent, PSize, (vec3(c) + 0.5) * ToParent.w + ToParent.xyz).r, 0.0, 0.0, 0.0);
}
