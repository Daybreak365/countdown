package dev.newyear.countdown.client;

import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.jjan.JjanCatalog;
import dev.newyear.countdown.jjan.JjanLayout;
import dev.newyear.countdown.jjan.JjanPackets;
import dev.newyear.countdown.jjan.JjanRules;
import dev.newyear.countdown.jjan.JjanTableEntity;
import dev.newyear.countdown.jjan.JjanTables;
import net.minecraft.client.Minecraft;
import java.util.function.Function;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 짠 시점에서 앉은 내 모습. 바닐라는 1인칭이면 카메라 주인(나)을 그리지 않지만, 짠 시점은 카메라가 자리 뒤 위로 떠나므로
 * 카메라가 내 눈에서 충분히 떨어져 있으면 내 몸도 그린다 (LevelExtractorMixin). 둘러보기·앉기·일어나기처럼 카메라가 눈으로 오가면 흐려지며 사라진다.
 * 탁자 위의 잔이나 내 안주 접시를 내 머리·몸통이 가리면 반투명하게 그린다: 바닐라가 관전자에게 투명 상태의 플레이어를 보여 주는 길을 빌리되
 * (AvatarRendererMixin), 불투명도를 정하고 잔보다 늦게 그려 잔이 비쳐 보이게 한다 (LivingEntityRendererMixin). 반투명일 땐 갑옷·든 물건은 그리지 않는다.
 */
public final class JjanSelf {
    /** 카메라가 내 눈에서 NEAR 블록 안이면 안 보이고, FAR 블록 밖이면 다 보인다. */
    private static final double NEAR = 0.7, FAR = 1.4;
    /** 잔·접시를 가릴 때의 불투명도 (머리 겉층·머리·몸통이 겹쳐 보이므로 낮게. 바닐라 관전자 시점의 투명 플레이어와 같다). */
    private static final float GHOST = 0.15f;

    private static float alpha, cover;
    private static long lastNanos;

    private JjanSelf() {}

    static void reset() {
        alpha = cover = 0;
        lastNanos = 0;
    }

    /**
     * 짠 카메라를 정한 뒤 매 프레임 부른다. eye = 바닐라 1인칭 카메라(내 눈), cam = 짠 카메라.
     * be·snap 은 앉아 있을 때만 (일어나는 중이면 null: 가릴 잔이 없다).
     */
    static void update(Vec3 eye, Vec3 cam, JjanTableEntity be, JjanPackets.SeatSnap snap) {
        long now = System.nanoTime();
        double dt = lastNanos == 0 ? 0 : Math.min(0.1, (now - lastNanos) / 1e9);
        lastNanos = now;
        Minecraft mc = Minecraft.getInstance();
        float far = (float) smooth((eye.distanceTo(cam) - NEAR) / (FAR - NEAR));
        boolean covers = be != null && snap != null && mc.player != null && coversTable(eye, mc.player.getEyeHeight(), cam, be, snap);
        cover += ((covers ? 1 : 0) - cover) * (float) (1 - Math.exp(-dt * 10));
        alpha = far * Mth.lerp(cover, 1f, GHOST);
    }

    /** 내 몸이 이 탁자의 잔(누구 것이든)이나 내 안주 접시를 가리는지. */
    private static boolean coversTable(Vec3 eye, double eyeHeight, Vec3 cam, JjanTableEntity be, JjanPackets.SeatSnap mine) {
        JjanTables.Def def = be.def();
        if (mine.seat() >= 0 && mine.seat() < def.seats.size()) {
            double[] a = def.anju(mine.seat());
            if (blocks(eye, eyeHeight, cam, JjanLayout.toWorld(be.getBlockPos(), be.facing(), a[0], def.top + 0.05, a[1]))) return true;
        }
        if (be.clientSnap == null) return false;
        for (JjanPackets.SeatSnap s : be.clientSnap.seats()) {
            JjanCatalog.Glass g = JjanClient.glassOf(s);
            if (g == null) continue;
            double[] p = JjanClient.glassAt(be, s);
            double h = g.height() * JjanRules.GLASS_SCALE;
            for (double k : new double[]{0.4, 0.75, 1.0}) {   // 밑동이 조금 가리는 건 괜찮다: 잔의 위쪽을 본다
                if (blocks(eye, eyeHeight, cam, JjanLayout.toWorld(be.getBlockPos(), be.facing(), p[0], p[1] + h * k, p[2]))) return true;
            }
        }
        return false;
    }

