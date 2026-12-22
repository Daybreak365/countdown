package dev.newyear.countdown.protect;

import dev.newyear.countdown.ModReg;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;

public final class ZoneItems {
    private ZoneItems() {}

    public static final ZoneTool TOOL = ModReg.item("zone_tool", ZoneTool::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));

    public static void init() {
        Zones.init();
    }
}
