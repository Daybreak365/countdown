#version 330
#extension GL_ARB_separate_shader_objects : require

// 시가의 겉과 양 끝을 정점 번호만으로 만든다: 머리 단면(고리 10) + 옆면 + 발 단면(고리 16).
#include <minecraft:projection.glsl>
#include <newyearcountdown:cg_lit.glsl>
#include <newyearcountdown:cg_cigar.glsl>

layout(location = 0) out vec3 vP;
layout(location = 1) out vec3 vN;
layout(location = 2) out vec4 vC;         // s, 둘레 각의 cos·sin, 단면 반지름 몫
layout(location = 3) out vec4 vK;         // 어느 면(0 머리, 1 옆, 2 발), 반지름, 0, 0

const ivec2 QUAD[6] = ivec2[6](ivec2(0, 0), ivec2(1, 0), ivec2(1, 1), ivec2(0, 0), ivec2(1, 1), ivec2(0, 1));
const int HEAD = 10, FOOT = 16;

float hash(float n) {
    return fract(sin(n * 127.1 + Q[2].x * 311.7) * 43758.5453);
}

vec3 surf(int i, float th, out float s, out float rr, out float face) {
    int NX = int(Q[9].x);
    float head = max(Q[0].z, Q[6].w), end = Q[0].w;
    float c = cos(th), sn = sin(th);
    float R;
    vec3 o;
    if (i <= HEAD) {
        face = 0.0;
        s = head;
        rr = float(i) / float(HEAD);
        R = cgProfile(max(head, 0.02));
        float dent = Q[6].w > 0.0 ? 0.9 * (litNoise(vec3(c, sn, 0.3) * rr * 5.0 + Q[2].xyz * 40.0) - 0.5) * smoothstep(0.0, 0.5, rr) : -0.35 * (1.0 - rr * rr) * step(0.01, Q[0].z);
        o = vec3(s - dent, vec2(c, sn) * R * rr);
        R *= rr;
    } else if (i >= HEAD + NX) {
        face = 2.0;
        rr = 1.0 - float(i - HEAD - NX) / float(FOOT);
        s = end;
        R = cgProfile(end);
        vec4 b = cgBurn(min(end, Q[3].x + 1.0), th, 1.0);
        float lit = Q[3].z;
        // 불붙은 끝은 가운데가 솟은 거친 원뿔, 붙이기 전에는 살짝 들어간 평면
        float bare = 1.0 - smoothstep(1.0, 7.0, Q[3].y - Q[3].x);
        float cone = mix(1.4, 4.2, bare) * (1.0 - rr * rr) * (1.0 - Q[7].z);
        float nz = litNoise(vec3(c * rr * 3.1, sn * rr * 3.1, Q[2].x * 9.0)) + 0.5 * litNoise(vec3(c * rr * 7.7, sn * rr * 7.7, Q[2].y * 9.0)) - 0.75;
        float up = mix(-0.15 * (1.0 - rr), cone + nz * 1.9 * smoothstep(1.0, 0.7, rr), lit);
        o = vec3(end + up, vec2(c, sn) * R * rr * mix(1.0, 0.985, lit));
        R *= rr;
        s = end + up * 0.3;
        // 옆면과 이어지게 같은 굴곡
    } else {
        face = 1.0;
        float t = float(i - HEAD) / float(NX);
        s = mix(head, end, t);
        rr = 1.0;
        R = cgProfile(s);
        o = vec3(s, vec2(c, sn) * R);
    }
    if (rr > 0.0) {
        // 타원 단면 + 울퉁불퉁함
        float k = rr;
        float edge = smoothstep(0.0, 6.0, s - 0.0);
        float d = cgLumps(s, th) * edge * k;
        vec4 b = cgBurn(s, th, 0.0);
        float ash = b.g * Q[3].z;
        vec4 at = textureLod(AshTex, vec2(s / 40.0 + Q[2].x, th / 6.2831853), 1.5);
        d += ash * ((at.g - 0.52) * 1.9 * Q[5].w - 0.28 + 0.35 * (at.a - 0.5)) * k;
        // 숯 띠는 살짝 부풀고 갈라진다
        d += b.b * (1.0 - ash) * 0.16 * k;
        // 눌린 자국과 비벼 끈 끝
        d -= Q[7].y * exp(-pow((s - Q[0].z - 7.0) / 5.0, 2.0)) * 0.7 * abs(sn) * k;
        float crush = Q[7].z * smoothstep(16.0, 0.0, end - s);
        d += crush * (litNoise(vec3(s * 0.35, c * 2.2, sn * 2.2)) - 0.62) * 5.0 * k;
        vec2 dir = vec2(c, sn);
        o.yz += dir * d;
        o.y *= 1.0 - Q[2].w;
        o.z *= 1.0 + Q[2].w * 0.6;
        // 재 기둥은 무게로 조금 처진다
        float sag = max(s - Q[3].x, 0.0) * Q[3].z;
        o.yz += Q[8].yz * sag * sag * 0.0011;
    }
    return o;
}

void main() {
    int NX = int(Q[9].x), NT = int(Q[9].y);
    int quad = gl_VertexIndex / 6;
    ivec2 q = QUAD[gl_VertexIndex % 6];
    int i = quad / NT + q.x, j = quad % NT + q.y;
    float th = 6.2831853 * float(j) / float(NT);
    float s, rr, face, s1, r1, f1;
    vec3 o = surf(i, th, s, rr, face);
    float dt = 6.2831853 / float(NT);
    int last = HEAD + NX + FOOT;
    vec3 a = surf(max(i - 1, 0), th, s1, r1, f1), b = surf(min(i + 1, last), th, s1, r1, f1);
    vec3 c = surf(i, th - dt, s1, r1, f1), d = surf(i, th + dt, s1, r1, f1);
    vec3 n = cross(d - c, b - a);
    if (dot(n, n) < 1e-8) n = vec3(i <= HEAD ? -1.0 : 1.0, 0.0, 0.0);
    n = normalize(n);
    // 단면의 모서리는 날카롭게
    if (i == HEAD && q.x == 1 && Q[0].z > 0.01) n = vec3(-1.0, 0.0, 0.0);
    vP = (Model * vec4(o, 1.0)).xyz;
    vN = normalize(mat3(Model) * n);
    float bandS = s;
    vC = vec4(s, cos(th), sin(th), rr);
    float side = quad / NT < HEAD ? 0.0 : quad / NT >= HEAD + NX ? 2.0 : 1.0;
    vK = vec4(side, cgProfile(max(s, 0.05)), 0.0, 0.0);
    gl_Position = ProjMat * vec4(transpose(mat3(InvViewRot)) * vP, 1.0);
}
