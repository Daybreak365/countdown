package dev.newyear.countdown.client.decor;

import dev.newyear.countdown.ModReg;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.SpriteId;
import org.joml.Vector3f;

/**
 * 한 번 만들어 그래픽 카드에 올려 두는 모양. 좌표는 구역 원점에서의 칸 단위.
 * 층은 셋: 불투명, 유리(반투명), 불빛 번짐. anim 은 {@link #anim} 으로 만든 깜빡임 정보이고 0 이면 월드 조명을 받는 보통 재질이다.
 */
final class DecorMesh {
    static final int SOLID = 0, GLASS = 1, GLOW = 2;
    /** 아틀라스가 아니라 사람의 스킨을 입히는 면. 내용이 바뀌는 부분(live)에만 쓴다. */
    static final int SKIN = 3;
    /** 정점 하나 = int 9개 (DefaultVertexFormat.ENTITY 36바이트). */
    static final int INTS = 9;
    static final int STEADY = 1, BREATHE = 2, TWINKLE = 3, CHASE = 4, WAVE = 5, BLINK = 6, ODD_EVEN = 7, GLINT = 8;
    /** 블록 모델의 빛나는 면에 덧칠 · 거울(번호 = 반짝임 0~100) · 커튼 LED (번호 = 줄×64 + 자리). */
    static final int OVERLAY = 9, MIRROR = 10, SNOWFALL = 11, FLOW = 12, RIPPLE = 13;
    /** 월드 조명을 받는 흐르는 물. */
    static final int STREAM = 14;
    /** 늘 제 색으로 빛난다: 행사 때 밝기만 따라가고 색은 물들지 않는다 (시계판과 바늘). */
    static final int KEEP = 15;

    /** 움직이는 부분: 제 좌표계(블록 원점)에 따로 만들고, 매 프레임 자리만 정한다. */
    interface Motion {
        /** m 은 블록 원점까지 옮긴 행렬. false 면 이번 프레임에 그리지 않는다. */
        boolean at(org.joml.Matrix4f m, Look look);
    }

    /** 움직이는 부분의 불빛 세기와, 광선이 막히는 자리(0~1). */
    static final class Look {
        float dim = 1, cut = 1;
    }

    record Part(DecorMesh mesh, Motion motion, float x, float y, float z, Live live) {}

    /** 내용이 스스로 바뀌는 부분: key 가 달라졌을 때 이 부분만 다시 만든다. skin 은 SKIN 면에 입힐 텍스처 (없으면 null). */
    interface Live {
        Object key();

        void build(DecorMesh m);

        default net.minecraft.resources.Identifier skin() {
            return null;
        }
    }

    final java.util.List<Part> parts = new java.util.ArrayList<>();
    /** 이 모양을 그리는 거리 (칸). 큰 것은 멀리서도 보인다. */
    float range = 160;

    /** 움직이는 부분을 하나 만든다. reach = 블록 가운데에서 닿는 거리 (화면 밖 판정용). */
    DecorMesh part(float reach, Motion motion) {
        DecorMesh p = new DecorMesh();
        p.light = light;
        parts.add(new Part(p, motion, ox, oy, oz, null));
        reach(reach);
        return p;
    }

    /** 움직이면서 내용도 바뀌는 부분. 보일 때 처음 만든다. */
    void live(Motion motion, Live live) {
        DecorMesh p = new DecorMesh();
        p.light = light;
        parts.add(new Part(p, motion, ox, oy, oz, live));
    }

    void reach(float r) {
        minX = Math.min(minX, ox + 0.5f - r);
        minY = Math.min(minY, oy + 0.5f - r);
        minZ = Math.min(minZ, oz + 0.5f - r);
        maxX = Math.max(maxX, ox + 0.5f + r);
        maxY = Math.max(maxY, oy + 0.5f + r);
        maxZ = Math.max(maxZ, oz + 0.5f + r);
    }

