package dev.newyear.countdown.client.fishing;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.newyear.countdown.fishing.FishRules.Kind;
import dev.newyear.countdown.fishing.FloatEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 바닐라 찌와 줄, 그리고 그 밑의 물고기. 물고기는 다가올 때부터 진짜 그 물고기의 그림자로 보이고, 빛나는 물고기는 물속에서도 은은하게 빛난다.
 * 줄은 늘어질수록 처지고, 팽팽해질수록 곧아지며 흰색에서 주황·빨강으로 바뀐다.
 */
public class FloatRenderer extends EntityRenderer<FloatEntity, FloatRenderer.State> {
    public static class State extends EntityRenderState {
        FloatEntity entity;
        float pt;
    }

    private static final RenderType HOOK = RenderTypes.entityCutoutCull(Identifier.withDefaultNamespace("textures/entity/fishing/fishing_hook.png"));
    /** 물속 그림자의 색과 남기는 원래 색. */
    private static final int DEEP = 0x14304A;
    private static final float SHADE = 0.34f;
    /** 그림자를 수면에서 이만큼 띄운다. */
    static final double SURFACE = 0.012;

    public FloatRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        shadowRadius = 0;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(FloatEntity entity, State state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.entity = entity;
        state.pt = partialTicks;
    }

    @Override
    public boolean shouldRender(FloatEntity entity, Frustum frustum, double x, double y, double z, float partialTicks) {
        return true;   // 찌가 화면 밖이어도 줄과 물고기는 보일 수 있다
    }

    @Override
    public void submit(State state, PoseStack m, SubmitNodeCollector collector, CameraRenderState camera) {
        FloatEntity e = state.entity;
        float pt = state.pt, t = e.phaseTicks + pt, age = e.tickCount + pt;
        Player owner = e.getPlayerOwner();
        Vec3 base = e.getPosition(pt);
        byte phase = e.phase();
        float tension = 0;
        // 찌의 자리: 물결에 까딱이고, 건드리면 톡 잠기고, 물면 쑥 끌려 들어간다
        Vec3 at = base;
        double bob = 0.02 * Math.sin(age * 0.13), water = 0;
        boolean air = false;
        switch (phase) {
            case FloatEntity.FLY -> bob = 0;
            case FloatEntity.APPROACH -> bob -= 0.11 * pulse(e.nibbleTicks + pt, 6);
            case FloatEntity.BITE -> {
                bob = -0.34 * Math.min(1, t / 2) + 0.05 * Math.sin(t * 2.6);
                tension = 0.5f;
            }
            case FloatEntity.FIGHT -> {
                Vec3 mine = FishingClient.mine(e, pt);
                if (mine != null) at = mine;
                FishingClient.Tug g = FishingClient.tug(e, pt);
                tension = g.tension();
                bob = -0.12 + 0.05 * Math.sin(t * 1.3);
                water = at.y - base.y;
                air = g.leap() >= 0;
                // 뛰어오르면 줄도 함께 떠오른다
                if (air) at = at.add(0, jump(FishModels.shown(e.length()), g.leap()), 0);
            }
            default -> {
            }
        }
        // 멀리서도 입질이 보이게 찌를 멀수록 크게 그린다
        float big = phase == FloatEntity.FLY ? 1 : Mth.clamp((float) camera.pos.distanceTo(at) / 6, 1, 2.2f);
        bob *= big;
        m.pushPose();
        m.translate(at.x - base.x, at.y - base.y, at.z - base.z);
        fish(e, owner, phase, t, at, m, collector, state.lightCoords, pt, camera.pos.y > at.y);
        if (phase < FloatEntity.LAND && !air) {
            m.pushPose();
            m.translate(0, bob + 0.1 * big, 0);
            m.scale(0.5f * big, 0.5f * big, 0.5f * big);
            m.rotate(camera.orientation);
            hook(m, collector, state.lightCoords);
            m.popPose();
        }
        m.popPose();
        if (owner != null && phase < FloatEntity.LAND) {
            Vec3 from = FishingAnim.tipOf(owner, camera, pt), to = air ? at.add(0, 0.15, 0) : at.add(0, bob + 0.22 * big, 0);
            float sag = switch (phase) {
                case FloatEntity.FLY -> 0.25f;
                case FloatEntity.BITE -> 0.1f;
                case FloatEntity.FIGHT -> Math.max(0, 0.45f - tension);
                default -> 0.55f;
            };
            line(m, collector, from.subtract(base), to.subtract(base), sag, phase == FloatEntity.FIGHT ? tension : 0, phase == FloatEntity.FLY ? -1000 : water + 0.02);
        }
        super.submit(state, m, collector, camera);
    }

