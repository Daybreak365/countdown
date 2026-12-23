package dev.newyear.countdown.fireworks;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import dev.newyear.countdown.CountdownState;
import dev.newyear.countdown.NewYearCountdown;
import dev.newyear.countdown.fireworks.music.MusicLibrary;
import dev.newyear.countdown.fireworks.music.MusicServer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * 불꽃 쇼 서버 쪽: 대본을 읽어 검사하고, 쇼를 시작해 모두에게 알리고, 늦게 온 사람에게도 보낸다.
 * 자정 쇼는 카운트다운 목표 시각에 맞춰 미리(약 2분 전) 보내 두므로 모두의 화면에서 같은 순간에 시작한다.
 * 쇼 전에는 하늘을 밤으로 돌리고 날씨를 맑게 할 수 있다.
 */
public final class FireworksServer {
    private FireworksServer() {}

    /** 자정 쇼를 미리 보내는 시간. */
    private static final long PRESEND_MS = 150_000;

    public record Script(String name, String json, ShowScript show) {}

    /** 진행 중인 쇼. music 은 함께 트는 곡(없으면 null). */
    public record Active(int id, String name, String json, ShowScript show, long startMs, String dim, Site site, long seed, String tag,
                         MusicLibrary.Track music) {
        long endMs() {
            long end = startMs + (long) (show.end() * 1000);
            if (music != null && show.music != null) end = Math.max(end, startMs + (long) ((show.music.start() + music.duration()) * 1000));
            return end;
        }

        FireworksPackets.ShowS2C packet() {
            return new FireworksPackets.ShowS2C(id, json, startMs, dim, site.x(), site.y(), site.z(), site.yaw(), seed);
        }

        /** 이 쇼를 받은 사람에게 보낼 것들 (쇼, 곡). */
        void sendTo(ServerPlayer p) {
            ServerPlayNetworking.send(p, packet());
            if (music != null) ServerPlayNetworking.send(p, MusicServer.packet(id, show, music));
        }
    }

    private static final Map<String, Script> SCRIPTS = new LinkedHashMap<>();
    private static final List<Active> ACTIVE = new ArrayList<>();
    private static int nextId = 1;
    private static MinecraftServer server;

    // 밤 전환
    private static long nightBeginMs = -1, nightEndMs = -1, nightFrom, nightDist;
    /** 이때까지 날씨를 맑게 둔다 (쇼가 끝날 때까지). */
    private static long clearUntilMs;
    private static boolean nightStarted;
    /** 쇼 때문에 하늘을 밤으로 돌렸다. 쇼가 끝날 때(clearUntilMs)까지 현실 시간 하늘이 물러나 있는다. */
    private static boolean nightMade;

    public static boolean holdsSky(long now) {
        if (now >= clearUntilMs) nightMade = false;
        return nightMade;
    }

    public static void init() {
        FireworksPackets.register();
        FireworksConfig.load();
        MusicServer.init();
        ServerLifecycleEvents.SERVER_STARTED.register(s -> {
            server = s;
            reload(null);
            // 자정 쇼에 곡이 붙어 있으면 미리 받아 둔다
            Script mid = script(FireworksConfig.get().midnightShow);
            if (mid != null && mid.show.music != null) MusicServer.prefetch(mid.show.music);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            server = null;
            ACTIVE.clear();
            nightBeginMs = -1;
            nightMade = false;
            clearUntilMs = 0;
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, s) -> {
            long now = System.currentTimeMillis();
            for (Active a : ACTIVE) if (a.endMs() > now) a.sendTo(handler.player);
        });
        ServerTickEvents.END_SERVER_TICK.register(FireworksServer::tick);
        CommandRegistrationCallback.EVENT.register((d, ctx, sel) -> FireworksCommands.register(d));
    }

    // ------------------------------------------------------------------ 대본

