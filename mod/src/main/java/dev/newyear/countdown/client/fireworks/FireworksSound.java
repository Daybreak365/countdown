package dev.newyear.countdown.client.fireworks;

import dev.newyear.countdown.ModSounds;
import dev.newyear.countdown.fireworks.FwEvent;
import dev.newyear.countdown.fireworks.FwRandom;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * 불꽃 소리. 빛은 바로 보이고 소리는 거리 / 343m/s 만큼 늦게 도착한다(200블록이면 0.6초). 음악 쇼에서는 늦추지 않는다
 * ({@link MusicClient#instantSound}).
 * 멀면 높은 소리가 빠진 먼 폭음(burst_far)을 고른다.
 * 마인크래프트의 거리 감쇠 대신 직접 크기를 정하고, 소리 위치는 그 방향으로 10블록 앞에 두어 좌우 방향만 살린다.
 * 피날레처럼 한꺼번에 터질 때는 짧은 시간에 트는 수를 제한한다(동시 재생 한도).
 */
final class FireworksSound {
    private FireworksSound() {}

    /** 이 시간보다 더 지난 소리는 건너뛴다(늦게 들어오거나 되감았을 때). */
    private static final double STALE = 0.45;
    private static final int MAX_PER_WINDOW = 9;
    private static long windowStart;
    private static int windowCount;
    /** 음악 쇼에서 같은 순간(40 ms 안)에 터진 폭음 수: 한꺼번에 겹쳐 소리가 깨지지 않게 겹친 만큼 조금씩 줄인다. */
    private static long stackStart;
    private static int stackCount;

    /** 한 발의 사건들 중 아직 안 튼 것을 처리한다. instant 면 거리만큼 늦추지 않는다. 다음에 볼 위치를 돌려준다. */
    static int update(List<FwEvent> events, int next, double t, double lx, double ly, double lz, boolean instant) {
        while (next < events.size()) {
            FwEvent ev = events.get(next);
            double dx = ev.x() - lx, dy = ev.y() - ly, dz = ev.z() - lz;
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double arrive = ev.time() + (instant ? 0 : d / FwEvent.SPEED_OF_SOUND);
            if (t < arrive) break;
            next++;
            if (t - arrive > STALE) continue;
            play(ev, d, dx, dy, dz, lx, ly, lz, instant);
        }
        return next;
    }

    private static void play(FwEvent ev, double d, double dx, double dy, double dz, double lx, double ly, double lz, boolean instant) {
        long now = System.currentTimeMillis();
        if (now - windowStart > 120) {
            windowStart = now;
            windowCount = 0;
        }
        boolean important = ev.kind() == FwEvent.Kind.BURST || ev.kind() == FwEvent.Kind.SALUTE;
        if (windowCount >= (important ? MAX_PER_WINDOW : MAX_PER_WINDOW / 2)) return;
        windowCount++;

        SoundEvent sound;
        double falloff;
        switch (ev.kind()) {
            case BURST -> {
                sound = d < 140 ? ModSounds.FW_BURST_NEAR : ModSounds.FW_BURST_FAR;
                falloff = 110;
            }
            case SALUTE -> {
                sound = ModSounds.FW_SALUTE;
                falloff = 140;
            }
            case LIFT -> {
                sound = ModSounds.FW_LIFT;
                falloff = 70;
            }
            case WHISTLE -> {
                sound = ModSounds.FW_WHISTLE;
                falloff = 80;
            }
            case CRACKLE -> {
                sound = ModSounds.FW_CRACKLE;
                falloff = 90;
            }
            case HISS -> {
                sound = ModSounds.FW_HISS;
                falloff = 60;
            }
            default -> {
                sound = ModSounds.FW_COMET;
                falloff = 70;
            }
        }
        float vol = (float) (ev.volume() * Math.min(1.0, falloff / (d + falloff * 0.3)));
        if (instant && important) {
            if (now - stackStart > 40) {
                stackStart = now;
                stackCount = 0;
            }
            vol /= (float) Math.sqrt(1 + 0.5 * stackCount++);
        }
        if (vol < 0.03f) return;
        float pitch = ev.pitch() * (ev.kind() == FwEvent.Kind.BURST && d > 260 ? 0.93f : 1f);
        double k = d < 1e-3 ? 0 : Math.min(d, 10.0) / d;
        double sx = lx + dx * k, sy = ly + dy * k, sz = lz + dz * k;
        long seed = FwRandom.seed(Double.doubleToLongBits(ev.time()), Double.doubleToLongBits(ev.x() + ev.z()));
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(sound, SoundSource.AMBIENT,
                Math.min(1.5f, vol), Math.max(0.5f, Math.min(2f, pitch)), RandomSource.create(seed), sx, sy, sz));
    }
}
