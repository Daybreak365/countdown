package dev.newyear.countdown.protect;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class ZoneTest {
    private static Zone zone() {
        return Zone.of("스폰", "minecraft:overworld", new BlockPos(70, 95, -48), new BlockPos(26, 60, 22));
    }

    @Test
    void cornersInAnyOrderAndBothIncluded() {
        Zone z = zone();
        assertEquals(new BlockPos(26, 60, -48), z.min());
        assertEquals(new BlockPos(70, 95, 22), z.max());
        assertTrue(z.contains(26, 60, -48) && z.contains(70, 95, 22));
        assertFalse(z.contains(25, 60, 0) || z.contains(71, 60, 0) || z.contains(30, 96, 0) || z.contains(30, 70, 23));
    }

    @Test
    void savedAndReadBack() {
        Zone z = zone().with(ZoneFlag.LIGHTS, true).with(ZoneFlag.DOORS, false);
        assertEquals(z, Zone.fromNbt(z.toNbt()));
        assertTrue(Zone.fromNbt(z.toNbt()).allows(ZoneFlag.LIGHTS));
        assertFalse(zone().allows(ZoneFlag.LIGHTS), "with 는 원본을 바꾸지 않는다");
        // 저장에 없는 갈래는 기본값
        for (ZoneFlag f : ZoneFlag.values()) assertEquals(f.def, Zone.fromNbt(zone().toNbt()).allows(f));
        assertNull(Zone.fromNbt(new net.minecraft.nbt.CompoundTag()));
    }

    @Test
    void spawnDefaultsLockTheBlocks() {
        for (ZoneFlag f : new ZoneFlag[]{ZoneFlag.BREAK, ZoneFlag.PLACE, ZoneFlag.CHANGE, ZoneFlag.MOBS, ZoneFlag.LIGHTS, ZoneFlag.ENTITIES}) assertFalse(f.def, f.key());
        for (ZoneFlag f : new ZoneFlag[]{ZoneFlag.DOORS, ZoneFlag.SEATS, ZoneFlag.GAMES}) assertTrue(f.def, f.key());
    }

    @Test
    void namesKeepKoreanAndDropTheRest() {
        assertEquals("스폰_광장", Zone.name(" 스폰 광장 "));
        assertEquals("a-b_1", Zone.name("a-b_1\"§/"));
        assertEquals(Zone.NAME_MAX, Zone.name("가".repeat(99)).length());
        assertEquals("", Zone.name("  !! "));
    }

    @Test
    void everyFlagIsNamedInBothLanguages() throws Exception {
        for (String l : new String[]{"ko_kr", "en_us"}) {
            var d = JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/newyearcountdown/lang/" + l + ".json"))).getAsJsonObject();
            for (ZoneFlag f : ZoneFlag.values()) assertTrue(d.has("zone.newyearcountdown.flag." + f.key()) && d.has("zone.newyearcountdown.flag." + f.key() + ".tip"), l + " " + f);
        }
    }
}
