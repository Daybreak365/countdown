package dev.newyear.countdown.decor;

import static org.junit.jupiter.api.Assertions.*;

import dev.newyear.countdown.casino.CasinoRanking;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 순위 전광판의 움직임·배치와, 나중에 더한 조각상 네 가지의 칸. */
class LeaderboardTest {
    @BeforeAll
    static void load() throws Exception {
        GameBlocks.init();
    }

    private static List<CasinoRanking.Row> rows(Object... v) {
        List<CasinoRanking.Row> out = new ArrayList<>();
        for (int i = 0; i < v.length; i += 2) out.add(new CasinoRanking.Row(UUID.nameUUIDFromBytes(v[i].toString().getBytes()), (String) v[i], ((Number) v[i + 1]).longValue()));
        return out;
    }

    private static RankMotion.Row row(RankMotion m, String name) {
        return m.rows().stream().filter(r -> r.name.equals(name)).findFirst().orElseThrow();
    }

    // ------------------------------------------------------------------ 움직임

    @Test
    void firstDataAndQuietDataShowNoChange() {
        RankMotion m = new RankMotion();
        assertFalse(m.set(rows("a", 100, "b", 50), 10, false), "처음 받은 자료");
        assertEquals(RankMotion.NONE, row(m, "a").mark(10));
        assertEquals(100, row(m, "a").shown(10));
        assertFalse(m.set(rows("b", 500, "a", 100, "c", 1), 11, true), "다시 가까이 온 때");
        for (String n : List.of("a", "b", "c")) {
            assertEquals(RankMotion.NONE, row(m, n).mark(11));
            assertEquals(row(m, n).rank, row(m, n).pos(11), 1e-9);
            assertEquals(1, row(m, n).grown(11), 1e-9);
        }
        assertEquals(500, row(m, "b").shown(11));
        assertEquals(0, m.crown(11), 1e-9);
    }

    @Test
    void amountRollsAndTheWholeRowMoves() {
        RankMotion m = new RankMotion();
        m.set(rows("a", 100, "b", 50, "c", 10), 0, false);
        assertTrue(m.set(rows("c", 400, "a", 100, "n", 60, "b", 50), 5, false), "1위 교체");
        RankMotion.Row c = row(m, "c");
        assertEquals(10, c.shown(5));
        assertEquals(2, c.pos(5), 1e-9);
        assertTrue(c.shown(5.2) > 10 && c.shown(5.2) < 400);
        assertTrue(c.pos(5.35) > 0 && c.pos(5.35) < 2);
        assertEquals(400, c.shown(5 + RankMotion.ROLL));
        assertEquals(0, c.pos(5 + RankMotion.MOVE), 1e-9);
        assertEquals(RankMotion.UP, c.mark(6));
        assertEquals(RankMotion.DOWN, row(m, "a").mark(6));
        assertEquals(RankMotion.NEW, row(m, "n").mark(6));
        assertEquals(RankMotion.NONE, c.mark(5 + RankMotion.MARK + 0.01));
        assertTrue(c.lift(5.3) > row(m, "n").lift(5.3) && row(m, "n").lift(5.3) > row(m, "b").lift(5.3), "겹쳐 지나가는 줄의 앞뒤");
        assertEquals(0, c.lift(6), 1e-9);
        assertEquals(0, m.crown(5 + RankMotion.CROWN), 1e-9);
    }

    @Test
    void newDataInTheMiddleContinuesFromWhatIsShown() {
        RankMotion m = new RankMotion();
        m.set(rows("a", 100, "b", 50, "c", 10), 0, false);
        m.set(rows("c", 400, "a", 100, "b", 50), 1, false);
        double t = 1.3;
        double[] pos = {row(m, "a").pos(t), row(m, "b").pos(t), row(m, "c").pos(t)};
        long shown = row(m, "c").shown(t);
        double crown = m.crown(t);
        m.set(rows("a", 900, "c", 420, "b", 50), t, false);
        assertEquals(pos[0], row(m, "a").pos(t), 1e-9);
        assertEquals(pos[1], row(m, "b").pos(t), 1e-9);
        assertEquals(pos[2], row(m, "c").pos(t), 1e-9);
        assertEquals(shown, row(m, "c").shown(t), 1);
        assertEquals(crown, m.crown(t), 1e-9);
        for (RankMotion.Row r : m.rows()) {
            double last = r.pos(t);
            for (double s = t; s < t + 1; s += 0.01) {
                assertTrue(Math.abs(r.pos(s) - last) < 0.15, r.name + " 가 건너뛴다");
                last = r.pos(s);
            }
            assertEquals(r.rank, last, 1e-6);
        }
    }

