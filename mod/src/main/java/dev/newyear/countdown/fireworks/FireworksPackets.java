package dev.newyear.countdown.fireworks;

import dev.newyear.countdown.ModReg;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * 불꽃 쇼 패킷. 쇼마다 대본 전체와 시작 시각(서버 시계)을 한 번만 보낸다.
 * 별 하나하나는 보내지 않고, 클라이언트가 같은 대본·시드로 같은 장면을 계산한다.
 */
public final class FireworksPackets {
    public static final int MAX_JSON = 1 << 20;

    private FireworksPackets() {}

    /** 쇼 시작(또는 진행 중인 쇼 알리기). startMs 는 서버 시계 기준 쇼의 0초. */
    public record ShowS2C(int id, String json, long startMs, String dimension, double x, double y, double z, float yaw, long seed)
            implements CustomPacketPayload {
        public static final Type<ShowS2C> ID = new Type<>(ModReg.id("fireworks_show"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ShowS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, ShowS2C::id,
                ByteBufCodecs.stringUtf8(MAX_JSON), ShowS2C::json,
                ByteBufCodecs.VAR_LONG, ShowS2C::startMs,
                ByteBufCodecs.STRING_UTF8, ShowS2C::dimension,
                ByteBufCodecs.DOUBLE, ShowS2C::x,
                ByteBufCodecs.DOUBLE, ShowS2C::y,
                ByteBufCodecs.DOUBLE, ShowS2C::z,
                ByteBufCodecs.FLOAT, ShowS2C::yaw,
                ByteBufCodecs.LONG, ShowS2C::seed,
                ShowS2C::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /** 쇼 멈추기. id = -1 이면 모두. */
    public record StopS2C(int id) implements CustomPacketPayload {
        public static final Type<StopS2C> ID = new Type<>(ModReg.id("fireworks_stop"));
        public static final StreamCodec<RegistryFriendlyByteBuf, StopS2C> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, StopS2C::id, StopS2C::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(ShowS2C.ID, ShowS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(StopS2C.ID, StopS2C.CODEC);
    }
}
