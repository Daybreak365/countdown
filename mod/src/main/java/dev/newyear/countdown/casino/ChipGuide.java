package dev.newyear.countdown.casino;

import dev.newyear.countdown.ModReg;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * 첫 칩 안내: 쪼갤 수 있는 칩(철 이상)이 처음 가방에 들어온 순간, 칩을 쪼개고 합치는 법을 화면에 한 번 띄운다 (한 사람에 한 번).
 * 받은 길(교환소·줍기·당첨·상자)을 가리지 않도록 가방을 들여다본다. 그림은 클라이언트의 ChipGuideHud 가 그린다.
 */
public final class ChipGuide {
    /** 안내를 띄운다, 쪼갰다, 합쳤다. */
    public static final int SHOW = 0, SPLIT = 1, MERGED = 2;

    /** tier = 띄울 때 보기로 쓸 칩 (가진 것 중 가장 큰 칩). */
    public record StepS2C(int step, int tier) implements CustomPacketPayload {
        public static final Type<StepS2C> ID = new Type<>(ModReg.id("chip_guide"));
        public static final StreamCodec<RegistryFriendlyByteBuf, StepS2C> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, StepS2C::step, ByteBufCodecs.VAR_INT, StepS2C::tier, StepS2C::new);
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    private ChipGuide() {}

    static void init() {
        PayloadTypeRegistry.clientboundPlay().register(StepS2C.ID, StepS2C.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 10 == 0) look(server);
        });
    }

    private static void look(MinecraftServer server) {
        CasinoData data = CasinoData.get(server);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            CasinoData.Account a = data.account(p.getUUID());
            if (a.chipGuide || !ServerPlayNetworking.canSend(p, StepS2C.ID)) continue;
            int tier = 0;
            for (int i = 0; i < p.getInventory().getContainerSize(); i++) tier = Math.max(tier, Casino.tierOf(p.getInventory().getItem(i)));
            if (tier == 0) continue;
            a.chipGuide = true;
            data.touch();
            send(p, SHOW, tier);
        }
    }

    /** 칩을 쪼개거나 합쳤다: 안내가 떠 있으면 그 줄에 표시가 켜진다. */
    static void send(ServerPlayer p, int step, int tier) {
        if (ServerPlayNetworking.canSend(p, StepS2C.ID)) ServerPlayNetworking.send(p, new StepS2C(step, tier));
    }
}
