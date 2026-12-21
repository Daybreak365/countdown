package dev.newyear.countdown.farm;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.farm.OreFarmRules.Ore;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

/**
 * 광물 농사: 철·금·다이아몬드·네더라이트 씨앗과 작물, 다이아몬드 조각(9개 = 다이아몬드).
 * 씨앗은 밀 씨앗 둘레에 그 광물 4개(네더라이트는 다이아몬드 씨앗 둘레에 네더라이트 파편 4개)로 만든다.
 */
public final class OreFarm {
    private static final Ore[] ORES = Ore.values();
    public static final OreCropBlock[] CROPS = new OreCropBlock[ORES.length];
    public static final Item[] SEEDS = new Item[ORES.length];
    public static final Item DIAMOND_SHARD = ModReg.item("diamond_shard", Item::new, new Item.Properties());

    static {
        for (Ore o : ORES) {
            BlockBehaviour.Properties p = BlockBehaviour.Properties.of()
                    .mapColor(o == Ore.NETHERITE ? MapColor.COLOR_RED : MapColor.PLANT)
                    .noCollision()
                    .randomTicks()
                    .instabreak()
                    .sound(o == Ore.NETHERITE ? SoundType.NETHER_WART : SoundType.CROP)
                    .pushReaction(PushReaction.POPPED);
            OreCropBlock crop = ModReg.block(o.id + "_crop", props -> new OreCropBlock(o, props), p);
            CROPS[o.ordinal()] = crop;
            SEEDS[o.ordinal()] = ModReg.item(o.id + "_seeds", props -> new OreSeedItem(crop, o, props), new Item.Properties());
        }
    }

    private OreFarm() {}

    public static void init() {
    }

    public static Item seed(Ore ore) {
        return SEEDS[ore.ordinal()];
    }

    /** 다 자란 작물에서 떨어지는 것. */
    public static Item product(Ore ore) {
        return switch (ore) {
            case IRON -> Items.IRON_NUGGET;
            case GOLD -> Items.GOLD_NUGGET;
            case DIAMOND -> DIAMOND_SHARD;
            case NETHERITE -> Items.NETHERITE_SCRAP;
        };
    }
}
