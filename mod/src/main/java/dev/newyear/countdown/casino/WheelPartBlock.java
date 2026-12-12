package dev.newyear.countdown.casino;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 돌림판 부속 블록 (보이지 않음). 자신이 구조물의 어느 칸인지(ox, oy, oz)와 방향을 상태에 담아 기준 블록을 찾는다.
 * 충돌·선택 모양은 돌림판의 단단한 부분을 이 칸으로 잘라 만든다. 상호작용은 기준 블록 엔티티로 넘긴다.
 */
public class WheelPartBlock extends Block {
    public static final IntegerProperty OX = IntegerProperty.create("ox", 0, WheelStand.MAX_X + WheelStand.OFF);
    public static final IntegerProperty OY = IntegerProperty.create("oy", 0, WheelStand.MAX_Y);
    public static final IntegerProperty OZ = IntegerProperty.create("oz", 0, WheelStand.MAX_Z + WheelStand.OFF);
    public static final EnumProperty<Direction> FACING = HorizontalDirectionalBlock.FACING;

    public WheelPartBlock(Properties settings) {
        super(settings);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(OX, OY, OZ, FACING);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return WheelStand.shape(state.getValue(OX) - WheelStand.OFF, state.getValue(OY), state.getValue(OZ) - WheelStand.OFF, state.getValue(FACING));
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader world, BlockPos pos, BlockState state, boolean includeData) {
        Block master = world.getBlockState(WheelLayout.masterOf(pos, state)).getBlock();
        return new ItemStack(master instanceof WheelBlock ? master : Casino.WHEEL);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        return WheelBlock.useItem(world, pos, stack, player, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        return WheelBlock.useEmpty(world, pos, player, hit);
    }

    @Override
    public BlockState playerWillDestroy(Level world, BlockPos pos, BlockState state, Player player) {
        WheelLayout.collapseByPlayer(world, WheelLayout.masterOf(pos, state), state.getValue(FACING), player);
        return super.playerWillDestroy(world, pos, state, player);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel world, BlockPos pos, boolean moved) {
        WheelLayout.collapse(world, WheelLayout.masterOf(pos, state), state.getValue(FACING), true);
        super.affectNeighborsAfterRemoval(state, world, pos, moved);
    }
}
