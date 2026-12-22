package dev.newyear.countdown.decor;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.NewYearCountdown;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 꾸미기 블록. 속성·모양·밝기·배치 방법은 모두 {@link DecorDef} 에서 온다.
 * 이웃과 이어지는 모습(소파·선반·몰딩·카펫 테두리…)은 클라이언트가 이웃을 보고 그리므로 상태에 남기지 않는다:
 * /fill 이나 외부 월드 편집기로 놓아도 그대로 이어진다.
 */
public class DecorBlock extends Block {
    /** 생성자가 부르는 createBlockStateDefinition 에서 정의를 볼 수 있게 잠깐 둔다. */
    static DecorDef building;

    public final DecorDef def;
    private final Map<BlockState, VoxelShape[]> shapes = new ConcurrentHashMap<>();

    public DecorBlock(Properties settings) {
        super(settings);
        this.def = building;
        BlockState s = getStateDefinition().any();
        for (Map.Entry<String, String> e : def.defaults.entrySet()) s = with(s, e.getKey(), e.getValue());
        registerDefaultState(s);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        for (Map.Entry<String, Object> e : building.props.entrySet()) builder.add(property(e.getKey(), e.getValue()));
    }

    private static Property<?> property(String name, Object kind) {
        if (kind instanceof int[] r) return IntegerProperty.create(name, r[0], r[1]);
        if (kind instanceof List<?> l) {
            List<String> v = new ArrayList<>();
            for (Object o : l) v.add((String) o);
            return new ListProperty(name, v);
        }
        return switch ((String) kind) {
            case "facing" -> BlockStateProperties.HORIZONTAL_FACING;
            case "facing_all" -> BlockStateProperties.FACING;
            case "bool" -> BooleanProperty.create(name);
            default -> throw new IllegalArgumentException(name + ": " + kind);
        };
    }

    // ------------------------------------------------------------------ 상태 도우미

    /** 상태에서 바로 찾는다: 블록이 만들어지는 중(밝기 계산)에는 블록의 상태 정의가 아직 없다. */
    private static Property<?> property(BlockState s, String name) {
        for (Property<?> p : s.getProperties()) if (p.getName().equals(name)) return p;
        return null;
    }

    /** 이름과 글자로 상태를 바꾼다. 없는 속성이나 잘못된 값이면 그대로. */
    public static BlockState with(BlockState s, String name, String value) {
        Property<?> p = property(s, name);
        return p == null ? s : set(s, p, value);
    }

    private static <T extends Comparable<T>> BlockState set(BlockState s, Property<T> p, String value) {
        return p.getValue(value).map(v -> s.setValue(p, v)).orElse(s);
    }

    public static String get(BlockState s, String name) {
        Property<?> p = property(s, name);
        return p == null ? "" : name(s, p);
    }

    private static <T extends Comparable<T>> String name(BlockState s, Property<T> p) {
        return p.getName(s.getValue(p));
    }

    public static boolean matches(BlockState s, Map<String, String> when) {
        for (Map.Entry<String, String> e : when.entrySet()) if (!any(get(s, e.getKey()), e.getValue())) return false;
        return true;
    }

    /** want 는 | 로 이은 값들. */
    private static boolean any(String v, String want) {
        if (want.indexOf('|') < 0) return v.equals(want);
        for (String w : want.split("\\|")) if (w.equals(v)) return true;
        return false;
    }

    /** 북쪽에서 시계 방향으로 몇 번 돌았는지. */
    public static int turns(Direction d) {
        return d.getAxis().isVertical() ? 0 : (d.get2DDataValue() + 2) & 3;
    }

    public static Direction facing(BlockState s) {
        if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return s.getValue(BlockStateProperties.HORIZONTAL_FACING);
        return s.hasProperty(BlockStateProperties.FACING) ? s.getValue(BlockStateProperties.FACING) : Direction.NORTH;
    }

    static int light(DecorDef def, BlockState s) {
        if (!def.lightProp.isEmpty()) {
            String v = get(s, def.lightProp);
            if (!v.isEmpty() && Character.isDigit(v.charAt(0))) return Integer.parseInt(v);
            return v.equals("true") ? def.light : 0;
        }
        if (def.lightWhen.isEmpty()) return def.light;
        String[] kv = def.lightWhen.split("=");
        for (String v : kv[1].split("\\|")) if (get(s, kv[0]).equals(v)) return def.light;
        return 0;
    }

    // ------------------------------------------------------------------ 모양

    /** {선택 모양, 충돌 모양}. */
    private VoxelShape[] shape(BlockState state) {
        return shapes.computeIfAbsent(state, s -> {
            VoxelShape[] out = {Shapes.block(), Shapes.block()};
            for (DecorDef.Shape d : def.shapes) {
                if (!matches(s, d.when())) continue;
                out[0] = join(d.boxes(), s);
                out[1] = d.collision() != null ? join(d.collision(), s) : out[0];
                break;
            }
            if (def.collision.equals("none")) out[1] = Shapes.empty();
            return out;
        });
    }

