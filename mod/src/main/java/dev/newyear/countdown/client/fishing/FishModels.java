package dev.newyear.countdown.client.fishing;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.NewYearCountdown;
import dev.newyear.countdown.fishing.FishRules;
import dev.newyear.countdown.fishing.FishRules.Kind;
import java.io.BufferedReader;
import java.util.Arrays;
import java.util.Base64;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;

/**
 * 복셀 물고기 모양: assets/newyearcountdown/fish/&lt;종류&gt;.json (tools/fishing/fish.py 가 만든다)을 처음 쓸 때 읽어
 * 겉면만 남기고 같은 색 면을 큰 사각형으로 묶는다. 헤엄칠 때 몸이 휘도록 몸 길이 방향으로는 SLICE 복셀마다 끊는다.
 *
 * <p>좌표: 몸 길이가 1, 가운데가 원점, 주둥이가 -x, 꼬리가 +x, 등이 +y.
 */
public final class FishModels {
    static final Identifier WHITE = ModReg.id("textures/block/jjan_white.png");
    private static final int SLICE = 4, FULL_BRIGHT = 0xF000F0;
    private static final Model[] CACHE = new Model[FishRules.KINDS.length];

    private FishModels() {}

    /**
     * @param at   사각형마다 꼭짓점 넷의 x y z, normal 면 방향(0..5), color ARGB, glow 스스로 빛남
     * @param edge 위에서 본 윤곽을 한 칸 부풀린 것, core 윤곽 (사각형마다 x0 x1 z0 z1): 수면에 비치는 그림자
     */
    public record Model(float[] at, byte[] normal, int[] color, boolean[] glow, float height, float depth, float[] edge, float[] core) {
        int quads() {
            return color.length;
        }
    }

    private static final float[][] NORMAL = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    /** 리소스를 다시 읽으면 모양도 다시 읽는다. */
    public static void clear() {
        Arrays.fill(CACHE, null);
    }

    public static Model get(Kind kind) {
        Model m = CACHE[kind.ordinal()];
        if (m == null) CACHE[kind.ordinal()] = m = load(kind);
        return m;
    }

    private static Model load(Kind kind) {
        try (BufferedReader in = Minecraft.getInstance().getResourceManager().openAsReader(ModReg.id("fish/" + kind.id + ".json"))) {
            JsonObject o = JsonParser.parseReader(in).getAsJsonObject();
            JsonArray size = o.getAsJsonArray("size"), pal = o.getAsJsonArray("palette"), glow = o.getAsJsonArray("glow");
            int[] color = new int[pal.size() + 1];
            boolean[] shines = new boolean[pal.size() + 1];
            for (int i = 0; i < pal.size(); i++) color[i + 1] = 0xFF000000 | Integer.parseInt(pal.get(i).getAsString(), 16);
            for (int i = 0; i < glow.size(); i++) shines[glow.get(i).getAsInt()] = true;
            return mesh(size.get(0).getAsInt(), size.get(1).getAsInt(), size.get(2).getAsInt(),
                    Base64.getDecoder().decode(o.get("voxels").getAsString()), color, shines);
        } catch (Exception e) {
            NewYearCountdown.LOGGER.error("물고기 모양을 읽지 못함: {}", kind.id, e);
            return new Model(new float[0], new byte[0], new int[0], new boolean[0], 0.4f, 0.2f, new float[0], new float[0]);
        }
    }

    // ------------------------------------------------------------------ 겉면 묶기

