package dev.newyear.countdown.cigar;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** 가죽 시가 케이스: 세 개비. 우클릭하면 열어 한 개비를 꺼내 불까지 붙인다. 가방에서 시가를 대고 우클릭하면 넣고, 빈손으로 우클릭하면 뺀다. */
public final class CigarCaseItem extends Item {
    public static final int MAX = 3;

    CigarCaseItem(Properties p) {
        super(p);
    }

    public static List<CigarData> cigars(ItemStack s) {
        return s.getOrDefault(Cigars.HELD, List.of());
    }

    static CigarData take(ItemStack s, int i) {
        List<CigarData> l = new ArrayList<>(cigars(s));
        if (l.isEmpty()) return null;
        CigarData d = l.remove(Math.clamp(i, 0, l.size() - 1));
        s.set(Cigars.HELD, List.copyOf(l));
        return d;
    }

    static boolean put(ItemStack s, ItemStack cigar) {
        List<CigarData> l = new ArrayList<>(cigars(s));
        CigarData d = CigarItem.data(cigar);
        if (l.size() >= MAX || d.spent()) return false;
        l.add(d);
        s.set(Cigars.HELD, List.copyOf(l));
        cigar.shrink(1);
        return true;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (cigars(player.getItemInHand(hand)).isEmpty()) {
            if (!level.isClientSide() && player instanceof net.minecraft.server.level.ServerPlayer sp) sp.sendOverlayMessage(Component.translatable("cigar.newyearcountdown.case_empty"));
            return InteractionResult.FAIL;
        }
        if (level.isClientSide()) CigarItem.pressed.accept(player.isShiftKeyDown());
        return InteractionResult.CONSUME;
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack self, Slot slot, ClickAction click, Player p) {
        if (click != ClickAction.SECONDARY) return false;
        ItemStack o = slot.getItem();
        if (o.isEmpty()) {
            List<CigarData> l = cigars(self);
            if (l.isEmpty() || !slot.mayPlace(Cigars.stack(l.getLast()))) return false;
            CigarData d = take(self, 99);
            ItemStack left = slot.safeInsert(Cigars.stack(d));
            if (!left.isEmpty()) put(self, left);
            else sound(p);
            return true;
        }
        if (!(o.getItem() instanceof CigarItem) || !slot.mayPickup(p)) return false;
        if (put(self, o)) sound(p);
        slot.setChanged();
        return true;
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack self, ItemStack other, Slot slot, ClickAction click, Player p, SlotAccess carried) {
        if (click != ClickAction.SECONDARY || !slot.allowModification(p)) return false;
        if (other.isEmpty()) {
            CigarData d = take(self, 99);
            if (d == null) return false;
            carried.set(Cigars.stack(d));
            sound(p);
            return true;
        }
        if (!(other.getItem() instanceof CigarItem)) return false;
        if (put(self, other)) sound(p);
        return true;
    }

    private static void sound(Player p) {
        p.level().playSound(p, p.getX(), p.getY(), p.getZ(), CigarSounds.get("cigar_take"), SoundSource.PLAYERS, 0.4f, 1);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        for (CigarData d : cigars(stack)) tooltip.accept(Component.literal("· ").append(Component.translatable("item.newyearcountdown.cigar_" + d.v().id)).withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("item.newyearcountdown.cigar_case.desc", cigars(stack).size(), MAX).withStyle(ChatFormatting.DARK_GRAY));
    }
}
