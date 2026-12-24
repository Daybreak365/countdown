package dev.newyear.countdown.client.cigar;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.newyear.countdown.ModReg;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** 연기 그리기: 빛 부피 → 광선 행진 → 시간 누적 → 연기 막 → 합성. */
final class SmokeRender implements AutoCloseable {
    /** 단계마다: 화면을 나누는 수, 광선 최대 걸음, 걸음 배율, 그림자 걸음, 빛 수. */
    record Quality(int div, int steps, float step, int shadow, int lights, int octaves) {}

    static final Quality[] TIERS = {
            new Quality(4, 48, 1.2f, 4, 8, 2),
            new Quality(3, 72, 1.0f, 5, 12, 2),
            new Quality(2, 110, 0.9f, 7, 20, 3),
            new Quality(2, 170, 0.75f, 9, 28, 4),
            new Quality(1, 260, 0.6f, 12, 32, 5),
    };

    private static final BindGroupLayout IN_LIGHT = Gpu.layout(new String[]{"Smoke"}, "Den0", "Den1", "Wall");
    private static final BindGroupLayout IN_MARCH = Gpu.layout(new String[]{"Smoke"}, "SceneDepth", "Den0", "Den1", "Den2", "Light0", "Light1", "Vel2", "BlueNoise");
    private static final BindGroupLayout IN_TEMPORAL = Gpu.layout(new String[]{"Smoke"}, "CurL", "CurT", "HistL", "HistT");
    private static final BindGroupLayout IN_SHEET = Gpu.layout(new String[]{"Nodes", "Smoke"}, "Node", "NodeV", "Light0", "Light1", "SceneDepth");
    private static final BindGroupLayout IN_COMPOSITE = Gpu.layout(new String[]{"Smoke"}, "Scene", "SceneDepth", "SmokeL", "SmokeT", "Haze", "Sheet", "Bloom", "BlueNoise");

