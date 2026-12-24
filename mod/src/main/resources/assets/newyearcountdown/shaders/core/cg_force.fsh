#version 330
#extension GL_ARB_separate_shader_objects : require

// 힘과 발생원: 부력, 와도 보존(Fedkiw 외 2001), 바람, 발생원(시가 끝·입·라이터), 움직이는 몸과 손.
#include <newyearcountdown:cg_fluid.glsl>

uniform sampler2D Vel;
uniform sampler2D Den;
uniform sampler2D Curl;
uniform sampler2D Solid;

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 outV;
layout(location = 1) out vec4 outD;

void main() {
    ivec3 c = cgCell(ivec2(gl_FragCoord.xy), Size);
    outV = outD = vec4(0.0);
    if (c.z >= Size.z) {
        return;
    }
    vec4 solid = cgWall(Solid, vec3(c) + 0.5);
    if (solid.r > 0.5) {
        return;
    }
    vec4 v = cgFetch(Vel, Size, c), d = cgFetch(Den, Size, c);
    float h = Cell.x, dt = Cell.y;
    vec3 p = (vec3(c) + 0.5) * h;

    v.w *= exp(-Phys.w * dt);
    d *= exp(-Phys.z * dt);
    d.b *= exp(-1.6 * dt);                     // 수증기는 금방 마른다

    // 뜨거우면 뜨고, 연기 알갱이만큼 조금 가라앉는다
    v.y += dt * (Phys.x * v.w - 0.0025 * min(d.r + d.g, 60.0));

    // 와도 보존: 격자가 뭉갠 작은 소용돌이를 되살린다
    vec4 w = cgFetch(Curl, Size, c);
    vec3 g = vec3(cgFetch(Curl, Size, c + ivec3(1, 0, 0)).w - cgFetch(Curl, Size, c - ivec3(1, 0, 0)).w,
            cgFetch(Curl, Size, c + ivec3(0, 1, 0)).w - cgFetch(Curl, Size, c - ivec3(0, 1, 0)).w,
            cgFetch(Curl, Size, c + ivec3(0, 0, 1)).w - cgFetch(Curl, Size, c - ivec3(0, 0, 1)).w);
    float gl = length(g);
    if (gl > 1e-4) {
        v.xyz += dt * Phys.y * h * cross(g / gl, w.xyz);
    }

    // 바람: 하늘이 트인 칸(solid.g)일수록 바깥 바람을 따라간다
    // 실내 공기도 고요하지 않다: 숨과 난방, 문틈이 만드는 느린 소용돌이(초당 몇 cm)가 곧은 연기 줄기를 흔들어 풀리게 한다
    float open = cgOpen(solid), ta = Cell.z;
    vec3 q = (p + Air.xyz) * 2.6, r2 = (p + Air.xyz) * 7.3;
    vec3 air = vec3(sin(q.y + 0.31 * ta) + cos(q.z * 1.3 - 0.23 * ta), 0.4 * (sin(q.z + 0.27 * ta) + cos(q.x * 1.2 + 0.19 * ta)), sin(q.x * 1.1 - 0.29 * ta) + cos(q.y * 1.4 + 0.33 * ta))
            + 0.8 * vec3(sin(r2.y - 0.9 * ta) + cos(r2.z + 0.7 * ta), 0.0, sin(r2.x + 0.8 * ta) + cos(r2.y * 1.2 + 1.1 * ta));
    v.xyz += (Wind.xyz * open + air * Air.w - v.xyz) * (1.0 - exp(-Wind.w * (0.4 + open) * dt));

    // 발생원
    for (int i = 0; i < Counts.x; i++) {
        float t;
        float r = SrcA[i].w;
        float dist = cgSegment(p, SrcA[i].xyz, SrcB[i].xyz, t);
        if (dist > r * 2.2) {
            continue;
        }
        float k = exp(-2.0 * dist * dist / (r * r));
        vec3 n = cgHash3(vec3(c) + float(Counts.z % 4096) * vec3(0.37, 0.71, 0.13)) - 0.5;
        float puls = 1.0 + SrcD[i].w * n.x * 2.0;
        v.xyz = mix(v.xyz, SrcV[i].xyz * puls + n * length(SrcV[i].xyz) * 0.35, 1.0 - exp(-SrcV[i].w * k * dt));
        v.w += SrcB[i].w * k * dt;
        d.rgb += SrcD[i].rgb * (k * dt * puls);
    }

    // 손·팔·몸: 안쪽 공기는 함께 움직이고 연기는 비켜난다
    for (int i = 0; i < Counts.y; i++) {
        float t;
        float r = CapA[i].w;
        float dist = cgSegment(p, CapA[i].xyz, CapB[i].xyz, t) - r;
        if (dist > h * 1.5) {
            continue;
        }
        float k = 1.0 - smoothstep(-0.5 * h, 1.5 * h, dist);
        v.xyz = mix(v.xyz, CapV[i].xyz, k);
        if (CapB[i].w > 0.5) {
            d *= 1.0 - (1.0 - smoothstep(-h, 0.0, dist));
        }
    }
    float sp = length(v.xyz);
    if (sp > 12.0) {
        v.xyz *= 12.0 / sp;
    }
    outV = v;
    outD = max(d, 0.0);
}