    /** 대본을 다시 읽는다. 오류 목록(없으면 빈 목록). */
    public static List<String> reload(CommandSourceStack src) {
        List<String> errors = new ArrayList<>();
        SCRIPTS.clear();
        put("catalog", FireworksCatalog.catalog(), errors);
        put("stress", FireworksCatalog.stress(), errors);
        Path dir = FireworksConfig.scriptDir();
        try {
            Files.createDirectories(dir);
            Path ex = dir.resolve("example.json");
            if (!Files.exists(ex)) Files.writeString(ex, FireworksCatalog.example(), StandardCharsets.UTF_8);
            try (Stream<Path> files = Files.list(dir)) {
                for (Path p : files.sorted().toList()) {
                    String fn = p.getFileName().toString();
                    if (!fn.toLowerCase(Locale.ROOT).endsWith(".json")) continue;
                    String name = fn.substring(0, fn.length() - 5).toLowerCase(Locale.ROOT);
                    put(name, Files.readString(p, StandardCharsets.UTF_8), errors);
                }
            }
        } catch (IOException e) {
            errors.add("대본 폴더를 읽지 못했습니다: " + e.getMessage());
        }
        for (String e : errors) NewYearCountdown.LOGGER.warn("[불꽃] {}", e);
        return errors;
    }

    /** 소원 AI 텍스처 이름 → 불꽃 점. 첫눈(WishAI)이 켜질 때 채운다. */
    public static volatile java.util.function.Function<String, FwDots> pictures;

    /** 그림 파일 폴더: config/newyearcountdown-fireworks/images/ */
    public static Path imageDir() {
        return FireworksConfig.scriptDir().resolve("images");
    }

    /** picture·image·한글 text 를 점으로 구운 대본 JSON. */
    public static String bake(String json, List<String> notes) {
        // 그림 파일을 쓰는 대본만 config 폴더를 찾는다
        return FwArt.bake(json, pictures, json.contains("\"image\"") ? imageDir() : null, notes);
    }

    private static void put(String name, String json, List<String> errors) {
        try {
            List<String> notes = new ArrayList<>();
            json = bake(json, notes);
            for (String n : notes) errors.add(name + ".json: " + n);
            ShowScript s = ShowScript.parse(json);
            SCRIPTS.put(name, new Script(name, json, s));
        } catch (ShowScript.ScriptException e) {
            errors.add(name + ".json: " + e.getMessage());
        }
    }

    public static Iterable<String> scriptNames() {
        return SCRIPTS.keySet();
    }

    public static Script script(String name) {
        return name == null ? null : SCRIPTS.get(name.toLowerCase(Locale.ROOT));
    }

    // ------------------------------------------------------------------ 쇼

    static Active start(Script sc, long startMs, String dim, Site site, String tag) {
        return start(sc.name, sc.json, sc.show, startMs, dim, site, tag, null);
    }

    public static Active start(Script sc, long startMs, String dim, Site site, String tag, MusicLibrary.Track music) {
        return start(sc.name, sc.json, sc.show, startMs, dim, site, tag, music);
    }

    static Active start(String name, String json, ShowScript show, long startMs, String dim, Site site, String tag) {
        return start(name, json, show, startMs, dim, site, tag, null);
    }

    /**
     * 소원(첫눈 스크립트)이 쏘는 불꽃. 하늘을 밤으로 돌리거나 날씨를 바꾸지 않는다. 대본은 이미 검사·구운 것이어야 한다.
     */
    public static Active startWish(String json, ShowScript show, long startMs, String dim, Site site) {
        return start("wish", json, show, startMs, dim, site, "wish", null);
    }

    /** 지금 하늘에 떠 있는 소원 불꽃 수. */
    public static int wishShows() {
        int n = 0;
        long now = System.currentTimeMillis();
        for (Active a : ACTIVE) if ("wish".equals(a.tag) && a.endMs() > now) n++;
        return n;
    }

