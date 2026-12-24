package dev.newyear.countdown.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.NewYearCountdown;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.core.SectionPos;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

/**
 * 미리 만든 모양(GeoBuffers.Mesh)을 그래픽 카드에 한 번만 올려 두고 그린다. 매 프레임 보내는 것은 기기마다 자리와 밝기 52바이트뿐이고,
 * 같은 기기 여러 대는 한 번에 그린다. 예전에는 보이는 기기의 모든 정점을 매 프레임 CPU 로 옮기고 다시 올려,
 * 카지노 안에서 프레임 시간의 절반 넘게 썼다. 월드를 그리는 동안에만 쓴다 (인벤토리·손·미리보기는 GeoBuffers 가 하던 대로).
 */
public final class MeshGpu {
    private static final VertexFormat INSTANCE = VertexFormat.builder(1)
            .addAttribute("InstanceX", GpuFormat.RGBA32_FLOAT)
            .addAttribute("InstanceY", GpuFormat.RGBA32_FLOAT)
            .addAttribute("InstanceZ", GpuFormat.RGBA32_FLOAT)
            .addAttribute("InstanceLight", GpuFormat.RG16_SINT)
            .build();
    private static final int BYTES = 52;
    /** 구멍 없는 닫힌 상자들: 등진 면은 그리지 않는다. */
    private static final RenderPipeline SOLID = pipeline("mesh_solid", false);
    /** 텍스처에 구멍이 있어 안쪽 뒷면도 보이는 것. */
    private static final RenderPipeline HOLES = pipeline("mesh_holes", true);

    private MeshGpu() {}

