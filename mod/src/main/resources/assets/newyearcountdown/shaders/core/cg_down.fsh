#version 330
#extension GL_ARB_separate_shader_objects : require

// 반씩 줄이며 흐린다 (13점). BRIGHT 면 밝은 빛만 남긴다.
uniform sampler2D In;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

vec3 at(vec2 o) {
    vec3 c = max(texture(In, texCoord + o).rgb, 0.0);
#ifdef BRIGHT
    float l = max(c.r, max(c.g, c.b));
    c *= smoothstep(0.75, 1.6, l);
    c = min(c, vec3(14.0));
#endif
    return c;
}

void main() {
    vec2 e = 1.0 / vec2(textureSize(In, 0));
    vec3 a = at(vec2(0.0)) * 0.125;
    a += (at(e * vec2(-1, -1)) + at(e * vec2(1, -1)) + at(e * vec2(-1, 1)) + at(e * vec2(1, 1))) * 0.125;
    a += (at(e * vec2(-2, 0)) + at(e * vec2(2, 0)) + at(e * vec2(0, -2)) + at(e * vec2(0, 2))) * 0.0625;
    a += (at(e * vec2(-2, -2)) + at(e * vec2(2, -2)) + at(e * vec2(-2, 2)) + at(e * vec2(2, 2))) * 0.03125;
    fragColor = vec4(a, 1.0);
}
