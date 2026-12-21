package dev.newyear.countdown.client.fishing;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.serialization.MapCodec;
import dev.newyear.countdown.client.fireworks.Sparklers;
import dev.newyear.countdown.fishing.FishRules.Rod;
import dev.newyear.countdown.fishing.WinterRodItem;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * 손에 든 낚싯대: 마디마디 휘는 대, 코르크 손잡이, 돌아가는 릴, 줄 고리를 코드로 그린다. 자세(든 각도·눕힌 쪽·휨)는 {@link FishingAnim} 이 정하고,
 * 그린 변환으로 대 끝의 자리를 재서 줄을 그릴 곳을 알려 준다. 인벤토리·바닥·액자의 그림은 아이템 모델 파일이 따로 정한다.
 *
 * <p>손 좌표: +x 오른쪽, +y 위, -z 앞. 1인칭 카메라 좌표이고, 3인칭에서도 팔을 앞으로 들면 같은 방향이다.
 */
public final class RodItemModel implements ItemModel {
    record Arg(Rod rod, int holder, boolean first, boolean left) {}

    private static final RodItemModel INSTANCE = new RodItemModel();
    private static final Renderer RENDERER = new Renderer();
    private static final Vector3fc[] EXTENTS = {new Vector3f(-1, -1, -2), new Vector3f(1, 2, 1)};

    private RodItemModel() {}

    public record Unbaked() implements ItemModel.Unbaked {
        public static final MapCodec<Unbaked> MAP_CODEC = MapCodec.unit(new Unbaked());

        @Override
        public MapCodec<Unbaked> type() {
            return MAP_CODEC;
        }

        @Override
        public ItemModel bake(BakingContext context, Matrix4fc transformation) {
            return INSTANCE;
        }

        @Override
        public void resolveDependencies(ResolvableModel.Resolver resolver) {}
    }

    @Override
    public void update(ItemStackRenderState output, ItemStack item, ItemModelResolver resolver, ItemDisplayContext context, @Nullable ClientLevel level,
                       @Nullable ItemOwner owner, int seed) {
        LivingEntity e = owner == null ? null : owner.asLivingEntity();
        Rod rod = item.getItem() instanceof WinterRodItem w ? w.rod : Rod.WINTER;
        output.appendModelIdentityElement(this);
        ItemStackRenderState.LayerRenderState layer = output.newLayer();
        layer.setUsesBlockLight(true);
        layer.setExtents(() -> EXTENTS);
        layer.setupSpecialModel(RENDERER, new Arg(rod, e instanceof Player ? e.getId() : -1, context.firstPerson(), context.leftHand()));
    }

    /** 대의 색: 손잡이, 대, 감은 실, 릴. */
    private record Skin(int grip, int blank, int wrap, int reel, int knob) {}

    private static final Skin[] SKIN = {
            new Skin(0xFFC79A64, 0xFF8A5A32, 0xFFD94A4A, 0xFFB8C0C8, 0xFF5A3A22),
            new Skin(0xFF3A4048, 0xFF2F6E8E, 0xFFEAF2F6, 0xFFC9A04A, 0xFF23303A),
            new Skin(0xFF2C1A14, 0xFF8E2A34, 0xFFE8C46A, 0xFFE8C46A, 0xFFF4F0E6)};

    /** 대의 마디 수, 길이(칸), 손잡이 길이. */
    private static final int JOINTS = 18;
    static final float LENGTH = 1.62f, GRIP = 0.26f;

    private static final class Renderer implements SpecialModelRenderer<Arg> {
        @Override
        public @Nullable Arg extractArgument(ItemStack stack) {
            return null;
        }

        @Override
        public void getExtents(Consumer<Vector3fc> out) {}

        @Override
        public void submit(@Nullable Arg arg, PoseStack pose, SubmitNodeCollector collector, int light, int overlay, boolean foil, int outline) {
            if (arg == null) return;
            FishingAnim.Pose a = FishingAnim.pose(arg.holder);
            pose.pushPose();
            pose.translate(0.5f, 0.5f, 0.5f);
            if (arg.first) pose.translate(arg.left ? 0.06f : -0.06f, -0.02f, 0.02f);
            float len = arg.first ? LENGTH : LENGTH * 1.15f;
            Vector3f[] at = shape(a, arg, len);
            Vector3f tip = new Vector3f(at[JOINTS]);
            pose.last().pose().transformPosition(tip);
            if (arg.holder >= 0 && Sparklers.phase != 0) FishingAnim.tip(arg.holder, tip, Sparklers.phase == 2);
            collector.submitCustomGeometry(pose, RenderTypes.entityCutout(FishModels.WHITE), (p, vc) -> draw(vc, p, at, SKIN[arg.rod.ordinal()], light, a.reel(), arg.left));
            pose.popPose();
        }
    }

