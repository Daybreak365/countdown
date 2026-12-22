package dev.newyear.countdown.client.decor;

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
import net.fabricmc.fabric.api.client.renderer.v1.mesh.MutableQuadView;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.fabricmc.fabric.api.util.TriState;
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
 * 다각형으로 만든 조립식 블록 (지붕·몰딩·기둥·난간·계단·천장·고드름…). 상자 모델로는 못 만드는 경사와 곡면을 청크 메시에 그대로 굽는다.
 * <p>
 * 조각(part)마다 상태 조건 when 과 이웃 조건식 near 가 있고, 맞는 조각만 그린다. 이웃은 그리는 순간에 보므로 상태에 남지 않는다.
 * near 의 문법은 tools/decor/tiles.py 와 같다: {@code x,y,z:조건+조건}, {@code &(a;b)}, {@code |(a;b)}, {@code !(a)}.
 * wall/ 재질은 4칸 무늬라 월드 좌표로 이어 붙인다: 넓게 놓아도 이음매와 되풀이가 없다.
 */
final class MeshModel extends Baked {
    /** 면 하나 = 텍스처 번호, 빛, 점 12개, uv 8개. */
    private static final int STRIDE = 22;

    record Slot(String prop, Map<String, String> values) {
        static final Codec<Slot> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("prop").forGetter(Slot::prop),
                Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("values").forGetter(Slot::values)).apply(i, Slot::new));
    }

    record Part(Map<String, String> when, String near, int pick, int of, List<Float> quads) {
        static final Codec<Part> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("when", Map.of()).forGetter(Part::when),
                Codec.STRING.optionalFieldOf("near", "").forGetter(Part::near),
                Codec.INT.optionalFieldOf("pick", 0).forGetter(Part::pick),
                Codec.INT.optionalFieldOf("of", 1).forGetter(Part::of),
                Codec.FLOAT.listOf().fieldOf("quads").forGetter(Part::quads)).apply(i, Part::new));
    }

    record Unbaked(String particle, Map<String, Slot> slots, List<String> textures, List<Part> parts) implements CustomUnbakedBlockStateModel {
        static final MapCodec<Unbaked> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.STRING.fieldOf("particle").forGetter(Unbaked::particle),
                Codec.unboundedMap(Codec.STRING, Slot.CODEC).optionalFieldOf("slots", Map.of()).forGetter(Unbaked::slots),
                Codec.STRING.listOf().fieldOf("textures").forGetter(Unbaked::textures),
                Part.CODEC.listOf().fieldOf("parts").forGetter(Unbaked::parts)).apply(i, Unbaked::new));

        @Override
        public MapCodec<Unbaked> codec() {
            return CODEC;
        }

        @Override
        public BlockStateModel bake(ModelBaker baker) {
            Map<String, Tex> tex = new java.util.HashMap<>();
            for (String t : textures) if (!t.startsWith("$")) tex.put(t, Tex.of(baker, t));
            for (Slot s : slots.values()) for (String t : s.values.values()) tex.computeIfAbsent(t, x -> Tex.of(baker, x));
            List<Piece> out = new ArrayList<>();
            for (Part p : parts) {
                float[][] turned = new float[4][];
                turned[0] = new float[p.quads.size()];
                for (int i = 0; i < turned[0].length; i++) turned[0][i] = p.quads.get(i);
                for (int t = 1; t < 4; t++) turned[t] = turn(turned[t - 1]);
                out.add(new Piece(p, p.near.isEmpty() ? null : Near.parse(p.near), turned));
            }
            return new MeshModel(this, tex, out, sprite(baker, particle));
        }

        @Override
        public void resolveDependencies(Resolver resolver) {}

        /** 시계 방향 90° (북→동). */
        private static float[] turn(float[] q) {
            float[] r = q.clone();
            for (int i = 0; i < q.length; i += STRIDE) for (int k = 0; k < 4; k++) {
                int at = i + 2 + k * 3;
                r[at] = 16 - q[at + 2];
                r[at + 2] = q[at];
            }
            return r;
        }
    }

    private record Tex(Material.Baked sprite, boolean world) {
        static Tex of(ModelBaker baker, String path) {
            return new Tex(Baked.sprite(baker, path), path.startsWith("wall/"));
        }
    }

    private record Piece(Part part, Near near, float[][] turned) {}

    /** 상태 하나가 그릴 수 있는 조각들과 재질. */
    private record Look(Piece[] pieces, Tex[] tex) {}

    // ------------------------------------------------------------------ 이웃 조건식

    /** op: & | ! 또는 @ (자리). */
    record Near(char op, List<Near> of, int x, int y, int z, String[] tests) {
        static Near parse(String s) {
            int[] at = {0};
            Near n = parse(s, at);
            if (at[0] != s.length()) throw new IllegalArgumentException("이웃 조건식: " + s);
            return n;
        }

        private static Near parse(String s, int[] at) {
            char c = s.charAt(at[0]);
            if (c == '&' || c == '|' || c == '!') {
                at[0] += 2;
                List<Near> l = new ArrayList<>();
                while (true) {
                    l.add(parse(s, at));
                    if (s.charAt(at[0]++) == ')') return new Near(c, l, 0, 0, 0, null);
                }
            }
            int from = at[0];
            while (at[0] < s.length() && s.charAt(at[0]) != ';' && s.charAt(at[0]) != ')') at[0]++;
            String[] a = s.substring(from, at[0]).split(":"), p = a[0].split(",");
            return new Near('@', null, Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]), a.length > 1 ? a[1].split("\\+") : new String[0]);
        }

        boolean holds(BlockAndTintGetter level, BlockPos pos, BlockState me, int turns, BlockPos.MutableBlockPos q) {
            switch (op) {
                case '&' -> {
                    for (Near n : of) if (!n.holds(level, pos, me, turns, q)) return false;
                    return true;
                }
                case '|' -> {
                    for (Near n : of) if (n.holds(level, pos, me, turns, q)) return true;
                    return false;
                }
                case '!' -> {
                    return !of.getFirst().holds(level, pos, me, turns, q);
                }
                default -> {}
            }
            int dx = x, dz = z;
            for (int i = 0; i < turns; i++) {
                int t = dx;
                dx = -dz;
                dz = t;
            }
            BlockState n = level.getBlockState(q.setWithOffset(pos, dx, y, dz));
            if (tests.length > 0 && tests[0].equals("solid")) return n.isSolidRender();
            if (tests.length > 0 && tests[0].charAt(0) == '#') return n.is(dev.newyear.countdown.decor.Decor.block(tests[0].substring(1)));
            if (!n.is(me.getBlock())) return false;
            for (String t : tests) {
                char c = t.charAt(0);
                if (c == '~') {
                    String k = t.substring(1);
                    if (!DecorBlock.get(n, k).equals(DecorBlock.get(me, k))) return false;
                } else if (c == 'f' && t.length() == 2) {
                    if ((DecorBlock.turns(DecorBlock.facing(n)) - turns & 3) != t.charAt(1) - '0') return false;
                } else {
                    int e = t.indexOf('=');
                    String v = DecorBlock.get(n, t.substring(0, e));
                    boolean ok = false;
                    for (String w : t.substring(e + 1).split("/")) ok |= w.equals(v);
                    if (!ok) return false;
                }
            }
            return true;
        }
    }

    // ------------------------------------------------------------------ 그리기

    private final Unbaked def;
    private final Map<String, Tex> tex;
    private final List<Piece> pieces;
    private final Map<BlockState, Look> looks = new ConcurrentHashMap<>();

    private MeshModel(Unbaked def, Map<String, Tex> tex, List<Piece> pieces, Material.Baked particle) {
        super(particle, false);
        this.def = def;
        this.tex = tex;
        this.pieces = pieces;
    }

    private String texture(BlockState s, String name) {
        if (!name.startsWith("$")) return name;
        Slot slot = def.slots.get(name);
        return slot.values.get(DecorBlock.get(s, slot.prop));
    }

    private Look look(BlockState state) {
        return looks.computeIfAbsent(state, s -> {
            Tex[] t = new Tex[def.textures.size()];
            for (int i = 0; i < t.length; i++) t[i] = tex.get(texture(s, def.textures.get(i)));
            return new Look(pieces.stream().filter(p -> DecorBlock.matches(s, p.part.when)).toArray(Piece[]::new), t);
        });
    }

    @Override
    public Material.Baked particleMaterial(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        for (String s : def.textures) if (s.startsWith("$")) {
            Tex t = tex.get(texture(state, s));
            if (t != null) return t.sprite;
        }
        return particleMaterial();
    }

    @Override
    public void emitQuads(QuadEmitter e, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<Direction> cull) {
        int turns = DecorBlock.turns(DecorBlock.facing(state)), hash = -1;
        Look l = look(state);
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        for (Piece p : l.pieces) {
            if (p.part.of > 1) {
                if (hash < 0) hash = (int) ((pos.asLong() * 0x9E3779B97F4A7C15L >>> 40) & 0x7FFFFFFF);
                if (hash % p.part.of != p.part.pick) continue;
            }
            if (p.near != null && !p.near.holds(level, pos, state, turns, q)) continue;
            emit(e, p.turned[turns], l.tex, pos);
        }
    }

    private static void emit(QuadEmitter e, float[] v, Tex[] tex, BlockPos pos) {
        for (int i = 0; i < v.length; i += STRIDE) {
            Tex t = tex[(int) v[i]];
            if (t == null) continue;
            float ax = v[i + 5] - v[i + 2], ay = v[i + 6] - v[i + 3], az = v[i + 7] - v[i + 4], bx = v[i + 11] - v[i + 2], by = v[i + 12] - v[i + 3], bz = v[i + 13] - v[i + 4];
            float cx = v[i + 8] - v[i + 2], cy = v[i + 9] - v[i + 3], cz = v[i + 10] - v[i + 4];
            // 네 점짜리 면의 법선은 두 삼각형의 합
            float nx = ay * cz - az * cy + cy * bz - cz * by, ny = az * cx - ax * cz + cz * bx - cx * bz, nz = ax * cy - ay * cx + cx * by - cy * bx;
            float n = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            if (n < 1e-9f) continue;
            nx /= n;
            ny /= n;
            nz /= n;
            for (int k = 0; k < 4; k++) {
                e.pos(k, v[i + 2 + k * 3] / 16, v[i + 3 + k * 3] / 16, v[i + 4 + k * 3] / 16);
                e.normal(k, nx, ny, nz);
            }
            if (t.world) world(e, v, i, nx, ny, nz, pos);
            else for (int k = 0; k < 4; k++) e.uv(k, v[i + 14 + k * 2], v[i + 15 + k * 2]);
            e.color(-1, -1, -1, -1);
            e.cullFace(null);
            e.nominalFace(null);
            e.materialBake(t.sprite, MutableQuadView.BAKE_NORMALIZED);
            if (v[i + 1] > 0) e.emissive(true).ambientOcclusion(TriState.FALSE);
            e.emit();
        }
    }

    /** 4칸 무늬를 월드 좌표로: 면이 주로 보는 축으로 눌러 편다. 비스듬한 면도 옆 칸과 이어진다. */
    private static void world(QuadEmitter e, float[] v, int i, float nx, float ny, float nz, BlockPos pos) {
        float ax = Math.abs(nx), ay = Math.abs(ny), az = Math.abs(nz), u0 = 9e9f, v0 = 9e9f, u1 = -9e9f, v1 = -9e9f;
        float[] uv = new float[8];
        for (int k = 0; k < 4; k++) {
            float x = v[i + 2 + k * 3] / 16 + Mth.positiveModulo(pos.getX(), 4), y = v[i + 3 + k * 3] / 16 + Mth.positiveModulo(pos.getY(), 4), z = v[i + 4 + k * 3] / 16 + Mth.positiveModulo(pos.getZ(), 4);
            float a = ay >= ax && ay >= az ? x : ax > az ? nx > 0 ? -z : z : nz > 0 ? x : -x, b = ay >= ax && ay >= az ? z : -y;
            uv[k * 2] = a;
            uv[k * 2 + 1] = b;
            u0 = Math.min(u0, a);
            u1 = Math.max(u1, a);
            v0 = Math.min(v0, b);
            v1 = Math.max(v1, b);
        }
        // 한 장(4칸) 안으로 옮긴다. 무늬 경계에 걸친 작은 조각만 조금 밀린다
        float du = shift(u0, u1), dv = shift(v0, v1);
        for (int k = 0; k < 4; k++) e.uv(k, Math.clamp((uv[k * 2] + du) / 4, 0, 1), Math.clamp((uv[k * 2 + 1] + dv) / 4, 0, 1));
    }

    private static float shift(float a, float b) {
        float d = -4 * (float) Math.floor(a / 4 + 1e-4f);
        return b + d > 4 ? d - (b + d - 4) : d;
    }
}
