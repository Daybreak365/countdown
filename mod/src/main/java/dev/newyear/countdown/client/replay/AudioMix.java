package dev.newyear.countdown.client.replay;

import dev.newyear.countdown.ModSounds;
import dev.newyear.countdown.fireworks.FwEvent;
import dev.newyear.countdown.fireworks.FwRandom;
import dev.newyear.countdown.sparkler.Sparkler;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;

/**
 * 영상의 소리: 기록한 내 귀 자리에서 그때 들렸을 불꽃·스파클러 소리를 다시 섞는다 (48 kHz 스테레오).
 * 불꽃 소리는 게임과 같은 규칙(FireworksSound)으로 고르고 크기·높이를 정하며, 거리 / 343 m/s 만큼 늦게 닿는다.
 * 화면은 장면마다 바뀌어도 소리는 한 자리에서 이어 들리게 한다 (불꽃 영상의 흔한 방식).
 */
final class AudioMix {
    static final int SR = 48000;

    /** att: 그 소리의 감쇠 거리(sounds.json 의 attenuation_distance). */
    private record Pcm(float[] mono, int rate, int att) {}

    private final Map<Identifier, Pcm> cache = new HashMap<>();
    private final ReplayScene scene;
    private final double t0, t1;
    private final float[] out;
    private final double[] me = new double[4];
    private long windowStart;   // 0: 첫 사건에서 바로 새 창이 열린다 (MIN_VALUE 는 빼기에서 넘친다)
    private int windowCount;

    private AudioMix(ReplayScene scene, double t0, double t1) {
        this.scene = scene;
        this.t0 = t0;
        this.t1 = t1;
        this.out = new float[(int) Math.ceil((t1 - t0) * SR) * 2 + 2];
    }

    /** 섞은 소리 (L R 번갈아). */
    static float[] mix(ReplayScene scene, double t0, double t1) {
        AudioMix m = new AudioMix(scene, t0, t1);
        m.fireworks();
        m.sparklers();
        m.music();
        m.master();
        return m.out;
    }

    // ------------------------------------------------------------------ 불꽃

    private void fireworks() {
        java.util.List<double[]> evs = new java.util.ArrayList<>();
        java.util.List<FwEvent> refs = new java.util.ArrayList<>();
        for (ReplayScene.ShellAt s : scene.shells) {
            for (FwEvent ev : s.shell().events) {
                double te = s.start() + ev.time();
                if (te > t1 || te < t0 - 8 || te > s.cut()) continue;
                scene.me(te, me);
                double dx = ev.x() - me[0], dy = ev.y() - (me[1] + 1.6), dz = ev.z() - me[2];
                double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                double arrive = te + (s.instant() ? 0 : d / FwEvent.SPEED_OF_SOUND);
                if (arrive > t1 || arrive < t0 - 7) continue;
                evs.add(new double[]{arrive, d, dx, dz, me[3]});
                refs.add(ev);
            }
        }
        Integer[] order = new Integer[evs.size()];
        for (int i = 0; i < order.length; i++) order[i] = i;
        java.util.Arrays.sort(order, (a, b) -> Double.compare(evs.get(a)[0], evs.get(b)[0]));
        for (int i : order) play(refs.get(i), evs.get(i));
    }

    private void play(FwEvent ev, double[] at) {
        double arrive = at[0], d = at[1];
        // 게임처럼 아주 짧은 사이에 너무 많이 겹치면 덜 중요한 것부터 뺀다
        long ms = (long) (arrive * 1000);
        if (ms - windowStart > 120) {
            windowStart = ms;
            windowCount = 0;
        }
        boolean important = ev.kind() == FwEvent.Kind.BURST || ev.kind() == FwEvent.Kind.SALUTE;
        if (windowCount >= (important ? 9 : 4)) return;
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
        if (vol < 0.03f) return;
        float pitch = ev.pitch() * (ev.kind() == FwEvent.Kind.BURST && d > 260 ? 0.93f : 1f);
        long seed = FwRandom.seed(Double.doubleToLongBits(ev.time()), Double.doubleToLongBits(ev.x() + ev.z()));
        Pcm pcm = load(sound, RandomSource.create(seed));
        if (pcm == null) return;
        // 게임은 이 소리를 그 방향 10블록 자리에 놓고(그만큼 선형 감쇠), 한 소리의 크기를 1 로 자른다
        float g = Math.min(1f, vol) * (float) Math.max(0, 1 - Math.min(d, 10.0) / pcm.att);
        add(pcm, arrive, g, Math.max(0.5f, Math.min(2f, pitch)), pan(at[2], at[3], at[4]), false, 0);
    }