    @Test
    void sameDataChangesNothing() {
        RankMotion m = new RankMotion();
        m.set(rows("a", 100, "b", 50), 0, false);
        assertFalse(m.set(rows("a", 100, "b", 50), 3, false));
        assertEquals(RankMotion.NONE, row(m, "a").mark(3));
        assertFalse(m.set(List.of(), 4, false));
        assertTrue(m.rows().isEmpty());
    }

    // ------------------------------------------------------------------ 배치

    @Test
    void nothingOverlapsAtAnySize() {
        long[] values = {0, 1, -1, 12450, -3420, 999_999_999L, -999_999_999L, Long.MAX_VALUE / 2, Long.MIN_VALUE / 2};
        for (int w = 3; w <= 20; w++) for (int h = 3; h <= 16; h++) for (int n = 3; n <= 20; n++) for (int o = 0; o < 4; o++) {
            RankLayout l = new RankLayout(w, h, n, (o & 1) != 0, (o & 2) != 0);
            String at = w + "×" + h + " " + n + "줄 " + o;
            assertTrue(l.card < l.pitch && l.y(n - 1) >= l.pad * 0.5 && l.y(0) + l.card <= h - l.pad - l.head + 1e-9, at);
            assertTrue(l.rankX + l.card * 0.5 <= l.markX - l.markW / 2 + 1e-9, at + " 순위와 표시");
            if ((o & 1) != 0) assertTrue(l.markX + l.markW / 2 <= l.faceX - l.card * 0.39 + 1e-9 && l.faceX + l.card * 0.42 <= l.nameX, at + " 얼굴");
            assertTrue(l.nameX < l.amountR && l.iconX + l.icon / 2 <= l.right, at + " 아이콘");
            for (long v : values) {
                String text = RankLayout.number(v, true) + "칩";
                double dots = text.length() * 6 + 6, fit = l.fit(dots, l.amountRoom());
                if (fit < RankLayout.TIGHT) {
                    text = RankLayout.brief(v, true) + "칩";
                    dots = text.length() * 6 + 12;
                    fit = l.fit(dots, l.amountRoom());
                }
                double width = dots * l.px * fit;
                assertTrue(width <= l.amountRoom() + 1e-9 && l.nameX + l.nameRoom(width) < l.amountR - width + 1e-9, at + " 금액 " + v);
                assertTrue(l.nameRoom(width) > 0, at + " 이름 자리");
            }
        }
    }

    @Test
    void numbersCarryTheirSignAndCommas() {
        assertEquals("+12,450", RankLayout.number(12450, true));
        assertEquals("0", RankLayout.number(0, true));
        assertEquals("-3,420", RankLayout.number(-3420, true));
        assertEquals("12,450", RankLayout.number(12450, false));
        assertEquals("+12.3억", RankLayout.brief(1_234_567_890L, true));
        assertEquals("-50.0만", RankLayout.brief(-500_000, true));
        assertEquals("+12,450", RankLayout.brief(12450, true));
    }

    @Test
    void modesAcceptUpperCaseAndDefaultsMatchTheRequest() throws Exception {
        DecorDef b = Decor.block(RankBoards.ID).def;
        CompoundTag d = DecorEntity.clean(b, TagParser.parseCompoundFully("{Mode:\"TOTAL_WAGERED\",Width:99}"));
        assertEquals("total_wagered", d.getStringOr("Mode", ""));
        assertEquals(20, d.getIntOr("Width", 0));
        d = DecorEntity.clean(b, new CompoundTag());
        assertEquals(List.of(9, 7, 10), List.of(d.getIntOr("Width", 0), d.getIntOr("Height", 0), d.getIntOr("Rows", 0)));
        assertEquals("net_profit", d.getStringOr("Mode", ""));
        assertFalse(d.getBooleanOr("AutoCycle", true));
        assertTrue(d.getBooleanOr("Animation", false) && d.getBooleanOr("ShowHeads", false) && d.getBooleanOr("Sound", false));
    }

    // ------------------------------------------------------------------ 조각상

