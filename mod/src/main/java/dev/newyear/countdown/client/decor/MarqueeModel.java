package dev.newyear.countdown.client.decor;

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
 * 마키 조명: 한 칸에 전구 넷. 전구의 번호를 월드 좌표에서 세므로 길게 이어도 불빛이 끊기지 않고 흐르고,
 * 깜빡임은 움직이는 텍스처가 맡아 매 프레임 할 일이 없다. shape=auto 면 이웃을 보고 가로·세로·모서리를 고른다.
 */
final class MarqueeModel extends Baked {
    static final Map<String, Integer> PHASES = Map.of("steady", 1, "chase", 4, "chase_reverse", 4, "bounce", 8, "odd_even", 2, "twinkle", 8, "wave", 8);
    private static final int LEFT = 1, RIGHT = 2, UP = 4, DOWN = 8;
    private static final int[] MULTI = {0xFFFF5A48, 0xFFFFD24A, 0xFF5BE07A, 0xFF5AB4FF};

    record Unbaked() implements CustomUnbakedBlockStateModel {
        static final MapCodec<Unbaked> CODEC = MapCodec.unit(new Unbaked());

        @Override
        public MapCodec<Unbaked> codec() {
            return CODEC;
        }

        @Override
        public BlockStateModel bake(ModelBaker baker) {
            Map<String, Material.Baked> m = new HashMap<>();
            PHASES.forEach((mode, n) -> {
                for (int i = 0; i < n; i++) {
                    m.put(mode + i, sprite(baker, "bulb/" + mode + "_" + i));
                    m.put("halo_" + mode + i, sprite(baker, "bulb/halo_" + mode + "_" + i));
                }
            });
            for (String s : List.of("gold", "brass", "chrome", "black", "socket")) m.put("mat_" + s, sprite(baker, "mat/" + s));
            m.put("mat_bed", sprite(baker, "mat/marquee_bed"));
            return new MarqueeModel(m);
        }

        @Override
        public void resolveDependencies(Resolver resolver) {}
    }

    private final Map<String, Material.Baked> sprites;

    private MarqueeModel(Map<String, Material.Baked> sprites) {
        super(sprites.get("mat_gold"), true);
        this.sprites = sprites;
    }

    @Override
    public Material.Baked particleMaterial(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        return sprites.getOrDefault("mat_" + DecorBlock.get(state, "frame"), particleMaterial());
    }

