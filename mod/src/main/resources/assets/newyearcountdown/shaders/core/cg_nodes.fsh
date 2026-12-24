#version 330
#extension GL_ARB_separate_shader_objects : require

#include <newyearcountdown:cg_nodes.glsl>

uniform sampler2D Node;
uniform sampler2D NodeV;
uniform sampler2D Vel0;
uniform sampler2D Vel1;
uniform sampler2D Vel2;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 outP;
layout(location = 1) out vec4 outV;

vec3 velAt(vec3 p, out float fine) {
    vec3 v = cgSample(Vel0, GSz[0], ndCell(0, p)).xyz;
    vec3 c = ndCell(1, p);
    fine = 0.0;
    float w = ndInner(1, c);
    if (w > 0.0) {
        v = mix(v, cgSample(Vel1, GSz[1], c).xyz, w);
        fine = 0.5 * w;
    }
    c = ndCell(2, p);
    w = ndInner(2, c);
    if (w > 0.0) {
        v = mix(v, cgSample(Vel2, GSz[2], c).xyz, w);
        fine = mix(fine, 1.0, w);
    }
    return v;
}

// 격자보다 작은 소용돌이: 서로 어긋난 사인파의 회전이라 발산이 없다
vec3 eddies(vec3 p, float t) {
    vec3 a = vec3(0.0);
    float f = 8.0, g = 1.0;
    for (int i = 0; i < 3; i++) {
        vec3 q = p * f + vec3(1.7, 9.2, 4.1) * float(i) + vec3(0.31, 0.47, -0.39) * t * f * 0.35;
        a += g * vec3(cos(q.y + 1.3 * sin(q.z * 0.7)) - sin(q.z + 1.1 * cos(q.x * 0.6)), cos(q.z + 1.2 * sin(q.x * 0.8)) - sin(q.x + 1.4 * cos(q.y * 0.7)),
                cos(q.x + 1.3 * sin(q.y * 0.9)) - sin(q.y + 1.2 * cos(q.z * 0.5)));
        f *= 2.1;
        g *= 0.5;
    }
    return a;
}

void main() {
    ivec2 px = ivec2(gl_FragCoord.xy);
    int em = px.y / Ring.y, st = px.y % Ring.y;
    int ageI = (Ring.z - px.x + Ring.x) % Ring.x;
    float dt = Step.x;
    outP = outV = vec4(0.0);
    if (EmV[em].w > 0.5) {
        return;
    }
    if (ageI == 0) {
        float a = 6.2831853 * float(st) / float(Ring.y);
        vec3 dir = EmX[em].xyz * cos(a) + EmY[em].xyz * sin(a);
        // 고른 고리는 너무 매끈하다: 불 테두리의 고르지 않은 자리마다 연기량이 천천히 달라진다
        // (몇 군데의 가는 가닥에 몰리고 가닥마다 저마다 짙어졌다 옅어진다)
        float w1 = 0.5 + 0.5 * sin(a * 2.0 + Step.y * 0.47 + 1.3 * sin(Step.y * 0.21)), w2 = 0.5 + 0.5 * sin(a * 3.0 - Step.y * 0.33 + 1.0), w3 = 0.5 + 0.5 * sin(a * 7.0 + Step.y * 0.8);
        float un = EmV[em].w > 0.1 ? 0.6 + 0.4 * w2 : 0.06 + 2.2 * w1 * w1 * w2 * w2 * (0.5 + 0.8 * w3) + 0.25 * w3 * w3 * w1;
        float r = EmP[em].w;
        if (EmV[em].w > 0.1) {
            // 입김: 고리가 거칠게 일그러져 나온다
            float t = Step.y * 31.0 + float(em) * 5.3;
            r *= 1.0 + 0.35 * sin(a * 3.0 + t) + 0.25 * sin(a * 7.0 - t * 1.7) + 0.2 * sin(a * 12.0 + t * 2.9);
        }
        outP = vec4(EmP[em].xyz + dir * r, EmX[em].w * un);
        outV = vec4(EmV[em].xyz + vec3(0.0, EmY[em].w, 0.0), 0.0);
        return;
    }
    vec4 p = texelFetch(Node, px, 0);
    p.xyz -= Rebase.xyz;
    if (p.a <= 0.0) {
        return;
    }
    float age = float(ageI) / 60.0, fine, f2;
    vec3 v0 = velAt(p.xyz, fine);
    vec3 v = velAt(p.xyz + 0.5 * dt * v0, f2);
    // 끝에서 갓 나온 연기는 처음 빠르기를 잠깐 지닌다
    vec3 keep = texelFetch(NodeV, px, 0).xyz;
    v = mix(v, keep, exp(-age * 14.0) * 0.8);
    float rough = EmV[em].w > 0.1 ? 1.0 : 0.0;
    v += eddies(p.xyz, Step.y) * (0.045 * length(v) * rough + 0.004 + 0.045 * smoothstep(0.5, 3.0, age) + 0.20 * length(v) * smoothstep(0.15, 1.0, age)) * (1.0 - 0.5 * fine);
    p.xyz += dt * v;
    // 연기의 퍼짐: 이웃 가닥 쪽으로 조금씩 당겨져 날카롭게 구겨진 자리가 펴진다
    ivec2 up = ivec2(px.x, em * Ring.y + (st + 1) % Ring.y), dn = ivec2(px.x, em * Ring.y + (st + Ring.y - 1) % Ring.y);
    vec4 a = texelFetch(Node, up, 0), b = texelFetch(Node, dn, 0);
    vec3 pull = vec3(0.0);
    if (a.a > 0.0 && b.a > 0.0) {
        pull += ((a.xyz + b.xyz) * 0.5 - Rebase.xyz - (p.xyz - dt * v)) * 0.10;
    }
    if (ageI > 2 && ageI < Ring.x - 2) {
        vec4 c = texelFetch(Node, ivec2((px.x + 1) % Ring.x, px.y), 0), d = texelFetch(Node, ivec2((px.x + Ring.x - 1) % Ring.x, px.y), 0);
        if (c.a > 0.0 && d.a > 0.0) {
            pull += ((c.xyz + d.xyz) * 0.5 - Rebase.xyz - (p.xyz - dt * v)) * 0.10;
        }
    }
    float pl = length(pull);
    p.xyz += pull * min(1.0, 0.004 / max(pl, 1e-6));
    p.a *= exp(-dt * ndRate(age));
    outP = p;
    outV = vec4(v, 0.0);
}
