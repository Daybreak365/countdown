package dev.newyear.countdown.client.replay;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import dev.newyear.countdown.NewYearCountdown;
import dev.newyear.countdown.client.fireworks.FireworksClient;
import dev.newyear.countdown.client.fireworks.FireworksLight;
import dev.newyear.countdown.client.fireworks.FwClock;
import dev.newyear.countdown.client.fireworks.Sparklers;
import dev.newyear.countdown.mixin.GameRendererAccessor;
import dev.newyear.countdown.mixin.ViewAreaAccessor;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.io.DataOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.state.GameRenderState;
import net.minecraft.client.renderer.state.LightmapRenderState;
import net.minecraft.client.renderer.state.OptionsRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 영상 만들기. 뒤에서 만든다: 게임은 평소대로 그리고, 한 프레임을 다 그린 뒤 같은 프레임 안에서
 * 영상 장면 한 장을 화면 밖 버퍼에 한 번 더 그려 읽어 간다. 그동안 계속 플레이할 수 있다.
 * 장면 시계는 한 장마다 정해진 만큼(1/fps 초)만 넘기므로, 컴퓨터가 느리거나 광선 추적이어도 끊김 없는 영상이 된다.
 *
 * <p>한 장 그리기({@link #pass}): 장면 시계·꼭두각시·카메라를 맞추고, 주 버퍼를 영상 버퍼로 바꾼 채 장면을 뽑아 그린 뒤
 * 되돌린다. 게임 화면이 기대는 것(청크 격자의 중심·가림 계산·반투명 정렬)은 건드리지 않고, 카메라·라이트맵·보이는 청크
 * 목록은 곧바로 되돌린다. 읽은 화면은 따로 도는 스레드에서 섞고(겹쳐 바꾸기)·어둡게 하고·띠를 입혀 파일로 보낸다.</p>
 *
 * <p>게임 중에는 프레임마다 한 장(느리면 두세 프레임에 한 장)만 그려 게임이 버벅이지 않게 하고, 진행 화면을 띄워 두었거나
 * 창을 내렸으면 한 프레임에 여러 장을 그려 빨리 만든다. 장면이 바뀐 직후 몇 장은 버린다(청크·블록 격자가 자리 잡도록).
 * 처음 1.5초 앞부터 미리 돌려 스파클러 꼬리가 이어지게 한다.</p>
 */
public final class ReplayExport {
    private ReplayExport() {}

    enum State { PREPARING, RENDERING, FINISHING, DONE, FAILED, CANCELLED }

    private static final double PREROLL = 1.5;
    /** 읽어 오는 중인 장, 파일로 보내기를 기다리는 장의 한도 (넘으면 이번 프레임은 쉰다: 게임을 멈춰 세우지 않는다). */
    private static final int MAX_INFLIGHT = 6, MAX_QUEUED = 6;

    static final class Job {
        final ReplayScene scene;
        final Director.Plan plan;
        final ClientLevel level;
        final double t0, t1;
        final int fps, total, preroll;
        final boolean letterbox;
        final File out;
        final int width, height;
        final boolean mp4;
        final String ffmpeg;
        volatile State state = State.PREPARING;
        volatile String error;
        volatile VideoSink sink;
        Path wav;
        int k, part, warm = 40, lastShot = -1, skip;
        int inflight;
        final AtomicInteger delivered = new AtomicInteger(), queued = new AtomicInteger();
        /** 겹쳐 바꾸기의 앞 장면 (처리 스레드만 쓴다). */
        final Map<Integer, byte[]> partA = new HashMap<>();
        final double[] cam = new double[6];
        long startNs;
        volatile long endNs;
        /** 영상 속 장소에서 멀어져(그곳 청크가 없어) 잠깐 멈춘 상태. */
        volatile boolean far;
        TextureTarget target;
        final ArrayDeque<GpuBuffer> readBufs = new ArrayDeque<>();
        final ExecutorService proc = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "newyearcountdown-replay-frames");
            t.setDaemon(true);
            return t;
        });

        Job(ReplayScene scene, Director.Plan plan, ClientLevel level, double t0, double t1, int fps, boolean letterbox, File out,
            int w, int h, String ffmpeg) {
            this.scene = scene;
            this.plan = plan;
            this.level = level;
            this.t0 = t0;
            this.t1 = t1;
            this.fps = fps;
            this.total = (int) Math.round((t1 - t0) * fps);
            this.preroll = (int) Math.round(PREROLL * fps);
            this.k = -preroll;
            this.letterbox = letterbox;
            this.out = out;
            this.width = w;
            this.height = h;
            this.ffmpeg = ffmpeg;
            this.mp4 = ffmpeg != null;
        }

        double time() {
            return t0 + k / (double) fps;
        }

        boolean running() {
            return state == State.PREPARING || state == State.RENDERING || state == State.FINISHING;
        }
    }

    private static Job job;
    /** 마지막으로 끝난 일 (화면에 결과를 보여 주려고). */
    private static Job last;

    /** 영상 장면을 그리는 중 (그동안만 카메라·엔티티·불꽃 시계·라이트맵이 영상 쪽이다). */
    private static boolean inPass;
    private static Job passJob;
    private static final LightmapRenderState PASS_LIGHT = new LightmapRenderState();
    private static final ObjectArrayList<SectionRenderDispatcher.RenderSection> SAVED = new ObjectArrayList<>(), SAVED_NEAR = new ObjectArrayList<>();
    private static final ObjectArrayList<SectionRenderDispatcher.RenderSection> PICK = new ObjectArrayList<>();

    public static void init() {
        LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> {
            Job j = passJob;
            if (inPass && j != null) j.scene.submit(ctx.levelState().cameraRenderState, ctx.poseStack(), ctx.submitNodeCollector());
        });
    }

    /** 영상을 만들고 있는지 (준비·그리기). */
    public static boolean active() {
        Job j = job;
        return j != null && (j.state == State.PREPARING || j.state == State.RENDERING);
    }

    static Job current() {
        return job != null ? job : last;
    }

    // ------------------------------------------------------------------ 시작

    /** 기록에서 구간을 골라 영상을 만들기 시작한다. 시작하지 못하면 그 까닭을 돌려준다. */
    static String start(int seconds, int fps, boolean letterbox, boolean highlight, boolean focusMe) {
        Minecraft mc = Minecraft.getInstance();
        if (job != null) return "이미 만드는 중이에요";
        if (mc.level == null || mc.player == null) return "월드에 들어가 있어야 해요";
        if (ReplayRecorder.recordedSeconds() < 3) return "아직 기록이 없어요 (기록이 켜져 있는지 확인해 주세요)";
        ReplayRecorder.Recording rec = ReplayRecorder.snapshot();
        Job j = null;
        try {
            List<FireworksClient.ShowRec> shows = FireworksClient.history();
            double rs = rec.startSec(), re = rec.endSec();
            double len = Math.min(seconds, re - rs);
            double t1 = re, t0 = re - len;
            if (highlight && re - rs > len + 1) {
                // 가장 볼만한 구간: 불꽃(크기만큼)이 가장 많이 들어가는 곳, 비기면 나중 쪽
                ReplayScene all = new ReplayScene(rec, shows, rs, re, mc.level);
                double best = -1;
                for (double a = rs; a + len <= re + 1e-6; a += 0.5) {
                    double sc = 0;
                    for (ReplayScene.ShellAt s : all.shells) {
                        double b = s.burst();
                        if (b >= a + 1 && b <= a + len - 1 && b <= s.cut()) sc += 0.5 + s.shell().burstRadius() / 25.0;
                    }
                    if (sc >= best) {
                        best = sc;
                        t0 = a;
                        t1 = a + len;
                    }
                }
            }
            String ff = VideoSink.findFfmpeg(mc.gameDirectory);
            if (ff == null) fps = Math.min(fps, 30);
            // 창 크기와 상관없이 16:9 (창이 크면 1080p, 아니면 720p). ffmpeg 이 없으면 AVI 라 720p
            int h = ff != null && mc.getWindow().getHeight() >= 1000 ? 1080 : 720, w = h * 16 / 9;
            ReplayScene scene = new ReplayScene(rec, shows, t0, t1, mc.level);
            // 영상 속 장소가 지금 불러온 청크 안에 있어야 그릴 수 있다
            double[] me = new double[4];
            scene.me((t0 + t1) / 2, me);
            double away = Math.hypot(me[0] - mc.player.getX(), me[2] - mc.player.getZ());
            int reach = (mc.options.getEffectiveRenderDistance() - 2) * 16;
            if (away > reach - 16) return "영상 속 장소에서 너무 멀어요. 불꽃놀이를 본 곳 가까이에서 만들어 주세요";
            int maxDist = (int) Math.max(32, reach - 8 - away);
            Director.Plan plan = Director.plan(scene, mc.level, t0, t1, System.nanoTime(), w / (double) h, letterbox, maxDist, focusMe);
            File dir = new File(mc.gameDirectory, "replays");
            Files.createDirectories(dir.toPath());
            String name = "새해영상_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss")) + (ff != null ? ".mp4" : ".avi");
            j = new Job(scene, plan, mc.level, t0, t1, fps, letterbox, new File(dir, name), w, h, ff);
            j.target = new TextureTarget("newyearcountdown replay", w, h, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
            job = j;
            last = null;
            j.startNs = System.nanoTime();
            FireworksClient.beginReplay(scene.shows);
            prepare(j, mc);
            NewYearCountdown.LOGGER.info("[영상] {}초 {}fps {}x{} 장면 {}개 → {}", Math.round(t1 - t0), fps, w, h, plan.shots.size(), j.out);
            return null;
        } catch (IOException | RuntimeException e) {
            NewYearCountdown.LOGGER.warn("[영상] 시작하지 못했습니다", e);
            job = null;
            if (j != null) release(j);
            else FireworksClient.endReplay();
            return "시작하지 못했어요: " + e.getMessage();
        }
    }

    /** 소리를 섞고 파일 쓰는 곳을 연다 (따로 도는 스레드). */
    private static void prepare(Job j, Minecraft mc) {
        Thread t = new Thread(() -> {
            try {
                float[] mix = AudioMix.mix(j.scene, j.t0, j.t1);
                if (j.mp4) {
                    j.wav = Files.createTempFile("newyearcountdown-replay", ".wav");
                    writeWav(j.wav, mix);
                    j.sink = new VideoSink.Ffmpeg(j.ffmpeg, j.width, j.height, j.fps, j.out, j.wav);
                } else {
                    j.sink = new VideoSink.Avi(j.width, j.height, j.fps, j.out, mix);
                }
                if (j.state == State.PREPARING) j.state = State.RENDERING;
                else j.sink.abort();   // 준비하는 사이에 그만뒀다
            } catch (Throwable e) {
                NewYearCountdown.LOGGER.warn("[영상] 준비 실패", e);
                mc.execute(() -> fail(j, "준비하지 못했어요: " + e.getMessage()));
            }
        }, "newyearcountdown-replay-prepare");
        t.setDaemon(true);
        t.start();
    }

    private static void writeWav(Path p, float[] mix) throws IOException {
        int n = mix.length;
        ByteBuffer bb = ByteBuffer.allocate(44 + n * 2).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("RIFF".getBytes()).putInt(36 + n * 2).put("WAVE".getBytes());
        bb.put("fmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 2).putInt(AudioMix.SR).putInt(AudioMix.SR * 4).putShort((short) 4).putShort((short) 16);
        bb.put("data".getBytes()).putInt(n * 2);
        for (float f : mix) bb.putShort((short) Math.max(-32767, Math.min(32767, Math.round(f * 32767))));
        try (DataOutputStream o = new DataOutputStream(Files.newOutputStream(p))) {
            o.write(bb.array());
        }
    }

    // ------------------------------------------------------------------ 프레임마다

    /** 게임 화면을 다 그린 뒤(창에 내보내기 전): 이번 프레임에 그릴 만큼 영상 장면을 그린다. */
    public static void afterRender() {
        Job j = job;
        if (j == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != j.level) {
            fail(j, "월드나 차원이 바뀌어 멈췄어요");
            return;
        }
        if (j.state != State.RENDERING) return;
        boolean fast = unthrottled();
        if (!fast) {
            // 게임 중: 게임이 버벅이지 않게 (느리면 두세 프레임에 한 장)
            int fpsNow = mc.getFps();
            int every = fpsNow >= 50 ? 1 : fpsNow >= 30 ? 2 : 3;
            if (++j.skip < every) return;
            j.skip = 0;
        }
        long t0 = System.nanoTime();
        int max = fast ? 4 : 1;
        for (int i = 0; i < max && j.state == State.RENDERING && job == j; i++) {
            if (j.inflight >= MAX_INFLIGHT || j.queued.get() >= MAX_QUEUED) break;
            // 그때까지 쌓인 GPU 명령(게임 화면, 앞 장)을 먼저 보낸다. GL 쪽은 명령을 모았다가 보낼 때 실행하므로,
            // 안 보내면 영상 장면이 같은 프레임의 임시 버퍼를 다시 써서 게임 화면이 깨진다 (HUD·하늘·청크가 빠짐)
            RenderSystem.getDevice().createCommandEncoder().submit();
            boolean drawn = pass(j, mc);
            RenderSystem.getDevice().createCommandEncoder().submit();
            if (!drawn) break;
            if (System.nanoTime() - t0 > 40_000_000L) break;
        }
    }

    /** 영상 장면 한 장. 그리지 못했으면(장소에서 멀어서) false. */
    private static boolean pass(Job j, Minecraft mc) {
        double t = j.time();
        double[] wb = new double[1];
        int[] ab = j.plan.at(Math.max(j.t0, t), wb);
        Shot s = j.plan.shots.get(j.part == 1 && ab[1] >= 0 ? ab[1] : ab[0]);
        s.pose(t, j.scene, j.cam);
        LevelRenderer lr = mc.levelRenderer;
        if (tooFar(j, lr)) {
            j.far = true;
            return false;
        }
        j.far = false;

        GameRenderer gr = mc.gameRenderer;
        GameRendererAccessor acc = (GameRendererAccessor) gr;
        DeltaTracker dt = mc.getDeltaTracker();
        RenderTarget live = gr.mainRenderTarget();
        SAVED.clear();
        SAVED.addAll(lr.visibleSections());
        SAVED_NEAR.clear();
        SAVED_NEAR.addAll(lr.nearbyVisibleSections());
        FwClock.setReplay(t);
        passJob = j;
        inPass = true;
        try {
            j.scene.pose(t);
            j.scene.clearView(s);
            Sparklers.setReplayHolders(j.scene.holders());
            acc.newyearcountdown$setMainRenderTarget(j.target);
            FireworksLight.markDirty();
            gr.mainCamera().update(dt);   // 감독이 고른 카메라 (CameraMixin), 영상 크기의 시야
            float partial = dt.getGameTimeDeltaPartialTick(false);
            acc.newyearcountdown$lightmapExtractor().extract(PASS_LIGHT, 1.0F);
            acc.newyearcountdown$extractCamera(dt, partial);
            mc.levelExtractor.extract(dt, gr.mainCamera(), partial);
            GameRenderState gs = gr.gameRenderState();
            LevelRenderState ls = gs.levelRenderState;
            ls.shouldShowEntityOutlines = false;
            ls.playerRenderState.portalEffectIntensity = 0f;
            ls.playerRenderState.nauseaEffectIntensity = 0f;
            acc.newyearcountdown$lightmap().render(PASS_LIGHT);
            OptionsRenderState o = gs.optionsRenderState;
            acc.newyearcountdown$globalSettings().update(j.width, j.height, o.glintStrength, ls.gameTime, ls.worldPartialTicks,
                    o.menuBackgroundBlurriness, ls.cameraRenderState.pos, o.textureFiltering == TextureFilteringMethod.RGSS);
            gr.renderLevel();
            // 한 프레임에 두 번 그렸으니 프레임마다 돌려 쓰는 버퍼도 한 칸 더 넘긴다 (다음 게임 화면이 덮어쓰지 않게)
            acc.newyearcountdown$fogRenderer().endFrame();
            acc.newyearcountdown$renderBuffers().endFrame();
        } finally {
            acc.newyearcountdown$setMainRenderTarget(live);
            inPass = false;
            passJob = null;
            FwClock.endReplay();
            lr.clearVisibleSections();
            lr.visibleSections().addAll(SAVED);
            lr.nearbyVisibleSections().addAll(SAVED_NEAR);
            gr.mainCamera().update(dt);   // 내 카메라로 되돌린다 (소리를 듣는 자리 등)
            FireworksLight.markDirty();
        }
        if (j.warm > 0) {
            j.warm--;
            return true;
        }
        if (j.k < 0) {
            advance(j);
            return true;
        }
        capture(j, ab[1] >= 0, (float) wb[0]);
        advance(j);
        return true;
    }

    /** 영상 카메라가 불러온 청크 격자 밖이면 그 장소를 그릴 수 없다. */
    private static boolean tooFar(Job j, LevelRenderer lr) {
        ViewArea va = lr.viewArea();
        if (va == null) return true;
        var sections = ((ViewAreaAccessor) va).newyearcountdown$sections();
        SectionPos c = sections.centerSectionPos();
        double dx = SectionPos.blockToSectionCoord(j.cam[0]) - c.x(), dz = SectionPos.blockToSectionCoord(j.cam[2]) - c.z();
        return Math.sqrt(dx * dx + dz * dz) > sections.radius() - 3;
    }

    /**
     * 영상 장면의 보이는 청크 (LevelExtractorMixin 이 부른다). 게임의 가림 계산은 내 눈 기준이라 쓰지 않고,
     * 불러온 청크 가운데 영상 카메라 시야에 드는 것을 가까운 것부터 고른다.
     */
    public static void pickSections(Frustum frustum) {
        Minecraft mc = Minecraft.getInstance();
        LevelRenderer lr = mc.levelRenderer;
        lr.clearVisibleSections();
        ViewArea va = lr.viewArea();
        if (va == null) return;
        Frustum f = new Frustum(frustum).offsetToFullyIncludeCameraCube(8);
        Vec3 c = mc.gameRenderer.mainCamera().position();
        PICK.clear();
        for (SectionRenderDispatcher.RenderSection s : ((ViewAreaAccessor) va).newyearcountdown$sections()) {
            if (s != null && f.isVisible(s.getBoundingBox())) PICK.add(s);
        }
        PICK.sort(Comparator.comparingDouble(s -> dist2(s, c)));
        lr.visibleSections().addAll(PICK);
        for (SectionRenderDispatcher.RenderSection s : PICK) {
            if (dist2(s, c) > 48 * 48) break;
            lr.nearbyVisibleSections().add(s);
        }
    }

    private static double dist2(SectionRenderDispatcher.RenderSection s, Vec3 c) {
        AABB b = s.getBoundingBox();
        double x = (b.minX + b.maxX) / 2 - c.x, y = (b.minY + b.maxY) / 2 - c.y, z = (b.minZ + b.maxZ) / 2 - c.z;
        return x * x + y * y + z * z;
    }

    private static void advance(Job j) {
        double[] w = new double[1];
        int[] ab = j.plan.at(Math.max(j.t0, j.time()), w);
        if (j.k >= 0 && j.part == 0 && ab[1] >= 0) {
            j.part = 1;
            return;
        }
        j.part = 0;
        j.k++;
        if (j.k >= j.total) {
            j.k = j.total;
            j.state = State.FINISHING;
            maybeFinish(j);
            return;
        }
        ab = j.plan.at(Math.max(j.t0, j.time()), w);
        if (j.lastShot < 0) j.lastShot = ab[0];
        else if (ab[0] != j.lastShot) {
            j.lastShot = ab[0];
            j.warm = 3;
        }
    }

    // ------------------------------------------------------------------ 읽어 와서 파일로

    /** 영상 버퍼를 GPU 에서 읽어 오게 한다 (다 읽으면 {@link #onRead}). */
    private static void capture(Job j, boolean two, float wb) {
        int k = j.k, part = j.part;
        GpuBuffer b = j.readBufs.poll();
        if (b == null) {
            b = RenderSystem.getDevice().createBuffer(() -> "newyearcountdown replay frame", 9 /* 읽기용 · 복사 받기 */,
                    (long) j.width * j.height * 4);
        }
        GpuBuffer buf = b;
        j.inflight++;
        RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(j.target.getColorTexture(), buf, 0L,
                () -> onRead(j, buf, k, part, two, wb), 0);
    }

    private static void onRead(Job j, GpuBuffer b, int k, int part, boolean two, float wb) {
        j.inflight--;
        if (job != j || !(j.state == State.RENDERING || j.state == State.FINISHING)) {
            b.close();
            return;
        }
        int row = j.width * 4, h = j.height;
        byte[] out = j.sink.buffer();
        try (GpuBufferSlice.MappedView v = b.map(true, false)) {
            ByteBuffer d = v.data();
            // 아래 줄부터 저장돼 있다
            for (int y = 0; y < h; y++) d.get(y * row, out, (h - 1 - y) * row, row);
        }
        j.readBufs.add(b);
        j.queued.incrementAndGet();
        j.proc.execute(() -> process(j, k, part, two, wb, out));
        maybeFinish(j);
    }

    /** 처리 스레드: 겹쳐 바꾸기를 섞고, 어둠·띠를 입혀 파일로 보낸다 (순서대로 온다). */
    private static void process(Job j, int k, int part, boolean two, float wb, byte[] buf) {
        try {
            if (j.state == State.FAILED || j.state == State.CANCELLED) return;
            if (two) {
                if (part == 0) {
                    j.partA.put(k, buf);
                    return;
                }
                byte[] a = j.partA.remove(k);
                if (a != null) {
                    // 겹쳐 바꾸기: 앞 장면(a) 과 새 장면(buf) 을 섞는다. wb 는 '섞을 장면' 의 몫
                    int n = j.width * j.height * 4;
                    int wi = Math.round(wb * 256);
                    for (int i = 0; i < n; i++) buf[i] = (byte) (((a[i] & 255) * (256 - wi) + (buf[i] & 255) * wi) >> 8);
                }
            }
            post(j, k, buf);
            if (j.delivered.get() >= j.total) Minecraft.getInstance().execute(() -> maybeFinish(j));
        } catch (IOException | RuntimeException e) {
            NewYearCountdown.LOGGER.warn("[영상] 프레임 쓰기 실패", e);
            Minecraft.getInstance().execute(() -> fail(j, e.getMessage()));
        } finally {
            j.queued.decrementAndGet();
        }
    }

    /** 어둠(처음·끝)과 시네마 띠를 입혀 파일로. */
    private static void post(Job j, int k, byte[] buf) throws IOException {
        float f = j.plan.fade(j.t0 + k / (double) j.fps);
        int w = j.width, h = j.height;
        int bar = j.letterbox ? Math.max(0, (int) Math.round((h - w / 2.39) / 2)) : 0;
        int fi = Math.round(f * 256);
        for (int y = 0; y < h; y++) {
            int o = y * w * 4;
            if (y < bar || y >= h - bar) {
                for (int x = 0; x < w; x++, o += 4) {
                    buf[o] = 0;
                    buf[o + 1] = 0;
                    buf[o + 2] = 0;
                    buf[o + 3] = (byte) 255;
                }
            } else if (fi < 256) {
                for (int x = 0; x < w; x++, o += 4) {
                    buf[o] = (byte) (((buf[o] & 255) * fi) >> 8);
                    buf[o + 1] = (byte) (((buf[o + 1] & 255) * fi) >> 8);
                    buf[o + 2] = (byte) (((buf[o + 2] & 255) * fi) >> 8);
                    buf[o + 3] = (byte) 255;
                }
            } else {
                for (int x = 0; x < w; x++, o += 4) buf[o + 3] = (byte) 255;
            }
        }
        j.sink.frame(buf);
        j.delivered.incrementAndGet();
    }

    private static void maybeFinish(Job j) {
        if (job != j || j.state != State.FINISHING || j.inflight > 0 || j.delivered.get() < j.total) return;
        Minecraft mc = Minecraft.getInstance();
        release(j);
        Thread t = new Thread(() -> {
            try {
                j.sink.finish();
                j.state = State.DONE;
                NewYearCountdown.LOGGER.info("[영상] 완성: {}", j.out);
                mc.execute(() -> mc.gui.hud.getChat().addClientSystemMessage(Component.literal("새해 영상이 완성됐어요: ")
                        .append(Component.literal(j.out.getName()).withStyle(s -> s.withUnderlined(true)
                                .withColor(ChatFormatting.GOLD)
                                .withClickEvent(new ClickEvent.OpenFile(j.out))))));
            } catch (Throwable e) {
                NewYearCountdown.LOGGER.warn("[영상] 마무리 실패", e);
                j.error = "파일을 마무리하지 못했어요: " + e.getMessage();
                j.state = State.FAILED;
                mc.execute(() -> tell(mc, "새해 영상을 만들지 못했어요: " + j.error));
            } finally {
                j.endNs = System.nanoTime();
                cleanupTemp(j);
            }
        }, "newyearcountdown-replay-finish");
        t.setDaemon(true);
        t.start();
        last = j;
        job = null;
    }

    // ------------------------------------------------------------------ 멈추기·되돌리기

    static void cancel() {
        Job j = job;
        if (j == null) return;
        j.state = State.CANCELLED;
        j.endNs = System.nanoTime();
        if (j.sink != null) j.sink.abort();
        release(j);
        cleanupTemp(j);
        discard(j);
        NewYearCountdown.LOGGER.info("[영상] 그만둠");
        last = j;
        job = null;
    }

    /** 반쯤 쓴 파일을 지운다 (ffmpeg 이 파일을 놓을 때까지 잠깐 기다렸다가). */
    private static void discard(Job j) {
        Thread t = new Thread(() -> {
            if (j.sink != null) j.sink.awaitKilled();
            for (int i = 0; i < 20; i++) {
                try {
                    Files.deleteIfExists(j.out.toPath());
                    return;
                } catch (IOException e) {
                    try {
                        Thread.sleep(250);
                    } catch (InterruptedException ie) {
                        return;
                    }
                }
            }
        }, "newyearcountdown-replay-discard");
        t.setDaemon(true);
        t.start();
    }

    private static void fail(Job j, String why) {
        if (j.state == State.FAILED || j.state == State.CANCELLED || j.state == State.DONE) return;
        j.error = why;
        j.state = State.FAILED;
        j.endNs = System.nanoTime();
        NewYearCountdown.LOGGER.warn("[영상] 실패: {}", why);
        if (j.sink != null) j.sink.abort();
        release(j);
        cleanupTemp(j);
        discard(j);
        last = j;
        if (job == j) job = null;
        tell(Minecraft.getInstance(), "새해 영상을 만들지 못했어요: " + why);
    }

    private static void tell(Minecraft mc, String msg) {
        if (mc.level != null) mc.gui.hud.getChat().addClientSystemMessage(Component.literal(msg).withStyle(ChatFormatting.RED));
    }

    /** 영상 쪽 상태와 GPU 버퍼를 놓는다 (게임 스레드). */
    private static void release(Job j) {
        dev.newyear.countdown.client.cigar.CigarReplay.end();
        FireworksClient.endReplay();
        if (j.target != null) {
            j.target.destroyBuffers();
            j.target = null;
        }
        for (GpuBuffer b : j.readBufs) b.close();
        j.readBufs.clear();
        if (j.state == State.FAILED || j.state == State.CANCELLED) j.proc.shutdownNow();
        else j.proc.shutdown();
    }

    private static void cleanupTemp(Job j) {
        if (j.wav != null) {
            try {
                Files.deleteIfExists(j.wav);
            } catch (IOException ignored) {
            }
        }
    }

    // ------------------------------------------------------------------ 믹스인이 묻는 것

    /** 영상 장면을 그리는 중인지. */
    /** 지금 그리는 영상 장면 속의 사람들. */
    public static List<net.minecraft.world.entity.player.Player> cast() {
        Job j = passJob;
        return j == null ? List.of() : j.scene.cast();
    }

    public static boolean inPass() {
        return inPass;
    }

    /** 영상 카메라 (x y z yaw pitch fov): 영상 장면을 그리는 동안에만, 아니면 null. */
    public static double[] camera() {
        Job j = passJob;
        return inPass && j != null ? j.cam : null;
    }

    public static boolean hides(Entity e) {
        Job j = passJob;
        return inPass && j != null && j.scene.hides(e);
    }

    /** 영상 장면을 그리는 동안의 버퍼 크기 (아니면 -1). */
    public static int passWidth() {
        Job j = passJob;
        return inPass && j != null ? j.width : -1;
    }

    public static int passHeight() {
        Job j = passJob;
        return inPass && j != null ? j.height : -1;
    }

    /**
     * 프레임 제한을 풀어 빨리 만들어도 되는지: 진행 화면을 보고 있거나, 창을 내렸거나 다른 창을 보고 있거나,
     * 한동안 아무것도 누르지 않아 게임이 스스로 프레임을 줄이는 중일 때. 직접 플레이하는 동안은 내 설정대로.
     */
    public static boolean unthrottled() {
        if (!active()) return false;
        Minecraft mc = Minecraft.getInstance();
        return mc.gui.screen() instanceof ReplayScreen || !mc.isWindowActive() || mc.getWindow().isIconified()
                || mc.getFramerateLimitTracker().getThrottleReason() != com.mojang.blaze3d.platform.FramerateLimitTracker.FramerateThrottleReason.NONE;
    }

    // ------------------------------------------------------------------ 화면에 보여 줄 것

    static double progress() {
        Job j = current();
        if (j == null || j.total == 0) return 0;
        return Math.max(0, Math.min(1, j.delivered.get() / (double) j.total));
    }

    static String status() {
        Job j = current();
        if (j == null) return "";
        return switch (j.state) {
            case PREPARING -> "장면과 소리를 준비하는 중…";
            case RENDERING -> {
                if (j.far) yield "영상 속 장소에서 멀어져 잠깐 멈췄어요. 가까이 가면 이어서 만들어요";
                double el = (System.nanoTime() - j.startNs) / 1e9;
                double p = progress();
                String eta = p > 0.02 ? " · 남은 시간 약 " + mmss(el / p - el) : "";
                yield String.format("만드는 중 %d%% (%d/%d 프레임)%s", Math.round(p * 100), j.delivered.get(), j.total, eta);
            }
            case FINISHING -> "파일을 마무리하는 중…";
            case DONE -> "완성! " + j.out.getName();
            case FAILED -> "실패: " + j.error;
            case CANCELLED -> "그만뒀어요";
        };
    }

    private static String mmss(double s) {
        int t = (int) Math.max(0, Math.round(s));
        return t >= 60 ? (t / 60) + "분 " + (t % 60) + "초" : t + "초";
    }

    /** 게임 화면 오른쪽 위의 작은 진행 표시 (진행 화면을 닫고 플레이하는 동안, 끝난 뒤 잠깐). */
    public static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() instanceof ReplayScreen) return;
        Job j = current();
        if (j == null) return;
        boolean running = j.running();
        if (!running && (j.endNs == 0 || System.nanoTime() - j.endNs > 8_000_000_000L)) return;
        String text;
        int color = 0xFFFFFFFF;
        if (running) {
            text = switch (j.state) {
                case PREPARING -> "영상 준비 중…";
                case FINISHING -> "영상 마무리 중…";
                default -> j.far ? "영상: 장소에서 멀어 멈춤" : "영상 만드는 중 " + Math.round(progress() * 100) + "%";
            };
        } else if (j.state == State.DONE) {
            text = "영상 완성! 채팅에서 열 수 있어요";
            color = 0xFFFFD27A;
        } else if (j.state == State.FAILED) {
            text = "영상을 만들지 못했어요";
            color = 0xFFFF9A9A;
        } else {
            text = "영상 만들기를 그만뒀어요";
            color = 0xFFCFCFCF;
        }
        int w = Math.max(120, mc.font.width(text) + 12);
        int x = ctx.guiWidth() - w - 4;
        int y = 4 + (mc.player != null && !mc.player.getActiveEffects().isEmpty() ? 52 : 0);
        ctx.fill(x, y, x + w, y + (running ? 20 : 16), 0xA0000000);
        ctx.text(mc.font, text, x + 6, y + 4, color);
        if (running) {
            int bw = w - 12;
            ctx.fill(x + 6, y + 15, x + 6 + bw, y + 17, 0xFF3A3A44);
            ctx.fill(x + 6, y + 15, x + 6 + (int) (bw * progress()), y + 17, j.far ? 0xFF9A9AA8 : 0xFFFFC857);
        }
    }
}
