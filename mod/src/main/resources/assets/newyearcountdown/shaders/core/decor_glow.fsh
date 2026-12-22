#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 corner;
layout(location = 1) in float halfLength;
layout(location = 2) in vec3 glow;

layout(location = 0) out vec4 fragColor;

void main() {
    float d = length(vec2(max(abs(corner.x) - halfLength, 0.0), corner.y));
    float a = clamp(1.0 - d, 0.0, 1.0);
    a = a * a * (0.55 + 0.45 * a * a);
    if (a <= 0.002) discard;
    fragColor = vec4(glow * a, 0.0);
}
