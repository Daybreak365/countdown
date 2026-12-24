#version 330
#extension GL_ARB_separate_shader_objects : require

// 팔뚝과 소매: 손목에서 팔꿈치 쪽으로 뻗는 관. 좌표는 mm, x = 손목에서 뒤로
// 팔꿈치에서 굽어 어깨까지 이어진다: Q[3] 팔꿈치에서 어깨로 가는 쪽(단위 벡터)과 위팔 길이
// Q[0] 손목 쪽 반지름 둘(가로·세로), 팔꿈치 쪽 반지름, 길이 / Q[1] 스킨의 팔 자리(u0 v0 u1 v1) / Q[2] 소매 시작, 살갗 색
#include <minecraft:projection.glsl>
#include <newyearcountdown:cg_lit.glsl>

layout(location = 0) out vec3 vP;
layout(location = 1) out vec3 vN;
layout(location = 2) out vec4 vC;

const int NX = 96, NT = 56;
const ivec2 QUAD[6] = ivec2[6](ivec2(0, 0), ivec2(1, 0), ivec2(1, 1), ivec2(0, 0), ivec2(1, 1), ivec2(0, 1));

// 뼈대: 아래팔은 곧고, 팔꿈치는 둥글게 돌아 위팔로 간다
vec3 bone(float s, out vec3 t) {
    const float R = 62.0;
    float la = Q[0].w;
    vec3 x = vec3(-1.0, 0.0, 0.0), d = Q[3].xyz, e = x * la;
    if (s < la - R) {
        t = x;
        return x * s;
    }
    if (s > la + R) {
        t = d;
        return e + d * (s - la);
    }
    float u = (s - la + R) / (2.0 * R);
    t = normalize(mix(x, d, u) + vec3(0.0, 1e-4, 0.0));
    return e - x * R * (1.0 - u) * (1.0 - u) + d * R * u * u;
}

vec3 turn(vec3 v, vec3 t) {
    vec3 a = vec3(-1.0, 0.0, 0.0), h = a + t;
    return v - h * dot(h, v) / max(1.0 + dot(a, t), 0.08) + 2.0 * t * dot(a, v);
}

vec3 at(int i, int j, out float s, out float cloth) {
    float t = float(i) / float(NX);
    float all = Q[0].w + Q[3].w;
    s = all * (t * t * 0.55 + t * 0.45);
    float th = 6.2831853 * float(j) / float(NT), k = smoothstep(0.0, Q[0].w, s);
    vec2 r = mix(Q[0].xy, vec2(Q[0].z), k) * mix(0.80, 1.0, smoothstep(0.0, 26.0, s));     // 손목 안쪽으로 파고들어 손과 이어진다
    float c0 = Q[2].x;
    cloth = step(c0, s);
    float d = 0.0;
    if (cloth > 0.5) {
        // 소매: 끝단이 도톰하고, 손목 쪽으로 밀려 접힌 주름이 진다
        float e = s - c0;
        d = 5.5 + 2.2 * exp(-e * e / 60.0) + 1.0 * exp(-(e - 16.0) * (e - 16.0) / 8.0) * -1.0;
        d += (2.6 * sin(e * 0.17 + 2.2 * sin(th + 0.6) + 1.3 * sin(th * 2.0 + 1.0)) + 1.4 * sin(e * 0.39 + 3.0 * sin(th * 1.0 + 2.0))) * smoothstep(8.0, 40.0, e) * (0.65 + 0.35 * cos(th - 1.0));
    } else {
        d = smoothstep(c0, c0 - 1.0, s) * 0.0;
    }
    vec3 tn, c = bone(s, tn);
    return c + turn(vec3(0.0, cos(th) * (r.x + d), sin(th) * (r.y + d)), tn);
}

void main() {
    int quad = gl_VertexIndex / 6;
    ivec2 q = QUAD[gl_VertexIndex % 6];
    int i = quad / NT + q.x, j = quad % NT + q.y;
    float s, c, a, b;
    vec3 p = at(i, j, s, c);
    vec3 n = cross(at(i, j + 1, a, b) - at(i, j - 1, a, b), at(min(i + 1, NX), j, a, b) - at(max(i - 1, 0), j, a, b));
    vP = (Model * vec4(p, 1.0)).xyz;
    vN = -mat3(Model) * n;
    vC = vec4(s, float(j) / float(NT), c, 0.0);
    gl_Position = ProjMat * vec4(transpose(mat3(InvViewRot)) * vP, 1.0);
}