    private static VoxelShape join(List<double[]> boxes, BlockState s) {
        Direction f = facing(s);
        VoxelShape v = Shapes.empty();
        for (double[] b : boxes) {
            double[] r = DecorDef.turn(b, turns(f));
            // 북쪽을 보던 앞면이 위(아래)를 보게 눕힌다
            if (f == Direction.UP) r = new double[]{b[0], 16 - b[5], b[1], b[3], 16 - b[2], b[4]};
            else if (f == Direction.DOWN) r = new double[]{b[0], b[2], 16 - b[4], b[3], b[5], 16 - b[1]};
            v = Shapes.or(v, box(r[0], r[1], r[2], r[3], r[4], r[5]));
        }
        return v.optimize();
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext ctx) {
        return shape(state)[0];
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext ctx) {
        return shape(state)[1];
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state) {
        return def.full ? Shapes.block() : Shapes.empty();
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter world, BlockPos pos) {
        return def.full ? super.getShadeBrightness(state, world, pos) : 1.0f;
    }

    @Override
    protected boolean propagatesSkylightDown(BlockState state) {
        return !def.full;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        if (state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return state.setValue(BlockStateProperties.HORIZONTAL_FACING, rotation.rotate(facing(state)));
        return state.hasProperty(BlockStateProperties.FACING) ? state.setValue(BlockStateProperties.FACING, rotation.rotate(facing(state))) : state;
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        if (mirror == Mirror.NONE) return state;
        BlockState s = state;
        if (def.props.containsKey("flip")) s = with(s, "flip", String.valueOf(!get(s, "flip").equals("true")));
        if (!def.props.containsKey("turn")) return rotate(s, mirror.getRotation(facing(s)));
        // 16방향: 북쪽에서 시계로 a×22.5°. 앞뒤(동서) 반전이면 -a, 좌우(남북) 반전이면 180° - a
        int a = turns(facing(s)) * 4 + Integer.parseInt(get(s, "turn"));
        a = Math.floorMod(mirror == Mirror.FRONT_BACK ? -a : 8 - a, 16);
        return with(with(s, "facing", List.of("north", "east", "south", "west").get(a / 4)), "turn", String.valueOf(a % 4));
    }

    // ------------------------------------------------------------------ 놓기

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        BlockState s = defaultBlockState();
        Direction face = ctx.getClickedFace(), toPlayer = ctx.getHorizontalDirection().getOpposite();
        switch (def.place) {
            case "face" -> s = s.setValue(BlockStateProperties.FACING, face);
            case "wall" -> s = s.setValue(BlockStateProperties.HORIZONTAL_FACING, face.getAxis().isHorizontal() ? face : toPlayer);
            case "mount" -> {
                String mount = face == Direction.UP ? "floor" : face == Direction.DOWN ? "ceiling" : "wall";
                s = with(s, "mount", mount);
                if (get(s, "mount").equals(mount) && face.getAxis().isHorizontal()) toPlayer = face;
                s = with(s, "facing", toPlayer.getSerializedName());
            }
            default -> s = with(s, "facing", toPlayer.getSerializedName());
        }
        return s;
    }

    /** 구조물의 part 번호 칸 (기준 칸에서). */
    BlockPos cell(BlockPos master, BlockState state, int part) {
        int[] c = def.parts.get(part), xz = DecorDef.turnCell(c[0], c[2], turns(facing(state)));
        return master.offset(xz[0], c[1], xz[1]);
    }

    /** 이 칸이 속한 구조물의 기준 칸. */
    public BlockPos master(BlockPos pos, BlockState state) {
        return def.parts.isEmpty() ? pos : pos.subtract(cell(BlockPos.ZERO, state, Integer.parseInt(get(state, "part"))));
    }

    /** 구조물의 다른 칸들도 같은 상태(part 만 다르게)로 놓는다. 한 칸짜리면 아무 일도 없다. */
    void placeParts(Level world, BlockPos master, BlockState state) {
        for (int i = 1; i < def.parts.size(); i++) world.setBlock(cell(master, state, i), with(state, "part", String.valueOf(i)), Block.UPDATE_ALL);
    }

    boolean fits(Level world, BlockPos master, BlockState state) {
        for (int i = 1; i < def.parts.size(); i++) {
            BlockPos p = cell(master, state, i);
            if (world.isOutsideBuildHeight(p) || !world.getBlockState(p).canBeReplaced()) return false;
        }
        return true;
    }

