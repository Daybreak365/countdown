package dev.newyear.countdown.client.fireworks;

import dev.newyear.countdown.client.ShaderPacks;
import dev.newyear.countdown.NewYearCountdown;
import dev.newyear.countdown.client.ClientConfig;
import dev.newyear.countdown.client.ClientCountdown;
import dev.newyear.countdown.fireworks.Cue;
import dev.newyear.countdown.fireworks.FireworksPackets;
import dev.newyear.countdown.fireworks.Shell;
import dev.newyear.countdown.fireworks.ShowScript;
import dev.newyear.countdown.fireworks.Site;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;

/**
 * 불꽃 쇼 클라이언트: 서버가 보낸 대본을 받아 두고, 서버 시계에 맞춘 쇼 시각으로 프레임마다 그리고 소리를 낸다.
 * 포탄은 쏘아 올릴 때가 되면 만들고, 다 사라지면 버린다(되감으면 같은 시드로 다시 만든다).
 */
public final class FireworksClient {
    private FireworksClient() {}

    /** 받은 쇼 한 편 (영상으로 되돌려 볼 때 같은 시드로 다시 만든다). */
    public record ShowRec(int id, ShowScript script, long startMs, String dim, Site site, long seed, long recvMs, long stopMs) {
        /** 연기까지 다 사라지는 시각(ms). 중간에 멈춘 쇼는 멈춘 시각. */
        public long endMs() {
            return Math.min(startMs + (long) ((script.end() + 2) * 1000), stopMs);
        }

        /** 멈춘 시각(초, 에포크). 안 멈췄으면 무한대. */
        public double cutSec() {
            return stopMs == Long.MAX_VALUE ? Double.POSITIVE_INFINITY : stopMs / 1000.0;
        }
    }

    static final class Show {
        final int id;
        final ShowScript script;
        final long startMs;
        final String dim;
        final Site site;
        final long seed;
        final Shell[] shells;
        /** 만들어 본 포탄의 끝 시각(NaN = 아직). 끝난 포탄을 다시 만들지 않으려고 남겨 둔다. */
        final double[] ends;
        final int[] nextSound;
        final double end;
        /** 중간에 멈춘 쇼: 이 시각(쇼 시작 기준 초)부터는 아무것도 없다. */
        final double cut;

        Show(ShowRec r) {
            this.id = r.id();
            this.script = r.script();
            this.startMs = r.startMs();
            this.dim = r.dim();
            this.site = r.site();
            this.seed = r.seed();
            int n = script.cues.size();
            this.shells = new Shell[n];
            this.ends = new double[n];
            Arrays.fill(ends, Double.NaN);
            this.nextSound = new int[n];
            this.end = script.end();
            this.cut = r.stopMs() == Long.MAX_VALUE ? Double.POSITIVE_INFINITY : (r.stopMs() - r.startMs()) / 1000.0;
        }

        double time() {
            return FwClock.nowSec() - startMs / 1000.0;
        }
    }

    private static final List<Show> SHOWS = new ArrayList<>();
    /** 최근에 받은 쇼들 (영상 되돌려 보기용, 10분이 지나면 버린다). */
    private static final List<ShowRec> HISTORY = new ArrayList<>();
    /** 되돌려 보는 동안 그리는 쇼 (평소에는 null). */
    private static List<Show> replayShows;
    private static List<ShowRec> replayRecs = List.of();
    private static final FireworksRenderer RENDERER = new FireworksRenderer();
    /**
     * 뒤에서 만드는 영상용 그리는 곳. 게임 화면과 번갈아 그리므로 따로 둔다
     * (그림자 자리·블록 격자·물 반사·자동 세밀도가 서로 다른 카메라와 시각을 오가며 흔들리지 않게).
     */
    private static FireworksRenderer replayRenderer;

    /** 지금 그리는 쪽 (영상 장면을 그리는 동안에는 영상용). */
    private static FireworksRenderer r() {
        if (!FwClock.replaying()) return RENDERER;
        if (replayRenderer == null) replayRenderer = new FireworksRenderer();
        return replayRenderer;
    }