    /** 건드린 뒤 n 틱 동안 0 → 1 → 0. */
    private static double pulse(float t, float n) {
        return t < 0 || t > n ? 0 : Math.sin(Math.PI * Math.sqrt(t / n));
    }

    /** 바닐라 찌 그림. */
    private static void hook(PoseStack m, SubmitNodeCollector collector, int light) {
        collector.submitCustomGeometry(m, HOOK, (p, vc) -> {
            corner(vc, p, light, 0, 0, 0, 1);
            corner(vc, p, light, 1, 0, 1, 1);
            corner(vc, p, light, 1, 1, 1, 0);
            corner(vc, p, light, 0, 1, 0, 0);
        });
    }

    private static void corner(VertexConsumer vc, PoseStack.Pose p, int light, float x, float y, float u, float v) {
        vc.addVertex(p, x - 0.5f, y - 0.5f, 0).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
    }

    /** 뛰어오른 높이(칸). */
    private static double jump(float size, float leap) {
        return (0.9 + size * 0.8) * 4 * leap * (1 - leap);
    }

    // ------------------------------------------------------------------ 물고기

    private static void fish(FloatEntity e, @Nullable Player owner, byte phase, float t, Vec3 at, PoseStack m, SubmitNodeCollector collector,
                             int light, float pt, boolean above) {
        Kind k = e.kind();
        if (k == null) return;
        float size = FishModels.shown(e.length());
        // 다가오는 방향은 물고기마다 다르다
        double a = (e.getId() * 2.399 + e.length() * 0.37) % (Math.PI * 2), hx = Math.cos(a), hz = Math.sin(a);
        Vec3 off;
        float phi, amp = 0.10f, curve = 0, scale = size;
        double depth = 0.16 + size * 0.22;
        switch (phase) {
            case FloatEntity.APPROACH -> {
                float u = Mth.clamp(t / 24, 0, 1), s = 1 - (1 - u) * (1 - u);
                // 찌 옆에 머물다가 건드릴 때마다 다가선다
                double d = Mth.lerp(s, 5.2, 0.34 + 0.16 * Math.sin(t * 0.13)) - 0.26 * pulse(e.nibbleTicks + pt, 7) + size * 0.5;
                off = new Vec3(-hx * d, -depth, -hz * d);
                phi = t * (0.35f + 0.55f * (1 - s));
                amp = 0.07f + 0.06f * (1 - s);
                scale = size * Mth.clamp(t / 6, 0.05f, 1);
            }
            case FloatEntity.BITE -> {
                off = new Vec3(-hx * size * 0.42, -depth - 0.1, -hz * size * 0.42);
                phi = t * 1.5f;
                amp = 0.14f;
            }
            case FloatEntity.FIGHT -> {
                FishingClient.Tug g = FishingClient.tug(e, pt);
                Vec3 away = owner == null ? new Vec3(hx, 0, hz) : at.subtract(owner.getPosition(pt)).multiply(1, 0, 1);
                if (away.lengthSqr() < 1e-4) away = new Vec3(hx, 0, hz);
                away = away.normalize();
                double turn = g.side() * 0.9;
                hx = away.x * Math.cos(turn) - away.z * Math.sin(turn);
                hz = away.x * Math.sin(turn) + away.z * Math.cos(turn);
                boolean run = g.running();
                if (g.leap() >= 0) {
                    airborne(k, size, g.leap(), t, away, m, collector, light);
                    return;
                }
                off = new Vec3(hx * size * 0.4, -depth * (run ? 0.9 : 0.55), hz * size * 0.4);
                phi = t * (run ? 1.9f : 0.9f);
                amp = run ? 0.16f : 0.10f;
                curve = -g.side() * 0.12f;
            }
            case FloatEntity.LAND -> {
                leap(e, owner, k, size, t, at, m, collector, light, pt);
                return;
            }
            case FloatEntity.LOST -> {
                float s = t / 8;
                off = new Vec3(hx * (0.4 + 5 * s), -depth - 0.5 * s, hz * (0.4 + 5 * s));
                phi = t * 2f;
                amp = 0.18f;
                scale = size * Mth.clamp(1.3f - s, 0.05f, 1);
            }
            default -> {
                return;
            }
        }
        m.pushPose();
        m.translate(off.x, above ? SURFACE : off.y, off.z);
        m.rotate(Axis.YP.rotation((float) Math.atan2(hz, -hx)));
        m.scale(scale, above ? 1 : scale, scale);
        shadow(k, m, collector, light, phi, amp, curve, above);
        m.popPose();
    }

