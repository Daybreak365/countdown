#version 330
#extension GL_ARB_separate_shader_objects : require

// 번짐을 키우며 더한다 (천막 거르개)
uniform sampler2D In;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 e = 1.0 / vec2(textureSize(In, 0));
    vec3 a = texture(In, texCoord).rgb * 4.0;
    a += (texture(In, texCoord + e * vec2(-1, 0)).rgb + texture(In, texCoord + e * vec2(1, 0)).rgb + texture(In, texCoord + e * vec2(0, -1)).rgb + texture(In, texCoord + e * vec2(0, 1)).rgb) * 2.0;
    a += texture(In, texCoord + e * vec2(-1, -1)).rgb + texture(In, texCoord + e * vec2(1, -1)).rgb + texture(In, texCoord + e * vec2(-1, 1)).rgb + texture(In, texCoord + e * vec2(1, 1)).rgb;
    fragColor = vec4(a / 16.0 * 0.62, 1.0);
}
