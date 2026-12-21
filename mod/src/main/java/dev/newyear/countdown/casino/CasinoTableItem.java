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

/**
 * 카지노 테이블(TableKind) 설치 아이템. 들고 있으면 홀로그램(BellPreview)이 보이고, 우클릭으로 설치한다(정면 = 놓는 사람 쪽).
 * 서버가 같은 판정으로 다시 검사하고, 실패하면 월드를 바꾸지 않고 아이템도 쓰지 않는다.
 */
public class CasinoTableItem extends BlockItem {
    public final TableKind<?> kind;

    CasinoTableItem(TableKind<?> kind, Properties settings) {
        super(kind.block, settings);
        this.kind = kind;
    }

    @Override
    public InteractionResult place(BlockPlaceContext context) {
        Level world = context.getLevel();
        BlockPos master = context.getClickedPos();
        Direction facing = context.getHorizontalDirection().getOpposite();
        if (!kind.canPlace(world, master, facing)) {
            if (!world.isClientSide() && context.getPlayer() != null) {
                context.getPlayer().sendOverlayMessage(Component.translatable("casino.newyearcountdown.no_room", Component.translatable(getDescriptionId()),
                        Component.translatable(getDescriptionId() + ".size")));
            }
            return InteractionResult.FAIL;
        }
        if (world.isClientSide()) return InteractionResult.SUCCESS;
        kind.place(world, master, facing);
        world.playSound(null, master, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1.0f, 0.8f);
        world.playSound(null, master, SoundEvents.SNOW_PLACE, SoundSource.BLOCKS, 0.8f, 1.0f);
        context.getItemInHand().consume(1, context.getPlayer());
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag type) {
        tooltip.accept(Component.translatable(getDescriptionId() + ".desc").withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable(getDescriptionId() + ".size").withStyle(ChatFormatting.DARK_GRAY));
        super.appendHoverText(stack, context, display, tooltip, type);
    }
}
