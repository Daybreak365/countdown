package dev.newyear.countdown.cigar;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** 시가. 우클릭하면 알아서 자르고 불을 붙이고, 붙은 뒤에는 누르고 있는 동안 빤다. */
public final class CigarItem extends Item {
    /** 클라이언트가 채운다: 우클릭을 눌렀다 (웅크렸는지). */
    public static Consumer<Boolean> pressed = s -> {};
    final Vitola vitola;

    CigarItem(Properties p, Vitola v) {
        super(p);
        vitola = v;
    }

    public static CigarData data(ItemStack s) {
        CigarData d = s.get(Cigars.DATA);
        int v = s.getItem() instanceof CigarItem c ? c.vitola.ordinal() : 0;
        return d == null ? new CigarData(v, 0, 0, 0, false, false) : d.vitola() == v ? d : new CigarData(v, d.seed(), d.burnt(), d.ash(), d.cut(), d.bare());
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (level.isClientSide()) pressed.accept(player.isShiftKeyDown());
        return InteractionResult.CONSUME;
    }

    /** 웅크리고 재떨이를 누르면 비벼 끈다 (웅크린 채로는 게임이 블록 쓰기를 건너뛴다). */
    @Override
    public InteractionResult useOn(net.minecraft.world.item.context.UseOnContext c) {
        if (c.getHand() != InteractionHand.MAIN_HAND || c.getPlayer() == null || !(c.getLevel().getBlockEntity(c.getClickedPos()) instanceof AshtrayEntity a)) return InteractionResult.PASS;
        if (c.getPlayer() instanceof net.minecraft.server.level.ServerPlayer sp) Cigars.useTray(sp, a, c.getClickLocation());
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        CigarData d = data(stack);
        String k = "item.newyearcountdown.cigar.";
        tooltip.accept(Component.translatable(k + vitola.id + ".desc").withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable(k + "size", Math.round(vitola.length), String.format("%.1f", vitola.diameter)).withStyle(ChatFormatting.DARK_GRAY));
        if (d.spent()) tooltip.accept(Component.translatable(k + "spent").withStyle(ChatFormatting.DARK_GRAY));
        else if (d.burnt() > 0) tooltip.accept(Component.translatable(k + "left", Math.round(100 * (1 - d.burnt() / (vitola.length - vitola.stub())))).withStyle(ChatFormatting.GOLD));
        else if (d.cut()) tooltip.accept(Component.translatable(k + "cut").withStyle(ChatFormatting.DARK_GRAY));
        if (d.spent()) return;
        tooltip.accept(Component.translatable(k + "keys1", Component.keybind("key.newyearcountdown.cigar_draw")).withStyle(ChatFormatting.GRAY));
        for (int i = 2; i < 4; i++) tooltip.accept(Component.translatable(k + "keys" + i, i == 2
                ? new Object[]{Component.keybind("key.newyearcountdown.cigar_tap"), Component.keybind("key.newyearcountdown.cigar_mouth"), Component.keybind("key.newyearcountdown.cigar_inspect")}
                : new Object[]{Component.keybind("key.newyearcountdown.cigar_tray"), Component.keybind("key.newyearcountdown.cigar_band")}).withStyle(ChatFormatting.DARK_GRAY));
    }
}