    private static Model mesh(int sx, int sy, int sz, byte[] vox, int[] palette, boolean[] shines) {
        int[] n = {sx, sy, sz};
        float[] at = new float[12 * 256];
        byte[] normal = new byte[256];
        int[] color = new int[256];
        boolean[] glow = new boolean[256];
        int count = 0;
        for (int face = 0; face < 6; face++) {
            int axis = face / 2, u = axis == 0 ? 2 : 0, v = axis == 1 ? 2 : 1;
            int step = face % 2 == 0 ? 1 : -1;
            int[] mask = new int[n[u] * n[v]];
            int[] p = new int[3], q = new int[3];
            for (int d = 0; d < n[axis]; d++) {
                p[axis] = d;
                for (int b = 0; b < n[v]; b++) {
                    for (int a = 0; a < n[u]; a++) {
                        p[u] = a;
                        p[v] = b;
                        int c = at(vox, n, p);
                        q[0] = p[0];
                        q[1] = p[1];
                        q[2] = p[2];
                        q[axis] += step;
                        mask[b * n[u] + a] = c != 0 && at(vox, n, q) == 0 ? c : 0;
                    }
                }
                for (int b = 0; b < n[v]; b++) {
                    for (int a = 0; a < n[u]; ) {
                        int c = mask[b * n[u] + a];
                        if (c == 0) {
                            a++;
                            continue;
                        }
                        // u 가 몸 길이 방향이면 SLICE 마다 끊는다
                        int max = u == 0 ? Math.min(n[u], (a / SLICE + 1) * SLICE) : n[u];
                        int w = 1;
                        while (a + w < max && mask[b * n[u] + a + w] == c) w++;
                        int h = 1;
                        grow:
                        while (b + h < n[v]) {
                            for (int i = 0; i < w; i++) if (mask[(b + h) * n[u] + a + i] != c) break grow;
                            h++;
                        }
                        for (int j = 0; j < h; j++) Arrays.fill(mask, (b + j) * n[u] + a, (b + j) * n[u] + a + w, 0);
                        if (count == color.length) {
                            at = Arrays.copyOf(at, at.length * 2);
                            normal = Arrays.copyOf(normal, count * 2);
                            color = Arrays.copyOf(color, count * 2);
                            glow = Arrays.copyOf(glow, count * 2);
                        }
                        float plane = d + (step > 0 ? 1 : 0);
                        float[][] corner = {{a, b}, {a + w, b}, {a + w, b + h}, {a, b + h}};
                        // 바깥에서 볼 때 반시계 방향이 되도록: 축 순서와 면 방향에 따라 뒤집는다
                        boolean flip = (axis == 2) == (step < 0);
                        for (int k = 0; k < 4; k++) {
                            float[] c2 = corner[flip ? 3 - k : k];
                            int o = count * 12 + k * 3;
                            at[o + axis] = plane;
                            at[o + u] = c2[0];
                            at[o + v] = c2[1];
                            at[o] = (at[o] - sx / 2f) / sx;
                            at[o + 1] = (at[o + 1] - sy / 2f) / sx;
                            at[o + 2] = (at[o + 2] - sz / 2f) / sx;
                        }
                        normal[count] = (byte) face;
                        color[count] = palette[c];
                        glow[count++] = shines[c];
                        a += w;
                    }
                }
            }
        }
        return new Model(Arrays.copyOf(at, count * 12), Arrays.copyOf(normal, count), Arrays.copyOf(color, count), Arrays.copyOf(glow, count),
                sy / (float) sx, sz / (float) sx, outline(sx, sy, sz, vox, 1), outline(sx, sy, sz, vox, 0));
    }

    /** 위에서 내려다본 윤곽을 사각형으로 묶는다. grow 칸만큼 부풀린다. */
    private static float[] outline(int sx, int sy, int sz, byte[] vox, int grow) {
        int w = sx + 2 * grow, h = sz + 2 * grow;
        boolean[] on = new boolean[w * h];
        for (int x = 0; x < sx; x++) {
            for (int z = 0; z < sz; z++) {
                boolean any = false;
                for (int y = 0; y < sy && !any; y++) any = vox[(x * sy + y) * sz + z] != 0;
                if (!any) continue;
                for (int i = 0; i <= 2 * grow; i++) for (int j = 0; j <= 2 * grow; j++) on[(z + j) * w + x + i] = true;
            }
        }
        float[] out = new float[256];
        int n = 0;
        for (int z = 0; z < h; z++) {
            for (int x = 0; x < w; x++) {
                if (!on[z * w + x]) continue;
                int max = Math.min(w, (x / SLICE + 1) * SLICE), a = 1, b = 1;
                while (x + a < max && on[z * w + x + a]) a++;
                grow:
                while (z + b < h) {
                    for (int i = 0; i < a; i++) if (!on[(z + b) * w + x + i]) break grow;
                    b++;
                }
                for (int j = 0; j < b; j++) Arrays.fill(on, (z + j) * w + x, (z + j) * w + x + a, false);
                if (n + 4 > out.length) out = Arrays.copyOf(out, n * 2);
                out[n++] = (x - grow - sx / 2f) / sx;
                out[n++] = (x + a - grow - sx / 2f) / sx;
                out[n++] = (z - grow - sz / 2f) / sx;
                out[n++] = (z + b - grow - sz / 2f) / sx;
            }
        }
        return Arrays.copyOf(out, n);
    }

    private static int at(byte[] vox, int[] n, int[] p) {
        for (int i = 0; i < 3; i++) if (p[i] < 0 || p[i] >= n[i]) return 0;
        return vox[(p[0] * n[1] + p[1]) * n[2] + p[2]] & 255;
    }

    // ------------------------------------------------------------------ 그리기

    /**
     * 그리는 방법.
     *
     * @param phase 헤엄 위상 (라디안), amp 꼬리가 흔들리는 폭 (몸 길이 기준), curve 몸이 한쪽으로 휜 정도
     * @param shade 원래 색을 남기는 정도 (1 그대로, 0 이면 tint 색만: 도감의 아직 못 본 물고기), tint 섞는 색 (물속 그림자)
     */
    public record Look(float phase, float amp, float curve, float shade, int tint) {
        public static final Look STILL = new Look(0, 0, 0, 1, 0);
    }