    @Override
    public void emitQuads(QuadEmitter e, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cull) {
        Direction face = DecorBlock.facing(state);
        Frame f = Frame.block(face);
        String shape = DecorBlock.get(state, "shape");
        int links = switch (shape) {
            case "horizontal" -> LEFT | RIGHT;
            case "vertical" -> UP | DOWN;
            default -> links(level, pos, state, f);
        };
        boolean round = shape.equals("auto_round");
        Material.Baked frame = sprites.get("mat_" + DecorBlock.get(state, "frame")), bed = sprites.get("mat_bed");
        // 전구가 놓일 네 자리 (판 좌표, 1/16 칸)
        float[][] at;
        boolean corner = Integer.bitCount(links) == 2 && links != (LEFT | RIGHT) && links != (UP | DOWN);
        if (corner) {
            int sx = (links & RIGHT) != 0 ? 1 : -1, sy = (links & UP) != 0 ? 1 : -1;
            // 왼쪽·위쪽 끝에서 들어와 오른쪽·아래쪽 끝으로 나간다
            float[][] p = round ? new float[][]{{6, 0.4f}, {2.6f, 0.9f}, {0.9f, 2.6f}, {0.4f, 6}} : new float[][]{{6, 0}, {2, 0}, {0, 2}, {0, 6}};
            boolean fromX = sx < 0;
            at = new float[4][];
            for (int i = 0; i < 4; i++) {
                float[] q = p[fromX ? i : 3 - i];
                at[i] = new float[]{8 + sx * q[0], 8 + sy * q[1]};
            }
            arm(e, f, frame, bed, sx > 0 ? 5 : 0, 5, sx > 0 ? 16 : 11, 11, false);
            arm(e, f, frame, bed, 5, sy > 0 ? 11 : 0, 11, sy > 0 ? 16 : 5, true);
            // 바깥 모서리 턱
            box(e, f, frame, sx > 0 ? 4 : 11, 4, 0, sx > 0 ? 5 : 12, 12, 3, -1, false);
            box(e, f, frame, 5, sy > 0 ? 4 : 11, 0, 11, sy > 0 ? 5 : 12, 3, -1, false);
        } else if ((links & (LEFT | RIGHT)) != 0 && (links & (UP | DOWN)) != 0) {
            // 세 갈래·네 갈래: 가운데 판에 가지를 붙인다
            at = new float[][]{{2, 8}, {6, 8}, {10, 8}, {14, 8}};
            arm(e, f, frame, bed, 0, 5, 16, 11, false);
            if ((links & UP) != 0) arm(e, f, frame, bed, 5, 11, 11, 16, true);
            if ((links & DOWN) != 0) arm(e, f, frame, bed, 5, 0, 11, 5, true);
        } else if ((links & (UP | DOWN)) != 0) {
            at = new float[][]{{8, 14}, {8, 10}, {8, 6}, {8, 2}};
            arm(e, f, frame, bed, 5, 0, 11, 16, true);
        } else {
            at = new float[][]{{2, 8}, {6, 8}, {10, 8}, {14, 8}};
            arm(e, f, frame, bed, 0, 5, 16, 11, false);
        }

        String mode = DecorBlock.get(state, "mode"), color = DecorBlock.get(state, "color");
        int n = PHASES.get(mode), base = 4 * (dot(pos, f.right()) - dot(pos, f.up()));
        Material.Baked socket = sprites.get("mat_socket");
        for (int i = 0; i < 4; i++) {
            int k = base + i;
            int phase = mode.equals("twinkle") ? (int) ((pos.asLong() * 31 + i) * 0x9E3779B97F4A7C15L >>> 61) : Mth.positiveModulo(k, n);
            Material.Baked glass = sprites.get(mode + phase), halo = sprites.get("halo_" + mode + phase);
            int c = switch (color) {
                case "cool" -> 0xFFE6F2FF;
                case "red" -> 0xFFFF5648;
                case "multi" -> MULTI[Mth.positiveModulo(k, 4)];
                default -> 0xFFFFC765;
            };
            float x = at[i][0], y = at[i][1];
            box(e, f, socket, x - 1.1f, y - 1.1f, 1.6f, x + 1.1f, y + 1.1f, 2.4f, -1, false);
            // 바탕에 번지는 빛
            float hz = 1.62f + i * 0.02f;
            face(e, f, halo, x - 3, y + 3, hz, x - 3, y - 3, hz, x + 3, y - 3, hz, x + 3, y + 3, hz, 0, 0, 16, 16, c, true);
            // 둥근 유리: 엇갈린 두 상자와 밝은 끝
            box(e, f, glass, x - 1.5f, y - 1, 2.4f, x + 1.5f, y + 1, 4.4f, c, true);
            box(e, f, glass, x - 1, y - 1.5f, 2.4f, x + 1, y + 1.5f, 4.38f, c, true);
            box(e, f, glass, x - 0.8f, y - 0.8f, 4.4f, x + 0.8f, y + 0.8f, 5.1f, mix(c), true);
        }
    }

    /** 바탕 판과 양옆 턱. */
    private static void arm(QuadEmitter e, Frame f, Material.Baked frame, Material.Baked bed, float x0, float y0, float x1, float y1, boolean upright) {
        box(e, f, bed, x0, y0, 0, x1, y1, 1.6f, -1, false);
        if (upright) {
            box(e, f, frame, x0 - 1, y0, 0, x0, y1, 3, -1, false);
            box(e, f, frame, x1, y0, 0, x1 + 1, y1, 3, -1, false);
        } else {
            box(e, f, frame, x0, y0 - 1, 0, x1, y0, 3, -1, false);
            box(e, f, frame, x0, y1, 0, x1, y1 + 1, 3, -1, false);
        }
    }

    /** 필라멘트 쪽의 더 밝은 색. */
    private static int mix(int c) {
        return 0xFF000000 | ((c >> 16 & 255) + 510) / 3 << 16 | ((c >> 8 & 255) + 510) / 3 << 8 | ((c & 255) + 510) / 3;
    }

    private static int dot(BlockPos p, org.joml.Vector3f v) {
        return Math.round(p.getX() * v.x + p.getY() * v.y + p.getZ() * v.z);
    }

    private static int links(BlockAndTintGetter level, BlockPos pos, BlockState s, Frame f) {
        int m = 0;
        org.joml.Vector3f[] d = {new org.joml.Vector3f(f.right()).negate(), f.right(), f.up(), new org.joml.Vector3f(f.up()).negate()};
        for (int i = 0; i < 4; i++) {
            BlockState n = level.getBlockState(pos.offset(Math.round(d[i].x), Math.round(d[i].y), Math.round(d[i].z)));
            if (n.is(s.getBlock()) && DecorBlock.facing(n) == DecorBlock.facing(s)) m |= 1 << i;
        }
        return m;
    }
}
