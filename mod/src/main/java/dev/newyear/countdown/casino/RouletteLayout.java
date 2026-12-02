package dev.newyear.countdown.casino;

import dev.newyear.countdown.bell.BellLayout;
import dev.newyear.countdown.jjan.JjanLayout;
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
import net.minecraft.world.phys.Vec3;

/**
 * 룰렛 테이블 배치: 다른 대형 블록(보신각·짠 테이블)과 같은 기준 블록 + 부속 블록 방식.
 * 설치 판정은 클라이언트 홀로그램과 서버 확정이 같은 함수를 쓰고, 어느 칸이 부서져도 한 번에 철거되며 아이템은 한 번만 떨어진다.
 * 철거될 때 아직 정산되지 않은 베팅은 주인에게 돌려준다.
 */
public final class RouletteLayout {
    private static final ThreadLocal<Boolean> COLLAPSING = ThreadLocal.withInitial(() -> false);

    private RouletteLayout() {}

    public static BlockPos cell(BlockPos master, Direction facing, int x, int y, int z) {
        return BellLayout.cell(master, facing, x, y, z);
    }

    public static BlockPos masterOf(BlockPos partPos, BlockState part) {
        int lx = part.getValue(RoulettePartBlock.OX) - RouletteTable.OFF, ly = part.getValue(RoulettePartBlock.OY),
                lz = part.getValue(RoulettePartBlock.OZ) - RouletteTable.OFF;
        return partPos.subtract(BellLayout.cell(BlockPos.ZERO, part.getValue(RoulettePartBlock.FACING), lx, ly, lz));
    }

    /** 이 칸이 룰렛 테이블의 일부면 그 테이블의 블록 엔티티. */
    public static RouletteBlockEntity tableAt(BlockGetter world, BlockPos pos) {
        BlockState s = world.getBlockState(pos);
        BlockPos master = s.is(Casino.ROULETTE_PART) ? masterOf(pos, s) : s.is(Casino.ROULETTE) ? pos : null;
        return master != null && world.getBlockEntity(master) instanceof RouletteBlockEntity be ? be : null;
    }

    public static Vec3 toWorld(BlockPos master, Direction facing, double lx, double ly, double lz) {
        return JjanLayout.toWorld(master, facing, lx, ly, lz);
    }

    public static double[] toLocal(BlockPos master, Direction facing, Vec3 w) {
        return JjanLayout.toLocal(master, facing, w);
    }

    /** 점유 칸이 모두 비어 있고(교체 가능, 유체 없음, 높이 안) 다리 아래가 단단해야 설치할 수 있다. */
    public static boolean canPlace(Level world, BlockPos master, Direction facing) {
        if (!free(world, master)) return false;
        for (int[] c : RouletteTable.partCells()) if (!free(world, cell(master, facing, c[0], c[1], c[2]))) return false;
        for (double[] leg : RouletteTable.LEGS) {
            BlockPos below = cell(master, facing, (int) Math.round(leg[0]), -1, (int) Math.round(leg[1]));
            if (!world.getBlockState(below).isFaceSturdy(world, below, Direction.UP)) return false;
        }
        return true;
    }

    private static boolean free(Level world, BlockPos p) {
        return !world.isOutsideBuildHeight(p) && world.getBlockState(p).canBeReplaced() && world.getFluidState(p).isEmpty();
    }

    public static void place(Level world, BlockPos master, Direction facing) {
        world.setBlock(master, Casino.ROULETTE.defaultBlockState().setValue(RouletteBlock.FACING, facing), Block.UPDATE_ALL);
        for (int[] c : RouletteTable.partCells()) world.setBlock(cell(master, facing, c[0], c[1], c[2]), partState(c, facing), Block.UPDATE_CLIENTS);
    }

    private static BlockState partState(int[] c, Direction facing) {
        return Casino.ROULETTE_PART.defaultBlockState()
                .setValue(RoulettePartBlock.OX, c[0] + RouletteTable.OFF).setValue(RoulettePartBlock.OY, c[1])
                .setValue(RoulettePartBlock.OZ, c[2] + RouletteTable.OFF).setValue(RoulettePartBlock.FACING, facing);
    }

    /** 구조물 전체를 한 번에 치운다. 남은 베팅은 먼저 돌려준다. 마스터가 남아 있었다면 아이템은 한 번만 떨어진다. */
    public static void collapse(Level world, BlockPos master, Direction facing, boolean drop) {
        if (COLLAPSING.get()) return;
        COLLAPSING.set(true);
        try {
            if (world.getBlockEntity(master) instanceof RouletteBlockEntity be) be.refundAll();
            boolean hadMaster = world.getBlockState(master).is(Casino.ROULETTE);
            if (hadMaster) world.setBlock(master, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int[] c : RouletteTable.partCells()) {
                BlockPos p = cell(master, facing, c[0], c[1], c[2]);
                if (world.getBlockState(p) == partState(c, facing)) world.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            if (hadMaster && drop && world instanceof ServerLevel) Block.popResource(world, master, new ItemStack(Casino.ROULETTE_ITEM));
        } finally {
            COLLAPSING.set(false);
        }
    }

    public static void collapseByPlayer(Level world, BlockPos master, Direction facing, Player player) {
        collapse(world, master, facing, !player.isCreative());
    }
}
