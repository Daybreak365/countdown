package dev.newyear.countdown.client.fishing;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.serialization.MapCodec;
import dev.newyear.countdown.fishing.Catch;
import dev.newyear.countdown.fishing.FishItem;
import dev.newyear.countdown.fishing.FishRules.Kind;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemModel;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

/**
 * 물고기 아이템: 복셀 모양을 그대로 그린다. 인벤토리에서는 칸에 꽉 차게, 손·바닥·액자에서는 길이에 맞는 크기로 그려서
 * 큰 물고기는 정말로 크다. 아이템 액자에 넣으면 벽에 건 물고기 장식이 된다.
 */
public final class FishItemModel implements ItemModel {
    record Arg(Kind kind, int mm, ItemDisplayContext context) {}

    private static final FishItemModel INSTANCE = new FishItemModel();
    private static final Renderer RENDERER = new Renderer();

    /** 길이 0 은 도감에서 아직 못 본 물고기: 윤곽만. */
    private static final FishModels.Look UNKNOWN = new FishModels.Look(0, 0, 0, 0, 0x5F8096);

    private FishItemModel() {}

    public record Unbaked() implements ItemModel.Unbaked {
        public static final MapCodec<Unbaked> MAP_CODEC = MapCodec.unit(new Unbaked());

        @Override
        public MapCodec<Unbaked> type() {
            return MAP_CODEC;
        }

        @Override
        public ItemModel bake(BakingContext context, Matrix4fc transformation) {
            FishModels.clear();
            return INSTANCE;
        }

        @Override
        public void resolveDependencies(ResolvableModel.Resolver resolver) {}
    }

    @Override
    public void update(ItemStackRenderState output, ItemStack item, ItemModelResolver resolver, ItemDisplayContext context, @Nullable ClientLevel level,
                       @Nullable ItemOwner owner, int seed) {
        Catch c = FishItem.catchOf(item);
        Kind kind = c == null || c.kind() == null ? Kind.SMELT : c.kind();
        Arg arg = new Arg(kind, c == null ? kind.length : c.mm(), context);
        output.appendModelIdentityElement(this);
        output.appendModelIdentityElement(arg);
        ItemStackRenderState.LayerRenderState layer = output.newLayer();
        layer.setUsesBlockLight(context != ItemDisplayContext.GUI);   // 칸에서는 앞에서 고르게 비춘다
        float r = Math.min(1f, FishModels.shown(arg.mm) / 2);
        layer.setExtents(() -> new Vector3fc[] {new Vector3f(0.5f - r, 0.3f, 0.5f - r), new Vector3f(0.5f + r, 0.7f, 0.5f + r)});
        layer.setupSpecialModel(RENDERER, arg);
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
            FishModels.Model m = FishModels.get(arg.kind);
            FishModels.Look look = arg.mm == 0 ? UNKNOWN : FishModels.Look.STILL;
            pose.pushPose();
            pose.translate(0.5f, 0.5f, 0.5f);
            place(arg, m, pose);
            collector.submitCustomGeometry(pose, RenderTypes.entityCutout(FishModels.WHITE), (p, vc) -> FishModels.draw(vc, p, m, light, look, arg.context != ItemDisplayContext.GUI));
            pose.popPose();
        }
    }

    private static void place(Arg arg, FishModels.Model m, PoseStack pose) {
        boolean flat = FishModels.flat(arg.kind);
        float size = FishModels.shown(arg.mm);
        ItemDisplayContext c = arg.context;
        switch (c) {
            case GUI -> {
                // 칸에 꽉 차게: 비스듬히 놓고 화면에서 차지하는 너비·높이로 크기를 맞춘다
                float ax = flat ? 58 : 16, ay = 28;
                double cy = Math.cos(Math.toRadians(ay)), sy = Math.sin(Math.toRadians(ay)), cx = Math.cos(Math.toRadians(ax)), sx = Math.sin(Math.toRadians(ax));
                double w = cy + m.depth() * sy, h = m.height() * cx + (sy + m.depth() * cy) * sx;
                float s = (float) (0.98 / Math.max(w, h));
                pose.rotate(Axis.XP.rotationDegrees(ax));
                pose.rotate(Axis.YP.rotationDegrees(ay));
                pose.scale(s, s, s);
            }
            case FIRST_PERSON_RIGHT_HAND, FIRST_PERSON_LEFT_HAND -> {
                float s = Math.min(1.15f, size) * 0.72f, side = c.leftHand() ? -1 : 1;
                pose.translate(-0.10f * side, 0.12f, -0.10f);
                pose.rotate(Axis.YP.rotationDegrees(side > 0 ? -18 : 198));
                pose.rotate(Axis.XP.rotationDegrees(flat ? 40 : 6));
                pose.rotate(Axis.ZP.rotationDegrees(-10));
                pose.scale(s, s, s);
            }
            case THIRD_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND -> {
                // 꼬리를 쥐고 늘어뜨린다 (팔 방향이 -z)
                float s = Math.min(0.95f, size);   // 긴 물고기가 땅에 박히지 않게
                pose.translate(0, 0.02f, 0.06f - s * 0.46f);
                pose.rotate(Axis.YP.rotationDegrees(-90));
                pose.scale(s, s, s);
            }
            case FIXED -> {
                // 액자: 벽에 건 장식. 액자가 반으로 줄이므로 두 배로 그리고, 벽에 파묻히지 않게 앞(-z)으로 민다
                float s = size * 2;
                pose.translate(0, 0, -(flat ? m.height() : m.depth()) * s / 2 + 0.02f);
                pose.rotate(Axis.YP.rotationDegrees(180));
                if (flat) pose.rotate(Axis.XP.rotationDegrees(90));
                pose.scale(s, s, s);
            }
            case HEAD -> {
                pose.translate(0, 0.55f, 0);
                pose.rotate(Axis.YP.rotationDegrees(-90));
                pose.scale(size, size, size);
            }
            default -> pose.scale(size, size, size);
        }
    }
}
