package dev.newyear.countdown.decor;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 개방형 2층 홀의 조립 예시를 진짜 블록의 충돌 모양으로 걸어 본다. 네 방향으로 돌리고 뒤집은 것까지. */
class GalaTest {
    private static final Map<BlockPos, BlockState> HALL = new HashMap<>();
    private static final double HALF = 0.3, TALL = 1.8, STEP = 0.6, JUMP = 1.25;

    @BeforeAll
    static void load() throws Exception {
        GameBlocks.init();
        try (var r = new InputStreamReader(GalaTest.class.getResourceAsStream("/gala.json"), StandardCharsets.UTF_8)) {
            for (JsonElement e : JsonParser.parseReader(r).getAsJsonArray()) {
                JsonArray a = e.getAsJsonArray();
                var id = Identifier.parse(a.get(3).getAsString());
                assertTrue(BuiltInRegistries.BLOCK.containsKey(id), id.toString());
                BlockState s = BuiltInRegistries.BLOCK.getValue(id).defaultBlockState();
                for (var p : a.get(4).getAsJsonObject().entrySet()) {
                    BlockState n = DecorBlock.with(s, p.getKey(), p.getValue().getAsString());
                    assertEquals(p.getValue().getAsString(), DecorBlock.get(n, p.getKey()), id + " " + p);
                    s = n;
                }
                HALL.put(new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()), s);
            }
        }
        // 1층 바닥
        for (int x = -2; x < 42; x++) for (int z = -2; z < 69; z++) HALL.put(new BlockPos(x, -1, z), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
    }

    /** 홀을 뒤집고 돌린 세상과, 그 안에서 걷는 사람. */
    private static final class Walker {
        final GameBlocks.World world;
        final Mirror mirror;
        final Rotation rotation;
        double x, y, z;

        Walker(Mirror mirror, Rotation rotation) {
            this.mirror = mirror;
            this.rotation = rotation;
            Map<BlockPos, BlockState> m = new HashMap<>();
            HALL.forEach((p, s) -> {
                double[] q = turn(p.getX() + 0.5, p.getZ() + 0.5);
                m.put(BlockPos.containing(q[0], p.getY(), q[1]), s.mirror(mirror).rotate(rotation));
            });
            world = new GameBlocks.World(m);
        }

        /** 원래 홀의 자리 → 돌린 홀의 자리 (뒤집기 먼저: LEFT_RIGHT 는 z, FRONT_BACK 은 x 를 뒤집는다). */
        double[] turn(double x, double z) {
            if (mirror == Mirror.LEFT_RIGHT) z = -z;
            if (mirror == Mirror.FRONT_BACK) x = -x;
            return switch (rotation) {
                case CLOCKWISE_90 -> new double[]{-z, x};
                case CLOCKWISE_180 -> new double[]{-x, -z};
                case COUNTERCLOCKWISE_90 -> new double[]{z, -x};
                default -> new double[]{x, z};
            };
        }

