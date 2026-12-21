package dev.newyear.countdown.casino;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.ai.script.ScriptApi;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import java.security.SecureRandom;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.phys.Vec3;

/**
 * 복권 판매 · 긁기 기록 · 정산 (서버 권위). 판매대(LotteryBlockEntity)와 긁는 화면의 패킷(RevealC2S)이 여기로 온다.
 *
 * <ul>
 *   <li>사기: 진열장 칸을 누르면 한 장, 웅크리고 누르면 다섯 장. 칩은 가방에서 바로 낸다. 회차의 다음 등수를 꺼내 그 등수가 나오는 칸 배치를
 *       만들고, 장부에 적은 복권 아이템을 준다.</li>
 *   <li>긁기: 클라이언트가 칸이 드러날 때마다 알린다. 서버는 아이템에 드러난 칸을 적고, 다 긁으면 장부에 적는다.
 *       1·2등이면 서버 전체에 알리고 전광판의 "남음"이 준다.</li>
 *   <li>꽝: 다 긁은 꽝 복권은 긁는 화면을 닫을 때 사라진다 (DiscardC2S).</li>
 *   <li>정산: 종·점원을 누르면 가방의 다 긁은 복권을 모두 본다. 당첨은 칩으로 바꿔 주고, 남아 있던 꽝은 치운다.</li>
 * </ul>
 */
public final class Lottery {
    private Lottery() {}

    private static final SecureRandom RNG = new SecureRandom();
    private static final String K = "casino.newyearcountdown.lottery.";