    private static RenderPipeline pipeline(String name, boolean twoSided) {
        RenderPipeline.Builder b = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_LIGHT_DIR_SNIPPET)
                .withLocation(ModReg.id("pipeline/" + name))
                .withVertexShader(ModReg.id("core/mesh"))
                .withFragmentShader(ModReg.id("core/mesh"))
                .withVertexBinding(0, DefaultVertexFormat.ENTITY)
                .withVertexBinding(1, INSTANCE)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withColorTargetState(ColorTargetState.DEFAULT)
                .withDepthStencilState(DepthStencilState.DEFAULT)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0_SAMPLER2)
                .withCull(!twoSided);
        if (twoSided) b.withShaderDefine("TWO_SIDED");
        return RenderPipelines.register(b.build());
    }

    /** 클래스를 일찍 불러 파이프라인을 자원 읽기 전에 등록한다. */
    public static void init() {}

    /** 렌더 타입 하나의 모양과, 이번에 그릴 자리들. */
    static final class Batch {
        final GeoBuffers.Layer layer;
        private GpuBuffer vertices;
        private AbstractTexture texture;
        private int count, first;
        private float[] at = new float[13];
        private boolean solid;
        private float near;
        /** 거리 단계마다 {처음 자리, 자리 수, 그릴 면 수}. */
        private final int[] runs = new int[(NEAR.length + 1) * 3];
        private int runCount;

        Batch(GeoBuffers.Layer layer) {
            this.layer = layer;
        }
    }

    private static final List<Batch> QUEUE = new ArrayList<>();
    private static CameraRenderState camera;
    private static boolean broken;
    private static GpuBufferSlice instances, transform;
    private static int maxQuads;
    private static ByteBuffer staging;

    /** 월드에 놓인 것들을 모으기 시작한다 (LevelRenderer.render 의 처음). */
    public static void begin(CameraRenderState cam) {
        for (Batch b : QUEUE) b.count = 0;
        QUEUE.clear();
        instances = null;
        camera = broken || ShaderPacks.active() ? null : cam;
        if (camera != null) see(cam);
    }

    // ------------------------------------------------------------------ 그릴 필요가 있는지

    /** 카메라 둘레 32×32×32 청크 구역 가운데 바닐라가 보인다고 고른 것 (벽 뒤의 방은 빠진다). */
    private static final long[] SEEN = new long[512];
    private static int seenX, seenY, seenZ;
    private static boolean seen;
    /** 1칸 앞에 놓인 1칸이 화면에서 차지하는 점 수. */
    private static float pixels;
    /** 세부 설정마다: 이보다 작게 보이는 글자(높이, 화면의 점)는 읽을 수 없으니 그리지 않는다. */
    private static final float[] TEXT_PIXELS = {4f, 2.6f, 1.6f};
    /** 세부 설정마다: 이보다 작게 보이는 면(화면의 점)은 그리지 않는다. */
    private static final float[] QUAD_PIXELS = {2.2f, 1.1f, 0.5f};
    /** 거리를 나누는 곳 (칸). 같은 단계의 기기는 한 번에 그린다. */
    private static final float[] NEAR = {5, 9, 15, 24, 38, 60};
    private static int detail;
    /** 지난 프레임에 그린 수 {묶음, 자리, 사각형}. */
    static int drawnBatches, drawnInstances, drawnQuads;

    private static void scale(CameraRenderState cam) {
        detail = Math.clamp(ClientConfig.get().machineDetail, 0, 2);
        pixels = Math.abs(cam.projectionMatrix.m11()) * Minecraft.getInstance().gameRenderer.mainRenderTarget().height / 2f;
    }

    /** 이 거리에서 그릴 가장 작은 면의 크기 (칸). */
    public static float smallest(CameraRenderState cam, double distance) {
        scale(cam);
        return (float) (QUAD_PIXELS[detail] * distance / pixels);
    }

    private static void see(CameraRenderState cam) {
        Minecraft mc = Minecraft.getInstance();
        scale(cam);
        java.util.Arrays.fill(SEEN, 0);
        seenX = SectionPos.blockToSectionCoord(cam.pos.x) - 16;
        seenY = SectionPos.blockToSectionCoord(cam.pos.y) - 16;
        seenZ = SectionPos.blockToSectionCoord(cam.pos.z) - 16;
        var list = mc.levelRenderer.visibleSections();
        seen = !list.isEmpty();
        for (int i = 0, n = list.size(); i < n; i++) {
            long s = list.get(i).getSectionNode();
            int x = SectionPos.x(s) - seenX, y = SectionPos.y(s) - seenY, z = SectionPos.z(s) - seenZ;
            if ((x | y | z) >>> 5 == 0) SEEN[x << 4 | y >> 1] |= 1L << ((y & 1) << 5 | z);
        }
    }

    /**
     * 이 상자가 걸친 구역 가운데 하나라도 보이는가. 바닐라는 shouldRenderOffScreen 인 렌더러에 가림 계산을 적용하지 않아,
     * 건물 밖에 있어도 안쪽 기기를 모두 그렸다. 멀리 있거나 알 수 없으면 보인다고 친다.
     */
    static boolean reachable(AABB b) {
        if (camera == null || !seen) return true;
        int x0 = SectionPos.blockToSectionCoord(b.minX) - seenX, x1 = SectionPos.blockToSectionCoord(b.maxX) - seenX;
        int y0 = SectionPos.blockToSectionCoord(b.minY) - seenY, y1 = SectionPos.blockToSectionCoord(b.maxY) - seenY;
        int z0 = SectionPos.blockToSectionCoord(b.minZ) - seenZ, z1 = SectionPos.blockToSectionCoord(b.maxZ) - seenZ;
        if ((x0 | x1 | y0 | y1 | z0 | z1) >>> 5 != 0) return true;
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) {
            if ((SEEN[x << 4 | y >> 1] >>> ((y & 1) << 5 | z) & 1) != 0) return true;
        }
        return false;
    }

    /** 이 변환으로 놓은 글자가 읽을 수 없을 만큼 작게 보이는가 (멀거나, 눕혀 놓아 비스듬하거나). */
    static boolean tooSmall(Matrix4fc p) {
        if (camera == null) return false;
        float x = p.m30(), y = p.m31(), z = p.m32(), d2 = x * x + y * y + z * z;
        if (d2 < 4) return false;
        float up = across(p.m10(), p.m11(), p.m12(), x, y, z, d2), side = across(p.m00(), p.m01(), p.m02(), x, y, z, d2);
        float least = TEXT_PIXELS[detail] / (8 * pixels);
        return Math.min(up, side) < least * least * d2;
    }

    /** 벡터 a 에서 보는 방향과 직각인 부분의 길이의 제곱. */
    private static float across(float ax, float ay, float az, float x, float y, float z, float d2) {
        float along = ax * x + ay * y + az * z;
        return ax * ax + ay * ay + az * az - along * along / d2;
    }

    /** 그래픽 카드로 그릴 수 있는 때인지. */
    static boolean collecting() {
        return camera != null;
    }

    /** 화면 밖인지: pose 는 카메라를 원점으로 한 자리다. */
    static boolean outside(GeoBuffers.Mesh mesh, Matrix4fc pose) {
        if (mesh.radius < 0) return true;
        Vector3f c = pose.transformPosition(mesh.center, new Vector3f());
        float r = mesh.radius * (float) Math.sqrt(Math.max(pose.m00() * pose.m00() + pose.m01() * pose.m01() + pose.m02() * pose.m02(),
                Math.max(pose.m10() * pose.m10() + pose.m11() * pose.m11() + pose.m12() * pose.m12(), pose.m20() * pose.m20() + pose.m21() * pose.m21() + pose.m22() * pose.m22())));
        double x = camera.pos.x + c.x, y = camera.pos.y + c.y, z = camera.pos.z + c.z;
        return !camera.cullFrustum.isVisible(new AABB(x - r, y - r, z - r, x + r, y + r, z + r));
    }

    static void add(Batch b, Matrix4fc p, int light) {
        if (b.count == 0) {
            QUEUE.add(b);
            b.near = Float.MAX_VALUE;
        }
        int o = b.count * 13;
        if (o + 13 > b.at.length) b.at = java.util.Arrays.copyOf(b.at, b.at.length * 2);
        float[] a = b.at;
        a[o] = p.m00(); a[o + 1] = p.m10(); a[o + 2] = p.m20(); a[o + 3] = p.m30();
        a[o + 4] = p.m01(); a[o + 5] = p.m11(); a[o + 6] = p.m21(); a[o + 7] = p.m31();
        a[o + 8] = p.m02(); a[o + 9] = p.m12(); a[o + 10] = p.m22(); a[o + 11] = p.m32();
        a[o + 12] = Float.intBitsToFloat(light);
        b.near = Math.min(b.near, p.m30() * p.m30() + p.m31() * p.m31() + p.m32() * p.m32());
        b.count++;
    }

    /** 다 모았다: 그리기 묶음이 열리기 전에 자리들을 올린다. */
    public static void upload() {
        camera = null;
        if (QUEUE.isEmpty()) return;
        try {
            // 가까운 것부터: 뒤에 가려진 점을 덜 칠한다. 구멍 없는 것 먼저
            // 텍스처는 여기서 꺼낸다: 처음 쓰는 것이면 읽어 올리는데, 그리기 묶음 안에서는 올릴 수 없다
            for (Batch b : QUEUE) {
                b.solid = b.layer.solid();
                b.texture = Minecraft.getInstance().getTextureManager().getTexture(b.layer.texture);
            }
            QUEUE.sort(Comparator.<Batch>comparingInt(b -> b.solid ? 0 : 1).thenComparingDouble(b -> b.near));
            int total = 0;
            maxQuads = 1;
            drawnBatches = drawnQuads = 0;
            for (Batch b : QUEUE) {
                b.first = total;
                total += b.count;
                maxQuads = Math.max(maxQuads, b.layer.quads());
                if (b.vertices == null) {
                    ByteBuffer v = b.layer.vertices();
                    try {
                        b.vertices = RenderSystem.getDevice().createBuffer(() -> "newyearcountdown mesh", GpuBuffer.USAGE_VERTEX, v);
                    } finally {
                        MemoryUtil.memFree(v);
                    }
                }
            }
            for (Batch b : QUEUE) split(b);
            drawnInstances = total;
            if (staging == null || staging.capacity() < total * BYTES) {
                if (staging != null) MemoryUtil.memFree(staging);
                staging = MemoryUtil.memAlloc(Math.max(64 * BYTES, total * BYTES * 2));
            }
            staging.clear();
            java.nio.FloatBuffer f = staging.asFloatBuffer();
            for (Batch b : QUEUE) f.put(b.at, 0, b.count * 13);
            staging.limit(total * BYTES);
            CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
            instances = enc.transientMemory().uploadGpu(staging, BYTES, GpuBuffer.USAGE_VERTEX);
            transform = RenderSystem.getDynamicUniforms().writeTransform(RenderSystem.getModelViewMatrixCopy(), new Vector4f(1, 1, 1, 1), new Vector3f(), new Matrix4f());
            RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS).getBuffer(maxQuads * 6);   // 묶음 안에서 늘어나지 않게 미리
        } catch (RuntimeException e) {
            fail(e);
        }
    }

    /** 자리들을 가까운 것부터 늘어놓고 거리 단계로 나눈다: 멀수록 작은 면을 뺀다. */
    private static void split(Batch b) {
        float[] a = b.at, t = new float[13];
        for (int i = 1; i < b.count; i++) {
            float d = far(a, i);
            int j = i;
            System.arraycopy(a, i * 13, t, 0, 13);
            for (; j > 0 && far(a, j - 1) > d; j--) System.arraycopy(a, (j - 1) * 13, a, j * 13, 13);
            System.arraycopy(t, 0, a, j * 13, 13);
        }
        b.runCount = 0;
        for (int i = 0; i < b.count; ) {
            // 모양의 가장 가까운 곳까지의 거리로 센다 (자리는 기준 블록이고 모양은 몇 칸 뻗는다)
            float near = (float) Math.sqrt(far(a, i)) - REACH;
            int step = 0;
            while (step < NEAR.length && near >= NEAR[step]) step++;
            int end = i + 1;
            while (end < b.count && (step == NEAR.length || Math.sqrt(far(a, end)) - REACH < NEAR[step])) end++;
            float grow = (float) Math.sqrt(a[i * 13] * a[i * 13] + a[i * 13 + 4] * a[i * 13 + 4] + a[i * 13 + 8] * a[i * 13 + 8]);
            int quads = step == 0 ? b.layer.quads() : b.layer.atLeast(QUAD_PIXELS[detail] * NEAR[step - 1] / (pixels * Math.max(grow, 1e-3f)));
            if (quads > 0) {
                int o = b.runCount++ * 3;
                b.runs[o] = i;
                b.runs[o + 1] = end - i;
                b.runs[o + 2] = quads;
                drawnBatches++;
                drawnQuads += quads * (end - i);
            }
            i = end;
        }
    }

    private static final float REACH = 3;

    private static float far(float[] a, int i) {
        float x = a[i * 13 + 3], y = a[i * 13 + 7], z = a[i * 13 + 11];
        return x * x + y * y + z * z;
    }

    /** 바닐라 지형 바로 뒤, 다른 불투명한 것들 앞 (LevelRendererDecorMixin): 같은 자리에 겹쳐 그리는 움직이는 부분이 위에 온다. */
    public static void draw(RenderPass pass) {
        if (instances == null || QUEUE.isEmpty()) return;
        try {
            Minecraft mc = Minecraft.getInstance();
            RenderSystem.AutoStorageIndexBuffer idx = RenderSystem.getSequentialBuffer(PrimitiveTopology.QUADS);
            Boolean solid = null;
            for (Batch b : QUEUE) {
                if (solid == null || solid != b.solid) {
                    solid = b.solid;
                    pass.setPipeline(RenderSystem.getCompiledPipeline(solid ? SOLID : HOLES));
                    pass.setUniform("Sampler2", mc.gameRenderer.lightmap(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
                    pass.setUniform("DynamicTransforms", transform);
                    pass.setIndexBuffer(idx.getBuffer(maxQuads * 6), idx.type());
                    pass.setVertexBuffer(1, instances);
                }
                pass.setUniform("Sampler0", b.texture.getTextureView(), b.texture.getSampler());
                pass.setVertexBuffer(0, b.vertices.slice());
                for (int i = 0; i < b.runCount; i++) pass.drawIndexed(b.runs[i * 3 + 2] * 6, b.runs[i * 3 + 1], 0, 0, b.first + b.runs[i * 3]);
            }
        } catch (RuntimeException e) {
            fail(e);
        }
        instances = null;
    }

    private static void fail(RuntimeException e) {
        broken = true;
        instances = null;
        NewYearCountdown.LOGGER.error("[그리기] 기기를 그래픽 카드에 올려 두지 못해 하던 대로 그립니다", e);
    }
}
