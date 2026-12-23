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
 * 산타 모자. 구름처럼 몽글몽글한 흰 테와 큼직한 방울(한 번 만들어 두고 다시 쓴다), 짧고 통통한 붉은 고깔.
 * 사람 스킨과 어울리게 굵은 점의 그림을 쓴다. 붉은 천은 {@link SantaTail} 이 정한 꼬리를 따라 프레임마다 다시 만든다. 머리에 쓴 것과 아이템이 같은 모양이다.
 * 그림은 tools/modelgen/santa_hat.py.
 */
public final class SantaHatModel implements ArmorRenderer {
    private static final Identifier FLUFF = ModReg.id("textures/entity/santa_hat/fluff.png"), CLOTH = ModReg.id("textures/entity/santa_hat/cloth.png");
    /** 그림 fluff.png 한 장이 덮는 크기 (머리 픽셀). */
    private static final float TILE = 16;
    /** 흰 테: 가운데 줄의 반지름과 모서리의 둥근 정도, 높이, 앞이 들린 기울기, 단면의 반지름, 몽글몽글한 덩이의 수와 깊이. */
    private static final float RING = 4.75f, CORNER = 4.2f, BRIM_Y = 7.0f, TILT = 0.09f, THICK = 1.5f, TALL = 1.65f, PUFF = 0.34f;
    private static final int PUFFS = 12;
    /** 방울의 반지름. */
    private static final float POM = 2.1f;
    /** 머리에 붙은 천의 단: {높이, 반지름, 모서리, x, z}. 이어서 꼬리의 마디가 온다. */
    private static final float[][] CROWN = {{7.2f, 4.5f, 4.2f, 0, 0}, {8.4f, 4.75f, 4.0f, 0, 0}, {9.4f, 4.5f, 3.4f, 0.05f, -0.03f}, {10.5f, 3.95f, 2.8f, 0.2f, -0.1f}};

    /** 가까이·중간·멀리. */
    private static final GeoBuffers.Part[] BRIM = {brim(84, 12), brim(56, 8), brim(28, 5)}, POMPOM = {pompom(8), pompom(5), pompom(3)};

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
        int around = level == 0 ? 24 : level == 1 ? 16 : 10, parts = level == 0 ? 4 : level == 1 ? 2 : 1;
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
            for (int j = 0; j < around; j++) {
                double a = j * Math.PI * 2 / around;
                float c = (float) Math.cos(a), s = (float) Math.sin(a);
                float r = radius[i] * round(c, s, corner[i]);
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
        VertexConsumer vc = b.getBuffer(RenderTypes.entityCutout(CLOTH));
        float vk = 0.999f / along;
        for (int i = 0; i + 1 < rings; i++) for (int j = 0; j < around; j++) {
            put(vc, e, pos, nrm, i, j, around, j / (float) around, v[i] * vk, light);
            put(vc, e, pos, nrm, i + 1, j, around, j / (float) around, v[i + 1] * vk, light);
            put(vc, e, pos, nrm, i + 1, j + 1, around, (j + 1) / (float) around, v[i + 1] * vk, light);
            put(vc, e, pos, nrm, i, j + 1, around, (j + 1) / (float) around, v[i] * vk, light);
        }
    }

