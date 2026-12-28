package dev.newyear.countdown.omikuji;

import dev.newyear.countdown.NewYearCountdown;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import java.util.ArrayList;
import java.util.List;

public final class OmikujiPackets {
    private OmikujiPackets() {}

    /** 뽑는 사람에게: 종이가 가득 든 상자를 연다. 놓인 모습(layout)과 장수만 보내고 적힌 내용은 보내지 않는다. */
    public record PileS2C(BlockPos pos, int layout, int count) implements CustomPacketPayload {
        public static final Type<PileS2C> ID = new Type<>(Identifier.fromNamespaceAndPath(NewYearCountdown.MOD_ID, "omikuji_pile"));
        public static final StreamCodec<RegistryFriendlyByteBuf, PileS2C> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, PileS2C::pos,
                ByteBufCodecs.INT, PileS2C::layout,
                ByteBufCodecs.VAR_INT, PileS2C::count,
                PileS2C::new);
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** 근처 모두에게: 누가 상자를 뒤적이기 시작했다 / 손을 뗐다. */
    public record RummageS2C(BlockPos pos, boolean active) implements CustomPacketPayload {
        public static final Type<RummageS2C> ID = new Type<>(Identifier.fromNamespaceAndPath(NewYearCountdown.MOD_ID, "omikuji_rummage"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RummageS2C> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, RummageS2C::pos,
                ByteBufCodecs.BOOL, RummageS2C::active,
                RummageS2C::new);
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** 클라이언트 → 서버: 이 종이를 펼친다. */
    public record PickC2S(BlockPos pos, int index) implements CustomPacketPayload {
        public static final Type<PickC2S> ID = new Type<>(Identifier.fromNamespaceAndPath(NewYearCountdown.MOD_ID, "omikuji_pick"));
        public static final StreamCodec<RegistryFriendlyByteBuf, PickC2S> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, PickC2S::pos,
                ByteBufCodecs.VAR_INT, PickC2S::index,
                PickC2S::new);
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** 클라이언트 → 서버: 고르지 않고 화면을 닫았다. */
    public record LeaveC2S(BlockPos pos) implements CustomPacketPayload {
        public static final Type<LeaveC2S> ID = new Type<>(Identifier.fromNamespaceAndPath(NewYearCountdown.MOD_ID, "omikuji_leave"));
        public static final StreamCodec<RegistryFriendlyByteBuf, LeaveC2S> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, LeaveC2S::pos, LeaveC2S::new);
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** 뽑은 종이 연출 시작: 이 뽑기대에서 이 운세(index)가 나온다. */
    public record AnimS2C(BlockPos pos, int result) implements CustomPacketPayload {
        public static final Type<AnimS2C> ID = new Type<>(Identifier.fromNamespaceAndPath(NewYearCountdown.MOD_ID, "omikuji_anim"));
        public static final StreamCodec<RegistryFriendlyByteBuf, AnimS2C> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, AnimS2C::pos,
                ByteBufCodecs.INT, AnimS2C::result,
                AnimS2C::new);
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** 뽑은 사람에게: 방금 뽑은 운세 결과(종이 UI 를 연다). 서버에 이미 기록된 뒤에 보낸다. */
    public record ResultS2C(int result, int number, long time, int seed) implements CustomPacketPayload {
        public static final Type<ResultS2C> ID = new Type<>(Identifier.fromNamespaceAndPath(NewYearCountdown.MOD_ID, "omikuji_result"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ResultS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.INT, ResultS2C::result,
                ByteBufCodecs.INT, ResultS2C::number,
                ByteBufCodecs.VAR_LONG, ResultS2C::time,
                ByteBufCodecs.INT, ResultS2C::seed,
                ResultS2C::new);
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** 접속 시: 이 서버(월드)에서 내가 뽑은 전체 기록. 0번이 첫 뽑기. */
    public record BookS2C(List<Integer> results, List<Integer> numbers, List<Long> times, List<Integer> seeds) implements CustomPacketPayload {
        public static final Type<BookS2C> ID = new Type<>(Identifier.fromNamespaceAndPath(NewYearCountdown.MOD_ID, "omikuji_book"));
        public static final StreamCodec<RegistryFriendlyByteBuf, BookS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.INT.apply(ByteBufCodecs.list()), BookS2C::results,
                ByteBufCodecs.INT.apply(ByteBufCodecs.list()), BookS2C::numbers,
                ByteBufCodecs.VAR_LONG.apply(ByteBufCodecs.list()), BookS2C::times,
                ByteBufCodecs.INT.apply(ByteBufCodecs.list()), BookS2C::seeds,
                BookS2C::new);
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(ResultS2C.ID, ResultS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(BookS2C.ID, BookS2C.CODEC);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sendBook(handler.getPlayer(), server));
        PayloadTypeRegistry.clientboundPlay().register(AnimS2C.ID, AnimS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(PileS2C.ID, PileS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(RummageS2C.ID, RummageS2C.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(PickC2S.ID, PickC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(LeaveC2S.ID, LeaveC2S.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(PickC2S.ID, (payload, context) -> {
            OmikujiBlockEntity be = near(context.player(), payload.pos());
            if (be != null) be.pick(context.player(), payload.index());
        });
        ServerPlayNetworking.registerGlobalReceiver(LeaveC2S.ID, (payload, context) -> {
            OmikujiBlockEntity be = near(context.player(), payload.pos());
            if (be != null) be.leave(context.player());
        });
    }

    /** 손이 닿는 거리의 뽑기대. 멀리 있는 곳의 청크를 불러오지 않도록 거리부터 본다. */
    private static OmikujiBlockEntity near(ServerPlayer p, BlockPos pos) {
        if (!OmikujiBlockEntity.inReach(p, pos)) return null;
        return p.level().getBlockEntity(pos) instanceof OmikujiBlockEntity be ? be : null;
    }

    /** 이 서버(월드)에 저장된 내 기록을 클라이언트에 맞춘다. */
    public static void sendBook(ServerPlayer player, MinecraftServer server) {
        List<Integer> results = new ArrayList<>(), numbers = new ArrayList<>(), seeds = new ArrayList<>();
        List<Long> times = new ArrayList<>();
        for (OmikujiData.Entry e : OmikujiData.get(server).of(player.getUUID())) {
            results.add(e.result);
            numbers.add(e.number);
            times.add(e.time);
            seeds.add(e.seed);
        }
        ServerPlayNetworking.send(player, new BookS2C(results, numbers, times, seeds));
    }
}
