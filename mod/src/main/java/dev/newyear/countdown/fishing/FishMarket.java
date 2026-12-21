package dev.newyear.countdown.fishing;

import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.fishing.FishPackets.BookS2C;
import dev.newyear.countdown.fishing.FishPackets.MarketC2S;
import dev.newyear.countdown.fishing.FishPackets.SoldS2C;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;

/** 어판장에서 하는 일 (서버 권위): 물고기를 칩으로 바꾸기, 낚싯대 받기와 손질하기, 살림망, 도감. */
public final class FishMarket {
    /** 살림망 하나 더 살 때 값 (가방에 없으면 그냥 준다). */
    public static final long KEEPNET_PRICE = 200;

    /** 파는 것: 바닐라 낚싯대(없으면 그냥 준다), 그 낚싯대에 거는 미끼·바다의 행운 한 단계, 살림망. */
    public enum Ware { ROD, LURE, LUCK, KEEPNET }

    public static final Ware[] WARES = Ware.values();
    private static final long[] LURE = {200, 500, 1000}, LUCK = {300, 700, 1400};

    private FishMarket() {}

    /** 손질할 낚싯대: 손에 든 것, 없으면 가방의 첫 번째 것. */
    public static ItemStack rod(Player p) {
        InteractionHand h = Angling.hand(p);
        if (h != null) return p.getItemInHand(h);
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(Items.FISHING_ROD)) return inv.getItem(i);
        return ItemStack.EMPTY;
    }

    public static Holder<Enchantment> charm(Player p, Ware w) {
        return p.level().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(w == Ware.LURE ? Enchantments.LURE : Enchantments.LUCK_OF_THE_SEA);
    }

    /** 낚싯대에 걸린 단계. */
    public static int level(Player p, Ware w) {
        return EnchantmentHelper.getItemEnchantmentLevel(charm(p, w), rod(p));
    }

    /** 지금 사는 값. 0 이면 그냥 주고, -1 이면 살 수 없다 (이미 있거나, 다 올렸거나, 낚싯대가 없다). */
    public static long price(Player p, Ware w) {
        return switch (w) {
            case ROD -> has(p, Items.FISHING_ROD) ? -1 : 0;
            case KEEPNET -> has(p, Fishing.KEEPNET) ? KEEPNET_PRICE : 0;
            case LURE, LUCK -> {
                int l = level(p, w);
                yield rod(p).isEmpty() || l >= 3 ? -1 : (w == Ware.LURE ? LURE : LUCK)[l];
            }
        };
    }

    /** 가방에 든 물고기 한 마리와 그 자리 (index 는 살림망 안 순서, 가방에 낱개로 있으면 -1). */
    public record Held(Catch fish, int slot, int index) {
        public int key() {
            return MarketC2S.key(slot, index);
        }
    }

    /** 가방의 모든 물고기: 낱개와 살림망 속. 화면과 서버가 같이 쓴다. */
    public static List<Held> held(Player p) {
        List<Held> out = new ArrayList<>();
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            Catch c = FishItem.catchOf(s);
            if (c != null) out.add(new Held(c, i, -1));
            else if (s.is(Fishing.KEEPNET)) {
                List<Catch> l = KeepnetItem.fish(s);
                for (int k = 0; k < l.size(); k++) out.add(new Held(l.get(k), i, k));
            }
        }
        return out;
    }

    public static boolean has(Player p, Item item) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(item)) return true;
        return false;
    }

    static void open(ServerPlayer p, BlockPos pos) {
        ServerPlayNetworking.send(p, new BookS2C(pos, FishingData.get(p.level().getServer()).pages(p.getUUID())));
    }

    static void act(ServerPlayer p, MarketC2S m) {
        FishMarketBlockEntity be = FishMarketLayout.marketAt(p.level(), m.pos());
        if (be == null || p.distanceToSqr(Vec3.atCenterOf(m.pos())) > 10 * 10) return;
        switch (m.action()) {
            case MarketC2S.SELL_ALL -> sell(p, be, new HashSet<>(m.keep()));
            case MarketC2S.SELL_ONE -> {
                Set<Integer> keep = new HashSet<>();
                for (Held h : held(p)) if (h.slot != m.slot() || h.index != m.index()) keep.add(h.key());
                sell(p, be, keep);
            }
            case MarketC2S.BUY -> {
                if (m.slot() >= 0 && m.slot() < WARES.length) buy(p, be, WARES[m.slot()]);
            }
            default -> {
            }
        }
    }

    private static void buy(ServerPlayer p, FishMarketBlockEntity be, Ware w) {
        long price = price(p, w);
        if (price < 0) return;
        if (!CasinoBank.pay(p, price)) {
            p.sendOverlayMessage(Component.translatable("fishing.newyearcountdown.market.poor", CasinoChips.format(price)));
            return;
        }
        SoundEvent s = Casino.CHIP;
        switch (w) {
            case ROD, KEEPNET -> p.getInventory().placeItemBackInInventory(new ItemStack(w == Ware.ROD ? Items.FISHING_ROD : Fishing.KEEPNET), Prediction.SERVER_ONLY);
            case LURE, LUCK -> {
                rod(p).enchant(charm(p, w), level(p, w) + 1);
                p.getInventory().setChanged();
                s = SoundEvents.ENCHANTMENT_TABLE_USE;
            }
        }
        p.level().playSound(null, be.getBlockPos(), s, SoundSource.BLOCKS, 0.9f, 1f);
        be.nod();
    }

    /** 남길 것(keep)을 뺀 모든 물고기를 판다. */
    static void sell(ServerPlayer p, FishMarketBlockEntity be, Set<Integer> keep) {
        List<Held> all = held(p);
        long total = 0;
        List<Catch> sold = new ArrayList<>();
        // 살림망은 뒤에서부터 꺼내야 앞의 순서가 그대로다
        for (int i = all.size() - 1; i >= 0; i--) {
            Held h = all.get(i);
            if (keep.contains(h.key())) continue;
            ItemStack s = p.getInventory().getItem(h.slot);
            if (h.index < 0) p.getInventory().setItem(h.slot, ItemStack.EMPTY);
            else KeepnetItem.take(s, h.index);
            total += h.fish.value();
            sold.add(h.fish);
        }
        if (sold.isEmpty()) {
            p.sendOverlayMessage(Component.translatable("fishing.newyearcountdown.market.none"));
            return;
        }
        p.getInventory().setChanged();
        CasinoBank.giveValue(p, total);
        FishingData.get(p.level().getServer()).sold(p, total);
        be.sold(sold);
        p.level().playSound(null, be.getBlockPos(), Fishing.SELL, SoundSource.BLOCKS, 1f, 1f);
        ServerPlayNetworking.send(p, new SoldS2C(sold.size(), total));
    }
}
