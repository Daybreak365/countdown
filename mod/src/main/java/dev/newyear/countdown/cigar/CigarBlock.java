package dev.newyear.countdown.cigar;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** 상 위에 놓는 시가 용품: 재떨이, 상자, 휴미더, 거치대, 습도계. 아래 블록이 낮으면(탁자 상판·반 블록) 그 위에 내려앉는다. */
public final class CigarBlock extends BaseEntityBlock {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public final Kind kind;

    public enum Kind {
        /** 이름, 폭·높이·깊이(px), 시가 자리 수, 재떨이인지, 뚜껑이 있는지. */
        ASHTRAY_CRYSTAL("ashtray_crystal", 4.4, 1.2, 4.4, 4, true, false), ASHTRAY_CERAMIC("ashtray_ceramic", 4.7, 1.1, 4.7, 3, true, false), ASHTRAY_BRASS("ashtray_brass", 4.4, 1.2, 4.4, 2, true, false),
        BOX("wood_box", 6.0, 1.6, 4.7, 10, false, true), HUMIDOR("humidor", 9.8, 3.1, 6.4, 16, false, true), STAND("cigar_stand", 2.0, 1.4, 2.6, 1, false, false),
        HYGROMETER("hygrometer", 2.1, 2.4, 1.3, 0, false, false);

        /** 모델의 앵커(rest0…)와 같은 홈 자리 (mm: x, z). */
        private static final double[][] CRYSTAL = {{70, 0}, {0, -70}, {-70, 0}, {0, 70}}, CERAMIC = {{85, 0}, {-42.5, -73.6}, {-42.5, 73.6}}, BRASS = {{-9, 27}, {9, -27}};

        /** 시가 자리의 (x, z) mm. */
        public double[] at(int i) {
            return switch (this) {
                case ASHTRAY_CRYSTAL -> CRYSTAL[i];
                case ASHTRAY_CERAMIC -> CERAMIC[i];
                case ASHTRAY_BRASS -> BRASS[i];
                case BOX -> new double[]{-95.08 + 21.129 * i, 0};
                case HUMIDOR -> new double[]{i < 8 ? -161.41 + 21.175 * i : 13.19 + 21.175 * (i - 8), 0};
                default -> new double[]{0, 0};
            };
        }

        /** 들어가는 가장 긴 시가 (mm). */
        public double longest() {
            return this == BOX ? 157 : 999;
        }

        public final String id;
        public final double w, h, d;
        public final int slots;
        public final boolean tray, lid;

        Kind(String id, double w, double h, double d, int slots, boolean tray, boolean lid) {
            this.id = id;
            this.w = w;
            this.h = h;
            this.d = d;
            this.slots = slots;
            this.tray = tray;
            this.lid = lid;
        }
    }

    CigarBlock(Properties p, Kind kind) {
        super(p);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockState s = defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
        return s.canSurvive(c.getLevel(), c.getClickedPos()) ? s : null;
    }

    /** 아래 블록의 윗면이 이 칸 바닥보다 얼마나 낮은지 (0 ~ -0.8). */
    public static double drop(BlockGetter l, BlockPos pos) {
        BlockState below = l.getBlockState(pos.below());
        VoxelShape s = below.getShape(l, pos.below());
        if (s.isEmpty()) return 0;
        double top = -9;
        for (var b : s.toAabbs()) if (b.minX < 0.6 && b.maxX > 0.4 && b.minZ < 0.6 && b.maxZ > 0.4) top = Math.max(top, b.maxY);
        if (top < 0) top = s.max(Direction.Axis.Y);
        return Math.clamp(top - 1, -0.8, 0);
    }

    private static final java.util.Map<String, double[]> SHIFTS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final double[] NONE = {0, 0};