    static Active start(String name, String json, ShowScript show, long startMs, String dim, Site site, String tag, MusicLibrary.Track music) {
        // 곡은 한 번에 하나만: 곡이 붙은 쇼를 시작하면 앞서 틀던 곡의 쇼를 멈춘다
        if (music != null) {
            for (Active old : new ArrayList<>(ACTIVE)) if (old.music != null) stop(old.id);
        }
        // 읽을 때 아직 없던 그림(소원 텍스처)이 있으면 지금 다시 굽는다
        if (json.contains("\"picture\"")) {
            String baked = bake(json, null);
            if (!baked.equals(json)) {
                try {
                    show = ShowScript.parse(baked);
                    json = baked;
                } catch (ShowScript.ScriptException e) {
                    NewYearCountdown.LOGGER.warn("[불꽃] 그림을 다시 굽지 못했습니다: {}", e.getMessage());
                }
            }
        }
        long seed = FwRandom.mix(System.nanoTime() ^ ((long) nextId << 32));
        Active a = new Active(nextId++, name, json, show, startMs, dim, site, seed, tag, music);
        ACTIVE.add(a);
        if (server != null) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) a.sendTo(p);
        }
        if (!"test".equals(tag) && !"wish".equals(tag)) prepareSky(startMs + (long) (show.firstLaunch() * 1000), a.endMs());
        return a;
    }

    static int stop(int id) {
        int n = 0;
        for (Iterator<Active> it = ACTIVE.iterator(); it.hasNext(); ) {
            Active a = it.next();
            if (id < 0 || a.id == id) {
                it.remove();
                n++;
                if (server != null) {
                    for (ServerPlayer p : server.getPlayerList().getPlayers()) ServerPlayNetworking.send(p, new FireworksPackets.StopS2C(a.id));
                }
            }
        }
        if (id < 0) {
            nightBeginMs = -1;
            MusicServer.cancelPending();
        }
        return n;
    }

    /** 가장 최근 쇼를 sec 초 지점으로 옮긴다. */
    static Active seek(double sec) {
        Active last = null;
        for (Active a : ACTIVE) if (!"test".equals(a.tag) && !"wish".equals(a.tag)) last = a;
        if (last == null) return null;
        stop(last.id);
        Active moved = start(last.name, last.json, last.show, System.currentTimeMillis() - (long) (sec * 1000), last.dim, last.site, last.tag, last.music);
        nightBeginMs = -1;
        return moved;
    }

    static List<Active> active() {
        return ACTIVE;
    }

    public static List<Active> activeShows() {
        return List.copyOf(ACTIVE);
    }

    private static void tick(MinecraftServer s) {
        long now = System.currentTimeMillis();
        if (s.getTickCount() % 20 == 0) {
            ACTIVE.removeIf(a -> a.endMs() < now);
            scheduleMidnight(now);
        }
        tickNight(s, now);
    }

    private static void scheduleMidnight(long now) {
        FireworksConfig cfg = FireworksConfig.get();
        if (cfg.midnightShow.isEmpty() || !cfg.hasSite) return;
        Script sc = script(cfg.midnightShow);
        if (sc == null) return;
        long start = CountdownState.targetMs() + (long) (cfg.midnightOffset * 1000);
        long first = start + (long) (sc.show.firstLaunch() * 1000);
        // 목표 시각이 바뀌었으면(디버그) 아직 시작 전인 자정 쇼를 다시 잡는다
        for (Active a : new ArrayList<>(ACTIVE)) {
            if ("midnight".equals(a.tag) && a.startMs != start && now < a.startMs + (long) (a.show.firstLaunch() * 1000)) stop(a.id);
        }
        for (Active a : ACTIVE) if ("midnight".equals(a.tag) && a.startMs == start) return;
        if (sc.show.music != null) first = Math.min(first, start + (long) (sc.show.music.start() * 1000));
        if (now < first - PRESEND_MS || now > first + 30_000) return;
        MusicLibrary.Track music = null;
        if (sc.show.music != null) {
            // 곡을 아직 못 받았으면 받는 대로 (1초마다 다시 본다). 늦어도 쇼는 30초 안에 시작한다
            music = MusicServer.trackNow(sc.show.music);
            if (music == null && now < first) return;
        }
        start(sc, start, cfg.siteDimension, cfg.site(), "midnight", music);
        NewYearCountdown.LOGGER.info("[불꽃] 자정 쇼 '{}' 예약: 시작까지 {}초", sc.name, (start - now) / 1000);
    }

    // ------------------------------------------------------------------ 하늘

    /** 첫 발사 nightLead 초 전부터 시간을 빨리 흘려 밤으로, 날씨는 맑게. */
    private static void prepareSky(long firstLaunchMs, long endMs) {
        FireworksConfig cfg = FireworksConfig.get();
        if (!cfg.nightBeforeShow && !cfg.clearWeather) return;
        clearUntilMs = Math.max(clearUntilMs, endMs);
        long now = System.currentTimeMillis();
        long begin = Math.max(now, firstLaunchMs - (long) (cfg.nightLead * 1000));
        long dur = (long) (cfg.nightTransition * 1000);
        if (firstLaunchMs - begin < dur) dur = Math.max(1000, firstLaunchMs - begin);
        nightBeginMs = begin;
        nightEndMs = begin + dur;
        nightStarted = false;
    }

    private static void tickNight(MinecraftServer s, long now) {
        if (nightBeginMs < 0 || now < nightBeginMs) return;
        FireworksConfig cfg = FireworksConfig.get();
        long cur = s.overworld().getOverworldClockTime();
        if (!nightStarted) {
            nightStarted = true;
            // 쇼가 끝날 때까지 (+30초) 비가 다시 오지 않게
            if (cfg.clearWeather) command(s, "weather clear " + Math.max(1200, Math.min(1_000_000, (clearUntilMs - now) / 50 + 600)));
            long tod = Math.floorMod(cur, 24000L);
            nightFrom = cur;
            // 이미 깊은 밤이면 그대로 둔다
            nightDist = (!cfg.nightBeforeShow || (tod >= 15000 && tod <= 21000)) ? 0 : Math.floorMod(18000 - tod, 24000L);
        }
        if (nightDist <= 0) {
            nightBeginMs = -1;
            return;
        }
        nightMade = true;
        double f = Math.min(1.0, (now - nightBeginMs) / (double) Math.max(1, nightEndMs - nightBeginMs));
        double eased = f * f * (3 - 2 * f);
        long want = nightFrom + Math.round(nightDist * eased);
        if (want > cur) command(s, "time add " + (want - cur));
        if (f >= 1.0) nightBeginMs = -1;
    }

    public static void nightNow() {
        long first = System.currentTimeMillis() + (long) (FireworksConfig.get().nightTransition * 1000);
        prepareSky(first, first + 600_000);
        nightBeginMs = System.currentTimeMillis();
    }

    /** 밤으로 바뀌는 중이면 끝나는 시각, 아니면 0. 이미 깊은 밤이면 바로 0 이 된다. */
    public static long nightEndMs() {
        if (nightBeginMs < 0) return 0;
        if (nightStarted && nightDist <= 0) return 0;
        // 아직 시작 전이면 지금 하늘이 이미 밤인지 미리 본다
        if (!nightStarted && server != null) {
            long tod = Math.floorMod(server.overworld().getOverworldClockTime(), 24000L);
            if (!FireworksConfig.get().nightBeforeShow || (tod >= 15000 && tod <= 21000)) return 0;
        }
        return nightEndMs;
    }

    private static void command(MinecraftServer s, String cmd) {
        s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), cmd);
    }

    /** 발사장(없으면 명령을 친 사람 앞 testDistance). 둘 다 없으면 null. dimOut[0] 에 차원. */
    public static Site siteOrInFront(CommandSourceStack src, String[] dimOut) {
        return FireworksCommands.siteOrInFront(src, dimOut);
    }

    // ------------------------------------------------------------------ 명령어

    static final class FireworksCommands {
        private FireworksCommands() {}

        static final SuggestionProvider<CommandSourceStack> TYPES = (c, b) -> {
            for (ShellType t : ShellType.values()) b.suggest(t.id());
            return b.buildFuture();
        };
        static final SuggestionProvider<CommandSourceStack> COLORS = (c, b) -> SharedSuggestionProvider.suggest(FwColor.names(), b);
        static final SuggestionProvider<CommandSourceStack> SCRIPTS_S = (c, b) -> SharedSuggestionProvider.suggest(scriptNames(), b);
        static final SuggestionProvider<CommandSourceStack> IMAGES = (c, b) -> {
            List<String> names = new ArrayList<>();
            Path dir = imageDir();
            if (dir == null || !Files.isDirectory(dir)) return SharedSuggestionProvider.suggest(names, b);
            try (Stream<Path> files = Files.list(dir)) {
                files.map(p -> p.getFileName().toString()).filter(n -> n.matches("(?i).+\\.(png|jpe?g|gif|bmp)")).sorted().forEach(names::add);
            } catch (IOException ignored) {
            }
            return SharedSuggestionProvider.suggest(names, b);
        };

        /** /fireworks text 글자, /fireworks image 파일: 그림·글자 불꽃 한 발. */
        private static int art(CommandContext<CommandSourceStack> c, String key, String value) {
            String[] dim = new String[1];
            Site site = siteOrInFront(c.getSource(), dim);
            if (site == null) {
                c.getSource().sendFailure(Component.literal("[불꽃] 발사장이 없습니다. /fireworks site set"));
                return 0;
            }
            com.google.gson.JsonObject cue = new com.google.gson.JsonObject();
            cue.addProperty("t", ShellType.liftTime(ShellType.SHAPE.height) + 0.6);
            cue.addProperty("type", "shape");
            cue.addProperty(key, value);
            if ("text".equals(key)) cue.addProperty("color", "gold");
            com.google.gson.JsonObject root = new com.google.gson.JsonObject();
            root.addProperty("name", "test");
            com.google.gson.JsonArray cues = new com.google.gson.JsonArray();
            cues.add(cue);
            root.add("cues", cues);
            List<String> notes = new ArrayList<>();
            String json = bake(root.toString(), notes);
            if (!notes.isEmpty()) {
                c.getSource().sendFailure(Component.literal("[불꽃] " + String.join(", ", notes)));
                return 0;
            }
            ShowScript s;
            try {
                s = ShowScript.parse(json);
            } catch (ShowScript.ScriptException e) {
                c.getSource().sendFailure(Component.literal("[불꽃] " + e.getMessage()));
                return 0;
            }
            int dots = s.cues.get(0).dots == null ? 0 : s.cues.get(0).dots.n;
            start("test", json, s, System.currentTimeMillis(), dim[0], site, "test");
            c.getSource().sendSuccess(() -> Component.literal("[불꽃] " + value + (dots > 0 ? " (점 " + dots + "개)" : "") + " 한 발!"), false);
            return 1;
        }

        static void register(com.mojang.brigadier.CommandDispatcher<CommandSourceStack> d) {
            var root = Commands.literal("fireworks").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .executes(FireworksCommands::status)
                    .then(Commands.literal("test")
                            .then(Commands.argument("type", StringArgumentType.word()).suggests(TYPES)
                                    .executes(c -> test(c, null))
                                    .then(Commands.argument("color", StringArgumentType.word()).suggests(COLORS)
                                            .executes(c -> test(c, StringArgumentType.getString(c, "color"))))))
                    .then(Commands.literal("text")
                            .then(Commands.argument("text", StringArgumentType.greedyString()).executes(c -> art(c, "text", StringArgumentType.getString(c, "text")))))
                    .then(Commands.literal("image")
                            .then(Commands.argument("file", StringArgumentType.greedyString()).suggests(IMAGES)
                                    .executes(c -> art(c, "image", StringArgumentType.getString(c, "file")))))
                    .then(Commands.literal("show")
                            .then(Commands.argument("name", StringArgumentType.word()).suggests(SCRIPTS_S)
                                    .executes(c -> show(c, 3))
                                    .then(Commands.argument("delay", DoubleArgumentType.doubleArg(0, 3600))
                                            .executes(c -> show(c, DoubleArgumentType.getDouble(c, "delay"))))))
                    .then(Commands.literal("stop").executes(c -> {
                        int n = stop(-1);
                        c.getSource().sendSuccess(() -> Component.literal("[불꽃] 쇼 " + n + "개를 멈췄습니다."), true);
                        return n;
                    }))
                    .then(Commands.literal("seek")
                            .then(Commands.argument("seconds", DoubleArgumentType.doubleArg(-60, 36000)).executes(c -> {
                                Active a = seek(DoubleArgumentType.getDouble(c, "seconds"));
                                if (a == null) {
                                    c.getSource().sendFailure(Component.literal("[불꽃] 진행 중인 쇼가 없습니다."));
                                    return 0;
                                }
                                c.getSource().sendSuccess(() -> Component.literal("[불꽃] '" + a.name + "' 를 " + DoubleArgumentType.getDouble(c, "seconds") + "초 지점으로 옮겼습니다."), true);
                                return 1;
                            })))
                    .then(Commands.literal("site")
                            .executes(FireworksCommands::siteInfo)
                            .then(Commands.literal("set")
                                    .executes(c -> siteSet(c, FireworksConfig.get().testDistance))
                                    .then(Commands.argument("distance", DoubleArgumentType.doubleArg(0, 1000))
                                            .executes(c -> siteSet(c, DoubleArgumentType.getDouble(c, "distance")))))
                            .then(Commands.literal("clear").executes(c -> {
                                FireworksConfig.get().hasSite = false;
                                FireworksConfig.save();
                                c.getSource().sendSuccess(() -> Component.literal("[불꽃] 발사장을 지웠습니다."), true);
                                return 1;
                            })))
                    .then(Commands.literal("midnight")
                            .executes(FireworksCommands::midnightInfo)
                            .then(Commands.literal("off").executes(c -> {
                                FireworksConfig.get().midnightShow = "";
                                FireworksConfig.save();
                                c.getSource().sendSuccess(() -> Component.literal("[불꽃] 자정 쇼를 껐습니다."), true);
                                return 1;
                            }))
                            .then(Commands.argument("name", StringArgumentType.word()).suggests(SCRIPTS_S)
                                    .executes(c -> midnight(c, 0))
                                    .then(Commands.argument("offset", DoubleArgumentType.doubleArg(-600, 600))
                                            .executes(c -> midnight(c, DoubleArgumentType.getDouble(c, "offset"))))))
                    .then(Commands.literal("night").executes(c -> {
                        nightNow();
                        c.getSource().sendSuccess(() -> Component.literal("[불꽃] 하늘을 밤으로 돌립니다."), true);
                        return 1;
                    }))
                    .then(MusicServer.command())
                    .then(Commands.literal("list").executes(FireworksCommands::list))
                    .then(Commands.literal("reload").executes(c -> {
                        List<String> errors = reload(c.getSource());
                        c.getSource().sendSuccess(() -> Component.literal("[불꽃] 대본 " + SCRIPTS.size() + "개를 읽었습니다.").withStyle(ChatFormatting.GOLD), true);
                        for (String e : errors) c.getSource().sendFailure(Component.literal(e));
                        return errors.isEmpty() ? 1 : 0;
                    }));
            d.register(root);
        }

        static Site siteOrInFront(CommandSourceStack src, String[] dimOut) {
            FireworksConfig cfg = FireworksConfig.get();
            ServerPlayer p = src.getPlayer();
            if (cfg.hasSite) {
                dimOut[0] = cfg.siteDimension;
                return cfg.site();
            }
            if (p == null) return null;
            float yaw = p.getYRot();
            double fx = -Math.sin(Math.toRadians(yaw)), fz = Math.cos(Math.toRadians(yaw));
            dimOut[0] = p.level().dimension().identifier().toString();
            return new Site(p.getX() + fx * cfg.testDistance, p.getY(), p.getZ() + fz * cfg.testDistance, yaw);
        }

        private static int test(CommandContext<CommandSourceStack> c, String color) {
            String type = StringArgumentType.getString(c, "type");
            ShellType t = ShellType.byId(type);
            if (t == null) {
                c.getSource().sendFailure(Component.literal("[불꽃] 모르는 종류: " + type));
                return 0;
            }
            if (color != null && FwColor.parse(color) == null) {
                c.getSource().sendFailure(Component.literal("[불꽃] 모르는 색: " + color));
                return 0;
            }
            String[] dim = new String[1];
            Site site = siteOrInFront(c.getSource(), dim);
            if (site == null) {
                c.getSource().sendFailure(Component.literal("[불꽃] 발사장이 없습니다. /fireworks site set"));
                return 0;
            }
            Cue q = new Cue();
            q.type = t;
            q.color = color == null ? null : FwColor.parse(color);
            q.t = q.liftSeconds() + 0.6;
            if (t == ShellType.SHAPE) q.text = "2027";
            String json = "{\"name\":\"test\",\"wind\":[1.2,0],\"cues\":[{\"t\":" + q.t + ",\"type\":\"" + t.id() + "\""
                    + (color != null ? ",\"color\":\"" + color + "\"" : "") + (t == ShellType.SHAPE ? ",\"text\":\"2027\"" : "") + "}]}";
            ShowScript s;
            try {
                s = ShowScript.parse(json);
            } catch (ShowScript.ScriptException e) {
                c.getSource().sendFailure(Component.literal("[불꽃] " + e.getMessage()));
                return 0;
            }
            start("test", json, s, System.currentTimeMillis(), dim[0], site, "test");
            c.getSource().sendSuccess(() -> Component.literal("[불꽃] " + t.id() + " 한 발!"), false);
            return 1;
        }

        private static int show(CommandContext<CommandSourceStack> c, double delay) {
            String name = StringArgumentType.getString(c, "name");
            Script sc = script(name);
            if (sc == null) {
                c.getSource().sendFailure(Component.literal("[불꽃] 대본이 없습니다: " + name + " (/fireworks list)"));
                return 0;
            }
            if (sc.show.music != null) return MusicServer.playScript(c, sc, delay);
            String[] dim = new String[1];
            Site site = siteOrInFront(c.getSource(), dim);
            if (site == null) {
                c.getSource().sendFailure(Component.literal("[불꽃] 발사장이 없습니다. /fireworks site set"));
                return 0;
            }
            // 첫 발이 delay 초 뒤에 오르도록
            long start = System.currentTimeMillis() + (long) ((delay - Math.min(0, sc.show.firstLaunch())) * 1000);
            Active a = start(sc, start, dim[0], site, "show");
            c.getSource().sendSuccess(() -> Component.literal(String.format(Locale.ROOT, "[불꽃] '%s' 시작 (#%d, %d발, %.0f초)", sc.name, a.id, sc.show.cues.size(), sc.show.visualEnd()))
                    .withStyle(ChatFormatting.GOLD), true);
            return 1;
        }

        private static int siteSet(CommandContext<CommandSourceStack> c, double distance) {
            ServerPlayer p = c.getSource().getPlayer();
            if (p == null) return 0;
            FireworksConfig cfg = FireworksConfig.get();
            float yaw = p.getYRot();
            double fx = -Math.sin(Math.toRadians(yaw)), fz = Math.cos(Math.toRadians(yaw));
            cfg.hasSite = true;
            cfg.siteDimension = p.level().dimension().identifier().toString();
            cfg.siteX = p.getX() + fx * distance;
            cfg.siteY = p.getY();
            cfg.siteZ = p.getZ() + fz * distance;
            cfg.siteYaw = yaw;
            FireworksConfig.save();
            c.getSource().sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
                    "[불꽃] 발사장: 지금 보는 방향 %.0f블록 앞 (%.0f, %.0f, %.0f). 관객은 지금 서 있는 쪽에서 봅니다.", distance, cfg.siteX, cfg.siteY, cfg.siteZ)), true);
            return 1;
        }

        private static int siteInfo(CommandContext<CommandSourceStack> c) {
            FireworksConfig cfg = FireworksConfig.get();
            c.getSource().sendSuccess(() -> Component.literal(cfg.hasSite
                    ? String.format(Locale.ROOT, "[불꽃] 발사장 %s (%.0f, %.0f, %.0f), 방향 %.0f°", cfg.siteDimension, cfg.siteX, cfg.siteY, cfg.siteZ, cfg.siteYaw)
                    : "[불꽃] 발사장이 없습니다. 관객 자리에서 쏠 방향을 보고 /fireworks site set [거리]"), false);
            return 1;
        }

        private static int midnight(CommandContext<CommandSourceStack> c, double offset) {
            String name = StringArgumentType.getString(c, "name");
            if (script(name) == null) {
                c.getSource().sendFailure(Component.literal("[불꽃] 대본이 없습니다: " + name));
                return 0;
            }
            FireworksConfig cfg = FireworksConfig.get();
            cfg.midnightShow = name.toLowerCase(Locale.ROOT);
            cfg.midnightOffset = offset;
            FireworksConfig.save();
            Script sc = script(name);
            if (sc.show.music != null) MusicServer.prefetch(sc.show.music);
            return midnightInfo(c);
        }

        private static int midnightInfo(CommandContext<CommandSourceStack> c) {
            FireworksConfig cfg = FireworksConfig.get();
            if (cfg.midnightShow.isEmpty()) {
                c.getSource().sendSuccess(() -> Component.literal("[불꽃] 자정 쇼가 꺼져 있습니다. /fireworks midnight <대본> [초]"), false);
                return 1;
            }
            Script sc = script(cfg.midnightShow);
            long in = (CountdownState.targetMs() + (long) (cfg.midnightOffset * 1000) - System.currentTimeMillis()) / 1000;
            c.getSource().sendSuccess(() -> Component.literal(String.format(Locale.ROOT, "[불꽃] 자정 쇼 '%s'%s, 0초 = 카운트다운 %+.1f초, 시작까지 %d초%s",
                    cfg.midnightShow, sc == null ? " (대본 없음!)" : "", cfg.midnightOffset, in, cfg.hasSite ? "" : " — 발사장이 없어 쏘지 않습니다!")), false);
            return 1;
        }

        private static int list(CommandContext<CommandSourceStack> c) {
            for (Script s : SCRIPTS.values()) {
                c.getSource().sendSuccess(() -> Component.literal(String.format(Locale.ROOT, " %s — %d발, %.0f초%s", s.name, s.show.cues.size(), s.show.visualEnd(),
                        s.show.music == null ? "" : " ♪ " + (s.show.music.title().isEmpty() ? s.show.music.url() : s.show.music.title()))), false);
            }
            return SCRIPTS.size();
        }

        private static int status(CommandContext<CommandSourceStack> c) {
            long now = System.currentTimeMillis();
            if (ACTIVE.isEmpty()) c.getSource().sendSuccess(() -> Component.literal("[불꽃] 진행 중인 쇼 없음. /fireworks test|show|site|midnight|list|reload"), false);
            for (Active a : ACTIVE) {
                c.getSource().sendSuccess(() -> Component.literal(String.format(Locale.ROOT, "[불꽃] #%d '%s' %.1f초 / %.0f초", a.id, a.name,
                        (now - a.startMs) / 1000.0, a.show.visualEnd())), false);
            }
            siteInfo(c);
            return 1;
        }
    }
}
