package dev.newyear.countdown.sky;

import dev.newyear.countdown.CountdownConfig;
import dev.newyear.countdown.fireworks.FireworksServer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.EntitySleepEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.SleepStatus;
import net.minecraft.world.clock.ServerClockManager;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.level.gamerules.GameRules;

/**
 * 오버월드의 하늘을 한국(서울)의 실제 해에 맞춘다. 시계를 현실 속도로 느리게 돌리고(클라이언트도 그 속도로 이어 그린다) 어긋난 만큼만 고친다.
 * <p>
 * 다른 것이 시간을 바꾸면 잠시 물러난다: 불꽃 쇼가 만든 밤은 쇼가 끝날 때까지, 소원이나 /time 은 {@link #HOLD_MS} 동안. 그 뒤 부드럽게 돌아온다.
 */
public final class RealTimeSky {
    private static final long HOLD_MS = 10 * 60_000L;
    private static final int GLIDE_TICKS = 200;
    /** 한 틱에 이만큼 넘게 움직였으면 다른 것이 시간을 바꾼 것이다. */
    private static final int JUMP = 100;
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm").withZone(SeoulSun.KST);

    private static long seen = -1, holdUntil, glideFrom;
    private static int glide = -1;

    private RealTimeSky() {}

    public static void init() {
        ServerLifecycleEvents.SERVER_STARTED.register(RealTimeSky::start);
        ServerTickEvents.END_SERVER_TICK.register(RealTimeSky::tick);
        // 자고 일어나도 아침이 되지 않는다
        EntitySleepEvents.ALLOW_RESETTING_TIME.register(player -> !on());
        CommandRegistrationCallback.EVENT.register((d, ctx, selection) -> d.register(Commands.literal("realtime").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(c -> status(c.getSource()))
                .then(Commands.literal("status").executes(c -> status(c.getSource())))
                .then(Commands.literal("on").executes(c -> set(c.getSource(), true)))
                .then(Commands.literal("off").executes(c -> set(c.getSource(), false)))));
    }

    public static boolean on() {
        return CountdownConfig.get().realTimeSky;
    }

    private static Holder<WorldClock> clock(MinecraftServer s) {
        return s.registryAccess().getOrThrow(WorldClocks.OVERWORLD);
    }

    private static void start(MinecraftServer s) {
        seen = -1;
        holdUntil = 0;
        glide = -1;
        ServerClockManager clocks = s.clockManager();
        if (on()) {
            clocks.setPaused(clock(s), false);
            clocks.setTotalTicks(clock(s), nearest(clocks.getInstance(clock(s)).totalTicks(), SeoulSun.at(System.currentTimeMillis()).timeOfDay()));
        } else if (clocks.getInstance(clock(s)).rate() < 0.05f) {
            clocks.setRate(clock(s), 1f);   // 설정 파일에서 끈 경우: 느린 시계가 월드에 남아 있다
        }
    }

    private static void tick(MinecraftServer s) {
        if (!on()) return;
        wake(s.overworld());
        ServerClockManager clocks = s.clockManager();
        Holder<WorldClock> clock = clock(s);
        ServerClockManager.ServerClockInstance c = clocks.getInstance(clock);
        long now = System.currentTimeMillis(), cur = c.totalTicks();
        SeoulSun.Sky sky = SeoulSun.at(now);
        if (Math.abs(c.rate() / sky.perTick() - 1) > 0.01) clocks.setRate(clock, (float) sky.perTick());

        boolean show = FireworksServer.holdsSky(now);
        if (seen >= 0 && Math.abs(cur - seen) > JUMP && !show) holdUntil = now + HOLD_MS;
        if (show || now < holdUntil) {
            glide = -1;
        } else {
            long want = nearest(cur, sky.timeOfDay()), off = want - cur;
            if (glide < 0 && Math.abs(off) > JUMP) {
                glide = 0;
                glideFrom = cur;
            }
            if (glide >= 0) {
                double f = ++glide / (double) GLIDE_TICKS;
                long to = nearest(glideFrom, sky.timeOfDay());
                clocks.setTotalTicks(clock, glideFrom + Math.round((to - glideFrom) * f * f * (3 - 2 * f)));
                if (glide >= GLIDE_TICKS) glide = -1;
            } else if (off >= 2 || off <= -5) {
                clocks.setTotalTicks(clock, want);
            }
        }
        seen = c.totalTicks();
    }

