package dev.newyear.countdown.omikuji;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.ai.WishEngine;
import dev.newyear.countdown.discord.DiscordBot;
import dev.newyear.countdown.discord.DiscordLinks;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;

/**
 * 오미쿠지 관리자 콘솔: ESC 메뉴의 관리자 도구 → 서버의 모든 유저가 뽑은 기록 목록.
 * 첫눈 관리를 열 수 있는 계정(WishEngine.isAdmin)만 열 수 있고, 서버가 확인한 뒤에만 기록을 보낸다.
 */
public final class OmikujiAdmin {
    private OmikujiAdmin() {}

    /** 클라이언트 → 서버: 전체 기록을 달라 (관리자 도구의 버튼). */
    public record RequestC2S() implements CustomPacketPayload {
        public static final Type<RequestC2S> ID = new Type<>(ModReg.id("omikuji_admin_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RequestC2S> CODEC = StreamCodec.unit(new RequestC2S());
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** 한 유저의 기록. 0번이 첫 뽑기. */
    public record UserRecord(UUID id, String name, List<Integer> results, List<Integer> numbers, List<Long> times, List<Integer> seeds) {
        public static final StreamCodec<RegistryFriendlyByteBuf, UserRecord> CODEC = StreamCodec.composite(
                net.minecraft.core.UUIDUtil.STREAM_CODEC, UserRecord::id,
                ByteBufCodecs.STRING_UTF8, UserRecord::name,
                ByteBufCodecs.INT.apply(ByteBufCodecs.list()), UserRecord::results,
                ByteBufCodecs.INT.apply(ByteBufCodecs.list()), UserRecord::numbers,
                ByteBufCodecs.VAR_LONG.apply(ByteBufCodecs.list()), UserRecord::times,
                ByteBufCodecs.INT.apply(ByteBufCodecs.list()), UserRecord::seeds,
                UserRecord::new);
    }

    /** 서버 → 클라이언트: 전체 기록. 받으면 콘솔이 열린다. */
    public record ListS2C(List<UserRecord> users) implements CustomPacketPayload {
        public static final Type<ListS2C> ID = new Type<>(ModReg.id("omikuji_admin_list"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ListS2C> CODEC = StreamCodec.composite(
                UserRecord.CODEC.apply(ByteBufCodecs.list()), ListS2C::users, ListS2C::new);
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(ListS2C.ID, ListS2C.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(RequestC2S.ID, RequestC2S.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RequestC2S.ID, (payload, context) -> send(context.player()));
    }

    /** 관리자에게만 기록을 보낸다. */
    private static void send(ServerPlayer player) {
        if (!WishEngine.isAdmin(player)) return;
        MinecraftServer server = player.level().getServer();
        List<UserRecord> users = new ArrayList<>();
        for (Map.Entry<UUID, List<OmikujiData.Entry>> e : OmikujiData.get(server).all().entrySet()) {
            List<Integer> results = new ArrayList<>(), numbers = new ArrayList<>(), seeds = new ArrayList<>();
            List<Long> times = new ArrayList<>();
            for (OmikujiData.Entry en : e.getValue()) {
                results.add(en.result);
                numbers.add(en.number);
                times.add(en.time);
                seeds.add(en.seed);
            }
            if (!results.isEmpty()) users.add(new UserRecord(e.getKey(), nameOf(server, e.getKey()), results, numbers, times, seeds));
        }
        users.sort((a, b) -> a.name().compareToIgnoreCase(b.name()));
        ServerPlayNetworking.send(player, new ListS2C(users));
    }

    /** 디스코드를 연동한 유저는 디스코드 닉네임, 아니면 계정 이름. */
    private static String nameOf(MinecraftServer server, UUID id) {
        DiscordLinks.Link link = DiscordBot.links() == null ? null : DiscordBot.links().get(id);
        if (link != null && !link.shownName().isBlank()) return link.shownName();
        ServerPlayer online = server.getPlayerList().getPlayer(id);
        if (online != null) return online.getGameProfile().name();
        return server.services().nameToIdCache().get(id).map(NameAndId::name).orElse(id.toString().substring(0, 8));
    }
}
