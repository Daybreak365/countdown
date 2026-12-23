package dev.newyear.countdown.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.serialization.MapCodec;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.gacha.Souvenirs;
import dev.newyear.countdown.mixin.SpecialModelRenderersAccessor;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.rendering.v1.ArmorRenderer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.NoDataSpecialModelRenderer;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * 산타 모자. 흰 털 테와 방울은 털을 뿌리부터 끝까지 썬 그림을 여러 겹 겹쳐 한 올씩 보이게 하고(한 번 만들어 두고 다시 쓴다),
 * 붉은 천은 {@link SantaTail} 이 정한 꼬리를 따라 프레임마다 다시 만든다. 머리에 쓴 것과 아이템이 같은 모양이다.
 * 그림은 tools/modelgen/santa_hat.py.
 */
public final class SantaHatModel implements ArmorRenderer {
    private static final Identifier FUR = ModReg.id("textures/entity/santa_hat/fur.png"), FUZZ = ModReg.id("textures/entity/santa_hat/fuzz.png"), CLOTH = ModReg.id("textures/entity/santa_hat/cloth.png");
    private static final int SHELLS = 14, FUZZES = 3;
    /** 털의 길이 (머리 픽셀). */
    private static final float BRIM_FUR = 1.25f, POM_FUR = 1.45f, POM_CORE = 1.25f;
    /** 털 테: 가운데 줄의 반지름과 모서리의 둥근 정도, 높이, 앞이 들린 기울기, 단면의 반지름. */
    private static final float RING = 4.95f, CORNER = 5, BRIM_Y = 6.7f, TILT = 0.10f, THICK = 0.95f, TALL = 1.45f;
    /** 머리에 붙은 천의 단: {높이, 반지름, 모서리, x, z}. 이어서 꼬리의 마디가 온다. */
    private static final float[][] CROWN = {{7.2f, 4.65f, 5.5f, 0, 0}, {8.05f, 5.10f, 5.2f, 0, 0}, {8.9f, 5.25f, 4.6f, 0.02f, -0.02f}, {9.8f, 4.75f, 3.6f, 0.08f, -0.08f}, {10.6f, 3.95f, 2.7f, 0.2f, -0.18f}};

    /** 가까이·중간·멀리: 털의 겹을 줄인다. */
    private static final GeoBuffers.Part[] BRIM = {brim(40, 13, 1), brim(28, 9, 2), brim(16, 3, SHELLS)}, POMPOM = {pompom(5, 1), pompom(4, 2), pompom(2, SHELLS)};

    /** 사람마다의 꼬리. */
    private static final Map<Integer, SantaTail> TAILS = new HashMap<>();
    private static final Vector3f DOWN = new Vector3f(0, -1, 0);

    private SantaHatModel() {}

    public static void init() {
        ArmorRenderer.register(new SantaHatModel(), Souvenirs.SANTA_HAT);
        SpecialModelRenderersAccessor.newyearcountdown$idMapper().put(ModReg.id("santa_hat"), Unbaked.MAP_CODEC);
    }

    // ------------------------------------------------------------------ 그리기

    @Override
    public void render(PoseStack m, SubmitNodeCollector collector, ItemStack stack, HumanoidRenderState state, EquipmentSlot slot, int light, HumanoidModel<HumanoidRenderState> model) {
        if (slot != EquipmentSlot.HEAD) return;
        m.pushPose();
        model.root().translateAndRotate(m);
        model.head.translateAndRotate(m);
        m.scale(1 / 16f, -1 / 16f, -1 / 16f);   // 머리 좌표(아래가 +y)를 모자 좌표로
        Vector3f[] tail;
        boolean world = MeshGpu.collecting();
        Matrix4f pose = m.last().pose();
        if (world && state instanceof AvatarRenderState a) {
            if (TAILS.size() > 128) TAILS.clear();
            float size = pose.getColumn(0, new Vector3f()).length();
            tail = TAILS.computeIfAbsent(a.id, i -> new SantaTail()).move(state.ageInTicks / 20.0, state.x / size, state.y / size, state.z / size, turn(pose));
        } else if (world) tail = SantaTail.still(turn(pose).transpose().transform(new Vector3f(DOWN)));
        else tail = SantaTail.still(new Matrix3f().rotateX(state.xRot * -0.0174533f).transform(new Vector3f(DOWN)));
        double far = world ? state.distanceToCameraSq : 0;
        draw(m, collector, light, tail, far < 8 * 8 ? 0 : far < 22 * 22 ? 1 : 2);
        m.popPose();
    }

