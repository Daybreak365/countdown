package dev.newyear.countdown.casino;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.bell.BellLayout;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * 여러 칸짜리 카지노 테이블 한 종류: 기준 블록·부속 블록·블록 엔티티·설치 아이템의 등록과 배치·철거 (바카라·다이사이·크랩스·친치로).
 * 설치 판정은 클라이언트 홀로그램과 서버 확정이 같은 함수를 쓰고, 어느 칸이 부서져도 한 번에 철거되며 아이템은 한 번만 떨어진다.
 * 철거될 때 건 칩은 주인에게 돌려준다. (룰렛·블랙잭·포커·파클은 같은 일을 각자의 Layout 이 한다.)
 */
public final class TableKind<E extends CasinoTableEntity> {
    private static final ThreadLocal<Boolean> COLLAPSING = ThreadLocal.withInitial(() -> false);

    /** 블록·아이템 등록 이름 (부속 블록은 뒤에 _part). */
    public final String id;
    public final TableShape shape;
    public final Block block, part;
    public final BlockEntityType<E> type;
    public final Item item;
    private final Class<E> entityClass;

    TableKind(String id, TableShape shape, Class<E> entityClass, BlockEntityType.BlockEntitySupplier<E> entity, Supplier<BlockBehaviour.Properties> settings) {
        this.id = id;
        this.shape = shape;
        this.entityClass = entityClass;
        block = ModReg.block(id, p -> new CasinoTableBlock(this, p), settings.get());
        part = ModReg.block(id + "_part", p -> shape.minZ == TableShape.MIN_Z ? new CasinoTablePartBlock(this, p) : new LongTablePartBlock(this, p), settings.get());
        type = ModReg.blockEntity(id, entity, block);
        item = ModReg.blockItem(id, p -> new CasinoTableItem(this, p), new Item.Properties().stacksTo(1));
    }

    public static BlockPos cell(BlockPos master, Direction facing, int x, int y, int z) {
        return BellLayout.cell(master, facing, x, y, z);
    }

    private IntegerProperty oz() {
        return ((CasinoTablePartBlock) part).oz();
    }

    BlockPos masterOf(BlockPos partPos, BlockState part) {
        return partPos.subtract(BellLayout.cell(BlockPos.ZERO, part.getValue(CasinoTablePartBlock.FACING), part.getValue(CasinoTablePartBlock.OX) + TableShape.MIN_X,
                part.getValue(CasinoTablePartBlock.OY), part.getValue(oz()) + shape.minZ));
    }

    /** 이 칸이 이 테이블의 일부면 그 테이블의 블록 엔티티. */
    public E tableAt(BlockGetter world, BlockPos pos) {
        BlockState s = world.getBlockState(pos);
        BlockPos master = s.is(part) ? masterOf(pos, s) : s.is(block) ? pos : null;
        return master != null && entityClass.isInstance(world.getBlockEntity(master)) ? entityClass.cast(world.getBlockEntity(master)) : null;
    }

    /** 점유 칸이 모두 비어 있고(교체 가능, 유체 없음, 높이 안) 다리·딜러 아래가 단단해야 설치할 수 있다. */
    public boolean canPlace(Level world, BlockPos master, Direction facing) {
        if (!free(world, master)) return false;
        for (int[] c : shape.partCells()) if (!free(world, cell(master, facing, c[0], c[1], c[2]))) return false;
        for (double[] leg : shape.legs()) {
            BlockPos below = cell(master, facing, (int) Math.round(leg[0]), -1, (int) Math.round(leg[1]));
            if (!world.getBlockState(below).isFaceSturdy(world, below, Direction.UP)) return false;
        }
        return true;
    }

    private static boolean free(Level world, BlockPos p) {
        return !world.isOutsideBuildHeight(p) && world.getBlockState(p).canBeReplaced() && world.getFluidState(p).isEmpty();
    }

    public void place(Level world, BlockPos master, Direction facing) {
        world.setBlock(master, block.defaultBlockState().setValue(CasinoTableBlock.FACING, facing), Block.UPDATE_ALL);
        for (int[] c : shape.partCells()) world.setBlock(cell(master, facing, c[0], c[1], c[2]), partState(c, facing), Block.UPDATE_CLIENTS);
    }

    private BlockState partState(int[] c, Direction facing) {
        return part.defaultBlockState()
                .setValue(CasinoTablePartBlock.OX, c[0] - TableShape.MIN_X).setValue(CasinoTablePartBlock.OY, c[1])
                .setValue(oz(), c[2] - shape.minZ).setValue(CasinoTablePartBlock.FACING, facing);
    }

    /** 구조물 전체를 한 번에 치운다. 건 칩은 먼저 돌려준다. 마스터가 남아 있었다면 아이템은 한 번만 떨어진다. */
    void collapse(Level world, BlockPos master, Direction facing, boolean drop) {
        if (COLLAPSING.get()) return;
        COLLAPSING.set(true);
        try {
            if (entityClass.isInstance(world.getBlockEntity(master))) entityClass.cast(world.getBlockEntity(master)).refundAll();
            boolean hadMaster = world.getBlockState(master).is(block);
            if (hadMaster) world.setBlock(master, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int[] c : shape.partCells()) {
                BlockPos p = cell(master, facing, c[0], c[1], c[2]);
                if (world.getBlockState(p) == partState(c, facing)) world.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            if (hadMaster && drop && world instanceof ServerLevel) Block.popResource(world, master, new ItemStack(item));
        } finally {
            COLLAPSING.set(false);
        }
    }

    void collapseByPlayer(Level world, BlockPos master, Direction facing, Player player) {
        collapse(world, master, facing, !player.isCreative());
    }
}
