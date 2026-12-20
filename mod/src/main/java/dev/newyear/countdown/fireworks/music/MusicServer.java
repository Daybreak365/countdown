package dev.newyear.countdown.fireworks.music;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.newyear.countdown.NewYearCountdown;
import dev.newyear.countdown.fireworks.FireworksConfig;
import dev.newyear.countdown.fireworks.FireworksServer;
import dev.newyear.countdown.fireworks.ShowScript;
import dev.newyear.countdown.fireworks.Site;
import java.io.IOException;
import java.lang.ref.SoftReference;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * 음악 불꽃 쇼 서버 쪽.
 *
 * <ol>
 * <li>{@code /fireworks music <유튜브 링크>}: 곡을 받고(yt-dlp → OGG), 박자를 분석해 대본 music-&lt;영상ID&gt;.json 을 만든다
 *     (이미 있으면 그 대본을 쓴다: 손으로 고친 것을 지키려고).</li>
 * <li>모두에게 곡을 나눠 준다: 클라이언트가 캐시에 없으면 달라고 하고, 서버는 32 KB 조각을 틱마다 조금씩 보낸다.</li>
 * <li>모두 받았거나 기다릴 만큼 기다렸으면(musicWaitSeconds) 3초 뒤(하늘이 밤으로 바뀌는 중이면 그 뒤) 쇼를 시작한다.
 *     늦게 받은 사람은 받는 대로 지금 자리부터 듣는다.</li>
 * </ol>
 * 대본에 "music" 이 있으면 {@code /fireworks show}, 자정 쇼도 같은 길로 곡을 붙인다.
 */
public final class MusicServer {
    private MusicServer() {}

