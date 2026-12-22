package dev.newyear.countdown.client.decor;

import com.mojang.serialization.MapCodec;
import dev.newyear.countdown.decor.CarpetBlock;
import dev.newyear.countdown.decor.CarpetMedallionBlock;
import dev.newyear.countdown.decor.DecorBlock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.CustomUnbakedBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 카지노 카펫: 무늬 한 장이 4×4 칸이고 월드 좌표로 자리를 정하므로 어디서부터 깔아도 이음매 없이 이어진다.
 * 금색 테두리는 바탕보다 조금 도톰한 띠다. border=auto 면 같은 색 카펫이 끊기는 쪽에 스스로 두른다.
 */
final class CarpetModel extends Baked {
    private static final int TILE = 4;
    /** 테두리 폭과 바탕 위로 올라온 높이, 얇은 카펫 두께 (1/16 칸). */
    private static final float W = 6, RAISE = 0.35f, THIN = 1;

    record Unbaked(List<String> colors, List<String> patterns) implements CustomUnbakedBlockStateModel {
        static final MapCodec<Unbaked> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.mapCodec(i -> i.group(
                com.mojang.serialization.Codec.STRING.listOf().fieldOf("colors").forGetter(Unbaked::colors),
                com.mojang.serialization.Codec.STRING.listOf().fieldOf("patterns").forGetter(Unbaked::patterns)).apply(i, Unbaked::new));

        @Override
        public MapCodec<Unbaked> codec() {
            return CODEC;
        }

        @Override
        public BlockStateModel bake(ModelBaker baker) {
            Map<String, Material.Baked> m = new HashMap<>();
            for (String c : colors) {
                for (String p : patterns) m.put(c + "_" + p, sprite(baker, "carpet/" + c + "_" + p));
                m.put(c + "_border", sprite(baker, "carpet/" + c + "_border"));
                m.put(c + "_pile", sprite(baker, "carpet/" + c + "_pile"));
            }
            return new CarpetModel(m, m.get(colors.getFirst() + "_pile"));
        }

        @Override
        public void resolveDependencies(Resolver resolver) {}
    }

    private final Map<String, Material.Baked> sprites;

    private CarpetModel(Map<String, Material.Baked> sprites, Material.Baked particle) {
        super(particle, false);
        this.sprites = sprites;
    }

    @Override
    public Material.Baked particleMaterial(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        return sprites.getOrDefault(DecorBlock.get(state, "color") + "_pile", particleMaterial());
    }

    @Override
    public void emitQuads(QuadEmitter e, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cull) {
        String color = DecorBlock.get(state, "color");
        boolean full = ((DecorBlock) state.getBlock()).def.full;
        float h = full ? 1 : THIN / 16;
        Direction f = DecorBlock.facing(state);
        Material.Baked pile = sprites.get(color + "_pile"), top;
        float[] uv = new float[4];
        if (state.getBlock() instanceof CarpetMedallionBlock) {
            float n = Integer.parseInt(DecorBlock.get(state, "size")), x = Integer.parseInt(DecorBlock.get(state, "x")), z = Integer.parseInt(DecorBlock.get(state, "z"));
            top = sprites.get(color + "_" + (n > 5 ? "medallion7" : "medallion5"));
            uv = new float[]{x / n, z / n, (x + 1) / n, (z + 1) / n};
            top(e, top, h, uv, 0, full, cull);
        } else {
            top = sprites.get(color + "_" + DecorBlock.get(state, "pattern"));
            int t = DecorBlock.turns(f), x = pos.getX(), z = pos.getZ();
            int u = Mth.positiveModulo(switch (t) { case 0 -> x; case 1 -> z; case 2 -> -x - 1; default -> -z - 1; }, TILE);
            int v = Mth.positiveModulo(switch (t) { case 0 -> z; case 1 -> -x - 1; case 2 -> -z - 1; default -> x; }, TILE);
            uv = new float[]{u / 4f, v / 4f, (u + 1) / 4f, (v + 1) / 4f};
            top(e, top, h, uv, t, full, cull);
        }
        // 옆과 아래
        for (Direction d : Direction.Plane.HORIZONTAL) {
            if (!full && level.getBlockState(pos.relative(d)).getBlock() instanceof CarpetBlock b && !b.def.full || cull.test(d)) continue;
            Frame fr = Frame.block(d);
            quad(e, pile, plate(fr, 0, 0, 1, h, 1), 0, 1 - h, 1, 1, d, -1, false);
        }
        if (!cull.test(Direction.DOWN)) quad(e, pile, plate(Frame.block(Direction.DOWN), 0, 0, 1, 1, 1), 0, 0, 1, 1, Direction.DOWN, -1, false);
        if (state.getBlock() instanceof CarpetMedallionBlock || full && cull.test(Direction.UP)) return;
        border(e, level, pos, state, color, full, f, h);
    }

