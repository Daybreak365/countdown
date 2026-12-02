package dev.newyear.countdown.casino;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 룰렛 규칙: 유럽식 휠, 베팅 자리 157개, 누른 자리 판정, 배당(모든 베팅의 기대 반환이 36/37 로 같다). */
class RouletteRulesTest {
    private static final Set<Integer> REDS = Set.of(1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36);

    @Test
    void wheelHoldsEveryNumberOnceAndAlternatesColors() {
        assertEquals(37, RouletteRules.POCKETS);
        Set<Integer> seen = new HashSet<>();
        for (int n : RouletteRules.WHEEL) assertTrue(seen.add(n), "중복 " + n);
        for (int n = 0; n <= 36; n++) {
            assertTrue(seen.contains(n));
            assertEquals(n, RouletteRules.WHEEL[RouletteRules.pocketOf(n)]);
            assertEquals(n == 0 ? RouletteRules.GREEN : REDS.contains(n) ? RouletteRules.RED_COLOR : RouletteRules.BLACK_COLOR, RouletteRules.color(n));
        }
        // 0 다음부터 빨강·검정이 번갈아 나온다
        for (int i = 1; i < 36; i++) assertNotEquals(RouletteRules.color(RouletteRules.WHEEL[i]), RouletteRules.color(RouletteRules.WHEEL[i + 1]));
    }

    @Test
    void spotCountsPerKind() {
        Map<RouletteRules.Kind, Integer> count = new EnumMap<>(RouletteRules.Kind.class);
        for (RouletteRules.Spot s : RouletteRules.SPOTS) count.merge(s.kind(), 1, Integer::sum);
        assertEquals(157, RouletteRules.SPOTS.size());
        assertEquals(37, count.get(RouletteRules.Kind.STRAIGHT));
        assertEquals(60, count.get(RouletteRules.Kind.SPLIT));
        assertEquals(12, count.get(RouletteRules.Kind.STREET));
        assertEquals(2, count.get(RouletteRules.Kind.TRIO));
        assertEquals(22, count.get(RouletteRules.Kind.CORNER));
        assertEquals(1, count.get(RouletteRules.Kind.FIRST_FOUR));
        assertEquals(11, count.get(RouletteRules.Kind.LINE));
        assertEquals(3, count.get(RouletteRules.Kind.COLUMN));
        assertEquals(3, count.get(RouletteRules.Kind.DOZEN));
        for (RouletteRules.Kind k : new RouletteRules.Kind[]{RouletteRules.Kind.LOW, RouletteRules.Kind.EVEN, RouletteRules.Kind.RED,
                RouletteRules.Kind.BLACK, RouletteRules.Kind.ODD, RouletteRules.Kind.HIGH}) assertEquals(1, count.get(k));
        for (int i = 0; i < RouletteRules.SPOTS.size(); i++) assertEquals(i, RouletteRules.SPOTS.get(i).id());
    }

    @Test
    void everyBetReturnsThirtySixOverThirtySeven() {
        // 모든 결과(0~36)에 1 씩 걸었을 때 돌려받는 합이 36: 하우스 엣지 1/37 로 모든 베팅이 같다
        for (RouletteRules.Spot s : RouletteRules.SPOTS) {
            long back = 0;
            for (int r = 0; r <= 36; r++) back += s.returnFor(1, r);
            assertEquals(36, back, s.kind() + " " + s.numbersLabel());
        }
    }

    @Test
    void outsideBetsCoverTheRightNumbers() {
        for (RouletteRules.Spot s : RouletteRules.SPOTS) {
            for (int n = 0; n <= 36; n++) {
                boolean expect = switch (s.kind()) {
                    case LOW -> n >= 1 && n <= 18;
                    case HIGH -> n >= 19;
                    case EVEN -> n > 0 && n % 2 == 0;
                    case ODD -> n % 2 == 1;
                    case RED -> REDS.contains(n);
                    case BLACK -> n > 0 && !REDS.contains(n);
                    case DOZEN -> n > 0 && (n - 1) / 12 + 1 == s.ordinalLabel();
                    case COLUMN -> n > 0 && (n - 1) % 3 + 1 == s.ordinalLabel();
                    default -> s.wins(n);
                };
                assertEquals(expect, s.wins(n), s.kind() + " " + n);
            }
        }
    }