    /** 마디 자리들: 손잡이에서 곧게 나와 끝으로 갈수록 당기는 쪽(앞·아래, 눕힌 쪽의 반대)으로 휜다. */
    private static Vector3f[] shape(FishingAnim.Pose a, Arg arg, float len) {
        // 3인칭은 팔이 이미 든 각도만큼 올라가 있어서, 손 기준으로는 늘 팔과 거의 직각이다 (FishingAnim.applyPose)
        double pitch = Math.toRadians(arg.first ? a.pitch() : 85), yaw = Math.toRadians(arg.first ? a.yaw() + (arg.left ? -7 : 7) : 0);
        Vector3f base = new Vector3f((float) (-Math.sin(yaw) * Math.cos(pitch)), (float) Math.sin(pitch), (float) (-Math.cos(yaw) * Math.cos(pitch)));
        double pull = pitch - Math.toRadians(100);
        Vector3f to = new Vector3f((float) (Math.sin(yaw) * 0.6 + Math.toRadians(a.side()) * 0.5), (float) Math.sin(pull), (float) -Math.cos(pull)).normalize();
        Vector3f[] at = new Vector3f[JOINTS + 1];
        Vector3f p = new Vector3f(base).mul(-GRIP * 0.55f);
        at[0] = new Vector3f(p);
        for (int i = 1; i <= JOINTS; i++) {
            float t = i / (float) JOINTS;
            float w = a.bend() * (float) Math.pow(Math.max(0, t - 0.12f), 1.7);
            Vector3f d = new Vector3f(base).lerp(to, Math.max(-0.6f, Math.min(0.92f, w))).normalize(len / JOINTS);
            p.add(d);
            at[i] = new Vector3f(p);
        }
        return at;
    }

    private static void draw(VertexConsumer vc, PoseStack.Pose pose, Vector3f[] at, Skin s, int light, float reel, boolean left) {
        int grip = Math.max(1, Math.round(GRIP / LENGTH * JOINTS));
        for (int i = 0; i < JOINTS; i++) {
            float t = i / (float) JOINTS, u = (i + 1) / (float) JOINTS;
            boolean g = i < grip;
            float r0 = g ? 0.021f : 0.0125f - 0.0085f * t, r1 = g ? 0.021f : 0.0125f - 0.0085f * u;
            tube(vc, pose, at[i], at[i + 1], r0, r1, g ? s.grip : s.blank, light);
        }
        // 손잡이 끝 마개, 릴 자리, 실 감은 마디와 줄 고리
        band(vc, pose, at[0], at[1], 0f, 0.14f, 0.026f, s.knob, light);
        band(vc, pose, at[grip], at[grip + 1], 0f, 0.35f, 0.018f, s.wrap, light);
        for (int i = grip + 2; i < JOINTS; i += 3) {
            float t = i / (float) JOINTS, r = 0.016f - 0.008f * t;
            band(vc, pose, at[i], at[i + 1], 0f, 0.16f, r, s.wrap, light);
            Vector3f dir = new Vector3f(at[i + 1]).sub(at[i]).normalize(), down = down(dir);
            Vector3f c = new Vector3f(at[i]).fma(r + 0.012f, down);
            cube(vc, pose, c, dir, down, 0.004f, 0.012f, 0.012f, s.reel, light);
        }
        band(vc, pose, at[JOINTS - 1], at[JOINTS], 0.86f, 1f, 0.0075f, s.wrap, light);
        // 릴: 대 아래에 매달린 몸통, 감개, 도는 손잡이
        Vector3f dir = new Vector3f(at[grip]).sub(at[grip - 1]).normalize(), down = down(dir), side = new Vector3f(dir).cross(down).normalize();
        if (left) side.negate();
        Vector3f c = new Vector3f(at[grip]).fma(-0.03f, dir).fma(0.055f, down);
        cube(vc, pose, new Vector3f(at[grip]).fma(-0.03f, dir).fma(0.03f, down), dir, down, 0.02f, 0.02f, 0.006f, s.reel, light);
        cube(vc, pose, c, dir, down, 0.030f, 0.024f, 0.022f, s.reel, light);
        cube(vc, pose, new Vector3f(c).fma(0.042f, dir), dir, down, 0.016f, 0.018f, 0.018f, 0xFFF2F2EC, light);
        cube(vc, pose, new Vector3f(c).fma(0.060f, dir), dir, down, 0.004f, 0.023f, 0.023f, s.reel, light);
        float ca = (float) Math.cos(reel), sa = (float) Math.sin(reel);
        Vector3f axis = new Vector3f(c).fma(-0.034f, side), arm = new Vector3f(dir).mul(ca).fma(sa, down), across = new Vector3f(down).mul(ca).fma(-sa, dir);
        cube(vc, pose, new Vector3f(axis).fma(0.022f, arm), arm, across, 0.026f, 0.005f, 0.004f, s.reel, light);
        cube(vc, pose, new Vector3f(axis).fma(0.046f, arm).fma(-0.014f, side), arm, across, 0.008f, 0.008f, 0.012f, s.knob, light);
    }

