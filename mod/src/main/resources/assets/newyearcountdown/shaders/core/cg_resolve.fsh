#version 330
#extension GL_ARB_separate_shader_objects : require

// 크게 그려 둔 물건 그림을 화면 크기로 줄여 얹는다. DEPTH 면 깊이만 세계의 깊이에 적는다 (연기와 블록이 물건을 알아보게).
uniform sampler2D ObjColor;
uniform sampler2D ObjDepth;
uniform sampler2D Noise;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

vec3 tone(vec3 c) {
    // 어두운 쪽은 그대로 두고 밝은 쪽만 눕힌다
    // 색을 지키며 눕힌다: 채널마다 잘리면 불씨가 희고 푸르게 날아간다
    c = max(c, 0.0);
    float m = max(c.r, max(c.g, c.b));
    if (m > 0.55) {
        float k = 0.55 + 0.42 * (1.0 - exp(-(m - 0.55) / 0.75));
        c = mix(c * (k / m), min(c, vec3(1.6)), 0.10);
    }
    c = pow(c, vec3(1.0 / 2.2));
    return mix(c, 1.0 - exp(-c * 1.25) * 0.98, smoothstep(vec3(0.55), vec3(1.5), c));
}

void main() {
    ivec2 px = ivec2(gl_FragCoord.xy) * SCALE;
#ifdef DEPTH
    float d = 0.0;
    int n = 0;
    for (int y = 0; y < SCALE; y++) for (int x = 0; x < SCALE; x++) {
        float t = texelFetch(ObjDepth, px + ivec2(x, y), 0).r;
        d = max(d, t);
        n += t > 0.0 ? 1 : 0;
    }
    if (n * 2 < SCALE * SCALE) discard;
    fragColor = vec4(0.0);
    gl_FragDepth = d;
#else
    vec4 a = vec4(0.0);
    for (int y = 0; y < SCALE; y++) for (int x = 0; x < SCALE; x++) {
        vec4 c = texelFetch(ObjColor, px + ivec2(x, y), 0);
        if (c.a > 0.0) {
            a += vec4(tone(c.rgb / c.a), 1.0) * c.a;
        }
    }
    a /= float(SCALE * SCALE);
    if (a.a < 0.004) discard;
    a.rgb += (texelFetch(Noise, ivec2(gl_FragCoord.xy) & 127, 0).r - 0.5) / 255.0 * a.a;
    fragColor = a;
#endif
}
