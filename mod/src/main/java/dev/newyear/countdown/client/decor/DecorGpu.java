package dev.newyear.countdown.client.decor;

import dev.newyear.countdown.client.ShaderPacks;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BlendFactor;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.CompareOp;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.NewYearCountdown;
import dev.newyear.countdown.client.ClientConfig;
import dev.newyear.countdown.client.ClientCountdown;
import dev.newyear.countdown.client.GeoBuffers;
import dev.newyear.countdown.client.MeshGpu;
import dev.newyear.countdown.decor.DecorEntity;
import dev.newyear.countdown.decor.LightShow;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

/**
 * 줄조명·네온·샹들리에·전광판을 그린다. 32칸 구역마다 모양을 하나로 합쳐 그래픽 카드에 올려 두고,
 * 설정·밝기가 바뀐 구역만 다시 만든다. 깜빡임은 셰이더가 맡으므로 전구가 수천 개여도 매 프레임 CPU 가 할 일은 구역 수만큼뿐이다.
 */
public final class DecorGpu {
    private static final BlendFunction ADD = new BlendFunction(BlendFactor.ONE, BlendFactor.ONE, BlendFactor.ZERO, BlendFactor.ONE);
    private static final RenderPipeline SOLID = pipeline("solid", "decor", ColorTargetState.DEFAULT, true);
    private static final RenderPipeline GLASS = pipeline("glass", "decor", new ColorTargetState(BlendFunction.TRANSLUCENT), false);
    private static final RenderPipeline GLOW = pipeline("glow", "decor_glow", new ColorTargetState(ADD), false);

    /** 모양을 그리는 거리와 불빛을 그리는 거리 (칸). */
    private static final double GLOW_RANGE = 288;
    private static final int REGION = 5;   // 2^5 = 32칸

    private DecorGpu() {}