        boolean free(double x, double y, double z, double tall) {
            double[] q = turn(x, z);
            AABB b = new AABB(q[0] - HALF, y, q[1] - HALF, q[0] + HALF, y + tall, q[1] + HALF).deflate(1e-6);
            for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(b.minX, b.minY - 1, b.minZ), BlockPos.containing(b.maxX, b.maxY + 1, b.maxZ))) {
                VoxelShape v = world.getBlockState(p).getCollisionShape(world, p);
                for (AABB s : v.toAabbs()) if (s.move(p).intersects(b)) return false;
            }
            return true;
        }

        /** 발밑 (최대 down 만큼 내려가며). 없으면 NaN. */
        double floor(double x, double y, double z, double down) {
            for (double d = 0; d <= down + 1e-9; d += 1 / 32.0) if (!free(x, y - d - 1 / 32.0, z, TALL)) return y - d;
            return Double.NaN;
        }

        /** 조금씩 걸어간다. 뛰지 않고 0.6 까지만 오른다. 갈 수 없으면 false. */
        boolean walk(double tx, double tz, boolean high) {
            int n = (int) Math.ceil(Math.hypot(tx - x, tz - z) / 0.1);
            double sx = (tx - x) / n, sz = (tz - z) / n;
            for (int i = 0; i < n; i++) {
                double up = 0;
                while (up <= STEP && !free(x + sx, y + up, z + sz, TALL)) up += 1 / 32.0;
                if (up > STEP) return false;
                x += sx;
                z += sz;
                double f = floor(x, y + up, z, up + STEP);
                if (Double.isNaN(f)) return false;
                y = f;
                if (high) assertTrue(free(x, y, z, 3), () -> String.format("머리 위 3칸이 비지 않음: %.1f %.1f %.1f %s %s", x, y, z, mirror, rotation));
            }
            return true;
        }

        void at(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
            assertTrue(free(x, y, z, TALL), "출발할 자리가 막힘 " + x + " " + y + " " + z);
        }
    }

    private static List<Walker> all() {
        return List.of(new Walker(Mirror.NONE, Rotation.NONE), new Walker(Mirror.NONE, Rotation.CLOCKWISE_90), new Walker(Mirror.NONE, Rotation.CLOCKWISE_180), new Walker(Mirror.NONE, Rotation.COUNTERCLOCKWISE_90),
                new Walker(Mirror.LEFT_RIGHT, Rotation.NONE), new Walker(Mirror.LEFT_RIGHT, Rotation.CLOCKWISE_90), new Walker(Mirror.FRONT_BACK, Rotation.NONE), new Walker(Mirror.FRONT_BACK, Rotation.CLOCKWISE_90));
    }

    @Test
    void bothStairsCanBeWalkedUpAndDownWithoutJumping() {
        for (Walker w : all()) for (double lane : new double[]{4.4, 6.5, 8.6, 58.4, 60.5, 62.6}) {
            String at = w.mirror + " " + w.rotation + " z=" + lane;
            w.at(6.5, 0, lane);
            assertTrue(w.walk(21.5, lane, true), "오르다 막힘 " + at + " x=" + w.x + " y=" + w.y);
            assertEquals(8, w.y, 1e-6, at);
            assertTrue(w.walk(6.5, lane, true), "내려오다 막힘 " + at + " x=" + w.x + " y=" + w.y);
            assertEquals(0, w.y, 1e-6, at);
        }
    }

    @Test
    void galleryIsOneContinuousWalkFromEndToEnd() {
        for (Walker w : all()) {
            w.at(34.5, 8, 1.5);
            for (double[] to : new double[][]{{2.5, 1.5}, {2.5, 65.5}, {34.5, 65.5}, {34.5, 60.5}, {20.5, 60.5}}) assertTrue(w.walk(to[0], to[1], true), w.mirror + " " + w.rotation + " 막힘 " + w.x + " " + w.z);
            assertEquals(8, w.y, 1e-6);
        }
    }

    @Test
    void railingsHoldEvenAJumpingPlayer() {
        for (Walker w : all()) {
            // 2층 가장자리: 가운데 빈 홀, 두 팔의 끝, 계단 구멍 쪽으로
            double[][] edges = {{4.4, 12, 1, 0}, {4.4, 33.5, 1, 0}, {4.4, 54.5, 1, 0}, {25.5, 8.4, 0, 1}, {33.5, 8.4, 0, 1}, {25.5, 58.6, 0, -1}, {34.4, 5.5, 1, 0}, {34.4, 60.5, 1, 0}, {12.5, 2.5, 0, 1}, {12.5, 64.5, 0, -1}, {6.4, 5.5, 1, 0}, {6.4, 61.5, 1, 0}, {5.4, 9.4, 1, 1}};
            for (double[] e : edges) for (double jump = 0; jump <= JUMP; jump += 0.125) {
                boolean out = true;
                for (double d = 0; d <= 1.6 && out; d += 0.1) out = w.free(e[0] + e[2] * d, 8 + jump, e[1] + e[3] * d, TALL);
                assertFalse(out, "난간을 넘음 " + e[0] + " " + e[1] + " 높이 " + jump + " " + w.mirror + " " + w.rotation);
            }
            // 계단 옆: 오르는 동안 어디서든 옆으로 떨어지지 않는다
            for (double lane : new double[]{6.5, 60.5}) {
                w.at(6.5, 0, lane);
                assertTrue(w.walk(8.6, lane, false));
                while (w.x < 18.4) {
                    for (int side : new int[]{-1, 1}) for (double jump = 0; jump <= JUMP; jump += 0.25) {
                        boolean out = true;
                        for (double d = 0; d <= 4.2 && out; d += 0.1) out = w.free(w.x, w.y + jump, lane + side * d, TALL);
                        assertFalse(out, "계단 옆으로 넘음 x=" + w.x + " y=" + w.y + " " + side + " " + w.mirror + " " + w.rotation);
                    }
                    assertTrue(w.walk(w.x + 0.2, lane, false));
                }
            }
        }
    }

    @Test
    void turningAndMirroringEveryStateComesBack() {
        for (DecorBlock b : Decor.blocks().values()) for (BlockState s : b.getStateDefinition().getPossibleStates()) {
            BlockState r = s;
            for (int i = 0; i < 4; i++) r = r.rotate(Rotation.CLOCKWISE_90);
            assertSame(s, r, "네 번 돌리면 제자리 " + s);
            assertSame(s, s.mirror(Mirror.LEFT_RIGHT).mirror(Mirror.LEFT_RIGHT), "두 번 뒤집으면 제자리 " + s);
            assertSame(s.rotate(Rotation.CLOCKWISE_180).mirror(Mirror.LEFT_RIGHT), s.mirror(Mirror.FRONT_BACK), "앞뒤 뒤집기 = 반 바퀴 + 좌우 뒤집기 " + s);
        }
    }

    // ------------------------------------------------------------------ 크기와 채움 칸, 문서

    private static CompoundTag nbt(String s) throws Exception {
        return TagParser.parseCompoundFully(s);
    }

    @Test
    void fillCellsFollowTheSizeAndTheFacing() throws Exception {
        DecorDef w = Decor.block("arched_window").def, f = Decor.block("fountain").def, st = Decor.block("decorative_statue").def;
        CompoundTag five = DecorEntity.clean(w, nbt("{Width:5,Height:7,Count:2}"));
        for (String face : List.of("north", "east", "south", "west")) {
            List<BlockPos> c = DecorFill.cells(w, GameBlocks.state("arched_window", "facing", face), five);
            assertEquals(5 * 2 * 7 - 1, c.size());
            assertEquals(c.size(), new HashSet<>(c).size());
            assertFalse(c.contains(BlockPos.ZERO));
            AABB range = DecorExtent.of(GameBlocks.state("arched_window", "facing", face), five);
            for (BlockPos p : c) assertTrue(range.contains(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5), face + " " + p + " 가 그려지는 범위 밖 " + range);
        }
        assertTrue(DecorFill.cells(w, GameBlocks.state("arched_window", "piece", "fill"), five).isEmpty());
        assertTrue(DecorFill.cells(f, GameBlocks.state("fountain"), DecorEntity.clean(f, nbt("{Size:7}"))).size() > 30);
        assertTrue(DecorFill.cells(st, GameBlocks.state("decorative_statue"), DecorEntity.clean(st, nbt("{Tall:4}"))).isEmpty());
        assertFalse(DecorFill.cells(st, GameBlocks.state("decorative_statue"), DecorEntity.clean(st, nbt("{Tall:12}"))).isEmpty());
    }

    @Test
    void oldSettingsKeepTheirValuesAndNewOnesStayOff() throws Exception {
        CompoundTag old = DecorEntity.clean(Decor.block("chandelier").def, nbt("{Size:7,Design:\"tiered\",Length:40,Raise:3,Color:\"#ffd694\",Bright:80,Mode:\"steady\"}"));
        assertEquals("tiered", old.getStringOr("Design", ""));
        assertEquals(7, old.getIntOr("Size", 0));
        assertEquals(40, old.getIntOr("Length", 0));
        assertEquals("", old.getStringOr("Group", "?"), "예전 조명은 어느 그룹에도 들지 않는다");
        for (DecorBlock b : Decor.blocks().values()) {
            CompoundTag d = DecorEntity.clean(b.def, new CompoundTag());
            assertEquals(d, DecorEntity.clean(b.def, d.copy()), b.def.id + " NBT 왕복");
            if (d.contains("Group")) assertEquals("", d.getStringOr("Group", "?"), b.def.id);
        }
    }

    @Test
    void documentMatchesTheGame() throws Exception {
        JsonObject doc = JsonParser.parseString(Files.readString(Path.of("../decoration_blocks.json"))).getAsJsonObject();
        Set<String> seen = new HashSet<>();
        int extents = 0;
        for (JsonElement e : doc.getAsJsonArray("blocks")) {
            JsonObject o = e.getAsJsonObject();
            String id = o.get("id").getAsString().split(":")[1];
            DecorBlock b = Decor.block(id);
            assertNotNull(b, id);
            seen.add(id);
            for (var p : o.getAsJsonObject("properties").entrySet()) for (JsonElement v : p.getValue().getAsJsonArray()) assertEquals(v.getAsString(), DecorBlock.get(DecorBlock.with(b.defaultBlockState(), p.getKey(), v.getAsString()), p.getKey()), id + " " + p.getKey());
            for (var p : o.getAsJsonObject("defaults").entrySet()) assertEquals(p.getValue().getAsString(), DecorBlock.get(b.defaultBlockState(), p.getKey()), id);
            if (!o.has("extent_samples")) continue;
            for (JsonElement x : o.getAsJsonArray("extent_samples")) {
                JsonObject q = x.getAsJsonObject();
                BlockState s = b.defaultBlockState();
                for (var p : q.getAsJsonObject("state").entrySet()) s = DecorBlock.with(s, p.getKey(), p.getValue().getAsString());
                AABB a = DecorExtent.of(s, DecorEntity.clean(b.def, nbt(q.get("nbt").getAsString())));
                double[] got = {a.minX, a.minY, a.minZ, a.maxX, a.maxY, a.maxZ};
                for (int i = 0; i < 6; i++) assertEquals(q.getAsJsonArray("box").get(i).getAsDouble(), got[i], 0.011, id + " " + q + " → " + a);
                extents++;
            }
        }
        assertEquals(Decor.blocks().keySet(), seen);
        assertTrue(extents > 40, "크기 예 " + extents);
    }
}
