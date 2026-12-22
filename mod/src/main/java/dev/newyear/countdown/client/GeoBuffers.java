package dev.newyear.countdown.client;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.system.MemoryUtil;

/**
 * 즉시 그리기 방식(렌더 타입별 버퍼에 정점을 넣는) 모델 코드를 그대로 쓰기 위한 기록용 버퍼.
 * 그리는 동안 정점을 모았다가 flush 에서 26.3 의 SubmitNodeCollector 로 렌더 타입 하나당 한 번씩 넘긴다.
 * 모으는 배열은 프레임마다 다시 쓴다 (beginFrame). 매번 새로 만들면 카지노 앞에서 1초에 몇 GB 씩 버려져 GC 로 끊긴다.
 */
public final class GeoBuffers {
    private final Map<RenderType, Recorder> recorders = new LinkedHashMap<>();
    private final List<MeshCmd> meshes = new ArrayList<>();
    private final List<TextCmd> texts = new ArrayList<>();
    /** 미리 만들 모양을 모으는 중: 배열을 다시 쓰지 않고, 법선을 정확한 값으로도 적어 둔다. */
    private final boolean baking;

    public GeoBuffers() {
        this(false);
    }

    private GeoBuffers(boolean baking) {
        this.baking = baking;
    }

    public VertexConsumer getBuffer(RenderType type) {
        Recorder r = recorders.get(type);
        if (r == null) {
            recorders.put(type, r = baking ? new Recorder(true) : take(type));
            r.closed = !baking && type == WHITE_BOXES.get();
        }
        return r;
    }

    /** 불투명 텍스처(구멍은 뚫림) 버퍼. 미리 만들 때는 텍스처도 적어 둔다 (구멍이 있으면 뒷면도 그려야 한다). */
    VertexConsumer cutout(Identifier texture) {
        VertexConsumer vc = getBuffer(RenderTypes.entityCutout(texture));
        if (baking) ((Recorder) vc).texture = texture;
        else ((Recorder) vc).closed = !holes(texture);
        return vc;
    }

    private static final Supplier<RenderType> WHITE_BOXES = Suppliers.memoize(() -> RenderTypes.entityCutout(JjanTableRenderer.WHITE));

    /**
     * 불투명한 닫힌 상자의 이 면이 카메라를 등졌는가 (기록할 필요가 없다). (ox oy oz) = 면 위의 한 점, n = 변환을 마친 법선.
     * 월드를 그리는 동안에만 카메라가 변환의 원점에 있다. 구멍이 있는 텍스처와 반투명은 안쪽 면도 보이므로 늘 그린다.
     */
    static boolean turned(VertexConsumer vc, PoseStack.Pose e, float ox, float oy, float oz, float nx, float ny, float nz) {
        if (!(vc instanceof Recorder r) || !r.closed || !MeshGpu.collecting()) return false;
        Matrix4f m = e.pose();
        float x = m.m00() * ox + m.m10() * oy + m.m20() * oz + m.m30(), y = m.m01() * ox + m.m11() * oy + m.m21() * oz + m.m31();
        float z = m.m02() * ox + m.m12() * oy + m.m22() * oz + m.m32();
        return x * nx + y * ny + z * nz > Layer.BEHIND;
    }

    /** 미리 만들어 둔 움직이지 않는 부분을 지금 변환과 밝기로 그린다. */
    public void mesh(Mesh mesh, PoseStack m, int light) {
        meshes.add(new MeshCmd(mesh, new Matrix4f(m.last().pose()), new Matrix3f(m.last().normal()), light));
    }

