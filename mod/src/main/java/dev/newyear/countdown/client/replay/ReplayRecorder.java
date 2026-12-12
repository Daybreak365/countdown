package dev.newyear.countdown.client.replay;

import dev.newyear.countdown.client.ClientConfig;
import dev.newyear.countdown.client.ClientCountdown;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * 최근 3분을 늘 기록해 둔다 (영상 만들기용). 내 둘레 160블록 안의 엔티티가 틱마다 어디서 무엇을 하는지만 적는다.
 * 블록·불꽃은 적지 않는다: 블록은 지금 월드를 그대로 쓰고, 불꽃 쇼는 대본과 시드로 똑같이 다시 만든다.
 */
public final class ReplayRecorder {
    private ReplayRecorder() {}

    /** 남겨 두는 길이 (3분 + 여유). */
    static final int WINDOW_TICKS = 20 * 190;
    static final double RADIUS = 160;
    private static final int CAP = WINDOW_TICKS + 400;

    private static int tick;
    private static final long[] TICK_MS = new long[CAP];
    private static final Map<Integer, Track> TRACKS = new HashMap<>();
    private static String dim;
    private static int meId = Integer.MIN_VALUE;
    private static int startTick = 1;

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(ReplayRecorder::onTick);
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> clear());
    }

    public static void clear() {
        TRACKS.clear();
        dim = null;
        startTick = tick + 1;
    }

    private static void onTick(Minecraft mc) {
        if (mc.level == null || mc.player == null || !ClientConfig.get().replayRecord) return;
        String d = mc.level.dimension().identifier().toString();
        if (!d.equals(dim)) {
            clear();
            dim = d;
        }
        tick++;
        TICK_MS[tick % CAP] = ClientCountdown.now();
        meId = mc.player.getId();
        Vec3 c = mc.player.position();
        double r2 = RADIUS * RADIUS;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e.distanceToSqr(c) > r2 && e != mc.player) continue;
            Track t = TRACKS.get(e.getId());
            if (t == null || !t.uuid.equals(e.getUUID())) {
                t = new Track(e, tick);
                TRACKS.put(e.getId(), t);
                t.sampleData(e, tick);
            } else if ((tick - t.firstTick) % 40 == 0) {
                t.sampleData(e, tick);
            }
            t.sample(e, tick);
            if (e instanceof LivingEntity le) t.sampleEquipment(le, tick);
        }
        if (tick % 20 == 0) {
            int cut = tick - WINDOW_TICKS;
            TRACKS.values().removeIf(t -> t.lastTick < cut);
            for (Track t : TRACKS.values()) t.trim(cut);
            startTick = Math.max(startTick, cut);
        }
    }

    /** 기록된 길이(초). */
    public static double recordedSeconds() {
        int first = Math.max(startTick, tick - CAP + 2);
        if (tick <= first) return 0;
        return (TICK_MS[tick % CAP] - TICK_MS[first % CAP]) / 1000.0;
    }

    /** 지금까지의 기록을 떼어 낸다 (복사본이라 그 뒤로도 기록은 멈추지 않고 이어진다). */
    static Recording snapshot() {
        int first = Math.max(startTick, tick - CAP + 2);
        long[] ms = new long[Math.max(1, tick - first + 1)];
        for (int i = 0; i < ms.length; i++) ms[i] = TICK_MS[(first + i) % CAP];
        List<Track> copies = new ArrayList<>(TRACKS.size());
        for (Track t : TRACKS.values()) copies.add(t.copy());
        return new Recording(first, ms, copies, meId, dim);
    }

    /** 꺼낸 기록: 틱 ↔ 시각(서버 시계) 변환과 엔티티 기록들. */
    record Recording(int firstTick, long[] tickMs, List<Track> tracks, int meId, String dim) {
        int lastTick() {
            return firstTick + tickMs.length - 1;
        }

        double startSec() {
            return tickMs[0] / 1000.0;
        }

        double endSec() {
            return tickMs[tickMs.length - 1] / 1000.0;
        }

        /** 시각(초) → 틱(소수). */
        double tickAt(double sec) {
            long ms = (long) Math.floor(sec * 1000);
            int lo = 0, hi = tickMs.length - 1;
            if (ms <= tickMs[0]) return firstTick;
            if (ms >= tickMs[hi]) return lastTick();
            while (hi - lo > 1) {
                int mid = (lo + hi) >>> 1;
                if (tickMs[mid] <= ms) lo = mid;
                else hi = mid;
            }
            double span = Math.max(1, tickMs[hi] - tickMs[lo]);
            return firstTick + lo + Math.min(1, (sec * 1000 - tickMs[lo]) / span);
        }

        Track me() {
            for (Track t : tracks) if (t.id == meId) return t;
            return null;
        }
    }
}