    @Test
    void newStatuesFillWhatTheyOccupyInEveryDirection() throws Exception {
        DecorDef def = Decor.block("decorative_statue").def;
        for (String kind : List.of("lion_shield", "lady_lantern", "harpist", "golden_ram")) for (int tall : new int[]{1, 4, 9, 10, 14, 16, 20}) for (String ped : List.of("none", "low", "high")) {
            CompoundTag d = DecorEntity.clean(def, TagParser.parseCompoundFully("{Kind:\"" + kind + "\",Tall:" + tall + ",Pedestal:\"" + ped + "\"}"));
            int first = -1;
            for (String face : List.of("north", "east", "south", "west")) for (int turn = 0; turn < 4; turn++) for (String flip : List.of("false", "true")) {
                BlockState s = GameBlocks.state("decorative_statue", "facing", face, "turn", String.valueOf(turn), "flip", flip);
                List<BlockPos> c = DecorFill.cells(def, s, d);
                String at = kind + " " + tall + " " + ped + " " + face + turn + flip;
                Set<BlockPos> set = new HashSet<>(c);
                assertEquals(c.size(), set.size(), at);
                assertFalse(set.contains(BlockPos.ZERO), at);
                AABB range = DecorExtent.of(s, d).inflate(0.5);
                for (BlockPos p : c) {
                    assertTrue(range.contains(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5), at + " " + p + " 가 범위 밖 " + range);
                    assertTrue(Math.max(Math.abs(p.getX()), Math.abs(p.getZ())) <= 16, at);
                }
                // 모든 칸이 (한 칸까지 떨어져도) 본체와 이어져 있어야 본체를 없앨 때 남김없이 치워진다
                ArrayDeque<BlockPos> todo = new ArrayDeque<>(List.of(BlockPos.ZERO));
                Set<BlockPos> left = new HashSet<>(set);
                while (!todo.isEmpty()) {
                    BlockPos p = todo.poll();
                    for (BlockPos q : BlockPos.betweenClosed(p.offset(-2, -2, -2), p.offset(2, 2, 2))) if (left.remove(q)) todo.add(q.immutable());
                }
                assertTrue(left.isEmpty(), at + " 떨어진 칸 " + left);
                if (turn == 0) {        // 90° 로 돌리거나 뒤집어도 칸 수는 같다
                    if (first < 0) first = c.size();
                    assertEquals(first, c.size(), 2, at);
                }
            }
            if (tall >= 9) assertTrue(first > 3, kind + " 큰 조각상은 통과할 수 없다");
        }
    }

    @Test
    void lanternLightsItsOwnCellAndFollowsTheFlip() throws Exception {
        DecorDef def = Decor.block("decorative_statue").def;
        CompoundTag d = DecorEntity.clean(def, TagParser.parseCompoundFully("{Kind:\"lady_lantern\",Tall:14,Pedestal:\"high\"}"));
        BlockPos a = DecorFill.lampCell(GameBlocks.state("decorative_statue", "facing", "south"), d), b = DecorFill.lampCell(GameBlocks.state("decorative_statue", "facing", "south", "flip", "true"), d);
        assertNotNull(a);
        assertEquals(a.getX(), -b.getX(), "반전하면 반대쪽 팔");
        assertEquals(a.getY(), b.getY());
        assertTrue(a.getX() > 0 && a.getZ() > 0, "남쪽을 보면 마주 본 사람의 오른쪽(동쪽)과 앞: " + a);
        assertTrue(DecorFill.cells(def, GameBlocks.state("decorative_statue", "facing", "south"), d).contains(a));
        d.putInt("LanternLight", 0);
        assertNull(DecorFill.lampCell(GameBlocks.state("decorative_statue"), d));
        BlockState lamp = GameBlocks.state("decorative_statue", "piece", "lamp", "light", "12");
        assertTrue(lamp.getCollisionShape(new GameBlocks.World(java.util.Map.of()), BlockPos.ZERO).isEmpty(), "등불 칸은 지나갈 수 있다");
        assertEquals(12, lamp.getLightEmission());
        assertFalse(((DecorBlock) lamp.getBlock()).def.hasEntity(lamp));
    }

    @Test
    void firstTenStatuesKeepTheirKindsAndCells() throws Exception {
        DecorDef def = Decor.block("decorative_statue").def;
        List<String> kinds = def.data.stream().filter(f -> f.key().equals("Kind")).findFirst().orElseThrow().values();
        assertEquals(List.of("lion_sitting", "lion_standing", "horse_rearing", "eagle", "goddess", "victory", "angel", "deer", "reindeer", "dice", "lion_shield", "lady_lantern", "harpist", "golden_ram"), kinds);
        for (String k : kinds.subList(0, 10)) {
            CompoundTag d = DecorEntity.clean(def, TagParser.parseCompoundFully("{Kind:\"" + k + "\",Tall:4,Material:\"bronze\",Accent:\"same\",Pedestal:\"high\",Base:\"walnut\",Glow:30}"));
            assertTrue(DecorFill.cells(def, GameBlocks.state("decorative_statue"), d).isEmpty(), k);
            assertEquals("bronze", d.getStringOr("Material", ""));
            assertEquals("", d.getStringOr("Engraving", "?"));
        }
    }
}
