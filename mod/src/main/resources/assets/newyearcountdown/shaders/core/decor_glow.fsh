#version 330
#extension GL_ARB_separate_shader_objects : require

layout(location = 0) in vec2 corner;
layout(location = 1) in float halfLength;
layout(location = 2) in vec3 glow;

layout(location = 0) out vec4 fragColor;

void main() {
    if (halfLength < -0.5) {          // 서치라이트 원뿔: 가운데가 밝고 끝으로 갈수록 옅다
        float t = -1.0 - halfLength, w = 1.0 - abs(corner.x);
        float k = w * w * pow(max(0.0, 1.0 - t), 1.6);
        if (k <= 0.002) discard;
        fragColor = vec4(glow * k, 0.0);
        return;
    }
    float d = length(vec2(max(abs(corner.x) - halfLength, 0.0), corner.y));
    float a = clamp(1.0 - d, 0.0, 1.0);
    a = a * a * (0.55 + 0.45 * a * a);
    if (a <= 0.002) discard;
    fragColor = vec4(glow * a, 0.0);
}