    @Test
    void insideBetsAreAdjacentNumbers() {
        for (RouletteRules.Spot s : RouletteRules.SPOTS) {
            int[] n = s.numbers();
            switch (s.kind()) {
                case SPLIT -> {
                    int d = n[1] - n[0];
                    if (n[0] == 0) assertTrue(n[1] >= 1 && n[1] <= 3);
                    else assertTrue(d == 3 || (d == 1 && RouletteRules.colOf(n[0]) == RouletteRules.colOf(n[1])), s.numbersLabel());
                }
                case STREET -> assertTrue(n[0] % 3 == 1 && n[1] == n[0] + 1 && n[2] == n[0] + 2);
                case CORNER -> assertTrue(n[1] == n[0] + 1 && n[2] == n[0] + 3 && n[3] == n[0] + 4 && n[0] % 3 != 0);
                case LINE -> assertTrue(n.length == 6 && n[0] % 3 == 1 && n[5] == n[0] + 5);
                default -> {}
            }
        }
    }

    @Test
    void everyChipAnchorHitsItsOwnSpot() {
        // 렌더러가 칩을 쌓는 자리를 다시 누르면 그 베팅이 나와야 한다
        for (RouletteRules.Spot s : RouletteRules.SPOTS) assertEquals(s.id(), RouletteRules.spotAt(s.u(), s.v()), s.kind() + " " + s.numbersLabel());
    }

    @Test
    void cellCentersAreStraightBetsAndEdgesAreSplits() {
        for (int n = 0; n <= 36; n++) {
            int[] c = RouletteRules.cellRect(n);
            int id = RouletteRules.spotAt((c[0] + c[2]) / 2.0, (c[1] + c[3]) / 2.0);
            assertEquals(RouletteRules.find(RouletteRules.Kind.STRAIGHT, n), id, "칸 " + n);
        }
        // 17 과 20 사이 세로선, 17 과 18 사이 가로선, 17·18·20·21 모서리, 16·17·18 앞쪽 가장자리
        int[] c17 = RouletteRules.cellRect(17);
        double mid = (c17[1] + c17[3]) / 2.0;
        assertEquals(RouletteRules.find(RouletteRules.Kind.SPLIT, 17, 20), RouletteRules.spotAt(c17[2], mid));
        assertEquals(RouletteRules.find(RouletteRules.Kind.SPLIT, 17, 18), RouletteRules.spotAt((c17[0] + c17[2]) / 2.0, c17[1]));
        assertEquals(RouletteRules.find(RouletteRules.Kind.CORNER, 17, 18, 20, 21), RouletteRules.spotAt(c17[2], c17[1]));
        assertEquals(RouletteRules.find(RouletteRules.Kind.STREET, 16, 17, 18), RouletteRules.spotAt((c17[0] + c17[2]) / 2.0, RouletteRules.GRID_V1));
        assertEquals(RouletteRules.find(RouletteRules.Kind.FIRST_FOUR, 0, 1, 2, 3), RouletteRules.spotAt(RouletteRules.GRID_U0, RouletteRules.GRID_V1));
        assertEquals(-1, RouletteRules.spotAt(-1, 5));
        assertEquals(-1, RouletteRules.spotAt(RouletteRules.LAYOUT_W - 1, RouletteRules.LAYOUT_H - 1));
    }

    @Test
    void settlePaysWinnersOnly() {
        int red = RouletteRules.SPOTS.stream().filter(x -> x.kind() == RouletteRules.Kind.RED).findFirst().orElseThrow().id();
        int straight = RouletteRules.find(RouletteRules.Kind.STRAIGHT, 32);
        int[] spots = {red, straight};
        long[] stakes = {100, 10};
        assertEquals(200 + 360, RouletteRules.settle(spots, stakes, 32));
        assertEquals(200, RouletteRules.settle(spots, stakes, 1));
        assertEquals(0, RouletteRules.settle(spots, stakes, 0));
        assertEquals(0, RouletteRules.settle(spots, stakes, 2));
    }
}