    /** 바늘을 털려고 뛰어오른 물고기: 물 밖이라 진짜 모습이 다 보인다. */
    private static void airborne(Kind k, float size, float leap, float t, Vec3 away, PoseStack m, SubmitNodeCollector collector, int light) {
        m.pushPose();
        m.translate(0, 0.1, 0);
        m.rotate(Axis.YP.rotation((float) Math.atan2(away.z, -away.x) + 1.1f));
        m.rotate(Axis.ZP.rotation(1.15f - 2.3f * leap));
        m.rotate(Axis.XP.rotation(0.45f * Mth.sin(t * 1.9f)));
        m.scale(size, size, size);
        FishModels.Model model = FishModels.get(k);
        FishModels.Look look = new FishModels.Look(t * 2.6f, k.junk() ? 0 : 0.26f, 0, 1, 0);
        collector.submitCustomGeometry(m, RenderTypes.entityCutout(FishModels.WHITE), (p, vc) -> FishModels.draw(vc, p, model, light, look));
        m.popPose();
    }

    /** 물속의 물고기: 물 위에서 보면 수면에 비친 그림자, 물속에서 보면 푸르스름한 몸. (물은 반투명이어도 짙어서 물속의 몸은 위에서 거의 안 보인다) */
    static void shadow(Kind k, PoseStack m, SubmitNodeCollector collector, int light, float phi, float amp, float curve, boolean above) {
        FishModels.Model model = FishModels.get(k);
        FishModels.Look look = new FishModels.Look(phi, k.junk() ? 0 : amp, curve, SHADE, DEEP);
        float wide = FishModels.flat(k) ? 1 : 1.35f;
        collector.submitCustomGeometry(m, RenderTypes.entityCutout(FishModels.WHITE), (p, vc) -> {
            if (above) FishModels.shadow(vc, p, model, light, look, wide);
            else FishModels.draw(vc, p, model, light, look);
        });
    }

