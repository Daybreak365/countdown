package dev.newyear.countdown.decor;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class LightsTest {
    private static LightGroup group(String... kv) {
        LightGroup g = LightGroup.of("광장").with("enabled", "true");
        for (int i = 0; i < kv.length; i += 2) g = g.with(kv[i], kv[i + 1]);
        return g;
    }

    @Test
    void newGroupsDoNothingUntilTurnedOn() {
        for (double t : new double[]{400, 100, 5, 0, -5}) assertSame(LightShow.NONE, LightShow.at(LightGroup.of("a"), t, 0, 2));
    }

    @Test
    void everyBoundaryLooksRight() {
        LightGroup g = group();
        assertSame(LightShow.NONE, LightShow.at(g, 300.01, 0, 2), "300초 전까지는 원래 모습");
        assertEquals(0, LightShow.at(g, 300, 0, 2).mix(), 1e-4);
        assertEquals(1, LightShow.at(g, 297, 0, 2).mix(), 1e-4, "3초에 걸쳐 축제 색으로");
        assertEquals(1, LightShow.at(g, 100, 0, 2).level(), 1e-4, "60초 전까지는 고른 밝기");
        double low = 9, high = 0;
        for (double t = 59; t > 16; t -= 0.05) {
            float l = LightShow.at(g, t, 0, 2).level();
            low = Math.min(low, l);
            high = Math.max(high, l);
        }
        assertTrue(low < 0.75 && low > 0.5 && high > 0.98, "부드러운 맥동 " + low + "~" + high);
        for (int s = 10; s >= 1; s--) assertTrue(LightShow.at(g, s - 0.001, 0, 2).level() > LightShow.at(g, s - 0.6, 0, 2).level() + 0.2, s + "초에 한 번 강조");
        LightShow zero = LightShow.at(g, 0, 0, 2);
        assertEquals(LightShow.GOLD, zero.a());
        assertEquals(LightShow.WHITE, zero.b());
        assertTrue(zero.level() > 1.3);
        assertEquals(1, LightShow.at(g, -86, 0, 2).mix(), 1e-4);
        assertTrue(LightShow.at(g, -88.5, 0, 2).mix() < 0.6f, "끝 3초 동안 돌아온다");
        assertSame(LightShow.NONE, LightShow.at(g, -90, 0, 2));
        assertEquals(1, LightShow.at(group("restore", "false"), -200, 0, 2).mix(), "되돌리지 않으면 축제 색으로 남는다");
    }

    @Test
    void groupsLightUpInOrderAndTheSequenceWinsOverTheAccent() {
        // 시계탑 → 광장 → 남쪽 부두
        LightGroup clock = group("sequence", "true", "delay", "0", "step", "0"), plaza = group("sequence", "true", "delay", "40", "step", "0"), dock = group("sequence", "true", "delay", "80", "step", "0");
        assertTrue(LightShow.lights(clock, 0) > LightShow.lights(plaza, 0) && LightShow.lights(plaza, 0) > LightShow.lights(dock, 0));
        assertTrue(LightShow.at(clock, 14, 0, 2).level() > 0.9);
        assertEquals(0.1f, LightShow.at(plaza, 14, 0, 2).level(), 1e-4);
        assertEquals(0.1f, LightShow.at(dock, 8.999, 0, 2).level(), 1e-4, "10초 강조가 시작돼도 차례가 아니면 어둡다");
        assertTrue(LightShow.at(dock, 5.99, 0, 2).level() > 0.9);
        LightGroup late = group("sequence", "true", "delay", "140", "step", "50");
        for (int o = 0; o < 128; o++) assertTrue(LightShow.at(late, 0.05, o, 2).level() > 0.5, "목표 전에는 모두 켜져 있다 " + o);
    }

    @Test
    void reducedEffectsKeepTheColorsButNotTheBlinking() {
        LightGroup g = group();
        for (double t = 59; t > 0.1; t -= 0.1) {
            LightShow full = LightShow.at(g, t, 0, 2), off = LightShow.at(g, t, 0, 0);
            assertEquals(1, off.level(), 1e-4);
            assertEquals(full.a(), off.a());
            assertEquals(full.mix(), off.mix());
        }
        assertEquals(0, LightShow.at(g, -5, 0, 0).sparkle());
    }

    @Test
    void theSameMomentIsTheSameForEveryone() {
        // 도중에 들어온 사람도 시각만 같으면 같은 장면: 상태를 저장하지 않는다
        LightGroup g = LightGroup.fromNbt(group("preset", "winter", "sequence", "true").toNbt());
        assertEquals(LightShow.at(group("preset", "winter", "sequence", "true"), 9.3, 4, 2), LightShow.at(g, 9.3, 4, 2));
    }

    @Test
    void groupSettingsAreCheckedAndSurviveSaving() {
        LightGroup g = group("preset", "custom", "color_a", "#102030", "color_b", "ffffff", "normal", "#ffd694", "start", "99999", "strength", "-5", "restore", "false");
        assertEquals(3600, g.start());
        assertEquals(0, g.strength());
        assertNull(g.with("preset", "disco"));
        assertNull(g.with("color_a", "파랑"));
        assertNull(g.with("start", "곧"));
        assertNull(g.with("모름", "1"));
        assertEquals(g, LightGroup.fromNbt(g.toNbt()));
        assertEquals("", LightGroup.name(" * "));
        for (String p : LightGroup.PRESETS) assertEquals(p, g.with("preset", p).preset());
    }

    @Test
    void storageRoundTrips() {
        DecorLights d = new DecorLights();
        assertTrue(d.put(group("preset", "rainbow")));
        CompoundTag t = d.toNbt();
        CompoundTag at = new CompoundTag();
        at.putString("group", "광장");
        at.putLongArray("at", new long[]{new BlockPos(3, 70, -9).asLong(), new BlockPos(-300, -60, 12).asLong()});
        at.putIntArray("order", new int[]{0, 200});
        net.minecraft.nbt.ListTag l = new net.minecraft.nbt.ListTag();
        l.add(at);
        CompoundTag dims = new CompoundTag();
        dims.put("minecraft:overworld", l);
        t.put("lights", dims);
        DecorLights back = DecorLights.fromNbt(t);
        assertEquals("rainbow", back.groups().get("광장").preset());
        CompoundTag again = back.toNbt();
        Map<Long, DecorLights.Member> m = DecorLights.members(again.getCompoundOrEmpty("lights").getListOrEmpty("minecraft:overworld"));
        assertEquals(new DecorLights.Member("광장", 0), m.get(new BlockPos(3, 70, -9).asLong()));
        assertEquals(127, m.get(new BlockPos(-300, -60, 12).asLong()).order(), "순번은 범위 안으로");
        assertEquals(again, DecorLights.fromNbt(again.copy()).toNbt());
        for (int i = 0; i < 200; i++) d.put(LightGroup.of("g" + i));
        assertEquals(DecorLights.MAX_GROUPS, d.groups().size());
    }

    @Test
    void rehearsalOnlyChangesWhatTheLightsSee() {
        LightRehearsal r = new LightRehearsal();
        long now = 1_000_000, target = now + 500_000;
        assertEquals(500, r.left("광장", now, target), 1e-9);
        r.runs().put(LightRehearsal.ALL, new LightRehearsal.Run(now, 60));
        r.runs().put("시계탑", new LightRehearsal.Run(now, 10));
        assertEquals(57, r.left("광장", now + 3000, target), 1e-9);
        assertEquals(-2, r.left("시계탑", now + 12000, target), 1e-9, "그룹 리허설이 먼저");
        r.runs().clear();
        assertEquals(488, r.left("광장", now + 12000, target), 1e-9, "멈추면 곧바로 진짜 목표로");
    }

    @Test
    void lightsAreTheRightBlocks() throws Exception {
        GameBlocks.init();
        for (String id : List.of("marquee_light", "wall_sconce", "street_lamp", "bar_lamp", "neon_sign", "chandelier", "tower_clock", "countdown_board", "light_hook", "curtain_lights", "snowflake_light", "tree_topper", "searchlight", "icicles")) assertTrue(Decor.block(id).def.isLight(), id);
        for (String id : List.of("wall_panel", "sloped_roof", "balcony_railing", "card_shoe", "giant_bow")) assertFalse(Decor.block(id).def.isLight(), id);
    }
}
