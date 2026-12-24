package dev.newyear.countdown.cigar;

import dev.newyear.countdown.ModReg;
import io.netty.buffer.ByteBuf;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** 시가: 누가 무엇을 하고 있는지와, 재가 떨어진 일. */
public final class CigarPackets {
    private CigarPackets() {}

    /** 플레이어가 하려는 일. */
    public static final int DOWN = 0, UP = 1, TAP = 2, INSPECT = 3, MOUTH = 4, BAND = 5, STOP = 6, TRAY = 7, DROP = 8;

    public record DoC2S(int what) implements CustomPacketPayload {
        public static final Type<DoC2S> ID = new Type<>(ModReg.id("cigar_do"));
        public static final StreamCodec<ByteBuf, DoC2S> CODEC = ByteBufCodecs.VAR_INT.map(DoC2S::new, DoC2S::what);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /** 손에 든 도구 (0 = 기본): 1 토치 라이터, 2 V 커터. 4 = 왼손으로 피운다 (짠 테이블). */
    public static final int TORCH = 1, VCUT = 2, LEFT = 4, SHIELD = 8;

    /** 한 사람의 시가. act 가 NONE 이면 치운다. start = 동작을 시작한 게임 시각, held = 빤 시간(초), tray = 상대하는 재떨이. */
    public record StateS2C(int entity, CigarData data, boolean lit, int act, long start, float held, int kit, BlockPos tray, int slot) implements CustomPacketPayload {
        public static final Type<StateS2C> ID = new Type<>(ModReg.id("cigar_state"));
        public static final StreamCodec<ByteBuf, StateS2C> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, StateS2C::entity, CigarData.STREAM, StateS2C::data, ByteBufCodecs.BOOL, StateS2C::lit,
                ByteBufCodecs.VAR_INT, StateS2C::act, ByteBufCodecs.VAR_LONG, StateS2C::start, ByteBufCodecs.FLOAT, StateS2C::held, ByteBufCodecs.VAR_INT, StateS2C::kit,
                BlockPos.STREAM_CODEC, StateS2C::tray, ByteBufCodecs.VAR_INT, StateS2C::slot, StateS2C::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /** 재가 떨어졌다: 얼마나(mm), 왜 (0 무게·흔들림, 1 손가락으로 톡, 2 재떨이에 톡, 3 물에 젖어 꺼짐, 4 다 타서 꺼짐). */
    public record AshS2C(int entity, float length, int why) implements CustomPacketPayload {
        public static final Type<AshS2C> ID = new Type<>(ModReg.id("cigar_ash"));
        public static final StreamCodec<ByteBuf, AshS2C> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, AshS2C::entity, ByteBufCodecs.FLOAT, AshS2C::length, ByteBufCodecs.VAR_INT, AshS2C::why, AshS2C::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    static void register() {
        PayloadTypeRegistry.serverboundPlay().register(DoC2S.ID, DoC2S.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(StateS2C.ID, StateS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(AshS2C.ID, AshS2C.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DoC2S.ID, (m, ctx) -> Cigars.act(ctx.player(), m.what()));
    }
}
