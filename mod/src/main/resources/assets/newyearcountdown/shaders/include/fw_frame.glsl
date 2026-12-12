#ifndef NEWYEARCOUNTDOWN_FW_FRAME_GLSL
#define NEWYEARCOUNTDOWN_FW_FRAME_GLSL

// 불꽃 후처리 공용: 프레임 정보, 화면 깊이 → 위치 되살리기, 블록 격자 광선 추적.
// 좌표는 모두 "카메라 기준 세계 좌표"(세계 좌표 - 카메라 위치). 정밀도를 위해 카메라의 블록 좌표와
// 그 안의 소수 부분을 따로 받는다.

layout(std140) uniform FwFrame {
    mat4 InvViewRot;      // 시선 공간 → 카메라 기준 세계 방향
    vec4 CamFrac;         // xyz = 카메라 위치 - CamBlock, w = 시각(초)
    ivec4 CamBlock;       // xyz = 카메라 블록 좌표, w = 품질 단계
    ivec4 GridOrigin;     // xyz = 블록 격자 창의 최소 모서리(세계), w = 1 이면 격자 사용
    ivec4 WaterOrigin;    // xy = 수면 지도 창의 최소 모서리(세계 x, z), z = 1 이면 반사, w = 반사 가림 추적(1)
    vec4 Water;           // x = 반사면 높이(카메라 기준), y = 반사 세기, z = 물결 세기, w = 1 이면 수면 지도 있음
    vec4 Post;            // x = 노출, y = 블룸 세기, z = 조명 세기, w = 하늘 물들이기 세기
    ivec4 Counts;         // x = 빛 수, y = 그림자 광선 수, z = 광선 최대 걸음, w = 격자 밖 그림자(1000 배)
    vec4 LightPos[16];    // xyz = 카메라 기준 위치, w = 빛이 닿는 거리의 기준
    vec4 LightCol[16];    // rgb = 색 × 세기, w = 그림자 자리(0..3)
    vec4 ShadowPos[4];    // 그림자 광선을 쏠 곳(카메라 기준)
    vec4 ShadowPrev[4];   // xyz = 그 자리의 바로 전 과녁, w = 그 그림자를 겹쳐 그릴 몫(1 → 0, 과녁이 바뀐 직후만)
};

const ivec3 FW_GRID = ivec3(128, 64, 128);

// 화면 uv 와 장치 깊이 → 카메라 기준 세계 위치
vec3 fwRelPos(vec2 uv, float depth, mat4 invProj) {
#ifdef RENDERPEARL_DEPTH_IS_ZERO_TO_ONE
    float z = depth;
#else
    float z = depth * 2.0 - 1.0;
#endif
    vec4 v = invProj * vec4(uv * 2.0 - 1.0, z, 1.0);
    return (InvViewRot * vec4(v.xyz / v.w, 0.0)).xyz;
}

// 격자 창 안의 칸(0..127, 0..63, 0..127)이 빛을 가리는 블록인지
bool fwSolid(sampler2D vox, ivec3 local) {
    ivec3 w = local + GridOrigin.xyz;
    int tx = w.x & 127;
    int tz = w.z & 127;
    int ty = w.y & 63;
    int v = int(texelFetch(vox, ivec2(tx, tz + 128 * (ty >> 3)), 0).r * 255.0 + 0.5);
    return ((v >> (ty & 7)) & 1) != 0;
}

// 카메라 기준 위치 → 격자 창 안 좌표
vec3 fwGridPos(vec3 rel) {
    return rel + vec3(CamBlock.xyz - GridOrigin.xyz) + CamFrac.xyz;
}

bool fwInGrid(vec3 g) {
    return all(greaterThanEqual(g, vec3(0.0))) && all(lessThan(g, vec3(FW_GRID)));
}

// 격자 좌표 g 에서 dir 방향으로 블록을 하나씩 건너며(DDA) 가리는 블록을 찾는다.
// 1 = 빛이 닿음(창 밖으로 나감), 0 = 가려짐.
// 빛까지의 거리 maxT 를 넘어서면(빛 뒤의 블록은 가리지 않는다) 밝음으로 끝낸다.
float fwTraceTo(sampler2D vox, vec3 g, vec3 dir, int maxSteps, float maxT) {
    ivec3 cell = ivec3(floor(g));
    vec3 sd = mix(dir, vec3(1e-6), lessThan(abs(dir), vec3(1e-6)));
    ivec3 stp = ivec3(sign(sd));
    vec3 tMax = (vec3(cell) + step(0.0, sd) - g) / sd;
    vec3 tDelta = abs(1.0 / sd);
    for (int i = 0; i < maxSteps; i++) {
        if (any(lessThan(cell, ivec3(0))) || any(greaterThanEqual(cell, FW_GRID))) {
            return 1.0;
        }
        if (fwSolid(vox, cell)) {
            return 0.0;
        }
        if (min(tMax.x, min(tMax.y, tMax.z)) > maxT) {
            return 1.0;
        }
        if (tMax.x < tMax.y) {
            if (tMax.x < tMax.z) {
                cell.x += stp.x;
                tMax.x += tDelta.x;
            } else {
                cell.z += stp.z;
                tMax.z += tDelta.z;
            }
        } else {
            if (tMax.y < tMax.z) {
                cell.y += stp.y;
                tMax.y += tDelta.y;
            } else {
                cell.z += stp.z;
                tMax.z += tDelta.z;
            }
        }
    }
    return 1.0;
}

float fwTrace(sampler2D vox, vec3 g, vec3 dir, int maxSteps) {
    return fwTraceTo(vox, g, dir, maxSteps, 1e9);
}

float fwLuma(vec3 c) {
    return dot(c, vec3(0.2126, 0.7152, 0.0722));
}

float fwHash(vec2 p) {
    return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453);
}

#endif
