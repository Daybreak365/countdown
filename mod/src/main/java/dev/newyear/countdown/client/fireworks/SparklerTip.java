package dev.newyear.countdown.client.fireworks;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.serialization.MapCodec;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.mixin.SpecialModelRenderersAccessor;
import dev.newyear.countdown.sparkler.Sparkler;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperties;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * 스파클러 아이템 모델의 두 조각.
 * <ul>
 * <li>{@code newyearcountdown:sparkler_burn}: 탄 비율(-1 = 안 붙음, 0..1). 아이템 모델이 약이 타 들어간 그림을 고른다.</li>
 * <li>{@code newyearcountdown:sparkler_tip}: 아무것도 그리지 않는 특수 모델. 아이템을 그리는 바로 그 변환으로 타는 끝의 위치를 재어
 *     {@link Sparklers} 에 알린다. 1인칭 손·3인칭 손·땅에 떨어진 것·액자 모두 실제로 그려진 자리에서 불티가 나온다.</li>
 * </ul>
 */
public final class SparklerTip {
    private SparklerTip() {}

    /** 텍스처(16×16)에서 약이 시작하는 끝(맨 위 오른쪽)과 약이 끝나는 곳. 철사는 왼쪽 아래 손잡이에서 대각선으로 오른다. */
    static final float TOP_X = 13.5f, TOP_Y = 2.5f, END_X = 6.5f, END_Y = 9.5f;

    public static void register() {
        RangeSelectItemModelProperties.ID_MAPPER.put(ModReg.id("sparkler_burn"), Burn.MAP_CODEC);
        SpecialModelRenderersAccessor.newyearcountdown$idMapper().put(ModReg.id("sparkler_tip"), Unbaked.MAP_CODEC);
    }

    /** 탄 비율 f 일 때 타는 끝의 모델 좌표(0..1). */
    static void tipLocal(float f, Vector3f out) {
        float px = TOP_X + (END_X - TOP_X) * f, py = TOP_Y + (END_Y - TOP_Y) * f;
        out.set(px / 16f, 1f - py / 16f, 0.5f);
    }

    public record Burn() implements RangeSelectItemModelProperty {
        public static final MapCodec<Burn> MAP_CODEC = MapCodec.unit(new Burn());

        @Override
        public float get(ItemStack stack, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
            return Sparkler.burnt(stack, FwClock.nowMs());
        }

        @Override
        public MapCodec<Burn> type() {
            return MAP_CODEC;
        }
    }

    record Arg(int id, long lit) {}

    public record Unbaked() implements SpecialModelRenderer.Unbaked<Arg> {
        public static final MapCodec<Unbaked> MAP_CODEC = MapCodec.unit(new Unbaked());

        @Override
        public SpecialModelRenderer<Arg> bake(SpecialModelRenderer.BakingContext ctx) {
            return new Renderer();
        }

        @Override
        public MapCodec<Unbaked> type() {
            return MAP_CODEC;
        }
    }

    static final class Renderer implements SpecialModelRenderer<Arg> {
        private final Vector3f tmp = new Vector3f();

        @Override
        public @Nullable Arg extractArgument(ItemStack stack) {
            long lit = Sparkler.litAt(stack);
            return lit == 0 ? null : new Arg(Sparkler.id(stack), lit);
        }

        @Override
        public void getExtents(Consumer<Vector3fc> out) {
            out.accept(new Vector3f(TOP_X / 16f, 1f - TOP_Y / 16f, 0.5f));
        }

        @Override
        public void submit(@Nullable Arg arg, PoseStack pose, SubmitNodeCollector collector, int light, int overlay, boolean foil, int outline) {
            if (arg == null || Sparklers.phase == Sparklers.PHASE_NONE) return;
            float f = Math.max(0f, Math.min(1f, (FwClock.nowMs() - arg.lit()) / (float) Sparkler.BURN_MS));
            tipLocal(f, tmp);
            pose.last().pose().transformPosition(tmp);
            Sparklers.capture(arg.id(), arg.lit(), tmp.x, tmp.y, tmp.z);
        }
    }
}
