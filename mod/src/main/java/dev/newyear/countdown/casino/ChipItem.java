package dev.newyear.countdown.casino;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 카지노 칩 (나무 1 · 철 5 · 금 25 · 다이아몬드 100 · 네더라이트 500 · 자정의 회중시계 2,500). 가상의 돈이라 조합법은 없고, 테이블의 칩 받침에서 받는다.
 * 허공에 우클릭: 칩 하나를 한 단계 아래 칩으로 바꾼다(잔돈). 웅크리고 우클릭: 같은 칩을 모아 한 단계 위 칩으로 바꾼다.
 * 룰렛 베팅판에서 웅크리고 우클릭하면 그 자리의 내 칩을 회수한다 (그냥 우클릭 베팅은 테이블 블록이 처리한다).
 * 다른 테이블에서는 웅크린 우클릭도 그대로 테이블에 넘긴다: 마인크래프트는 무언가를 들고 웅크리면 블록을 건너뛴다.
 */
public class ChipItem extends Item {
    public final int tier;

    public ChipItem(Properties settings, int tier) {
        super(settings);
        this.tier = tier;
    }

    public int value() {
        return CasinoChips.VALUES[tier];
    }

    @Override
    public InteractionResult use(Level world, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // 블록을 보고 누른 것(블록이 받아 주지 않은 우클릭)은 바꾸지 않는다: 허공에 눌렀을 때만
        if (player.pick(player.blockInteractionRange(), 1f, false).getType() == HitResult.Type.BLOCK) return InteractionResult.PASS;
        if (world.isClientSide()) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.PASS;
        if (player.isSecondaryUseActive()) {
            if (tier >= CasinoChips.TIERS - 1) {
                sp.sendOverlayMessage(Component.translatable("casino.newyearcountdown.chip.top"));
                return InteractionResult.FAIL;
            }
            int need = CasinoChips.splitInto(tier + 1);
            if (stack.getCount() < need) {
                sp.sendOverlayMessage(Component.translatable("casino.newyearcountdown.chip.need", need, Casino.chipName(tier)));
                return InteractionResult.FAIL;
            }
            stack.shrink(need);
            CasinoBank.give(sp, Casino.chip(tier + 1), 1);
            sp.sendOverlayMessage(Component.translatable("casino.newyearcountdown.chip.merged", need, Casino.chipName(tier), Casino.chipName(tier + 1)));
            ChipGuide.send(sp, ChipGuide.MERGED, tier);
        } else {
            if (tier == 0) {
                sp.sendOverlayMessage(Component.translatable("casino.newyearcountdown.chip.bottom"));
                return InteractionResult.FAIL;
            }
            int into = CasinoChips.splitInto(tier);
            stack.shrink(1);
            CasinoBank.give(sp, Casino.chip(tier - 1), into);
            sp.sendOverlayMessage(Component.translatable("casino.newyearcountdown.chip.split", Casino.chipName(tier), into, Casino.chipName(tier - 1)));
            ChipGuide.send(sp, ChipGuide.SPLIT, tier);
        }
        world.playSound(null, player.getX(), player.getY(), player.getZ(), Casino.CHIP, SoundSource.PLAYERS, 0.6f, 1.15f + world.getRandom().nextFloat() * 0.2f);
        // 마지막 칩을 바꿨으면 새 칩이 손의 빈칸에 들어와 있다: 그대로 두게 알려 주지 않으면 손을 비우면서 지워진다
        return InteractionResult.SUCCESS.heldItemTransformedTo(player.getItemInHand(hand));
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        // 웅크린 채 베팅판(룰렛)이나 배수 칸(돌림판)을 누르면 블록의 상호작용을 건너뛰고 여기로 온다: 그 자리의 내 칩 회수
        Level world = ctx.getLevel();
        LotteryBlockEntity booth = LotteryLayout.boothAt(world, ctx.getClickedPos());
        if (booth != null) {
            // 복권 판매대: 칩을 든 채 웅크리고 눌러도 판매대가 받는다 (복권 다섯 장 묶음)
            if (!world.isClientSide() && ctx.getPlayer() instanceof ServerPlayer sp) booth.use(sp, ctx.getClickLocation(), sp.isSecondaryUseActive());
            return InteractionResult.SUCCESS;
        }
        RouletteBlockEntity be = RouletteLayout.tableAt(world, ctx.getClickedPos());
        WheelBlockEntity wheel = be == null ? WheelLayout.wheelAt(world, ctx.getClickedPos()) : null;
        if (be == null && wheel == null) return sneakOnTable(ctx);
        if (world.isClientSide()) return InteractionResult.SUCCESS;
        if (ctx.getPlayer() instanceof ServerPlayer sp) {
            if (be != null) be.withdraw(sp, ctx.getClickLocation());
            else wheel.withdraw(sp, ctx.getClickLocation());
        }
        return InteractionResult.SUCCESS;
    }

    /** 칩을 든 채 웅크리고 테이블을 누른 것: 자리에서 일어나기, 칩 되찾기. */
    private static InteractionResult sneakOnTable(UseOnContext ctx) {
        Player player = ctx.getPlayer();
        if (player == null || !player.isSecondaryUseActive()) return InteractionResult.PASS;
        BlockState state = ctx.getLevel().getBlockState(ctx.getClickedPos());
        Block block = state.getBlock();
        if (!(block instanceof CasinoTableBlock || block instanceof CasinoTablePartBlock || block instanceof FarkleBlock || block instanceof FarklePartBlock
                || block instanceof BlackjackBlock || block instanceof BlackjackPartBlock || block instanceof PokerBlock || block instanceof PokerPartBlock)) return InteractionResult.PASS;
        BlockHitResult hit = new BlockHitResult(ctx.getClickLocation(), ctx.getClickedFace(), ctx.getClickedPos(), ctx.isInside());
        // 칩을 넘기면 거는 것이 되므로 빈손으로 누른 것과 같게 한다
        InteractionResult result = state.useWithoutItem(ctx.getLevel(), player, hit);
        return result.consumesAction() ? result : InteractionResult.PASS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag type) {
        tooltip.accept(Component.translatable("casino.newyearcountdown.chip.value", CasinoChips.format(value())).withStyle(ChatFormatting.GOLD));
        if (stack.getCount() > 1) {
            tooltip.accept(Component.translatable("casino.newyearcountdown.chip.stack", CasinoChips.format((long) value() * stack.getCount())).withStyle(ChatFormatting.GRAY));
        }
        if (tier == CasinoChips.WATCH) tooltip.accept(Component.translatable("casino.newyearcountdown.chip.watch").withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("casino.newyearcountdown.chip.hint").withStyle(ChatFormatting.DARK_GRAY));
        super.appendHoverText(stack, context, display, tooltip, type);
    }
}