    /** 무늬의 위쪽이 facing 을 보게, 윗면 네 귀에 uv 를 turns 만큼 돌려 단다. */
    private static void top(QuadEmitter e, Material.Baked m, float h, float[] uv, int turns, boolean full, Predicate<Direction> cull) {
        if (full && cull.test(Direction.UP)) return;
        float[][] corner = {{0, 0}, {0, 1}, {1, 1}, {1, 0}};
        for (int i = 0; i < 4; i++) {
            float x = corner[i][0], z = corner[i][1];
            float u = switch (turns) { case 0 -> x; case 1 -> z; case 2 -> 1 - x; default -> 1 - z; };
            float v = switch (turns) { case 0 -> z; case 1 -> 1 - x; case 2 -> 1 - z; default -> x; };
            e.pos(i, x, h, z);
            e.uv(i, Mth.lerp(u, uv[0], uv[2]), Mth.lerp(v, uv[1], uv[3]));
        }
        e.color(-1, -1, -1, -1);
        e.cullFace(full ? Direction.UP : null);
        e.nominalFace(Direction.UP);
        e.materialBake(m, net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView.BAKE_NORMALIZED);
        e.emit();
    }

    /** 판의 x0..x1, y0..y1 (칸 단위) 네모를 앞면 깊이 z 에. */
    static float[] plate(Frame f, float x0, float y0, float x1, float y1, float z) {
        return new float[]{f.px(x0, y1, z), f.py(x0, y1, z), f.pz(x0, y1, z), f.px(x0, y0, z), f.py(x0, y0, z), f.pz(x0, y0, z),
                f.px(x1, y0, z), f.py(x1, y0, z), f.pz(x1, y0, z), f.px(x1, y1, z), f.py(x1, y1, z), f.pz(x1, y1, z)};
    }

    /** 같은 색 카펫이 이어지는지. 테이블이 놓여 바닥 카펫으로 바뀐 칸도 이어진 것으로 본다. */
    private static boolean same(BlockAndTintGetter level, BlockPos p, String color, boolean full) {
        BlockState s = level.getBlockState(p);
        if (s.getBlock() instanceof CarpetBlock b && b.def.full == full) return DecorBlock.get(s, "color").equals(color);
        if (full) {   // 가구 밑에서 바뀐 바닥 칸: 이웃 칸의 바닥 위에 얇은 카펫이 이어진다
            BlockState above = level.getBlockState(p.above());
            return above.getBlock() instanceof CarpetBlock b && !b.def.full && DecorBlock.get(above, "color").equals(color);
        }
        if (s.isAir()) return false;
        BlockState below = level.getBlockState(p.below());
        return below.getBlock() instanceof CarpetBlock b && b.def.full && DecorBlock.get(below, "color").equals(color);
    }