    /** 큰 것부터 늘어놓은 크기에서 size 이상인 것의 수. */
    public static int atLeast(float[] sizes, float size) {
        int lo = 0, hi = sizes.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (sizes[mid] >= size) lo = mid + 1;
            else hi = mid;
        }
        return lo;
    }

    /** 카지노 기기 하나(위에 뜨는 글자까지)가 기준 블록에서 뻗는 거리. 가장 긴 룰렛 테이블이 반 길이 3.5칸이다. */
    private static final double REACH = 5;

    /**
     * 화면에 들어오는 카지노 기기인지: 기준 블록 둘레 REACH 칸 상자가 시야에 걸치는지 본다.
     * shouldRenderOffScreen 인 렌더러는 바닐라가 시야 검사를 하지 않아, 등 뒤에 있어도 거리 안이면 매 프레임 불린다.
     */
    public static boolean inView(CameraRenderState camera, BlockPos pos) {
        return inView(camera, pos, REACH);
    }

    /** 세부 설정에 따라 실제보다 멀게 친 거리: 렌더러가 '몇 칸 안에서만 그린다' 를 이 거리로 정한다. */
    static double lod(double distance) {
        return distance * switch (ClientConfig.get().machineDetail) { case 0 -> 2.5; case 1 -> 1.5; default -> 1; };
    }

    /** reach = 기준 블록에서 모양·글자가 가장 멀리 뻗는 거리(칸). */
    public static boolean inView(CameraRenderState camera, BlockPos pos, double reach) {
        AABB box = new AABB(pos).inflate(reach);
        double far = ClientConfig.get().machineDistance + reach;
        return pos.distToCenterSqr(camera.pos) < far * far && camera.cullFrustum.isVisible(box) && MeshGpu.reachable(box);
    }

    /** 월드 안 글자 (현재 변환 기준). */
    public void text(PoseStack m, Component text, float x, float y, int color, boolean shadow, int background, int light) {
        text(m, line(text).order, x, y, color, shadow, background, light);
    }

    public void text(PoseStack m, FormattedCharSequence text, float x, float y, int color, boolean shadow, int background, int light) {
        if (MeshGpu.tooSmall(m.last().pose())) return;
        texts.add(new TextCmd(m.last().copy(), text, x, y, color, shadow, background, light));
    }

    public void flush(SubmitNodeCollector collector) {
        PoseStack pose = new PoseStack();
        for (MeshCmd c : meshes) {
            boolean gpu = MeshGpu.collecting();
            if (gpu && MeshGpu.outside(c.mesh, c.pose)) continue;
            for (Layer l : c.mesh.layers) if (gpu && l.batch != null) MeshGpu.add(l.batch, c.pose, c.light);
            else collector.submitCustomGeometry(pose, l.type, (p, vc) -> l.emit(vc, c.pose, c.normal, c.light));
        }
        for (Map.Entry<RenderType, Recorder> e : recorders.entrySet()) {
            Recorder r = e.getValue();
            if (r.count == 0) continue;
            collector.submitCustomGeometry(pose, e.getKey(), (p, vc) -> r.replay(vc));
        }
        for (TextCmd t : texts) {
            pose.last().set(t.pose);   // 넘기는 순간 행렬을 베껴 간다
            collector.submitText(pose, t.x, t.y, t.text, t.shadow, Font.DisplayMode.NORMAL, t.light, t.color, t.background, 0);
        }
        meshes.clear();
        recorders.clear();
        texts.clear();
    }

    private record TextCmd(PoseStack.Pose pose, FormattedCharSequence text, float x, float y, int color, boolean shadow, int background, int light) {}

    private record MeshCmd(Mesh mesh, Matrix4f pose, Matrix3f normal, int light) {}

    // ------------------------------------------------------------------ 배열 다시 쓰기

    /** 렌더 타입 하나가 이번 프레임에 쓰는 기록들. 앞에서부터 차례로 내주므로 같은 자리는 프레임마다 비슷한 크기로 쓰인다. */
    private static final class Pool {
        final List<Recorder> all = new ArrayList<>();
        int next;
        /** 지난번 정리 뒤로 한 프레임에 가장 많이 쓴 수. */
        int most;
    }

    private static final Map<RenderType, Pool> POOLS = new HashMap<>();
    /** 이만큼 프레임이 지날 때마다 그동안 안 쓴 배열과 글자 기억을 버린다. */
    private static final int TRIM_FRAMES = 600;
    private static int frames;

    private static Recorder take(RenderType type) {
        Pool p = POOLS.computeIfAbsent(type, t -> new Pool());
        if (p.next == p.all.size()) p.all.add(new Recorder(false));
        Recorder r = p.all.get(p.next++);
        r.count = 0;
        return r;
    }

    /** 새 프레임을 시작할 때 한 번 (MinecraftMixin). 지난 프레임에 넘긴 기록은 모두 그려졌으므로 다시 쓴다. */
    public static void beginFrame() {
        boolean trim = ++frames % TRIM_FRAMES == 0;
        for (Pool p : POOLS.values()) {
            p.most = Math.max(p.most, p.next);
            p.next = 0;
            if (trim) {
                p.all.subList(p.most, p.all.size()).clear();
                p.most = 0;
            }
        }
        if (trim) POOLS.values().removeIf(p -> p.all.isEmpty());
        if (System.nanoTime() - linesSince > LINES_NANOS) forgetLines();
    }

    // ------------------------------------------------------------------ 글자 기억

    /** 글자 한 줄의 그리는 순서(번역·양방향 정렬을 끝낸 것)와 너비. */
    private static final class Line {
        final FormattedCharSequence order;
        int width = -1;

        Line(FormattedCharSequence order) {
            this.order = order;
        }
    }

    /** 같은 문구를 매 프레임 다시 번역하고 정렬하지 않는다. 언어·글꼴이 바뀌면 비우고, 그래도 놓친 것이 없게 5초마다 비운다. */
    private static final Map<Component, Line> LINES = new HashMap<>();
    private static final long LINES_NANOS = 5_000_000_000L;
    private static Language linesLanguage;
    private static long linesSince;

    private static void forgetLines() {
        if (linesLanguage != Language.getInstance()) {
            HOLES.clear();   // 리소스를 다시 읽으면 언어도 새로 만들어진다
            holesAge++;
        }
        LINES.clear();
        linesLanguage = Language.getInstance();
        linesSince = System.nanoTime();
    }

    private static Line line(Component text) {
        if (linesLanguage != Language.getInstance() || LINES.size() > 4096) forgetLines();
        Line l = LINES.get(text);
        if (l == null) LINES.put(text, l = new Line(text.getVisualOrderText()));
        return l;
    }

    /** 글자 너비 (font.width 와 같은 값). */
    public static int width(Font font, Component text) {
        Line l = line(text);
        if (l.width < 0) l.width = font.width(text);
        return l.width;
    }

    // ------------------------------------------------------------------ 미리 만든 모양

    private static final Map<Identifier, Boolean> HOLES = new HashMap<>();
    /** HOLES 를 비울 때마다 늘어난다 (층마다 한 번 알아 둔 값을 다시 확인하게). */
    private static int holesAge = 1;

    /** 텍스처에 비치는 점이 있는가 (나뭇잎처럼). 있으면 앞면 구멍으로 안쪽 뒷면이 보인다. 읽지 못하면 있다고 친다. */
    private static boolean holes(@Nullable Identifier texture) {
        if (texture == null || Minecraft.getInstance() == null) return true;
        return HOLES.computeIfAbsent(texture, t -> {
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(t); NativeImage image = NativeImage.read(in)) {
                for (int y = 0; y < image.getHeight(); y++) {
                    for (int x = 0; x < image.getWidth(); x++) if (image.getPixel(x, y) >>> 24 != 0xFF) return true;
                }
                return false;
            } catch (IOException e) {
                return true;
            }
        });
    }

    /**
     * 움직이지 않는 부분을 한 번만 만들어 둔 모양 (모델 좌표). 상자 수백 개짜리 가구를 매 프레임 다시 만들지 않으려고 쓴다.
     * 닫힌 상자(Painter.box)로만 된 모양이어야 한다: 불투명하고 구멍 없는 면은 카메라를 등지면 건너뛴다.
     * 밝기는 그릴 때 정하고, 스스로 빛나는 면(lightOverride)만 만들 때 밝기를 담는다.
     */
    public static final class Mesh {
        private final List<Layer> layers = new ArrayList<>();
        /** 모양을 감싸는 공 (모델 좌표). 비었으면 반지름이 음수다. */
        final Vector3f center = new Vector3f();
        float radius = -1;

        static Mesh bake(Consumer<BellModel.Painter> draw) {
            GeoBuffers b = new GeoBuffers(true);
            BellModel.Painter p = new BellModel.Painter(b, new PoseStack(), Layer.LIT, 0);
            draw.accept(p);
            Mesh mesh = new Mesh();
            for (Map.Entry<RenderType, Recorder> e : b.recorders.entrySet()) {
                if (e.getValue().count > 0) mesh.layers.add(new Layer(e.getKey(), e.getValue()));
            }
            Vector3f lo = new Vector3f(Float.MAX_VALUE), hi = new Vector3f(-Float.MAX_VALUE), v = new Vector3f();
            for (Layer l : mesh.layers) for (int o = 0; o < l.corners.length; o += 5) {
                v.set(l.corners[o], l.corners[o + 1], l.corners[o + 2]);
                lo.min(v);
                hi.max(v);
            }
            if (!mesh.layers.isEmpty()) {
                lo.add(hi, mesh.center).mul(0.5f);
                mesh.radius = hi.distance(mesh.center);
            }
            return mesh;
        }
    }

    /**
     * 모양은 그대로이고 통째로 옮기거나 돌리기만 하는 부품. 지금 변환 자리에 그린다: 평소에는 한 번 만든 모양을 쓰고, 홀로그램은 바로 그린다.
     */
    static final class Part {
        private final Consumer<BellModel.Painter> shape;
        private @Nullable Mesh mesh;

        Part(Consumer<BellModel.Painter> shape) {
            this.shape = shape;
        }

        void draw(BellModel.Painter p) {
            if (p.ghost != 0) {
                shape.accept(p);
                return;
            }
            if (mesh == null) mesh = Mesh.bake(shape);
            p.providers.mesh(mesh, p.m, p.light);
        }

        void draw(GeoBuffers buffers, PoseStack m, int light) {
            if (mesh == null) mesh = Mesh.bake(shape);
            buffers.mesh(mesh, m, light);
        }
    }

    /** 렌더 타입 하나의 사각형들. 불투명하면 같은 쪽을 보는 면끼리 묶고, 묶음 안에서는 면의 자리(법선 방향 거리) 순으로 둔다. */
    static final class Layer {
        /** 만들 때 쓰는 가짜 밝기: 그릴 때 블록의 밝기로 바꾼다. */
        static final int LIT = 0x7FFF7FFF;
        /** 카메라가 면 뒤로 이만큼(칸) 넘게 있어야 건너뛴다: 걸을 때 화면이 흔들리는 만큼의 여유. */
        private static final float BEHIND = 0.15f;

        /** 한쪽을 보는 면들. n = 조명에 쓰는 법선, g = 면이 실제로 보는 쪽 (발광면은 둘이 다를 수 있다). */
        private record Side(float nx, float ny, float nz, float gx, float gy, float gz, float[] at, int first) {}

        final RenderType type;
        final @Nullable Identifier texture;
        /** 그래픽 카드에 올려 두고 그릴 수 있는 것 (불투명한 텍스처 면). 아니면 null. */
        final MeshGpu.@Nullable Batch batch;
        private boolean solidTexture;
        private int checked;
        private final Side[] sides;
        private final boolean opaque;
        private final int[] color, light;
        /** 사각형마다 꼭짓점 넷의 x y z u v. */
        private final float[] corners;

        Layer(RenderType type, Recorder r) {
            this.type = type;
            texture = r.texture;
            int n = r.count / 4;
            boolean solid = true;
            for (int i = 0; i < r.count; i++) solid &= r.data[i * Recorder.INTS + 3] >>> 24 == 0xFF;
            opaque = solid;
            batch = opaque && texture != null ? new MeshGpu.Batch(this) : null;

            record Key(float nx, float ny, float nz, float gx, float gy, float gz, int run) {}
            Map<Key, List<Integer>> groups = new LinkedHashMap<>();
            float[] at = new float[n];
            int run = 0;
            for (int q = 0; q < n; q++) {
                int o = q * 4 * Recorder.INTS;
                float nx = r.normals[q * 12], ny = r.normals[q * 12 + 1], nz = r.normals[q * 12 + 2];
                Vector3f p = r.corner(o), g = r.corner(o + Recorder.INTS).sub(p).cross(r.corner(o + 2 * Recorder.INTS).sub(p)).normalize();
                // 계산 오차로 묶음이 갈라지지 않게 조금 둥글린다 (+0 은 -0 을 없앤다)
                float gx = Math.round(g.x * 4096) / 4096f + 0f, gy = Math.round(g.y * 4096) / 4096f + 0f, gz = Math.round(g.z * 4096) / 4096f + 0f;
                at[q] = gx * p.x + gy * p.y + gz * p.z;
                // 반투명이 섞였으면 하나씩 따로 두어 그리는 순서를 지킨다
                groups.computeIfAbsent(new Key(nx + 0f, ny + 0f, nz + 0f, gx, gy, gz, opaque ? 0 : run++), k -> new ArrayList<>()).add(q);
            }
            color = new int[n];
            light = new int[n];
            corners = new float[n * 20];
            sides = new Side[groups.size()];
            int w = 0, s = 0;
            for (Map.Entry<Key, List<Integer>> e : groups.entrySet()) {
                List<Integer> quads = e.getValue();
                // 바깥쪽 면을 나중에: 같은 평면에 겹친 면은 원래 순서를 지킨다 (안정 정렬)
                if (opaque) quads.sort((a, b) -> Float.compare(at[a], at[b]));
                float[] d = new float[quads.size()];
                Key k = e.getKey();
                sides[s++] = new Side(k.nx, k.ny, k.nz, k.gx, k.gy, k.gz, d, w);
                for (int j = 0; j < d.length; j++, w++) {
                    int q = quads.get(j), o = q * 4 * Recorder.INTS;
                    d[j] = at[q];
                    color[w] = r.data[o + 3];
                    light[w] = r.data[o + 7];
                    for (int c = 0; c < 4; c++, o += Recorder.INTS) {
                        for (int f = 0; f < 3; f++) corners[w * 20 + c * 5 + f] = Float.intBitsToFloat(r.data[o + f]);
                        corners[w * 20 + c * 5 + 3] = Float.intBitsToFloat(r.data[o + 4]);
                        corners[w * 20 + c * 5 + 4] = Float.intBitsToFloat(r.data[o + 5]);
                    }
                }
            }
        }

        int quads() {
            return color.length;
        }

        /** 구멍 없이 닫힌 모양이라 등진 면을 건너뛰어도 되는지. */
        boolean solid() {
            if (checked != holesAge) {
                checked = holesAge;
                solidTexture = !holes(texture);
            }
            return opaque && solidTexture;
        }

        /** 큰 면부터 늘어놓은 크기 (vertices 의 차례). 멀리서는 앞의 몇 개만 그린다. */
        private float[] sizes;

        /** 이 크기보다 작은 면을 뺀 수. */
        int atLeast(float size) {
            return GeoBuffers.atLeast(sizes, size);
        }

        /** 엔티티 정점 형식 그대로 (모델 좌표), 큰 면부터. 다 쓰면 memFree 한다. */
        ByteBuffer vertices() {
            int n = color.length;
            float[] size = new float[n];
            int[] normal = new int[n];
            Integer[] order = new Integer[n];
            for (Side s : sides) {
                for (int k = s.at.length - 1; k >= 0; k--) {
                    int q = s.first + k;
                    order[q] = q;
                    normal[q] = snorm(s.nx) | snorm(s.ny) << 8 | snorm(s.nz) << 16;
                    float a = edge(q, 0, 1), b = edge(q, 1, 2);
                    // 가늘고 긴 면(난간·줄)은 한 점보다 가늘어도 선으로 보이므로 조금 크게 친다
                    size[q] = Math.min(Math.max(a, b), Math.min(a, b) * 6);
                    // 같은 평면에서 뒤에 그려 이 면을 덮는 것보다 먼저 그려지게 한다 (겹친 면은 나중 것이 보인다)
                    for (int j = k + 1; j < s.at.length && s.at[j] - s.at[k] < 1e-4f; j++) if (size[s.first + j] > size[q] && overlap(q, s.first + j)) size[q] = size[s.first + j];
                }
            }
            Arrays.sort(order, (x, y) -> Float.compare(size[y], size[x]));
            sizes = new float[n];
            ByteBuffer b = MemoryUtil.memAlloc(n * 4 * BulkVertices.BYTES);
            for (int i = 0; i < n; i++) {
                int q = order[i];
                sizes[i] = size[q];
                for (int c = 0, o = q * 20; c < 4; c++, o += 5) {
                    b.putFloat(corners[o]).putFloat(corners[o + 1]).putFloat(corners[o + 2]).putInt(color[q]).putFloat(corners[o + 3]).putFloat(corners[o + 4]);
                    b.putInt(OverlayTexture.NO_OVERLAY).putInt(light[q]).putInt(normal[q]);
                }
            }
            return b.flip();
        }

        private float edge(int q, int a, int b) {
            int i = q * 20 + a * 5, j = q * 20 + b * 5;
            float x = corners[i] - corners[j], y = corners[i + 1] - corners[j + 1], z = corners[i + 2] - corners[j + 2];
            return (float) Math.sqrt(x * x + y * y + z * z);
        }

        /** 두 면을 감싼 상자가 겹치는가. */
        private boolean overlap(int p, int q) {
            for (int f = 0; f < 3; f++) {
                float a0 = Float.MAX_VALUE, a1 = -a0, b0 = a0, b1 = a1;
                for (int c = 0; c < 4; c++) {
                    float a = corners[p * 20 + c * 5 + f], b = corners[q * 20 + c * 5 + f];
                    a0 = Math.min(a0, a);
                    a1 = Math.max(a1, a);
                    b0 = Math.min(b0, b);
                    b1 = Math.max(b1, b);
                }
                if (a1 < b0 - 1e-4f || b1 < a0 - 1e-4f) return false;
            }
            return true;
        }

        private static int snorm(float c) {
            return Math.round(Mth.clamp(c, -1f, 1f) * 127f) & 0xFF;
        }

        void emit(VertexConsumer vc, Matrix4f p, Matrix3f n, int lit) {
            // 카메라(변환의 원점)가 모델 좌표로 어디인지: 면마다 변환하지 않고 거리 하나로 등졌는지 안다
            Vector3f cam = new Matrix4f(p).invertAffine().getTranslation(new Vector3f());
            boolean skipBacks = solid();
            int[] show = new int[sides.length];
            int total = 0;
            for (int i = 0; i < sides.length; i++) {
                Side s = sides[i];
                show[i] = skipBacks ? upTo(s.at, s.gx * cam.x + s.gy * cam.y + s.gz * cam.z + BEHIND) : s.at.length;
                total += show[i];
            }
            if (total == 0) return;
            long to = vc instanceof BulkVertices bulk ? bulk.newyearcountdown$reserve(total * 4) : 0L;
            float m00 = p.m00(), m01 = p.m01(), m02 = p.m02(), m10 = p.m10(), m11 = p.m11(), m12 = p.m12();
            float m20 = p.m20(), m21 = p.m21(), m22 = p.m22(), m30 = p.m30(), m31 = p.m31(), m32 = p.m32();
            Vector3f t = new Vector3f();
            float[] v = corners;
            for (int i = 0; i < sides.length; i++) {
                Side s = sides[i];
                n.transform(s.nx, s.ny, s.nz, t).normalize();
                int packed = pack(t.x, t.y, t.z);
                for (int q = s.first, end = s.first + show[i]; q < end; q++) {
                    int abgr = color[q], lc = light[q] == LIT ? lit : light[q];
                    for (int c = 0, o = q * 20; c < 4; c++, o += 5) {
                        float x = v[o], y = v[o + 1], z = v[o + 2];
                        float px = m00 * x + m10 * y + m20 * z + m30, py = m01 * x + m11 * y + m21 * z + m31, pz = m02 * x + m12 * y + m22 * z + m32;
                        if (to == 0L) {
                            vc.addVertex(px, py, pz, ARGB.fromABGR(abgr), v[o + 3], v[o + 4], OverlayTexture.NO_OVERLAY, lc, t.x, t.y, t.z);
                            continue;
                        }
                        MemoryUtil.memPutFloat(to, px);
                        MemoryUtil.memPutFloat(to + 4, py);
                        MemoryUtil.memPutFloat(to + 8, pz);
                        MemoryUtil.memPutInt(to + 12, abgr);
                        MemoryUtil.memPutFloat(to + 16, v[o + 3]);
                        MemoryUtil.memPutFloat(to + 20, v[o + 4]);
                        MemoryUtil.memPutInt(to + 24, OverlayTexture.NO_OVERLAY);
                        MemoryUtil.memPutInt(to + 28, lc);
                        MemoryUtil.memPutInt(to + 32, packed);
                        to += BulkVertices.BYTES;
                    }
                }
            }
        }

        /** 오름차순 at 에서 limit 이하인 것의 수. */
        private static int upTo(float[] at, float limit) {
            int lo = 0, hi = at.length;
            while (lo < hi) {
                int mid = (lo + hi) >>> 1;
                if (at[mid] <= limit) lo = mid + 1;
                else hi = mid;
            }
            return lo;
        }
    }

    /** 법선을 바닐라(BufferBuilder)와 같은 방식으로 세 바이트에 담는다. */
    private static int pack(float x, float y, float z) {
        return unit(x) | unit(y) << 8 | unit(z) << 16;
    }

    private static int unit(float c) {
        return (int) (Mth.clamp(c, -1f, 1f) * 127f) & 0xFF;
    }

    /** pack 을 되돌린 값: 다시 담으면 같은 바이트가 된다. */
    private static float unpack(int packed, int shift) {
        byte b = (byte) (packed >> shift);
        return (b + Math.signum(b) * 0.25f) / 127f;
    }

    // ------------------------------------------------------------------ 기록

    /** 정점마다 정수 아홉: 엔티티 정점 형식 그대로 x y z 색(ABGR) u v 오버레이 밝기 법선. 그래서 버퍼에 통째로 베껴 넣을 수 있다. */
    private static final class Recorder implements VertexConsumer {
        private static final int INTS = BulkVertices.BYTES / 4;
        private static final int FULL_BRIGHT = 0xF000F0;
        int[] data = new int[INTS * 64];
        /** 미리 만들 모양에만 쓰는 정확한 법선 (정점마다 셋). 매 프레임 기록에는 없다. */
        float @Nullable [] normals;
        @Nullable Identifier texture;
        int count;
        /** 이 버퍼에 들어오는 상자들은 불투명하고 구멍이 없다: 등진 면을 빼도 된다. */
        boolean closed;
        int base = -INTS;
        private final Vector3f tmp = new Vector3f();

        Recorder(boolean exactNormals) {
            if (exactNormals) normals = new float[3 * 64];
        }

        Vector3f corner(int o) {
            return new Vector3f(Float.intBitsToFloat(data[o]), Float.intBitsToFloat(data[o + 1]), Float.intBitsToFloat(data[o + 2]));
        }

        private int begin(float x, float y, float z) {
            int o = count * INTS;
            if (o + INTS > data.length) data = Arrays.copyOf(data, data.length * 2);
            base = o;
            count++;
            data[o] = Float.floatToRawIntBits(x);
            data[o + 1] = Float.floatToRawIntBits(y);
            data[o + 2] = Float.floatToRawIntBits(z);
            return o;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            int o = begin(x, y, z);
            data[o + 3] = 0xFFFFFFFF;
            data[o + 4] = data[o + 5] = 0;
            data[o + 6] = OverlayTexture.NO_OVERLAY;
            data[o + 7] = FULL_BRIGHT;
            data[o + 8] = 127 << 8;
            return this;
        }

        @Override
        public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            int o = begin(x, y, z);
            data[o + 3] = ARGB.toABGR(color);
            data[o + 4] = Float.floatToRawIntBits(u);
            data[o + 5] = Float.floatToRawIntBits(v);
            data[o + 6] = overlay;
            data[o + 7] = light;
            setNormal(nx, ny, nz);
        }

        @Override
        public VertexConsumer addVertex(Matrix4fc pose, float x, float y, float z) {
            pose.transformPosition(x, y, z, tmp);
            return addVertex(tmp.x, tmp.y, tmp.z);
        }

        @Override
        public VertexConsumer setColor(int r, int g, int b, int a) {
            data[base + 3] = (a & 255) << 24 | (b & 255) << 16 | (g & 255) << 8 | (r & 255);
            return this;
        }

        @Override
        public VertexConsumer setColor(int color) {
            data[base + 3] = ARGB.toABGR(color);
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            data[base + 4] = Float.floatToRawIntBits(u);
            data[base + 5] = Float.floatToRawIntBits(v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return setOverlay(u & 0xFFFF | v << 16);
        }

        @Override
        public VertexConsumer setOverlay(int packed) {
            data[base + 6] = packed;
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return setLight(u & 0xFFFF | v << 16);
        }

        @Override
        public VertexConsumer setLight(int packed) {
            data[base + 7] = packed;
            return this;
        }

        @Override
        public VertexConsumer setUv3(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(PoseStack.Pose pose, float x, float y, float z) {
            pose.transformNormal(x, y, z, tmp);
            return setNormal(tmp.x, tmp.y, tmp.z);
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            data[base + 8] = pack(x, y, z);
            if (normals != null) {
                int o = base / INTS * 3;
                if (o + 3 > normals.length) normals = Arrays.copyOf(normals, normals.length * 2);
                normals[o] = x;
                normals[o + 1] = y;
                normals[o + 2] = z;
            }
            return this;
        }

        @Override
        public VertexConsumer setLineWidth(float width) {
            return this;
        }

        void replay(VertexConsumer vc) {
            long to = vc instanceof BulkVertices bulk ? bulk.newyearcountdown$reserve(count) : 0L;
            if (to != 0L) {
                MemoryUtil.memIntBuffer(to, count * INTS).put(data, 0, count * INTS);
                return;
            }
            for (int i = 0; i < count; i++) {
                int o = i * INTS, n = data[o + 8];
                vc.addVertex(Float.intBitsToFloat(data[o]), Float.intBitsToFloat(data[o + 1]), Float.intBitsToFloat(data[o + 2]), ARGB.fromABGR(data[o + 3]),
                        Float.intBitsToFloat(data[o + 4]), Float.intBitsToFloat(data[o + 5]), data[o + 6], data[o + 7], unpack(n, 0), unpack(n, 8), unpack(n, 16));
            }
        }
    }
}
