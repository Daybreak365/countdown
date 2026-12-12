package dev.newyear.countdown.casino;

import dev.newyear.countdown.bell.BellLayout;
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
 * 돌림판 배치: 룰렛 테이블과 같은 기준 블록 + 부속 블록 방식. 설치 판정은 클라이언트 홀로그램과 서버 확정이 같은 함수를 쓰고,
 * 어느 칸이 부서져도 한 번에 철거되며 아이템은 한 번만 떨어진다. 철거될 때 아직 정산되지 않은 베팅은 주인에게 돌려준다.
 */
public final class WheelLayout {
    private static final ThreadLocal<Boolean> COLLAPSING = ThreadLocal.withInitial(() -> false);

    private WheelLayout() {}

    public static BlockPos cell(BlockPos master, Direction facing, int x, int y, int z) {
        return BellLayout.cell(master, facing, x, y, z);
    }

    public static BlockPos masterOf(BlockPos partPos, BlockState part) {
        int lx = part.getValue(WheelPartBlock.OX) - WheelStand.OFF, ly = part.getValue(WheelPartBlock.OY),
                lz = part.getValue(WheelPartBlock.OZ) - WheelStand.OFF;
        return partPos.subtract(BellLayout.cell(BlockPos.ZERO, part.getValue(WheelPartBlock.FACING), lx, ly, lz));
    }

    /** 이 칸이 돌림판의 일부면 그 돌림판의 블록 엔티티. */
    public static WheelBlockEntity wheelAt(BlockGetter world, BlockPos pos) {
        BlockState s = world.getBlockState(pos);
        BlockPos master = s.is(Casino.WHEEL_PART) ? masterOf(pos, s) : s.getBlock() instanceof WheelBlock ? pos : null;
        return master != null && world.getBlockEntity(master) instanceof WheelBlockEntity be ? be : null;
    }

    /** 점유 칸이 모두 비어 있고(교체 가능, 유체 없음, 높이 안) 받침대(와 테이블) 아래가 단단해야 설치할 수 있다. */
    public static boolean canPlace(Level world, BlockPos master, Direction facing, WheelGame game) {
        if (!free(world, master)) return false;
        for (int[] c : WheelStand.partCells(game)) if (!free(world, cell(master, facing, c[0], c[1], c[2]))) return false;
        for (int[] f : WheelStand.feet(game)) {
            BlockPos below = cell(master, facing, f[0], -1, f[1]);
            if (!world.getBlockState(below).isFaceSturdy(world, below, Direction.UP)) return false;
        }
        return true;
    }

    private static boolean free(Level world, BlockPos p) {
        return !world.isOutsideBuildHeight(p) && world.getBlockState(p).canBeReplaced() && world.getFluidState(p).isEmpty();
    }

    public static void place(Level world, BlockPos master, Direction facing, WheelBlock block) {
        world.setBlock(master, block.defaultBlockState().setValue(WheelBlock.FACING, facing), Block.UPDATE_ALL);
        for (int[] c : WheelStand.partCells(block.game)) world.setBlock(cell(master, facing, c[0], c[1], c[2]), partState(c, facing), Block.UPDATE_CLIENTS);
    }

    private static BlockState partState(int[] c, Direction facing) {
        return Casino.WHEEL_PART.defaultBlockState()
                .setValue(WheelPartBlock.OX, c[0] + WheelStand.OFF).setValue(WheelPartBlock.OY, c[1])
                .setValue(WheelPartBlock.OZ, c[2] + WheelStand.OFF).setValue(WheelPartBlock.FACING, facing);
    }

    /** 구조물 전체를 한 번에 치운다. 남은 베팅은 먼저 돌려준다. 마스터가 남아 있었다면 아이템은 한 번만 떨어진다. */
    public static void collapse(Level world, BlockPos master, Direction facing, boolean drop) {
        if (COLLAPSING.get()) return;
        COLLAPSING.set(true);
        try {
            if (world.getBlockEntity(master) instanceof WheelBlockEntity be) be.refundAll();
            Block masterBlock = world.getBlockState(master).getBlock();
            boolean hadMaster = masterBlock instanceof WheelBlock;
            if (hadMaster) world.setBlock(master, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int[] c : WheelStand.allPartCells()) {
                BlockPos p = cell(master, facing, c[0], c[1], c[2]);
                if (world.getBlockState(p) == partState(c, facing)) world.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            if (hadMaster && drop && world instanceof ServerLevel) Block.popResource(world, master, new ItemStack(masterBlock));
        } finally {
            COLLAPSING.set(false);
        }
    }

    public static void collapseByPlayer(Level world, BlockPos master, Direction facing, Player player) {
        collapse(world, master, facing, !player.isCreative());
    }
}