    public static void init() {
        PayloadTypeRegistry.serverboundPlay().register(DiscardC2S.ID, DiscardC2S.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(DiscardC2S.ID, (payload, ctx) -> discard(ctx.player(), payload.id()));
        PayloadTypeRegistry.serverboundPlay().register(RevealC2S.ID, RevealC2S.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(RevealC2S.ID, (payload, ctx) -> reveal(ctx.player(), payload.id(), payload.mask()));
    }

    /** 긁는 화면 → 서버: 발행 번호 id 인 복권의 칸 mask 가 드러났다. */
    public record RevealC2S(long id, int mask) implements CustomPacketPayload {
        public static final Type<RevealC2S> ID = new Type<>(ModReg.id("lottery_reveal"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RevealC2S> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_LONG, RevealC2S::id,
                ByteBufCodecs.VAR_INT, RevealC2S::mask,
                RevealC2S::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    /** 긁는 화면 → 서버: 다 긁은 꽝 복권 id 의 화면을 닫았다. */
    public record DiscardC2S(long id) implements CustomPacketPayload {
        public static final Type<DiscardC2S> ID = new Type<>(ModReg.id("lottery_discard"));
        public static final StreamCodec<RegistryFriendlyByteBuf, DiscardC2S> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_LONG, DiscardC2S::id,
                DiscardC2S::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return ID;
        }
    }

    public static Component typeName(int type) {
        return Component.translatable(K + "type." + LotteryRules.IDS[type]);
    }

    // ------------------------------------------------------------------ 사기

    public static void buy(ServerPlayer p, LotteryBlockEntity be, int type, int want) {
        if (!(p.level() instanceof ServerLevel sl)) return;
        MinecraftServer server = sl.getServer();
        long price = LotteryRules.PRICE[type];
        long held = CasinoBank.chipValue(p);
        int n = (int) Math.min(want, held / price);
        if (n <= 0) {
            p.sendOverlayMessage(Component.translatable(K + "need_chips", typeName(type), CasinoChips.format(price), CasinoChips.format(held)));
            playAt(sl, be.world(LotteryBooth.SNOW_X, LotteryBooth.NECK_Y, LotteryBooth.SNOW_Z + 0.3), SoundEvents.VILLAGER_NO, 0.4f, 1.6f);
            return;
        }
        long cost = price * n;
        if (!CasinoBank.pay(p, cost)) return;
        LotteryData d = LotteryData.get(server);
        String name = p.getGameProfile().name();
        for (int i = 0; i < n; i++) {
            LotteryData.Series s = d.current(type, RNG, null);
            int tier = s.pool[s.sold++];
            long id = d.nextId++;
            LotteryData.Ticket t = new LotteryData.Ticket();
            t.type = type;
            t.series = s.no;
            t.tier = tier;
            t.booth = be.getBlockPos().asLong();
            d.tickets.put(id, t);
            ItemStack ticket = LotteryTicketItem.create(type, id, s.no, s.sold, LotteryRules.generate(type, tier, RNG));
            p.getInventory().placeItemBackInInventory(ticket, Prediction.SERVER_ONLY);
            if (s.left() == 0) {
                int done = s.no;
                d.current(type, RNG, null);   // 다 팔렸으면 다음 회차를 바로 연다
                server.getPlayerList().broadcastSystemMessage(Component.translatable(K + "series.new", typeName(type), done, done + 1)
                        .withStyle(ChatFormatting.AQUA), false);
            }
        }
        d.touch();
        CasinoBank.record(server, p.getUUID(), name, cost, 0);
        Component msg = Component.translatable(K + "bought", typeName(type), n, CasinoChips.format(cost));
        if (n < want) msg = Component.translatable(K + "bought.short", typeName(type), n, CasinoChips.format(cost));
        p.sendOverlayMessage(msg);
        be.saleAt = sl.getGameTime();
        be.saleType = type;
        Vec3 at = be.world(LotteryBooth.CASE_X0 + (type + 0.5) * LotteryBooth.SLOT_W, LotteryBooth.TOP + 0.15, 0.1);
        playAt(sl, at, Casino.LOTTERY_TEAR, 0.8f, 0.95f + sl.getRandom().nextFloat() * 0.1f);
        playAt(sl, at, Casino.CHIP, 0.5f, 1.1f);
        be.refresh(sl);
        be.sync();
    }

    // ------------------------------------------------------------------ 긁기

    static void reveal(ServerPlayer p, long id, int mask) {
        Inventory inv = p.getInventory();
        int slot = LotteryTicketItem.find(inv, id);
        if (slot < 0) return;
        ItemStack stack = inv.getItem(slot);
        LotteryTicketItem.Data d = LotteryTicketItem.read(stack);
        if (d == null) return;
        int r = d.revealed() | (mask & d.full());
        boolean done = r == d.full();
        if (r == d.revealed() && done == d.done()) return;
        LotteryTicketItem.write(stack, r, done || d.done());
        inv.setChanged();
        if (done && !d.done()) finished(p, d);
    }

    /** 복권 한 장을 다 긁었다: 장부에 적고, 큰 당첨은 서버 전체에 알린다. */
    private static void finished(ServerPlayer p, LotteryTicketItem.Data item) {
        MinecraftServer server = p.level().getServer();
        if (server == null) return;
        LotteryData d = LotteryData.get(server);
        LotteryData.Ticket t = d.tickets.get(item.id());
        if (t == null || t.done) return;
        t.done = true;
        LotteryData.Series s = d.series[t.type];
        if (s.no == t.series && t.tier < LotteryRules.TIERS) s.hidden[t.tier] = Math.max(0, s.hidden[t.tier] - 1);
        long prize = LotteryRules.prizeOfTier(t.type, t.tier);
        String name = p.getGameProfile().name();
        if (t.tier == 0) {
            d.boothWins.merge(t.booth, 1, Integer::sum);
            server.getPlayerList().broadcastSystemMessage(Component.translatable(K + "win.top", name, typeName(t.type), t.series, CasinoChips.format(prize))
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
            for (ServerPlayer q : server.getPlayerList().getPlayers()) notify(q, q == p ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : Casino.WIN, 0.8f, 1.0f);
        } else if (t.tier == 1) {
            server.getPlayerList().broadcastSystemMessage(Component.translatable(K + "win.second", name, typeName(t.type), t.series, CasinoChips.format(prize))
                    .withStyle(ChatFormatting.YELLOW), false);
        }
        d.touch();
        if (prize > 0) p.sendOverlayMessage(Component.translatable(K + "done.win", CasinoChips.format(prize)).withStyle(ChatFormatting.GOLD));
        else p.sendOverlayMessage(Component.translatable(K + "done.lose").withStyle(ChatFormatting.GRAY));
    }

    /** 다 긁은 꽝 복권을 가방과 장부에서 지운다. 다 긁었는지와 꽝인지는 장부로 본다 (당첨 복권은 지우지 않는다). */
    static void discard(ServerPlayer p, long id) {
        MinecraftServer server = p.level().getServer();
        if (server == null) return;
        LotteryData d = LotteryData.get(server);
        LotteryData.Ticket t = d.tickets.get(id);
        if (t == null || !t.done || t.tier < LotteryRules.TIERS) return;
        Inventory inv = p.getInventory();
        int slot = LotteryTicketItem.find(inv, id);
        if (slot < 0) return;
        inv.setItem(slot, ItemStack.EMPTY);
        inv.setChanged();
        d.tickets.remove(id);
        d.touch();
    }

    // ------------------------------------------------------------------ 정산

    public static void settle(ServerPlayer p, LotteryBlockEntity be) {
        if (!(p.level() instanceof ServerLevel sl)) return;
        MinecraftServer server = sl.getServer();
        LotteryData d = LotteryData.get(server);
        Inventory inv = p.getInventory();
        String name = p.getGameProfile().name();
        long paid = 0;
        int wins = 0, unscratched = 0, lost = 0, stale = 0, bestTier = LotteryRules.LOSE;
        long now = sl.getGameTime();
        be.bellAt = now;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            LotteryTicketItem.Data item = LotteryTicketItem.read(inv.getItem(i));
            if (item == null) continue;
            LotteryData.Ticket t = d.tickets.get(item.id());
            if (t == null) {
                stale++;
                inv.setItem(i, ItemStack.EMPTY);
                continue;
            }
            if (!t.done) {
                unscratched++;
                continue;
            }
            if (t.tier < LotteryRules.TIERS) {
                long prize = LotteryRules.prizeOfTier(t.type, t.tier);
                paid += prize;
                wins++;
                bestTier = Math.min(bestTier, t.tier);
                CasinoBank.recordReturn(server, p.getUUID(), name, prize, prize - LotteryRules.PRICE[t.type]);
            } else {
                lost++;
            }
            d.tickets.remove(item.id());
            inv.setItem(i, ItemStack.EMPTY);
        }
        inv.setChanged();
        d.touch();
        Vec3 bell = be.world(LotteryBooth.BELL_X, LotteryBooth.TOP + 0.12, LotteryBooth.BELL_Z);
        playAt(sl, bell, Casino.LOTTERY_BELL, 0.9f, 1.0f);
        if (paid > 0) {
            CasinoBank.giveValue(p, paid);
            p.sendSystemMessage(Component.translatable(K + "settle.paid", wins, CasinoChips.format(paid)).withStyle(ChatFormatting.GOLD));
            notify(p, Casino.WIN, 0.8f, bestTier <= 1 ? 1.1f : 1.0f);
            playAt(sl, bell, Casino.CHIP, 0.8f, 0.9f);
            Vec3 c = be.world(LotteryBooth.SNOW_X, LotteryBooth.TOP + 0.4, 0.2);
            sl.sendParticles(ParticleTypes.HAPPY_VILLAGER, c.x, c.y, c.z, 6 + wins * 2, 0.4, 0.2, 0.3, 0.02);
            if (bestTier <= 1 || paid >= CasinoBank.BIG_WIN) {
                be.cheerAt = now;
                celebrate(sl, be, bestTier == 0 ? 3 : 1);
            }
        }
        if (stale > 0) p.sendSystemMessage(Component.translatable(K + "settle.stale", stale).withStyle(ChatFormatting.DARK_GRAY));
        if (lost > 0) p.sendOverlayMessage(Component.translatable(K + "settle.cleared", lost));
        else if (unscratched > 0) p.sendOverlayMessage(Component.translatable(K + "settle.unscratched", unscratched));
        else if (paid == 0 && stale == 0) p.sendOverlayMessage(Component.translatable(K + "settle.none"));
        be.refresh(sl);
        be.sync();
    }

    /** 판매대 위로 피해 없는 축하 불꽃. */
    private static void celebrate(ServerLevel sl, LotteryBlockEntity be, int rockets) {
        Vec3 c = be.world(LotteryBooth.CX, LotteryBooth.SIGN_Y1 + 0.3, 0);
        sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, c.x, c.y, c.z, 40, 0.6, 0.3, 0.3, 0.3);
        int[][] colors = {{0xFFD27A, 0xFFFFFF}, {0xE8453C, 0xFFD27A}, {0x8FD3FF, 0xFFFFFF}};
        for (int i = 0; i < rockets; i++) {
            ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
            int[] col = colors[i % colors.length];
            rocket.set(DataComponents.FIREWORKS, new Fireworks(1, List.of(new FireworkExplosion(
                    i == 0 ? FireworkExplosion.Shape.LARGE_BALL : FireworkExplosion.Shape.STAR,
                    IntArrayList.wrap(col), IntArrayList.wrap(new int[]{0xFFF4E0}), true, true))));
            FireworkRocketEntity fw = new FireworkRocketEntity(sl, c.x + (i - (rockets - 1) / 2.0) * 0.6, c.y, c.z, rocket);
            fw.addTag(ScriptApi.FX_TAG);
            sl.addFreshEntity(fw);
        }
    }

    // ------------------------------------------------------------------ 안내

    /** 전광판·간판을 누르거나 /casino lottery: 종류별 회차·남은 장수·상금표. */
    public static void info(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        if (server == null) return;
        LotteryData d = LotteryData.get(server);
        p.sendSystemMessage(Component.translatable(K + "info.head").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        for (int t = 0; t < LotteryRules.TYPES; t++) {
            LotteryData.Series s = d.series[t];
            boolean fresh = s.pool.length == 0;
            int no = Math.max(1, s.no), left = fresh ? LotteryRules.SERIES[t] : s.left();
            int[] hidden = fresh ? LotteryRules.COUNT[t] : s.hidden;
            p.sendSystemMessage(Component.translatable(K + "info.type", typeName(t), CasinoChips.format(LotteryRules.PRICE[t]), no, left,
                    LotteryRules.SERIES[t], String.format(Locale.ROOT, "%.0f", LotteryRules.rtp(t) * 100)).withStyle(ChatFormatting.GOLD));
            long[] pr = LotteryRules.PRIZE[t];
            int[] cn = LotteryRules.COUNT[t];
            p.sendSystemMessage(Component.translatable(K + "info.tiers",
                    CasinoChips.format(pr[0]), hidden[0], cn[0], CasinoChips.format(pr[1]), hidden[1], cn[1],
                    CasinoChips.format(pr[2]), hidden[2], cn[2], CasinoChips.format(pr[3]), hidden[3], cn[3],
                    CasinoChips.format(pr[4]), hidden[4], cn[4]).withStyle(ChatFormatting.GRAY));
        }
    }

    // ------------------------------------------------------------------ 도움

    private static void playAt(ServerLevel sl, Vec3 at, SoundEvent sound, float volume, float pitch) {
        sl.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, volume, pitch);
    }

    private static void notify(ServerPlayer p, SoundEvent sound, float volume, float pitch) {
        p.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.MASTER,
                p.getX(), p.getY(), p.getZ(), volume, pitch, p.getRandom().nextLong()));
    }
}
