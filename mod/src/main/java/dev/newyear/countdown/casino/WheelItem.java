package dev.newyear.countdown.casino;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;

/**
 * 돌림판 설치 아이템. 들고 있으면 홀로그램(BellPreview)이 보이고, 바닥을 우클릭해 세운다(정면 = 놓는 사람 쪽, 누른 칸이 휠 받침대 자리).
 * 서버가 같은 판정으로 다시 검사하고, 실패하면 월드를 바꾸지 않고 아이템도 쓰지 않는다.
 */
public class WheelItem extends BlockItem {
    public WheelItem(Block block, Properties settings) {
        super(block, settings);
    }

    /** 이 아이템이 세우는 돌림판 종류. */
    public WheelGame game() {
        return ((WheelBlock) getBlock()).game;
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        Level world = context.getLevel();
        BlockPos master = context.getClickedPos();
        Direction facing = context.getHorizontalDirection().getOpposite();
        if (!WheelLayout.canPlace(world, master, facing, game())) {
            if (!world.isClientSide() && context.getPlayer() != null) {
                context.getPlayer().sendOverlayMessage(Component.translatable(game().key("no_space")));
            }
            return InteractionResult.FAIL;
        }
        if (world.isClientSide()) return InteractionResult.SUCCESS;
        WheelLayout.place(world, master, facing, (WheelBlock) getBlock());
        world.playSound(null, master, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1.0f, 0.8f);
        world.playSound(null, master, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.7f, 1.2f);
        context.getItemInHand().consume(1, context.getPlayer());
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag type) {
        tooltip.accept(Component.translatable(getBlock().getDescriptionId() + ".desc").withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable(game().luck() ? "block.newyearcountdown.luck_wheel.size" : "block.newyearcountdown.fortune_wheel.size")
                .withStyle(ChatFormatting.DARK_GRAY));
        super.appendHoverText(stack, context, display, tooltip, type);
    }
}
