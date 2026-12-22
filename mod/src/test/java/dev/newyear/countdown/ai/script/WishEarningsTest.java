package dev.newyear.countdown.ai.script;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import dev.newyear.countdown.ai.AiConfig;
import dev.newyear.countdown.casino.CasinoChips;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** 소원으로 칩을 불릴 수 없어야 한다. */
class WishEarningsTest {
    private static final String[] MATERIAL = {null, "minecraft:iron_ingot", "minecraft:gold_ingot", "minecraft:diamond", "minecraft:netherite_ingot"};

    @Test
    void valuesFollowTheExchange() {
        assertEquals(1.0 * CasinoChips.EXCHANGE_GIVES[0] * CasinoChips.VALUES[0] / CasinoChips.EXCHANGE_COST[0], WishValue.LOG);
        for (int t = 1; t < MATERIAL.length; t++)
            assertEquals(1.0 * CasinoChips.EXCHANGE_GIVES[t] * CasinoChips.VALUES[t] / CasinoChips.EXCHANGE_COST[t], WishValue.material(MATERIAL[t]), 1e-9, MATERIAL[t]);
        for (int t = 0; t < CasinoChips.IDS.length; t++) assertEquals(CasinoChips.VALUES[t], WishValue.chip("newyearcountdown:chip_" + CasinoChips.IDS[t]));
        assertEquals(0, WishValue.chip("minecraft:diamond"));
    }

    @Test
    void everyFormIsWorthItsIngots() {
        assertEquals(9000, WishValue.material("minecraft:netherite_block"));
        assertEquals(1800, WishValue.material("minecraft:diamond_block"));
        assertEquals(225, WishValue.material("minecraft:ancient_debris"));
        assertEquals(225, WishValue.material("minecraft:raw_gold_block"));
        assertEquals(200, WishValue.material("newyearcountdown:diamond_shard") * 9, 1e-9);
        for (String id : new String[] {"iron_nugget", "golden_sword", "chainmail_boots", "iron_horse_armor", "deepslate_iron_ore", "nether_gold_ore", "iron_golem_spawn_egg"})
            assertTrue(WishValue.material("minecraft:" + id) > 0, id);
        for (String id : new String[] {"diamond_sword", "netherite_chestplate", "bread", "emerald", "oak_planks", "golden_carrot"})
            assertEquals(0, WishValue.material("minecraft:" + id), id);
    }

    @Test
    void moneyItemsAreSealed() throws Exception {
        for (String id : new String[] {"capsule", "red_envelope", "lucky_pouch", "fish", "keepnet", "lottery_snow", "lottery_sheep", "lottery_bell", "iron_seeds", "gold_seeds", "diamond_seeds", "netherite_seeds"}) {
            assertTrue(WishValue.sealed("newyearcountdown:" + id), id);
            // 아이템 이름이 바뀌면 여기서 걸린다
            assertTrue(Files.exists(Path.of("src/main/resources/assets/newyearcountdown/items/" + id + ".json")), id);
        }
        assertTrue(WishValue.crop("newyearcountdown:netherite_crop"));
        assertFalse(WishValue.sealed("newyearcountdown:sparkler"));
    }

    @Test
    void creditFirstThenTheHourlyAllowance() {
        assertTrue(WishEarnings.allowed(200, false, 0, 200));
        assertFalse(WishEarnings.allowed(201, false, 0, 200));
        assertTrue(WishEarnings.allowed(500, false, 300, 200));
        assertFalse(WishEarnings.allowed(1, true, 0, 200), "chips never use the allowance");
        assertTrue(WishEarnings.allowed(100, true, 100, 0));
        assertFalse(WishEarnings.allowed(101, true, 100, 200));
    }

    @Test
    void windowReopensAfterAnHour() {
        WishEarnings.Window w = new WishEarnings.Window();
        long t = 1_000_000_000_000L;
        assertEquals(200, w.left(t, 200));
        w.spend(t, 150);
        w.spend(t + 1000, 30);
        assertEquals(20, w.left(t + 2000, 200), 1e-9);
        assertEquals(0, w.left(t + 2000, 100));
        assertEquals(200, w.left(t + WishEarnings.HOUR, 200));
        w.spend(t + WishEarnings.HOUR, 10);
        assertEquals(190, w.left(t + WishEarnings.HOUR + 1, 200), 1e-9);
    }

    @Test
    void anHourOfGiftsCostsMoreThanItPays() {
        AiConfig c = new AiConfig();
        // 보통 소원 하나 0.105달러 = 210칩
        assertTrue(c.wishItemChipsPerHour <= 0.105 * c.wishChipsPerUsd, "one ordinary wish pays for more than the hourly gifts");
    }

    @Test
    void marksAndWindowsSurviveARestart() {
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putLongArray("at", new long[] {5, -7, 1L << 40});
        long[] back = WishBlocks.fromNbt(tag).toNbt().getLongArray("at").orElseThrow();
        java.util.Arrays.sort(back);
        assertArrayEquals(new long[] {-7, 5, 1L << 40}, back);
        var state = new dev.newyear.countdown.ai.AiState();
        state.chipGifts.put("p", new WishEarnings.Window());
        state.chipGifts.get("p").spend(1_000_000_000_000L, 120);
        var gson = new com.google.gson.Gson();
        var again = gson.fromJson(gson.toJson(state), dev.newyear.countdown.ai.AiState.class);
        assertEquals(80, again.chipGifts.get("p").left(1_000_000_000_001L, 200), 1e-9);
        var old = gson.fromJson("{}", dev.newyear.countdown.ai.AiState.class);
        old.fixNulls();
        assertTrue(old.chipGifts.isEmpty());
        assertFalse(old.wishBlocksMarked);
    }

    @Test
    void mixinsAreRegistered() throws Exception {
        var list = JsonParser.parseString(Files.readString(Path.of("src/main/resources/newyearcountdown.ai.mixins.json"))).getAsJsonObject().getAsJsonArray("mixins").toString();
        try (var files = Files.list(Path.of("src/main/java/dev/newyear/countdown/ai/mixin"))) {
            for (Path p : files.filter(f -> f.getFileName().toString().startsWith("Wish")).toList())
                assertTrue(list.contains('"' + p.getFileName().toString().replace(".java", "") + '"'), p.toString());
        }
    }
}
