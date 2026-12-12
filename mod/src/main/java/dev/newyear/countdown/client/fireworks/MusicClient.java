package dev.newyear.countdown.client.fireworks;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.NewYearCountdown;
import dev.newyear.countdown.client.ClientConfig;
import dev.newyear.countdown.client.ClientCountdown;
import dev.newyear.countdown.fireworks.music.MusicPackets;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.sound.v1.FabricSoundInstance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * 불꽃 쇼의 음악 (클라이언트). 서버가 알려 준 곡을 받아(sha1 로 캐시) PCM 으로 풀어 두고,
 * 쇼 시계에 맞춰 '음반' 소리 갈래로 튼다. 곡의 자리는 늘 (지금 서버 시각 − 쇼 시작 − 곡 시작)이라
 * 늦게 들어와도, 일시정지했다 돌아와도, 소리가 끊겼다 다시 틀어도 불꽃과 맞는다.
 * 곡이 나오는 동안에는 바닐라 배경음악을 쉰다.
 */
public final class MusicClient {
    private MusicClient() {}

    private static final Identifier SOUND = ModReg.id("fw_music");
    private static final int KEEP_OGG = 10, KEEP_PCM = 3;

    record Info(int showId, String hash, int size, String title, double start, double duration) {}

    private static final class Download {
        final String hash;
        final byte[] data;
        int got;

        Download(String hash, int size) {
            this.hash = hash;
            this.data = new byte[size];
        }
    }