    private static Matrix3f turn(Matrix4f pose) {
        Vector3f x = pose.getColumn(0, new Vector3f()).normalize(), y = pose.getColumn(1, new Vector3f()).normalize();
        Vector3f z = new Vector3f(x).cross(y).normalize();
        return new Matrix3f(x, new Vector3f(z).cross(x), z);
    }

    private static void draw(PoseStack m, SubmitNodeCollector collector, int light, Vector3f[] tail, int level) {
        GeoBuffers b = new GeoBuffers();
        BRIM[level].draw(b, m, light);
        cloth(b, m, light, tail, level);
        m.pushPose();
        Vector3f c = tail[SantaTail.N - 1], d = new Vector3f(c).sub(tail[SantaTail.N - 2]).normalize();
        m.translate(c.x, c.y, c.z);
        m.rotate(new org.joml.Quaternionf().rotationTo(DOWN, d));
        POMPOM[level].draw(b, m, light);
        m.popPose();
        b.flush(collector);
    }

    // ------------------------------------------------------------------ 천

    private static Vector3f at(Vector3f[] p, int i, float t) {
        Vector3f a = p[Math.max(0, i - 1)], b = p[i], c = p[Math.min(p.length - 1, i + 1)], d = p[Math.min(p.length - 1, i + 2)];
        float t2 = t * t, t3 = t2 * t;
        return new Vector3f(a).mul(-0.5f * t3 + t2 - 0.5f * t).fma(1.5f * t3 - 2.5f * t2 + 1, b).fma(-1.5f * t3 + 2 * t2 + 0.5f * t, c).fma(0.5f * t3 - 0.5f * t2, d);
    }

    /** 둥근 네모의 한 점까지의 거리 (반지름 1). */
    private static float round(float c, float s, float n) {
        return (float) Math.pow(Math.pow(Math.abs(c), n) + Math.pow(Math.abs(s), n), -1 / n);
    }

