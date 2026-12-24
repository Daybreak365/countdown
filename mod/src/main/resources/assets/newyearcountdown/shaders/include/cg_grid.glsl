#ifndef CG_GRID_GLSL
#define CG_GRID_GLSL

// 연기 격자 공용. 3차원 격자(nx, ny, nz)를 z 조각마다 타일 하나로 펴서 2D 텍스처에 둔다 (3D 텍스처를 쓸 수 없다).
// 좌표 c 는 칸 단위이고 칸의 가운데가 .5 다.

ivec2 cgAtlas(ivec3 c, ivec4 sz) {
    return ivec2(c.x + (c.z % sz.w) * sz.x, c.y + (c.z / sz.w) * sz.y);
}

ivec3 cgCell(ivec2 px, ivec4 sz) {
    ivec2 t = px / sz.xy;
    return ivec3(px - t * sz.xy, t.y * sz.w + t.x);
}

bool cgInside(vec3 c, ivec4 sz) {
    return all(greaterThanEqual(c, vec3(0.0))) && all(lessThanEqual(c, vec3(sz.xyz)));
}

vec4 cgFetch(sampler2D t, ivec4 sz, ivec3 c) {
    return texelFetch(t, cgAtlas(clamp(c, ivec3(0), sz.xyz - 1), sz), 0);
}

// 삼선형 보간: 이웃한 두 조각에서 하드웨어 쌍선형으로 한 번씩
vec4 cgSample(sampler2D t, ivec4 sz, vec3 c) {
    c = clamp(c, vec3(0.5), vec3(sz.xyz) - 0.5);
    float zf = c.z - 0.5;
    int z0 = int(zf);
    int z1 = min(z0 + 1, sz.z - 1);
    vec2 inv = 1.0 / vec2(textureSize(t, 0));
    vec2 o0 = vec2((z0 % sz.w) * sz.x, (z0 / sz.w) * sz.y);
    vec2 o1 = vec2((z1 % sz.w) * sz.x, (z1 / sz.w) * sz.y);
    return mix(textureLod(t, (o0 + c.xy) * inv, 0.0), textureLod(t, (o1 + c.xy) * inv, 0.0), zf - float(z0));
}

// 면에 놓인 속도(성분마다 반 칸씩 어긋난다)를 칸 좌표 c 에서 읽는다
vec3 cgFaces(sampler2D t, ivec4 sz, vec3 c) {
    return vec3(cgSample(t, sz, c + vec3(0.5, 0.0, 0.0)).x, cgSample(t, sz, c + vec3(0.0, 0.5, 0.0)).y, cgSample(t, sz, c + vec3(0.0, 0.0, 0.5)).z);
}

#endif
