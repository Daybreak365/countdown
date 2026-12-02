package dev.newyear.countdown.casino;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 칩 단위(1·5·25·100·500) 나누기·합치기와, 테이블 위 좌표 ↔ 베팅판 판정이 서로 맞는지. */
class CasinoChipsTest {
    @Test
    void breakdownIsGreedyAndExact() {
        assertArrayEquals(new int[]{4, 1, 1, 2, 2}, CasinoChips.breakdown(1234));
        assertArrayEquals(new int[]{0, 0, 0, 0, 0}, CasinoChips.breakdown(0));
        assertArrayEquals(new int[]{0, 0, 0, 0, 0}, CasinoChips.breakdown(-5));
        for (long v = 0; v < 5000; v += 7) {
            int[] c = CasinoChips.breakdown(v);
            assertEquals(v, CasinoChips.value(c));
            assertTrue(c[0] < 5 && c[1] < 5 && c[2] < 4 && c[3] < 5, "큰 칩으로 바꿀 수 있는 만큼 바꾼다: " + v);
        }
    }

    @Test
    void splitAndNames() {
        assertEquals(0, CasinoChips.splitInto(0));
        assertEquals(5, CasinoChips.splitInto(1));
        assertEquals(5, CasinoChips.splitInto(2));
        assertEquals(4, CasinoChips.splitInto(3));
        assertEquals(5, CasinoChips.splitInto(4));
        for (int t = 0; t < CasinoChips.TIERS; t++) assertEquals(t, CasinoChips.tierOf(CasinoChips.IDS[t]));
        assertEquals(-1, CasinoChips.tierOf("emerald"));
        assertEquals("1,234,567", CasinoChips.format(1_234_567));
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
