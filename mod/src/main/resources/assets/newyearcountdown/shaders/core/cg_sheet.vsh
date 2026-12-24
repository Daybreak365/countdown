#version 330
#extension GL_ARB_separate_shader_objects : require

// 연기 막을 삼각형으로 편다. 막이 늘어난 만큼 옅어지고(질량 보존) 비스듬히 볼수록 짙다.
#include <minecraft:projection.glsl>
#include <newyearcountdown:cg_nodes.glsl>
#include <newyearcountdown:cg_smoke.glsl>

uniform sampler2D Node;
uniform sampler2D NodeV;
uniform sampler2D Light0;
uniform sampler2D Light1;

layout(location = 0) out vec3 vRel;
layout(location = 1) out vec3 vNormal;
layout(location = 2) out vec4 vLight;     // rgb = 산란해 올 빛, a = 광학 두께
layout(location = 3) flat out mat4 invProj;

const ivec2 QUAD[6] = ivec2[6](ivec2(0, 0), ivec2(1, 0), ivec2(1, 1), ivec2(0, 0), ivec2(1, 1), ivec2(0, 1));

vec4 node(int age, int em, int s) {
    age = clamp(age, 0, Ring.x - 1);
    s = (s + Ring.y) % Ring.y;
    ivec2 px = ivec2((Ring.z - age + Ring.x) % Ring.x, em * Ring.y + s);
    vec4 p = texelFetch(Node, px, 0);
    if (age == 0) {
        float a = 6.2831853 * float(s) / float(Ring.y);
        p.xyz = EmP[em].xyz + (EmX[em].xyz * cos(a) + EmY[em].xyz * sin(a)) * EmP[em].w;
    } else {
        p.xyz += texelFetch(NodeV, px, 0).xyz * Step.w;
    }
    return p;
}

void main() {
    int quad = gl_VertexIndex / 6;
    ivec2 q = QUAD[gl_VertexIndex % 6];
    int perEm = (Ring.x - 2) * Ring.y;
    int em = quad / perEm;
    quad -= em * perEm;
    int age = quad / Ring.y + q.x, s = quad % Ring.y + q.y;
    vec4 p = node(age, em, s);
    vRel = vNormal = vec3(0.0);
    invProj = inverse(ProjMat);
    vLight = vec4(0.0);
    gl_Position = vec4(-4.0, -4.0, 0.0, 1.0);
    // 네모의 네 점 가운데 하나라도 비었거나 너무 벌어졌으면 그리지 않는다
    int a0 = quad / Ring.y, s0 = quad % Ring.y;
    vec4 q0 = node(a0, em, s0), q1 = node(a0 + 1, em, s0), q2 = node(a0, em, s0 + 1), q3 = node(a0 + 1, em, s0 + 1);
    if (min(min(q0.a, q1.a), min(q2.a, q3.a)) <= 0.0
            || max(max(distance(q0.xyz, q3.xyz), distance(q1.xyz, q2.xyz)), max(distance(q0.xyz, q1.xyz), distance(q0.xyz, q2.xyz))) > 0.16) {
        return;
    }
    vec4 pa = node(age + 1, em, s), pb = node(max(age - 1, 0), em, s);
    if (pa.a <= 0.0) pa = p;
    if (pb.a <= 0.0) pb = p;
    vec3 da = (pa.xyz - pb.xyz) / (age == 0 ? 1.0 : 2.0);
    vec3 ds = (node(age, em, s + 1).xyz - node(age, em, s - 1).xyz) * 0.5;
    vec3 n = cross(da, ds);
    float area = length(n);
    // 자리는 NodeOrg 기준이다: L0 모서리를 거쳐 카메라 기준으로 바꾼다
    vec3 rel = p.xyz - GOrg[0].xyz + Org[0].xyz;
    float width = length(ds);
    // 가늘게 모인 줄기는 화면 한 점보다 얇아져 점선으로 끊긴다: 졸아든 만큼 눈을 마주 보는 띠로 바꿔 두 점 굵기를 지킨다
    // (진하기는 아래에서 넓이로 나눈다)
    vec3 out_ = (p.xyz - node(age, em, s + Ring.y / 2).xyz) * 0.5;
    float hw = length(out_), need = length(rel) * 1.7 / (ProjMat[1][1] * 540.0);
    if (hw < need) {
        vec3 side = cross(da, rel);
        float sl = length(side);
        if (sl > 1e-9) rel += (side / sl * need * cos(6.2831853 * float(s) / float(Ring.y)) - out_) * (1.0 - hw / need);
    }
    // 아무리 졸아들어도 분자 확산이 만든 굵기와 화면 한 점보다 가늘어지지 않는다
    float fine = max(0.0035 + 0.0006 * sqrt(float(age)), length(rel) * 1.6 / (ProjMat[1][1] * 1080.0));
    float tau = p.a / max(max(area, length(da) * fine), 4e-7);
    tau *= 1.0 - smoothstep(0.028, 0.080, max(width, length(da)));    // 너무 벌어진 막은 끊어진다
    // 갓 피어난 끄트머리는 칼로 자른 듯 끝나지 않고 풀어진다
    float tail = 0.0;
    for (int k = 1; k <= 6; k++) tail += node(age + k, em, s).a > 0.0 ? 1.0 : 0.0;
    tau *= tail / 6.0;
    vec3 c1 = (rel - Org[1].xyz) / Org[1].w;
    vec3 lit = cgSample(Light0, LSize[0], (rel - Org[0].xyz) / (Org[0].w * float(GSize[0].x)) * float(LSize[0].x)).rgb;
    float w1 = ndInner(1, c1);
    if (w1 > 0.0) {
        lit = mix(lit, cgSample(Light1, LSize[1], c1 / float(GSize[1].x) * float(LSize[1].x)).rgb, w1);
    }
    vec3 dir = normalize(rel);
    for (int k = 0; k < 4; k++) {
        vec3 l = Near[k].xyz - rel;
        float R = Near[k].w, q2 = dot(l, l);
        lit += NearCol[k].rgb * (R * R / (R * R + q2)) * smHg(dot(l, dir) * inversesqrt(max(q2, 1e-8)), 0.45) * 0.25;
    }
    vRel = rel;
    vNormal = n / max(area, 1e-9);
    vLight = vec4(lit * SigT[0].rgb * Alb[0].rgb, tau * SigT[0].g);
    gl_Position = ProjMat * vec4(transpose(mat3(InvViewRot)) * rel, 1.0);
}
