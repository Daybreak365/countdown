package dev.newyear.countdown.decor;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 난간. 앞면이 바깥(떨어지는 쪽)이고, 칸의 바깥쪽 0.2칸만 차지한다. 막는 높이는 발판에서 1.5칸이라 뛰어넘을 수 없다.
 * 바깥 모서리 칸은 두 면을 다 막는다 (모델과 같은 규칙으로 이웃을 본다).
 */
public class RailingBlock extends DecorBlock {
    private static final double[] FLAT = {0, 0, 0.5, 16, 24, 3.5}, LEFT = {12.5, 0, 0.5, 15.5, 24, 16}, RIGHT = {0.5, 0, 0.5, 3.5, 24, 16};
    /** 비탈: 계단의 앞 반 칸은 발판이 8/16 낮다. 왼쪽으로 오르면 낮은 쪽이 오른쪽(x 작은 쪽)이다. */
    private static final double[][] UP_LEFT = {{0, -8, 0.5, 8, 16, 3.5}, {8, 0, 0.5, 16, 24, 3.5}}, UP_RIGHT = {{8, -8, 0.5, 16, 16, 3.5}, {0, 0, 0.5, 8, 24, 3.5}};
    private static final Map<Integer, VoxelShape> SHAPES = new ConcurrentHashMap<>();

    public RailingBlock(Properties settings) {
        super(settings);
    }

    private static VoxelShape boxes(int turns, boolean low, double[]... list) {
        VoxelShape v = Shapes.empty();
        for (double[] b : list) {
            double[] r = DecorDef.turn(b, turns);
            v = Shapes.or(v, box(r[0], Math.max(r[1], low ? 0 : -8), r[2], r[3], low ? Math.min(16, r[4]) : r[4], r[5]));
        }
        return v.optimize();
    }

    /** 뒤 이웃이 옆을 보면 이 칸이 바깥 모서리다: 1 = 왼쪽도 막는다, 2 = 오른쪽도. */
    private int corner(BlockState s, BlockGetter world, BlockPos pos) {
        if (!get(s, "slope").equals("flat")) return 0;
        Direction f = facing(s);
        BlockState n = world.getBlockState(pos.relative(f.getOpposite()));
        if (!n.is(this) || !get(n, "slope").equals("flat")) return 0;
        return facing(n) == f.getClockWise() ? 1 : facing(n) == f.getCounterClockWise() ? 2 : 0;
    }

    private VoxelShape shape(BlockState s, BlockGetter world, BlockPos pos, boolean low) {
        int turns = turns(facing(s)), kind = switch (get(s, "slope")) {
            case "up_left" -> 3;
            case "up_right" -> 4;
            default -> corner(s, world, pos);
        };
        return SHAPES.computeIfAbsent(turns | kind << 2 | (low ? 64 : 0), k -> switch (kind) {
            case 1 -> boxes(turns, low, FLAT, LEFT);
            case 2 -> boxes(turns, low, FLAT, RIGHT);
            case 3 -> boxes(turns, low, UP_LEFT);
            case 4 -> boxes(turns, low, UP_RIGHT);
            default -> boxes(turns, low, FLAT);
        });
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext ctx) {
        return shape(state, world, pos, true);
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext ctx) {
        return shape(state, world, pos, false);
    }

    /** 바깥을 보고 놓는다. 대계단 위에서는 계단을 따라 기울기까지 맞춘다. */
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        Direction look = ctx.getHorizontalDirection();
        BlockState below = ctx.getLevel().getBlockState(ctx.getClickedPos().below()), s = defaultBlockState();
        if (below.getBlock() instanceof DecorBlock b && b.def.id.equals("grand_stair") && get(below, "piece").equals("stair")) {
            Direction up = facing(below).getOpposite();
            if (look.getAxis() == up.getAxis()) {
                // 계단을 따라 보고 있으면 누른 자리에서 가까운 옆으로
                double x = ctx.getClickLocation().x - ctx.getClickedPos().getX() - 0.5, z = ctx.getClickLocation().z - ctx.getClickedPos().getZ() - 0.5;
                Direction side = up.getClockWise();
                look = x * side.getStepX() + z * side.getStepZ() >= 0 ? side : side.getOpposite();
            }
            s = with(s, "slope", up == look.getClockWise() ? "up_left" : "up_right");
        }
        return with(s, "facing", look.getSerializedName());
    }

    /** 좌우를 뒤집으면 오르는 쪽도 바뀐다. */
    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE) return state;
        String s = get(state, "slope");
        return with(super.mirror(state, mirror), "slope", s.equals("up_left") ? "up_right" : s.equals("up_right") ? "up_left" : s);
    }
}
