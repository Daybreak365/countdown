#version 330
#extension GL_ARB_separate_shader_objects : require

// 종이 밴드. Q[0] 감긴 반지름, 가운데 s, 폭, 벗겨진 정도(0 감김 → 1 펴짐)
// Q[1] 풀리는 자리의 각, 겹침 길이(라디안), 두께, 밴드 씨앗
#include <minecraft:projection.glsl>
#include <newyearcountdown:cg_lit.glsl>

layout(location = 0) out vec3 vP;
layout(location = 1) out vec3 vN;
layout(location = 2) out vec4 vC;
layout(location = 3) out vec3 vT;

const ivec2 QUAD[6] = ivec2[6](ivec2(0, 0), ivec2(1, 0), ivec2(1, 1), ivec2(0, 0), ivec2(1, 1), ivec2(0, 1));
const int NU = 72, NV = 8;

vec3 at(float u, float v, float h, out vec3 n) {
    // u 0~1 은 띠의 길이 방향. 왼쪽 끝(풀 붙인 겹침)부터 곡률이 풀린다
    float R = Q[0].x + 0.09 + h, open = Q[0].w;
    float total = 6.2831853 + Q[1].y;
    float a0 = Q[1].x + u * total;
    // 겹친 끝은 한 겹 위로
    float over = smoothstep(1.0 - 0.9 * Q[1].y / total, 1.0 - 0.55 * Q[1].y / total, u) * Q[1].z * 1.3;
    float free_ = smoothstep(0.0, 1.0, clamp(open * 2.2 - (1.0 - u) * 1.2, 0.0, 1.0));     // 이 자리가 떨어져 나온 정도
    float r = R + over;
    vec3 p = vec3(Q[0].y, cos(a0) * r, sin(a0) * r);
    n = vec3(0.0, cos(a0), sin(a0));
    if (open > 0.0) {
        // 떨어진 자리부터는 접선 쪽으로 펴진 완만한 호
        float uc = clamp(1.0 - open * 1.3, 0.0, 1.0);
        if (u > uc) {
            float ac = Q[1].x + uc * total, L = (u - uc) * total * R, rr = R * mix(1.4, 5.0, open);
            float b = L / rr;
            vec3 pc = vec3(Q[0].y, cos(ac) * R, sin(ac) * R), nn = vec3(0.0, cos(ac), sin(ac)), tt = vec3(0.0, -sin(ac), cos(ac));
            p = pc + tt * sin(b) * rr - nn * (1.0 - cos(b)) * rr * 0.6 + nn * (0.5 * L * open * 0.35 + h + over * 0.0);
            n = normalize(nn * cos(b) + tt * sin(b) * 0.6);
        }
    }
    p.x += v * Q[0].z * 0.5;
    return p;
}

void main() {
    int quad = gl_VertexIndex / 6;
    ivec2 q = QUAD[gl_VertexIndex % 6];
    int layer = quad / (NU * NV);      // 0 겉, 1 안, 2~3 위아래 테두리
    quad -= layer * NU * NV;
    float u = float(quad % NU + q.x) / float(NU), v;
    vec3 n, p;
    if (layer < 2) {
        v = float(quad / NU + q.y) / float(NV) * 2.0 - 1.0;
        p = at(u, v, layer == 0 ? Q[1].z : 0.0, n);
        if (layer == 1) n = -n;
    } else {
        v = layer == 2 ? -1.0 : 1.0;
        vec3 m;
        p = at(u, v, (quad / NU == 0 && q.y == 1) ? Q[1].z : 0.0, m);
        n = vec3(v, 0.0, 0.0);
    }
    vec3 n2;
    vec3 t = at(min(u + 0.004, 1.0), v, 0.0, n2) - at(max(u - 0.004, 0.0), v, 0.0, n2);
    vP = (Model * vec4(p, 1.0)).xyz;
    vN = mat3(Model) * n;
    vT = mat3(Model) * t;
    vC = vec4(u, v * 0.5 + 0.5, layer == 0 ? 1.0 : 0.0, 0.0);
    gl_Position = ProjMat * vec4(transpose(mat3(InvViewRot)) * vP, 1.0);
}
