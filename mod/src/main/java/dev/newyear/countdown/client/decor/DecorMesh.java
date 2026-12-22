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
    /** 정점 하나 = int 9개 (DefaultVertexFormat.ENTITY 36바이트). */
    static final int INTS = 9;
    static final int STEADY = 1, BREATHE = 2, TWINKLE = 3, CHASE = 4, WAVE = 5, BLINK = 6, ODD_EVEN = 7, GLINT = 8;

    final int[][] data = {new int[INTS * 256], new int[INTS * 64], new int[INTS * 64]};
    final int[] size = new int[3];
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