    /** 좌우: 기록한 내 머리 방향 기준 (양 끝까지는 보내지 않는다). */
    private static double pan(double dx, double dz, double yawDeg) {
        double yaw = Math.toRadians(yawDeg);
        double rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        double l = Math.sqrt(dx * dx + dz * dz);
        return l < 1e-6 ? 0 : 0.65 * (dx * rx + dz * rz) / l;
    }

    // ------------------------------------------------------------------ 스파클러

    private void sparklers() {
        Pcm loop = load(ModSounds.FW_SPARKLER_LOOP, RandomSource.create(7));
        double step = 0.05;
        double[] q = new double[4];
        for (ReplayScene.Puppet p : scene.puppets) {
            if (!p.track.player) continue;
            long lastLit = 0;
            boolean wasBurning = false;
            for (double t = t0; t < t1; t += step) {
                ItemStack[] eq = p.track.equipmentAt(scene.rec.tickAt(t));
                long lit = 0;
                if (eq != null) for (int i = 0; i < Math.min(2, eq.length); i++) lit = Math.max(lit, Sparkler.litAt(eq[i]));
                long ms = (long) (t * 1000);
                boolean burning = lit != 0 && ms >= lit && ms - lit < Sparkler.BURN_MS;
                if (lit != 0 && lit != lastLit && lit / 1000.0 >= t0 && lit / 1000.0 < t1) {
                    Pcm light = load(ModSounds.FW_SPARKLER_LIGHT, RandomSource.create(lit));
                    scene.where(p, lit / 1000.0, q);
                    if (light != null) add(light, lit / 1000.0, gain(q, lit / 1000.0) * 0.9f, 1f, 0, false, 0);
                }
                lastLit = lit;
                if (wasBurning && !burning) {
                    Pcm outS = load(ModSounds.FW_SPARKLER_OUT, RandomSource.create(7));
                    scene.where(p, t, q);
                    if (outS != null) add(outS, t, gain(q, t) * 0.7f, 1f, 0, false, 0);
                }
                wasBurning = burning;
                if (!burning || loop == null) continue;
                scene.where(p, t, q);
                float g = gain(q, t) * 0.75f;
                scene.where(p, t + step, q);
                float g2 = gain(q, t + step) * 0.75f;
                if (g <= 0.005f && g2 <= 0.005f) continue;
                add(loop, t, g, g2, 1f, 0, true, step);
            }
        }
    }

    /** 게임처럼 12블록에서 0 이 되는 선형 감쇠. */
    private float gain(double[] q, double t) {
        scene.me(t, me);
        double dx = q[0] - me[0], dy = q[1] - me[1], dz = q[2] - me[2];
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return (float) Math.max(0, 1 - d / 12.0);
    }

    // ------------------------------------------------------------------ 음악

    /** 음악 쇼의 곡: 그때 들렸던 그대로 (머리 기준 스테레오, 멈춘 쇼는 멈춘 때까지). 불꽃 소리보다 조금 작게. */
    private void music() {
        if (!dev.newyear.countdown.client.ClientConfig.get().fireworksMusic) return;
        int n = out.length / 2;
        for (dev.newyear.countdown.client.fireworks.FireworksClient.ShowRec s : scene.shows) {
            dev.newyear.countdown.client.fireworks.MusicClient.Track track = dev.newyear.countdown.client.fireworks.MusicClient.trackFor(s);
            if (track == null) continue;
            float[] pcm;
            try {
                pcm = track.read(t0, n, SR);
            } catch (java.io.IOException e) {
                continue;
            }
            double cut = s.cutSec();
            int end = (int) Math.min(n, Math.max(0, Math.floor((cut - t0) * SR)));
            for (int i = 0; i < end; i++) {
                // 멈춘 순간 딸깍 소리가 나지 않게 끝 30 ms 를 줄인다
                float g = 0.6f * (float) Math.min(1, (end - i) / (0.03 * SR));
                out[i * 2] += pcm[i * 2] * g;
                out[i * 2 + 1] += pcm[i * 2 + 1] * g;
            }
        }
    }