    private static Vector3f down(Vector3f dir) {
        Vector3f d = new Vector3f(0, -1, 0).fma(dir.y, dir);
        if (d.lengthSquared() < 1e-4f) d.set(0, 0, 1);
        return d.normalize();
    }

    /** 두 점을 잇는 네모 기둥 (옆면 넷). */
    private static void tube(VertexConsumer vc, PoseStack.Pose pose, Vector3f a, Vector3f b, float ra, float rb, int color, int light) {
        Vector3f dir = new Vector3f(b).sub(a).normalize(), v = down(dir), u = new Vector3f(dir).cross(v).normalize();
        for (int k = 0; k < 4; k++) {
            Vector3f n = k == 0 ? u : k == 1 ? v : k == 2 ? new Vector3f(u).negate() : new Vector3f(v).negate();
            Vector3f w = k == 0 ? v : k == 1 ? new Vector3f(u).negate() : k == 2 ? new Vector3f(v).negate() : u;
            quad(vc, pose, new Vector3f(a).fma(ra, n).fma(-ra, w), new Vector3f(a).fma(ra, n).fma(ra, w),
                    new Vector3f(b).fma(rb, n).fma(rb, w), new Vector3f(b).fma(rb, n).fma(-rb, w), n, color, light);
        }
    }

    /** 마디 a-b 의 t0 ~ t1 을 두른 굵은 띠. */
    private static void band(VertexConsumer vc, PoseStack.Pose pose, Vector3f a, Vector3f b, float t0, float t1, float r, int color, int light) {
        Vector3f p = new Vector3f(a).lerp(b, t0), q = new Vector3f(a).lerp(b, t1), dir = new Vector3f(q).sub(p);
        float half = dir.length() / 2;
        dir.normalize();
        cube(vc, pose, p.add(q).mul(0.5f), dir, down(dir), half, r, r, color, light);
    }

    /** 가운데 c, 축 d(반길이 hd)·v(hv)·d×v(hu) 의 상자. */
    private static void cube(VertexConsumer vc, PoseStack.Pose pose, Vector3f c, Vector3f d, Vector3f v, float hd, float hv, float hu, int color, int light) {
        Vector3f u = new Vector3f(d).cross(v).normalize();
        Vector3f[] ax = {d, v, u};
        float[] h = {hd, hv, hu};
        for (int k = 0; k < 3; k++) {
            Vector3f n = ax[k], a = ax[(k + 1) % 3], b = ax[(k + 2) % 3];
            float hn = h[k], ha = h[(k + 1) % 3], hb = h[(k + 2) % 3];
            for (int s = 1; s >= -1; s -= 2) {
                Vector3f m = new Vector3f(c).fma(hn * s, n), nn = new Vector3f(n).mul(s);
                quad(vc, pose, new Vector3f(m).fma(-ha * s, a).fma(-hb, b), new Vector3f(m).fma(ha * s, a).fma(-hb, b),
                        new Vector3f(m).fma(ha * s, a).fma(hb, b), new Vector3f(m).fma(-ha * s, a).fma(hb, b), nn, color, light);
            }
        }
    }

    private static void quad(VertexConsumer vc, PoseStack.Pose pose, Vector3f a, Vector3f b, Vector3f c, Vector3f d, Vector3f n, int color, int light) {
        vertex(vc, pose, a, 0, 1, n, color, light);
        vertex(vc, pose, b, 1, 1, n, color, light);
        vertex(vc, pose, c, 1, 0, n, color, light);
        vertex(vc, pose, d, 0, 0, n, color, light);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, Vector3f p, float u, float v, Vector3f n, int color, int light) {
        vc.addVertex(pose, p.x, p.y, p.z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, n.x, n.y, n.z);
    }
}