    /** 짠 테이블 위에서는 잔과 안주 접시가 놓이는 곳을 비켜 앉는다: 칸 가운데에서 벗어난 거리 {x, z} (블록). */
    public static double[] shift(BlockGetter l, BlockPos pos) {
        BlockPos p = pos.below();
        BlockState b = l.getBlockState(p);
        dev.newyear.countdown.jjan.JjanTables.Def def;
        Direction f;
        BlockPos m;
        if (b.getBlock() instanceof dev.newyear.countdown.jjan.JjanTableBlock t) {
            def = t.def;
            f = b.getValue(dev.newyear.countdown.jjan.JjanTableBlock.FACING);
            m = p;
        } else if (b.getBlock() instanceof dev.newyear.countdown.jjan.JjanPartBlock t) {
            def = t.def;
            f = b.getValue(dev.newyear.countdown.jjan.JjanPartBlock.FACING);
            m = dev.newyear.countdown.jjan.JjanLayout.masterOf(p, b);
        } else return NONE;
        double[] c = dev.newyear.countdown.jjan.JjanLayout.toLocal(m, f, new net.minecraft.world.phys.Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5));
        double[] s = SHIFTS.computeIfAbsent(def.id + Math.round(c[0]) + "," + Math.round(c[2]), k -> clear(def, c[0], c[2]));
        var w = dev.newyear.countdown.jjan.JjanLayout.dirToWorld(f, s[0], 0, s[1]);
        return new double[]{w.x, w.z};
    }

    static double[] clear(dev.newyear.countdown.jjan.JjanTables.Def def, double x, double z) {
        double best = 1e9;
        double[] at = NONE;
        for (int i = -7; i <= 7; i++) for (int j = -7; j <= 7; j++) {
            double dx = i / 16.0, dz = j / 16.0, cost = 0.05 * Math.hypot(dx, dz);
            for (int a = 0; a < 8; a++) if (!def.inRegion(x + dx + 0.16 * Math.cos(a * Math.PI / 4), z + dz + 0.16 * Math.sin(a * Math.PI / 4))) cost += 0.2;
            for (int n = 0; n < def.seats.size(); n++) {
                double[] dish = def.anju(n);
                cost += Math.max(0, 0.40 - Math.hypot(x + dx - def.seats.get(n).homeX(), z + dz - def.seats.get(n).homeZ()));
                cost += Math.max(0, 0.42 - Math.hypot(x + dx - dish[0], z + dz - dish[1]));
            }
            if (cost < best - 1e-9) {
                best = cost;
                at = new double[]{dx, dz};
            }
        }
        return at;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader l, BlockPos pos) {
        VoxelShape s = l.getBlockState(pos.below()).getShape(l, pos.below());
        return !s.isEmpty() && s.max(Direction.Axis.Y) > 0.19;
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction dir, BlockPos from, BlockState fromState, RandomSource random) {
        return dir == Direction.DOWN && !state.canSurvive(level, pos) ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter l, BlockPos pos, CollisionContext ctx) {
        boolean turn = state.getValue(FACING).getAxis() == Direction.Axis.X;
        double w = (turn ? kind.d : kind.w) / 2, d = (turn ? kind.w : kind.d) / 2, y = drop(l, pos) * 16;
        double[] s = shift(l, pos);
        return Block.box(8 - w, y, 8 - d, 8 + w, y + kind.h, 8 + d).move(s[0], 0, s[1]);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return kind.tray ? new AshtrayEntity(pos, state) : new CigarRackEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) return null;
        return kind.tray ? (l, p, s, be) -> ((AshtrayEntity) be).tick() : (l, p, s, be) -> ((CigarRackEntity) be).tick();
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        boolean cigar = stack.getItem() instanceof CigarItem;
        if (!cigar && !stack.isEmpty()) return kind.slots == 0 ? InteractionResult.PASS : InteractionResult.TRY_WITH_EMPTY_HAND;
        if (kind.slots == 0) return InteractionResult.PASS;
        if (player instanceof ServerPlayer sp) {
            if (level.getBlockEntity(pos) instanceof AshtrayEntity a) Cigars.useTray(sp, a, hit.getLocation());
            else if (level.getBlockEntity(pos) instanceof CigarRackEntity r) r.use(sp, stack, hit.getLocation());
        }
        return InteractionResult.CONSUME;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        // 다른 것을 든 채로도 뚜껑은 여닫을 수 있다
        if (!kind.lid) return InteractionResult.PASS;
        if (player instanceof ServerPlayer && level.getBlockEntity(pos) instanceof CigarRackEntity r) r.toggle();
        return InteractionResult.CONSUME;
    }

    /** 월드 자리를 이 물건의 좌표(mm, 앞 = +z)로. */
    public static double[] local(BlockState s, BlockPos pos, net.minecraft.world.phys.Vec3 w) {
        double x = w.x - pos.getX() - 0.5, z = w.z - pos.getZ() - 0.5;
        Direction f = s.getValue(FACING);
        double fx = f.getStepX(), fz = f.getStepZ();
        return new double[]{(x * fz - z * fx) * 625, (x * fx + z * fz) * 625};
    }
}
