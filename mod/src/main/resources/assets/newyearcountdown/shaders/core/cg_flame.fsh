#version 330
#extension GL_ARB_separate_shader_objects : require

// 불꽃: 상자 안을 걸으며 타는 가스의 빛을 쌓는다. 바깥은 푸른 반응층, 안쪽 위는 달아오른 그을음(노랑·주황), 심지 둘레는 어둡다.
#include <newyearcountdown:cg_lit.glsl>

layout(location = 0) in vec3 vP;
layout(location = 1) in vec3 vO;
layout(location = 0) out vec4 fragColor;

vec4 gas(vec3 p) {
    float H = Q[0].x, W = Q[0].y, t = Q[1].w;
    float y = p.y / H;
    if (y < -0.1 || y > 1.15) return vec4(0.0);
    // 손의 움직임·바람으로 휘고, 위로 갈수록 일렁인다
    float up = max(y, 0.0);
    p.xz -= Q[1].xz * up * up;
    float n1 = litNoise(vec3(p.x / W * 0.9, y * 2.6 - t * 5.2, p.z / W * 0.9 + Q[2].x)) - 0.5, n2 = litNoise(vec3(p.z / W * 1.7, y * 5.0 - t * 9.0, p.x / W * 1.7 + 7.0)) - 0.5;
    float r = length(p.xz + W * vec2(n1, n2) * (0.9 * up * up + 0.10));
    if (Q[0].z < 0.5) {
        // 부드러운 불: 아래가 둥글고 위로 뾰족한 물방울
        float shape = W * (sqrt(clamp(y * 5.0 + 0.25, 0.0, 1.0))) * pow(clamp(1.02 - y + n1 * 0.18, 0.0, 1.0), 0.72);
        float d = (r - shape) / W;
        float in_ = smoothstep(0.10, -0.35, d);
        float soot = in_ * smoothstep(0.10, 0.38, y) * smoothstep(1.08, 0.55, y);
        float shell = exp(-d * d / 0.020) * smoothstep(0.62, 0.05, y);
        float dark = in_ * smoothstep(0.30, 0.05, y);
        vec3 c = mix(vec3(1.0, 0.34, 0.055), vec3(1.0, 0.66, 0.24), in_ * smoothstep(0.95, 0.35, y)) * soot * 17.0;
        c += vec3(0.05, 0.16, 1.0) * shell * 2.6;
        c += vec3(0.02, 0.03, 0.10) * dark;
        return vec4(c, soot * 0.9 + shell * 0.10);
    }
    // 토치: 곧고 가는 푸른 심, 둘레의 옅은 보랏빛
    float rr = r / W, core = exp(-pow(rr / (0.42 * (1.0 - 0.75 * y) + 0.02), 2.0)) * smoothstep(1.0, 0.45, y), hull = exp(-pow(rr / (0.9 * (1.0 - 0.45 * y)), 2.0)) * smoothstep(1.1, 0.5, y);
    float sh = 0.85 + 0.15 * sin(y * 46.0 - t * 60.0);
    return vec4(vec3(0.35, 0.62, 1.0) * core * 20.0 * sh + vec3(0.10, 0.17, 1.0) * hull * 3.2 + vec3(1.0, 0.35, 0.08) * hull * smoothstep(0.6, 1.0, y) * 1.2, core * 0.5);
}

void main() {
    if (litHidden(vP, gl_FragCoord, Q[9].zw)) discard;
    vec3 ro = (inverse(Model) * vec4(0.0, 0.0, 0.0, 1.0)).xyz, rd = normalize(vO - ro);
    float w = Q[0].y * 1.6 + length(Q[1].xz);
    vec3 lo = vec3(-w, -0.12 * Q[0].x, -w), hi = vec3(w, 1.13 * Q[0].x, w);
    vec3 inv = 1.0 / (rd + vec3(1e-7)), t0 = (lo - ro) * inv, t1 = (hi - ro) * inv, mn = min(t0, t1), mx = max(t0, t1);
    float a = max(max(mn.x, mn.y), max(mn.z, 0.0)), b = min(mx.x, min(mx.y, mx.z));
    if (b <= a) discard;
    const int N = 36;
    float ds = (b - a) / float(N), T = 1.0;
    vec3 c = vec3(0.0);
    for (int i = 0; i < N; i++) {
        vec4 g = gas(ro + rd * (a + (float(i) + 0.5) * ds));
        float k = ds / Q[0].y;
        c += T * g.rgb * k * Q[0].w;
        T *= exp(-g.a * k * 0.9);
    }
    // 보이는 면은 뒤쪽 한 겹만 (상자는 뒷면만 그린다)
    float al = clamp(max(c.r, max(c.g, c.b)) * 0.55, 0.0, 1.0);
    if (al < 0.003) discard;
    fragColor = vec4(c * 0.9, al);
}