    final int[][] data = {new int[INTS * 256], new int[INTS * 64], new int[INTS * 64], new int[INTS * 8]};
    final int[] size = new int[4];
    float minX = 1e9f, minY = 1e9f, minZ = 1e9f, maxX = -1e9f, maxY = -1e9f, maxZ = -1e9f;
    /** 지금 그리는 것의 원점(구역 안)과 월드 밝기. */
    float ox, oy, oz;
    int light;

    private static final Map<String, TextureAtlasSprite> SPRITES = new HashMap<>();

    static TextureAtlasSprite sprite(String path) {
        return SPRITES.computeIfAbsent(path, p -> Minecraft.getInstance().getAtlasManager().get(new SpriteId(TextureAtlas.LOCATION_BLOCKS, ModReg.id("block/decor/" + p))));
    }

    static void forgetSprites() {
        SPRITES.clear();
    }

    /** 깜빡임: mode 는 위 상수, speed 1~7, index = 전구 번호. */
    static long anim(int mode, int speed, boolean rainbow, int index) {
        return (long) (mode | speed << 4 | (rainbow ? 128 : 0)) << 32 | index & 0x7FFF;
    }

    static final long GLOWING = anim(STEADY, 1, false, 0);

    private void vertex(int layer, float x, float y, float z, int argb, float u, float v, int uv1, int uv2, int normal) {
        int n = size[layer];
        if (n + INTS > data[layer].length) data[layer] = Arrays.copyOf(data[layer], data[layer].length * 2);
        int[] d = data[layer];
        d[n] = Float.floatToRawIntBits(x);
        d[n + 1] = Float.floatToRawIntBits(y);
        d[n + 2] = Float.floatToRawIntBits(z);
        d[n + 3] = argb & 0xFF00FF00 | (argb >> 16 & 255) | (argb & 255) << 16;
        d[n + 4] = Float.floatToRawIntBits(u);
        d[n + 5] = Float.floatToRawIntBits(v);
        d[n + 6] = uv1;
        d[n + 7] = uv2;
        d[n + 8] = normal;
        size[layer] = n + INTS;
        minX = Math.min(minX, x);
        minY = Math.min(minY, y);
        minZ = Math.min(minZ, z);
        maxX = Math.max(maxX, x);
        maxY = Math.max(maxY, y);
        maxZ = Math.max(maxZ, z);
    }

    private static int pack(long anim) {
        return (int) (anim >>> 32) | (int) (anim & 0xFFFF) << 16;
    }