    /** showId → 곡 (영상 만들기용으로 끝난 쇼도 10분 남긴다). */
    private static final Map<Integer, Info> BY_SHOW = new HashMap<>();
    private static final Map<Integer, Long> SEEN_MS = new HashMap<>();
    private static final Map<String, Download> DOWNLOADS = new HashMap<>();
    private static final Map<String, MusicPcm> PCM = new HashMap<>();
    private static final Set<String> DECODING = new HashSet<>();
    private static final Set<String> TOLD_READY = new HashSet<>();
    private static final Set<Integer> ANNOUNCED = new HashSet<>();
    private static final ExecutorService DECODER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "newyearcountdown-music-decode");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });

    private static Playing current;
    private static boolean wasPaused;
    private static long lastNotice, lastStart;

    private record Playing(Info info, long startMs, Sound sound) {}

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(MusicPackets.MusicS2C.ID, (p, ctx) -> onMusic(p));
        ClientPlayNetworking.registerGlobalReceiver(MusicPackets.ChunkS2C.ID, (p, ctx) -> onChunk(p));
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> {
            stop(true);
            BY_SHOW.clear();
            SEEN_MS.clear();
            DOWNLOADS.clear();
            TOLD_READY.clear();
            ANNOUNCED.clear();
        });
        ClientTickEvents.END_CLIENT_TICK.register(MusicClient::tick);
        DECODER.submit(MusicClient::trimCache);
    }

    private static Path dir() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("newyearcountdown-music");
    }

    // ------------------------------------------------------------------ 받기

    private static void onMusic(MusicPackets.MusicS2C p) {
        if (p.size() <= 0 || p.size() > MusicPackets.MAX_SIZE || !p.hash().matches("[0-9a-f]{40}")) return;
        Info info = new Info(p.showId(), p.hash(), p.size(), p.title(), p.start(), p.duration());
        if (p.showId() != 0) {
            BY_SHOW.put(p.showId(), info);
            SEEN_MS.put(p.showId(), System.currentTimeMillis());
        }
        prepare(info);
    }

    /** 곡을 틀 수 있게 한다: 풀어 둔 것 → 받아 둔 OGG 풀기 → 서버에 달라고 하기. */
    private static void prepare(Info info) {
        String h = info.hash();
        if (PCM.containsKey(h)) {
            tellReady(h);
            return;
        }
        if (DECODING.contains(h) || DOWNLOADS.containsKey(h)) return;
        Path ogg = dir().resolve(h + ".ogg"), pcm = dir().resolve(h + ".pcm");
        MusicPcm have = MusicPcm.open(pcm);
        if (have != null && Files.isRegularFile(ogg)) {
            touch(ogg);
            touch(pcm);
            PCM.put(h, have);
            tellReady(h);
            return;
        }
        try {
            if (Files.isRegularFile(ogg) && Files.size(ogg) == info.size()) {
                decode(h);
                return;
            }
        } catch (IOException ignored) {
            // 다시 받는다
        }
        DOWNLOADS.put(h, new Download(h, info.size()));
        ClientPlayNetworking.send(new MusicPackets.WantC2S(h, 0));
    }

    private static void onChunk(MusicPackets.ChunkS2C p) {
        Download d = DOWNLOADS.get(p.hash());
        if (d == null || p.offset() != d.got || p.offset() + p.data().length > d.data.length) return;
        System.arraycopy(p.data(), 0, d.data, d.got, p.data().length);
        d.got += p.data().length;
        if (d.got < d.data.length) return;
        DOWNLOADS.remove(d.hash);
        DECODING.add(d.hash);
        DECODER.submit(() -> {
            try {
                MessageDigest md = MessageDigest.getInstance("SHA-1");
                String sha = java.util.HexFormat.of().formatHex(md.digest(d.data));
                if (!sha.equals(d.hash)) throw new IOException("받은 곡이 깨졌습니다");
                Files.createDirectories(dir());
                Path tmp = dir().resolve(d.hash + ".ogg.tmp");
                Files.write(tmp, d.data);
                Files.move(tmp, dir().resolve(d.hash + ".ogg"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                decodeNow(d.hash);
            } catch (Exception e) {
                NewYearCountdown.LOGGER.warn("[불꽃 음악] 곡을 저장하지 못했습니다: {}", e.toString());
                Minecraft.getInstance().execute(() -> DECODING.remove(d.hash));
            }
        });
    }

    private static void decode(String h) {
        DECODING.add(h);
        DECODER.submit(() -> decodeNow(h));
    }

    /** 디코더 스레드에서. */
    private static void decodeNow(String h) {
        MusicPcm m = null;
        try {
            m = MusicPcm.decode(dir().resolve(h + ".ogg"), dir().resolve(h + ".pcm"));
        } catch (Exception e) {
            NewYearCountdown.LOGGER.warn("[불꽃 음악] 곡을 풀지 못했습니다: {}", e.toString());
        }
        MusicPcm done = m;
        Minecraft.getInstance().execute(() -> {
            DECODING.remove(h);
            if (done != null) {
                PCM.put(h, done);
                tellReady(h);
            }
        });
        trimCache();
    }

    private static void tellReady(String h) {
        if (TOLD_READY.add(h) && ClientPlayNetworking.canSend(MusicPackets.ReadyC2S.ID)) ClientPlayNetworking.send(new MusicPackets.ReadyC2S(h));
    }

    /** 오래된 곡부터 지운다 (OGG 10곡, 푼 PCM 3곡). 지금 쓰는 것은 남긴다. */
    private static void trimCache() {
        try {
            Path d = dir();
            if (!Files.isDirectory(d)) return;
            trim(d, ".ogg", KEEP_OGG);
            trim(d, ".pcm", KEEP_PCM);
        } catch (Exception e) {
            NewYearCountdown.LOGGER.debug("[불꽃 음악] 캐시 정리 실패: {}", e.toString());
        }
    }

    private static void trim(Path d, String ext, int keep) throws IOException {
        List<Path> files;
        try (Stream<Path> s = Files.list(d)) {
            files = new ArrayList<>(s.filter(p -> p.getFileName().toString().endsWith(ext)).toList());
        }
        files.sort(Comparator.comparingLong((Path p) -> {
            try {
                return Files.getLastModifiedTime(p).toMillis();
            } catch (IOException e) {
                return 0L;
            }
        }).reversed());
        Playing cur = current;
        for (int i = keep; i < files.size(); i++) {
            Path p = files.get(i);
            String h = p.getFileName().toString().replace(ext, "");
            if (cur != null && cur.info.hash().equals(h)) continue;
            Files.deleteIfExists(p);
        }
    }

    private static void touch(Path p) {
        try {
            Files.setLastModifiedTime(p, FileTime.fromMillis(System.currentTimeMillis()));
        } catch (IOException ignored) {
            // 상관없다
        }
    }

    // ------------------------------------------------------------------ 틀기

    /**
     * 음악 쇼의 불꽃 소리는 거리만큼 늦추지 않는다. 발사장에서 150~250블록이면 소리가 0.4~0.7초(거의 한 박) 늦게 오고
     * 포탄마다 거리가 달라 박 둘레에 흩어진다. 곡에 맞춘 쇼에서는 빛·소리·박이 한 순간에 오게 한다
     * (곡을 끈 사람은 실제처럼 늦게 듣는다).
     */
    public static boolean instantSound(dev.newyear.countdown.fireworks.ShowScript script) {
        return script.music != null && ClientConfig.get().fireworksMusic;
    }

    /** 곡이 나오는 중 (바닐라 배경음악을 쉬게 한다). */
    public static boolean holdsMusic() {
        return current != null;
    }

    private static void tick(Minecraft mc) {
        long nowWall = System.currentTimeMillis();
        SEEN_MS.entrySet().removeIf(e -> {
            boolean old = nowWall - e.getValue() > 600_000 && FireworksClient.liveShow(e.getKey()) == null;
            if (old) BY_SHOW.remove(e.getKey());
            return old;
        });
        if (mc.level == null || mc.player == null) {
            stop(true);
            return;
        }
        // 일시정지하면 소리 엔진이 곡을 멈춘다. 돌아오면 지금 자리에서 다시 튼다 (불꽃은 서버 시계로 계속 흘렀다)
        boolean paused = mc.isPaused();
        if (paused) {
            wasPaused = true;
            return;
        }
        boolean resync = wasPaused;
        wasPaused = false;

        String dim = mc.level.dimension().identifier().toString();
        double now = ClientCountdown.now() / 1000.0;
        Info want = null;
        long wantStart = 0;
        for (Info info : BY_SHOW.values()) {
            FireworksClient.ShowRec r = FireworksClient.liveShow(info.showId());
            if (r == null || !r.dim().equals(dim)) continue;
            double pos = now - r.startMs() / 1000.0 - info.start();
            if (pos < -1.0 || pos > info.duration() - 0.3) continue;
            if (want == null || r.startMs() > wantStart) {
                want = info;
                wantStart = r.startMs();
            }
        }
        if (want == null || !ClientConfig.get().fireworksMusic) {
            stop(false);
            return;
        }
        MusicPcm pcm = PCM.get(want.hash());
        if (pcm == null) {
            prepare(want);
            double pos = now - wantStart / 1000.0 - want.start();
            Download d = DOWNLOADS.get(want.hash());
            if (pos > 0 && d != null && nowWall - lastNotice > 1500) {
                lastNotice = nowWall;
                mc.gui.hud.setOverlayMessage(Component.literal(String.format(java.util.Locale.ROOT, "♪ 음악 받는 중 %d%%", d.got * 100L / Math.max(1, d.data.length))), false);
            }
            stop(false);
            return;
        }
        boolean same = current != null && current.info.showId() == want.showId() && current.startMs == wantStart;
        if (same && !resync && mc.getSoundManager().isActive(current.sound) && !current.sound.isStopped()) return;
        // 틀자마자 꺼지는 일이 되풀이되면(소리 장치 문제 등) 잠깐씩 쉬었다 다시
        if (same && !resync && nowWall - lastStart < 1500) return;
        lastStart = nowWall;
        stop(true);
        Info info = want;
        long startMs = wantStart;
        Sound s = new Sound(pcm, () -> ClientCountdown.now() / 1000.0 - startMs / 1000.0 - info.start());
        current = new Playing(info, startMs, s);
        mc.getSoundManager().play(s);
        if (ANNOUNCED.add(info.showId()) && !info.title().isBlank()) mc.gui.hud.setNowPlaying(Component.literal(info.title()));
    }

    /** 곡을 멈춘다. now 가 아니면 0.4초 동안 줄이며. */
    private static void stop(boolean now) {
        Playing p = current;
        current = null;
        if (p == null) return;
        if (now) Minecraft.getInstance().getSoundManager().stop(p.sound);
        else p.sound.fadeOut();
    }

    // ------------------------------------------------------------------ 영상

    /** 영상 만들기: 그 쇼의 곡(풀어 둔 것이 있으면)과 곡 0초의 시각(초, 에포크). */
    public static Track trackFor(FireworksClient.ShowRec r) {
        Info info = BY_SHOW.get(r.id());
        if (info == null) return null;
        MusicPcm pcm = PCM.get(info.hash());
        if (pcm == null) pcm = MusicPcm.open(dir().resolve(info.hash() + ".pcm"));
        return pcm == null ? null : new Track(pcm, r.startMs() / 1000.0 + info.start());
    }

    public record Track(MusicPcm pcm, double zeroSec) {
        /** t0 초(에포크)부터 n 개 프레임, 48 kHz 등 outRate 로. L R 번갈아. */
        public float[] read(double t0, int n, int outRate) throws IOException {
            return pcm.read(t0 - zeroSec, n, outRate);
        }
    }

    // ------------------------------------------------------------------ 소리

    /** 음반 갈래로, 머리 기준(위치 없음) 스테레오로 트는 곡. */
    private static final class Sound extends AbstractTickableSoundInstance implements FabricSoundInstance {
        private final MusicPcm pcm;
        private final java.util.function.DoubleSupplier pos;
        private float fade = 1;
        private boolean fading;

        Sound(MusicPcm pcm, java.util.function.DoubleSupplier pos) {
            super(SoundEvent.createVariableRangeEvent(SOUND), SoundSource.RECORDS, RandomSource.create(0));
            this.pcm = pcm;
            this.pos = pos;
            this.looping = false;
            this.delay = 0;
            this.volume = 1;
            this.pitch = 1;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.x = this.y = this.z = 0;
        }

        void fadeOut() {
            fading = true;
        }

        @Override
        public void tick() {
            if (fading) {
                fade -= 0.125f;
                if (fade <= 0) {
                    fade = 0;
                    stop();
                }
            }
            volume = fade;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public CompletableFuture<AudioStream> getAudioStream(SoundBufferLibrary loader, Identifier id, boolean looping) {
            try {
                return CompletableFuture.completedFuture(pcm.stream(pos));
            } catch (IOException e) {
                return CompletableFuture.failedFuture(e);
            }
        }
    }
}
