package dev.newyear.countdown.farm;

import dev.newyear.countdown.farm.OreFarmRules.Ore;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.block.Block;

/** 광물 씨앗: 심을 곳과 자라는 시간, 거두는 법과 한 번에 나오는 양을 알려 준다. */
public class OreSeedItem extends BlockItem {
    private final Ore ore;

    public OreSeedItem(Block crop, Ore ore, Properties props) {
        super(crop, props);
        this.ore = ore;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag type) {
        Component product = new ItemStack(OreFarm.product(ore)).getHoverName();
        tooltip.accept(Component.translatable("item.newyearcountdown." + ore.id + "_seeds.desc",
                Math.round(ore.growMinutes())).withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("item.newyearcountdown.ore_seeds.harvest", product, OreFarmRules.yieldText(ore)).withStyle(ChatFormatting.GRAY));
        super.appendHoverText(stack, context, display, tooltip, type);
    }
}