    private void border(QuadEmitter e, BlockAndTintGetter level, BlockPos pos, BlockState state, String color, boolean full, Direction f, float h) {
        String mode = DecorBlock.get(state, "border");
        if (mode.equals("none")) return;
        Direction[] around = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        int t = DecorBlock.turns(f);
        boolean[] open = new boolean[4], inner = new boolean[4];   // inner[i] = i 쪽과 i+1 쪽 사이 구석
        switch (mode) {
            case "edge" -> open[t] = true;
            case "both" -> open[(t + 1) & 3] = open[(t + 3) & 3] = true;
            case "corner" -> open[t] = open[(t + 1) & 3] = true;
            case "end" -> open[t] = open[(t + 1) & 3] = open[(t + 3) & 3] = true;
            case "inner" -> inner[t] = true;
            default -> {
                for (int i = 0; i < 4; i++) open[i] = !same(level, pos.relative(around[i]), color, full);
                for (int i = 0; i < 4; i++) inner[i] = !open[i] && !open[(i + 1) & 3] && !same(level, pos.relative(around[i]).relative(around[(i + 1) & 3]), color, full);
            }
        }
        Material.Baked m = sprites.get(color + "_border");
        float y = h * 16 + RAISE;
        for (int i = 0; i < 4; i++) {
            boolean next = open[(i + 1) & 3], prev = open[(i + 3) & 3];
            // 카펫 위에서 i 쪽 가장자리를 위로 놓고 본 판: x = 오른쪽, y = i 쪽
            Frame fr = edge(i);
            if (open[i]) {
                float a = prev ? W : 0, b = next ? 16 - W : 16;
                strip(e, fr, m, a, 16 - W, b, 16, y, a, 0, b, 6);
                lip(e, fr, m, a, b, 16 - W, h * 16, y);
                Material.Baked pile = sprites.get(color + "_pile");
                quad(e, pile, upright(fr, 0, 16, 16, h * 16, y), 0, 0, 1, RAISE / 16, null, -1, false);
            }
            if (open[i] && next) strip(e, fr, m, 16 - W, 16 - W, 16, 16, y, 0, 6, 6, 12);
            else if (inner[i]) strip(e, fr, m, 16 - W, 16 - W, 16, 16, y, 6, 6, 12, 12);
        }
    }

    private static Frame edge(int i) {
        Frame f = Frame.block(Direction.UP);   // 오른쪽 = 동, 위 = 북
        for (int k = 0; k < i; k++) {
            // 시계 방향으로 90°: 위쪽이 동·남·서를 본다
            Frame g = f.at(0, 1, 0);
            f = new Frame(g.ox(), g.oy(), g.oz(), new org.joml.Vector3f(f.up()).negate(), new org.joml.Vector3f(f.right()), f.out());
        }
        return f;
    }

    /** 윗면 띠. 텍스처 좌표는 32×32 테두리 장(16 단위)의 u0 v0 u1 v1. */
    private static void strip(QuadEmitter e, Frame f, Material.Baked m, float x0, float y0, float x1, float y1, float z, float u0, float v0, float u1, float v1) {
        quad(e, m, plate(f, x0 / 16, y0 / 16, x1 / 16, y1 / 16, z / 16), u0 / 16, v0 / 16, u1 / 16, v1 / 16, null, -1, false);
    }

    /** 띠 안쪽의 도톰한 턱. */
    private static void lip(QuadEmitter e, Frame f, Material.Baked m, float x0, float x1, float y, float z0, float z1) {
        float[] p = upright(f, x1, x0, y, z0, z1);
        quad(e, m, p, 0, 5.4f / 16, (x1 - x0) / 16, 6f / 16, null, -1, false);
    }

    private static float[] upright(Frame f, float xa, float xb, float y, float z0, float z1) {
        xa /= 16; xb /= 16; y /= 16; z0 /= 16; z1 /= 16;
        return new float[]{f.px(xa, y, z1), f.py(xa, y, z1), f.pz(xa, y, z1), f.px(xa, y, z0), f.py(xa, y, z0), f.pz(xa, y, z0),
                f.px(xb, y, z0), f.py(xb, y, z0), f.pz(xb, y, z0), f.px(xb, y, z1), f.py(xb, y, z1), f.pz(xb, y, z1)};
    }
}
