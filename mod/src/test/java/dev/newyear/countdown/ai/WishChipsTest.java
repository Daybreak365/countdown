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
        assertEquals(Math.round(cfg.wishChipHold * 0.7), WishChips.maxHold(off));
        assertEquals(Math.round(cfg.wishChipMinimum * 0.7), WishChips.minimum(off));
        // 적게 맡겨도 대답 하나에 쓸 수 있는 달러는 같다
        assertEquals(WishChips.usd(cfg.wishChipHold, 1), WishChips.usd(WishChips.maxHold(off), off), 1e-9);
        double most = WishChips.usd(cfg.wishChipHold, 1);
        for (double spent : new double[]{0.3, 0.6, 0.84, 0.86, 1}) {
            assertEquals(WishChips.nearlySpent(cfg.wishChipHold, most * spent, most * 0.1, 1),
                    WishChips.nearlySpent(WishChips.maxHold(off), most * spent, most * 0.1, off), "마무리하는 때도 같다 " + spent);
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
            assertNull(WishChips.refusal(TurnRequest.player("w-1", p, "hi"), null));
        } finally {
            AiConfig.get().wishChipsEnabled = was;
        }
    }
}
