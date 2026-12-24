#version 330
#extension GL_ARB_separate_shader_objects : require

#include <newyearcountdown:cg_smoke.glsl>

uniform sampler2D SceneDepth;

layout(location = 0) in vec3 vRel;
layout(location = 1) in vec3 vNormal;
layout(location = 2) in vec4 vLight;
layout(location = 3) flat in mat4 invProj;
layout(location = 0) out vec4 fragColor;

void main() {
    float dz = texelFetch(SceneDepth, ivec2(gl_FragCoord.xy), 0).r;
    float dist = length(vRel);
    float soft = 1.0;
    if (dz > 0.0) {
        vec2 uv = gl_FragCoord.xy / vec2(textureSize(SceneDepth, 0));
        soft = clamp((length(smRel(uv, dz, invProj)) - dist) / 0.012, 0.0, 1.0);
    }
    // 비스듬한 막은 짙어지되, 막의 두께와 접힌 결의 굵기보다 가늘어질 수는 없다
    float nv = abs(dot(normalize(vNormal), vRel / dist));
    float t = vLight.a / sqrt(nv * nv + 0.09);
    t = t / (1.0 + 0.55 * t) * soft * smoothstep(0.03, 0.12, dist);
    fragColor = vec4(vLight.rgb / SigT[0].g * t, t);
}
