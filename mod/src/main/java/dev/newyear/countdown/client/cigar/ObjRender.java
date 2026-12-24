package dev.newyear.countdown.client.cigar;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.IndexType;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import dev.newyear.countdown.ModReg;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/**
 * 시가·손·소품을 사실적인 재질로 그린다. 제 HDR 그림에 크게 그려 두었다가(계단 현상을 줄이려고) 화면에 줄여 얹고,
 * 깊이는 세계의 깊이에 적어 연기와 블록이 앞뒤를 알게 한다.
 */
final class ObjRender implements AutoCloseable {
    private static final BindGroupLayout BASE = Gpu.layout(new String[]{"Smoke", "Obj", "Caps"}, "SceneBlur", "SceneDepth");
    private static final BindGroupLayout IN_CIGAR = Gpu.layout(Gpu.NONE, "BurnMap", "AshTex", "LeafC", "LeafN", "FootTex");
    private static final BindGroupLayout IN_BAND = Gpu.layout(Gpu.NONE, "BandC", "BandN");
    private static final BindGroupLayout IN_BONES = Gpu.layout(new String[]{"Bones"});
    private static final BindGroupLayout IN_SKIN = Gpu.layout(Gpu.NONE, "Skin");
    private static final BindGroupLayout IN_SCENE = Gpu.layout(Gpu.NONE, "Scene");
    private static final BindGroupLayout IN_ONE = Gpu.layout(Gpu.NONE, "In");
    private static final BindGroupLayout IN_RESOLVE = Gpu.layout(Gpu.NONE, "ObjColor", "ObjDepth", "Noise");
    private static final BlendFunction PREMUL = new BlendFunction(BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA, BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA);

    private static final RenderPipeline CIGAR = obj("cigar", "cg_cigar", null, Gpu.NONE, true, true, IN_CIGAR);
    private static final RenderPipeline BAND = obj("band", "cg_band", null, Gpu.NONE, false, true, IN_BAND);
    private static final RenderPipeline HAND = obj("hand", "cg_hand", Mesh.HAND, Gpu.NONE, false, true, IN_BONES);
    private static final RenderPipeline SLEEVE = obj("sleeve", "cg_sleeve", null, Gpu.NONE, false, true, IN_SKIN);
    private static final RenderPipeline PROP = obj("prop", "cg_prop", Mesh.PROP, Gpu.NONE, false, true, IN_SCENE);
    private static final RenderPipeline GLASS = obj("glass", "cg_prop", Mesh.PROP, new String[]{"GLASS"}, false, true, IN_SCENE);
    private static final RenderPipeline FLAME = obj("flame", "cg_flame", null, Gpu.NONE, true, false);
    private static final BindGroupLayout IN_SPARKS = Gpu.layout(new String[]{"Sparks"});
    private static final RenderPipeline SPARK = obj("spark", "cg_spark", null, Gpu.NONE, false, false, IN_SPARKS);
    private static final RenderPipeline GROUND = Gpu.screen("ground", "cg_ground", true, Gpu.NONE, null, new GpuFormat[]{GpuFormat.RGBA8_UNORM}, BASE, IN_SCENE);
    private static final GpuFormat[] HDR = {Gpu.F16}, LDR = {GpuFormat.RGBA8_UNORM};
    private static final RenderPipeline DOWN = Gpu.screen("down", "cg_down", false, Gpu.NONE, null, HDR, IN_ONE);
    private static final RenderPipeline BRIGHT = Gpu.screen("bright", "cg_down", false, new String[]{"BRIGHT"}, null, HDR, IN_ONE);
    private static final RenderPipeline UP = Gpu.screen("up", "cg_up", false, Gpu.NONE, Gpu.ADD, HDR, IN_ONE);
    private static final RenderPipeline UP_LDR = Gpu.screen("up_ldr", "cg_up", false, Gpu.NONE, Gpu.ADD, LDR, IN_ONE);
    private static final RenderPipeline[] RESOLVE = {resolve(1, false), resolve(2, false)}, RESOLVE_Z = {resolve(1, true), resolve(2, true)};