    private static void cloth(GeoBuffers b, PoseStack m, int light, Vector3f[] tail, int level) {
        int around = level == 0 ? 28 : level == 1 ? 18 : 10, parts = level == 0 ? 3 : level == 1 ? 2 : 1;
        int crown = CROWN.length, tube = SantaTail.N - 1, rings = crown + tube * parts + 1;
        // 꼬리 곡선이 머리 위에서 매끄럽게 이어지도록 마지막 단도 곡선에 넣는다
        Vector3f[] line = new Vector3f[SantaTail.N + 1];
        float[] last = CROWN[crown - 1];
        line[0] = new Vector3f(last[3], last[0], last[4]);
        System.arraycopy(tail, 0, line, 1, SantaTail.N);
        Vector3f[] mid = new Vector3f[rings];
        float[] radius = new float[rings], corner = new float[rings];
        for (int i = 0; i < crown; i++) {
            float[] c = CROWN[i];
            mid[i] = new Vector3f(c[3], c[0], c[4]);
            radius[i] = c[1];
            corner[i] = c[2];
        }
        for (int k = 1; k <= tube * parts + 1; k++) {
            float s = k == tube * parts + 1 ? tube + 0.6f : k / (float) parts;
            int i = Math.min(tube, (int) s);
            float t = s - i, r0 = i == 0 ? last[1] : SantaTail.REST[i - 1][3], r1 = SantaTail.REST[Math.min(SantaTail.N - 1, i)][3];
            mid[crown + k - 1] = at(line, i, t);
            radius[crown + k - 1] = r0 + (r1 - r0) * t;
            corner[crown + k - 1] = Math.max(2, last[2] - s * 0.7f);
        }
        // 고리마다의 방향: 앞 고리의 방향을 꺾인 만큼만 돌려 비틀리지 않게 한다
        Vector3f[] pos = new Vector3f[rings * around], nrm = new Vector3f[rings * around];
        Vector3f x = new Vector3f(1, 0, 0), z = new Vector3f(0, 0, 1), was = new Vector3f(0, 1, 0);
        float[] v = new float[rings];
        float along = 0;
        for (int i = 0; i < rings; i++) {
            Vector3f dir = i < 2 ? new Vector3f(0, 1, 0) : new Vector3f(mid[Math.min(rings - 1, i + 1)]).sub(mid[i - 1]).normalize();
            org.joml.Quaternionf q = new org.joml.Quaternionf().rotationTo(was, dir);
            q.transform(x);
            q.transform(z);
            was = dir;
            if (i > 0) along += mid[i].distance(mid[i - 1]);
            v[i] = along;
            float soft = Math.clamp((along - 2) / 4, 0, 1);
            for (int j = 0; j < around; j++) {
                double a = j * Math.PI * 2 / around;
                float c = (float) Math.cos(a), s = (float) Math.sin(a);
                // 천의 주름: 둘레를 도는 큰 물결과, 접히는 곳의 잔주름
                float fold = 1 + soft * (0.055f * (float) Math.sin(3 * a + along * 0.55) + 0.045f * (float) Math.sin(along * 2.3 + 1.6 * Math.sin(a + 0.8)));
                float r = radius[i] * round(c, s, corner[i]) * fold;
                pos[i * around + j] = new Vector3f(mid[i]).fma(c * r, x).fma(s * r, z);
            }
        }
        for (int i = 0; i < rings; i++) for (int j = 0; j < around; j++) {
            Vector3f du = new Vector3f(pos[i * around + (j + 1) % around]).sub(pos[i * around + (j + around - 1) % around]);
            Vector3f dv = new Vector3f(pos[Math.min(rings - 1, i + 1) * around + j]).sub(pos[Math.max(0, i - 1) * around + j]);
            Vector3f n = dv.cross(du);
            nrm[i * around + j] = n.lengthSquared() < 1e-9f ? new Vector3f(0, 1, 0) : n.normalize();
        }
        PoseStack.Pose e = m.last();
        for (int layer = 0; layer <= (level == 0 ? FUZZES : 0); layer++) {
            VertexConsumer vc = b.getBuffer(RenderTypes.entityCutout(layer == 0 ? CLOTH : FUZZ));
            float off = layer * 0.11f, v0 = layer == 0 ? 0 : (layer - 1f) / FUZZES, vk = (layer == 0 ? 1 : 1f / FUZZES) / along * 0.999f;
            for (int i = 0; i + 1 < rings; i++) for (int j = 0; j < around; j++) {
                put(vc, e, pos, nrm, i, j, around, off, j / (float) around, v0 + v[i] * vk, light);
                put(vc, e, pos, nrm, i + 1, j, around, off, j / (float) around, v0 + v[i + 1] * vk, light);
                put(vc, e, pos, nrm, i + 1, j + 1, around, off, (j + 1) / (float) around, v0 + v[i + 1] * vk, light);
                put(vc, e, pos, nrm, i, j + 1, around, off, (j + 1) / (float) around, v0 + v[i] * vk, light);
            }
        }
    }

    private static void put(VertexConsumer vc, PoseStack.Pose e, Vector3f[] pos, Vector3f[] nrm, int i, int j, int around, float off, float u, float v, int light) {
        Vector3f p = pos[i * around + j % around], n = nrm[i * around + j % around];
        vertex(vc, e, p.x + n.x * off, p.y + n.y * off, p.z + n.z * off, n, u, v, light);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose e, float x, float y, float z, Vector3f n, float u, float v, int light) {
        vc.addVertex(e, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, n.x, n.y, n.z);
    }

