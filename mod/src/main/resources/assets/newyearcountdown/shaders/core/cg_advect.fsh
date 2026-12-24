#version 330
#extension GL_ARB_separate_shader_objects : require

// 이류. FORWARD: 2차 룽게-쿠타로 거슬러 올라가 읽는다(세미 라그랑주).
// 그다음 CORRECT: 결과를 다시 앞으로 보내 생긴 오차의 절반을 되돌려 준다(맥코맥, Selle 외 2008).
// 값은 거슬러 간 자리의 여덟 이웃 범위로 제한해 넘침을 막는다. 격자 밖에서 들어오는 공기는 부모 격자에서 읽는다.
#include <newyearcountdown:cg_fluid.glsl>

uniform sampler2D VelOld;
uniform sampler2D DenOld;
uniform sampler2D VelParent;
uniform sampler2D DenParent;
uniform sampler2D Solid;
uniform sampler2D Mac;
uniform sampler2D MacParent;
#ifdef CORRECT
uniform sampler2D VelHat;
uniform sampler2D DenHat;
#endif

layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 outV;
layout(location = 1) out vec4 outD;

// 나르는 흐름: 칸의 왼쪽·아래·뒤 면을 지나는 속도. 투영 뒤 발산이 0 이라 연기가 저절로 불거나 줄지 않는다
vec3 flowAt(vec3 o) {
    if (cgInside(o, Size)) {
        return cgFaces(Mac, Size, o);
    }
    if (Cell.w > 0.5) {
        return cgFaces(MacParent, PSize, (o - vec3(Shift.xyz)) * ToParent.w + ToParent.xyz);
    }
    return Wind.xyz * cgOpen(cgWall(Solid, clamp(o - vec3(Shift.xyz), vec3(0.5), vec3(Size.xyz) - 0.5)));
}

vec4 velAt(vec3 o) {
    if (cgInside(o, Size)) {
        return cgSample(VelOld, Size, o);
    }
    if (Cell.w > 0.5) {
        return cgSample(VelParent, PSize, (o - vec3(Shift.xyz)) * ToParent.w + ToParent.xyz);
    }
    // 방 밖의 공기: 하늘이 트인 곳에서만 바람이 불어 들고, 실내에서는 고요하다 (고요해야 열린 가장자리가 힘을 보태지 않는다)
    return vec4(Wind.xyz * cgOpen(cgWall(Solid, clamp(o - vec3(Shift.xyz), vec3(0.5), vec3(Size.xyz) - 0.5))), 0.0);
}

vec4 denAt(vec3 o) {
    if (cgInside(o, Size)) {
        return cgSample(DenOld, Size, o);
    }
    if (Cell.w > 0.5) {
        return cgSample(DenParent, PSize, (o - vec3(Shift.xyz)) * ToParent.w + ToParent.xyz);
    }
    return vec4(0.0);
}

void main() {
    ivec3 ci = cgCell(ivec2(gl_FragCoord.xy), Size);
    if (ci.z >= Size.z) {
        outV = outD = vec4(0.0);
        return;
    }
    vec3 c = vec3(ci) + 0.5;
    vec3 o = c + vec3(Shift.xyz);
    float k = Cell.y / Cell.x;
    vec3 v0 = flowAt(o);
    vec3 vm = flowAt(o - 0.5 * k * v0);
    vec3 p = o - k * vm;
#ifndef CORRECT
    outV = velAt(p);
    outD = denAt(p);
#else
    vec4 vh = cgFetch(VelHat, Size, ci), dh = cgFetch(DenHat, Size, ci);
    outV = vh;
    outD = dh;
    vec3 f = c + k * vm;
    if (all(greaterThan(p, vec3(1.0))) && all(lessThan(p, vec3(Size.xyz) - 1.0)) && all(greaterThan(o, vec3(0.5))) && all(lessThan(o, vec3(Size.xyz) - 0.5))
            && cgInside(f, Size)) {
        ivec3 oi = ivec3(o);
        vec4 vr = vh + 0.5 * (cgFetch(VelOld, Size, oi) - cgSample(VelHat, Size, f));
        vec4 dr = dh + 0.5 * (cgFetch(DenOld, Size, oi) - cgSample(DenHat, Size, f));
        ivec3 b = ivec3(floor(p - 0.5));
        vec4 vlo = vec4(1e9), vhi = vec4(-1e9), dlo = vec4(1e9), dhi = vec4(-1e9);
        for (int i = 0; i < 8; i++) {
            ivec3 q = b + ivec3(i & 1, (i >> 1) & 1, i >> 2);
            vec4 a = cgFetch(VelOld, Size, q), d = cgFetch(DenOld, Size, q);
            vlo = min(vlo, a);
            vhi = max(vhi, a);
            dlo = min(dlo, d);
            dhi = max(dhi, d);
        }
        outV = clamp(vr, vlo, vhi);
        outD = clamp(dr, dlo, dhi);
    }
#endif
}
