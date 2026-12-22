package dev.newyear.countdown.decor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 트리 장식: 한 칸 안에서 둘레 여섯 블록 어느 면에든 붙는다. 속성 north 는 "북쪽 이웃 블록에 붙어 있음". */
public class OrnamentBlock extends DecorBlock {
    private static final VoxelShape[] FACE = new VoxelShape[6];

    static {
        for (Direction d : Direction.values()) {
            double cx = 8 + d.getStepX() * 5, cy = 8 + d.getStepY() * 5, cz = 8 + d.getStepZ() * 5;
            FACE[d.ordinal()] = box(cx - 3, cy - 3, cz - 3, cx + 3, cy + 3, cz + 3);
        }
    }

    public OrnamentBlock(Properties settings) {
        super(settings);
    }

    static boolean on(BlockState s, Direction d) {
        return get(s, d.getSerializedName()).equals("true");
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext ctx) {
        VoxelShape v = Shapes.empty();
        for (Direction d : Direction.values()) if (on(state, d)) v = Shapes.or(v, FACE[d.ordinal()]);
        return v.isEmpty() ? FACE[0] : v;
    }

    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext ctx) {
        // 같은 장식을 다른 면에도 붙인다 (웅크리면 새 칸에)
        return !ctx.isSecondaryUseActive() && ctx.getItemInHand().is(asItem())
                && DecorItem.stack(this, state).getComponents().equals(ctx.getItemInHand().copyWithCount(1).getComponents())
                && (ctx.replacingClickedOnBlock() ? free(state, ctx) != null : true);
    }

    private static Direction free(BlockState state, BlockPlaceContext ctx) {
        for (Direction d : ctx.getNearestLookingDirections()) {
            BlockPos p = ctx.getClickedPos().relative(d);
            if (!on(state, d) && holds(ctx.getLevel().getBlockState(p), ctx.getLevel(), p)) return d;
        }
        return null;
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState now = ctx.getLevel().getBlockState(ctx.getClickedPos());
        if (now.is(this)) {
            Direction d = free(now, ctx);
            return d == null ? null : with(now, d.getSerializedName(), "true");
        }
        BlockState s = with(defaultBlockState(), "down", "false");
        return with(s, ctx.getClickedFace().getOpposite().getSerializedName(), "true");
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader world, ScheduledTickAccess ticks, BlockPos pos, Direction dir, BlockPos nPos, BlockState nState, RandomSource random) {
        if (!on(state, dir) || holds(nState, world, nPos)) return state;
        BlockState s = with(state, dir.getSerializedName(), "false");
        for (Direction d : Direction.values()) if (on(s, d)) return s;
        return Blocks.AIR.defaultBlockState();
    }
}
