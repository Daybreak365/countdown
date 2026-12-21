package dev.newyear.countdown.fishing;

import dev.newyear.countdown.casino.CasinoChips;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/**
 * 살림망: 가방에 있으면 낚은 물고기가 저절로 들어간다 (CAPACITY 마리). 들고 우클릭하면 마지막에 넣은 한 마리를 꺼내고,
 * 웅크리고 우클릭하면 가방의 물고기를 모두 넣는다. 가방 화면에서는 꾸러미처럼 물고기를 넣고 뺀다.
 */
public class KeepnetItem extends Item {
    public static final int CAPACITY = 64;

    public KeepnetItem(Properties props) {
        super(props);
    }

    public static List<Catch> fish(ItemStack net) {
        return net.getOrDefault(Fishing.NET, List.of());
    }

    public static boolean add(ItemStack net, Catch c) {
        List<Catch> l = fish(net);
        if (l.size() >= CAPACITY) return false;
        List<Catch> n = new ArrayList<>(l);
        n.add(c);
        net.set(Fishing.NET, List.copyOf(n));
        return true;
    }

    /** index 번째를 꺼낸다 (-1 이면 마지막). 없으면 null. */
    public static Catch take(ItemStack net, int index) {
        List<Catch> l = fish(net);
        if (index < 0) index = l.size() - 1;
        if (index < 0 || index >= l.size()) return null;
        List<Catch> n = new ArrayList<>(l);
        Catch c = n.remove(index);
        net.set(Fishing.NET, List.copyOf(n));
        return c;
    }

    /** 가방에서 자리가 있는 살림망에 넣는다. */
    public static boolean store(Player p, Catch c) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.is(Fishing.KEEPNET) && add(s, c)) {
                inv.setChanged();
                return true;
            }
        }
        return false;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack net = player.getItemInHand(hand);
        if (level.isClientSide()) return InteractionResult.SUCCESS;
        if (player.isSecondaryUseActive()) {
            Inventory inv = player.getInventory();
            boolean any = false;
            for (int i = 0; i < inv.getContainerSize(); i++) {
                Catch c = FishItem.catchOf(inv.getItem(i));
                if (c == null || !add(net, c)) continue;
                inv.setItem(i, ItemStack.EMPTY);
                any = true;
            }
            if (!any) return InteractionResult.CONSUME;
        } else {
            Catch c = take(net, -1);
            if (c == null) return InteractionResult.CONSUME;
            player.getInventory().placeItemBackInInventory(FishItem.of(c), Prediction.SERVER_ONLY);
        }
        level.playSound(null, player.getX(), player.getY(), player.getZ(), Fishing.FLOP, SoundSource.PLAYERS, 0.5f, 1.2f);
        return InteractionResult.SUCCESS;
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack self, ItemStack other, Slot slot, ClickAction click, Player player, SlotAccess carried) {
        if (!slot.allowModification(player)) return false;
        Catch c = FishItem.catchOf(other);
        if (c != null) {
            if (!add(self, c)) return true;
            other.shrink(1);
            return true;
        }
        if (click == ClickAction.SECONDARY && other.isEmpty()) {
            Catch out = take(self, -1);
            if (out != null) carried.set(FishItem.of(out));
            return out != null;
        }
        return false;
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack self, Slot slot, ClickAction click, Player player) {
        Catch c = FishItem.catchOf(slot.getItem());
        if (click != ClickAction.SECONDARY || c == null || !slot.mayPickup(player) || !add(self, c)) return false;
        slot.safeTake(1, 1, player);
        return true;
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return !fish(stack).isEmpty();
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.min(13, 1 + 12 * fish(stack).size() / CAPACITY);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return fish(stack).size() >= CAPACITY ? 0xFFE05050 : 0xFF6FB7E8;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag type) {
        List<Catch> l = fish(stack);
        tooltip.accept(Component.translatable("item.newyearcountdown.keepnet.desc").withStyle(ChatFormatting.GRAY));
        long total = 0;
        for (Catch c : l) total += c.value();
        tooltip.accept(Component.translatable("fishing.newyearcountdown.keepnet.count", l.size(), CAPACITY, CasinoChips.format(total)).withStyle(ChatFormatting.AQUA));
        List<Catch> top = new ArrayList<>(l);
        top.sort((a, b) -> Long.compare(b.value(), a.value()));
        for (int i = 0; i < Math.min(5, top.size()); i++) {
            Catch c = top.get(i);
            tooltip.accept(Component.translatable("fishing.newyearcountdown.keepnet.row", c.name(), c.length(), CasinoChips.format(c.value())).withStyle(ChatFormatting.GRAY));
        }
        if (top.size() > 5) tooltip.accept(Component.translatable("fishing.newyearcountdown.keepnet.more", top.size() - 5).withStyle(ChatFormatting.DARK_GRAY));
        tooltip.accept(Component.translatable("fishing.newyearcountdown.keepnet.how").withStyle(ChatFormatting.DARK_GRAY));
        super.appendHoverText(stack, context, display, tooltip, type);
    }
}
