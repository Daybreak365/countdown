package dev.newyear.countdown.protect;

import dev.newyear.countdown.ModReg;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;

/** 보호 구역 패킷: 목록 알리기, 설정 창 열기, 고치기. */
public final class ZonePackets {
    private ZonePackets() {}

    /** 서버 → 클라이언트: 모든 구역, 내가 편집 모드인지, 구역을 관리할 수 있는지. */
    public record SyncS2C(CompoundTag zones, boolean editing, boolean manage) implements CustomPacketPayload {
        public static final Type<SyncS2C> ID = new Type<>(ModReg.id("zones"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SyncS2C> CODEC = StreamCodec.composite(ByteBufCodecs.COMPOUND_TAG, SyncS2C::zones, ByteBufCodecs.BOOL, SyncS2C::editing, ByteBufCodecs.BOOL, SyncS2C::manage, SyncS2C::new);
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    /** 클라이언트 → 서버. op: put(만들기·고치기), remove, edit(편집 모드 켜고 끄기), corner(고른 모서리 알려 주기). */
    public record EditC2S(String op, String name, CompoundTag zone) implements CustomPacketPayload {
        public static final Type<EditC2S> ID = new Type<>(ModReg.id("zone_edit"));
        public static final StreamCodec<RegistryFriendlyByteBuf, EditC2S> CODEC = StreamCodec.composite(ByteBufCodecs.STRING_UTF8, EditC2S::op, ByteBufCodecs.STRING_UTF8, EditC2S::name, ByteBufCodecs.COMPOUND_TAG, EditC2S::zone, EditC2S::new);
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    static void register() {
        PayloadTypeRegistry.clientboundPlay().register(SyncS2C.ID, SyncS2C.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(EditC2S.ID, EditC2S.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(EditC2S.ID, (p, ctx) -> edit(ctx.player(), p));
    }

    private static void edit(ServerPlayer p, EditC2S e) {
        if (!Zones.canManage(p)) return;
        var server = p.level().getServer();
        Zones z = Zones.get(server);
        switch (e.op) {
            case "put" -> {
                Zone q = Zone.fromNbt(e.zone);
                if (q == null || z.all().size() >= 64 && z.find(q.name()) == null) return;
                // 구역은 지금 있는 차원에만 만들 수 있고, 이미 있는 것은 제 차원을 지킨다
                Zone was = z.find(q.name());
                Zone made = Zone.of(q.name(), was != null ? was.dim() : Zones.dim(p.level()), q.min(), q.max());
                made.flags().putAll(q.flags());
                z.put(server, made);
            }
            case "remove" -> z.remove(server, e.name);
            case "edit" -> Zones.setEditing(p, !Zones.editing(p));
            default -> {}
        }
    }

    /** 고른 두 모서리를 물건에 적어 둔다. */
    static CompoundTag corners(BlockPos a, BlockPos b) {
        CompoundTag t = new CompoundTag();
        if (a != null) t.putLong("A", a.asLong());
        if (b != null) t.putLong("B", b.asLong());
        return t;
    }
}
