package dev.newyear.countdown.decor;

import dev.newyear.countdown.ModReg;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 꾸미기 도구와 잭팟 전광판의 패킷. */
public final class DecorPackets {
    private DecorPackets() {}

    /** 서버 → 클라이언트: 이 블록의 설정 창을 열어라. */
    public record OpenS2C(BlockPos pos, CompoundTag data) implements CustomPacketPayload {
        public static final Type<OpenS2C> ID = new Type<>(ModReg.id("decor_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenS2C> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, OpenS2C::pos, ByteBufCodecs.COMPOUND_TAG, OpenS2C::data, OpenS2C::new);
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** 클라이언트 → 서버: 블록 상태(State)와 설정(Data)을 바꿔 달라. all 이면 이어진 같은 블록 모두. */
    public record EditC2S(BlockPos pos, CompoundTag state, CompoundTag data, boolean all) implements CustomPacketPayload {
        public static final Type<EditC2S> ID = new Type<>(ModReg.id("decor_edit"));
        public static final StreamCodec<RegistryFriendlyByteBuf, EditC2S> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, EditC2S::pos, ByteBufCodecs.COMPOUND_TAG, EditC2S::state, ByteBufCodecs.COMPOUND_TAG, EditC2S::data, ByteBufCodecs.BOOL, EditC2S::all, EditC2S::new);
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** 클라이언트 → 서버: 손에 든 줄 아이템의 설정. */
    public record ItemC2S(CompoundTag data) implements CustomPacketPayload {
        public static final Type<ItemC2S> ID = new Type<>(ModReg.id("decor_item"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ItemC2S> CODEC = StreamCodec.composite(ByteBufCodecs.COMPOUND_TAG, ItemC2S::data, ItemC2S::new);
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** 서버 → 클라이언트: 슬롯머신 공용 잭팟과 마지막 당첨. 값이 바뀔 때와 접속할 때만 보낸다. */
    public record JackpotS2C(long pool, String winner, long amount, long wonAt) implements CustomPacketPayload {
        public static final Type<JackpotS2C> ID = new Type<>(ModReg.id("decor_jackpot"));
        public static final StreamCodec<RegistryFriendlyByteBuf, JackpotS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_LONG, JackpotS2C::pool, ByteBufCodecs.STRING_UTF8, JackpotS2C::winner,
                ByteBufCodecs.VAR_LONG, JackpotS2C::amount, ByteBufCodecs.VAR_LONG, JackpotS2C::wonAt, JackpotS2C::new);
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** 서버 → 클라이언트: 순위 하나(CasinoRanking.Mode 번호)의 위쪽 줄들. quiet 면 변동 효과 없이 놓는다. */
    public record RanksS2C(int mode, boolean quiet, java.util.List<dev.newyear.countdown.casino.CasinoRanking.Row> rows) implements CustomPacketPayload {
        public static final Type<RanksS2C> ID = new Type<>(ModReg.id("decor_ranks"));
        private static final StreamCodec<io.netty.buffer.ByteBuf, dev.newyear.countdown.casino.CasinoRanking.Row> ROW = StreamCodec.composite(
                net.minecraft.core.UUIDUtil.STREAM_CODEC, dev.newyear.countdown.casino.CasinoRanking.Row::id, ByteBufCodecs.STRING_UTF8, dev.newyear.countdown.casino.CasinoRanking.Row::name,
                ByteBufCodecs.VAR_LONG, dev.newyear.countdown.casino.CasinoRanking.Row::value, dev.newyear.countdown.casino.CasinoRanking.Row::new);
        public static final StreamCodec<RegistryFriendlyByteBuf, RanksS2C> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, RanksS2C::mode, ByteBufCodecs.BOOL, RanksS2C::quiet,
                ROW.apply(ByteBufCodecs.list(dev.newyear.countdown.casino.CasinoRanking.MAX)).cast(), RanksS2C::rows, RanksS2C::new);
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** 서버 → 클라이언트: 조명 그룹 설정과 진행 중인 리허설. 바뀔 때와 접속할 때만. */
    public record GroupsS2C(CompoundTag data) implements CustomPacketPayload {
        public static final Type<GroupsS2C> ID = new Type<>(ModReg.id("decor_groups"));
        public static final StreamCodec<RegistryFriendlyByteBuf, GroupsS2C> CODEC = StreamCodec.composite(ByteBufCodecs.COMPOUND_TAG, GroupsS2C::data, GroupsS2C::new);
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** 서버 → 클라이언트: 한 차원에서 블록 엔티티가 없는 조명들의 소속. */
    public record LightsS2C(String dim, CompoundTag data) implements CustomPacketPayload {
        public static final Type<LightsS2C> ID = new Type<>(ModReg.id("decor_group_lights"));
        public static final StreamCodec<RegistryFriendlyByteBuf, LightsS2C> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, LightsS2C::dim, ByteBufCodecs.COMPOUND_TAG, LightsS2C::data, LightsS2C::new);
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** 클라이언트 → 서버 (관리자): put(그룹 설정), delete, rehearse(number 초 전부터), stop. */
    public record GroupC2S(String op, String name, int number, CompoundTag data) implements CustomPacketPayload {
        public static final Type<GroupC2S> ID = new Type<>(ModReg.id("decor_group_edit"));
        public static final StreamCodec<RegistryFriendlyByteBuf, GroupC2S> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, GroupC2S::op, ByteBufCodecs.STRING_UTF8, GroupC2S::name, ByteBufCodecs.VAR_INT, GroupC2S::number, ByteBufCodecs.COMPOUND_TAG, GroupC2S::data, GroupC2S::new);
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    private static void group(net.minecraft.server.level.ServerPlayer p, GroupC2S e) {
        if (!dev.newyear.countdown.protect.Zones.canManage(p)) return;
        DecorLights all = DecorLights.get(p.level().getServer());
        switch (e.op) {
            case "put" -> all.put(LightGroup.fromNbt(e.data));
            case "delete" -> all.delete(e.name);
            case "rehearse" -> {
                if (e.name.equals(LightRehearsal.ALL) || all.groups().containsKey(e.name)) DecorLights.rehearse(e.name, Math.clamp(e.number, -3600, 3600));
            }
            case "stop" -> DecorLights.stop(e.name);
            default -> {}
        }
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(GroupsS2C.ID, GroupsS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().registerLarge(LightsS2C.ID, LightsS2C.CODEC, 1 << 21);
        PayloadTypeRegistry.serverboundPlay().register(GroupC2S.ID, GroupC2S.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(GroupC2S.ID, (p, ctx) -> group(ctx.player(), p));
        PayloadTypeRegistry.clientboundPlay().register(OpenS2C.ID, OpenS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(JackpotS2C.ID, JackpotS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(RanksS2C.ID, RanksS2C.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(EditC2S.ID, EditC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ItemC2S.ID, ItemC2S.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(EditC2S.ID, (p, ctx) -> DecorTool.edit(ctx.player(), p.pos(), p.state(), p.data(), p.all()));
        ServerPlayNetworking.registerGlobalReceiver(ItemC2S.ID, (p, ctx) -> DecorLinkItem.configure(ctx.player(), p.data()));
    }
}
