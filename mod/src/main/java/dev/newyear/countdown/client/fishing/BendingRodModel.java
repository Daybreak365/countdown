package dev.newyear.countdown.client.fishing;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.newyear.countdown.client.fireworks.Sparklers;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.cuboid.ItemTransform;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * 바닐라 낚싯대 그림 그대로, 줄을 던져 둔 동안만 휘고 움직이는 모형 (assets/minecraft/items/fishing_rod.json 이 바닐라 모형을 감싼다).
 *
 * <p>던져 둔 낚싯대 그림(fishing_rod_cast)의 점마다 바닐라가 만드는 것과 같은 상자를 만들고, 대를 따라 꼭짓점을 휜 자리로 옮긴다. 휘지 않으면 바닐라와
 * 같은 모양이다. 그림은 리소스팩에서 읽으므로 낚싯대 그림을 바꾼 팩에서도 그 그림이 휜다. 그린 변환으로 대 끝의 자리를 재서 줄을 그릴 곳을 알려 준다.
 */
public final class BendingRodModel implements ItemModel {
    record Arg(BendingRodModel model, int holder, boolean first, boolean left) {}

    private static final Renderer RENDERER = new Renderer();
    private static final Vector3fc[] EXTENTS = {new Vector3f(-0.5f), new Vector3f(1.5f)};
    private static final Identifier PICTURE = Identifier.withDefaultNamespace("textures/item/fishing_rod_cast.png");
    /** 바닐라 item/handheld_rod 의 손 자세. */
    private static final ItemTransform FIRST = new ItemTransform(new Vector3f(0, 90, 25), new Vector3f(0, 1.6f / 16, 0.8f / 16), new Vector3f(0.68f)),
            THIRD = new ItemTransform(new Vector3f(0, 90, 55), new Vector3f(0, 4f / 16, 2.5f / 16), new Vector3f(0.85f));

    private final ItemModel vanilla;
    private @Nullable List<Quad> quads;

    private BendingRodModel(ItemModel vanilla) {
        this.vanilla = vanilla;
    }

    public record Unbaked(ItemModel.Unbaked model) implements ItemModel.Unbaked {
        public static final MapCodec<Unbaked> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(ItemModels.CODEC.fieldOf("model").forGetter(Unbaked::model)).apply(i, Unbaked::new));

        @Override
        public MapCodec<Unbaked> type() {
            return MAP_CODEC;
        }

        @Override
        public ItemModel bake(BakingContext context, Matrix4fc transformation) {
            return new BendingRodModel(model.bake(context, transformation));
        }

