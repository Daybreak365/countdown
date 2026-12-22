package dev.newyear.countdown.client.decor;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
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
 * 고급 벽 마감 (wall_panel): 월드 좌표로 이어지는 바탕 위에 진짜 입체를 덧댄다.
 * 대리석은 4칸마다 금선, 가죽은 단추, 월넛은 패널 틀, 금색 줄무늬는 세로 골. 벽의 맨 아래에는 걸레받이, 맨 위에는 몰딩이 저절로 붙는다.
 */
final class PanelModel extends Baked {
    /** 바탕 한 장이 덮는 칸 수. */
    private static int tile(String finish) {
        return finish.endsWith("marble") ? 4 : 1;
    }

    record Unbaked(List<String> finishes) implements CustomUnbakedBlockStateModel {
        static final MapCodec<Unbaked> CODEC = Codec.STRING.listOf().fieldOf("finishes").xmap(Unbaked::new, Unbaked::finishes);

        @Override
        public MapCodec<Unbaked> codec() {
            return CODEC;
        }

        @Override
        public BlockStateModel bake(ModelBaker baker) {
            Map<String, Material.Baked> m = new HashMap<>();
            for (String f : finishes) m.put(f, sprite(baker, "wall/" + f));
            for (String s : List.of("gold", "walnut", "walnut_dark", "black", "brass")) m.put("mat_" + s, sprite(baker, "mat/" + s));
            return new PanelModel(m, m.get(finishes.getFirst()));
        }

        @Override
        public void resolveDependencies(Resolver resolver) {}
    }

    private final Map<String, Material.Baked> sprites;

    private PanelModel(Map<String, Material.Baked> sprites, Material.Baked particle) {
        super(particle, false);
        this.sprites = sprites;
    }

    @Override
    public Material.Baked particleMaterial(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        return sprites.getOrDefault(DecorBlock.get(state, "finish"), particleMaterial());
    }

    /** 벽을 마주 보고 오른쪽으로 갈수록 커지는 좌표. */
    static int across(BlockPos p, Direction face) {
        return switch (face) {
            case NORTH -> -p.getX() - 1;
            case SOUTH -> p.getX();
            case WEST -> p.getZ();
            case EAST -> -p.getZ() - 1;
            default -> p.getX();
        };
    }

    @Override
    public void emitQuads(QuadEmitter e, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cull) {
        String finish = DecorBlock.get(state, "finish"), trim = DecorBlock.get(state, "trim");
        Material.Baked base = sprites.get(finish), gold = sprites.get("mat_gold");
        int n = tile(finish);
        boolean auto = trim.equals("auto"), bottom = trim.equals("bottom") || trim.equals("both") || auto && !level.getBlockState(pos.below()).is(state.getBlock()),
                top = trim.equals("top") || trim.equals("both") || auto && !level.getBlockState(pos.above()).is(state.getBlock());
        for (Direction d : Direction.values()) {
            if (cull.test(d)) continue;
            boolean side = d.getAxis().isHorizontal();
            int u = Mth.positiveModulo(across(pos, d), n), v = Mth.positiveModulo(side ? -pos.getY() - 1 : d == Direction.UP ? pos.getZ() : -pos.getZ() - 1, n);
            Frame f = Frame.block(d);
            quad(e, base, CarpetModel.plate(f, 0, 0, 1, 1, 1), (float) u / n, (float) v / n, (u + 1f) / n, (v + 1f) / n, d, -1, false);
            if (!side || level.getBlockState(pos.relative(d)).canOcclude()) continue;
            Frame w = f.at(0, 0, 1);   // 벽면 위
            float y0 = bottom ? 3.5f : 0, y1 = top ? 13 : 16;
            relief(e, w, finish, u, y0, y1);
            // 바깥 모서리에서 띠 두 개가 만나는 곳: 남북 면의 띠만 튀어나온 만큼 더 길게 해서 채운다
            boolean ns = d.getAxis() == Direction.Axis.Z;
            float a = ns && open(level, pos, d.getClockWise()) ? 1 : 0, b = ns && open(level, pos, d.getCounterClockWise()) ? 1 : 0;
            Material.Baked plinth = sprites.get(finish.startsWith("white") ? "mat_gold" : finish.equals("walnut_panel") ? "mat_walnut_dark" : "mat_black");
            if (bottom) {
                box(e, w, plinth, -a, 0, 0, 16 + b, 2.6f, 1, -1, false);
                box(e, w, gold, -a * 0.6f, 2.6f, 0, 16 + b * 0.6f, 3.5f, 0.6f, -1, false);
            }
            if (top) {
                box(e, w, gold, -a * 0.6f, 13, 0, 16 + b * 0.6f, 14, 0.6f, -1, false);
                box(e, w, finish.equals("walnut_panel") ? sprites.get("mat_walnut") : gold, -a, 14, 0, 16 + b, 16, 1, -1, false);
            }
        }
    }

    private static boolean open(BlockAndTintGetter level, BlockPos pos, Direction d) {
        return !level.getBlockState(pos.relative(d)).canOcclude();
    }

    private void relief(QuadEmitter e, Frame w, String finish, int u, float y0, float y1) {
        Material.Baked gold = sprites.get("mat_gold");
        switch (finish) {
            case "black_marble", "white_marble" -> {
                if (u == 0) box(e, w, gold, 0, y0, 0, 0.7f, y1, 0.25f, -1, false);
            }
            case "gold_stripe" -> {
                for (int i = 0; i < 4; i++) box(e, w, gold, 1.2f + i * 4, y0, 0, 2.8f + i * 4, y1, 0.7f, -1, false);
            }
            case "walnut_panel" -> {
                Material.Baked wood = sprites.get("mat_walnut");
                box(e, w, wood, 0, y0, 0, 2, y1, 0.8f, -1, false);
                box(e, w, wood, 14, y0, 0, 16, y1, 0.8f, -1, false);
                if (y0 > 0) box(e, w, wood, 2, y0, 0, 14, y0 + 1.5f, 0.8f, -1, false);
                if (y1 < 16) box(e, w, wood, 2, y1 - 1.5f, 0, 14, y1, 0.8f, -1, false);
                float a = y0 > 0 ? y0 + 3 : 0, b = y1 < 16 ? y1 - 3 : 16;
                box(e, w, gold, 3.4f, a, 0, 3.8f, b, 0.3f, -1, false);
                box(e, w, gold, 12.2f, a, 0, 12.6f, b, 0.3f, -1, false);
            }
            default -> {
                // 퀼팅 가죽: 꿰맨 줄이 만나는 곳마다 금 단추
                for (int[] p : new int[][]{{4, 8}, {12, 8}, {8, 0}, {0, 0}}) {
                    float x = p[0], y = p[1];
                    if (y - 0.7f < y0 && y0 > 0) continue;
                    if (y == 0) y = 0.7f;
                    if (x == 0) x = 0.7f;
                    box(e, w, gold, x - 0.7f, y - 0.7f, 0, x + 0.7f, y + 0.7f, 0.5f, -1, false);
                }
            }
        }
    }
}
