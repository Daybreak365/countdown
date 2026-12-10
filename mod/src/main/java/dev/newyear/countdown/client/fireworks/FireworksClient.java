package dev.newyear.countdown.client.fireworks;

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

        Show(FireworksPackets.ShowS2C p, ShowScript script) {
            this.id = p.id();
            this.script = script;
            this.startMs = p.startMs();
            this.dim = p.dimension();
            this.site = new Site(p.x(), p.y(), p.z(), p.yaw());
            this.seed = p.seed();
            int n = script.cues.size();
            this.shells = new Shell[n];
            this.ends = new double[n];
            Arrays.fill(ends, Double.NaN);
            this.nextSound = new int[n];
            this.end = script.end();
        }

        double time() {
            return (ClientCountdown.now() - startMs) / 1000.0;
        }
    }

    private static final List<Show> SHOWS = new ArrayList<>();
    private static final FireworksRenderer RENDERER = new FireworksRenderer();

    public static void init() {
        FireworksRenderer.init();
        ClientPlayNetworking.registerGlobalReceiver(FireworksPackets.ShowS2C.ID, (p, ctx) -> {
            ShowScript script;
            try {
                script = ShowScript.parse(p.json());
            } catch (ShowScript.ScriptException e) {
                NewYearCountdown.LOGGER.warn("[불꽃] 대본을 읽지 못했습니다: {}", e.getMessage());
                return;
            }
            SHOWS.removeIf(s -> s.id == p.id());
            SHOWS.add(new Show(p, script));
        });
        ClientPlayNetworking.registerGlobalReceiver(FireworksPackets.StopS2C.ID, (p, ctx) -> {
            if (p.id() < 0) SHOWS.clear();
            else SHOWS.removeIf(s -> s.id == p.id());
        });
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> {
            SHOWS.clear();
            FireworksLight.set(0, 0, 0);
        });
        LevelRenderEvents.COLLECT_SUBMITS.register(FireworksClient::render);
        // 내 화면에서 불꽃을 얼마나 그리고 있는지 (저사양 확인용)
        ClientCommandRegistrationCallback.EVENT.register((d, reg) -> d.register(ClientCommands.literal("fwstats").executes(c -> {
            c.getSource().sendFeedback(Component.literal("[불꽃] 쇼 " + SHOWS.size() + "개, " + stats()));
            return 1;
        })));
    }

    public static boolean active() {
        return !SHOWS.isEmpty();
    }

    /** 디버그 화면용: 사각형 수, 연기 수, 자동 세밀도. */
    public static String stats() {
        return String.format(java.util.Locale.ROOT, "fireworks %d quads, %d smoke, detail %.2f", RENDERER.quads(), RENDERER.puffs(), RENDERER.detail());
    }

    private static void render(LevelRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || SHOWS.isEmpty()) {
            FireworksLight.set(0, 0, 0);
            RENDERER.idle();
            return;
        }
        String dim = mc.level.dimension().identifier().toString();
        CameraRenderState cam = ctx.levelState().cameraRenderState;
        RENDERER.begin(cam);
        double lx = cam.pos.x, ly = cam.pos.y, lz = cam.pos.z;

        // 끝난 쇼 정리
        SHOWS.removeIf(s -> s.time() > s.end + 2);

        // 1) 빛 모으기 (보이지 않는 포탄도 땅·연기를 비춘다), 2) 빛나는 것 그리기, 3) 연기
        List<Shell> live = new ArrayList<>();
        List<Double> times = new ArrayList<>();
        for (Show s : SHOWS) {
            if (!s.dim.equals(dim)) continue;
            double t = s.time();
            List<Cue> cues = s.script.cues;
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
                // 소리는 그리기와 상관없이 늘 처리한다
                s.nextSound[i] = FireworksSound.update(sh.events, s.nextSound[i], t, lx, ly, lz);
                live.add(sh);
                times.add(t);
            }
        }
        for (int i = 0; i < live.size(); i++) RENDERER.lights(live.get(i), times.get(i));
        for (int i = 0; i < live.size(); i++) {
            Shell sh = live.get(i);
            if (RENDERER.visible(sh, times.get(i))) RENDERER.draw(sh, times.get(i));
        }
        for (int i = 0; i < live.size(); i++) RENDERER.drawSmoke(live.get(i), times.get(i));
        RENDERER.updateWorldLight(ClientConfig.get().fireworksLight);
        RENDERER.submit(ctx.submitNodeCollector(), ctx.poseStack());
    }
}