    public static void draw(VertexConsumer vc, PoseStack.Pose pose, Model m, int light, Look look) {
        draw(vc, pose, m, light, look, false);
    }

    /** 면이 카메라를 등진 것으로 치는 여유(칸): 걸을 때 화면이 흔들리는 만큼. */
    private static final float BEHIND = 0.15f;

    /** @param world 자리가 카메라 기준인 월드 안 그리기: 움직이지 않는 물고기는 카메라를 등진 면(절반 남짓)을 건너뛴다. */
    static void draw(VertexConsumer vc, PoseStack.Pose pose, Model m, int light, Look look, boolean world) {
        boolean cull = world && look.amp == 0 && look.curve == 0;
        Vector3f nv = new Vector3f(), pv = new Vector3f();
        int lastNormal = -1;
        float s = look.shade;
        int tr = look.tint >> 16 & 255, tg = look.tint >> 8 & 255, tb = look.tint & 255;
        for (int q = 0; q < m.quads(); q++) {
            if (m.normal[q] != lastNormal) {
                lastNormal = m.normal[q];
                float[] n = NORMAL[lastNormal];
                pose.transformNormal(n[0], n[1], n[2], nv);
            }
            if (cull) {
                int o = q * 12;
                pose.pose().transformPosition(m.at[o], m.at[o + 1], m.at[o + 2], pv);
                if (nv.dot(pv) > BEHIND) continue;
            }
            int c = m.color[q];
            boolean glow = m.glow[q];
            if (s < 1) {
                // 물속 그림자에서도 빛나는 부분은 은은하게 비친다
                float k = glow && s > 0 ? Math.max(s, 0.6f) : s;
                c = 0xFF000000 | (int) ((c >> 16 & 255) * k + tr * (1 - k)) << 16 | (int) ((c >> 8 & 255) * k + tg * (1 - k)) << 8 | (int) ((c & 255) * k + tb * (1 - k));
            }
            int l = glow && s > 0 ? FULL_BRIGHT : light;
            for (int k = 0, o = q * 12; k < 4; k++, o += 3) {
                float x = m.at[o], z = m.at[o + 2];
                if (look.amp != 0 || look.curve != 0) {
                    float t = x + 0.5f;
                    z += look.amp * (0.12f + 0.88f * t * t) * (float) Math.sin(look.phase - t * 4.2f) + look.curve * t * t;
                }
                pose.pose().transformPosition(x, m.at[o + 1], z, pv);
                vc.addVertex(pv.x, pv.y, pv.z, c, k == 1 || k == 2 ? 1 : 0, k > 1 ? 1 : 0, OverlayTexture.NO_OVERLAY, l, nv.x, nv.y, nv.z);
            }
        }
    }

    /** 수면에 비치는 물고기 그림자: 옅은 테두리 위에 짙은 몸통 (납작하게, y = 0 평면에). wide 는 몸을 불리는 배수. */
    static void shadow(VertexConsumer vc, PoseStack.Pose pose, Model m, int light, Look look, float wide) {
        Vector3f nv = new Vector3f(), pv = new Vector3f();
        pose.transformNormal(0, 1, 0, nv);
        for (int layer = 0; layer < 2; layer++) {
            float[] r = layer == 0 ? m.edge : m.core;
            int color = layer == 0 ? 0xFF2A5570 : 0xFF122C42;
            for (int q = 0; q < r.length; q += 4) {
                for (int k = 0; k < 4; k++) {
                    float x = r[q + (k < 2 ? 0 : 1)], z = r[q + (k == 0 || k == 3 ? 2 : 3)] * wide, t = Math.max(0, x + 0.5f);
                    z += look.amp * (0.12f + 0.88f * t * t) * (float) Math.sin(look.phase - t * 4.2f) + look.curve * t * t;
                    pose.pose().transformPosition(x, layer * 0.012f, z, pv);
                    vc.addVertex(pv.x, pv.y, pv.z, color, k > 1 ? 1 : 0, k == 1 || k == 2 ? 1 : 0, OverlayTexture.NO_OVERLAY, light, nv.x, nv.y, nv.z);
                }
            }
        }
    }

    /** 게임 안에서 보이는 몸길이(칸): 작은 물고기도 알아볼 만큼, 큰 물고기는 실제보다 조금 작게. */
    public static float shown(int mm) {
        return Math.min(2.1f, 0.2f + mm / 1000f * 0.9f);
    }

    /** 위에서 봐야 알아볼 수 있는 납작한 물고기. */
    public static boolean flat(@Nullable Kind k) {
        return k == Kind.FLOUNDER || k == Kind.CLOUD_RAY || k == Kind.SNOW_CRAB;
    }
}
