#version 330
#extension GL_ARB_separate_shader_objects : require

// 낮은 해상도로 그린 3D 화면을 창 크기로 키운다 (RenderScale). 그냥 늘이면 흐려지므로:
// 캣멀-롬 곡선으로 가장자리를 살리고(선형 필터를 이용해 9번만 읽는다), 둘레 네 점의 범위를 넘지 않게 눌러 테두리 번짐을 막는다.
uniform sampler2D InSampler;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 size = vec2(textureSize(InSampler, 0)), px = 1.0 / size;
    vec2 at = texCoord * size, mid = floor(at - 0.5) + 0.5, f = at - mid;
    vec2 w0 = f * (-0.5 + f * (1.0 - 0.5 * f));
    vec2 w1 = 1.0 + f * f * (-2.5 + 1.5 * f);
    vec2 w2 = f * (0.5 + f * (2.0 - 1.5 * f));
    vec2 w3 = f * f * (-0.5 + 0.5 * f);
    vec2 w12 = w1 + w2;
    vec2 p0 = (mid - 1.0) * px, p3 = (mid + 2.0) * px, p12 = (mid + w2 / w12) * px;

    // 네 귀퉁이는 몫이 아주 작아 뺀다
    vec3 c = textureLod(InSampler, vec2(p12.x, p0.y), 0.0).rgb * (w12.x * w0.y)
           + textureLod(InSampler, vec2(p0.x, p12.y), 0.0).rgb * (w0.x * w12.y)
           + textureLod(InSampler, p12, 0.0).rgb * (w12.x * w12.y)
           + textureLod(InSampler, vec2(p3.x, p12.y), 0.0).rgb * (w3.x * w12.y)
           + textureLod(InSampler, vec2(p12.x, p3.y), 0.0).rgb * (w12.x * w3.y);
    c /= w12.x * w0.y + w0.x * w12.y + w12.x * w12.y + w3.x * w12.y + w12.x * w3.y;

    ivec2 i = ivec2(mid), top = ivec2(size) - 1;
    vec3 a = texelFetch(InSampler, clamp(i, ivec2(0), top), 0).rgb, b = texelFetch(InSampler, clamp(i + ivec2(1, 0), ivec2(0), top), 0).rgb;
    vec3 d = texelFetch(InSampler, clamp(i + ivec2(0, 1), ivec2(0), top), 0).rgb, e = texelFetch(InSampler, clamp(i + ivec2(1, 1), ivec2(0), top), 0).rgb;
    fragColor = vec4(clamp(c, min(min(a, b), min(d, e)), max(max(a, b), max(d, e))), 1.0);
}
