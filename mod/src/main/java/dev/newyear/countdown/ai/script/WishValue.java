package dev.newyear.countdown.ai.script;

import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.farm.OreFarmRules;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 소원이 만들어 낼 수 있는 것의 칩 값. 칩 교환소가 받는 재료(원목·철·금·다이아몬드·네더라이트)와
 * 그 재료로 되돌릴 수 있는 모든 것(블록·원석·광석·조각·녹이면 조각이 되는 장비)이 들어 있다.
 */
public final class WishValue {
    private WishValue() {}

    /** 원목 하나 (2개 = 1칩). */
    public static final double LOG = 0.5;
    private static final double IRON = 5, GOLD = 25, DIAMOND = 200, NETHERITE = 1000;
    /** 광석 아이템은 놓고 행운 III 으로 캐면 많게는 네 배가 나온다. */
    private static final int FORTUNE = 4;
    private static final Map<String, Double> BASE = new HashMap<>();
    /** 땅속의 광석 → 그 자리에 있을 법한 돌. */
    private static final Map<String, String> ORES = Map.of(
            "minecraft:iron_ore", "minecraft:stone", "minecraft:deepslate_iron_ore", "minecraft:deepslate",
            "minecraft:gold_ore", "minecraft:stone", "minecraft:deepslate_gold_ore", "minecraft:deepslate",
            "minecraft:diamond_ore", "minecraft:stone", "minecraft:deepslate_diamond_ore", "minecraft:deepslate",
            "minecraft:nether_gold_ore", "minecraft:netherrack", "minecraft:ancient_debris", "minecraft:netherrack");
    /** 팔거나 열면 칩이 나오는 것: 소원이 절대 주지 않는다. */
    private static final Set<String> SEALED = Set.of("newyearcountdown:capsule", "newyearcountdown:red_envelope",
            "newyearcountdown:lucky_pouch", "newyearcountdown:fish", "newyearcountdown:keepnet");

    static {
        metal("iron", IRON);
        metal("gold", GOLD);
        BASE.put("minecraft:diamond", DIAMOND);
        BASE.put("minecraft:diamond_block", DIAMOND * 9);
        BASE.put("newyearcountdown:diamond_shard", DIAMOND / 9);
        BASE.put("minecraft:netherite_ingot", NETHERITE);
        BASE.put("minecraft:netherite_block", NETHERITE * 9);
        // 파편 4 + 금 주괴 4 = 네더라이트 주괴 1
        BASE.put("minecraft:netherite_scrap", (NETHERITE - 4 * GOLD) / 4);
        BASE.put("minecraft:ancient_debris", (NETHERITE - 4 * GOLD) / 4);
        BASE.put("minecraft:gilded_blackstone", 5 * GOLD / 9);
        for (String o : ORES.keySet()) {
            if (o.contains("diamond")) BASE.put(o, DIAMOND);
            else if (o.contains("gold")) BASE.put(o, GOLD);
            else if (o.contains("iron")) BASE.put(o, IRON);
        }
        // 잡으면 떨어뜨리는 것 (골렘 철 5개, 좀비 피글린 금 조각)
        BASE.put("minecraft:iron_golem_spawn_egg", 5 * IRON);
        BASE.put("minecraft:zombified_piglin_spawn_egg", GOLD);
    }

    private static void metal(String name, double ingot) {
        BASE.put("minecraft:" + name + "_ingot", ingot);
        BASE.put("minecraft:" + name + "_nugget", ingot / 9);
        BASE.put("minecraft:" + name + "_block", ingot * 9);
        BASE.put("minecraft:raw_" + name, ingot);
        BASE.put("minecraft:raw_" + name + "_block", ingot * 9);
        // 녹이면 조각 하나가 되는 장비
        for (String kind : new String[] {name.equals("gold") ? "golden" : name, name.equals("iron") ? "chainmail" : "golden"})
            for (String part : new String[] {"sword", "pickaxe", "axe", "shovel", "hoe", "spear", "helmet", "chestplate", "leggings", "boots", "horse_armor", "nautilus_armor"})
                BASE.put("minecraft:" + kind + "_" + part, ingot / 9);
    }

    /** 칩 하나의 값 (칩이 아니면 0). */
    public static long chip(String id) {
        if (!id.startsWith("newyearcountdown:chip_")) return 0;
        int t = CasinoChips.tierOf(id.substring("newyearcountdown:chip_".length()));
        return t < 0 ? 0 : CasinoChips.VALUES[t];
    }

    /** 칩이 든 것·칩으로 팔리는 것·칩 재료가 끝없이 열리는 씨앗. */
    public static boolean sealed(String id) {
        if (SEALED.contains(id) || id.startsWith("newyearcountdown:lottery_")) return true;
        for (OreFarmRules.Ore o : OreFarmRules.Ore.values()) if (id.equals("newyearcountdown:" + o.id + "_seeds")) return true;
        return false;
    }

    /** 스크립트가 놓을 수 없는 블록: 광물 작물은 놓자마자 거둘 수 있다. */
    public static boolean crop(String id) {
        for (OreFarmRules.Ore o : OreFarmRules.Ore.values()) if (id.equals("newyearcountdown:" + o.id + "_crop")) return true;
        return false;
    }

    /** 교환 재료로서의 값 (칩, 원목은 태그라 따로). */
    static double material(String id) {
        return BASE.getOrDefault(id, 0.0);
    }

    public static boolean ore(String id) {
        return ORES.containsKey(id);
    }

    /** 이 아이템 하나를 거둬들였을 때의 값. */
    public static double of(ItemStack s) {
        String id = BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
        long chip = chip(id);
        return chip > 0 ? chip : s.is(ItemTags.LOGS) ? LOG : material(id);
    }

    /** 이 아이템 하나를 줄 때의 값: 광석은 행운으로 캘 수 있으니 더 비싸게 친다. */
    public static double given(ItemStack s) {
        String id = BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
        return of(s) * (ore(id) && !id.equals("minecraft:ancient_debris") ? FORTUNE : 1);
    }

    public static boolean valued(BlockState s) {
        return s.is(BlockTags.LOGS) || material(BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString()) > 0;
    }

    public static boolean ore(BlockState s) {
        return ore(BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString());
    }

    /** 묻힌 광석 대신 보여 줄 돌의 id. */
    static String disguise(String ore) {
        return ORES.get(ore);
    }
}
