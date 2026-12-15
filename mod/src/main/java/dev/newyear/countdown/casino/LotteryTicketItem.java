package dev.newyear.countdown.casino;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/**
 * 긁는 복권 한 장 (종류마다 아이템 하나). 판매대에서 살 때 서버가 회차·번호·칸 배치를 적어 준다 (CUSTOM_DATA):
 * id = 발행 번호(장부 열쇠), s = 회차, n = 회차 안 번호, l = 칸 배치(LotteryRules), r = 긁어 드러난 칸 비트, d = 다 긁었는지.
 * 들고 우클릭하면 긁는 화면이 열리고 (클라이언트가 OPENER 로 연다), 드러난 칸은 서버가 아이템에 적어 둔다.
 * 다 긁은 복권은 판매대에서 당첨금을 받고(당첨), 꽝은 긁는 화면을 닫으면 사라진다.
 */
public class LotteryTicketItem extends Item {
    /** 클라이언트가 채운다: 이 손의 복권으로 긁는 화면 열기. 서버에서는 null. */
    public static volatile Opener OPENER;

    public interface Opener {
        void open(Player player, InteractionHand hand);
    }

    public record Data(int type, long id, int series, int serial, int[] layout, int revealed, boolean done) {
        public int full() {
            return LotteryRules.fullMask(type);
        }

        public int tier() {
            return LotteryRules.tierOf(type, layout);
        }

        public long prize() {
            return LotteryRules.prizeOfTier(type, tier());
        }

        public int scratchedCells() {
            return Integer.bitCount(revealed & full());
        }
    }

    public final int type;

    public LotteryTicketItem(Properties settings, int type) {
        super(settings);
        this.type = type;
    }

    public static ItemStack create(int type, long id, int series, int serial, int[] layout) {
        ItemStack s = new ItemStack(Casino.LOTTERY_TICKETS[type]);
        CompoundTag n = new CompoundTag();
        n.putLong("id", id);
        n.putInt("s", series);
        n.putInt("n", serial);
        n.putIntArray("l", layout.clone());
        n.putInt("r", 0);
        n.putBoolean("d", false);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(n));
        return s;
    }

    /** 이 아이템이 판매대에서 산 복권이면 그 내용, 아니면 null. */
    public static Data read(ItemStack s) {
        if (!(s.getItem() instanceof LotteryTicketItem t)) return null;
        CustomData c = s.get(DataComponents.CUSTOM_DATA);
        if (c == null) return null;
        CompoundTag n = c.copyTag();
        long id = n.getLongOr("id", 0);
        int[] l = n.getIntArray("l").orElse(null);
        if (id <= 0 || l == null) return null;
        return new Data(t.type, id, n.getIntOr("s", 0), n.getIntOr("n", 0), l, n.getIntOr("r", 0), n.getBooleanOr("d", false));
    }

    /** 드러난 칸과 다 긁었는지를 적는다. 하나라도 긁었으면 아이템 그림이 긁힌 복권으로 바뀐다. */
    public static void write(ItemStack s, int revealed, boolean done) {
        CustomData c = s.get(DataComponents.CUSTOM_DATA);
        if (c == null) return;
        CompoundTag n = c.copyTag();
        n.putInt("r", revealed);
        n.putBoolean("d", done);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(n));
        s.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(revealed != 0), List.of(), List.of()));
    }

    /** 가방에서 발행 번호가 id 인 복권 칸 (없으면 -1). */
    public static int find(Inventory inv, long id) {
        for (int i = 0; i < inv.getContainerSize(); i++) {
            Data d = read(inv.getItem(i));
            if (d != null && d.id() == id) return i;
        }
        return -1;
    }

    /** 웅크린 채 판매대를 누르면 블록의 상호작용을 건너뛰고 여기로 온다: 판매대로 넘긴다 (다섯 장 묶음 등). */
    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        LotteryBlockEntity be = LotteryLayout.boothAt(ctx.getLevel(), ctx.getClickedPos());
        if (be == null) return InteractionResult.PASS;
        if (ctx.getLevel().isClientSide()) return InteractionResult.SUCCESS;
        if (ctx.getPlayer() instanceof ServerPlayer sp) be.use(sp, ctx.getClickLocation(), sp.isSecondaryUseActive());
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(Level world, Player user, InteractionHand hand) {
        Data d = read(user.getItemInHand(hand));
        if (d == null) {
            if (!world.isClientSide()) user.sendOverlayMessage(Component.translatable("casino.newyearcountdown.lottery.blank"));
            return InteractionResult.FAIL;
        }
        if (world.isClientSide() && OPENER != null) OPENER.open(user, hand);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        String k = "casino.newyearcountdown.lottery.";
        tooltip.accept(Component.translatable(k + "rule." + LotteryRules.IDS[type]).withStyle(ChatFormatting.GRAY));
        Data d = read(stack);
        if (d == null) {
            tooltip.accept(Component.translatable(k + "blank").withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        tooltip.accept(Component.translatable(k + "serial", d.series(), String.format(java.util.Locale.ROOT, "%04d", d.serial()))
                .withStyle(ChatFormatting.DARK_GRAY));
        if (!d.done()) {
            int got = d.scratchedCells();
            tooltip.accept(got == 0 ? Component.translatable(k + "tip.new")
                    : Component.translatable(k + "tip.part", got, LotteryRules.CELLS[type]).withStyle(ChatFormatting.YELLOW));
        } else if (d.prize() > 0) {
            tooltip.accept(Component.translatable(k + "tip.win", CasinoChips.format(d.prize())).withStyle(ChatFormatting.GOLD));
        } else {
            tooltip.accept(Component.translatable(k + "tip.lose").withStyle(ChatFormatting.GRAY));
        }
    }
}
