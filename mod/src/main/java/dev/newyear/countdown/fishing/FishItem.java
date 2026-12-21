package dev.newyear.countdown.fishing;

import dev.newyear.countdown.casino.CasinoChips;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** 낚은 물고기 한 마리 (종류와 길이는 Fishing.CATCH). 모습은 복셀 모델이고, 손에 들거나 액자에 걸면 길이만큼 크다. */
public class FishItem extends Item {
    public FishItem(Properties props) {
        super(props);
    }

    public static ItemStack of(Catch c) {
        ItemStack s = new ItemStack(Fishing.FISH);
        s.set(Fishing.CATCH, c);
        return s;
    }

    /** 이 아이템이 물고기면 그 값, 아니면 null. */
    public static Catch catchOf(ItemStack stack) {
        return stack.is(Fishing.FISH) ? stack.get(Fishing.CATCH) : null;
    }

    @Override
    public Component getName(ItemStack stack) {
        Catch c = stack.get(Fishing.CATCH);
        return c == null ? super.getName(stack) : c.name();
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag type) {
        Catch c = stack.get(Fishing.CATCH);
        if (c != null) describe(c, tooltip);
        super.appendHoverText(stack, context, display, tooltip, type);
    }

    /** 이름 아래 설명: 등급 · 길이 · 값 · 한 줄 이야기. */
    public static void describe(Catch c, Consumer<Component> out) {
        FishRules.Kind k = c.kind();
        if (k == null) return;
        Component tier = Component.translatable("fishing.newyearcountdown.tier." + k.tier.id).withColor(k.tier.color & 0xFFFFFF);
        if (!k.junk()) {
            out.accept(Component.translatable("fishing.newyearcountdown.tip.size", tier, c.length()).withStyle(ChatFormatting.GRAY));
            if (c.trophy()) out.accept(Component.translatable("fishing.newyearcountdown.trophy.desc").withStyle(ChatFormatting.GOLD));
        }
        out.accept(Component.translatable("fishing.newyearcountdown.tip.value", CasinoChips.format(c.value())).withStyle(ChatFormatting.GRAY));
        out.accept(Component.translatable("fish.newyearcountdown." + k.id + ".desc").withStyle(ChatFormatting.DARK_GRAY));
    }
}
