package dev.newyear.countdown.client.decor;

import com.mojang.math.Quadrant;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.newyear.countdown.decor.DecorBlock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.CustomUnbakedBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 이웃과 이어지는 모델: 조각마다 상태 조건(when)과 이웃 조건(near)이 맞으면 그린다.
 * near 는 쉼표로 잇는 이름들이고 앞에 ! 를 붙이면 반대다. 방향은 블록의 앞면을 마주 볼 때 기준.
 * <ul>
 *   <li>left·right·up·down·front·back : 그쪽에 같은 블록이 있다</li>
 *   <li>inner_left·inner_right : 앞쪽 이웃이 옆을 보고 있어 안쪽으로 꺾이는 모서리다 (left = 왼쪽에도 등이 있다)</li>
 *   <li>outer_left·outer_right : 뒤쪽 이웃이 옆을 보고 있어 바깥으로 꺾이는 모서리다</li>
 * </ul>
 * 같은 상태에 조각이 여럿이면 pick 으로 위치마다 하나를 고른다 (선반의 술병 배열).
 */
final class ConnectedModel extends Baked {
    private static final List<String> NAMES = List.of("left", "right", "up", "down", "front", "back", "inner_left", "inner_right", "outer_left", "outer_right");

    record Part(Identifier model, Map<String, String> when, String near, int pick, int of, int turn) {
        static final Codec<Part> CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.fieldOf("model").forGetter(Part::model),
                Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("when", Map.of()).forGetter(Part::when),
                Codec.STRING.optionalFieldOf("near", "").forGetter(Part::near),
                Codec.INT.optionalFieldOf("pick", 0).forGetter(Part::pick),
                Codec.INT.optionalFieldOf("of", 1).forGetter(Part::of),
                Codec.INT.optionalFieldOf("turn", 0).forGetter(Part::turn)
        ).apply(i, Part::new));

        boolean fits(BlockState s) {
            for (Map.Entry<String, String> e : when.entrySet()) {
                String v = DecorBlock.get(s, e.getKey());
                boolean ok = false;
                for (String w : e.getValue().split("\\|")) ok |= w.equals(v);
                if (!ok) return false;
            }
            return true;
        }
    }

    record Unbaked(List<Part> parts) implements CustomUnbakedBlockStateModel {
        static final MapCodec<Unbaked> CODEC = Part.CODEC.listOf().fieldOf("parts").xmap(Unbaked::new, Unbaked::parts);

        @Override
        public MapCodec<Unbaked> codec() {
            return CODEC;
        }

        @Override
        public BlockStateModel bake(ModelBaker baker) {
            List<Piece> out = new ArrayList<>();
            for (Part p : parts) {
                BlockStateModelPart[] turned = new BlockStateModelPart[4];
                for (int t = 0; t < 4; t++) turned[t] = new Variant(p.model).withYRot(Quadrant.values()[(t + p.turn) & 3]).bake(baker);
                int need = 0, not = 0;
                for (String n : p.near.split(",")) {
                    if (n.isEmpty()) continue;
                    boolean no = n.startsWith("!");
                    int bit = 1 << NAMES.indexOf(no ? n.substring(1) : n);
                    if (no) not |= bit;
                    else need |= bit;
                }
                out.add(new Piece(p, turned, need, not));
            }
            return new ConnectedModel(out);
        }

        @Override
        public void resolveDependencies(Resolver resolver) {
            for (Part p : parts) resolver.markDependency(p.model);
        }
    }

    private record Piece(Part part, BlockStateModelPart[] turned, int need, int not) {}

    private final List<Piece> pieces;
    private final Map<BlockState, Piece[]> byState = new ConcurrentHashMap<>();

    private ConnectedModel(List<Piece> pieces) {
        super(pieces.getFirst().turned[0].particleMaterial(), false);
        this.pieces = pieces;
    }

    @Override
    public int materialFlags() {
        int f = 0;
        for (Piece p : pieces) f |= p.turned[0].materialFlags();
        return f;
    }

    private Piece[] of(BlockState state) {
        return byState.computeIfAbsent(state, s -> pieces.stream().filter(p -> p.part.fits(s)).toArray(Piece[]::new));
    }

    /** 부서지는 금 등 위치를 모르는 곳에서는 혼자 선 모습으로. */
    @Override
    public void collectParts(RandomSource random, List<BlockStateModelPart> output) {
        for (Piece p : pieces) if (p.need == 0 && p.part.pick == 0 && p.part.when.isEmpty()) output.add(p.turned[0]);
    }

    @Override
    public void emitQuads(QuadEmitter e, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cull) {
        Direction f = DecorBlock.facing(state);
        int turns = DecorBlock.turns(f), near = -1, hash = -1;
        for (Piece p : of(state)) {
            if ((p.need | p.not) != 0) {
                if (near < 0) near = near(level, pos, state, f);
                if ((near & p.need) != p.need || (near & p.not) != 0) continue;
            }
            if (p.part.of > 1) {
                if (hash < 0) hash = (int) ((pos.asLong() * 0x9E3779B97F4A7C15L >>> 40) & 0x7FFFFFFF);
                if (hash % p.part.of != p.part.pick) continue;
            }
            p.turned[turns].emitQuads(e, cull);
        }
    }

    private static int near(BlockAndTintGetter level, BlockPos pos, BlockState s, Direction f) {
        int m = 0;
        if (f.getAxis().isVertical()) f = Direction.NORTH;
        Direction left = f.getClockWise();   // 마주 보는 사람의 왼쪽
        Direction[] d = {left, left.getOpposite(), Direction.UP, Direction.DOWN, f, f.getOpposite()};
        for (int i = 0; i < 6; i++) {
            BlockState n = level.getBlockState(pos.relative(d[i]));
            if (!n.is(s.getBlock())) continue;
            Direction nf = DecorBlock.facing(n);
            if (i < 4 ? nf != f.getOpposite() : nf.getAxis() == f.getAxis()) m |= 1 << i;
            if (i == 4 && nf.getAxis() != f.getAxis() && nf.getAxis().isHorizontal()) m |= 1 << (nf == left ? 7 : 6);
            if (i == 5 && nf.getAxis() != f.getAxis() && nf.getAxis().isHorizontal()) m |= 1 << (nf == left ? 8 : 9);
        }
        return m;
    }
}
