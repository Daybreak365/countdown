package dev.newyear.countdown.casino;

import dev.newyear.countdown.ModReg;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 섯다: 내 패는 나에게만 보낸다. */
public final class SeotdaPackets {
    private SeotdaPackets() {}

    public record HandS2C(BlockPos pos, int deal, int seat, int c0, int c1) implements CustomPacketPayload {
        public static final Type<HandS2C> ID = new Type<>(ModReg.id("seotda_hand"));
        public static final StreamCodec<RegistryFriendlyByteBuf, HandS2C> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, HandS2C::pos, ByteBufCodecs.VAR_INT, HandS2C::deal,
                ByteBufCodecs.VAR_INT, HandS2C::seat, ByteBufCodecs.INT, HandS2C::c0, ByteBufCodecs.INT, HandS2C::c1, HandS2C::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(HandS2C.ID, HandS2C.CODEC);
    }
}