    private static void put(VertexConsumer vc, PoseStack.Pose e, Vector3f[] pos, Vector3f[] nrm, int i, int j, int around, float u, float v, int light) {
        Vector3f p = pos[i * around + j % around], n = nrm[i * around + j % around];
        vertex(vc, e, p.x, p.y, p.z, n, u, v, light);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose e, float x, float y, float z, Vector3f n, float u, float v, int light) {
        vc.addVertex(e, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(e, n.x, n.y, n.z);
    }

    // ------------------------------------------------------------------ 폭신한 흰 부분

    private interface Surface {
        void at(int i, int j, Vector3f at);
    }

    /**
     * w × h 칸의 면. 법선은 이웃 점에서 셈해 매끄럽게 밝아진다 (loop = 가로가 한 바퀴 도는 면).
     * uw·vh = 면 전체에 그림이 몇 칸 들어가는지.
     */
    private static void fluff(BellModel.Painter p, int w, int h, boolean loop, Surface s, float uw, float vh) {
        Vector3f[][] at = new Vector3f[w + 1][h + 1], n = new Vector3f[w + 1][h + 1];
        for (int i = 0; i <= w; i++) for (int j = 0; j <= h; j++) s.at(i, j, at[i][j] = new Vector3f());
        for (int i = 0; i <= w; i++) for (int j = 0; j <= h; j++) {
            Vector3f a = at[i > 0 ? i - 1 : loop ? w - 1 : 0][j], b = at[i < w ? i + 1 : loop ? 1 : w][j];
            n[i][j] = new Vector3f(b).sub(a).cross(new Vector3f(at[i][Math.min(h, j + 1)]).sub(at[i][Math.max(0, j - 1)])).normalize();
        }
        p.use(FLUFF, -1);
        VertexConsumer vc = p.buffer();
        for (int i = 0; i < w; i++) for (int j = 0; j < h; j++) for (int c = 0; c < 4; c++) {
            int x = i + (c == 1 || c == 2 ? 1 : 0), y = j + (c >= 2 ? 1 : 0);
            // 그림 한 칸을 넘는 곳에서는 면 단위로 되돌아온다
            float u = x * uw / w - (float) Math.floor(i * uw / w + 1e-4f), v = y * vh / h - (float) Math.floor(j * vh / h + 1e-4f);
            Vector3f q = at[x][y], lit = new Vector3f(n[x][y]).add(0, 0.45f, 0).normalize();   // 아래쪽도 너무 어둡지 않게
            vc.addVertex(p.m.last(), q.x, q.y, q.z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(p.light).setNormal(p.m.last(), lit.x, lit.y, lit.z);
        }
    }

    private static GeoBuffers.Part brim(int around, int tall) {
        // 둘레를 같은 길이로 나눈다: 덩이의 크기가 모서리에서도 고르게
        int fine = 2016;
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
        return new GeoBuffers.Part(p -> fluff(p, around, tall, true, (i, j, at) -> {
            int f = step[i % around], a = (f + fine - 8) % fine, b = (f + 8) % fine;
            float tx = px[b] - px[a], tz = pz[b] - pz[a], len = (float) Math.hypot(tx, tz), ox = tz / len, oz = -tx / len;
            double q = Math.toRadians(125 - 250.0 * j / tall);
            float out = (float) Math.cos(q), up = (float) Math.sin(q);
            // 구름 같은 덩이: 덩이마다 볼록하고 사이가 살짝 들어간다
            float bump = 1 - PUFF + PUFF * 1.35f * (float) Math.sqrt(Math.abs(Math.sin(Math.PI * PUFFS * (i % around) / around)));
            at.set(px[f] + ox * out * THICK * bump, BRIM_Y + up * TALL * (0.45f + 0.55f * bump), pz[f] + oz * out * THICK * bump);
            at.y += at.z * TILT;
        }, 2 * Math.round(sum[fine] / TILE), 0.5f));
    }

    private static GeoBuffers.Part pompom(int cut) {
        return new GeoBuffers.Part(p -> {
            for (int face = 0; face < 6; face++) {
                int side = face;
                fluff(p, cut, cut, false, (i, j, at) -> {
                    float a = (float) Math.tan((i / (float) cut - 0.5) * Math.PI / 2), b = (float) Math.tan((j / (float) cut - 0.5) * Math.PI / 2);
                    switch (side) {
                        case 0 -> at.set(1, b, -a);
                        case 1 -> at.set(-1, b, a);
                        case 2 -> at.set(a, 1, -b);
                        case 3 -> at.set(a, -1, b);
                        case 4 -> at.set(a, b, 1);
                        default -> at.set(-a, b, -1);
                    }
                    at.normalize().mul(POM);
                }, 0.5f, 0.5f);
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
        private static final float SIZE = 1 / 16.5f, CX = 1.5f, CY = 10.1f;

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
