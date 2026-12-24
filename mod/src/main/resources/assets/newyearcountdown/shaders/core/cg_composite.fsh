#version 330
#extension GL_ARB_separate_shader_objects : require

// 마지막 합성 (선형 값에서): 아지랑이로 휜 배경 → 시가·손 → 연기 → 번짐. 작은 연기 그림은 깊이가 비슷한 칸에서 키운다.
#include <newyearcountdown:cg_smoke.glsl>

uniform sampler2D Scene;
uniform sampler2D SceneDepth;
uniform sampler2D SmokeL;
uniform sampler2D SmokeT;
uniform sampler2D Haze;
uniform sampler2D Sheet;
uniform sampler2D Bloom;
uniform sampler2D BlueNoise;

layout(location = 0) in vec2 texCoord;
layout(location = 1) flat in mat4 invProj;
layout(location = 0) out vec4 fragColor;

vec3 toLin(vec3 c) {
    return pow(max(c, 0.0), vec3(2.2));
}

/** 선형 빛 → 화면 값. 밝은 산란이 하얗게 잘리지 않게 끝을 누른다. */
vec3 shoulder(vec3 c) {
    float mx = max(c.r, max(c.g, c.b));
    if (mx > 0.9) c *= mix(1.0, (0.9 + 0.35 * (1.0 - exp(-(mx - 0.9) / 0.9))) / mx, 0.85);
    vec3 o = pow(max(c, 0.0), vec3(1.0 / 2.2));
    return mix(o, 1.0 - exp(-o * 1.35) * 0.96, smoothstep(0.8, 1.6, o));
}

void main() {
    ivec2 px = ivec2(gl_FragCoord.xy);
    ivec2 full = textureSize(Scene, 0), lowSz = textureSize(SmokeL, 0);
    float dz = texelFetch(SceneDepth, px, 0).r;
    float dist = dz <= 0.0 ? 1e4 : length(smRel(texCoord, dz, invProj));

    // 깊이 인지 업샘플
    // (3×3 이차 B-스플라인: 광선마다 어긋난 알갱이가 눈에 띄지 않게 고른다)
    vec2 lp = texCoord * vec2(lowSz);
    ivec2 b = ivec2(floor(lp));
    vec2 f = lp - vec2(b);
    vec3 fx = vec3(0.5 * (1.0 - f.x) * (1.0 - f.x), 0.0, 0.5 * f.x * f.x), fy = vec3(0.5 * (1.0 - f.y) * (1.0 - f.y), 0.0, 0.5 * f.y * f.y);
    fx.y = 1.0 - fx.x - fx.z;
    fy.y = 1.0 - fy.x - fy.z;
    vec3 L = vec3(0.0), T = vec3(0.0);
    float md = 0.0, ws = 0.0;
    for (int i = 0; i < 9; i++) {
        ivec2 o = ivec2(i % 3, i / 3);
        ivec2 q = clamp(b + o - 1, ivec2(0), lowSz - 1);
        vec4 l = texelFetch(SmokeL, q, 0), t = texelFetch(SmokeT, q, 0);
        float w = fx[o.x] * fy[o.y] + 1e-4;
        w /= 1e-3 + abs(min(l.a, 200.0) - min(dist, 200.0)) / min(dist, 200.0);
        L += l.rgb * w;
        T += t.rgb * w;
        md += t.a * w;
        ws += w;
    }
    L /= ws;
    T /= ws;

    // 뜨거운 공기: 굴절률 기울기만큼 배경을 민다. 앞에 있는 물건은 끌어오지 않는다
    vec2 bend = texture(Haze, texCoord).xy;
    vec2 off = clamp(-bend * 0.0009, vec2(-0.02), vec2(0.02));
    vec2 suv = texCoord + off;
    if (dot(off, off) > 1e-9) {
        float d2 = texture(SceneDepth, suv).r;
        if (d2 > dz * 1.02 && dz > 0.0) {
            suv = texCoord;
        }
    }
    vec3 raw = dot(off, off) > 1e-9 ? texture(Scene, suv).rgb : texelFetch(Scene, px, 0).rgb;
    vec3 c = toLin(raw);

    // 얇은 막: rgb = 산란 × 깊이, a = 광학 깊이 (순서 없이 더해 둔 것)
    vec4 sh = texelFetch(Sheet, px, 0);
    if (sh.a > 1e-5) {
        float tr = exp(-sh.a);
        c = c * exp(-sh.a * vec3(0.82, 1.0, 1.22)) + sh.rgb / sh.a * (1.0 - tr);
    }
    c = c * T + L;
    c += texture(Bloom, texCoord).rgb * 0.7;
    bool same = sh.a <= 1e-5 && T.g > 0.9999 && smLuma(L) < 1e-5 && dot(off, off) <= 1e-9;
    // 어깨는 연기와 빛에만 든다. 비쳐 보이는 배경은 비치는 만큼 원래 밝기를 되찾아, 옅은 연기의 가장자리가 눈이나 하늘에 드러나지 않는다
    vec3 o = shoulder(c) + (raw - shoulder(toLin(raw))) * clamp(T * exp(-sh.a), 0.0, 1.0);
    if (same) {
        o = max(raw, o);
    } else {
        o += (texelFetch(BlueNoise, px & 127, 0).r - 0.5) / 255.0;
    }
    fragColor = vec4(o, 1.0);

    if (Counts.w == 1) fragColor.rgb = vec3(1.0 - T.g);
    if (Counts.w == 2) fragColor.rgb = L;
    if (Counts.w == 3) fragColor.rgb = vec3(abs(bend) * 0.01, 0.0);
}