    public static void init() {
        FireworksRenderer.init();
        SparklerTip.register();
        MusicClient.init();
        ClientPlayNetworking.registerGlobalReceiver(FireworksPackets.ShowS2C.ID, (p, ctx) -> {
            ShowScript script;
            try {
                script = ShowScript.parse(p.json());
            } catch (ShowScript.ScriptException e) {
                NewYearCountdown.LOGGER.warn("[불꽃] 대본을 읽지 못했습니다: {}", e.getMessage());
                return;
            }
            ShowRec rec = new ShowRec(p.id(), script, p.startMs(), p.dimension(), new Site(p.x(), p.y(), p.z(), p.yaw()), p.seed(),
                    ClientCountdown.now(), Long.MAX_VALUE);
            SHOWS.removeIf(s -> s.id == p.id());
            SHOWS.add(new Show(rec));
            long now = ClientCountdown.now();
            HISTORY.removeIf(h -> h.id() == rec.id() || h.endMs() < now - 600_000);
            HISTORY.add(rec);
        });
        ClientPlayNetworking.registerGlobalReceiver(FireworksPackets.StopS2C.ID, (p, ctx) -> {
            if (p.id() < 0) SHOWS.clear();
            else SHOWS.removeIf(s -> s.id == p.id());
            // 기록에도 멈춘 시각을 남긴다: 영상에서 실제로 쏘지 않은 포탄을 그리지 않게, 구름도 그때 돌아오게
            long now = ClientCountdown.now();
            HISTORY.replaceAll(h -> (p.id() < 0 || h.id() == p.id()) && h.stopMs() > now
                    ? new ShowRec(h.id(), h.script(), h.startMs(), h.dim(), h.site(), h.seed(), h.recvMs(), now) : h);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> {
            SHOWS.clear();
            HISTORY.clear();
            Sparklers.clear();
            FireworksLight.set(0, 0, 0);
        });
        LevelRenderEvents.COLLECT_SUBMITS.register(FireworksClient::render);
        // 보통 품질부터: 바닐라 장면을 다 그린 뒤 HDR·블룸·반사·조명으로 그린다
        LevelRenderEvents.END_MAIN.register(ctx -> {
            if (!ShaderPacks.active()) r().renderGpu(ctx.levelState().cameraRenderState);
        });
        ShaderPacks.late(cam -> r().renderGpu(cam));
        // 내 화면에서 불꽃을 얼마나 그리고 있는지 (저사양 확인용)
        ClientCommandRegistrationCallback.EVENT.register((d, reg) -> d.register(ClientCommands.literal("fwstats").executes(c -> {
            c.getSource().sendFeedback(Component.literal("[불꽃] 쇼 " + SHOWS.size() + "개, " + stats()));
            return 1;
        })));
    }

    /** 불꽃 빛 하나: 세계 좌표, 색, 세기, 반경 R (밝기 = 세기 × R² / (R² + 거리²)). */
    @FunctionalInterface
    public interface LightSink {
        void light(double x, double y, double z, float r, float g, float b, float intensity, float radius);
    }

    private static final float[] STILL = new float[2];

    /** 지금 하고 있는 쇼의 바람 (x, z · 블록/초). 없으면 0. 시가 연기가 같은 바람을 탄다. */
    public static float[] wind() {
        return SHOWS.isEmpty() ? STILL : new float[]{(float) SHOWS.getLast().script.windX, (float) SHOWS.getLast().script.windZ};
    }

    /** 이번 프레임의 불꽃 빛 (밝은 것부터 많아야 6개). */
    public static void smokeLights(LightSink out) {
        r().eachLight(6, out);
    }

    public static boolean active() {
        return !SHOWS.isEmpty();
    }

    /** 멈추지 않은 쇼의 기록 (없거나 멈췄으면 null). 연기가 다 걷힌 뒤에도 기록은 10분 남는다. */
    public static ShowRec liveShow(int id) {
        long now = ClientCountdown.now();
        for (ShowRec h : HISTORY) if (h.id() == id && h.stopMs() > now) return h;
        return null;
    }

    /** 최근에 받은 쇼들 (오래된 것부터). */
    public static List<ShowRec> history() {
        return List.copyOf(HISTORY);
    }

    /** 영상 되돌려 보기: 이 쇼들만 장면 시계({@link FwClock})로 그린다. 소리는 내지 않는다. */
    public static void beginReplay(List<ShowRec> recs) {
        List<Show> out = new ArrayList<>();
        for (ShowRec r : recs) out.add(new Show(r));
        replayShows = out;
        replayRecs = List.copyOf(recs);
        Sparklers.clearReplay();
    }

    public static void endReplay() {
        replayShows = null;
        Sparklers.clearReplay();
        if (replayRenderer != null) {
            replayRenderer.close();
            replayRenderer = null;
        }
    }

    /** 쇼 몇 초 전부터 구름을 걷기 시작하는지, 끝나고 몇 초 뒤에 돌아오기 시작하는지, 걷히고 돌아오는 데 걸리는 시간. */
    private static final double CLOUD_LEAD = 15, CLOUD_TRAIL = 10, CLOUD_FADE = 8;

    /**
     * 구름이 보이는 정도 (1 = 그대로, 0 = 다 걷힘). 쇼가 있는 동안 구름이 천천히 걷혔다가 끝나면 다시 덮인다.
     * 시각만으로 정해지므로 영상으로 되돌려 볼 때도 그때와 같다.
     */
    public static float cloudVisibility() {
        if (!ClientConfig.get().fireworksClearClouds) return 1f;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return 1f;
        String dim = mc.level.dimension().identifier().toString();
        double now = FwClock.nowSec();
        double k = 1;
        for (ShowRec r : FwClock.replaying() && replayShows != null ? replayRecs : HISTORY) {
            if (!r.dim().equals(dim)) continue;
            // 쇼를 받은 뒤부터 걷기 시작한다 (바로 직전에 받은 쇼에서 구름이 한순간에 사라지지 않게)
            double a = Math.max(r.startMs() / 1000.0 - CLOUD_LEAD, r.recvMs() / 1000.0);
            k = Math.min(k, cloudRamp(now, a, r.endMs() / 1000.0 + CLOUD_TRAIL));
        }
        return (float) (k * k * (3 - 2 * k));
    }

    /** a 부터 걷히기 시작해 b 부터 돌아온다 (짧은 쇼여서 다 걷히기 전에 끝나도 이어지게). */
    private static double cloudRamp(double now, double a, double b) {
        if (now < a) return 1;
        double in = Math.min(1, (Math.min(now, b) - a) / CLOUD_FADE);
        double out = Math.max(0, Math.min(1, (now - b) / CLOUD_FADE));
        return 1 - in * (1 - out);
    }

    /** 디버그 화면용: 사각형 수, 연기 수, 자동 세밀도. */
    public static String stats() {
        return String.format(java.util.Locale.ROOT, "fireworks %d quads, %d smoke, detail %.2f, %s", RENDERER.quads(), RENDERER.puffs(), RENDERER.detail(), RENDERER.mode());
    }

    private static void render(LevelRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        FireworksRenderer RENDERER = r();
        CameraRenderState cam = ctx.levelState().cameraRenderState;
        boolean replay = FwClock.replaying() && replayShows != null;
        List<Show> shows = replay ? replayShows : SHOWS;
        boolean sparks = Sparklers.update(mc, cam, RENDERER.detail());
        List<MiniShows.Scene> minis = replay || mc.level == null ? List.of() : MiniShows.live();
        if (mc.level == null || shows.isEmpty() && !sparks && minis.isEmpty()) {
            FireworksLight.set(0, 0, 0);
            RENDERER.idle();
            return;
        }
        String dim = mc.level.dimension().identifier().toString();
        RENDERER.begin(cam);
        double lx = cam.pos.x, ly = cam.pos.y, lz = cam.pos.z;

        // 끝난 쇼 정리
        if (!replay) SHOWS.removeIf(s -> s.time() > s.end + 2);

        // 1) 빛 모으기 (보이지 않는 포탄도 땅·연기를 비춘다), 2) 빛나는 것 그리기, 3) 연기
        List<Shell> live = new ArrayList<>();
        List<Double> times = new ArrayList<>();
        for (Show s : shows) {
            if (!s.dim.equals(dim)) continue;
            double t = s.time();
            if (t > s.end + 2 || t > s.cut) continue;
            List<Cue> cues = s.script.cues;
            boolean instant = MusicClient.instantSound(s.script);
            for (int i = 0; i < cues.size(); i++) {
                Cue c = cues.get(i);
                if (t < c.launchTime() - 0.05) break;   // 쏘아 올리는 순서로 정렬돼 있다
                if (!Double.isNaN(s.ends[i]) && t > s.ends[i] + 3) {
                    s.shells[i] = null;
                    continue;
                }
                if (Double.isNaN(s.ends[i]) && t > c.visualEnd() + ShowScript.SMOKE_TAIL + 3) continue;
                Shell sh = s.shells[i];
                if (sh == null) {
                    sh = Shell.build(c, s.site, s.seed, s.script.windX, s.script.windZ);
                    s.shells[i] = sh;
                    s.ends[i] = sh.tEnd;
                }
                // 소리는 그리기와 상관없이 늘 처리한다 (영상으로 되돌려 볼 때는 따로 섞는다)
                if (!replay) s.nextSound[i] = FireworksSound.update(sh.events, s.nextSound[i], t, lx, ly, lz, instant);
                live.add(sh);
                times.add(t);
            }
        }
        double now = FwClock.nowSec();
        for (int i = 0; i < live.size(); i++) RENDERER.lights(live.get(i), times.get(i));
        if (sparks) RENDERER.collectLights(() -> Sparklers.lights(RENDERER));
        double ticks = minis.isEmpty() ? 0 : MiniShows.ticks(mc);
        if (!minis.isEmpty()) RENDERER.collectLights(() -> minis.forEach(s -> s.light(RENDERER, ticks)));
        for (int i = 0; i < live.size(); i++) {
            Shell sh = live.get(i);
            if (RENDERER.visible(sh, times.get(i))) RENDERER.draw(sh, times.get(i));
        }
        if (sparks) Sparklers.draw(RENDERER, now);
        for (MiniShows.Scene s : minis) s.draw(RENDERER, RENDERER.lod(), ticks);
        for (int i = 0; i < live.size(); i++) RENDERER.drawSmoke(live.get(i), times.get(i));
        if (sparks && RENDERER.smokeOn()) Sparklers.smoke(RENDERER, now);
        RENDERER.updateWorldLight(ClientConfig.get().fireworksLight);
        RENDERER.submit(ctx.submitNodeCollector(), ctx.poseStack());
    }
}
