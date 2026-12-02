package dev.newyear.countdown.casino;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.NewYearCountdown;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * 카지노(온라인 도박장): 가상의 칩과 게임 테이블. 첫 게임은 겨울 룰렛 테이블이다.
 * 칩은 아이템이지만 조합법이 없는 가상의 돈이다. 테이블의 칩 받침을 누르면 칩 교환소(ChipExchangeMenu)가 열려
 * 처음 한 번 무료 칩을 받거나 원목·철·금·다이아몬드·네더라이트를 칩으로 바꾼다.
 * 게임 진행·정산은 모두 서버(RouletteBlockEntity)가 확정하고, 클라이언트는 동기화된 상태로 휠·칩을 그린다.
 */
public final class Casino {
    private static BlockBehaviour.Properties tableSettings() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.COLOR_BLUE)
                .strength(2.0f, 6.0f)
                .sound(SoundType.WOOD)
                .noOcclusion()
                .noLootTable()
                .dynamicShape()
                .pushReaction(PushReaction.IMMOVEABLE);
    }

    public static final Block ROULETTE = ModReg.block("roulette_table", RouletteBlock::new, tableSettings());
    public static final Block ROULETTE_PART = ModReg.block("roulette_table_part", RoulettePartBlock::new, tableSettings());
    public static final BlockEntityType<RouletteBlockEntity> ROULETTE_BE = ModReg.blockEntity("roulette_table", RouletteBlockEntity::new, ROULETTE);
    public static final Item ROULETTE_ITEM = ModReg.blockItem("roulette_table", p -> new RouletteTableItem(ROULETTE, p), new Item.Properties().stacksTo(1));

    private static final Item[] CHIPS = new Item[CasinoChips.TIERS];

    static {
        Rarity[] rarity = {Rarity.COMMON, Rarity.COMMON, Rarity.UNCOMMON, Rarity.RARE, Rarity.EPIC};
        for (int t = 0; t < CasinoChips.TIERS; t++) {
            int tier = t;
            CHIPS[t] = ModReg.item("chip_" + CasinoChips.IDS[t], p -> new ChipItem(p, tier), new Item.Properties().stacksTo(64).rarity(rarity[t]));
        }
    }

    public static final MenuType<ChipExchangeMenu> EXCHANGE_MENU = Registry.register(BuiltInRegistries.MENU, ModReg.id("chip_exchange"),
            new MenuType<>(ChipExchangeMenu::new, FeatureFlags.VANILLA_SET));

    public static final SoundEvent CHIP = sound("casino_chip");
    public static final SoundEvent SPIN = sound("roulette_spin");
    public static final SoundEvent WIN = sound("casino_win");

    private Casino() {}

    private static SoundEvent sound(String name) {
        Identifier id = Identifier.fromNamespaceAndPath(NewYearCountdown.MOD_ID, name);
        return Registry.register(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id));
    }

    public static Item chip(int tier) {
        return CHIPS[tier];
    }

    public static Component chipName(int tier) {
        return CHIPS[tier].getName(new ItemStack(CHIPS[tier]));
    }

    /** 이 아이템이 칩이면 그 단계, 아니면 -1. */
    public static int tierOf(ItemStack stack) {
        return stack.getItem() instanceof ChipItem c ? c.tier : -1;
    }

    public static void init() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> CasinoBank.deliverPending(handler.player));
        CasinoCommands.register();
    }
}