    private static final GpuFormat[] ONE = {Gpu.F16}, TWO = {Gpu.F16, Gpu.F16}, THREE = {Gpu.F16, Gpu.F16, Gpu.F16};
    private static final RenderPipeline[] LIGHT = {Gpu.screen("light0", "cg_light", false, new String[]{"LEVEL=0"}, null, ONE, IN_LIGHT),
            Gpu.screen("light1", "cg_light", false, new String[]{"LEVEL=1"}, null, ONE, IN_LIGHT)};
    private static final RenderPipeline MARCH = Gpu.screen("march", "cg_march", true, Gpu.NONE, null, THREE, IN_MARCH);
    private static final RenderPipeline TEMPORAL = Gpu.screen("temporal", "cg_temporal", true, Gpu.NONE, null, TWO, IN_TEMPORAL);
    private static final RenderPipeline COMPOSITE = Gpu.screen("composite", "cg_composite", true, Gpu.NONE, null, new GpuFormat[]{GpuFormat.RGBA8_UNORM}, IN_COMPOSITE);
    private static final RenderPipeline SHEET = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET)
            .withBindGroupLayout(BindGroupLayouts.PROJECTION).withBindGroupLayout(IN_SHEET)
            .withLocation(ModReg.id("pipeline/cigar_sheet")).withVertexShader(ModReg.id("core/cg_sheet")).withFragmentShader(ModReg.id("core/cg_sheet"))
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false)
            .withColorTargetState(new ColorTargetState(Optional.of(Gpu.ADD), Gpu.F16, ColorTargetState.WRITE_ALL)).build());

    private static final BindGroupLayout IN_FIELD = Gpu.layout(new String[]{"Smoke"}, "Vel0", "Vel1", "Den0", "Den1", "Pres0", "Pres1", "Wall");
    private static final RenderPipeline FIELD = Gpu.screen("field", "cg_field", true, Gpu.NONE, com.mojang.renderpearl.api.pipeline.BlendFunction.TRANSLUCENT, new GpuFormat[]{GpuFormat.RGBA8_UNORM}, IN_FIELD);

    static void init() {}

    private final SmokeSim sim;
    private final Quality q;
    private final Gpu.Tex light0, light1, black;
    private final int[] l0 = new int[4], l1 = new int[4];
    private Gpu.Tex scene, curL, curT, haze, histL, histT, outL, outT, sheet;
    private boolean histOk;
    private final Matrix4f prevClip = new Matrix4f();
    private double px, py, pz;
    private final Gpu.Ubo ubo = new Gpu.Ubo();
    private int frame;
    int debug;

    /** 불씨·라이터처럼 격자보다 가까운 빛 (많아야 4개). */
    List<SmokeLights.Light> near = new ArrayList<>();

    SmokeRender(SmokeSim sim) {
        this.sim = sim;
        q = TIERS[sim.tier];
        light0 = lightTex("light0", sim.g[0], l0);
        light1 = lightTex("light1", sim.g[1], l1);
        black = new Gpu.Tex("black", Gpu.F16, 1, 1);
    }

    private static Gpu.Tex lightTex(String n, SmokeSim.Grid g, int[] sz) {
        sz[0] = g.nx / 2;
        sz[1] = g.ny / 2;
        sz[2] = g.nz / 2;
        sz[3] = Math.max(1, (int) Math.round(Math.sqrt((double) sz[2] * sz[1] / sz[0])));
        return new Gpu.Tex(n, Gpu.F16, sz[0] * sz[3], sz[1] * ((sz[2] + sz[3] - 1) / sz[3]));
    }

    private void ensure(CommandEncoder enc, int w, int h) {
        if (scene != null && scene.w == w && scene.h == h) return;
        closeTargets();
        scene = new Gpu.Tex("scene", GpuFormat.RGBA8_UNORM, w, h);
        sheet = new Gpu.Tex("sheet", Gpu.F16, w, h);
        int lw = Math.max(1, (w + q.div - 1) / q.div), lh = Math.max(1, (h + q.div - 1) / q.div);
        curL = new Gpu.Tex("cur l", Gpu.F16, lw, lh);
        curT = new Gpu.Tex("cur t", Gpu.F16, lw, lh);
        haze = new Gpu.Tex("haze", Gpu.F16, lw, lh);
        histL = new Gpu.Tex("hist l", Gpu.F16, lw, lh);
        histT = new Gpu.Tex("hist t", Gpu.F16, lw, lh);
        outL = new Gpu.Tex("out l", Gpu.F16, lw, lh);
        outT = new Gpu.Tex("out t", Gpu.F16, lw, lh);
        black.clear(enc, 0, 0, 0, 0);
        for (Gpu.Tex t : new Gpu.Tex[]{outL, histL, haze, sheet}) t.clear(enc, 0, 0, 0, 0);
        for (Gpu.Tex t : new Gpu.Tex[]{outT, histT}) t.clear(enc, 1, 1, 1, 0);
        histOk = false;
    }

    private void composite(CommandEncoder enc, RenderTarget main, GpuBufferSlice u, GpuTextureView bloom) {
        GpuSampler lin = Gpu.linear(), nst = Gpu.nearest();
        GpuTextureView depth = main.getDepthTextureView(), noise = ObjRender.texture("blue_noise");
        enc.copyTextureToTexture(main.getColorTexture(), scene.tex, 0, 0, 0, 0, 0, main.width, main.height);
        Gpu.pass(enc, "composite", COMPOSITE, p -> {
            p.setUniform("Smoke", u);
            p.setUniform("Scene", scene.view, lin);
            p.setUniform("SceneDepth", depth, nst);
            p.setUniform("SmokeL", outL.view, nst);
            p.setUniform("SmokeT", outT.view, nst);
            p.setUniform("Haze", haze.view, lin);
            p.setUniform("Sheet", sheet.view, nst);
            p.setUniform("Bloom", bloom != null ? bloom : black.view, lin);
            p.setUniform("BlueNoise", noise, nst);
        }, main.getColorTextureView());
        sim.timer.mark(enc, "composite");
        if (debug >= 10 && debug < 20) Gpu.pass(enc, "field", FIELD, p -> {
            SmokeSim.Grid a = sim.g[0], b = sim.g[1];
            p.setUniform("Smoke", u);
            p.setUniform("Vel0", a.vel.view, lin);
            p.setUniform("Vel1", b.vel.view, lin);
            p.setUniform("Den0", a.den.view, lin);
            p.setUniform("Den1", b.den.view, lin);
            p.setUniform("Pres0", a.pres.view, nst);
            p.setUniform("Pres1", b.pres.view, nst);
            p.setUniform("Wall", sim.walls.tex.view, nst);
        }, main.getColorTextureView());
    }

    /** 이번 프레임의 연기를 화면에 얹는다. lights = 세계의 빛, env = 하늘빛·블록 빛·해(달) 방향과 색. */
    void render(CommandEncoder enc, RenderTarget main, CameraRenderState cam, List<SmokeLights.Light> lights, Env env, GpuTextureView bloom, boolean quiet) {
        ensure(enc, main.width, main.height);
        frame++;
        GpuBufferSlice u = smokeUbo(enc, cam, lights, env), nodes = sim.nodesUbo(enc, sim.rest);
        GpuSampler lin = Gpu.linear(), nst = Gpu.nearest();
        GpuTextureView depth = main.getDepthTextureView();
        GpuTextureView noise = ObjRender.texture("blue_noise");
        if (quiet) {
            if (histOk) for (Gpu.Tex t : new Gpu.Tex[]{outL, histL, haze, sheet}) t.clear(enc, 0, 0, 0, 0);
            if (histOk) for (Gpu.Tex t : new Gpu.Tex[]{outT, histT}) t.clear(enc, 1, 1, 1, 0);
            histOk = false;
            if (bloom == null) return;
            composite(enc, main, u, bloom);
            return;
        }
        SmokeSim.Grid a = sim.g[0], b = sim.g[1], c = sim.g.length > 2 ? sim.g[2] : sim.g[1];
        for (int i = 0; i < 2; i++) {
            Gpu.pass(enc, "light", LIGHT[i], p -> {
                p.setUniform("Smoke", u);
                p.setUniform("Den0", a.den.view, lin);
                p.setUniform("Den1", b.den.view, lin);
                p.setUniform("Wall", sim.walls.tex.view, nst);
            }, (i == 0 ? light0 : light1).view);
        }
        sim.timer.mark(enc, "light");
        Gpu.pass(enc, "march", MARCH, p -> {
            p.setUniform("Smoke", u);
            p.setUniform("SceneDepth", depth, nst);
            p.setUniform("Den0", a.den.view, lin);
            p.setUniform("Den1", b.den.view, lin);
            p.setUniform("Den2", c.den.view, lin);
            p.setUniform("Light0", light0.view, lin);
            p.setUniform("Light1", light1.view, lin);
            p.setUniform("Vel2", c.vel.view, lin);
            p.setUniform("BlueNoise", noise, nst);
        }, curL.view, curT.view, haze.view);
        sim.timer.mark(enc, "march");
        Gpu.pass(enc, "temporal", TEMPORAL, p -> {
            p.setUniform("Smoke", u);
            p.setUniform("CurL", curL.view, nst);
            p.setUniform("CurT", curT.view, nst);
            p.setUniform("HistL", histL.view, lin);
            p.setUniform("HistT", histT.view, lin);
        }, outL.view, outT.view);
        sim.timer.mark(enc, "temporal");
        int ages = sim.q.ages(), st = sim.q.strands();
        try (RenderPass p = enc.createRenderPass(RenderPassDescriptor.builder(() -> "newyearcountdown cigar sheet")
                .withColorAttachment(sheet.view, Optional.of(new Vector4f(0, 0, 0, 0))).build())) {
            p.setPipeline(RenderSystem.getCompiledPipeline(SHEET));
            RenderSystem.bindDefaultUniforms(p);
            p.setUniform("Nodes", nodes);
            p.setUniform("Smoke", u);
            p.setUniform("Node", sim.node.view, nst);
            p.setUniform("NodeV", sim.nodeV.view, nst);
            p.setUniform("Light0", light0.view, lin);
            p.setUniform("Light1", light1.view, lin);
            p.setUniform("SceneDepth", depth, nst);
            p.draw((ages - 2) * st * SmokeSim.EMITTERS * 6, 1, 0, 0);
        }
        sim.timer.mark(enc, "sheet");
        composite(enc, main, u, bloom);
        Gpu.Tex t = histL;
        histL = outL;
        outL = t;
        t = histT;
        histT = outT;
        outT = t;
        histOk = true;
        prevClip.set(cam.projectionMatrix).mul(cam.viewRotationMatrix);
        px = cam.pos.x;
        py = cam.pos.y;
        pz = cam.pos.z;
    }

    /** 둘레 빛과 해·달. */
    static final class Env {
        float skyR, skyG, skyB, blockR, blockG, blockB, dirX, dirY = 1, dirZ, sunR, sunG, sunB;
    }

    /** 셰이더의 Smoke 상수. g 가 null 이면 격자 없이 빛만 (물건 그리기). prev = 셰이더의 PrevClip, dx.. = CamDelta. */
    static GpuBufferSlice ubo(CommandEncoder enc, Gpu.Ubo ubo, CameraRenderState cam, SmokeSim.Grid[] g, int[] l0, int[] l1, Quality q, Matrix4f prev, double dx, double dy, double dz, double hist,
            List<SmokeLights.Light> lights, float[] seen, List<SmokeLights.Light> near, Env e, float sun, int frame, float time, int debug) {
        double cx = cam.pos.x, cy = cam.pos.y, cz = cam.pos.z;
        int n = g == null ? 0 : g.length;
        ubo.begin().m(new Matrix4f(cam.viewRotationMatrix).transpose()).m(prev).v(dx, dy, dz, hist);
        for (int l = 0; l < 3; l++) if (l < n) ubo.v(g[l].x() - cx, g[l].y() - cy, g[l].z() - cz, g[l].h); else ubo.v(0, 0, 0, 0);
        for (int l = 0; l < 3; l++) if (l < n) ubo.i(g[l].nx, g[l].ny, g[l].nz, g[l].tiles); else ubo.i(1, 1, 1, 1);
        ubo.i(l0[0], l0[1], l0[2], l0[3]).i(l1[0], l1[1], l1[2], l1[3]);
        ubo.v(q.steps, frame * 0.61803398875 % 1, time % 4096, q.step);
        // 곁연기는 알갱이가 잘아 파란빛을 더 흩뿌리고, 내뿜은 연기는 물기를 먹어 굵고 희다
        ubo.v(0.74, 1.0, 1.42, 0).v(0.94, 1.0, 1.07, 0).v(1, 1, 1, 0);
        ubo.v(0.93, 0.955, 0.975, 0.5).v(0.955, 0.955, 0.95, 0.62).v(0.99, 0.99, 0.99, 0.8);
        ubo.v(e.skyR, e.skyG, e.skyB, 0).v(e.blockR, e.blockG, e.blockB, 0).v(e.dirX, e.dirY, e.dirZ, sun).v(e.sunR, e.sunG, e.sunB, 0);
        int m = Math.min(lights.size(), q.lights);
        ubo.i(m, q.shadow, q.octaves, debug);
        for (int i = 0; i < 4; i++) if (i < near.size()) ubo.v(near.get(i).x() - cx, near.get(i).y() - cy, near.get(i).z() - cz, near.get(i).size()); else ubo.v(0, 0, 0, 1);
        for (int i = 0; i < 4; i++) if (i < near.size()) ubo.v(near.get(i).r(), near.get(i).g(), near.get(i).b(), 0); else ubo.v(0, 0, 0, 0);
        // 세계 자리의 나머지 (격자 모서리가 옮겨 가도 결이 이어지게 1024블록으로 접는다)
        ubo.i(0, 0, 0, 0).v(cx % 1024, cy % 1024, cz % 1024, 0);
        for (int i = 0; i < 32; i++) if (i < m) ubo.v(lights.get(i).x() - cx, lights.get(i).y() - cy, lights.get(i).z() - cz, lights.get(i).size()); else ubo.v(0, 0, 0, 0);
        for (int i = 0; i < 32; i++) if (i < m) {
            SmokeLights.Light l = lights.get(i);
            float k = seen == null ? 1 : seen[i];
            ubo.v(l.r() * k, l.g() * k, l.b() * k, l.reach());
        } else ubo.v(0, 0, 0, 0);
        return ubo.upload(enc);
    }

    private GpuBufferSlice smokeUbo(CommandEncoder enc, CameraRenderState cam, List<SmokeLights.Light> lights, Env e) {
        double dx = cam.pos.x - px, dy = cam.pos.y - py, dz = cam.pos.z - pz;
        return ubo(enc, ubo, cam, sim.g, l0, l1, eased(), prevClip, dx, dy, dz, histOk && Math.abs(dx) + Math.abs(dy) + Math.abs(dz) < 4 ? 0.88 : 0, lights, null, near, e, 1, frame, sim.simTime, debug);
    }

    /** 가볍게 하는 정도 (0~1). */
    float ease;

    private Quality eased() {
        if (ease <= 0) return q;
        return new Quality(q.div, Math.round(q.steps * (1 - 0.42f * ease)), q.step * (1 + 0.75f * ease), Math.max(3, Math.round(q.shadow * (1 - 0.4f * ease))), q.lights, Math.max(2, Math.round(q.octaves * (1 - 0.3f * ease))));
    }

    private void closeTargets() {
        Gpu.close(scene, sheet, curL, curT, haze, histL, histT, outL, outT);
        scene = null;
    }

    @Override
    public void close() {
        ubo.close();
        closeTargets();
        Gpu.close(light0, light1, black);
    }
}