    private static RenderPipeline pipeline(String name, String shader, ColorTargetState target, boolean depth) {
        RenderPipeline.Builder b = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                .withLocation(ModReg.id("pipeline/decor_" + name))
                .withVertexShader(ModReg.id("core/" + shader))
                .withFragmentShader(ModReg.id("core/" + shader))
                .withVertexBinding(0, DefaultVertexFormat.ENTITY)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withColorTargetState(target)
                .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, depth))
                .withCull(false);
        if (!name.equals("glow")) b.withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER2);
        return RenderPipelines.register(b.build());
    }

    static void init() {}

    // ------------------------------------------------------------------ 구역

    private static final class Region {
        final BlockPos origin;
        final Set<DecorEntity> owners = new LinkedHashSet<>();
        /** 조명 그룹과 순번: 한 구역은 같은 그룹·순번끼리만 모인다. 그래서 행사 색은 구역마다 한 벌이면 된다. */
        String group = "";
        int order;
        /** 블록 엔티티가 없는 조명들 {칸 → 모양을 떴을 때의 상태}. 행사 때만 만들고 그린다. */
        Map<BlockPos, BlockState> lamps;
        List<Moving> moving = List.of();
        double range = 160;
        /** 내용이 스스로 바뀌는 전광판은 혼자 한 구역을 쓴다: 지금 그려진 내용. */
        String key;
        final GpuBuffer[] buffers = new GpuBuffer[3];
        final int[] quads = new int[3];
        /** 불투명 면의 크기, 큰 것부터 (버퍼의 차례). */
        float[] sizes = {};
        AABB box;
        boolean dirty = true, waiting;
        /** 밝기를 재 둔 곳들 {위치, 밝기}. */
        final List<long[]> lights = new ArrayList<>();
        GpuBufferSlice transform;
        double distance;
        /** 이번에 그릴 불투명 면 수. */
        int solid;

        Region(BlockPos origin) {
            this.origin = origin;
        }

        void close() {
            for (Moving p : moving) p.close();
            moving = List.of();
            for (int i = 0; i < 3; i++) {
                if (buffers[i] != null) buffers[i].close();
                buffers[i] = null;
                quads[i] = 0;
            }
        }
    }

    /** 움직이는 부분: 모양은 그대로이고 매 프레임 행렬만 바뀐다. */
    private static final class Moving {
        final GpuBuffer[] buffers = new GpuBuffer[4];
        final int[] quads = new int[4];
        DecorMesh.Live live;
        Object key;
        net.minecraft.resources.Identifier skin;
        int light;
        DecorMesh.Motion motion;
        Vector3f at;
        GpuBufferSlice transform;

        void close() {
            for (int i = 0; i < buffers.length; i++) {
                if (buffers[i] != null) buffers[i].close();
                buffers[i] = null;
                quads[i] = 0;
            }
        }

        /** 내용이 달라졌으면 이 부분만 다시 만든다. */
        void refresh() {
            if (live == null) return;
            // 텍스처는 그리는 도중에 올릴 수 없으므로 여기에서 미리 불러 둔다
            skin = live.skin();
            if (skin != null) Minecraft.getInstance().getTextureManager().getTexture(skin);
            Object now = live.key();
            if (now.equals(key)) return;
            key = now;
            close();
            DecorMesh m = new DecorMesh();
            m.light = light;
            live.build(m);
            upload(m, buffers, quads);
        }
    }

    /** 합쳐 그리는 단위: 32칸 구역 + 조명 그룹 + 순번. */
    private record Cell(BlockPos cell, String group, int order, boolean lamp) {}

    private static BlockPos cell(BlockPos p) {
        return new BlockPos(p.getX() >> REGION, p.getY() >> REGION, p.getZ() >> REGION);
    }

    private static BlockPos corner(BlockPos p) {
        return new BlockPos(p.getX() >> REGION << REGION, p.getY() >> REGION << REGION, p.getZ() >> REGION << REGION);
    }

    private static final Map<Object, Region> REGIONS = new HashMap<>();
    private static final Map<DecorEntity, Object> HOME = new HashMap<>();
    private static final List<Region> VISIBLE = new ArrayList<>();
    private static ClientLevel level;
    private static TextureAtlasSprite atlasMark;
    private static int frame, maxQuads;
    private static net.minecraft.world.phys.Vec3 eye = net.minecraft.world.phys.Vec3.ZERO;
    private static boolean broken;
    /** 통계 (/decorstats). */
    static int drawnRegions, drawnQuads, rebuilds;

    static void add(DecorEntity be) {
        remove(be);
        if (!be.def().hasEntity(be.getBlockState())) return;
        BlockPos p = be.getBlockPos();
        Object home = home(be);
        HOME.put(be, home);
        Region r = REGIONS.computeIfAbsent(home, k -> new Region(corner(p)));
        r.group = be.group();
        r.order = be.order();
        r.owners.add(be);
        r.dirty = true;
        for (Region q : REGIONS.values()) if (q.waiting) q.dirty = true;   // 이 블록이 다른 줄의 끝일 수 있다
    }

    private static Object home(DecorEntity be) {
        return DecorVisuals.key(be, eye, null) != null ? be : new Cell(cell(be.getBlockPos()), be.group(), be.order(), false);
    }

    /** 불려 있는 블록 엔티티 조명 가운데 이 그룹인 것의 수. */
    static int count(String group) {
        int n = 0;
        for (DecorEntity be : HOME.keySet()) if (be.group().equals(group)) n++;
        return n;
    }

    /** 멀리서 볼 때의 모양을 만들고 있는지 (key 가 "far"). */
    static boolean far(DecorEntity be) {
        Region r = REGIONS.get(HOME.get(be));
        return r != null && "far".equals(r.key);
    }

    /** 블록 엔티티가 없는 조명들의 소속이 바뀌었다 (지금 있는 차원의 것 전부). */
    static void lamps() {
        ClientLevel now = Minecraft.getInstance().level;
        REGIONS.entrySet().removeIf(e -> {
            if (e.getValue().lamps == null) return false;
            e.getValue().close();
            return true;
        });
        if (now == null) return;
        ClientLights.lights(now.dimension().identifier().toString()).forEach((at, m) -> {
            BlockPos p = BlockPos.of(at);
            Region r = REGIONS.computeIfAbsent(new Cell(cell(p), m.group(), m.order(), true), k -> new Region(corner(p)));
            if (r.lamps == null) r.lamps = new HashMap<>();
            r.lamps.put(p, null);
            r.group = m.group();
            r.order = m.order();
        });
    }

    static void remove(DecorEntity be) {
        Object home = HOME.remove(be);
        Region r = home == null ? null : REGIONS.get(home);
        if (r == null) return;
        r.owners.remove(be);
        r.dirty = true;
    }

    static void changed(DecorEntity be) {
        Object home = HOME.get(be);
        if (home == null || REGIONS.get(home) == null || home instanceof Cell && !home.equals(home(be)) || home == be && home(be) != be) add(be);
        else {
            Region r = REGIONS.get(home);
            r.group = be.group();
            r.order = be.order();
            r.dirty = true;
        }
    }

    /** 목표 시각의 시계에서 잠깐 흩어지는 입자 (시계마다 틱에 몇 개, 1.5초). */
    static void sparks(Minecraft mc) {
        if (mc.level == null || mc.isPaused() || ClientLights.effects() == 0) return;
        for (DecorEntity be : HOME.keySet()) {
            if (!be.def().id.equals("tower_clock") || !be.flag("Event")) continue;
            double t = ClientLights.left(be.group());
            if (t > 0 || t < -1.5) continue;
            Frame f = Frame.block(dev.newyear.countdown.decor.DecorBlock.facing(be.getBlockState())).at(0.5f, 0.5f, 0.6f);
            float r = be.number("Size") / 2f;
            for (int i = 0; i < (ClientLights.effects() == 2 ? 6 : 2); i++) {
                double a = mc.level.getRandom().nextDouble() * Math.PI * 2;
                float x = (float) Math.cos(a), y = (float) Math.sin(a), v = 0.12f;
                BlockPos p = be.getBlockPos();
                mc.level.addParticle(net.minecraft.core.particles.ParticleTypes.END_ROD, true, false, p.getX() + f.px(x * r, y * r, 0), p.getY() + f.py(x * r, y * r, 0), p.getZ() + f.pz(x * r, y * r, 0),
                        f.right().x * x * v + f.out().x * 0.05, y * v, f.right().z * x * v + f.out().z * 0.05);
            }
        }
    }

    static void clear() {
        for (Region r : REGIONS.values()) r.close();
        REGIONS.clear();
        HOME.clear();
        VISIBLE.clear();
        level = null;
    }

    static void rebuildAll() {
        for (Region r : REGIONS.values()) r.dirty = true;
    }

    // ------------------------------------------------------------------ 만들기

    private static void build(Region r) {
        rebuilds++;
        r.dirty = false;
        r.waiting = false;
        r.lights.clear();
        DecorMesh m = new DecorMesh();
        if (r.lamps != null) for (Map.Entry<BlockPos, BlockState> e : r.lamps.entrySet()) {
            BlockPos p = e.getKey();
            BlockState s = level.getBlockState(p);
            e.setValue(s);
            m.ox = p.getX() - r.origin.getX();
            m.oy = p.getY() - r.origin.getY();
            m.oz = p.getZ() - r.origin.getZ();
            m.light = 0;
            LampOverlay.build(m, level, p, s);
        }
        for (DecorEntity be : r.owners) {
            BlockPos p = be.getBlockPos();
            m.ox = p.getX() - r.origin.getX();
            m.oy = p.getY() - r.origin.getY();
            m.oz = p.getZ() - r.origin.getZ();
            m.light = light(r, p);
            try {
                if (!DecorVisuals.build(be, m, level, q -> light(r, q))) r.waiting = true;
            } catch (RuntimeException e) {
                NewYearCountdown.LOGGER.error("[꾸미기] 모양을 만들지 못했습니다: {} {}", be.def().id, p, e);
            }
        }
        r.close();
        r.box = null;
        r.range = m.range;
        r.sizes = bySize(m);
        upload(m, r.buffers, r.quads);
        if (!m.parts.isEmpty()) {
            r.moving = new ArrayList<>();
            for (DecorMesh.Part p : m.parts) {
                Moving v = new Moving();
                v.motion = p.motion();
                v.at = new Vector3f(p.x(), p.y(), p.z());
                v.live = p.live();
                v.light = p.mesh().light;
                if (v.live == null) upload(p.mesh(), v.buffers, v.quads);
                r.moving.add(v);
            }
        }
        if (m.maxX >= m.minX) {
            r.box = new AABB(m.minX, m.minY, m.minZ, m.maxX, m.maxY, m.maxZ).move(r.origin).inflate(0.5);
        }
    }

    /**
     * 불투명 면을 큰 것부터 늘어놓는다: 먼 구역은 앞의 몇 개만 그려, 한 점도 안 되는 작은 조각을 그리느라 쓰는 시간을 던다.
     * 유리와 불빛은 겹치는 차례가 색을 바꾸므로 건드리지 않는다.
     */
    private static float[] bySize(DecorMesh m) {
        int stride = DecorMesh.INTS * 4, n = m.size[DecorMesh.SOLID] / stride;
        int[] from = m.data[DecorMesh.SOLID];
        long[] order = new long[n];
        for (int q = 0; q < n; q++) {
            float a = edge(from, q * stride, q * stride + DecorMesh.INTS), b = edge(from, q * stride + DecorMesh.INTS, q * stride + 2 * DecorMesh.INTS);
            float size = Math.min(Math.max(a, b), Math.min(a, b) * 6);
            order[q] = (long) (0x7FFFFFFF - Float.floatToIntBits(size)) << 32 | q;
        }
        java.util.Arrays.sort(order);
        int[] to = new int[from.length];
        float[] sizes = new float[n];
        for (int i = 0; i < n; i++) {
            System.arraycopy(from, (int) order[i] * stride, to, i * stride, stride);
            sizes[i] = Float.intBitsToFloat(0x7FFFFFFF - (int) (order[i] >>> 32));
        }
        m.data[DecorMesh.SOLID] = to;
        return sizes;
    }

    private static float edge(int[] d, int a, int b) {
        float x = Float.intBitsToFloat(d[a]) - Float.intBitsToFloat(d[b]), y = Float.intBitsToFloat(d[a + 1]) - Float.intBitsToFloat(d[b + 1]);
        float z = Float.intBitsToFloat(d[a + 2]) - Float.intBitsToFloat(d[b + 2]);
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    private static void upload(DecorMesh m, GpuBuffer[] buffers, int[] quads) {
        for (int i = 0; i < buffers.length; i++) {
            if (m.size[i] == 0) continue;
            ByteBuffer b = MemoryUtil.memAlloc(m.size[i] * 4).order(ByteOrder.nativeOrder());
            try {
                b.asIntBuffer().put(m.data[i], 0, m.size[i]);
                b.limit(m.size[i] * 4);
                buffers[i] = RenderSystem.getDevice().createBuffer(() -> "newyearcountdown decor", GpuBuffer.USAGE_VERTEX, b);
            } finally {
                MemoryUtil.memFree(b);
            }
            quads[i] = m.size[i] / DecorMesh.INTS / 4;
        }
    }

    private static int light(Region r, BlockPos p) {
        int l = LightCoordsUtil.getLightCoords(level, p);
        if (r.lights.size() < 256) r.lights.add(new long[]{p.asLong(), l});
        return l;
    }

    private static boolean lightChanged(Region r) {
        for (long[] l : r.lights) if (LightCoordsUtil.getLightCoords(level, BlockPos.of(l[0])) != (int) l[1]) return true;
        return false;
    }

    // ------------------------------------------------------------------ 그리기

    /** 장면을 그리기 전 (COLLECT_SUBMITS): 바뀐 구역을 다시 만들고, 보이는 구역의 변환을 올린다. */
    static void prepare(CameraRenderState cam) {
        VISIBLE.clear();
        if (broken) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != level) {
            // 다른 월드의 것은 버린다 (불러오기 소식은 이미 새 월드 것이 와 있을 수 있다)
            level = mc.level;
            for (DecorEntity be : new ArrayList<>(HOME.keySet())) if (be.getLevel() != level) remove(be);
            lamps();
        }
        if (level == null || REGIONS.isEmpty()) return;
        TextureAtlasSprite mark = mc.getAtlasManager().get(new net.minecraft.client.resources.model.sprite.SpriteId(TextureAtlas.LOCATION_BLOCKS, ModReg.id("block/decor/mat/white")));
        if (mark != atlasMark) {
            atlasMark = mark;
            DecorMesh.forgetSprites();
            ArchVisuals.forgetShapes();
            BoardFont.forget();
            rebuildAll();
        }
        frame++;
        eye = cam.pos;
        int turn = 0, n = REGIONS.size();
        long until = System.nanoTime() + 4_000_000;
        // 서버 시각을 쓰므로 모두가 같은 깜빡임을 본다
        float time = (float) (ClientCountdown.now() % 3_600_000 / 1000.0);
        Vector4f clock = new Vector4f(time, switch (ClientLights.effects()) { case 0 -> 0; case 1 -> 0.35f; default -> 1; }, 1, 1);
        maxQuads = 1;
        drawnQuads = 0;
        for (Iterator<Region> it = REGIONS.values().iterator(); it.hasNext(); ) {
            Region r = it.next();
            if (r.owners.isEmpty() && r.lamps == null) {
                r.close();
                it.remove();
                continue;
            }
            LightShow show = ClientLights.show(r.group, r.order);
            if (r.lamps != null) {
                if (show.mix() <= 0.002f) continue;   // 행사가 아니면 블록 모델 그대로다
                if (!r.dirty && (turn++ + frame) % 20 == 0) for (Map.Entry<BlockPos, BlockState> e : r.lamps.entrySet()) if (level.getBlockState(e.getKey()) != e.getValue()) {
                    r.dirty = true;
                    break;
                }
            }
            // 밝기는 구역을 돌아가며 확인한다 (한 구역에 40프레임쯤마다)
            if (!r.dirty && (turn++ + frame) % Math.max(40, n) == 0 && lightChanged(r)) r.dirty = true;
            String key = r.lamps != null ? null : DecorVisuals.key(r.owners.iterator().next(), cam.pos, r.key);
            if (key != null && !key.equals(r.key)) {
                r.key = key;
                r.dirty = true;
            }
            if (r.dirty && (r.box == null || key != null || System.nanoTime() < until)) build(r);
            if (r.box == null) continue;
            // 거리를 줄이는 설정은 거리를 그만큼 멀게 치는 것과 같다
            r.distance = Math.sqrt(r.box.distanceToSqr(cam.pos)) * 100 / ClientConfig.get().decorDistance;
            if (r.distance > Math.max(ClientConfig.get().decorGlow ? GLOW_RANGE : 0, r.range) || !cam.cullFrustum.isVisible(r.box)) continue;
            Vector3f at = new Vector3f((float) (r.origin.getX() - cam.pos.x), (float) (r.origin.getY() - cam.pos.y), (float) (r.origin.getZ() - cam.pos.z));
            r.transform = RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(cam.viewRotationMatrix), clock, at, event(show, 1, 1));
            VISIBLE.add(r);
            for (Moving p : r.moving) {
                DecorMesh.Look look = new DecorMesh.Look();
                Matrix4f local = new Matrix4f().translation(at.x + p.at.x, at.y + p.at.y, at.z + p.at.z);
                p.transform = null;
                if (!p.motion.at(local, look)) continue;
                p.refresh();
                p.transform = RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(cam.viewRotationMatrix).mul(local), clock, new Vector3f(), event(show, look.cut, look.dim));
                for (int q : p.quads) {
                    maxQuads = Math.max(maxQuads, q);
                    drawnQuads += q;
                }
            }
            r.solid = r.quads[DecorMesh.SOLID];
            if (r.distance > 4) r.solid = GeoBuffers.atLeast(r.sizes, MeshGpu.smallest(cam, r.distance));
            for (int i = 0; i < 3; i++) {
                maxQuads = Math.max(maxQuads, r.quads[i]);
                drawnQuads += i == DecorMesh.SOLID ? r.solid : r.quads[i];
            }
        }
        drawnRegions = VISIBLE.size();
        if (!VISIBLE.isEmpty()) RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).getBuffer(maxQuads * 6);   // 묶음 안에서 늘어나지 않게 미리
    }

    /** 행사 색과 밝기를 셰이더로 (decor_anim.glsl 의 TextureMat). */
    private static Matrix4f event(LightShow s, float cut, float dim) {
        return new Matrix4f((s.a() >> 16 & 255) / 255f, (s.a() >> 8 & 255) / 255f, (s.a() & 255) / 255f, s.mix(),
                (s.b() >> 16 & 255) / 255f, (s.b() >> 8 & 255) / 255f, (s.b() & 255) / 255f, s.level(),
                s.sparkle(), s.rainbow() ? 1 : 0, cut, dim, 0, 0, 0, 1);
    }

    /** 불투명 모양: 바닐라의 불투명 묶음 끝에서 (LevelRendererDecorMixin). 유리·물이 이 위에 제대로 겹친다. */
    public static void solid(RenderPass pass) {
        if (ShaderPacks.active()) return;
        draw(pass, SOLID, DecorMesh.SOLID, 0);
        skins(pass);
    }

    /** 순위 전광판의 얼굴: 사람마다 텍스처가 달라 하나씩 그린다. */
    private static void skins(RenderPass p) {
        if (broken) return;
        Minecraft mc = Minecraft.getInstance();
        boolean first = true;
        try {
            for (Region r : VISIBLE) for (Moving v : r.moving) {
                if (v.transform == null || v.quads[DecorMesh.SKIN] == 0 || v.skin == null) continue;
                if (first) {
                    first = false;
                    RenderSystem.AutoStorageIndexBuffer idx = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
                    p.setPipeline(RenderSystem.getCompiledPipeline(SOLID));
                    p.setUniform("Sampler2", mc.gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
                    p.setIndexBuffer(idx.getBuffer(maxQuads * 6), idx.type());
                }
                p.setUniform("Sampler0", mc.getTextureManager().getTexture(v.skin).getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST));
                p.setUniform("DynamicTransforms", v.transform);
                p.setVertexBuffer(0, v.buffers[DecorMesh.SKIN].slice());
                p.drawIndexed(v.quads[DecorMesh.SKIN] * 6, 1, 0, 0, 0);
            }
        } catch (RuntimeException e) {
            broken = true;
            NewYearCountdown.LOGGER.error("[꾸미기] 순위 전광판의 얼굴을 그리지 못해 끕니다", e);
        }
    }

    /** 불려 있는 이 종류의 장식들. */
    static List<DecorEntity> all(String id) {
        List<DecorEntity> out = new ArrayList<>();
        for (DecorEntity be : HOME.keySet()) if (be.def().id.equals(id)) out.add(be);
        return out;
    }

    /** 쉐이더 팩을 쓸 때: 불투명한 것까지 모두, 완성된 화면 위에 그린다. */
    static void late() {
        if (broken || VISIBLE.isEmpty()) return;
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (main.getColorTextureView() == null || main.getDepthTextureView() == null) return;
        try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "newyearcountdown decor solid", main.getColorTextureView(), Optional.empty(),
                main.getDepthTextureView(), OptionalDouble.empty())) {
            RenderSystem.bindDefaultUniforms(p);
            draw(p, SOLID, DecorMesh.SOLID, 0);
            skins(p);
        }
        translucent();
    }

    /** 유리와 불빛: 장면을 다 그린 뒤. */
    static void translucent() {
        boolean any = false;
        for (Region r : VISIBLE) any |= !r.moving.isEmpty() || r.quads[DecorMesh.GLASS] + r.quads[DecorMesh.GLOW] > 0;
        if (!any || broken) return;
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (main.getColorTextureView() == null || main.getDepthTextureView() == null) return;
        try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "newyearcountdown decor", main.getColorTextureView(), Optional.empty(),
                main.getDepthTextureView(), OptionalDouble.empty())) {
            RenderSystem.bindDefaultUniforms(p);
            draw(p, GLASS, DecorMesh.GLASS, 0);
            if (ClientConfig.get().decorGlow) draw(p, GLOW, DecorMesh.GLOW, GLOW_RANGE);
        }
    }

    private static void draw(RenderPass p, RenderPipeline pipeline, int layer, double range) {
        if (broken || VISIBLE.isEmpty()) return;
        try {
            boolean first = true;
            RenderSystem.AutoStorageIndexBuffer idx = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
            for (Region r : VISIBLE) {
                if (r.distance > Math.max(range, r.range)) continue;
                int quads = layer == DecorMesh.SOLID ? r.solid : r.quads[layer];
                boolean some = quads > 0;
                for (Moving v : r.moving) some |= v.transform != null && v.quads[layer] > 0;
                if (!some) continue;
                if (first) {
                    first = false;
                    Minecraft mc = Minecraft.getInstance();
                    p.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
                    if (layer != DecorMesh.GLOW) {
                        p.setUniform("Sampler0", mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS).getTextureView(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST, true));
                        p.setUniform("Sampler2", mc.gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
                    }
                    p.setIndexBuffer(idx.getBuffer(maxQuads * 6), idx.type());
                }
                if (quads > 0) {
                    p.setUniform("DynamicTransforms", r.transform);
                    p.setVertexBuffer(0, r.buffers[layer].slice());
                    p.drawIndexed(quads * 6, 1, 0, 0, 0);
                }
                for (Moving v : r.moving) if (v.transform != null && v.quads[layer] > 0) {
                    p.setUniform("DynamicTransforms", v.transform);
                    p.setVertexBuffer(0, v.buffers[layer].slice());
                    p.drawIndexed(v.quads[layer] * 6, 1, 0, 0, 0);
                }
            }
        } catch (RuntimeException e) {
            broken = true;
            NewYearCountdown.LOGGER.error("[꾸미기] 조명을 그리지 못해 끕니다", e);
        }
    }
}
