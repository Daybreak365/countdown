package dev.newyear.countdown.casino;

import dev.newyear.countdown.ModReg;
import java.util.List;
import java.util.stream.LongStream;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/**
 * 칩 보관함: 가방 화면 아래에 붙는 칩 전용 저장 공간. 칩 종류마다 한 칸이고 개수 제한이 없으며, 가방이 아니라 서버의 카지노 기록
 * ({@link CasinoData.Account#pouch})에 있으므로 쓰러져도 떨어지지 않는다.
 *
 * <p>보관함의 칩은 꺼내야 쓸 수 있다: 베팅·소원·상점은 가방의 칩만 본다. 재산이기는 하므로 빈털터리인지 볼 때는 함께 센다.
 * 화면은 무엇을 눌렀는지만 보내고, 칩을 옮기는 일은 모두 서버가 자기 가방과 커서를 보고 한다.
 */
public final class ChipPouch {
    /** 한 묶음 집기, 절반 집기, 한 묶음 가방으로, 집은 칩 모두 넣기, 집은 칩 하나 넣기, 가방의 칩 모두 넣기. */
    public static final int TAKE = 0, TAKE_HALF = 1, TAKE_TO_BAG = 2, PUT = 3, PUT_ONE = 4, PUT_ALL = 5;

    public record ActC2S(int action, int tier) implements CustomPacketPayload {
        public static final Type<ActC2S> ID = new Type<>(ModReg.id("chip_pouch_act"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ActC2S> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, ActC2S::action, ByteBufCodecs.VAR_INT, ActC2S::tier, ActC2S::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /** 보관함에 든 칩 개수 (단계 순서). */
    public record StateS2C(List<Long> counts) implements CustomPacketPayload {
        public static final Type<StateS2C> ID = new Type<>(ModReg.id("chip_pouch"));
        public static final StreamCodec<RegistryFriendlyByteBuf, StateS2C> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_LONG.apply(ByteBufCodecs.list(64)), StateS2C::counts, StateS2C::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    private ChipPouch() {}

    static void init() {
        PayloadTypeRegistry.serverboundPlay().register(ActC2S.ID, ActC2S.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(StateS2C.ID, StateS2C.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(ActC2S.ID, (payload, ctx) -> act(ctx.player(), payload.action(), payload.tier()));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> sync(handler.player));
    }

    public static long value(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        return server == null ? 0 : CasinoData.get(server).account(p.getUUID()).pouchValue();
    }

    private static void sync(ServerPlayer p) {
        if (!ServerPlayNetworking.canSend(p, StateS2C.ID)) return;
        ServerPlayNetworking.send(p, new StateS2C(LongStream.of(CasinoData.get(p.level().getServer()).account(p.getUUID()).pouch).boxed().toList()));
    }

    private static void act(ServerPlayer p, int action, int tier) {
        MinecraftServer server = p.level().getServer();
        // 자기 가방 화면에서만. 크리에이티브의 가방과 커서는 클라이언트가 정하므로 서버가 옮길 수 없다
        if (server == null || !p.isAlive() || p.isSpectator() || p.hasInfiniteMaterials() || p.containerMenu != p.inventoryMenu) return;
        CasinoData data = CasinoData.get(server);
        CasinoData.Account a = data.account(p.getUUID());
        ItemStack held = p.inventoryMenu.getCarried();
        boolean moved = switch (action) {
            case TAKE, TAKE_HALF, TAKE_TO_BAG -> tier >= 0 && tier < CasinoChips.TIERS && take(p, a, action, tier, held);
            case PUT, PUT_ONE -> put(a, held, action == PUT ? held.getCount() : 1);
            case PUT_ALL -> putAll(p.getInventory(), a);
            default -> false;
        };
        if (moved) {
            a.name = p.getGameProfile().name();
            data.touch();
            p.getInventory().setChanged();
            p.level().playSound(null, p.getX(), p.getY(), p.getZ(), Casino.CHIP, SoundSource.PLAYERS, 0.5f, action >= PUT ? 0.95f : 1.2f);
        }
        p.inventoryMenu.broadcastChanges();
        sync(p);
    }

    private static boolean take(ServerPlayer p, CasinoData.Account a, int action, int tier, ItemStack held) {
        int max = Casino.chip(tier).getDefaultMaxStackSize(), n = amount(a.pouch[tier], max, action == TAKE_HALF);
        if (n <= 0) return false;
        ItemStack out = new ItemStack(Casino.chip(tier), n);
        if (action == TAKE_TO_BAG) {
            p.getInventory().add(out);   // 들어간 만큼 out 이 준다
            n -= out.getCount();
        } else {
            if (!held.isEmpty()) return false;
            p.inventoryMenu.setCarried(out);
        }
        a.pouch[tier] -= n;
        return n > 0;
    }

    /** 한 번에 꺼내는 개수: 한 묶음까지, 절반이면 그 절반(올림). 바닐라 칸을 누를 때와 같다. */
    static int amount(long have, int max, boolean half) {
        int n = (int) Math.clamp(have, 0, max);
        return half ? (n + 1) / 2 : n;
    }

    /** 칩 묶음에서 n 개를 보관함으로 옮긴다. 칩이 아니면 아무것도 하지 않는다. */
    private static boolean put(CasinoData.Account a, ItemStack s, int n) {
        int tier = Casino.tierOf(s);
        if (tier < 0 || n <= 0) return false;
        n = Math.min(n, s.getCount());
        a.pouch[tier] += n;
        s.shrink(n);
        return true;
    }

    private static boolean putAll(Inventory inv, CasinoData.Account a) {
        boolean any = false;
        for (int i = 0; i < inv.getContainerSize(); i++) any |= put(a, inv.getItem(i), Integer.MAX_VALUE);
        return any;
    }
}
