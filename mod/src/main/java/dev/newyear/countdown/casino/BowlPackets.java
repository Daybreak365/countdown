package dev.newyear.countdown.casino;

import dev.newyear.countdown.ModReg;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** 볼링: 겨누는 모습과 걸어 나가기, 공 놓기. */
public final class BowlPackets {
    private BowlPackets() {}

    /** 겨누는 모습 (바뀔 때마다). running = 걸어 나가는 중. */
    public record AimC2S(BlockPos pos, double x, double slope, double spin, boolean stance, boolean running) implements CustomPacketPayload {
        public static final Type<AimC2S> ID = new Type<>(ModReg.id("bowl_aim"));
        public static final StreamCodec<FriendlyByteBuf, AimC2S> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, AimC2S::pos, ByteBufCodecs.DOUBLE, AimC2S::x, ByteBufCodecs.DOUBLE, AimC2S::slope,
                ByteBufCodecs.DOUBLE, AimC2S::spin, ByteBufCodecs.BOOL, AimC2S::stance, ByteBufCodecs.BOOL, AimC2S::running, AimC2S::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /** 다른 사람이 겨누는 모습. runAt = 걸어 나가기 시작한 때. */
    public record AimS2C(BlockPos pos, double x, double slope, double spin, boolean stance, long runAt) implements CustomPacketPayload {
        public static final Type<AimS2C> ID = new Type<>(ModReg.id("bowl_aim_show"));
        public static final StreamCodec<FriendlyByteBuf, AimS2C> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, AimS2C::pos, ByteBufCodecs.DOUBLE, AimS2C::x, ByteBufCodecs.DOUBLE, AimS2C::slope,
                ByteBufCodecs.DOUBLE, AimS2C::spin, ByteBufCodecs.BOOL, AimS2C::stance, ByteBufCodecs.LONG, AimS2C::runAt, AimS2C::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /** 공을 놓았다. off = 가장 좋은 때에서 어긋난 틱. */
    public record RollC2S(BlockPos pos, double x, double slope, double spin, float off) implements CustomPacketPayload {
        public static final Type<RollC2S> ID = new Type<>(ModReg.id("bowl_roll"));
        public static final StreamCodec<FriendlyByteBuf, RollC2S> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, RollC2S::pos, ByteBufCodecs.DOUBLE, RollC2S::x, ByteBufCodecs.DOUBLE, RollC2S::slope,
                ByteBufCodecs.DOUBLE, RollC2S::spin, ByteBufCodecs.FLOAT, RollC2S::off, RollC2S::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(AimC2S.ID, AimC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(RollC2S.ID, RollC2S.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(AimS2C.ID, AimS2C.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(AimC2S.ID, (a, ctx) -> {
            BowlBlockEntity be = PoolPackets.near(ctx.player(), a.pos(), BowlBlockEntity.class);
            if (be == null || !be.aim(ctx.player(), a)) return;
            AimS2C show = new AimS2C(a.pos(), be.aimX, be.aimSlope, be.aimSpin, be.stance, be.runAt);
            for (ServerPlayer q : PlayerLookup.tracking(be)) if (q != ctx.player()) ServerPlayNetworking.send(q, show);
        });
        ServerPlayNetworking.registerGlobalReceiver(RollC2S.ID, (r, ctx) -> {
            BowlBlockEntity be = PoolPackets.near(ctx.player(), r.pos(), BowlBlockEntity.class);
            if (be != null) be.roll(ctx.player(), r);
        });
    }
}
