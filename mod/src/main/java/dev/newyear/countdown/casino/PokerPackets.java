package dev.newyear.countdown.casino;

import dev.newyear.countdown.ModReg;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * 포커 테이블 패킷. 모든 패킷은 테이블 기준 블록 위치로 대상을 정한다.
 * HoleS2C — 내 개인 카드 두 장 (그 자리 주인에게만; 블록 엔티티 동기화에는 엎은 카드로 간다).
 * AskS2C — 금액 창을 연다 (바이인·칩 더 올리기·레이즈·앤티). values 는 {최소, 최대, 처음 값, 프리셋…}.
 * AmountC2S — 금액 창에서 고른 금액. 서버가 자리·차례·금액을 모두 다시 확인한다.
 */
public final class PokerPackets {
    private PokerPackets() {}

    public record HoleS2C(BlockPos pos, int hand, int seat, int c0, int c1) implements CustomPacketPayload {
        public static final Type<HoleS2C> ID = new Type<>(ModReg.id("poker_hole"));
        public static final StreamCodec<RegistryFriendlyByteBuf, HoleS2C> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, HoleS2C::pos,
                ByteBufCodecs.VAR_INT, HoleS2C::hand,
                ByteBufCodecs.VAR_INT, HoleS2C::seat,
                ByteBufCodecs.INT, HoleS2C::c0,
                ByteBufCodecs.INT, HoleS2C::c1,
                HoleS2C::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record AskS2C(BlockPos pos, int mode, int seat, long[] values) implements CustomPacketPayload {
        public static final Type<AskS2C> ID = new Type<>(ModReg.id("poker_ask"));
        public static final StreamCodec<RegistryFriendlyByteBuf, AskS2C> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, AskS2C::pos,
                ByteBufCodecs.VAR_INT, AskS2C::mode,
                ByteBufCodecs.VAR_INT, AskS2C::seat,
                ByteBufCodecs.LONG_ARRAY, AskS2C::values,
                AskS2C::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record AmountC2S(BlockPos pos, int mode, int seat, long amount) implements CustomPacketPayload {
        public static final Type<AmountC2S> ID = new Type<>(ModReg.id("poker_amount"));
        public static final StreamCodec<RegistryFriendlyByteBuf, AmountC2S> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, AmountC2S::pos,
                ByteBufCodecs.VAR_INT, AmountC2S::mode,
                ByteBufCodecs.VAR_INT, AmountC2S::seat,
                ByteBufCodecs.VAR_LONG, AmountC2S::amount,
                AmountC2S::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public static void register() {
        PayloadTypeRegistry.clientboundPlay().register(HoleS2C.ID, HoleS2C.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(AskS2C.ID, AskS2C.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(AmountC2S.ID, AmountC2S.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(AmountC2S.ID, (payload, ctx) -> {
            ServerPlayer p = ctx.player();
            if (p.distanceToSqr(Vec3.atCenterOf(payload.pos())) > 16 * 16) return;
            ServerLevel world = p.level();
            if (!world.hasChunkAt(payload.pos())) return;
            if (world.getBlockEntity(payload.pos()) instanceof PokerBlockEntity be) be.amount(p, payload.mode(), payload.seat(), payload.amount());
        });
    }
}
