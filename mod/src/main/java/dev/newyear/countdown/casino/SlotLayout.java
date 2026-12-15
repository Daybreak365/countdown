package dev.newyear.countdown.casino;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 슬롯머신 배치: 기준 블록(맨 아래) + 위로 부속 블록 두 칸. 설치 판정은 클라이언트 홀로그램과 서버 확정이 같은 함수를 쓰고,
 * 어느 칸이 부서져도 한 번에 철거되며 아이템은 한 번만 떨어진다. 돌던 판의 판돈은 돌려준다.
 */
public final class SlotLayout {
    private static final ThreadLocal<Boolean> COLLAPSING = ThreadLocal.withInitial(() -> false);

    private SlotLayout() {}

    public static BlockPos masterOf(BlockPos partPos, BlockState part) {
        return partPos.below(part.getValue(SlotPartBlock.OY));
    }

    /** 이 칸이 슬롯머신의 일부면 그 블록 엔티티. */
    public static SlotBlockEntity machineAt(BlockGetter world, BlockPos pos) {
        BlockState s = world.getBlockState(pos);
        BlockPos master = s.is(Casino.SLOT_PART) ? masterOf(pos, s) : s.is(Casino.SLOT) ? pos : null;
        return master != null && world.getBlockEntity(master) instanceof SlotBlockEntity be ? be : null;
    }

    /** 세 칸이 모두 비어 있고(교체 가능, 유체 없음, 높이 안) 아래가 단단해야 설치할 수 있다. */
    public static boolean canPlace(Level world, BlockPos master, Direction facing) {
        for (int y = 0; y <= SlotCabinet.MAX_Y; y++) if (!free(world, master.above(y))) return false;
        BlockPos below = master.below();
        return world.getBlockState(below).isFaceSturdy(world, below, Direction.UP);
    }

    private static boolean free(Level world, BlockPos p) {
        return !world.isOutsideBuildHeight(p) && world.getBlockState(p).canBeReplaced() && world.getFluidState(p).isEmpty();
    }

    public static void place(Level world, BlockPos master, Direction facing) {
        world.setBlock(master, Casino.SLOT.defaultBlockState().setValue(SlotBlock.FACING, facing), Block.UPDATE_ALL);
        for (int y = 1; y <= SlotCabinet.MAX_Y; y++) world.setBlock(master.above(y), partState(y, facing), Block.UPDATE_CLIENTS);
    }

    private static BlockState partState(int y, Direction facing) {
        return Casino.SLOT_PART.defaultBlockState().setValue(SlotPartBlock.OY, y).setValue(SlotPartBlock.FACING, facing);
    }

    /** 구조물 전체를 한 번에 치운다. 마스터가 남아 있었다면 아이템은 한 번만 떨어진다. */
    public static void collapse(Level world, BlockPos master, Direction facing, boolean drop) {
        if (COLLAPSING.get()) return;
        COLLAPSING.set(true);
        try {
            if (world.getBlockEntity(master) instanceof SlotBlockEntity be) be.refundAll();
            boolean hadMaster = world.getBlockState(master).is(Casino.SLOT);
            if (hadMaster) world.setBlock(master, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int y = 1; y <= SlotCabinet.MAX_Y; y++) {
                BlockPos p = master.above(y);
                if (world.getBlockState(p) == partState(y, facing)) world.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            if (hadMaster && drop && world instanceof ServerLevel) Block.popResource(world, master, new ItemStack(Casino.SLOT_ITEM));
        } finally {
            COLLAPSING.set(false);
        }
    }

    public static void collapseByPlayer(Level world, BlockPos master, Direction facing, Player player) {
        collapse(world, master, facing, !player.isCreative());
    }
}