    private static final long LEAD_MS = 3000;
    /** 한 사람에게 한 틱에 보내는 조각 수 / 서버 전체 한 틱 상한 (32 KB 조각). */
    private static final int PER_PLAYER = 4, PER_TICK = 10;

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "newyearcountdown-music");
        t.setDaemon(true);
        return t;
    });
    private static Future<?> job;
    private static volatile String jobWhat = "";
    private static MinecraftServer server;

    /** sha1 → 곡. */
    private static final Map<String, MusicLibrary.Track> TRACKS = new ConcurrentHashMap<>();
    private static final Map<String, SoftReference<byte[]>> BYTES = new HashMap<>();
    private static final Map<UUID, Transfer> SENDING = new LinkedHashMap<>();
    private static final Map<String, Set<UUID>> READY = new HashMap<>();
    private static final Set<String> PREFETCHING = ConcurrentHashMap.newKeySet();
    private static final Map<String, Long> PREFETCH_FAILED = new ConcurrentHashMap<>();
    private static Pending pending;

    private static final class Transfer {
        final MusicLibrary.Track track;
        int offset;

        Transfer(MusicLibrary.Track track, int offset) {
            this.track = track;
            this.offset = offset;
        }
    }

    private record Pending(FireworksServer.Script script, MusicLibrary.Track track, String dim, Site site, long since, long deadline,
                           CommandSourceStack src, double delay) {}

    public static void init() {
        MusicPackets.register();
        ServerPlayNetworking.registerGlobalReceiver(MusicPackets.WantC2S.ID, (p, ctx) -> want(ctx.player(), p));
        ServerPlayNetworking.registerGlobalReceiver(MusicPackets.ReadyC2S.ID, (p, ctx) ->
                READY.computeIfAbsent(p.hash(), k -> new HashSet<>()).add(ctx.player().getUUID()));
        ServerPlayConnectionEvents.JOIN.register((h, sender, s) -> {
            // 시작을 기다리는 곡은 새로 온 사람도 미리 받는다
            if (pending != null) ServerPlayNetworking.send(h.player, preload(pending.track));
        });
        ServerPlayConnectionEvents.DISCONNECT.register((h, s) -> {
            UUID id = h.player.getUUID();
            SENDING.remove(id);
            for (Set<UUID> set : READY.values()) set.remove(id);
        });
        ServerLifecycleEvents.SERVER_STARTED.register(s -> server = s);
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            cancelJob();
            server = null;
            pending = null;
            SENDING.clear();
            READY.clear();
            TRACKS.clear();
            BYTES.clear();
        });
        ServerTickEvents.END_SERVER_TICK.register(MusicServer::tick);
    }

    // ------------------------------------------------------------------ 쇼와 곡

    /** 쇼에 붙은 곡을 알리는 패킷. */
    public static MusicPackets.MusicS2C packet(int showId, ShowScript show, MusicLibrary.Track t) {
        double start = show.music != null ? show.music.start() : 0;
        return new MusicPackets.MusicS2C(showId, t.hash(), t.size(), t.title(), start, t.duration());
    }

    private static MusicPackets.MusicS2C preload(MusicLibrary.Track t) {
        return new MusicPackets.MusicS2C(0, t.hash(), t.size(), t.title(), 0, t.duration());
    }

    /**
     * 받아 둔 곡 (자정 쇼처럼 곧바로 붙여야 할 때). 없으면 뒤에서 받기 시작하고 null — 다음에 다시 물어보면 된다.
     */
    public static MusicLibrary.Track trackNow(ShowScript.Music m) {
        MusicLibrary.Track t = MusicLibrary.cached(m.videoId());
        if (t != null) {
            TRACKS.put(t.hash(), t);
            return t;
        }
        prefetch(m);
        return null;
    }

    /** 곡을 뒤에서 미리 받아 둔다 (자정 쇼를 정할 때, 서버가 켜질 때). 실패하면 1분 동안은 다시 해 보지 않는다. */
    public static void prefetch(ShowScript.Music m) {
        Long failed = PREFETCH_FAILED.get(m.videoId());
        if (failed != null && System.currentTimeMillis() - failed < 60_000) return;
        if (MusicLibrary.cached(m.videoId()) != null || !PREFETCHING.add(m.videoId())) return;
        WORKER.submit(() -> {
            try {
                MusicLibrary.Track t = MusicLibrary.fetch(m.videoId(), s -> {}, p -> {});
                TRACKS.put(t.hash(), t);
                PREFETCH_FAILED.remove(m.videoId());
                NewYearCountdown.LOGGER.info("[불꽃 음악] 미리 받음: {}", t.title());
            } catch (Exception e) {
                PREFETCH_FAILED.put(m.videoId(), System.currentTimeMillis());
                NewYearCountdown.LOGGER.warn("[불꽃 음악] 미리 받지 못했습니다 ({}): {}", m.url(), e.getMessage());
            } finally {
                PREFETCHING.remove(m.videoId());
            }
        });
    }

    /** {@code /fireworks show} 로 음악이 붙은 대본을 틀 때: 곡을 챙겨 나눠 준 뒤 시작한다. */
    public static int playScript(CommandContext<CommandSourceStack> c, FireworksServer.Script sc, double delay) {
        CommandSourceStack src = c.getSource();
        if (busy()) return fail(src, "이미 음악을 준비하는 중입니다. 멈추려면 /fireworks music cancel");
        String[] dim = new String[1];
        Site site = FireworksServer.siteOrInFront(src, dim);
        if (site == null) return fail(src, "발사장이 없습니다. /fireworks site set");
        ShowScript.Music m = sc.show().music;
        say(src, "♪ '" + sc.name() + "' 의 음악을 챙기는 중…");
        startJob("'" + sc.name() + "' 준비", () -> {
            MusicLibrary.Track t = MusicLibrary.fetch(m.videoId(), s -> say(src, "♪ " + s), p -> progress(src, p));
            onServer(() -> begin(src, sc, t, dim[0], site, delay));
        }, src);
        return 1;
    }

    // ------------------------------------------------------------------ 명령어

    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("music")
                .executes(MusicServer::status)
                .then(Commands.literal("cancel").executes(c -> {
                    boolean any = cancelJob() | cancelPending();
                    c.getSource().sendSuccess(() -> Component.literal(any ? "[불꽃] ♪ 음악 준비를 멈췄습니다." : "[불꽃] ♪ 준비 중인 음악이 없습니다."), true);
                    return any ? 1 : 0;
                }))
                .then(Commands.literal("new")
                        .then(Commands.argument("link", StringArgumentType.greedyString()).executes(c -> music(c, true))))
                .then(Commands.argument("link", StringArgumentType.greedyString()).executes(c -> music(c, false)));
    }

    private static int music(CommandContext<CommandSourceStack> c, boolean remake) {
        CommandSourceStack src = c.getSource();
        // 링크 뒤에 붙인 말은 피날레에 터뜨릴 글자(또는 images 폴더의 그림 파일 이름)
        String raw = StringArgumentType.getString(c, "link").trim();
        int sp = raw.indexOf(' ');
        String link = sp < 0 ? raw : raw.substring(0, sp);
        String message = sp < 0 ? null : raw.substring(sp + 1).trim();
        if (message != null && message.isEmpty()) message = null;
        String fMessage = message;
        String id = YouTube.videoId(link);
        if (id == null) return fail(src, "유튜브·유튜브 뮤직의 곡 링크를 주세요 (재생목록이 아니라 곡 하나). 예: /fireworks music https://youtu.be/…");
        if (busy()) return fail(src, "이미 음악을 준비하는 중입니다. 멈추려면 /fireworks music cancel");
        String[] dim = new String[1];
        Site site = FireworksServer.siteOrInFront(src, dim);
        if (site == null) return fail(src, "발사장이 없습니다. /fireworks site set");
        String url = link.contains("music.youtube.com") ? "https://music.youtube.com/watch?v=" + id : YouTube.watchUrl(id);
        String name = "music-" + id.toLowerCase(Locale.ROOT);
        say(src, "♪ 준비를 시작합니다 (" + id + ")");
        startJob(name, () -> {
            MusicLibrary.Track t = MusicLibrary.fetch(id, s -> say(src, "♪ " + s), p -> progress(src, p));
            Path file = FireworksConfig.scriptDir().resolve(name + ".json");
            boolean reuse = false;
            if (!remake && Files.isRegularFile(file)) {
                try {
                    String text = Files.readString(file, StandardCharsets.UTF_8);
                    ShowScript old = ShowScript.parse(text);
                    if (old.music != null && old.music.videoId().equals(id)) {
                        // 손대지 않은 옛 판 자동 대본은 새 생성기로 다시 짠다. 고친 것은 그대로 쓴다
                        switch (Choreographer.check(text)) {
                            case CURRENT, EDITED -> reuse = true;
                            case OUTDATED -> say(src, "♪ 대본 생성기가 새로워져 " + name + " 을 다시 짭니다");
                            case OUTDATED_UNKNOWN -> {
                                Files.copy(file, file.resolveSibling(name + ".json.bak"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                                say(src, "♪ 대본 생성기가 새로워져 " + name + " 을 다시 짭니다 (예전 대본은 " + name + ".json.bak)");
                            }
                        }
                    }
                } catch (ShowScript.ScriptException | RuntimeException e) {
                    say(src, "♪ 저장된 " + name + ".json 에 오류가 있어 새로 짭니다: " + e.getMessage());
                }
            }
            if (reuse) {
                say(src, "♪ 저장해 둔 대본 " + name + " 을 씁니다 (새로 짜려면 /fireworks music new <링크>)");
            } else {
                say(src, "♪ '" + t.title() + "' 의 박자를 분석하는 중…");
                long t0 = System.nanoTime();
                float[] pcm = MusicLibrary.decodeMono(t);
                MusicAnalysis a = MusicAnalysis.analyze(pcm);
                Choreographer.Result r = Choreographer.compose(a, name, t.title(), url, id.hashCode());
                Files.createDirectories(file.getParent());
                Files.writeString(file, r.json(), StandardCharsets.UTF_8);
                NewYearCountdown.LOGGER.info("[불꽃 음악] {} 분석 {} ms: {}", name, (System.nanoTime() - t0) / 1_000_000, r.summary());
                say(src, "♪ 대본 " + name + " 을 만들었습니다: " + r.summary());
            }
            onServer(() -> {
                FireworksServer.reload(null);
                FireworksServer.Script sc = FireworksServer.script(name);
                if (sc == null) {
                    fail(src, "만든 대본을 읽지 못했습니다 (" + name + ".json, 서버 로그 참고)");
                    return;
                }
                if (fMessage != null) {
                    FireworksServer.Script withMsg = withMessage(sc, fMessage);
                    if (withMsg == null) say(src, "♪ 피날레 글자 '" + fMessage + "' 을 만들지 못해 빼고 시작합니다");
                    else {
                        sc = withMsg;
                        say(src, "♪ 피날레에 '" + fMessage + "' 을 터뜨립니다");
                    }
                }
                begin(src, sc, t, dim[0], site, 0);
            });
        }, src);
        return 1;
    }

    /** 피날레 글자·그림의 높이와 크기 (포메이션의 가장 높은 층 TOP 176 위). */
    static final double MESSAGE_H = 200, MESSAGE_SIZE = 58;

    /**
     * 피날레(금빛 왕관이 터지는 순간)에 글자나 그림 한 발을 더한 대본. message 가 images 폴더의 그림 파일 이름이면 그림, 아니면 글자.
     * 저장한 대본은 그대로 두고 이번 쇼에만 더한다. 만들지 못하면 null.
     */
    static FireworksServer.Script withMessage(FireworksServer.Script sc, String message) {
        try {
            com.google.gson.JsonObject root = com.google.gson.JsonParser.parseString(sc.json()).getAsJsonObject();
            com.google.gson.JsonObject cue = new com.google.gson.JsonObject();
            cue.addProperty("t", finaleTime(sc.show()));
            cue.addProperty("type", "shape");
            boolean file = message.matches("(?i)[^/\\\\]+\\.(png|jpe?g|gif|bmp)") && Files.isRegularFile(FireworksServer.imageDir().resolve(message));
            cue.addProperty(file ? "image" : "text", message);
            cue.addProperty("h", MESSAGE_H);
            cue.addProperty("z", 6);
            if (!file) {
                cue.addProperty("size", MESSAGE_SIZE);
                cue.addProperty("color", "gold");
                cue.addProperty("color2", "white");
            }
            cue.addProperty("intensity", 1.35);
            root.getAsJsonArray("cues").add(cue);
            java.util.List<String> notes = new java.util.ArrayList<>();
            String json = FireworksServer.bake(root.toString(), notes);
            if (!notes.isEmpty()) return null;
            return new FireworksServer.Script(sc.name(), json, ShowScript.parse(json));
        } catch (ShowScript.ScriptException | RuntimeException e) {
            NewYearCountdown.LOGGER.warn("[불꽃 음악] 피날레 글자를 넣지 못했습니다: {}", e.toString());
            return null;
        }
    }

    /** 피날레 시각: 꼬리 단 가무로(왕관)가 가장 많이 함께 터지는 때. 없으면 마지막 불꽃의 85% 지점. */
    static double finaleTime(ShowScript show) {
        Map<Double, Integer> crowns = new HashMap<>();
        for (dev.newyear.countdown.fireworks.Cue c : show.cues) {
            if (c.type == dev.newyear.countdown.fireworks.ShellType.KAMURO && c.tail) crowns.merge(Math.round(c.t * 100) / 100.0, 1, Integer::sum);
        }
        double best = -1;
        int most = 2;
        for (Map.Entry<Double, Integer> e : crowns.entrySet()) {
            if (e.getValue() > most || (e.getValue() == most && e.getKey() > best && best >= 0)) {
                most = e.getValue();
                best = e.getKey();
            }
        }
        if (best >= 0) return best;
        double last = 0;
        for (dev.newyear.countdown.fireworks.Cue c : show.cues) last = Math.max(last, c.t);
        return Math.max(5, last * 0.85);
    }

    private static int status(CommandContext<CommandSourceStack> c) {
        CommandSourceStack src = c.getSource();
        if (busy()) say(src, "♪ 준비 중: " + jobWhat);
        if (pending != null) {
            int[] n = readyCount(pending.track);
            say(src, String.format(Locale.ROOT, "♪ '%s' 시작을 기다리는 중: %d/%d명 받음", pending.track.title(), n[0], n[1]));
        }
        int shows = 0;
        for (FireworksServer.Active a : FireworksServer.activeShows()) {
            if (a.music() == null) continue;
            shows++;
            say(src, String.format(Locale.ROOT, "♪ #%d '%s' — %s", a.id(), a.name(), a.music().title()));
        }
        if (!busy() && pending == null && shows == 0) {
            say(src, "♪ /fireworks music <유튜브 링크> [피날레 글자]: 곡에 맞춰 불꽃을 쏩니다. 링크 뒤에 글자(한글 가능)나 images 폴더의 그림 파일 이름을 쓰면 피날레에 터뜨립니다. 받은 곡은 config/newyearcountdown-fireworks/music/ 에 남습니다.");
        }
        return 1;
    }

    // ------------------------------------------------------------------ 시작

    /** 곡을 모두에게 나눠 주고, 다 받으면(또는 기다릴 만큼 기다리면) 쇼를 시작한다. 서버 스레드에서. */
    private static void begin(CommandSourceStack src, FireworksServer.Script sc, MusicLibrary.Track t, String dim, Site site, double delay) {
        if (server == null) return;
        TRACKS.put(t.hash(), t);
        long now = System.currentTimeMillis();
        long wait = (long) (Math.max(0, FireworksConfig.get().musicWaitSeconds) * 1000);
        pending = new Pending(sc, t, dim, site, now, now + wait, src, delay);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) ServerPlayNetworking.send(p, preload(t));
        FireworksServer.nightNow();
        say(src, "♪ 모두에게 음악을 보내는 중… (" + server.getPlayerList().getPlayerCount() + "명)");
    }

    private static void launch(Pending p) {
        long now = System.currentTimeMillis();
        long at = Math.max(now + LEAD_MS + (long) (p.delay * 1000), FireworksServer.nightEndMs() + 1000);
        ShowScript show = p.script.show();
        double earliest = Math.min(0, show.firstLaunch());
        if (show.music != null) earliest = Math.min(earliest, show.music.start());
        long startMs = at - (long) (earliest * 1000);
        FireworksServer.Active a = FireworksServer.start(p.script, startMs, p.dim, p.site, "music", p.track);
        int[] n = readyCount(p.track);
        if (n[0] < n[1]) say(p.src, "♪ " + (n[1] - n[0]) + "명은 아직 받는 중이라 받는 대로 이어 듣습니다.");
        if (server != null) {
            server.getPlayerList().broadcastSystemMessage(Component.literal("[불꽃] ♪ " + p.track.title() + " — 불꽃놀이를 시작합니다!")
                    .withStyle(ChatFormatting.GOLD), false);
        }
        NewYearCountdown.LOGGER.info("[불꽃 음악] '{}' 시작 (#{}, {}발)", p.track.title(), a.id(), show.cues.size());
    }

    /** {받은 사람, 지금 있는 사람}. */
    private static int[] readyCount(MusicLibrary.Track t) {
        if (server == null) return new int[]{0, 0};
        Set<UUID> ready = READY.getOrDefault(t.hash(), Set.of());
        int got = 0, all = 0;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            all++;
            if (ready.contains(p.getUUID())) got++;
        }
        return new int[]{got, all};
    }

    /** 시작을 기다리던 곡을 버린다 (/fireworks stop, /fireworks music cancel). */
    public static boolean cancelPending() {
        boolean had = pending != null;
        pending = null;
        return had;
    }

    // ------------------------------------------------------------------ 보내기

    private static void want(ServerPlayer p, MusicPackets.WantC2S w) {
        MusicLibrary.Track t = TRACKS.get(w.hash());
        if (t == null) return;
        SENDING.put(p.getUUID(), new Transfer(t, Math.max(0, Math.min(t.size(), w.from()))));
    }

    private static void tick(MinecraftServer s) {
        if (!SENDING.isEmpty()) pump(s);
        if (pending != null) {
            long now = System.currentTimeMillis();
            int[] n = readyCount(pending.track);
            if ((n[1] > 0 && n[0] >= n[1]) || now >= pending.deadline || n[1] == 0) {
                Pending p = pending;
                pending = null;
                launch(p);
            } else if (s.getTickCount() % 100 == 0) {
                say(pending.src, String.format(Locale.ROOT, "♪ %d/%d명 받음…", n[0], n[1]));
            }
        }
    }

    private static void pump(MinecraftServer s) {
        int budget = PER_TICK;
        for (Iterator<Map.Entry<UUID, Transfer>> it = SENDING.entrySet().iterator(); it.hasNext() && budget > 0; ) {
            Map.Entry<UUID, Transfer> e = it.next();
            ServerPlayer p = s.getPlayerList().getPlayer(e.getKey());
            Transfer tr = e.getValue();
            byte[] data = bytes(tr.track);
            if (p == null || data == null) {
                it.remove();
                continue;
            }
            for (int k = 0; k < PER_PLAYER && budget > 0 && tr.offset < data.length; k++, budget--) {
                int n = Math.min(MusicPackets.CHUNK, data.length - tr.offset);
                ServerPlayNetworking.send(p, new MusicPackets.ChunkS2C(tr.track.hash(), tr.offset, Arrays.copyOfRange(data, tr.offset, tr.offset + n)));
                tr.offset += n;
            }
            if (tr.offset >= data.length) it.remove();
        }
        // 다음 틱에는 다른 사람부터 (한 사람이 상한을 다 쓰지 않게)
        if (SENDING.size() > 1) {
            Map.Entry<UUID, Transfer> first = SENDING.entrySet().iterator().next();
            SENDING.remove(first.getKey());
            SENDING.put(first.getKey(), first.getValue());
        }
    }

    private static byte[] bytes(MusicLibrary.Track t) {
        SoftReference<byte[]> ref = BYTES.get(t.hash());
        byte[] b = ref == null ? null : ref.get();
        if (b != null) return b;
        try {
            b = Files.readAllBytes(t.ogg());
        } catch (IOException e) {
            NewYearCountdown.LOGGER.warn("[불꽃 음악] 곡 파일을 읽지 못했습니다: {}", e.toString());
            return null;
        }
        if (b.length != t.size()) return null;
        BYTES.put(t.hash(), new SoftReference<>(b));
        return b;
    }

    // ------------------------------------------------------------------ 작업 스레드

    private interface Job {
        void run() throws Exception;
    }

    private static boolean busy() {
        return job != null && !job.isDone();
    }

    private static void startJob(String what, Job body, CommandSourceStack src) {
        jobWhat = what;
        job = WORKER.submit(() -> {
            try {
                body.run();
            } catch (InterruptedException e) {
                say(src, "♪ 멈췄습니다.");
            } catch (IllegalArgumentException | IOException e) {
                if (Thread.currentThread().isInterrupted() || "취소됨".equals(e.getMessage())) say(src, "♪ 멈췄습니다.");
                else fail(src, e.getMessage());
            } catch (Exception e) {
                NewYearCountdown.LOGGER.warn("[불꽃 음악] 준비 실패", e);
                fail(src, "준비하지 못했습니다: " + e);
            }
        });
    }

    private static boolean cancelJob() {
        if (!busy()) return false;
        job.cancel(true);
        return true;
    }

    private static void onServer(Runnable r) {
        MinecraftServer s = server;
        if (s != null) s.execute(r);
    }

    private static void say(CommandSourceStack src, String msg) {
        onServer(() -> src.sendSuccess(() -> Component.literal("[불꽃] " + msg).withStyle(ChatFormatting.GOLD), false));
    }

    private static int fail(CommandSourceStack src, String msg) {
        onServer(() -> src.sendFailure(Component.literal("[불꽃] ♪ " + msg)));
        return 0;
    }

    private static long lastProgressMs;

    private static void progress(CommandSourceStack src, double p) {
        long now = System.currentTimeMillis();
        if (now - lastProgressMs < 400 && p < 1) return;
        lastProgressMs = now;
        onServer(() -> {
            ServerPlayer pl = src.getPlayer();
            if (pl != null) pl.sendOverlayMessage(Component.literal(String.format(Locale.ROOT, "♪ 음악 받는 중 %d%%", Math.round(p * 100))).withStyle(ChatFormatting.GOLD));
        });
    }
}
