package dev.newyear.countdown.client.cigar;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import dev.newyear.countdown.NewYearCountdown;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3fc;

/**
 * 연기 한 벌(유체 계산 + 그리기)을 게임 화면에 잇는다. 연기를 내는 것이 하나도 없고 남은 연기도 걷혔으면 아무것도 하지 않는다.
 */
final class CigarSmoke {
    private SmokeSim sim;
    private SmokeRender render;
    private ObjRender obj;
    private final Gpu.Ubo ubo = new Gpu.Ubo();
    private final java.util.Map<Long, Float> seen = new java.util.HashMap<>();
    private int frame;
    private final SmokeLights lights = new SmokeLights();
    private final SmokeRender.Env env = new SmokeRender.Env();
    private long lastNs;
    private float idle = 1000, still = 1000;
    private boolean failed;

    void clear() {
        if (sim != null) sim.cleared = false;
    }

    private ClientLevel level;
    int debug;

    /** 이번 프레임에 연기를 내거나 미는 것들. */
    interface Scene {
        /** 연기를 내는 것이 있거나 곧 있을 참인지. */
        boolean active();

        /** 피우거나 들고 있는 사람, 타고 있는 시가가 있는지 (연기 격자를 제 크기로 마련해 둔다). */
        default boolean busy() {
            return true;
        }

        /** 물건을 곱게 그려야 할 만큼 가까운 소품이 보이는지. */
        default boolean inView(double range) {
            return true;
        }

        /** 지금 연기나 열을 내는 것이 있는지 (input 을 부른 뒤에 묻는다). 없으면 얼마 뒤 유체 계산을 쉰다. */
        default boolean smoking() {
            return true;
        }

        SmokeSim.StepInput input(SmokeSim sim, CameraRenderState cam, float dt);

        /** 불씨·라이터 불처럼 아주 가까운 빛. */
        void nearLights(List<SmokeLights.Light> out);

        /** 시가·손·소품을 그릴 목록에 넣는다 (카메라 자리는 빼고 넣는다). */
        void objects(ObjRender o, CommandEncoder enc, CameraRenderState cam, float dt);

        /** 물건 빛의 벽 가림을 잴 자리. */
        /** 그리다가 잘못되어 끈다. */
        default void fail() {}

        net.minecraft.world.phys.Vec3 focus(CameraRenderState cam);
    }

    void frame(CameraRenderState cam, Scene scene, int tier) {
        frame(cam, scene, tier, -1);
    }