        @Override
        public void resolveDependencies(ResolvableModel.Resolver resolver) {
            model.resolveDependencies(resolver);
        }
    }

    @Override
    public void update(ItemStackRenderState output, ItemStack item, ItemModelResolver resolver, ItemDisplayContext context, @Nullable ClientLevel level,
                       @Nullable ItemOwner owner, int seed) {
        boolean first = context.firstPerson(), third = context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        if (!(first || third) || owner == null || !(owner.asLivingEntity() instanceof Player p) || !FishingAnim.bends(p) || p.getItemInHand(FishingAnim.hand(p)) != item) {
            vanilla.update(output, item, resolver, context, level, owner, seed);
            return;
        }
        output.appendModelIdentityElement(this);
        ItemStackRenderState.LayerRenderState layer = output.newLayer();
        layer.setUsesBlockLight(false);
        layer.setExtents(() -> EXTENTS);
        layer.setItemTransform(first ? FIRST : THIRD);
        if (item.hasFoil()) layer.setFoilType(ItemStackRenderState.FoilType.STANDARD);
        layer.setupSpecialModel(RENDERER, new Arg(this, p.getId(), first, context.leftHand()));
    }

    // ------------------------------------------------------------------ 그림 → 상자

    /** 면 하나: 꼭짓점 넷 (0 ~ 1 모형 좌표)과 색. */
    private record Quad(float[] at, int color) {}

    private static final float BACK = 7.5f / 16, FRONT = 8.5f / 16;

    private List<Quad> quads() {
        if (quads != null) return quads;
        List<Quad> out = new ArrayList<>();
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(PICTURE); NativeImage img = NativeImage.read(in)) {
            int n = img.getWidth(), h = Math.min(n, img.getHeight());
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < n; x++) {
                    int c = img.getPixel(x, y);
                    if (c >>> 24 < 26) continue;
                    c |= 0xFF000000;
                    float x0 = x / (float) n, x1 = (x + 1) / (float) n, y0 = 1 - (y + 1) / (float) h, y1 = 1 - y / (float) h;
                    out.add(new Quad(new float[] {x0, y0, FRONT, x1, y0, FRONT, x1, y1, FRONT, x0, y1, FRONT}, c));
                    out.add(new Quad(new float[] {x1, y0, BACK, x0, y0, BACK, x0, y1, BACK, x1, y1, BACK}, c));
                    if (empty(img, x - 1, y, n, h)) out.add(new Quad(new float[] {x0, y0, BACK, x0, y0, FRONT, x0, y1, FRONT, x0, y1, BACK}, c));
                    if (empty(img, x + 1, y, n, h)) out.add(new Quad(new float[] {x1, y0, FRONT, x1, y0, BACK, x1, y1, BACK, x1, y1, FRONT}, c));
                    if (empty(img, x, y - 1, n, h)) out.add(new Quad(new float[] {x0, y1, FRONT, x1, y1, FRONT, x1, y1, BACK, x0, y1, BACK}, c));
                    if (empty(img, x, y + 1, n, h)) out.add(new Quad(new float[] {x0, y0, BACK, x1, y0, BACK, x1, y0, FRONT, x0, y0, FRONT}, c));
                }
            }
        } catch (Exception e) {
            com.mojang.logging.LogUtils.getLogger().warn("낚싯대 그림을 읽지 못했습니다", e);
        }
        return quads = out;
    }

    private static boolean empty(NativeImage img, int x, int y, int w, int h) {
        return x < 0 || y < 0 || x >= w || y >= h || img.getPixel(x, y) >>> 24 < 26;
    }

    // ------------------------------------------------------------------ 휨

    /** 손잡이를 쥔 자리와 거기서 대 끝까지의 길이. 대는 그림의 왼쪽 아래에서 오른쪽 위로 곧게 간다. */
    private static final float GRIP = 0.22f, LENGTH = 0.99f;
    private static final int STEPS = 24;

    /** 휜 대의 가운데 선: 자리(x, y, z)와 그 자리의 방향. */
    private static final class Curve {
        final Vector3f[] at = new Vector3f[STEPS + 1], dir = new Vector3f[STEPS + 1];

        Curve(FishingAnim.Pose a, boolean left) {
            double s = Math.sqrt(0.5);
            // d 대가 뻗은 쪽, e 줄이 당기는 쪽(앞·아래), z 옆
            Vector3f d = new Vector3f((float) s, (float) s, 0), e = new Vector3f((float) s, (float) -s, 0);
            double lift = Math.toRadians(a.lift());
            Vector3f base = new Vector3f(d).mul((float) Math.cos(lift)).fma((float) -Math.sin(lift), e);
            // 위아래 축 둘레로 눕힌다 (손 자세가 그림을 25도 기울여 놓았다)
            base.rotateAxis((float) Math.toRadians(left ? -a.yaw() : a.yaw()), 0.42f, 0.907f, 0);
            Vector3f to = new Vector3f(e).mul(0.9f).fma(0.25f, d).add(0, 0, (float) (Math.sin(Math.toRadians(a.side())) * (left ? -1 : 1))).normalize();
            Vector3f p = new Vector3f(GRIP, GRIP, 0.5f);
            for (int i = 0; i <= STEPS; i++) {
                float t = i / (float) STEPS, w = a.bend() * (float) Math.pow(Math.max(0, t - 0.08f), 1.6);
                dir[i] = new Vector3f(base).lerp(to, Math.max(-0.5f, Math.min(0.9f, w))).normalize();
                at[i] = new Vector3f(p);
                p.fma(LENGTH / STEPS, dir[i]);
            }
        }

        /** 모형 좌표의 점을 휜 자리로 옮긴다. */
        Vector3f map(float x, float y, float z, Vector3f out) {
            float s = (float) Math.sqrt(0.5), along = ((x - GRIP) + (y - GRIP)) * s, off = ((x - GRIP) - (y - GRIP)) * s;
            float f = Math.max(0, Math.min(STEPS, along / LENGTH * STEPS));
            int i = Math.min(STEPS - 1, (int) f);
            Vector3f d = new Vector3f(dir[i]).lerp(dir[i + 1], f - i).normalize();
            Vector3f side = new Vector3f(0, 0, 1).fma(-d.z, d).normalize(), across = new Vector3f(d).cross(side);
            out.set(at[i]).lerp(at[i + 1], f - i);
            if (along < 0) out.fma(along, d);
            else if (along > LENGTH) out.fma(along - LENGTH, d);
            return out.fma(off, across).fma(z - 0.5f, side);
        }
    }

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
            Curve curve = new Curve(FishingAnim.pose(arg.holder, arg.first), arg.left);
            Vector3f tip = curve.map(14.6f / 16, 14.6f / 16, 0.5f, new Vector3f());
            pose.last().pose().transformPosition(tip);
            if (Sparklers.phase != 0) FishingAnim.tip(arg.holder, tip, Sparklers.phase == 2);
            List<Quad> quads = arg.model.quads();
            collector.submitCustomGeometry(pose, foil ? RenderTypes.itemCutoutGlint(FishModels.WHITE) : RenderTypes.entityCutout(FishModels.WHITE), (p, vc) -> {
                Vector3f a = new Vector3f(), b = new Vector3f(), c = new Vector3f(), d = new Vector3f();
                for (Quad q : quads) {
                    float[] v = q.at;
                    curve.map(v[0], v[1], v[2], a);
                    curve.map(v[3], v[4], v[5], b);
                    curve.map(v[6], v[7], v[8], c);
                    curve.map(v[9], v[10], v[11], d);
                    Vector3f n = new Vector3f(c).sub(a).cross(new Vector3f(d).sub(b));
                    if (n.lengthSquared() > 1e-12f) n.normalize();
                    vertex(vc, p, a, v[0], v[1], n, q.color, light, overlay);
                    vertex(vc, p, b, v[3], v[4], n, q.color, light, overlay);
                    vertex(vc, p, c, v[6], v[7], n, q.color, light, overlay);
                    vertex(vc, p, d, v[9], v[10], n, q.color, light, overlay);
                }
            });
        }
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose pose, Vector3f p, float u, float v, Vector3f n, int color, int light, int overlay) {
        vc.addVertex(pose, p.x, p.y, p.z).setColor(color).setUv(u, v).setOverlay(overlay == 0 ? OverlayTexture.NO_OVERLAY : overlay).setLight(light).setNormal(pose, n.x, n.y, n.z);
    }
}