    /** 네 점(반시계)과 텍스처 자리 (0~1). */
    void quad(int layer, float[] p, String tex, float u0, float v0, float u1, float v1, int argb, long anim) {
        float ax = p[3] - p[0], ay = p[4] - p[1], az = p[5] - p[2], bx = p[9] - p[0], by = p[10] - p[1], bz = p[11] - p[2];
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1e-9f) l = 1;
        int normal = (byte) (nx / l * 127) & 255 | ((byte) (ny / l * 127) & 255) << 8 | ((byte) (nz / l * 127) & 255) << 16;
        TextureAtlasSprite s = sprite(tex);
        float[] u = {u0, u0, u1, u1}, v = {v0, v1, v1, v0};
        for (int i = 0; i < 4; i++) {
            vertex(layer, ox + p[i * 3], oy + p[i * 3 + 1], oz + p[i * 3 + 2], argb, s.getU(u[i]), s.getV(v[i]), pack(anim), light, normal);
        }
    }

    // ------------------------------------------------------------------ 재질을 자리에 맞춰 대는 면

    /** 재질을 면이 보는 축으로 눌러 편다. wall/ 재질은 4칸 무늬라 넓은 면에서도 되풀이되지 않는다. */
    void face(int layer, String tex, int argb, long anim, float... p) {
        float ax = p[6] - p[0], ay = p[7] - p[1], az = p[8] - p[2], bx = p[9] - p[3], by = p[10] - p[4], bz = p[11] - p[5];
        float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx, l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (l < 1e-10f) return;
        nx /= l;
        ny /= l;
        nz /= l;
        int normal = Math.round(nx * 127) & 255 | (Math.round(ny * 127) & 255) << 8 | (Math.round(nz * 127) & 255) << 16;
        float x = Math.abs(nx), y = Math.abs(ny), z = Math.abs(nz), tile = tex.startsWith("wall/") ? 4 : 1;
        float[] u = new float[4], v = new float[4];
        for (int i = 0; i < 4; i++) {
            float qx = (ox + p[i * 3]) / tile, qy = (oy + p[i * 3 + 1]) / tile, qz = (oz + p[i * 3 + 2]) / tile;
            u[i] = y >= x && y >= z ? qx : x > z ? nx > 0 ? -qz : qz : nz > 0 ? qx : -qx;
            v[i] = y >= x && y >= z ? qz : -qy;
        }
        fit(u);
        fit(v);
        TextureAtlasSprite s = sprite(tex);
        for (int i = 0; i < 4; i++) vertex(layer, ox + p[i * 3], oy + p[i * 3 + 1], oz + p[i * 3 + 2], argb, s.getU(u[i]), s.getV(v[i]), pack(anim), light, normal);
    }

    /** 0~1 한 장 안으로 옮기고, 한 장보다 크면 늘인다. */
    private static void fit(float[] a) {
        float lo = Math.min(Math.min(a[0], a[1]), Math.min(a[2], a[3])), hi = Math.max(Math.max(a[0], a[1]), Math.max(a[2], a[3])), w = hi - lo;
        float base = (float) Math.floor(lo + 1e-4f), from = w >= 1 ? 0 : Math.min(lo - base, 1 - w), k = w > 1 ? 1 / w : 1;
        for (int i = 0; i < 4; i++) a[i] = Math.clamp(from + (a[i] - lo) * k, 0, 1);
    }

    /** 판 좌표의 네 점. */
    void face(int layer, Frame f, String tex, int argb, long anim, float... q) {
        float[] p = new float[12];
        for (int i = 0; i < 4; i++) {
            float x = q[i * 3], y = q[i * 3 + 1], z = q[i * 3 + 2];
            p[i * 3] = f.px(x, y, z);
            p[i * 3 + 1] = f.py(x, y, z);
            p[i * 3 + 2] = f.pz(x, y, z);
        }
        face(layer, tex, argb, anim, p);
    }

    /**
     * 판의 (0,0) 축을 도는 회전체. prof = {반지름, 앞뒤 자리} 를 바깥 면 뒤에서 앞으로, 그다음 안쪽으로 적으면 면이 바깥을 본다.
     * 바닥판(Frame.block(UP))에 쓰면 아래에서 위로 쌓는 모양이 된다.
     */
    void lathe(int layer, Frame f, float[][] prof, int sides, String tex, int argb, long anim) {
        for (int i = 0; i < sides; i++) {
            double a = Math.PI * 2 * i / sides, b = Math.PI * 2 * (i + 1) / sides;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a), cb = (float) Math.cos(b), sb = (float) Math.sin(b);
            for (int k = 0; k + 1 < prof.length; k++) {
                float r = prof[k][0], z = prof[k][1], s = prof[k + 1][0], w = prof[k + 1][1];
                face(layer, f, tex, argb, anim, ca * r, sa * r, z, cb * r, sb * r, z, cb * s, sb * s, w, ca * s, sa * s, w);
            }
        }
    }

    /** 볼록한 다각형(반시계, {x,y,…})을 z0 → z1 로 밀어낸 판. back 이면 뒷면도. */
    void prism(int layer, Frame f, String tex, float[] xy, float z0, float z1, int argb, long anim, boolean back) {
        int n = xy.length / 2;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            face(layer, f, tex, argb, anim, xy[i * 2], xy[i * 2 + 1], z0, xy[j * 2], xy[j * 2 + 1], z0, xy[j * 2], xy[j * 2 + 1], z1, xy[i * 2], xy[i * 2 + 1], z1);
        }
        for (int i = 1; i + 1 < n; i += 2) {
            int c = i + 1, d = Math.min(i + 2, n - 1);
            face(layer, f, tex, argb, anim, xy[0], xy[1], z1, xy[i * 2], xy[i * 2 + 1], z1, xy[c * 2], xy[c * 2 + 1], z1, xy[d * 2], xy[d * 2 + 1], z1);
            if (back) face(layer, f, tex, argb, anim, xy[d * 2], xy[d * 2 + 1], z0, xy[c * 2], xy[c * 2 + 1], z0, xy[i * 2], xy[i * 2 + 1], z0, xy[0], xy[1], z0);
        }
    }

    /** 판 위 선분을 따라가는 네모 막대 (폭 w). */
    void bar(int layer, Frame f, String tex, float ax, float ay, float bx, float by, float w, float z0, float z1, int argb, long anim) {
        float dx = bx - ax, dy = by - ay, l = (float) Math.hypot(dx, dy);
        if (l < 1e-5f) return;
        float nx = -dy / l * w / 2, ny = dx / l * w / 2;
        prism(layer, f, tex, new float[]{ax - nx, ay - ny, bx - nx, by - ny, bx + nx, by + ny, ax + nx, ay + ny}, z0, z1, argb, anim, false);
    }

    /** 두 꺾은선 사이의 띠 (점 수가 같다): 앞·뒤·안·바깥 면. 아치 테두리에 쓴다. */
    void band(int layer, Frame f, String tex, float[][] in, float[][] out, float z0, float z1, int argb, long anim) {
        for (int i = 0; i + 1 < in.length; i++) {
            float[] a = in[i], b = in[i + 1], c = out[i], d = out[i + 1];
            face(layer, f, tex, argb, anim, c[0], c[1], z1, d[0], d[1], z1, b[0], b[1], z1, a[0], a[1], z1);
            face(layer, f, tex, argb, anim, a[0], a[1], z0, b[0], b[1], z0, d[0], d[1], z0, c[0], c[1], z0);
            face(layer, f, tex, argb, anim, c[0], c[1], z0, d[0], d[1], z0, d[0], d[1], z1, c[0], c[1], z1);
            face(layer, f, tex, argb, anim, a[0], a[1], z1, b[0], b[1], z1, b[0], b[1], z0, a[0], a[1], z0);
        }
    }

    /** 격자로 짠 얇은 천: g[행][열] = {x, y, z} (판 좌표). */
    void cloth(int layer, Frame f, String tex, float[][][] g, int argb) {
        for (int i = 0; i + 1 < g.length; i++) for (int k = 0; k + 1 < g[i].length; k++) {
            float[] a = g[i][k], b = g[i + 1][k], c = g[i + 1][k + 1], d = g[i][k + 1];
            face(layer, f, tex, argb, 0, a[0], a[1], a[2], b[0], b[1], b[2], c[0], c[1], c[2], d[0], d[1], d[2]);
        }
    }

    /** 옆으로 볼록한 별: 가운데가 앞뒤로 도톰하고 끝이 뾰족하다. 어느 쪽에서 봐도 두께가 있다. */
    void star(int layer, Frame f, String tex, int points, float outer, float inner, float thick, double turn, int argb, long anim) {
        for (int i = 0; i < points * 2; i++) {
            double a = Math.PI / 2 + turn + Math.PI * i / points, b = a + Math.PI / points;
            float ra = i % 2 == 0 ? outer : inner, rb = i % 2 == 0 ? inner : outer;
            float ax = (float) Math.cos(a) * ra, ay = (float) Math.sin(a) * ra, bx = (float) Math.cos(b) * rb, by = (float) Math.sin(b) * rb, e = thick * 0.12f;
            // 스스로 빛나는 별은 그늘이 없으니 면마다 짙기를 달리해 각이 보이게 한다
            int front = anim == 0 || i % 2 == 0 ? argb : dark(argb, 0.7f), rear = anim == 0 || i % 2 == 1 ? argb : dark(argb, 0.7f);
            face(layer, f, tex, front, anim, 0, 0, thick, ax, ay, e, bx, by, e, 0, 0, thick);
            face(layer, f, tex, rear, anim, 0, 0, -thick, bx, by, -e, ax, ay, -e, 0, 0, -thick);
            face(layer, f, tex, argb, anim, ax, ay, -e, bx, by, -e, bx, by, e, ax, ay, e);
        }
    }

    static int dark(int argb, float k) {
        return argb & 0xFF000000 | (int) ((argb >> 16 & 255) * k) << 16 | (int) ((argb >> 8 & 255) * k) << 8 | (int) ((argb & 255) * k);
    }

    /** 재질을 자리에 맞춰 대는 상자. */
    void block(Frame f, String tex, float x0, float y0, float z0, float x1, float y1, float z1, int argb, long anim) {
        prism(SOLID, f, tex, new float[]{x0, y0, x1, y0, x1, y1, x0, y1}, z0, z1, argb, anim, true);
    }

    /** 끝으로 갈수록 옅어지는 광선. (dx,dy,dz) = 길이 1 인 방향. */
    void beam(float x, float y, float z, float dx, float dy, float dz, float length, float r0, float r1, int rgb, float strength) {
        int c = (int) (Math.min(1, strength) * 255) << 24 | rgb & 0xFFFFFF, normal = (byte) (dx * 127) & 255 | ((byte) (dy * 127) & 255) << 8 | ((byte) (dz * 127) & 255) << 16;
        int n = 24;   // 길이를 나눠야 원근이 고르다
        for (int k = 0; k < n; k++) for (int i = 0; i < 4; i++) {
            float t = (k + (i == 0 || i == 3 ? 0 : 1)) / (float) n, u = i < 2 ? -1 : 1;
            vertex(GLOW, ox + x + dx * length * t, oy + y + dy * length * t, oz + z + dz * length * t, c, u, t, STEADY | 512, Math.min(32767, (int) ((r0 + (r1 - r0) * t) * 256)), normal);
        }
    }

    /** 스킨 그림(64×64점)의 한 조각을 붙인 네모. */
    void skin(Frame f, float x0, float y0, float x1, float y1, float z, int u, int v, int size, long anim) {
        float[] p = CarpetModel.plate(f, x0, y0, x1, y1, z), a = {u, u, u + size, u + size}, b = {v, v + size, v + size, v};
        for (int i = 0; i < 4; i++) vertex(SKIN, ox + p[i * 3], oy + p[i * 3 + 1], oz + p[i * 3 + 2], -1, a[i] / 64f, b[i] / 64f, pack(anim), light, 127 << 16);
    }

    /** 이미 아틀라스 좌표인 면 (블록 모델에서 옮겨 온 것). */
    void raw(int layer, float[] p, float[] u, float[] v, int argb, long anim, int normal) {
        for (int i = 0; i < 4; i++) vertex(layer, ox + p[i * 3], oy + p[i * 3 + 1], oz + p[i * 3 + 2], argb, u[i], v[i], pack(anim), light, normal);
    }

    // ------------------------------------------------------------------ 판 좌표계의 모양 (칸 단위)

    /** 앞을 보는 네모. */
    void plate(int layer, Frame f, String tex, float x0, float y0, float x1, float y1, float z, int argb, long anim) {
        float[] u = Baked.wrap(x0 * 16, x1 * 16), v = Baked.wrap(16 - y1 * 16, 16 - y0 * 16);
        quad(layer, CarpetModel.plate(f, x0, y0, x1, y1, z), tex, u[0], v[0], u[1], v[1], argb, anim);
    }

    void box(int layer, Frame f, String tex, float x0, float y0, float z0, float x1, float y1, float z1, int argb, long anim) {
        float[][] c = {
                {x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1}, {x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0},
                {x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0}, {x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1},
                {x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1}, {x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0}};
        float w = x1 - x0, h = y1 - y0, d = z1 - z0;
        float[][] s = {{w, h}, {w, h}, {w, d}, {w, d}, {d, h}, {d, h}};
        for (int i = 0; i < 6; i++) {
            float[] p = new float[12];
            for (int k = 0; k < 4; k++) {
                p[k * 3] = f.px(c[i][k * 3], c[i][k * 3 + 1], c[i][k * 3 + 2]);
                p[k * 3 + 1] = f.py(c[i][k * 3], c[i][k * 3 + 1], c[i][k * 3 + 2]);
                p[k * 3 + 2] = f.pz(c[i][k * 3], c[i][k * 3 + 1], c[i][k * 3 + 2]);
            }
            quad(layer, p, tex, 0, 0, Math.min(1, s[i][0]), Math.min(1, s[i][1]), argb, anim);
        }
    }

    // ------------------------------------------------------------------ 월드 축의 모양

    /** 굵기가 r0 → r1 로 바뀌는 막대. */
    void rod(int layer, String tex, float ax, float ay, float az, float bx, float by, float bz, float r0, float r1, int sides, int argb, long anim, boolean caps) {
        Vector3f d = new Vector3f(bx - ax, by - ay, bz - az);
        float len = d.length();
        if (len < 1e-5f) return;
        d.div(len);
        Vector3f s = Math.abs(d.y) > 0.99f ? new Vector3f(1, 0, 0) : new Vector3f(d).cross(0, 1, 0).normalize(), t = new Vector3f(s).cross(d);
        double off = Math.PI / sides;
        for (int i = 0; i < sides; i++) {
            double a = Math.PI * 2 * i / sides + off, b = Math.PI * 2 * (i + 1) / sides + off;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a), cb = (float) Math.cos(b), sb = (float) Math.sin(b);
            float px = s.x * ca + t.x * sa, py = s.y * ca + t.y * sa, pz = s.z * ca + t.z * sa, qx = s.x * cb + t.x * sb, qy = s.y * cb + t.y * sb, qz = s.z * cb + t.z * sb;
            quad(layer, new float[]{bx + px * r1, by + py * r1, bz + pz * r1, ax + px * r0, ay + py * r0, az + pz * r0,
                    ax + qx * r0, ay + qy * r0, az + qz * r0, bx + qx * r1, by + qy * r1, bz + qz * r1}, tex, i / (float) sides, 0, (i + 1f) / sides, Math.min(1, len), argb, anim);
            if (caps && r1 > 0.002f) quad(layer, new float[]{bx, by, bz, bx + px * r1, by + py * r1, bz + pz * r1, bx + qx * r1, by + qy * r1, bz + qz * r1, bx, by, bz}, tex, 0.4f, 0.4f, 0.6f, 0.6f, argb, anim);
            if (caps && r0 > 0.002f) quad(layer, new float[]{ax, ay, az, ax + qx * r0, ay + qy * r0, az + qz * r0, ax + px * r0, ay + py * r0, az + pz * r0, ax, ay, az}, tex, 0.4f, 0.4f, 0.6f, 0.6f, argb, anim);
        }
    }

    /** 수평 고리: 단면이 폭 w, 높이 h 인 네모. */
    void ring(String tex, float cx, float y0, float cz, float r, float w, float h, int sides, int argb, long anim) {
        for (int i = 0; i < sides; i++) {
            double a = Math.PI * 2 * i / sides, b = Math.PI * 2 * (i + 1) / sides;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a), cb = (float) Math.cos(b), sb = (float) Math.sin(b), q = r - w, y1 = y0 + h;
            float seg = Math.min(1, (float) (r * (b - a)));
            quad(SOLID, new float[]{cx + ca * r, y1, cz + sa * r, cx + ca * r, y0, cz + sa * r, cx + cb * r, y0, cz + sb * r, cx + cb * r, y1, cz + sb * r}, tex, 0, 0, seg, Math.min(1, h), argb, anim);
            quad(SOLID, new float[]{cx + cb * q, y1, cz + sb * q, cx + cb * q, y0, cz + sb * q, cx + ca * q, y0, cz + sa * q, cx + ca * q, y1, cz + sa * q}, tex, 0, 0, seg, Math.min(1, h), argb, anim);
            quad(SOLID, new float[]{cx + ca * q, y1, cz + sa * q, cx + ca * r, y1, cz + sa * r, cx + cb * r, y1, cz + sb * r, cx + cb * q, y1, cz + sb * q}, tex, 0, 0, seg, w, argb, anim);
            quad(SOLID, new float[]{cx + cb * q, y0, cz + sb * q, cx + cb * r, y0, cz + sb * r, cx + ca * r, y0, cz + sa * r, cx + ca * q, y0, cz + sa * q}, tex, 0, 0, seg, w, argb, anim);
        }
    }

    /** 위아래가 뾰족한 유리 알 (크리스털). */
    void gem(int layer, String tex, float x, float top, float z, float r, float h, float waist, int argb, long anim) {
        float mid = top - h * waist, bot = top - h;
        rod(layer, tex, x, mid, z, x, top, z, r, 0.001f, 4, argb, anim, false);
        rod(layer, tex, x, bot, z, x, mid, z, 0.001f, r, 4, argb, anim, false);
    }

    /** 화면을 보는 둥근 불빛. */
    void glow(float x, float y, float z, float radius, int rgb, float strength, long anim) {
        int c = (int) (Math.min(1, strength) * 255) << 24 | rgb & 0xFFFFFF, uv1 = pack(anim), uv2 = Math.min(32767, (int) (radius * 256));
        for (int i = 0; i < 4; i++) {
            float u = i < 2 ? -1 : 1, v = i == 0 || i == 3 ? 1 : -1;
            vertex(GLOW, ox + x, oy + y, oz + z, c, u, v, uv1, uv2, 0);
        }
    }

    /** 판 위 선분을 따라 번지는 불빛. */
    void glowLine(Frame f, float ax, float ay, float bx, float by, float z, float radius, int rgb, float strength, long anim) {
        float dx = bx - ax, dy = by - ay, len = (float) Math.hypot(dx, dy);
        if (len < 1e-5f) {
            dx = 1;
            dy = 0;
        } else {
            dx /= len;
            dy /= len;
        }
        int c = (int) (Math.min(1, strength) * 255) << 24 | rgb & 0xFFFFFF, uv1 = pack(anim) | 256;
        float hl = len / 2 / radius, mx = (ax + bx) / 2, my = (ay + by) / 2, e = hl + 1;
        for (int i = 0; i < 4; i++) {
            float u = i < 2 ? -e : e, v = i == 0 || i == 3 ? 1 : -1;
            float x = mx + (dx * u - dy * v) * radius, y = my + (dy * u + dx * v) * radius;
            vertex(GLOW, ox + f.px(x, y, z), oy + f.py(x, y, z), oz + f.pz(x, y, z), c, u, v, uv1, Math.min(32767, (int) (hl * 256)) << 16, 0);
        }
    }

    /** 판 위 선분을 따라가는 대롱 (네온관). z = 관의 가운데 깊이. */
    void tube(Frame f, float ax, float ay, float bx, float by, float z, float r, int argb, long anim) {
        float dx = bx - ax, dy = by - ay, len = (float) Math.hypot(dx, dy);
        if (len < 1e-5f) {
            box(SOLID, f, "mat/white", ax - r, ay - r, z - r, ax + r, ay + r, z + r, argb, anim);
            return;
        }
        // 이음매가 벌어지지 않게 관 끝을 반지름의 0.7 만큼 늘인다
        dx *= r * 0.7f / len;
        dy *= r * 0.7f / len;
        ax -= dx; ay -= dy; bx += dx; by += dy;
        rod(SOLID, "mat/white", f.px(ax, ay, z), f.py(ax, ay, z), f.pz(ax, ay, z), f.px(bx, by, z), f.py(bx, by, z), f.pz(bx, by, z), r, r, 6, argb, anim, true);
    }
}