    /**
     * 시간을 넘기지 못하게 막으면 바닐라는 깨우는 것까지 건너뛰어, 스스로 일어날 때까지 누워 있었다. 충분히 잤으면 여기서 깨운다.
     * 낮에 잘 수 있는 것은 폭풍우 때뿐이므로, 바닐라처럼 비를 그치게 한다.
     */
    private static void wake(ServerLevel level) {
        // isSleepingLongEnough 는 위에서 막아 늘 false 이므로 잔 시간을 직접 본다 (바닐라와 같은 100틱)
        int deep = 0;
        for (ServerPlayer p : level.players()) if (p.isSleeping() && p.getSleepTimer() >= 100) deep++;
        if (deep == 0) return;
        SleepStatus status = new SleepStatus();
        status.update(level.players());
        if (deep < status.sleepersNeeded(level.getGameRules().get(GameRules.PLAYERS_SLEEPING_PERCENTAGE))) return;
        boolean storm = level.isRaining() && level.getGameRules().get(GameRules.ADVANCE_WEATHER);
        if (storm) level.resetWeatherCycle();
        for (ServerPlayer p : java.util.List.copyOf(level.players())) if (p.isSleeping()) {
            p.stopSleepInBed(false, true);
            p.sendOverlayMessage(Component.translatableWithFallback("sky.newyearcountdown." + (storm ? "storm_over" : "still_night"),
                    storm ? "자고 일어나니 날이 갰습니다" : "푹 쉬었습니다. 시간은 서울을 따라가서 아침까지 넘어가지는 않습니다"));
        }
    }

    /** 하루 안의 시각이 timeOfDay 이면서 cur 에 가장 가까운 전체 시각. 지난 날수가 크게 튀지 않는다. */
    static long nearest(long cur, long timeOfDay) {
        long off = Math.floorMod(timeOfDay - cur, 24000L);
        if (off > 12000 && cur + off - 24000 >= 0) off -= 24000;
        return cur + off;
    }

    private static int set(CommandSourceStack src, boolean on) {
        CountdownConfig.get().realTimeSky = on;
        CountdownConfig.save();
        MinecraftServer s = src.getServer();
        holdUntil = 0;
        glide = -1;
        seen = -1;
        if (on) {
            s.clockManager().setPaused(clock(s), false);
            return status(src);
        }
        s.clockManager().setRate(clock(s), 1f);
        src.sendSuccess(() -> Component.literal("[하늘] 현실 시간 연동을 껐습니다. 이제 원래 빠르기로 흐릅니다.").withStyle(ChatFormatting.YELLOW), true);
        return 1;
    }

    private static int status(CommandSourceStack src) {
        if (!on()) {
            src.sendSuccess(() -> Component.literal("[하늘] 현실 시간 연동이 꺼져 있습니다. /realtime on 으로 켭니다.").withStyle(ChatFormatting.GRAY), false);
            return 0;
        }
        long now = System.currentTimeMillis();
        SeoulSun.Day d = SeoulSun.day(LocalDate.ofInstant(Instant.ofEpochMilli(now), SeoulSun.KST));
        long tod = Math.floorMod(src.getServer().overworld().getOverworldClockTime(), 24000L);
        String text = "[하늘] 서울 " + hm(now) + " · 해돋이 " + hm(d.rise()) + " · 해넘이 " + hm(d.set()) + " · 게임 시각 " + tod;
        if (FireworksServer.holdsSky(now)) text += " (불꽃 쇼가 끝나면 돌아옵니다)";
        else if (now < holdUntil) text += " (누가 시간을 바꿔서 " + (holdUntil - now + 59_999) / 60_000 + "분 뒤 돌아옵니다)";
        String line = text;
        src.sendSuccess(() -> Component.literal(line).withStyle(ChatFormatting.AQUA), false);
        return 1;
    }

    private static String hm(long ms) {
        return HM.format(Instant.ofEpochMilli(ms));
    }
}
