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
import net.minecraft.world.phys.Vec3;

/** 포켓볼과 다트: 겨누는 모습, 치기, 던지기. */
public final class PoolPackets {
    private PoolPackets() {}

    /** 겨누는 모습 (바뀔 때마다). 방향, 큐볼 자리(옮길 수 있을 때만 쓴다), 당긴 만큼, 당점, 몸을 숙이고 있는지. */
    public record AimC2S(BlockPos pos, double dx, double dz, double cueX, double cueZ, float pull, float side, float top, boolean stance) implements CustomPacketPayload {
        public static final Type<AimC2S> ID = new Type<>(ModReg.id("pool_aim"));
        public static final StreamCodec<FriendlyByteBuf, AimC2S> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, AimC2S::pos, ByteBufCodecs.DOUBLE, AimC2S::dx, ByteBufCodecs.DOUBLE, AimC2S::dz,
                ByteBufCodecs.DOUBLE, AimC2S::cueX, ByteBufCodecs.DOUBLE, AimC2S::cueZ, ByteBufCodecs.FLOAT, AimC2S::pull, ByteBufCodecs.FLOAT, AimC2S::side, ByteBufCodecs.FLOAT, AimC2S::top, ByteBufCodecs.BOOL, AimC2S::stance, AimC2S::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /** 다른 사람이 겨누는 모습. */
    public record AimS2C(AimC2S aim) implements CustomPacketPayload {
        public static final Type<AimS2C> ID = new Type<>(ModReg.id("pool_aim_show"));
        public static final StreamCodec<FriendlyByteBuf, AimS2C> CODEC = AimC2S.CODEC.map(AimS2C::new, AimS2C::aim);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public record ShootC2S(BlockPos pos, double dx, double dz, double cueX, double cueZ, float power, float side, float top) implements CustomPacketPayload {
        public static final Type<ShootC2S> ID = new Type<>(ModReg.id("pool_shoot"));
        public static final StreamCodec<FriendlyByteBuf, ShootC2S> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, ShootC2S::pos, ByteBufCodecs.DOUBLE, ShootC2S::dx, ByteBufCodecs.DOUBLE, ShootC2S::dz,
                ByteBufCodecs.DOUBLE, ShootC2S::cueX, ByteBufCodecs.DOUBLE, ShootC2S::cueZ, ByteBufCodecs.FLOAT, ShootC2S::power, ByteBufCodecs.FLOAT, ShootC2S::side, ByteBufCodecs.FLOAT, ShootC2S::top, ShootC2S::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /** 다트를 겨누기 시작했거나(on) 그만두었다. */
    public record DartAimC2S(BlockPos pos, boolean on) implements CustomPacketPayload {
        public static final Type<DartAimC2S> ID = new Type<>(ModReg.id("dart_aim"));
        public static final StreamCodec<FriendlyByteBuf, DartAimC2S> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, DartAimC2S::pos, ByteBufCodecs.BOOL, DartAimC2S::on, DartAimC2S::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /** 다트를 놓았다: 겨눈 자리(다트판 좌표)와 겨눈 틱. */
    public record DartThrowC2S(BlockPos pos, float x, float y, float held) implements CustomPacketPayload {
        public static final Type<DartThrowC2S> ID = new Type<>(ModReg.id("dart_throw"));
        public static final StreamCodec<FriendlyByteBuf, DartThrowC2S> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, DartThrowC2S::pos, ByteBufCodecs.FLOAT, DartThrowC2S::x, ByteBufCodecs.FLOAT, DartThrowC2S::y,
                ByteBufCodecs.FLOAT, DartThrowC2S::held, DartThrowC2S::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(AimC2S.ID, AimC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(ShootC2S.ID, ShootC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(DartAimC2S.ID, DartAimC2S.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(DartThrowC2S.ID, DartThrowC2S.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(AimS2C.ID, AimS2C.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(AimC2S.ID, (a, ctx) -> {
            PoolBlockEntity be = near(ctx.player(), a.pos(), PoolBlockEntity.class);
            if (be == null || !be.aim(ctx.player(), a)) return;
            AimS2C show = new AimS2C(new AimC2S(a.pos(), be.aimX, be.aimZ, be.x[0], be.z[0], be.pull, be.side, be.top, be.stance));
            for (ServerPlayer q : PlayerLookup.tracking(be)) if (q != ctx.player()) ServerPlayNetworking.send(q, show);
        });
        ServerPlayNetworking.registerGlobalReceiver(ShootC2S.ID, (s, ctx) -> {
            PoolBlockEntity be = near(ctx.player(), s.pos(), PoolBlockEntity.class);
            if (be != null) be.shoot(ctx.player(), s);
        });
        ServerPlayNetworking.registerGlobalReceiver(DartAimC2S.ID, (a, ctx) -> {
            DartsBlockEntity be = near(ctx.player(), a.pos(), DartsBlockEntity.class);
            if (be != null) be.aim(ctx.player(), a.on());
        });
        ServerPlayNetworking.registerGlobalReceiver(DartThrowC2S.ID, (t, ctx) -> {
            DartsBlockEntity be = near(ctx.player(), t.pos(), DartsBlockEntity.class);
            if (be != null) be.toss(ctx.player(), t.x(), t.y(), t.held());
        });
    }

    private static <T> T near(ServerPlayer p, BlockPos pos, Class<T> type) {
        if (p.distanceToSqr(Vec3.atCenterOf(pos)) > 16 * 16 || !p.level().hasChunkAt(pos)) return null;
        Object be = p.level().getBlockEntity(pos);
        return type.isInstance(be) ? type.cast(be) : null;
    }
}
