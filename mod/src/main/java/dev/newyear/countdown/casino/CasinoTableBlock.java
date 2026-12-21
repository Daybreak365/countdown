package dev.newyear.countdown.casino;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 카지노 테이블(TableKind)의 기준 블록. 블록 엔티티가 판 진행과 칩을 갖고, 모습은 렌더러가 그린다. */
public class CasinoTableBlock extends BaseEntityBlock {
    public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;
    private final TableKind<?> kind;

    CasinoTableBlock(TableKind<?> kind, Properties settings) {
        super(settings);
        this.kind = kind;
        registerDefaultState(getStateDefinition().any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext ctx) {
        return kind.shape.shape(0, 0, 0, state.getValue(FACING));
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return kind.type.create(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level world, BlockState state, BlockEntityType<T> type) {
        if (world.isClientSide() || type != kind.type) return null;
        return (w, pos, st, be) -> {
            if (w instanceof ServerLevel sl && be instanceof CasinoTableEntity t) t.tick(sl, sl.getGameTime());
        };
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return use(kind, world, pos, stack, player, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        return use(kind, world, pos, ItemStack.EMPTY, player, hit);
    }

    /** 칩을 들고 누르면 그 칩을 쓴다. 칩이 아닌 물건은 빈손 동작으로 넘긴다. */
    static InteractionResult use(TableKind<?> kind, Level world, BlockPos clicked, ItemStack stack, Player player, BlockHitResult hit) {
        if (!stack.isEmpty() && Casino.tierOf(stack) < 0) return InteractionResult.TRY_WITH_EMPTY_HAND;
        CasinoTableEntity be = kind.tableAt(world, clicked);
        if (be == null) return InteractionResult.PASS;
        // 누르고 있는 동작(카드 쪼기·주사위 흔들기)에서는 팔을 휘두르지 않는다
        if (world.isClientSide()) return be.holding() ? InteractionResult.CONSUME : InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer sp) be.use(sp, stack, hit.getLocation());
        return be.holding() ? InteractionResult.CONSUME : InteractionResult.SUCCESS;
    }

    @Override
    public BlockState playerWillDestroy(Level world, BlockPos pos, BlockState state, Player player) {
        kind.collapseByPlayer(world, pos, state.getValue(FACING), player);
        return super.playerWillDestroy(world, pos, state, player);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel world, BlockPos pos, boolean moved) {
        kind.collapse(world, pos, state.getValue(FACING), true);
        super.affectNeighborsAfterRemoval(state, world, pos, moved);
    }
}
