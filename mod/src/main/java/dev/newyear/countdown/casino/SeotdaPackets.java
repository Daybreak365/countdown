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

    /** hand = 내 패 세 장, 공개한 장, 고른 두 장을 5비트씩 (없으면 0). */
    public record HandS2C(BlockPos pos, int deal, int seat, int hand) implements CustomPacketPayload {
        public static final Type<HandS2C> ID = new Type<>(ModReg.id("seotda_hand3"));
        public static final StreamCodec<RegistryFriendlyByteBuf, HandS2C> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, HandS2C::pos, ByteBufCodecs.VAR_INT, HandS2C::deal,
                ByteBufCodecs.VAR_INT, HandS2C::seat, ByteBufCodecs.INT, HandS2C::hand, HandS2C::new);

        public static int pack(int[] cards, int shown, int pick) {
            int v = shown + 1 << 15 | pick + 1 << 20;
            for (int k = 0; k < SeotdaRules.HAND; k++) v |= cards[k] + 1 << 5 * k;
            return v;
        }

        /** {첫 장, 둘째 장, 셋째 장, 공개한 장, 고른 두 장}, 없으면 -1. */
        public int[] unpack() {
            int[] out = new int[5];
            int[] most = {SeotdaRules.CARDS, SeotdaRules.CARDS, SeotdaRules.CARDS, 2, SeotdaRules.PAIRS.length};
            for (int k = 0; k < out.length; k++) out[k] = Math.min(most[k], hand >> 5 * k & 31) - 1;
            return out;
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(HandS2C.ID, HandS2C.CODEC);
    }
}