    /**
     * cam 에서 target 을 볼 때 앉은 내 머리·몸통이 가리는지. eye = 내 눈 (몸 가운데 위), eyeHeight = 발에서 눈까지.
     * 앉은 플레이어 모델: 엉덩이가 발 + 0.75, 어깨가 + 1.5, 머리가 + 1.5 ~ 2.0 (모자 겉층 포함해 조금 넉넉히). 몸이 어느 쪽을 보든 덮도록 정사각형으로 잡는다.
     */
    static boolean blocks(Vec3 eye, double eyeHeight, Vec3 cam, Vec3 target) {
        double feet = eye.y - eyeHeight;
        AABB head = new AABB(eye.x - 0.3, feet + 1.45, eye.z - 0.3, eye.x + 0.3, feet + 2.05, eye.z + 0.3);
        AABB body = new AABB(eye.x - 0.45, feet + 0.7, eye.z - 0.45, eye.x + 0.45, feet + 1.5, eye.z + 0.45);
        return head.clip(cam, target).isPresent() || body.clip(cam, target).isPresent();
    }

    // ------------------------------------------------------------------ 렌더러가 묻는 것

    /** 이번 프레임에 내 몸을 그리는지 (짠 화면의 "내 모습 숨기기" 로 끌 수 있다). */
    public static boolean shown() {
        return ClientConfig.get().jjanShowSelf && JjanCamera.active() && alpha > 0.02f;
    }

    /** 내 몸을 반투명하게 그리는지 (잔을 가리거나, 카메라가 눈 가까이로 오가는 중). */
    public static boolean ghost(Entity entity) {
        Minecraft mc = Minecraft.getInstance();
        return entity == mc.player && shown() && alpha < 0.98f;
    }

    /** 이 렌더 상태가 반투명하게 그릴 내 몸인지 (AvatarRendererMixin 이 투명 상태로 바꿔 둔 것). */
    public static boolean isGhost(LivingEntityRenderState state) {
        Minecraft mc = Minecraft.getInstance();
        return state instanceof AvatarRenderState a && mc.player != null && a.id == mc.player.getId()
                && state.isInvisible && !state.isInvisibleToPlayer && shown() && alpha < 0.98f;
    }

    /** 반투명한 내 몸의 색 (흰색에 불투명도). */
    public static int ghostColor() {
        return (Mth.clamp((int) (alpha * 255), 8, 255) << 24) | 0xFFFFFF;
    }

    /** 깊이를 남기지 않는 반투명 몸: 몸 너머의 시가와 연기가 몸 모양으로 잘려 나가지 않는다. */
    private static final RenderPipeline CLEAR = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.ENTITY_SNIPPET)
            .withLocation(ModReg.id("pipeline/jjan_self")).withShaderDefine("ALPHA_CUTOUT", 0.1F)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER1).withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)).build());
    private static final Function<Identifier, RenderType> CLEAR_TYPE = Util.memoize(id -> RenderType.create("newyearcountdown_jjan_self",
            RenderSetup.builder(CLEAR).setOitPipelines(RenderPipelines.OIT_ENTITY_CULL).withTexture("Sampler0", id).useLightmap().useOverlay().sortOnUpload().createRenderSetup()));

    /** 반투명한 내 몸을 그릴 방식. 거의 또렷한 동안과 쉐이더팩이 켜진 동안은 바닐라 것 그대로. */
    public static RenderType ghostType(LivingEntityRenderState state, RenderType vanilla) {
        return alpha < 0.35f && !ShaderPacks.active() && state instanceof AvatarRenderState a ? CLEAR_TYPE.apply(a.skin.body().texturePath()) : vanilla;
    }

    private static double smooth(double t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
