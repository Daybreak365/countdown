package dev.newyear.countdown.client.fishing;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.newyear.countdown.fishing.FishRules.Kind;
import dev.newyear.countdown.fishing.SchoolEntity;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/** 물고기 떼: 물속을 빙빙 도는 그림자들과, 이따금 물 위로 튀어 오르는 작은 물고기. 멀리서도 저기 고기가 모였다는 것이 보인다. */
public class SchoolRenderer extends EntityRenderer<SchoolEntity, SchoolRenderer.State> {
    public static class State extends EntityRenderState {
        float life;
        int seed;
    }

    private static final Kind[] KINDS = {Kind.CHUB, Kind.TROUT, Kind.SMELT, Kind.CRUCIAN, Kind.TROUT, Kind.CHUB, Kind.MASU, Kind.SMELT};
    /** 한 마리가 튀어 오르는 간격과 공중에 머무는 시간 (틱). */
    private static final float EVERY = 34, AIR = 15;

    public SchoolRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(SchoolEntity entity, State state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.life = entity.life + partialTicks;
        state.seed = entity.getId();
    }

    @Override
    public boolean shouldRender(SchoolEntity entity, Frustum frustum, double x, double y, double z, float partialTicks) {
        return frustum.isVisible(new AABB(entity.position(), entity.position()).inflate(SchoolEntity.RADIUS + 1, 2, SchoolEntity.RADIUS + 1));
    }

    @Override
    public void submit(State s, PoseStack m, SubmitNodeCollector collector, CameraRenderState camera) {
        boolean above = camera.pos.y > s.y;
        float t = s.life, show = Mth.clamp(Math.min(t / 20, (SchoolEntity.LIFE - t) / 20), 0.02f, 1);
        for (int i = 0; i < KINDS.length; i++) {
            float r = 0.7f + (i * 0.618f % 1) * 1.5f, dir = i % 3 == 0 ? -1 : 1;
            double a = i * 2.4 + s.seed + dir * t * (0.034 + 0.012 * (i % 4)), size = 0.52 + 0.17 * (i % 3);
            double hx = -Math.sin(a) * dir, hz = Math.cos(a) * dir;
            m.pushPose();
            m.translate(Math.cos(a) * r, above ? FloatRenderer.SURFACE + 0.004 * i : -0.22 - 0.09 * (i % 4), Math.sin(a) * r);
            m.rotate(Axis.YP.rotation((float) Math.atan2(hz, -hx)));
            m.scale((float) size * show, above ? 1 : (float) size * show, (float) size * show);
            FloatRenderer.shadow(KINDS[i], m, collector, s.lightCoords, t * 0.8f + i, 0.12f, -dir * 0.05f, above);
            m.popPose();
        }
        // 튀어 오르는 물고기
        float jump = t % EVERY;
        if (jump < AIR) {
            int n = (int) (t / EVERY);
            double a = n * 2.1 + s.seed, u = jump / AIR, r = 0.9;
            double hx = Math.cos(a + 1.9), hz = Math.sin(a + 1.9);
            m.pushPose();
            m.translate(Math.cos(a) * r + hx * (u - 0.5) * 1.1, 2.6 * u * (1 - u) - 0.1, Math.sin(a) * r + hz * (u - 0.5) * 1.1);
            m.rotate(Axis.YP.rotation((float) Math.atan2(hz, -hx)));
            m.rotate(Axis.ZP.rotation((float) (-1.1 + 2.2 * u)));
            m.scale(0.38f, 0.38f, 0.38f);
            FishModels.Model model = FishModels.get(n % 2 == 0 ? Kind.SMELT : Kind.CHUB);
            FishModels.Look look = new FishModels.Look(t * 1.8f, 0.16f, 0, 1, 0);
            collector.submitCustomGeometry(m, RenderTypes.entityCutout(FishModels.WHITE), (p, vc) -> FishModels.draw(vc, p, model, s.lightCoords, look));
            m.popPose();
        }
        super.submit(s, m, collector, camera);
    }
}