    /** step 이 0 이상이면 벽시계 대신 그만큼(초)만 흐른다 (영상 만들기). */
    void frame(CameraRenderState cam, Scene scene, int tier, float step) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || failed && mc.level == level) return;
        long now = System.nanoTime();
        float dt = lastNs == 0 ? 0 : Math.min(0.1f, (now - lastNs) / 1e9f);
        lastNs = now;
        if (mc.isPaused()) dt = 0;
        if (step >= 0) dt = step;
        if (mc.level != level) {
            close();
            level = mc.level;
            failed = false;
        }
        boolean active = scene.active(), smoky = dev.newyear.countdown.client.ClientConfig.get().cigarSmoke;
        idle = active ? 0 : idle + dt;
        boolean smoked = still <= 75 && smoky;
        if (step < 0) tier = Math.max(0, tier - lighten(mc, dt));
        // 방에 남은 연기는 1분 반쯤이면 눈에 띄지 않을 만큼 옅어진다
        if (idle > 90) {
            if (sim != null) close();
            return;
        }
        if (!active && !smoked) return;      // 보일 소품도 연기도 없다
        RenderTarget main = mc.gameRenderer.mainRenderTarget();
        if (main.getColorTexture() == null || main.getDepthTexture() == null) return;
        try {
            ready(scene, tier, smoky && (smoked || scene.busy()));
            sim.rain = mc.level.getRainLevel(1);
            sim.ease = render.ease = step < 0 ? ease : 0;
            CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
            ObjRender.preload();
            sim.timer.begin(enc);
            SmokeSim.StepInput in = scene.input(sim, cam, dt);
            still = scene.smoking() ? 0 : still + dt;
            boolean quiet = still > 75 || !smoky;
            if (quiet) sim.cleared = false;
            else sim.advance(enc, mc.level, dt, in);
            lights.update(mc.level, cam.pos.x, cam.pos.y, cam.pos.z);
            List<SmokeLights.Light> near = new ArrayList<>(), all = lights.collect(SmokeLights.MAX, new ArrayList<>());
            scene.nearLights(near);
            environment(mc, scene.focus(cam));
            obj.clear();
            obj.lamps = !near.isEmpty();
            scene.objects(obj, enc, cam, dt);
            GpuTextureView bloom = null;
            if (!obj.empty()) {
                Vec3 f = scene.focus(cam);
                float[] vis = visibility(all, f, dt);
                Matrix4f clip = new Matrix4f(cam.projectionMatrix).mul(cam.viewRotationMatrix);
                GpuBufferSlice u = SmokeRender.ubo(enc, ubo, cam, null, ZERO, ZERO, SmokeRender.TIERS[sim.tier], clip, 0, 0, 0, 0, all, vis, near, here, sunSeen(f), ++frame, sim.simTime, debug);
                bloom = obj.render(enc, main, cam, u, sim.timer);
            }
            render.debug = debug;
            render.near = near;
            render.render(enc, main, cam, all, env, bloom, quiet);
        } catch (Throwable t) {
            failed = true;
            NewYearCountdown.LOGGER.error("[시가] 연기를 그리지 못해 끕니다", t);
            close();
            scene.fail();
        }
    }

    private boolean fine;

    /** 연기가 없으면 격자는 가장 작은 것으로 둔다 (소품만 보이는 라운지에서 그래픽 메모리와 시간을 아낀다). */
    private void ready(Scene scene, int tier, boolean smoke) {
        int want = smoke ? tier : 0;
        if (sim == null || sim.tier != want) {
            if (render != null) render.close();
            if (sim != null) sim.close();
            sim = new SmokeSim(want);
            render = new SmokeRender(sim);
        }
        fine = tier >= 2 && (scene.busy() || scene.inView(fine ? 9 : 7));
        if (obj == null || obj.scale != (fine ? 2 : 1)) {
            if (obj != null) obj.close();
            obj = new ObjRender(fine ? 2 : 1);
        }
    }

    /** 그리지 않고 연기만 sec 초 흘려 둔다 (영상의 첫 장면에 이미 피어 있는 연기). */
    void warm(CameraRenderState cam, Scene scene, int tier, float sec) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !dev.newyear.countdown.client.ClientConfig.get().cigarSmoke || !scene.active() || !scene.busy()) return;
        level = mc.level;
        ready(scene, tier, true);
        CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
        for (float t = 0; t < sec; t += 0.05f) {
            SmokeSim.StepInput in = scene.input(sim, cam, 0.05f);
            if (scene.smoking()) still = 0;
            sim.advance(enc, mc.level, 0.05f, in);
        }
    }

    /** 느려진 정도 (0~1). 1 까지 갔는데도 느리면 단계를 내린다. */
    private float ease, stuck, calm, patience = 20;
    private int lower;

    private int lighten(Minecraft mc, float dt) {
        if (sim == null || !dev.newyear.countdown.client.ClientConfig.get().cigarAuto) {
            ease = stuck = lower = 0;
            return 0;
        }
        int fps = mc.getFps(), cap = mc.getFramerateLimitTracker().getFramerateLimit();
        // 게임이 느린 까닭이 연기일 때만 (연기가 한 프레임의 5분의 1 넘게 쓴다). 창이 뒤에 있거나 쉬는 중이라 일부러 천천히 그리는 것은 느린 것이 아니다
        boolean capped = fps >= cap * 0.85f, slow = fps > 0 && !capped && fps < 50 && sim.timer.total > 200f / fps;
        ease = Math.clamp(ease + dt * (slow ? 0.35f : fps > 62 || capped ? -0.08f : 0), 0, 1);
        stuck = slow && ease >= 1 ? stuck + dt : 0;
        if (stuck > 4 && fps < 38 && lower < 4) {
            lower++;
            stuck = calm = 0;
            ease = 0.5f;
            patience = Math.min(600, patience * 2);
        }
        // 오래 넉넉하면 한 단계 되돌려 본다. 다시 느려지면 다음에는 더 오래 기다린다
        calm = lower > 0 && ease <= 0 && fps > 75 ? calm + dt : 0;
        if (calm > patience) {
            lower--;
            calm = 0;
        }
        return lower;
    }

    private static final int[] ZERO = new int[4];

    /** 빛마다 물건에서 보이는지 벽 지도로 재고, 갑자기 켜지고 꺼지지 않게 이어 간다. */
    private float[] visibility(List<SmokeLights.Light> all, Vec3 f, float dt) {
        float[] v = new float[SmokeLights.MAX];
        for (int i = 0; i < Math.min(v.length, all.size()); i++) {
            SmokeLights.Light l = all.get(i);
            double dx = l.x() - f.x, dy = l.y() - f.y, dz = l.z() - f.z, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            float on = 1;
            // 빛나는 블록 자신에는 막히지 않게 0.75블록 앞에서 멈춘다
            for (double s = 0.1; s < Math.min(d - 0.75, 14); s += 0.11) if (sim.walls.solid(f.x + dx / d * s, f.y + dy / d * s, f.z + dz / d * s)) {
                on = 0.08f;
                break;
            }
            long k = Double.hashCode(l.x() * 31 + l.y() * 17 + l.z());
            float o = seen.getOrDefault(k, on);
            v[i] = o + (on - o) * Math.min(1, dt * 7);
            seen.put(k, v[i]);
        }
        if (seen.size() > 400) seen.clear();
        return v;
    }

    private float sunVis;

    private float sunSeen(Vec3 f) {
        float on = 1;
        for (double s = 0.1; s < 10; s += 0.15) if (sim.walls.solid(f.x + env.dirX * s, f.y + env.dirY * s, f.z + env.dirZ * s)) {
            on = 0;
            break;
        }
        if (sim.walls.open < 0.02f) on = 0;
        return sunVis += (on - sunVis) * 0.12f;
    }

    private float skyAt, blockAt;
    private final SmokeRender.Env here = new SmokeRender.Env();

    /** 게임의 lightmap.fsh 와 같은 셈. 반환은 선형 빛. */
    private static float[] lightmap(net.minecraft.client.renderer.state.LightmapRenderState lm, float block, float sky) {
        float bl = block / 15, sl = sky / 15, bb = bl / (4 - 3 * bl) * lm.blockFactor, sb = sl / (4 - 3 * sl) * lm.skyFactor, p = 0.9f * (2 * bl - 1) * (2 * bl - 1);
        float[] c = new float[3];
        for (int i = 0; i < 3; i++) {
            c[i] = Math.max(lm.ambientColor.get(i), lm.nightVisionColor.get(i) * lm.nightVisionEffectIntensity) + lm.skyLightColor.get(i) * sb;
            c[i] += (lm.blockLightTint.get(i) + (1 - lm.blockLightTint.get(i)) * p) * bb;
            c[i] = Math.clamp(c[i] - lm.darknessEffectScale, 0, 1);
        }
        float top = Math.max(c[0], Math.max(c[1], c[2]));
        if (top > 1e-4f) {
            float in = 1 - top, k = 1 + ((1 - in * in * in * in) / top - 1) * lm.brightness;
            for (int i = 0; i < 3; i++) c[i] *= k;
        }
        for (int i = 0; i < 3; i++) c[i] = lin(c[i]);
        return c;
    }

    private void environment(Minecraft mc, Vec3 f) {
        var lm = mc.gameRenderer.gameRenderState().lightmapRenderState;
        Vector3fc b = lm.blockLightTint;
        float[] v = lightmap(lm, 0, 15);
        for (int i = 0; i < 3; i++) v[i] *= 0.82f;      // 연기는 스스로 그늘져 하늘빛을 다 받지 못한다
        if (dev.newyear.countdown.client.ShaderPacks.active()) {
            // 쉐이더팩의 밤은 바닐라보다 어둡고 덜 푸르다
            float y = 0.3f * v[0] + 0.55f * v[1] + 0.15f * v[2];
            for (int i = 0; i < 3; i++) v[i] = 0.5f * (v[i] + (y - v[i]) * 0.6f);
        }
        env.skyR = v[0];
        env.skyG = v[1];
        env.skyB = v[2];
        env.blockR = 0.11f * lin(b.x());
        env.blockG = 0.085f * lin(b.y());
        env.blockB = 0.06f * lin(b.z());
        // 물건은 그 자리의 밝기를 세계의 블록과 똑같이 받는다 (둘레에서 되비친 몫만: 등불의 곧은 빛은 따로 셈한다)
        var q = net.minecraft.core.BlockPos.containing(f);
        skyAt += (mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, q) - skyAt) * 0.12f;
        blockAt += (mc.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, q) - blockAt) * 0.12f;
        float[] hs = lightmap(lm, 0, skyAt), hb = lightmap(lm, blockAt, 0);
        here.skyR = hs[0];
        here.skyG = hs[1];
        here.skyB = hs[2];
        here.blockR = 0.42f * hb[0];
        here.blockG = 0.42f * hb[1];
        here.blockB = 0.42f * hb[2];
        var sky = mc.gameRenderer.gameRenderState().levelRenderState.skyRenderState;
        float day = (float) Math.cos(sky.sunAngle);
        boolean sun = day > -0.1f;
        float ang = sun ? sky.sunAngle : sky.moonAngle;
        env.dirX = -(float) Math.sin(ang);
        env.dirY = (float) Math.cos(ang);
        env.dirZ = 0;
        float k = sky.rainBrightness * Math.clamp((env.dirY + 0.05f) * 5, 0, 1);
        float low = Math.clamp(env.dirY * 2.2f, 0, 1);
        env.sunR = (sun ? 1.9f : 0.05f) * k;
        env.sunG = (sun ? 0.95f + 0.86f * low : 0.065f) * k;
        env.sunB = (sun ? 0.38f + 1.2f * low : 0.1f) * k;
        // 낮에는 햇빛 몫을 따로 셈하므로 하늘빛에서 그만큼 뺀다: 짙은 연기도 볕 드는 눈밭보다 밝을 수 없다
        float open = 1 - 0.42f * (sun ? k * low : 0);
        env.skyR *= open;
        env.skyG *= open;
        env.skyB *= open;
        here.dirX = env.dirX;
        here.dirY = env.dirY;
        here.dirZ = env.dirZ;
        float solid = sun ? 1.58f : 1;
        here.sunR = env.sunR * solid;
        here.sunG = env.sunG * solid;
        here.sunB = env.sunB * solid;
    }

    private static float lin(float v) {
        return (float) Math.pow(Math.max(0, v), 2.2);
    }

    void close() {
        lower = 0;
        ease = stuck = 0;
        free();
    }

    private void free() {
        if (render != null) render.close();
        if (sim != null) sim.close();
        if (obj != null) obj.close();
        obj = null;
        render = null;
        sim = null;
    }

    String stats() {
        return failed ? "failed" : sim == null ? "idle" : "tier " + sim.tier + " " + sim.timer;
    }
}
