package dev.newyear.countdown.fishing;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import org.jspecify.annotations.Nullable;

/** 없어진 전용 낚싯대(겨울·튼튼한·명인의). 가방에 있으면 그만한 인챈트가 걸린 바닐라 낚싯대로 바뀐다: 산 사람이 손해 보지 않게. */
public class RetiredRodItem extends Item {
    private final int lure, luck;

    public RetiredRodItem(int lure, int luck, Properties props) {
        super(props);
        this.lure = lure;
        this.luck = luck;
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
        if (!(owner instanceof Player p)) return;
        ItemStack rod = new ItemStack(Items.FISHING_ROD);
        var book = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        if (lure > 0) rod.enchant(book.getOrThrow(Enchantments.LURE), lure);
        if (luck > 0) rod.enchant(book.getOrThrow(Enchantments.LUCK_OF_THE_SEA), luck);
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i) == stack) inv.setItem(i, rod);
    }
}