    /** 물 밖으로 뛰어올라 퍼덕이며 낚시꾼의 손으로 날아온다. */
    private static void leap(FloatEntity e, @Nullable Player owner, Kind k, float size, float t, Vec3 at, PoseStack m, SubmitNodeCollector collector, int light, float pt) {
        float u = Mth.clamp(t / (FloatEntity.LAND_TICKS - 2), 0, 1);
        Vec3 to = owner == null ? new Vec3(0, 1, 0) : owner.getPosition(pt).add(0, owner.getBbHeight() * 0.5, 0).subtract(at);
        Vec3 flat = to.multiply(1, 0, 1);
        double len = flat.length(), stop = Math.max(0, len - 0.9) / Math.max(1e-3, len);
        double s = u * u * (3 - 2 * u), high = 1.3 + size * 0.5 + len * 0.10;
        double hand = 0.45 * s;   // 오른손 쪽으로
        Vec3 p = new Vec3(to.x * stop * s + hand * (len < 1e-3 ? 0 : flat.z / len), Math.max(0, to.y) * s + high * 4 * u * (1 - u) * (1 - 0.35 * u), to.z * stop * s + hand * (len < 1e-3 ? 0 : -flat.x / len));
        double hx = len < 1e-3 ? 1 : flat.x / len, hz = len < 1e-3 ? 0 : flat.z / len;
        m.pushPose();
        m.translate(p.x, p.y, p.z);
        m.rotate(Axis.YP.rotation((float) Math.atan2(hz, -hx) + 0.9f * u));
        m.rotate(Axis.ZP.rotation(-1.1f + 2.2f * u));
        m.rotate(Axis.XP.rotation(0.5f * Mth.sin(t * 0.9f)));
        // 코앞까지 온 큰 물고기가 화면을 덮지 않게, 다가올수록 작아지며 손으로 들어온다
        float near = Mth.clamp((1 - u) / 0.5f, 0.05f, 1);
        float shrink = size * near;
        m.scale(shrink, shrink, shrink);
        FishModels.Model model = FishModels.get(k);
        FishModels.Look look = new FishModels.Look(t * 1.7f, k.junk() ? 0 : 0.18f, 0, 1, 0);
        collector.submitCustomGeometry(m, RenderTypes.entityCutout(FishModels.WHITE), (pose, vc) -> FishModels.draw(vc, pose, model, light, look));
        m.popPose();
    }

    // ------------------------------------------------------------------ 줄

    /** 낚싯대 끝에서 찌까지. 늘어진 줄은 수면(water) 위에 얹힌다. */
    private static void line(PoseStack m, SubmitNodeCollector collector, Vec3 a, Vec3 b, float sag, float tension, double water) {
        float width = Minecraft.getInstance().gameRenderer.gameRenderState().windowRenderState.appropriateLineWidth;
        int color = tension < 0.7f ? 0xFFF2F6FA : tension < 1 ? mix(0xFFF2F6FA, 0xFFFFA23A, (tension - 0.7f) / 0.3f) : mix(0xFFFFA23A, 0xFFFF3030, Math.min(1, (tension - 1) / 0.15f));
        double drop = Math.min(1.6, a.distanceTo(b) * 0.16) * sag;
        int n = 20;
        collector.submitCustomGeometry(m, RenderTypes.lines(), (p, vc) -> {
            Vec3 last = a;
            for (int i = 1; i <= n; i++) {
                double u = i / (double) n;
                Vec3 q = a.lerp(b, u).add(0, -drop * 4 * u * (1 - u), 0);
                if (i < n && q.y < water) q = new Vec3(q.x, water, q.z);
                Vec3 d = q.subtract(last).normalize();
                vertex(vc, p, last, d, color, width);
                vertex(vc, p, q, d, color, width);
                last = q;
            }
        });
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose p, Vec3 at, Vec3 n, int color, float width) {
        vc.addVertex(p, (float) at.x, (float) at.y, (float) at.z).setColor(color).setNormal(p, (float) n.x, (float) n.y, (float) n.z).setLineWidth(width);
    }

    private static int mix(int a, int b, float t) {
        int r = Mth.lerpInt(t, a >> 16 & 255, b >> 16 & 255), g = Mth.lerpInt(t, a >> 8 & 255, b >> 8 & 255), bl = Mth.lerpInt(t, a & 255, b & 255);
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }
}
