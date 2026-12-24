package dev.newyear.countdown;

import dev.newyear.countdown.bell.ModBlocks;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.fishing.Catch;
import dev.newyear.countdown.fishing.FishItem;
import dev.newyear.countdown.fishing.FishRules;
import dev.newyear.countdown.fishing.Fishing;
import dev.newyear.countdown.gacha.CapsuleItem;
import dev.newyear.countdown.gacha.GachaBlocks;
import dev.newyear.countdown.gacha.Souvenirs;
import dev.newyear.countdown.jjan.Jjan;
import dev.newyear.countdown.omikuji.OmikujiBlocks;
import dev.newyear.countdown.photo.PhotoBooth;
import dev.newyear.countdown.sparkler.Sparkler;
import dev.newyear.countdown.wish.WishEntities;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 이 모드의 크리에이티브 탭 (분류별): 새해 행사 · 짠 테이블 · 겨울 카지노 · 가챠·기념품 · 겨울 놀이 · 광석 농사 · 겨울 낚시.
 * 탭 이름은 itemGroup.newyearcountdown.<이름> 번역 키.
 */
public final class ModItemGroup {
    private ModItemGroup() {}

    public static void init() {
        tab("events", () -> new ItemStack(ModBlocks.BOSINGAK_BELL_ITEM), out -> {
            out.accept(ModBlocks.BOSINGAK_BELL_ITEM);
            out.accept(OmikujiBlocks.OMIKUJI_ITEM);
            out.accept(dev.newyear.countdown.protect.ZoneItems.TOOL);
            out.accept(WishEntities.WISH_LANTERN_ITEM);
            out.accept(PhotoBooth.BOOTH_ITEM);
            out.accept(Sparkler.ITEM);
        });
        tab("jjan", () -> new ItemStack(Jjan.ITEMS.get(Math.min(2, Jjan.ITEMS.size() - 1))), out -> {
            for (Item t : Jjan.ITEMS) out.accept(t);
        });
        tab("casino", () -> new ItemStack(Casino.chip(2)), out -> {
            out.accept(Casino.BLACKJACK_ITEM);
            out.accept(Casino.POKER_ITEM);
            out.accept(Casino.BACCARAT.item);
            out.accept(Casino.SICBO.item);
            out.accept(Casino.CRAPS.item);
            out.accept(Casino.FARKLE_ITEM);
            out.accept(Casino.CHINCHIRO.item);
            out.accept(Casino.CRASH.item);
            out.accept(Casino.SLOT_ITEM);
            out.accept(Casino.PINBALL.item);
            out.accept(Casino.SEOTDA.item);
            out.accept(Casino.POOL.item);
            out.accept(Casino.DARTS.item);
            out.accept(Casino.BOWL.item);
            out.accept(Casino.LOTTERY_ITEM);
            out.accept(Casino.ROULETTE_ITEM);
            for (Item wheel : Casino.WHEEL_ITEMS) out.accept(wheel);
            for (int t = 0; t < CasinoChips.TIERS; t++) out.accept(Casino.chip(t));
        });
        tab("cigar", () -> new ItemStack(dev.newyear.countdown.cigar.Cigars.CIGARS[3]), out -> {
            for (Item c : dev.newyear.countdown.cigar.Cigars.CIGARS) out.accept(c);
            out.accept(dev.newyear.countdown.cigar.Cigars.filled(dev.newyear.countdown.cigar.Cigars.CASE, 3, 2));
            out.accept(dev.newyear.countdown.cigar.Cigars.CUTTER);
            out.accept(dev.newyear.countdown.cigar.Cigars.V_CUTTER);
            out.accept(dev.newyear.countdown.cigar.Cigars.FLIP);
            out.accept(dev.newyear.countdown.cigar.Cigars.TORCH);
            dev.newyear.countdown.cigar.Cigars.BLOCK_ITEMS.forEach((k, it) -> out.accept(k.slots > 0 && !k.tray ? dev.newyear.countdown.cigar.Cigars.filled(it, k.slots, k.ordinal()) : new ItemStack(it)));
        });
        tab("gacha", () -> CapsuleItem.of(0), out -> {
            out.accept(GachaBlocks.GACHA_ITEM);
            for (int i = 0; i < CapsuleItem.RGB.length; i++) out.accept(CapsuleItem.of(i));
            for (Souvenirs.Entry s : Souvenirs.ALL) out.accept(s.item());
        });
        tab("play", () -> new ItemStack(Souvenirs.YUT_SET), out -> {
            out.accept(Souvenirs.YUT_SET);
        });
        tab("fishing", () -> new ItemStack(net.minecraft.world.item.Items.FISHING_ROD), out -> {
            out.accept(Fishing.MARKET_ITEM);
            out.accept(net.minecraft.world.item.Items.FISHING_ROD);
            out.accept(Fishing.KEEPNET);
            for (FishRules.Kind k : FishRules.KINDS) out.accept(FishItem.of(Catch.of(k, k.length)));
        });
        tab("farm", () -> new ItemStack(dev.newyear.countdown.farm.OreFarm.seed(dev.newyear.countdown.farm.OreFarmRules.Ore.DIAMOND)), out -> {
            for (net.minecraft.world.item.Item seed : dev.newyear.countdown.farm.OreFarm.SEEDS) out.accept(seed);
            out.accept(dev.newyear.countdown.farm.OreFarm.DIAMOND_SHARD);
        });
        // 꾸미기 블록: 갈래마다 한 탭 (아이콘은 그 갈래의 대표 블록)
        for (String[] t : new String[][]{{"decor_lights", "chandelier"}, {"decor_arch", "classical_column"}, {"decor_casino", "casino_carpet"}, {"decor_bar", "liquor_shelf"},
                {"decor_christmas", "wreath"}, {"decor_korean", "cheongsachorong"}, {"decor_outdoor", "fire_pit"}}) {
            tab(t[0], () -> dev.newyear.countdown.decor.Decor.stacks(dev.newyear.countdown.decor.Decor.block(t[1])).getFirst(),
                    out -> dev.newyear.countdown.decor.Decor.fill(t[0], out));
        }
    }

    private static void tab(String name, Supplier<ItemStack> icon, java.util.function.Consumer<CreativeModeTab.Output> items) {
        ResourceKey<CreativeModeTab> key = ResourceKey.create(Registries.CREATIVE_MODE_TAB, ModReg.id(name));
        Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, key, FabricCreativeModeTab.builder()
                .icon(icon)
                .title(Component.translatable("itemGroup.newyearcountdown." + name))
                .displayItems((ctx, out) -> items.accept(out))
                .build());
    }
}