    private static RenderPipeline obj(String name, String shader, VertexFormat fmt, String[] defines, boolean cull, boolean write, BindGroupLayout... in) {
        RenderPipeline.Builder b = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET).withBindGroupLayout(BindGroupLayouts.PROJECTION).withBindGroupLayout(BASE)
                .withLocation(ModReg.id("pipeline/cigar_obj_" + name)).withVertexShader(ModReg.id("core/" + shader)).withFragmentShader(ModReg.id("core/" + shader))
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(cull)
                .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, write))
                .withColorTargetState(new ColorTargetState(write ? Optional.empty() : Optional.of(PREMUL), Gpu.F16, ColorTargetState.WRITE_ALL));
        for (BindGroupLayout l : in) b.withBindGroupLayout(l);
        for (String d : defines) b.withShaderDefine(d);
        if (fmt != null) b.withVertexBinding(0, fmt);
        return RenderPipelines.register(b.build());
    }

    private static RenderPipeline resolve(int scale, boolean depth) {
        RenderPipeline.Builder b = RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET).withBindGroupLayout(IN_RESOLVE)
                .withLocation(ModReg.id("pipeline/cigar_resolve" + scale + (depth ? "z" : ""))).withVertexShader("core/screenquad").withFragmentShader(ModReg.id("core/cg_resolve"))
                .withShaderDefine("SCALE", scale).withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                .withColorTargetState(new ColorTargetState(Optional.of(PREMUL), GpuFormat.RGBA8_UNORM, ColorTargetState.WRITE_ALL));
        if (depth) b.withShaderDefine("DEPTH").withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true));
        return RenderPipelines.register(b.build());
    }

    static void init() {}

    // ------------------------------------------------------------------ 그릴 것

    /** 물건 하나: 상수와 그리는 법. group 은 제 그림자를 받지 않을 캡슐 묶음. */
    static final class Item {
        final Matrix4f model = new Matrix4f();
        final float[] q = new float[48];
        RenderPipeline pipe;
        Consumer<RenderPass> bind = p -> {};
        Consumer<RenderPass> draw;

        Item set(int i, double a, double b, double c, double d) {
            q[i * 4] = (float) a;
            q[i * 4 + 1] = (float) b;
            q[i * 4 + 2] = (float) c;
            q[i * 4 + 3] = (float) d;
            return this;
        }
    }

    record Cap(double ax, double ay, double az, double bx, double by, double bz, float r, int group) {}

    final List<Item> solid = new ArrayList<>(), glass = new ArrayList<>(), glow = new ArrayList<>();
    final List<Cap> caps = new ArrayList<>();
    final int scale;
    private final Gpu.Ubo ubo = new Gpu.Ubo();
    private Gpu.Tex color, depth, scene, blur1, blur2, blur3, black;
    private final Gpu.Tex[] mips = new Gpu.Tex[6];

    ObjRender(int scale) {
        this.scale = scale;
    }

    boolean empty() {
        return solid.isEmpty() && glass.isEmpty() && glow.isEmpty();
    }

    void clear() {
        solid.clear();
        glass.clear();
        glow.clear();
        caps.clear();
        feet.clear();
    }

    private static final java.util.Map<String, GpuTextureView> MAPS = new java.util.HashMap<>();

    /** 그리기 묶음 밖에서 미리 올려 둔다 (묶음 안에서는 올릴 수 없다). */
    static void preload() {
        if (!MAPS.isEmpty()) return;
        for (String n : new String[]{"leaf_c", "leaf_n", "ash", "foot", "band_c", "band_n", "blue_noise"}) MAPS.put(n, load(n));
    }

    static void reload() {
        MAPS.clear();
    }

    static GpuTextureView texture(String name) {
        return MAPS.get(name);
    }

    /** PNG 를 읽어 절반씩 줄인 단계까지 만들어 올린다. */
    private static GpuTextureView load(String name) {
        try (var in = Minecraft.getInstance().getResourceManager().open(ModReg.id("textures/cigar/" + name + ".png")); var im = com.mojang.blaze3d.platform.NativeImage.read(in)) {
            int w = im.getWidth(), h = im.getHeight(), levels = name.equals("blue_noise") ? 1 : Math.max(1, 31 - Integer.numberOfLeadingZeros(Math.min(w, h)) - 1);
            var tex = RenderSystem.getDevice().createTexture("newyearcountdown cigar " + name, com.mojang.renderpearl.api.textures.GpuTexture.USAGE_TEXTURE_BINDING
                    | com.mojang.renderpearl.api.textures.GpuTexture.USAGE_COPY_DST, GpuFormat.RGBA8_UNORM, w, h, 1, levels);
            int[] px = new int[w * h];
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) px[y * w + x] = im.getPixel(x, y);
            CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
            for (int l = 0; l < levels; l++) {
                ByteBuffer b = org.lwjgl.system.MemoryUtil.memAlloc(w * h * 4);
                for (int v : px) b.put((byte) (v >> 16)).put((byte) (v >> 8)).put((byte) v).put((byte) (v >>> 24));
                enc.writeToTexture(tex, b.flip(), l, 0, 0, 0, w, h);
                org.lwjgl.system.MemoryUtil.memFree(b);
                int nw = Math.max(1, w / 2), nh = Math.max(1, h / 2);
                int[] o = new int[nw * nh];
                for (int y = 0; y < nh; y++) for (int x = 0; x < nw; x++) {
                    int a = px[y * 2 * w + x * 2], c = px[y * 2 * w + x * 2 + 1], d = px[(y * 2 + 1) * w + x * 2], e = px[(y * 2 + 1) * w + x * 2 + 1], r = 0;
                    for (int s = 0; s < 32; s += 8) r |= (((a >>> s & 255) + (c >>> s & 255) + (d >>> s & 255) + (e >>> s & 255) + 2) / 4) << s;
                    o[y * nw + x] = r;
                }
                px = o;
                w = nw;
                h = nh;
            }
            return RenderSystem.getDevice().createTextureView(tex);
        } catch (java.io.IOException e) {
            throw new IllegalStateException("시가 텍스처를 읽지 못했습니다: " + name, e);
        }
    }

    private static com.mojang.renderpearl.api.textures.GpuSampler clamp() {
        return RenderSystem.getSamplerCache().getClampToEdge(com.mojang.renderpearl.api.textures.FilterMode.LINEAR, true);
    }

    static GpuTextureView texture(Identifier id) {
        return Minecraft.getInstance().getTextureManager().getTexture(id).getTextureView();
    }

    /** 시가: 모양은 셰이더가 정점 번호로 만든다. */
    Item cigar(Gpu.Tex burn, int nx, int nt) {
        Item it = new Item();
        it.pipe = CIGAR;
        it.set(9, nx, nt, 0, 0);
        it.bind = p -> {
            p.setUniform("BurnMap", burn.view, Gpu.linear());
            p.setUniform("AshTex", texture("ash"), repeat());
            p.setUniform("LeafC", texture("leaf_c"), repeat());
            p.setUniform("LeafN", texture("leaf_n"), repeat());
            p.setUniform("FootTex", texture("foot"), clamp());
        };
        it.draw = p -> p.draw((nx + 26) * nt * 6, 1, 0, 0);
        solid.add(it);
        return it;
    }

    Item band() {
        Item it = new Item();
        it.pipe = BAND;
        it.bind = p -> {
            p.setUniform("BandC", texture("band_c"), clamp());
            p.setUniform("BandN", texture("band_n"), clamp());
        };
        it.draw = p -> p.draw(72 * 8 * 4 * 6, 1, 0, 0);
        solid.add(it);
        return it;
    }

    Item sleeve(Identifier skin) {
        Item it = new Item();
        it.pipe = SLEEVE;
        texture(skin);
        it.bind = p -> p.setUniform("Skin", texture(skin), Gpu.nearest());
        it.draw = p -> p.draw(96 * 56 * 6, 1, 0, 0);
        solid.add(it);
        return it;
    }

    Item flame() {
        Item it = new Item();
        it.pipe = FLAME;
        it.draw = p -> p.draw(36, 1, 0, 0);
        glow.add(it);
        return it;
    }

    /** 불티들: 하나에 vec4 둘 (자리·온도, 늘어난 만큼·굵기). */
    void sparks(float[] v, int n, CommandEncoder enc) {
        if (n == 0) return;
        ubo.begin();
        for (int i = 0; i < 192; i++) if (i < n * 2) ubo.v(v[i * 4], v[i * 4 + 1], v[i * 4 + 2], v[i * 4 + 3]); else ubo.v(0, 0, 0, 0);
        GpuBufferSlice b = ubo.upload(enc);
        Item it = new Item();
        it.pipe = SPARK;
        it.bind = p -> p.setUniform("Sparks", b);
        it.draw = p -> p.draw(6, Math.min(96, n), 0, 0);
        glow.add(it);
    }

    /** 탁자에 놓인 소품의 바닥 (가까운 여섯): 카메라 기준 자리, 반폭, 높이, 돌아간 각. */
    final List<float[]> feet = new ArrayList<>();
    /** 불씨나 라이터처럼 세계를 비추는 빛이 있는지. */
    boolean lamps;

    /** 소품의 한 부분 (part 가 null 이면 전체). 유리가 섞였으면 유리만 따로 한 번 더 그린다. */
    Item prop(Mesh m, String part) {
        Mesh.Part pt = part == null ? null : m.parts.get(part);
        int first = pt == null ? 0 : pt.first(), count = pt == null ? m.indices : pt.count();
        Item it = new Item();
        it.pipe = PROP;
        it.bind = p -> p.setUniform("Scene", scene.view, Gpu.linear());
        it.draw = p -> {
            p.setIndexBuffer(m.index(), IndexType.INT);
            p.setVertexBuffer(0, m.vertices().slice());
            p.drawIndexed(count, 1, first, 0, 0);
        };
        m.vertices();
        solid.add(it);
        if (m.glass) glass.add(it);
        return it;
    }

    /** 손: bones 는 {@link Hand} 가 채운 상수. */
    Item hand(Mesh m, Gpu.Ubo bones, CommandEncoder enc) {
        Item it = new Item();
        it.pipe = HAND;
        GpuBufferSlice b = bones.upload(enc);
        m.vertices();
        it.bind = p -> p.setUniform("Bones", b);
        it.draw = p -> {
            p.setIndexBuffer(m.index(), IndexType.INT);
            p.setVertexBuffer(0, m.vertices().slice());
            p.drawIndexed(m.indices, 1, 0, 0, 0);
        };
        solid.add(it);
        return it;
    }

    private static com.mojang.renderpearl.api.textures.GpuSampler repeat() {
        return RenderSystem.getSamplerCache().getRepeat(com.mojang.renderpearl.api.textures.FilterMode.LINEAR, true);
    }

    // ------------------------------------------------------------------ 그리기

    private void ensure(CommandEncoder enc, int w, int h) {
        if (color != null && color.w == w * scale && color.h == h * scale) return;
        closeTargets();
        color = new Gpu.Tex("obj color", Gpu.F16, w * scale, h * scale);
        depth = new Gpu.Tex("obj depth", GpuFormat.D32_FLOAT, w * scale, h * scale);
        scene = new Gpu.Tex("obj scene", GpuFormat.RGBA8_UNORM, w, h);
        blur1 = new Gpu.Tex("obj blur1", Gpu.F16, Math.max(1, w / 2), Math.max(1, h / 2));
        blur2 = new Gpu.Tex("obj blur2", Gpu.F16, Math.max(1, w / 4), Math.max(1, h / 4));
        blur3 = new Gpu.Tex("obj blur3", Gpu.F16, Math.max(1, w / 12), Math.max(1, h / 12));
        for (int i = 0; i < mips.length; i++) mips[i] = new Gpu.Tex("obj bloom" + i, Gpu.F16, Math.max(2, w >> i + 1), Math.max(2, h >> i + 1));
        black = new Gpu.Tex("obj black", Gpu.F16, 1, 1);
        black.clear(enc, 0, 0, 0, 0);
    }

    private GpuBufferSlice itemUbo(CommandEncoder enc, Item it) {
        return itemUbo(enc, it, color.w, color.h);
    }

    private GpuBufferSlice itemUbo(CommandEncoder enc, Item it, float w, float h) {
        ubo.begin().m(it.model);
        it.q[38] = w;
        it.q[39] = h;
        for (int i = 0; i < 12; i++) ubo.v(it.q[i * 4], it.q[i * 4 + 1], it.q[i * 4 + 2], it.q[i * 4 + 3]);
        return ubo.upload(enc);
    }

    /** 다 그리고 번짐 그림을 돌려준다 (그릴 것이 없으면 null). frame 은 빛 상수 (격자 없이). */
    GpuTextureView render(CommandEncoder enc, RenderTarget main, CameraRenderState cam, GpuBufferSlice frame, Gpu.Timer timer) {
        if (empty()) return null;
        preload();
        ensure(enc, main.width, main.height);
        ubo.begin().i(Math.min(64, caps.size()), 0, 0, 0);
        for (int i = 0; i < 64; i++) if (i < caps.size()) {
            Cap c = caps.get(i);
            ubo.v(c.ax - cam.pos.x, c.ay - cam.pos.y, c.az - cam.pos.z, c.r);
        } else ubo.v(0, 0, 0, 0);
        for (int i = 0; i < 64; i++) if (i < caps.size()) {
            Cap c = caps.get(i);
            ubo.v(c.bx - cam.pos.x, c.by - cam.pos.y, c.bz - cam.pos.z, c.group);
        } else ubo.v(0, 0, 0, 0);
        GpuBufferSlice cu = ubo.upload(enc);
        sceneCopy(enc, main);
        if ((lamps || !feet.isEmpty()) && SmokeProbe.K[5] > 0) {
            Item g = new Item();
            for (int i = 0; i < Math.min(6, feet.size()); i++) {
                float[] f = feet.get(i);
                g.set(i * 2, f[0], f[1], f[2], 1).set(i * 2 + 1, f[3], f[4], f[5], f[6]);
            }
            float w9 = g.q[38], h9 = g.q[39];
            GpuBufferSlice gu = itemUbo(enc, g, w9, h9);
            Gpu.pass(enc, "near light", GROUND, p -> {
                p.setUniform("Smoke", frame);
                p.setUniform("Obj", gu);
                p.setUniform("Caps", cu);
                p.setUniform("SceneBlur", blur2.view, Gpu.linear());
                p.setUniform("SceneDepth", main.getDepthTextureView(), Gpu.nearest());
                p.setUniform("Scene", scene.view, Gpu.nearest());
            }, main.getColorTextureView());
            if (timer != null) timer.mark(enc, "ground");
        }
        draw(enc, main, frame, cu, solid, glow, true);
        if (!glass.isEmpty()) {
            for (Item it : glass) it.pipe = GLASS;
            enc.copyTextureToTexture(main.getColorTexture(), scene.tex, 0, 0, 0, 0, 0, main.width, main.height);
            draw(enc, main, frame, cu, glass, List.of(), false);
        }
        if (timer != null) timer.mark(enc, "objects");
        return mips[0].view;
    }

    private void sceneCopy(CommandEncoder enc, RenderTarget main) {
        enc.copyTextureToTexture(main.getColorTexture(), scene.tex, 0, 0, 0, 0, 0, main.width, main.height);
        Gpu.Tex[] c = {blur1, blur2, blur3};
        GpuTextureView from = scene.view;
        for (Gpu.Tex t : c) {
            GpuTextureView f = from;
            Gpu.pass(enc, "scene blur", DOWN, p -> p.setUniform("In", f, Gpu.linear()), t.view);
            from = t.view;
        }
    }

    private void draw(CommandEncoder enc, RenderTarget main, GpuBufferSlice frame, GpuBufferSlice cu, List<Item> list, List<Item> bright, boolean first) {
        List<Item> all = new ArrayList<>(list);
        all.addAll(bright);
        GpuBufferSlice[] u = new GpuBufferSlice[all.size()];
        for (int i = 0; i < u.length; i++) u[i] = itemUbo(enc, all.get(i));
        try (RenderPass p = enc.createRenderPass(RenderPassDescriptor.builder(() -> "newyearcountdown cigar objects")
                .withColorAttachment(color.view, Optional.of(new Vector4f(0, 0, 0, 0))).withDepthAttachment(depth.view, OptionalDouble.of(0)).build())) {
            for (int i = 0; i < u.length; i++) {
                Item it = all.get(i);
                p.setPipeline(RenderSystem.getCompiledPipeline(it.pipe));
                RenderSystem.bindDefaultUniforms(p);
                p.setUniform("Smoke", frame);
                p.setUniform("Obj", u[i]);
                p.setUniform("Caps", cu);
                p.setUniform("SceneBlur", blur3.view, Gpu.linear());
                p.setUniform("SceneDepth", main.getDepthTextureView(), Gpu.nearest());
                it.bind.accept(p);
                it.draw.accept(p);
            }
        }
        GpuTextureView noise = texture("blue_noise");
        for (int k = 0; k < 2; k++) {
            RenderPassDescriptor.Builder d = RenderPassDescriptor.builder(() -> "newyearcountdown cigar resolve").withColorAttachment(main.getColorTextureView());
            if (k == 1) d.withDepthAttachment(main.getDepthTextureView());
            try (RenderPass p = enc.createRenderPass(d.build())) {
                p.setPipeline(RenderSystem.getCompiledPipeline((k == 0 ? RESOLVE : RESOLVE_Z)[scale - 1]));
                RenderSystem.bindDefaultUniforms(p);
                p.setUniform("ObjColor", color.view, Gpu.nearest());
                p.setUniform("ObjDepth", depth.view, Gpu.nearest());
                p.setUniform("Noise", noise, Gpu.nearest());
                p.draw(3, 1, 0, 0);
            }
        }
        if (!first) return;
        GpuTextureView from = color.view;
        for (int i = 0; i < mips.length; i++) {
            GpuTextureView f = from;
            Gpu.pass(enc, "bloom down", i == 0 ? BRIGHT : DOWN, p -> p.setUniform("In", f, Gpu.linear()), mips[i].view);
            from = mips[i].view;
        }
        for (int i = mips.length - 1; i > 0; i--) {
            GpuTextureView f = mips[i].view;
            Gpu.pass(enc, "bloom up", UP, p -> p.setUniform("In", f, Gpu.linear()), mips[i - 1].view);
        }
    }

    /** 연기 합성이 없을 때 번짐만 화면에 더한다. */
    void bloomOnly(CommandEncoder enc, RenderTarget main) {
        Gpu.pass(enc, "bloom add", UP_LDR, p -> p.setUniform("In", mips[0].view, Gpu.linear()), main.getColorTextureView());
    }

    private void closeTargets() {
        Gpu.close(color, depth, scene, blur1, blur2, blur3, black);
        Gpu.close(mips);
        color = null;
    }

    @Override
    public void close() {
        ubo.close();
        if (color != null) closeTargets();
    }
}
