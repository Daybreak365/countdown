package dev.newyear.countdown.jjan;

import dev.newyear.countdown.ai.WishEngine;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;

/**
 * 해피아워: 잠깐 동안 바 테이블의 술(주문·채우기)이 모두 공짜이고, 소원 값(칩)은 {@link #WISH_OFF}% 할인.
 * 관리자가 열고 끝낸다 (/jjan happy, ESC 메뉴의 관리자 도구). 저장하지 않으므로 서버를 다시 켜면 닫힌다.
 */
public final class JjanHappyHour {
    /** 분을 적지 않았을 때의 길이, 가장 긴 길이(분). */
    public static final int MINUTES = 5, MAX_MINUTES = 60;
    /** 해피아워에 말을 건 소원의 할인(%). */
    public static final int WISH_OFF = 30;
    /** 끝난 뒤에도 이만큼(ms)은 해피아워 값으로 받는다: 화면에 "무료"가 보일 때 누른 주문이 늦게 닿아도 칩을 받지 않게. */
    static final long GRACE_MS = 2000;

    /** 시간표 (Minecraft 와 무관). 시각은 뒤로 가지 않는 ms. */
    static final class Clock {
        private boolean open;
        private long endsAt = Long.MIN_VALUE / 2;

        void start(long now, int minutes) {
            open = true;
            endsAt = now + Math.clamp(minutes, 1, MAX_MINUTES) * 60_000L;
        }

        /** 열려 있었으면 끝내고 true. */
        boolean stop(long now) {
            if (!open) return false;
            open = false;
            endsAt = Math.min(endsAt, now);
            return true;
        }

        /** 시간이 다 되어 방금 끝났으면 한 번만 true. */
        boolean expired(long now) {
            return open && now >= endsAt && stop(now);
        }

        long left(long now) {
            return open ? Math.max(0, endsAt - now) : 0;
        }

        boolean honored(long now) {
            return now < endsAt + GRACE_MS;
        }
    }

    private static Clock clock = new Clock();

    private JjanHappyHour() {}

    /** 지금 해피아워 값으로 받는지 (끝난 직후의 여유 포함). 서버 스레드에서. */
    public static boolean honored() {
        return clock.honored(Util.getMillis());
    }

    /** 남은 시간(ms). 열려 있지 않으면 0. */
    public static long left() {
        return clock.left(Util.getMillis());
    }

    /** 연다. 이미 열려 있으면 지금부터 minutes 분으로 다시 맞춘다. who = 연 관리자 (콘솔이면 null). */
    public static void start(MinecraftServer server, int minutes, @Nullable Component who) {
        int m = Math.clamp(minutes, 1, MAX_MINUTES);
        clock.start(Util.getMillis(), m);
        announce(server, who == null ? Component.translatable("jjan.newyearcountdown.happy.start", m, WISH_OFF)
                : Component.translatable("jjan.newyearcountdown.happy.start_by", who, m, WISH_OFF));
        broadcast(server, true);
    }

    /** 지금 끝낸다. 열려 있지 않았으면 false. */
    public static boolean stop(MinecraftServer server) {
        if (!clock.stop(Util.getMillis())) return false;
        ended(server);
        return true;
    }

    private static void ended(MinecraftServer server) {
        announce(server, Component.translatable("jjan.newyearcountdown.happy.end"));
        broadcast(server, false);
    }

    private static void announce(MinecraftServer server, MutableComponent text) {
        server.getPlayerList().broadcastSystemMessage(text.withStyle(ChatFormatting.GOLD), false);
    }

    private static void broadcast(MinecraftServer server, boolean opened) {
        WishEngine wishes = WishEngine.get();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            ServerPlayNetworking.send(p, new JjanPackets.HappyS2C((int) left(), opened));
            if (wishes != null) wishes.ui().sendChipInfo(p);   // 소원 창에 적힌 칩 값도 바뀐다
        }
    }

    static void join(ServerPlayer p) {
        ServerPlayNetworking.send(p, new JjanPackets.HappyS2C((int) left(), false));
    }

    /** 1초마다. */
    static void tick(MinecraftServer server) {
        if (server.getTickCount() % 20 == 0 && clock.expired(Util.getMillis())) ended(server);
    }

    /** 서버가 켜질 때: 닫힌 채로 시작한다 (한 게임에서 월드를 바꿔 열어도 이어지지 않게). */
    static void reset() {
        clock = new Clock();
    }
}
