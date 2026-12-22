package dev.newyear.countdown.client.decor;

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
import dev.newyear.countdown.decor.DecorEntity;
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
    private static final double SOLID_RANGE = 160, GLOW_RANGE = 288;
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
        /** 내용이 스스로 바뀌는 전광판은 혼자 한 구역을 쓴다: 지금 그려진 내용. */
        String key;
        final GpuBuffer[] buffers = new GpuBuffer[3];
        final int[] quads = new int[3];
        AABB box;
        boolean dirty = true, waiting;
        /** 밝기를 재 둔 곳들 {위치, 밝기}. */
        final List<long[]> lights = new ArrayList<>();
        GpuBufferSlice transform;
        double distance;

        Region(BlockPos origin) {
            this.origin = origin;
        }

        void close() {
            for (int i = 0; i < 3; i++) {
                if (buffers[i] != null) buffers[i].close();
                buffers[i] = null;
                quads[i] = 0;
            }
        }
    }

    private static final Map<Object, Region> REGIONS = new HashMap<>();
    private static final Map<DecorEntity, Object> HOME = new HashMap<>();
    private static final List<Region> VISIBLE = new ArrayList<>();
    private static ClientLevel level;
    private static TextureAtlasSprite atlasMark;
    private static int frame, maxQuads;
    private static boolean broken;
    private static final long START = System.nanoTime();
    /** 통계 (/decorstats). */
    static int drawnRegions, drawnQuads, rebuilds;

    static void add(DecorEntity be) {
        remove(be);
        BlockPos p = be.getBlockPos();
        Object home = DecorVisuals.key(be) != null ? be : new BlockPos(p.getX() >> REGION, p.getY() >> REGION, p.getZ() >> REGION);
        HOME.put(be, home);
        Region r = REGIONS.computeIfAbsent(home, k -> new Region(new BlockPos(p.getX() >> REGION << REGION, p.getY() >> REGION << REGION, p.getZ() >> REGION << REGION)));
        r.owners.add(be);
        r.dirty = true;
        for (Region q : REGIONS.values()) if (q.waiting) q.dirty = true;   // 이 블록이 다른 줄의 끝일 수 있다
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
        if (home == null || REGIONS.get(home) == null) add(be);
        else REGIONS.get(home).dirty = true;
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
        for (int i = 0; i < 3; i++) {
            if (m.size[i] == 0) continue;
            ByteBuffer b = MemoryUtil.memAlloc(m.size[i] * 4).order(ByteOrder.nativeOrder());
            try {
                b.asIntBuffer().put(m.data[i], 0, m.size[i]);
                b.limit(m.size[i] * 4);
                r.buffers[i] = RenderSystem.getDevice().createBuffer(() -> "newyearcountdown decor", GpuBuffer.USAGE_VERTEX, b);
            } finally {
                MemoryUtil.memFree(b);
            }
            r.quads[i] = m.size[i] / DecorMesh.INTS / 4;
        }
        if (m.maxX >= m.minX) {
            r.box = new AABB(m.minX, m.minY, m.minZ, m.maxX, m.maxY, m.maxZ).move(r.origin).inflate(0.5);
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
        }
        if (level == null || REGIONS.isEmpty()) return;
        TextureAtlasSprite mark = mc.getAtlasManager().get(new net.minecraft.client.resources.model.sprite.SpriteId(TextureAtlas.LOCATION_BLOCKS, ModReg.id("block/decor/mat/white")));
        if (mark != atlasMark) {
            atlasMark = mark;
            DecorMesh.forgetSprites();
            rebuildAll();
        }
        frame++;
        int turn = 0, n = REGIONS.size();
        long until = System.nanoTime() + 4_000_000;
        float time = (float) ((System.nanoTime() - START) / 1e9 % 3600);
        maxQuads = 1;
        drawnQuads = 0;
        for (Iterator<Region> it = REGIONS.values().iterator(); it.hasNext(); ) {
            Region r = it.next();
            if (r.owners.isEmpty()) {
                r.close();
                it.remove();
                continue;
            }
            // 밝기는 구역을 돌아가며 확인한다 (한 구역에 40프레임쯤마다)
            if (!r.dirty && (turn++ + frame) % Math.max(40, n) == 0 && lightChanged(r)) r.dirty = true;
            DecorEntity one = r.owners.iterator().next();
            String key = DecorVisuals.key(one);
            if (key != null && !key.equals(r.key)) {
                r.key = key;
                r.dirty = true;
            }
            if (r.dirty && (r.box == null || key != null || System.nanoTime() < until)) build(r);
            if (r.box == null) continue;
            r.distance = Math.sqrt(r.box.distanceToSqr(cam.pos));
            if (r.distance > GLOW_RANGE || !cam.cullFrustum.isVisible(r.box)) continue;
            r.transform = RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f(cam.viewRotationMatrix), new Vector4f(time, 1, 1, 1),
                    new Vector3f((float) (r.origin.getX() - cam.pos.x), (float) (r.origin.getY() - cam.pos.y), (float) (r.origin.getZ() - cam.pos.z)), new Matrix4f());
            VISIBLE.add(r);
            for (int q : r.quads) {
                maxQuads = Math.max(maxQuads, q);
                drawnQuads += q;
            }
        }
        drawnRegions = VISIBLE.size();
        if (!VISIBLE.isEmpty()) RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).getBuffer(maxQuads * 6);   // 묶음 안에서 늘어나지 않게 미리
    }

    /** 불투명 모양: 바닐라의 불투명 묶음 끝에서 (LevelRendererDecorMixin). 유리·물이 이 위에 제대로 겹친다. */
    public static void solid(RenderPass pass) {
        draw(pass, SOLID, DecorMesh.SOLID, SOLID_RANGE);
    }

    /** 유리와 불빛: 장면을 다 그린 뒤. */
    static void translucent() {
        boolean any = false;
        for (Region r : VISIBLE) any |= r.quads[DecorMesh.GLASS] + r.quads[DecorMesh.GLOW] > 0;
        if (!any || broken) return;
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (main.getColorTextureView() == null || main.getDepthTextureView() == null) return;
        try (RenderPass p = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "newyearcountdown decor", main.getColorTextureView(), Optional.empty(),
                main.getDepthTextureView(), OptionalDouble.empty())) {
            RenderSystem.bindDefaultUniforms(p);
            draw(p, GLASS, DecorMesh.GLASS, SOLID_RANGE);
            draw(p, GLOW, DecorMesh.GLOW, GLOW_RANGE);
        }
    }

    private static void draw(RenderPass p, RenderPipeline pipeline, int layer, double range) {
        if (broken || VISIBLE.isEmpty()) return;
        try {
            boolean first = true;
            RenderSystem.AutoStorageIndexBuffer idx = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
            for (Region r : VISIBLE) {
                if (r.quads[layer] == 0 || r.buffers[layer] == null || r.distance > range) continue;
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
                p.setUniform("DynamicTransforms", r.transform);
                p.setVertexBuffer(0, r.buffers[layer].slice());
                p.drawIndexed(r.quads[layer] * 6, 1, 0, 0, 0);
            }
        } catch (RuntimeException e) {
            broken = true;
            NewYearCountdown.LOGGER.error("[꾸미기] 조명을 그리지 못해 끕니다", e);
        }
    }
}
