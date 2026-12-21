package dev.newyear.countdown.farm;

import static org.junit.jupiter.api.Assertions.*;

import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.farm.OreFarmRules.Ore;
import org.junit.jupiter.api.Test;

class OreFarmRulesTest {
    @Test
    void growthTimesMatchTheTooltip() {
        assertEquals(4, Ore.IRON.growMinutes(), 0.1);
        assertEquals(6, Ore.GOLD.growMinutes(), 0.1);
        assertEquals(10, Ore.DIAMOND.growMinutes(), 0.1);
        assertEquals(30, Ore.NETHERITE.growMinutes(), 0.1);
        for (Ore o : Ore.values()) assertTrue(o.growChance <= 1.0, o.id);
        assertEquals(Ore.IRON.growChance / 2, OreFarmRules.chance(Ore.IRON, false), 1e-12);
        assertEquals(Ore.NETHERITE.growChance, OreFarmRules.chance(Ore.NETHERITE, true), 1e-12);
    }

    @Test
    void yieldsStayInRange() {
        for (Ore o : Ore.values()) {
            assertEquals(o.yieldMin, OreFarmRules.roll(o, -3));
            assertEquals(o.yieldMax, OreFarmRules.roll(o, 99));
        }
    }

    @Test
    void oneSeedPaysBackWellInsideAFourHourEvent() {
        // 씨앗 값(조각 단위): 철·금 주괴 하나 = 조각 9, 다이아몬드 하나 = 조각 9
        for (Ore o : new Ore[]{Ore.IRON, Ore.GOLD, Ore.DIAMOND}) {
            double perHarvest = (o.yieldMin + o.yieldMax) / 2.0;
            double paybackMin = 9 / perHarvest * o.growMinutes();
            assertTrue(paybackMin <= 61, o.id + " pays back in " + paybackMin + " min");
        }
        assertTrue(240 / Ore.NETHERITE.growMinutes() >= 4, "one netherite seed gives an ingot's worth of scrap in 4 h");
    }

    /** 젖은 밭 한 칸이 자라는 족족 거둘 때 한 시간에 버는 칩 (씨앗은 남는다). */
    private static double chipsPerHour(Ore o) {
        double harvests = 60 / o.growMinutes(), units = harvests * (o.yieldMin + o.yieldMax) / 2.0;
        return switch (o) {
            case IRON -> units / 9 * CasinoChips.exchangeValue(new int[]{0, 1, 0, 0, 0});
            case GOLD -> units / 9 * CasinoChips.exchangeValue(new int[]{0, 0, 1, 0, 0});
            case DIAMOND -> units / 9 * CasinoChips.exchangeValue(new int[]{0, 0, 0, 1, 0});
            // 파편 4 + 금 4 = 주괴 하나
            case NETHERITE -> units / 4 * (CasinoChips.exchangeValue(new int[]{0, 0, 0, 0, 1}) - CasinoChips.exchangeValue(new int[]{0, 0, 4, 0, 0}));
        };
    }

    @Test
    void incomePerPlotMatchesTheWishBudget() {
        assertEquals(33, chipsPerHour(Ore.IRON), 1.5);
        assertEquals(83, chipsPerHour(Ore.GOLD), 2);
        assertEquals(200, chipsPerHour(Ore.DIAMOND), 4);
        assertEquals(450, chipsPerHour(Ore.NETHERITE), 8);
    }

    @Test
    void yieldTextForTheTooltip() {
        assertEquals("3~5", OreFarmRules.yieldText(Ore.IRON));
        assertEquals("1", OreFarmRules.yieldText(Ore.NETHERITE));
    }
}
