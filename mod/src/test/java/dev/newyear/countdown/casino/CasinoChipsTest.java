package dev.newyear.countdown.casino;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 칩 단위(1·5·25·100·500·2,500) 나누기·합치기와, 테이블 위 좌표 ↔ 베팅판 판정이 서로 맞는지. */
class CasinoChipsTest {
    @Test
    void breakdownIsGreedyAndExact() {
        assertArrayEquals(new int[]{4, 1, 1, 2, 2, 0}, CasinoChips.breakdown(1234));
        assertArrayEquals(new int[]{0, 0, 0, 1, 1, 3}, CasinoChips.breakdown(8100));
        assertArrayEquals(new int[6], CasinoChips.breakdown(0));
        assertArrayEquals(new int[6], CasinoChips.breakdown(-5));
        for (long v = 0; v < 12000; v += 7) {
            int[] c = CasinoChips.breakdown(v);
            assertEquals(v, CasinoChips.value(c));
            assertTrue(c[0] < 5 && c[1] < 5 && c[2] < 4 && c[3] < 5 && c[4] < 5, "큰 칩으로 바꿀 수 있는 만큼 바꾼다: " + v);
        }
    }

    @Test
    void splitAndNames() {
        assertEquals(0, CasinoChips.splitInto(0));
        assertEquals(5, CasinoChips.splitInto(1));
        assertEquals(5, CasinoChips.splitInto(2));
        assertEquals(4, CasinoChips.splitInto(3));
        assertEquals(5, CasinoChips.splitInto(4));
        assertEquals(5, CasinoChips.splitInto(CasinoChips.WATCH), "회중시계 = 네더라이트 칩 다섯");
        assertEquals(2500, CasinoChips.VALUES[CasinoChips.TIERS - 1]);
        for (int t = 0; t < CasinoChips.TIERS; t++) assertEquals(t, CasinoChips.tierOf(CasinoChips.IDS[t]));
        assertEquals(-1, CasinoChips.tierOf("emerald"));
        assertEquals("1,234,567", CasinoChips.format(1_234_567));
    }

    @Test
    void exchangeKeepsLeftovers() {
        // 원목 2 → 1개 · 철 1 → 1개 · 금 1 → 1개 · 다이아몬드 1 → 2개 · 네더라이트 1 → 2개
        assertEquals(CasinoChips.MATERIALS, CasinoChips.EXCHANGE_GIVES.length);
        assertEquals(CasinoChips.MATERIALS, CasinoChips.EXCHANGE_COST.length);
        assertEquals(0, CasinoChips.exchangeChips(0, 1));
        assertEquals(3, CasinoChips.exchangeChips(0, 7));
        assertEquals(32, CasinoChips.exchangeChips(0, 64));
        assertEquals(65, CasinoChips.exchangeChips(1, 65));
        assertEquals(1, CasinoChips.exchangeChips(2, 1));
        assertEquals(128, CasinoChips.exchangeChips(4, 64));
        assertEquals(0, CasinoChips.exchangeChips(3, -2));
        // 원목 9(→4) 철 3(→3) 금 4(→4) 다이아몬드 1(→2) 네더라이트 0 = 4 + 15 + 100 + 200
        assertEquals(319, CasinoChips.exchangeValue(new int[]{9, 3, 4, 1, 0}));
        assertEquals(0, CasinoChips.exchangeValue(new int[]{1, 0, 0, 0, 0}));
        // 받은 칩 개수를 되돌려 계산한 재료 개수가 실제로 쓴 개수와 같다 (ChipExchangeMenu.exchange)
        for (int t = 0; t < CasinoChips.MATERIALS; t++) {
            for (int c = 0; c <= 64; c++) {
                int n = CasinoChips.exchangeChips(t, c), used = n / CasinoChips.EXCHANGE_GIVES[t] * CasinoChips.EXCHANGE_COST[t];
                assertTrue(used <= c && c - used < CasinoChips.EXCHANGE_COST[t], t + " " + c);
            }
        }
    }

    @Test
    void everyTierHasItsColours() {
        for (int[] c : new int[][]{CasinoChips.BODY, CasinoChips.SPOT, CasinoChips.INLAY, CasinoChips.SHADE}) assertEquals(CasinoChips.TIERS, c.length);
        assertEquals(CasinoChips.TIERS, CasinoChips.IDS.length);
    }

    @Test
    void pouchIsSavedAndOldWorldsStartEmpty() {
        CasinoData d = new CasinoData();
        java.util.UUID id = new java.util.UUID(0, 7);
        CasinoData.Account a = d.account(id);
        a.pouch[0] = 3;
        a.pouch[CasinoChips.WATCH] = 100_000;
        assertEquals(250_000_003, a.pouchValue());
        var nbt = d.toNbt();
        assertArrayEquals(a.pouch, CasinoData.fromNbt(nbt).account(id).pouch);
        nbt.getListOrEmpty("Accounts").forEach(t -> ((net.minecraft.nbt.CompoundTag) t).remove("Pouch"));
        assertEquals(0, CasinoData.fromNbt(nbt).account(id).pouchValue());
    }

    @Test
    void pouchHandsOutAStackOrHalfOfIt() {
        assertEquals(64, ChipPouch.amount(5_000_000_000L, 64, false));
        assertEquals(32, ChipPouch.amount(5_000_000_000L, 64, true));
        assertEquals(3, ChipPouch.amount(5, 64, true));
        assertEquals(1, ChipPouch.amount(1, 64, true));
        assertEquals(0, ChipPouch.amount(0, 64, false));
    }

    @Test
    void tableCoordinatesMatchTheLayout() {
        // 펠트 위 칩 기준점 → 테이블 좌표 → 다시 판정하면 같은 자리. 휠·칩 받침과 겹치지 않는다
        for (RouletteRules.Spot s : RouletteRules.SPOTS) {
            double x = RouletteTable.layoutToX(s.u()), z = RouletteTable.layoutToZ(s.v());
            assertEquals(s.id(), RouletteTable.spotAtLocal(x, RouletteTable.TOP, z), s.kind() + " " + s.numbersLabel());
            assertFalse(RouletteTable.onWheel(x, z));
            assertFalse(RouletteTable.onTray(x, z));
            assertTrue(x > RouletteTable.FX0 && x < RouletteTable.FX1 && z > RouletteTable.FZ0 && z < RouletteTable.FZ1);
        }
        // 펠트 높이에서 벗어난 점(난간 위 등)은 베팅이 아니다
        RouletteRules.Spot s = RouletteRules.spot(0);
        assertEquals(-1, RouletteTable.spotAtLocal(RouletteTable.layoutToX(s.u()), RouletteTable.RAIL_TOP, RouletteTable.layoutToZ(s.v())));
        assertTrue(RouletteTable.onWheel(RouletteTable.WX, RouletteTable.WZ));
    }
}
