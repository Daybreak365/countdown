package dev.newyear.countdown.client.cigar;

import dev.newyear.countdown.cigar.Act;
import dev.newyear.countdown.cigar.CigarPackets;
import dev.newyear.countdown.client.ClientCountdown;
import dev.newyear.countdown.client.fireworks.FwClock;
import dev.newyear.countdown.client.replay.ReplayExport;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;

/**
 * 하이라이트 영상 속의 시가. 서버가 알려 온 소식만 최근 몇 분치 적어 두었다가, 영상의 시각에 맞춰 같은 순서로 다시 들려준다.
 * 연기는 영상용 유체를 따로 풀므로 게임 화면의 연기와 섞이지 않는다 (격자는 적지 않는다).
 */
public final class CigarReplay {
    private CigarReplay() {}

    private static final long KEEP_MS = 200_000;
    /** 영상에서 처음 만나는 연기가 이미 피어 있도록 앞을 조금 미리 돌린다. */
    private static final double WARM = 2.0;

    private record Entry(long ms, long tick, Object msg) {}

    private static final ArrayDeque<Entry> LOG = new ArrayDeque<>();
    /** 지워진 옛 소식 가운데 사람마다 마지막 것. */
    private static final Map<Integer, Entry> BASE = new HashMap<>();

    private static CigarSmoke smoke;
    private static CigarScene scene;
    private static double last;
    private static long fed;

    static void log(Object msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long now = ClientCountdown.now();
        LOG.add(new Entry(now, mc.level.getGameTime(), msg));
        while (!LOG.isEmpty() && LOG.peek().ms < now - KEEP_MS) {
            Entry e = LOG.poll();
            if (e.msg instanceof CigarPackets.StateS2C s) {
                if (Act.of(s.act()) == Act.NONE) BASE.remove(s.entity());
                else BASE.put(s.entity(), e);
            }
        }
    }

    static void forget() {
        LOG.clear();
        BASE.clear();
        end();
    }

    /** 지금 그리는 화면(게임 또는 영상)의 시가들. */
    static CigarScene now() {
        return scene != null && ReplayExport.inPass() ? scene : CigarClient.SCENE;
    }

    static void frame(CameraRenderState cam, int tier) {
        double sec = FwClock.nowSec();
        if (LOG.isEmpty() && BASE.isEmpty() && CigarClient.SCENE.blocks.isEmpty()) return;
        if (scene == null || sec < last - 1e-4 || sec > last + 0.6) {
            if (scene != null) scene.close();
            scene = new CigarScene(CigarClient.SCENE.blocks);
            if (smoke == null) smoke = new CigarSmoke();
            smoke.clear();
            fed = Long.MIN_VALUE;
            scene.cast = ReplayExport.cast();
            for (Entry e : BASE.values()) feed(e, sec - WARM);
            // 지금보다 앞선 것은 사람마다 마지막 상태만
            Map<Integer, Entry> old = new HashMap<>();
            for (Entry e : LOG) if (e.ms <= sec * 1000 && e.msg instanceof CigarPackets.StateS2C s) old.put(s.entity(), e);
            for (Entry e : old.values()) feed(e, sec - WARM);
            smoke.warm(cam, scene, tier, (float) WARM);
            fed = (long) (sec * 1000);
            last = sec;
        }
        scene.cast = ReplayExport.cast();
        for (Entry e : LOG) if (e.ms > fed && e.ms <= sec * 1000) feed(e, sec);
        fed = Math.max(fed, (long) (sec * 1000));
        smoke.frame(cam, scene, tier, (float) Math.min(0.1, sec - last));
        last = sec;
    }

    private static void feed(Entry e, double sec) {
        scene.ticks = e.tick + (sec * 1000 - e.ms) / 50.0;
        if (e.msg instanceof CigarPackets.StateS2C s) scene.state(s);
        else scene.ash((CigarPackets.AshS2C) e.msg);
    }

    /** 영상을 다 만들었다. */
    public static void end() {
        if (scene != null) scene.close();
        if (smoke != null) smoke.close();
        scene = null;
        smoke = null;
    }
}