    /** 상태를 바꾼다. 구조물이면 모든 칸을 함께 (도구·조명 켜기). */
    void change(Level world, BlockPos pos, BlockState now, BlockState to) {
        if (def.parts.isEmpty()) {
            if (to != now) world.setBlock(pos, to, Block.UPDATE_ALL);
            if (!def.hasEntity(to)) world.removeBlockEntity(pos);
            return;
        }
        BlockPos master = master(pos, now);
        to = with(to, "facing", get(now, "facing"));   // 구조물은 칸 배치가 방향에 묶여 있어 돌리지 않는다
        for (int i = 0; i < def.parts.size(); i++) {
            BlockPos p = cell(master, now, i);
            if (world.getBlockState(p).is(this)) world.setBlock(p, with(to, "part", String.valueOf(i)), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel world, BlockPos pos, boolean moved) {
        super.affectNeighborsAfterRemoval(state, world, pos, moved);
        if (def.isLight() && def.field("Group") == null && !world.getBlockState(pos).is(this)) DecorLights.removed(world, pos);
        if (def.parts.isEmpty()) return;
        BlockPos master = master(pos, state);
        for (int i = 0; i < def.parts.size(); i++) {
            BlockPos p = cell(master, state, i);
            BlockState s = world.getBlockState(p);
            // 같은 구조물의 칸만: 방향과 part 번호가 맞아야 한다 (월드 편집으로 조각만 놓인 다른 구조물을 지우지 않게)
            if (!p.equals(pos) && s.is(this) && get(s, "part").equals(String.valueOf(i)) && facing(s) == facing(state)) {
                world.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
    }

    /** 벽·천장에 붙는 작은 장식(support)은 붙은 블록이 사라지면 함께 사라진다. */
    @Override
    protected BlockState updateShape(BlockState state, LevelReader world, ScheduledTickAccess ticks, BlockPos pos, Direction dir, BlockPos nPos, BlockState nState, RandomSource random) {
        if (def.support && dir == facing(state).getOpposite() && !holds(nState, world, nPos)) return Blocks.AIR.defaultBlockState();
        return super.updateShape(state, world, ticks, pos, dir, nPos, nState, random);
    }

    static boolean holds(BlockState s, BlockGetter world, BlockPos pos) {
        return !s.isAir() && !s.getShape(world, pos).isEmpty() && s.getFluidState().isEmpty();
    }

    // ------------------------------------------------------------------ 누르기

    /** 도구·줄 아이템과, 만드는 사람이 든 블록은 앉기·불 켜기보다 먼저 듣는다 (소파 옆에 소파를 이어 놓을 수 있게). */
    @Override
    protected InteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, Level world, BlockPos pos, Player player, net.minecraft.world.InteractionHand hand, BlockHitResult hit) {
        boolean building = stack.getItem() instanceof BlockItem && player.getAbilities().instabuild && !def.kind.equals("cashier") && !def.kind.equals("storage");
        if (building || stack.getItem() instanceof DecorTool || stack.getItem() instanceof DecorLinkItem) return InteractionResult.PASS;
        return super.useItemOn(stack, state, world, pos, player, hand, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        if (def.kind.equals("cashier")) {
            if (player instanceof ServerPlayer sp) dev.newyear.countdown.casino.ChipExchangeMenu.open(sp, pos);
            return InteractionResult.SUCCESS;
        }
        if (!def.seats.isEmpty() && !player.isSecondaryUseActive()) {
            if (world.isClientSide()) return InteractionResult.SUCCESS;
            return DecorSeat.sit((ServerPlayer) player, pos, state, def, hit.getLocation()) ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }
        // 불 켜기·창 열기는 만드는 사람만 (서버 손님이 조명을 끄고 다니지 않게)
        if (!def.toggle.isEmpty() && player.getAbilities().instabuild) {
            if (!world.isClientSide()) {
                boolean on = !get(state, def.toggle).equals("true");
                change(world, pos, state, with(state, def.toggle, String.valueOf(on)));
                world.playSound(null, pos, net.minecraft.sounds.SoundEvents.WOODEN_BUTTON_CLICK_ON, net.minecraft.sounds.SoundSource.BLOCKS, 0.4f, on ? 1.2f : 0.9f);
            }
            return InteractionResult.SUCCESS;
        }
        return super.useWithoutItem(state, world, pos, player, hit);
    }

    /** 카지노·짠 테이블, 가구, 로프 기둥처럼 깔린 카펫을 밀어내고 바닥에 서는 이 모드의 블록인지. */
    static boolean isTable(Block b) {
        var id = BuiltInRegistries.BLOCK.getKey(b);
        if (b instanceof DecorBlock d) return d.def.place.equals("floor") && !d.def.full && !d.def.kind.equals("carpet") && !d.def.kind.equals("sign");
        return id.getNamespace().equals(NewYearCountdown.MOD_ID);
    }

    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext ctx) {
        return def.kind.equals("carpet") && !def.full && ctx.getItemInHand().getItem() instanceof BlockItem i && isTable(i.getBlock());
    }

    @Override
    protected boolean canBeReplaced(BlockState state, Fluid fluid) {
        return false;
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader world, BlockPos pos, BlockState state, boolean includeData) {
        return DecorItem.stack(this, state);
    }

    @Override
    public void animateTick(BlockState state, Level world, BlockPos pos, RandomSource random) {
        DecorEffects.tick(def.id, state, world, pos, random);
    }
}
