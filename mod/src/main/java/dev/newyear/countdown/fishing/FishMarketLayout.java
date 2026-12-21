package dev.newyear.countdown.fishing;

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
 * 어판장 배치: 기준 블록(앞줄 왼쪽 아래) + 부속 블록 열한 칸. 설치 판정은 클라이언트 홀로그램과 서버 확정이 같은 함수를 쓰고,
 * 어느 칸이 부서져도 한 번에 철거되며 아이템은 한 번만 떨어진다. 낚시 기록은 서버 전체 것이라 철거해도 그대로다.
 */
public final class FishMarketLayout {
    private static final ThreadLocal<Boolean> COLLAPSING = ThreadLocal.withInitial(() -> false);

    private FishMarketLayout() {}

    public static BlockPos cell(BlockPos master, Direction facing, int x, int y, int z) {
        return BellLayout.cell(master, facing, x, y, z);
    }

    public static BlockPos masterOf(BlockPos partPos, BlockState part) {
        int lx = part.getValue(FishMarketPartBlock.OX) - FishStall.OFF, ly = part.getValue(FishMarketPartBlock.OY),
                lz = part.getValue(FishMarketPartBlock.OZ) - FishStall.OFF;
        return partPos.subtract(BellLayout.cell(BlockPos.ZERO, part.getValue(FishMarketPartBlock.FACING), lx, ly, lz));
    }

    /** 이 칸이 어판장의 일부면 그 블록 엔티티. */
    public static FishMarketBlockEntity marketAt(BlockGetter world, BlockPos pos) {
        BlockState s = world.getBlockState(pos);
        BlockPos master = s.is(Fishing.MARKET_PART) ? masterOf(pos, s) : s.is(Fishing.MARKET) ? pos : null;
        return master != null && world.getBlockEntity(master) instanceof FishMarketBlockEntity be ? be : null;
    }

    /** 열두 칸이 모두 비어 있고(교체 가능, 유체 없음, 높이 안) 바닥 네 칸 아래가 단단해야 설치할 수 있다. */
    public static boolean canPlace(Level world, BlockPos master, Direction facing) {
        if (!free(world, master)) return false;
        for (int[] c : FishStall.partCells()) if (!free(world, cell(master, facing, c[0], c[1], c[2]))) return false;
        for (int[] f : FishStall.FEET) {
            BlockPos below = cell(master, facing, f[0], -1, f[1]);
            if (!world.getBlockState(below).isFaceSturdy(world, below, Direction.UP)) return false;
        }
        return true;
    }

    private static boolean free(Level world, BlockPos p) {
        return !world.isOutsideBuildHeight(p) && world.getBlockState(p).canBeReplaced() && world.getFluidState(p).isEmpty();
    }

    public static void place(Level world, BlockPos master, Direction facing) {
        world.setBlock(master, Fishing.MARKET.defaultBlockState().setValue(FishMarketBlock.FACING, facing), Block.UPDATE_ALL);
        for (int[] c : FishStall.partCells()) world.setBlock(cell(master, facing, c[0], c[1], c[2]), partState(c, facing), Block.UPDATE_CLIENTS);
    }

    private static BlockState partState(int[] c, Direction facing) {
        return Fishing.MARKET_PART.defaultBlockState()
                .setValue(FishMarketPartBlock.OX, c[0] + FishStall.OFF).setValue(FishMarketPartBlock.OY, c[1])
                .setValue(FishMarketPartBlock.OZ, c[2] + FishStall.OFF).setValue(FishMarketPartBlock.FACING, facing);
    }

    /** 구조물 전체를 한 번에 치운다. 마스터가 남아 있었다면 아이템은 한 번만 떨어진다. */
    public static void collapse(Level world, BlockPos master, Direction facing, boolean drop) {
        if (COLLAPSING.get()) return;
        COLLAPSING.set(true);
        try {
            boolean hadMaster = world.getBlockState(master).is(Fishing.MARKET);
            if (hadMaster) world.setBlock(master, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int[] c : FishStall.partCells()) {
                BlockPos p = cell(master, facing, c[0], c[1], c[2]);
                if (world.getBlockState(p) == partState(c, facing)) world.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            if (hadMaster && drop && world instanceof ServerLevel) Block.popResource(world, master, new ItemStack(Fishing.MARKET_ITEM));
        } finally {
            COLLAPSING.set(false);
        }
    }

    public static void collapseByPlayer(Level world, BlockPos master, Direction facing, Player player) {
        collapse(world, master, facing, !player.isCreative());
    }
}
