package dev.newyear.countdown.casino;

import dev.newyear.countdown.ModReg;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** 핀볼: 당기던 손잡이를 놓았다 (놓은 때의 세기). */
public final class PinballPackets {
    private PinballPackets() {}

    public record LaunchC2S(BlockPos pos, float power) implements CustomPacketPayload {
        public static final Type<LaunchC2S> ID = new Type<>(ModReg.id("pinball_launch"));
        public static final StreamCodec<FriendlyByteBuf, LaunchC2S> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, LaunchC2S::pos, ByteBufCodecs.FLOAT, LaunchC2S::power, LaunchC2S::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public static void register() {
        PayloadTypeRegistry.serverboundPlay().register(LaunchC2S.ID, LaunchC2S.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(LaunchC2S.ID, (payload, ctx) -> {
            ServerPlayer p = ctx.player();
            if (p.distanceToSqr(Vec3.atCenterOf(payload.pos())) > 16 * 16 || !p.level().hasChunkAt(payload.pos())) return;
            if (p.level().getBlockEntity(payload.pos()) instanceof PinballBlockEntity be) be.release(p, payload.power());
        });
    }
}