    // ------------------------------------------------------------------ 털

    /** 털의 겹 (0 = 뿌리 바로 위): 그림에서의 세로 자리와 높이(0..1). 맨 속은 구멍 없는 천. */
    private interface Surface {
        /** 면의 자리 (i j) 에서 높이 h(0..1) 인 점을 at 에, 법선을 n 에 담는다. */
        void at(int i, int j, float h, Vector3f at, Vector3f n);
    }

    private static void fur(BellModel.Painter p, int w, int h, int every, Surface s, float u0, float du, float v0, float dv, int wrap) {
        Vector3f[] at = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()}, n = {new Vector3f(), new Vector3f(), new Vector3f(), new Vector3f()};
        for (int k = -1; k < SHELLS; k += k < 0 ? 1 : every) {
            boolean core = k < 0;
            if (!core && every >= SHELLS) break;
            // 맨 속은 털 사이로 보이는 그늘진 바탕. 멀리서는 이것만 털 길이의 반쯤 부풀려 그린다
            int g = core ? every >= SHELLS ? 0xFFF4F1EA : 0xFFD6D2CC : -1;
            p.use(core ? JjanTableRenderer.WHITE : FUR, g);
            VertexConsumer vc = p.buffer();
            float high = core ? every >= SHELLS ? 0.55f : 0 : (k + 1f) / SHELLS;
            for (int i = 0; i < w; i++) for (int j = 0; j < h; j++) {
                for (int c = 0; c < 4; c++) s.at(i + (c == 1 || c == 2 ? 1 : 0), j + (c >= 2 ? 1 : 0), high, at[c], n[c]);
                // 털은 빛이 스며 아래쪽도 덜 어둡다: 법선을 조금 위로 돌린다
                Vector3f flat = new Vector3f(n[0]).add(n[1]).add(n[2]).add(n[3]).normalize().add(0, 0.85f, 0).normalize();
                // 면이 법선 쪽을 보게 도는 차례를 맞춘다 (뒤집히면 속이 비치고 거꾸로 어두워진다)
                boolean turn = new Vector3f(at[1]).sub(at[0]).cross(new Vector3f(at[2]).sub(at[0])).dot(n[0]) < 0;
                for (int e = 0; e < 4; e++) {
                    int c = turn ? 3 - e : e;
                    float u = u0 + (i % wrap + (c == 1 || c == 2 ? 1 : 0)) * du, v = v0 + (j + (c >= 2 ? 1 : 0)) * dv;
                    vc.addVertex(p.m.last(), at[c].x, at[c].y, at[c].z).setColor(g).setUv(core ? 0.5f : u, core ? 0.5f : (k + Math.clamp(v, 0.002f, 0.998f)) / SHELLS)
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(p.light).setNormal(p.m.last(), flat.x, flat.y, flat.z);
                }
            }
        }
    }

    private static GeoBuffers.Part brim(int around, int tall, int every) {
        // 둘레를 같은 길이로 나눈다: 모서리에서 털이 몰리지 않게
        int fine = 2000;
        float[] sum = new float[fine + 1], px = new float[fine + 1], pz = new float[fine + 1];
        for (int i = 0; i <= fine; i++) {
            double a = i * Math.PI * 2 / fine;
            float c = (float) Math.cos(a), s = (float) Math.sin(a), r = RING * round(c, s, CORNER);
            px[i] = c * r;
            pz[i] = s * r;
            if (i > 0) sum[i] = sum[i - 1] + (float) Math.hypot(px[i] - px[i - 1], pz[i] - pz[i - 1]);
        }
        int[] step = new int[around + 1];
        for (int i = 1, f = 0; i <= around; i++) {
            while (f < fine && sum[f] < sum[fine] * i / around) f++;
            step[i] = f;
        }
        return new GeoBuffers.Part(p -> fur(p, around, tall, every, (i, j, h, at, n) -> {
            int f = step[i % around], a = (f + fine - 8) % fine, b = (f + 8) % fine;
            float tx = px[b] - px[a], tz = pz[b] - pz[a], len = (float) Math.hypot(tx, tz), ox = tz / len, oz = -tx / len;
            double q = Math.toRadians(-118 + 236.0 * j / tall), turn = f * Math.PI * 2 / fine;
            float out = (float) Math.cos(q), up = (float) Math.sin(q);
            n.set(ox * out / THICK, up / TALL, oz * out / THICK).normalize();
            // 손으로 누빈 듯 고르지 않은 두께와 털 길이
            float puff = 1 + 0.07f * (float) Math.sin(turn * 5 + 1) + 0.05f * (float) Math.sin(turn * 9 + 4), fur = BRIM_FUR * (0.88f + 0.14f * (float) Math.sin(turn * 7 + j)) * h;
            at.set(px[f] + ox * out * THICK * puff, BRIM_Y + up * TALL * puff, pz[f] + oz * out * THICK * puff).fma(fur, n);
            at.y += at.z * TILT - 0.35f * h * h;
        }, 0, 4f / around, 0.1f, 0.62f / tall, around / 4));
    }

    private static GeoBuffers.Part pompom(int cut, int every) {
        return new GeoBuffers.Part(p -> {
            for (int face = 0; face < 6; face++) {
                int side = face;
                fur(p, cut, cut, every, (i, j, h, at, n) -> {
                    float a = (float) Math.tan((i / (float) cut - 0.5) * Math.PI / 2), b = (float) Math.tan((j / (float) cut - 0.5) * Math.PI / 2);
                    switch (side) {
                        case 0 -> n.set(1, b, -a);
                        case 1 -> n.set(-1, b, a);
                        case 2 -> n.set(a, 1, -b);
                        case 3 -> n.set(a, -1, b);
                        case 4 -> n.set(a, b, 1);
                        default -> n.set(-a, b, -1);
                    }
                    n.normalize();
                    float tuft = 0.86f + 0.14f * (float) Math.sin(n.x * 5 + 1) * (float) Math.cos(n.y * 6 + n.z * 4);
                    at.set(n).mul(POM_CORE + POM_FUR * tuft * h);
                }, 0.03f + (side % 2) * 0.5f, 0.42f / cut, 0.02f + side / 2 * 0.32f, 0.31f / cut, cut);
            }
        });
    }

    // ------------------------------------------------------------------ 아이템

    public record Unbaked() implements NoDataSpecialModelRenderer.Unbaked {
        public static final MapCodec<Unbaked> MAP_CODEC = MapCodec.unit(new Unbaked());

        @Override
        public SpecialModelRenderer<Void> bake(SpecialModelRenderer.BakingContext ctx) {
            return new Item();
        }

        @Override
        public MapCodec<Unbaked> type() {
            return MAP_CODEC;
        }
    }

    /** 아이템: 모델 칸(0..1)에 모자 전체가 들어가게 줄여 놓는다. */
    private static final class Item implements NoDataSpecialModelRenderer {
        private static final Vector3f[] STILL = SantaTail.still(DOWN);
        private static final float SIZE = 1 / 17.5f, CX = 2.6f, CY = 9.9f;

        @Override
        public void submit(PoseStack m, SubmitNodeCollector collector, int light, int overlay, boolean foil, int outline) {
            m.pushPose();
            m.translate(0.5f, 0.5f, 0.5f);
            m.scale(SIZE, SIZE, SIZE);
            m.translate(-CX, -CY, 0);
            draw(m, collector, light, STILL, 0);
            m.popPose();
        }

        @Override
        public void getExtents(Consumer<Vector3fc> out) {
            for (int i = 0; i < 8; i++) out.accept(new Vector3f(i & 1, i >> 1 & 1, i >> 2));
        }
    }
}
