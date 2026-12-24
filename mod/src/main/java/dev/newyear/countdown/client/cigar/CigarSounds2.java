package dev.newyear.countdown.client.cigar;

import dev.newyear.countdown.cigar.CigarSounds;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** 동작의 접촉 순간에 맞춘 소리와, 타는 동안 이어지는 소리. 자리는 언제나 소리가 난 그 물건이다. */
final class CigarSounds2 {
    private final RandomSource rnd = RandomSource.create();
    private final Map<Long, Loop> loops = new HashMap<>();
    private final List<Object[]> queue = new ArrayList<>();
    private long lastNs;
    boolean mute;

    void play(String name, Vec3 at, float vol, float pitch) {
        if (at == null || mute) return;
        Minecraft.getInstance().getSoundManager().play(new SimpleSoundInstance(CigarSounds.get(name), SoundSource.PLAYERS, vol, pitch * (0.97f + 0.06f * rnd.nextFloat()), rnd, at.x, at.y, at.z));
    }

    void later(String name, Vec3 at, float vol, float seconds) {
        queue.add(new Object[]{name, at, vol, System.nanoTime() + (long) (seconds * 1e9)});
    }

    void clear() {
        for (Loop l : loops.values()) l.end();
        loops.clear();
        queue.clear();
    }

    void tick(Collection<Actor> actors, CigarScene s) {
        long now = System.nanoTime();
        float dt = lastNs == 0 ? 0 : (now - lastNs) / 1e9f;
        lastNs = now;
        for (int i = queue.size() - 1; i >= 0; i--) if ((long) queue.get(i)[3] <= now) {
            Object[] q = queue.remove(i);
            play((String) q[0], (Vec3) q[1], (float) q[2], 1);
        }
        for (Loop l : loops.values()) l.want = 0;
        for (Actor a : actors) {
            if (a.cig == null) continue;
            Vec3 tip = s.tip(a);
            if (a.flame > 0) loop(a.entity * 4L, a.torchKind() ? "torch_loop" : "flame_loop", s.at(a, a.lighter), a.torchKind() ? 0.55f : 0.35f);
            if (a.drawing > 0.05f) loop(a.entity * 4L + 1, "burn_loop", tip, 0.65f * a.drawing);
            // 가만히 두어도 이따금 잎이 튄다
            if (a.st.lit() && !a.gone && rnd.nextFloat() < dt * (0.35f + 1.6f * a.drawing)) play("burn_idle", tip, 0.22f + 0.2f * a.drawing, 1);
        }
        loops.values().removeIf(l -> l.isStopped());
    }

    private void loop(long key, String name, Vec3 at, float vol) {
        if (at == null || mute) return;
        Loop l = loops.get(key);
        if (l == null) {
            l = new Loop(name, at);
            loops.put(key, l);
            Minecraft.getInstance().getSoundManager().play(l);
        }
        l.want = vol;
        l.move(at);
    }

    private static final class Loop extends AbstractTickableSoundInstance {
        float want;

        Loop(String name, Vec3 at) {
            super(CigarSounds.get(name), SoundSource.PLAYERS, RandomSource.create());
            looping = true;
            delay = 0;
            volume = 0.01f;
            move(at);
        }

        void move(Vec3 at) {
            x = at.x;
            y = at.y;
            z = at.z;
        }

        void end() {
            stop();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            volume += (want - volume) * 0.45f;
            if (want == 0 && volume < 0.02f) stop();
        }
    }
}
