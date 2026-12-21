package dev.newyear.countdown.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BaccaratRulesTest {
    /** 끗수(1 ~ 13)로 카드 번호를 만든다. */
    static List<Integer> cards(int... ranks) {
        List<Integer> l = new ArrayList<>();
        for (int r : ranks) for (int c = 0; c < BlackjackRules.DECK; c++) if (BlackjackRules.rank(c) == r - 1) {
            l.add(c);
            break;
        }
        return l;
    }

    @Test
    void totals() {
        assertEquals(5, BaccaratRules.total(cards(7, 8)));
        assertEquals(0, BaccaratRules.total(cards(10, 13)));
        assertEquals(1, BaccaratRules.total(cards(1, 11)));
        assertEquals(6, BaccaratRules.total(cards(9, 8, 9)));
        assertTrue(BaccaratRules.natural(cards(9, 13)));
        assertFalse(BaccaratRules.natural(cards(3, 3, 3)));
    }

    /** 뱅커의 셋째 장 표를 그대로 (열 = 플레이어 셋째 장의 끗수 0 ~ 9). */
    @Test
    void bankerTable() {
        String[] draws = {"1111111111", "1111111111", "1111111111", "1111111101", "0011111100", "0000111100", "0000001100", "0000000000"};
        for (int t = 0; t <= 7; t++) for (int third = 0; third <= 9; third++) {
            List<Integer> banker = cards(t == 0 ? 10 : t, 13), player = cards(10, 13, third == 0 ? 12 : third);
            assertEquals(draws[t].charAt(third) == '1', BaccaratRules.bankerDraws(banker, player), "뱅커 " + t + " 플레이어 셋째 " + third);
        }
        // 플레이어가 멈추면 뱅커는 5 까지 받는다
        assertTrue(BaccaratRules.bankerDraws(cards(5, 13), cards(6, 13)));
        assertFalse(BaccaratRules.bankerDraws(cards(6, 13), cards(7, 13)));
    }

    @Test
    void order() {
        assertEquals(-1, BaccaratRules.next(cards(8, 13), cards(2, 13)), "내추럴이면 끝");
        assertEquals(BaccaratRules.PLAYER, BaccaratRules.next(cards(5, 13), cards(7, 13)));
        assertEquals(-1, BaccaratRules.next(cards(5, 13, 4), cards(7, 13)));
        assertEquals(BaccaratRules.BANKER, BaccaratRules.next(cards(5, 13, 4), cards(4, 13)));
        assertEquals(BaccaratRules.BANKER, BaccaratRules.next(cards(6, 13), cards(5, 13)));
        assertEquals(-1, BaccaratRules.next(cards(6, 13), cards(5, 13, 1)), "뱅커가 받은 뒤에는 끝");
        assertEquals(-1, BaccaratRules.next(cards(2, 3, 3), cards(5, 13, 1)));
    }

    @Test
    void payouts() {
        List<Integer> five = cards(5, 13), six = cards(6, 13), seven = cards(7, 13), pair = cards(3, 3);
        assertEquals(200, BaccaratRules.returned(BaccaratRules.PLAYER, 100, seven, five));
        assertEquals(0, BaccaratRules.returned(BaccaratRules.BANKER, 100, seven, five));
        assertEquals(200, BaccaratRules.returned(BaccaratRules.BANKER, 100, five, seven));
        assertEquals(150, BaccaratRules.returned(BaccaratRules.BANKER, 100, five, six), "뱅커 6 은 절반");
        assertEquals(1, BaccaratRules.returned(BaccaratRules.BANKER, 1, five, six), "한 개의 절반은 없다");
        assertEquals(100, BaccaratRules.returned(BaccaratRules.PLAYER, 100, five, five), "타이면 그대로");
        assertEquals(100, BaccaratRules.returned(BaccaratRules.BANKER, 100, five, five));
        assertEquals(900, BaccaratRules.returned(BaccaratRules.TIE, 100, five, five));
        assertEquals(0, BaccaratRules.returned(BaccaratRules.TIE, 100, five, six));
        assertEquals(1200, BaccaratRules.returned(BaccaratRules.PLAYER_PAIR, 100, pair, five));
        assertEquals(0, BaccaratRules.returned(BaccaratRules.BANKER_PAIR, 100, pair, five));
        assertFalse(BaccaratRules.pair(cards(12, 13)), "Q 와 K 는 페어가 아니다");
    }

    /** 40만 판을 돌려 기대 반환을 알려진 값과 견준다 (표준 규칙: 플레이어 98.8%, 노 커미션 뱅커 98.5%, 타이 85.6%, 페어 89.6%). */
    @Test
    void returnRates() {
        Random rng = new Random(20270101);
        long[] back = new long[BaccaratRules.ZONES];
        int rounds = 400_000;
        List<Integer> shoe = new ArrayList<>();
        for (int i = 0; i < rounds; i++) {
            if (shoe.size() < BaccaratRules.CUT) shoe = BlackjackRules.shuffled(BaccaratRules.DECKS, List.of(), rng);
            List<Integer> p = new ArrayList<>(), b = new ArrayList<>();
            for (int k = 0; k < 4; k++) (k % 2 == 0 ? p : b).add(shoe.remove(shoe.size() - 1));
            for (int n; (n = BaccaratRules.next(p, b)) >= 0; ) (n == BaccaratRules.PLAYER ? p : b).add(shoe.remove(shoe.size() - 1));
            assertTrue(p.size() <= 3 && b.size() <= 3);
            for (int z = 0; z < back.length; z++) back[z] += BaccaratRules.returned(z, 2, p, b);
        }
        double[] want = {0.9876, 0.9854, 0.8564, 0.8964, 0.8964}, off = {0.006, 0.006, 0.02, 0.022, 0.022};
        for (int z = 0; z < back.length; z++) assertEquals(want[z], back[z] / (2.0 * rounds), off[z], BaccaratRules.ZONE_IDS[z]);
    }

    @Test
    void roadFollowsTheBigRoad() {
        int p = BaccaratRules.PLAYER, b = BaccaratRules.BANKER, t = BaccaratRules.TIE;
        List<BaccaratRules.Cell> r = BaccaratRules.road(List.of(t, p, p, t, t, b, p), 6);
        assertEquals(4, r.size(), "타이는 칸을 쓰지 않는다");
        assertEquals(new BaccaratRules.Cell(0, 0, p, 1, false, false), r.get(0));
        assertEquals(new BaccaratRules.Cell(0, 1, p, 2, false, false), r.get(1));
        assertEquals(new BaccaratRules.Cell(1, 0, b, 0, false, false), r.get(2));
        assertEquals(new BaccaratRules.Cell(2, 0, p, 0, false, false), r.get(3));
        // 여섯 줄을 넘으면 오른쪽으로 꺾고, 다음 줄은 앞 줄의 꼬리와 겹치지 않는다
        List<Integer> h = new ArrayList<>();
        for (int i = 0; i < 9; i++) h.add(b);
        for (int i = 0; i < 8; i++) h.add(p);
        r = BaccaratRules.road(h, 6);
        assertEquals(new BaccaratRules.Cell(3, 5, b, 0, false, false), r.get(8));
        assertEquals(new BaccaratRules.Cell(1, 0, p, 0, false, false), r.get(9));
        assertEquals(new BaccaratRules.Cell(1, 4, p, 0, false, false), r.get(13), "앞 줄의 꼬리 위에서 꺾는다");
        // 아무렇게나 이어져도 칸은 겹치지 않는다
        Random rng = new Random(5);
        for (int n = 0; n < 200; n++) {
            h.clear();
            for (int i = 0; i < 90; i++) h.add(rng.nextDouble() < 0.1 ? t : rng.nextDouble() < 0.8 && !h.isEmpty() ? h.get(h.size() - 1) : rng.nextInt(2));
            Set<String> used = new HashSet<>();
            for (BaccaratRules.Cell c : BaccaratRules.road(h, 6)) {
                assertTrue(c.row() >= 0 && c.row() < 6);
                assertTrue(used.add(c.col() + "," + c.row()), "칸이 겹친다");
            }
        }
        int rec = BaccaratRules.record(cards(4, 4), cards(13, 13));
        assertEquals(p, BaccaratRules.recordWinner(rec));
        assertTrue(BaccaratRules.recordPair(rec, p) && BaccaratRules.recordPair(rec, b));
        assertEquals(8, BaccaratRules.recordTotal(rec));
    }

    /** 칸·버튼·카드 자리가 서로 겹치지 않고, 여럿이 같은 곳을 눌러도 칩 더미가 칸 안에서 떨어져 놓인다. */
    @Test
    void layout() {
        for (double x = -2.2; x < 2.2; x += 0.01) for (double z = BaccaratTable.ZB; z < 1.3; z += 0.01) {
            int hits = (BaccaratTable.zoneAt(x, z) >= 0 ? 1 : 0) + (BaccaratTable.buttonAt(x, BaccaratTable.TOP, z) >= 0 ? 1 : 0)
                    + (BaccaratTable.handAt(x, BaccaratTable.TOP, z) >= 0 ? 1 : 0);
            assertTrue(hits <= 1, x + ", " + z);
        }
        for (int zone = 0; zone < BaccaratRules.ZONES; zone++) {
            int people = zone < BaccaratRules.TIE ? 10 : zone == BaccaratRules.TIE ? 10 : 4;
            double[] l = BaccaratTable.zoneLabel(zone);
            assertEquals(zone, BaccaratTable.zoneAt(l[0], l[1]), "이름은 칸 안에");
            List<double[]> taken = new ArrayList<>();
            for (int i = 0; i < people; i++) {
                double[] s = BaccaratTable.stackSpot(zone, l[0], l[1] + 0.2, taken);
                assertEquals(zone, BaccaratTable.zoneAt(s[0], s[1]));
                for (double[] o : taken) assertTrue(Math.abs(o[0] - s[0]) >= BaccaratTable.STACK_SMALL - 1e-6 || Math.abs(o[1] - s[1]) >= BaccaratTable.STACK_DZ, "겹친다 " + zone);
                taken.add(s);
            }
        }
        for (int side = 0; side < 2; side++) for (int k = 0; k < 3; k++) {
            double[] c = BaccaratTable.cardPos(side, k);
            assertEquals(side, BaccaratTable.handAt(c[0], BaccaratTable.TOP, c[1]));
        }
        assertTrue(BaccaratTable.SHAPE.partCells().size() > 10);
    }
}