    // ------------------------------------------------------------------ 섞기

    /** pcm 을 시각 at(초)부터 더한다. loop 이면 그 시각의 자리부터 len 초만큼만 (되풀이 소리 조각). */
    private void add(Pcm pcm, double at, float vol, float pitch, double pan, boolean loop, double len) {
        add(pcm, at, vol, vol, pitch, pan, loop, len);
    }

    /** vol 에서 vol2 로 고르게 바뀌며 더한다 (조각마다 크기가 계단처럼 튀지 않게). */
    private void add(Pcm pcm, double at, float vol, float vol2, float pitch, double pan, boolean loop, double len) {
        double pl = Math.cos((pan + 1) * Math.PI / 4), pr = Math.sin((pan + 1) * Math.PI / 4);
        double stepSrc = pitch * pcm.rate / (double) SR;
        int n = pcm.mono.length;
        long first = (long) Math.floor((at - t0) * SR);
        long count = loop ? (long) Math.ceil(len * SR) : (long) Math.ceil(n / stepSrc);
        double srcPos = loop ? ((at - t0) * SR * stepSrc) % n : 0;
        for (long i = 0; i < count; i++) {
            long o = first + i;
            double sp = srcPos + i * stepSrc;
            if (loop) sp %= n;
            int s0 = (int) sp;
            if (s0 >= n - 1 && !loop) break;
            if (o < 0) continue;
            if (o * 2 + 1 >= out.length) break;
            float f = (float) (sp - s0);
            float a = pcm.mono[s0], b = pcm.mono[(s0 + 1) % n];
            float v = a + (b - a) * f;
            double g = vol + (vol2 - vol) * (i / (double) count);
            out[(int) o * 2] += (float) (v * g * pl);
            out[(int) o * 2 + 1] += (float) (v * g * pr);
        }
    }

    /** 가장 큰 곳이 -1 dBFS 쯤 되게 맞추고, 드물게 튀는 꼭대기는 부드럽게 누른다. */
    private void master() {
        float[] mags = new float[out.length / 16 + 1];
        int k = 0;
        for (int i = 0; i < out.length; i += 16) mags[k++] = Math.abs(out[i]);
        java.util.Arrays.sort(mags, 0, k);
        float ref = k == 0 ? 0 : mags[Math.min(k - 1, (int) (k * 0.9995))];
        if (ref < 1e-6f) return;
        float g = Math.min(2.5f, 0.8f / ref);   // 멀리서 작게 들린 소리를 억지로 키우지는 않는다
        for (int i = 0; i < out.length; i++) out[i] = (float) (Math.tanh(out[i] * g * 1.1) / Math.tanh(1.1) * 0.89);
    }

    private Pcm load(SoundEvent event, RandomSource rng) {
        Minecraft mc = Minecraft.getInstance();
        WeighedSoundEvents ws = mc.getSoundManager().getSoundEvent(event.location());
        if (ws == null) return null;
        Sound s = ws.getSound(rng);
        if (s == null) return null;
        Identifier path = s.getPath();
        Pcm got = cache.get(path);
        if (got != null) return got;
        try (InputStream in = mc.getResourceManager().open(path); JOrbisAudioStream st = new JOrbisAudioStream(in)) {
            int ch = Math.max(1, st.getFormat().getChannels());
            int rate = (int) st.getFormat().getSampleRate();
            FloatArrayList all = new FloatArrayList();
            while (st.readChunk(all::add)) {
                // 끝까지 읽는다
            }
            float[] mono = new float[all.size() / ch];
            for (int i = 0; i < mono.length; i++) {
                float sum = 0;
                for (int c = 0; c < ch; c++) sum += all.getFloat(i * ch + c);
                mono[i] = sum / ch;
            }
            got = new Pcm(mono, rate, Math.max(1, s.getAttenuationDistance()));
        } catch (IOException | RuntimeException e) {
            got = null;
        }
        if (got != null) cache.put(path, got);
        return got;
    }
}
