package dev.newyear.countdown.ai;

import dev.newyear.countdown.ai.agent.TurnRequest;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WishChipsTest {
    @Test
    void costRoundsUpToWholeChips() {
        int rate = AiConfig.get().wishChipsPerUsd;
        assertEquals(0, WishChips.chips(0, 1));
        assertEquals(1, WishChips.chips(0.1 / rate, 1));
        assertEquals(150, WishChips.chips(150.0 / rate, 1));
        assertEquals(151, WishChips.chips(150.2 / rate, 1));
        assertEquals(1.0, WishChips.usd(rate, 1), 1e-12);
    }

    @Test
    void wrapUpBeforeTheNextRequestWouldOverrunTheHold() {
        int rate = AiConfig.get().wishChipsPerUsd;
        long held = 600;
        // 400칩 썼고 마지막 요청이 100칩: 다음 요청(약 150칩)까지는 된다
        assertFalse(WishChips.nearlySpent(held, 400.0 / rate, 100.0 / rate, 1));
        // 480칩 썼고 마지막 요청이 100칩: 다음 요청이 넘칠 수 있으니 마무리
        assertTrue(WishChips.nearlySpent(held, 480.0 / rate, 100.0 / rate, 1));
        assertTrue(WishChips.nearlySpent(held, 600.0 / rate, 0, 1));
    }

    @Test
    void happyHourTakesThirtyPercentOffWithoutChangingTheRealBudget() {
        AiConfig cfg = AiConfig.get();
        double off = WishChips.rate(true);
        assertEquals(1, WishChips.rate(false));
        assertEquals(0.7, off, 1e-12);
        assertEquals(140, WishChips.chips(200.0 / cfg.wishChipsPerUsd, off));
        assertEquals(141, WishChips.chips(200.2 / cfg.wishChipsPerUsd, off));
        for (WishModels.Option m : WishModels.MODELS) for (WishModels.Option e : WishModels.EFFORTS) {
            WishModels.Choice c = new WishModels.Choice(m.id(), e.id());
            assertEquals(Math.round(WishChips.minimum(c, false) * 0.7), WishChips.minimum(c, true));
            // 적게 맡겨도 대답 하나에 쓸 수 있는 달러는 같다
            double most = WishChips.usd(WishChips.maxHold(c, false), WishChips.rate(c, false));
            assertEquals(most, WishChips.usd(WishChips.maxHold(c, true), WishChips.rate(c, true)), 1e-3);
            for (double spent : new double[]{0.3, 0.6, 0.84, 0.86, 1}) {
                assertEquals(WishChips.nearlySpent(WishChips.maxHold(c, false), most * spent, most * 0.1, WishChips.rate(c, false)),
                        WishChips.nearlySpent(WishChips.maxHold(c, true), most * spent, most * 0.1, WishChips.rate(c, true)), "마무리하는 때도 같다 " + spent);
            }
        }
    }

    @Test
    void adminMultiplierScalesEveryChipPriceButNotTheRealBudget() {
        AiConfig cfg = AiConfig.get();
        double was = cfg.wishPriceMultiplier;
        try {
            for (WishModels.Option m : WishModels.MODELS) for (boolean happy : new boolean[]{false, true}) {
                WishModels.Choice c = new WishModels.Choice(m.id(), "medium");
                cfg.wishPriceMultiplier = 1;
                double rate = WishChips.rate(c, happy), most = WishChips.usd(WishChips.maxHold(c, happy), rate);
                long min = WishChips.minimum(c, happy), hold = WishChips.maxHold(c, happy), typical = WishChips.typical(null, c, happy);
                for (double k : new double[]{0.1, 0.5, 1.5, 3, 10}) {
                    cfg.wishPriceMultiplier = k;
                    assertEquals(rate * k, WishChips.rate(c, happy), 1e-9);
                    assertEquals(min * k, WishChips.minimum(c, happy), 0.5 + 0.5 * k, m.id() + " x" + k);
                    assertEquals(hold * k, WishChips.maxHold(c, happy), 0.5 + 0.5 * k);
                    assertEquals(typical * k, WishChips.typical(null, c, happy), 1 + k);
                    // 한 대답에 쓸 수 있는 달러는 배수와 상관없다
                    assertEquals(most, WishChips.usd(WishChips.maxHold(c, happy), WishChips.rate(c, happy)), most * 0.01);
                }
            }
            assertEquals(0.7, WishChips.rate(true), 1e-12, "해피아워 할인 표시는 배수에 흔들리지 않는다");
        } finally {
            cfg.wishPriceMultiplier = was;
        }
        assertEquals("1", WishChips.multiplierText(1));
        assertEquals("1.5", WishChips.multiplierText(1.5));
        assertEquals("10", WishChips.multiplierText(10));
        assertEquals("0.25", WishChips.multiplierText(0.25));
    }

    @Test
    void brokenMultiplierInTheFileIsRepaired() {
        AiConfig cfg = new AiConfig();
        assertEquals(1, cfg.wishPriceMultiplier);
        for (double[] v : new double[][]{{0, 0.1}, {-3, 0.1}, {500, 10}, {Double.NaN, 1}, {2.5, 2.5}}) {
            cfg.wishPriceMultiplier = v[0];
            cfg.sanitize();
            assertEquals(v[1], cfg.wishPriceMultiplier);
        }
    }

    @Test
    void onlyPlayerTurnsPay() {
        UUID p = UUID.randomUUID();
        boolean was = AiConfig.get().wishChipsEnabled;
        try {
            AiConfig.get().wishChipsEnabled = true;
            assertTrue(WishChips.applies(TurnRequest.player("w-1", p, "hi")));
            assertTrue(WishChips.applies(new TurnRequest("w-1", p, TurnRequest.Kind.SCRIPT, "", "quest done")));
            assertFalse(WishChips.applies(new TurnRequest(null, null, TurnRequest.Kind.AUTONOMOUS, "", "tick")));
            assertFalse(WishChips.applies(new TurnRequest("w-1", null, TurnRequest.Kind.SCRIPT, "", "x")));
            AiConfig.get().wishChipsEnabled = false;
            assertFalse(WishChips.applies(TurnRequest.player("w-1", p, "hi")));
            assertNull(WishChips.refusal(TurnRequest.player("w-1", p, "hi"), null, new WishModels.Choice(WishModels.SOL, "low")));
        } finally {
            AiConfig.get().wishChipsEnabled = was;
        }
    }
}
