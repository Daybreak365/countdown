#version 330
#extension GL_ARB_separate_shader_objects : require

// 세계의 면(탁자·벽·사람)에 불씨와 라이터의 빛을 비춘다. 손가락과 시가의 그림자가 함께 지고, 놓인 소품 둘레는 어두워진다.
// Q[2i] = 소품 바닥 가운데(카메라 기준), 쓰임(0/1) / Q[2i+1] = 반폭 x, z, 높이, 돌아간 각
#include <newyearcountdown:cg_lit.glsl>

uniform sampler2D Scene;

layout(location = 0) in vec2 texCoord;
layout(location = 1) flat in mat4 invProj;
layout(location = 0) out vec4 fragColor;

vec3 at(ivec2 o, vec2 size) {
    ivec2 p = clamp(ivec2(gl_FragCoord.xy) + o, ivec2(0), ivec2(size) - 1);
    return smRel((vec2(p) + 0.5) / size, max(texelFetch(SceneDepth, p, 0).r, 1e-6), invProj);
}

void main() {
    vec2 size = vec2(textureSize(SceneDepth, 0));
    float dz = texelFetch(SceneDepth, ivec2(gl_FragCoord.xy), 0).r;
    if (dz <= 0.0) discard;
    vec3 p = smRel(texCoord, dz, invProj);
    float reach = 0.0;
    for (int i = 0; i < 4; i++) {
        vec3 d = Near[i].xyz - p;
        reach = max(reach, max(NearCol[i].r, NearCol[i].b) * Near[i].w * Near[i].w / dot(d, d));
    }
    bool props = false;
    for (int i = 0; i < 6; i++) props = props || Q[i * 2].w > 0.0 && length(p - Q[i * 2].xyz) < 0.55;
    bool hand = false;
    for (int i = 0; i < CapN.x; i += 3) hand = hand || length(p - CapA[i].xyz) < 0.35;
    if (reach < 4e-5 && !props && !hand) discard;
    // 이웃 가운데 깊이가 더 가까운 쪽으로 기울기를 잰다 (모서리에서 꺾이지 않게)
    vec3 l = at(ivec2(-1, 0), size) - p, r = at(ivec2(1, 0), size) - p, d = at(ivec2(0, -1), size) - p, u = at(ivec2(0, 1), size) - p;
    vec3 dx = dot(l, l) < dot(r, r) ? -l : r, dy = dot(d, d) < dot(u, u) ? -d : u;
    vec3 n = normalize(cross(dx, dy));
    if (dot(n, p) > 0.0) n = -n;
    vec3 raw = texelFetch(Scene, ivec2(gl_FragCoord.xy), 0).rgb, c = pow(raw, vec3(2.2));
    vec3 around = pow(textureLod(SceneBlur, texCoord, 0.0).rgb, vec3(2.2));
    // 화면색에서 둘레의 밝기를 걷어 내 면의 색을 어림한다
    vec3 alb = clamp(c / (dot(around, vec3(0.33)) + 0.012) * 0.32, vec3(0.015), vec3(0.9));
    float ao = 1.0;
    for (int i = 0; i < 6; i++) {
        if (Q[i * 2].w <= 0.0) continue;
        vec3 q = p - Q[i * 2].xyz;
        vec4 b = Q[i * 2 + 1];
        float s = sin(b.w), k = cos(b.w);
        vec2 g = vec2(q.x * k - q.z * s, q.x * s + q.z * k);
        vec2 o = abs(g) - b.xy + 0.012;
        float e = length(max(o, 0.0)) + min(max(o.x, o.y), 0.0) - 0.012;
        float h = b.z * 0.7 + 0.01, near = 1.0 - clamp(max(e, 0.0) / h, 0.0, 1.0);
        ao *= 1.0 - (0.62 * near * near * near + 0.16 * smoothstep(0.012, 0.0, e)) * smoothstep(0.05, 0.0, abs(q.y)) * smoothstep(0.35, 0.85, n.y);
    }
    if (hand) ao *= mix(1.0, litCapAO(p + n * 0.002, n, -9.0), 0.75);
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 4; i++) {
        if (NearCol[i].r + NearCol[i].g + NearCol[i].b <= 0.0) continue;
        vec3 v = Near[i].xyz - p;
        float dist = length(v), R = Near[i].w;
        vec3 dir = v / max(dist, 1e-4);
        float nl = max(dot(n, dir), 0.0);
        if (nl <= 0.0) continue;
        sum += NearCol[i].rgb * (R * R / (R * R + dist * dist)) * nl * litCapShadow(p + n * 0.002, dir, dist, R, -9.0);
    }
    c = c * ao + alb * sum * 9.0;
    vec3 o = pow(max(c, 0.0), vec3(1.0 / 2.2));
    fragColor = vec4(o + (smIgn(gl_FragCoord.xy) - 0.5) / 255.0, 1.0);
}
