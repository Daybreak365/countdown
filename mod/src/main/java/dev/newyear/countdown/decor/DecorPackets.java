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

    /** 클라이언트 → 서버: 블록 상태(State)와 설정(Data)을 바꿔 달라. */
    public record EditC2S(BlockPos pos, CompoundTag state, CompoundTag data) implements CustomPacketPayload {
        public static final Type<EditC2S> ID = new Type<>(ModReg.id("decor_edit"));
        public static final StreamCodec<RegistryFriendlyByteBuf, EditC2S> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, EditC2S::pos, ByteBufCodecs.COMPOUND_TAG, EditC2S::state, ByteBufCodecs.COMPOUND_TAG, EditC2S::data, EditC2S::new);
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

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(OpenS2C.ID, OpenS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(JackpotS2C.ID, JackpotS2C.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(EditC2S.ID, EditC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ItemC2S.ID, ItemC2S.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(EditC2S.ID, (p, ctx) -> DecorTool.edit(ctx.player(), p.pos(), p.state(), p.data()));
        ServerPlayNetworking.registerGlobalReceiver(ItemC2S.ID, (p, ctx) -> DecorLinkItem.configure(ctx.player(), p.data()));
    }
}
