#version 330
#extension GL_ARB_separate_shader_objects : require

// 속도장의 회전(와도)과 그 크기
#include <newyearcountdown:cg_fluid.glsl>

uniform sampler2D Vel;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    ivec3 c = cgCell(ivec2(gl_FragCoord.xy), Size);
    if (c.z >= Size.z) {
        fragColor = vec4(0.0);
        return;
    }
    vec3 xp = cgFetch(Vel, Size, c + ivec3(1, 0, 0)).xyz, xm = cgFetch(Vel, Size, c - ivec3(1, 0, 0)).xyz;
    vec3 yp = cgFetch(Vel, Size, c + ivec3(0, 1, 0)).xyz, ym = cgFetch(Vel, Size, c - ivec3(0, 1, 0)).xyz;
    vec3 zp = cgFetch(Vel, Size, c + ivec3(0, 0, 1)).xyz, zm = cgFetch(Vel, Size, c - ivec3(0, 0, 1)).xyz;
    vec3 w = vec3((yp.z - ym.z) - (zp.y - zm.y), (zp.x - zm.x) - (xp.z - xm.z), (xp.y - xm.y) - (yp.x - ym.x)) * (0.5 / Cell.x);
    fragColor = vec4(w, length(w));
}
