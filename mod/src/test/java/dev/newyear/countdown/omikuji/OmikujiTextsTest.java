package dev.newyear.countdown.omikuji;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class OmikujiTextsTest {
    private static String[] cats() {
        String[] all = new String[OmikujiTexts.UPPER.length + OmikujiTexts.LOWER.length];
        System.arraycopy(OmikujiTexts.UPPER, 0, all, 0, OmikujiTexts.UPPER.length);
        System.arraycopy(OmikujiTexts.LOWER, 0, all, OmikujiTexts.UPPER.length, OmikujiTexts.LOWER.length);
        return all;
    }

    private static String longest(List<String> pool) {
        return pool.stream().max(java.util.Comparator.comparingDouble(OmikujiTexts::length)).orElseThrow();
    }

    private static void korean(String s) {
        for (char c : s.toCharArray()) assertTrue(c >= '가' && c <= '힣' || " .,/".indexOf(c) >= 0, s + " 의 " + c);
    }

    private static void distinct(List<String> pool, int atLeast, String what) {
        assertTrue(pool.size() >= atLeast, what + " " + pool.size());
        assertEquals(pool.size(), new HashSet<>(pool).size(), what + " 에 같은 문구");
        pool.forEach(OmikujiTextsTest::korean);
    }

    /** 모든 등급·분야에 글이 있고, 겹치지 않고, 한국어이고, 종이의 칸(OmikujiPaper)에 들어간다. */
    @Test
    void everyTextFitsThePaper() {
        OmikujiTexts.Data d = OmikujiTexts.data();
        for (Fortunes.Fortune f : Fortunes.ALL) {
            distinct(d.poems.get(f.key()), 3, "시 " + f.key());
            distinct(d.opening.get(f.key()), 4, "총운 " + f.key());
            for (String poem : d.poems.get(f.key())) {
                String[] lines = poem.split("/");
                assertEquals(6, lines.length, poem);
                for (int i = 0; i < 6; i++) assertTrue(OmikujiTexts.length(lines[i]) + i % 3 <= 8.5f, poem);
            }
            for (String cat : new String[] {"wish", "money", "love"}) distinct(d.lines.get(cat).get(f.key()), 5, cat + " " + f.key());
        }
        for (String cat : cats()) {
            OmikujiTexts.Item item = d.items.get(cat);
            assertEquals(2, item.label.length(), cat);
            for (int tier = -2; tier <= 2; tier++) {
                distinct(item.of(tier), 5, cat + " " + tier);
                for (String s : item.of(tier)) {
                    List<String> cols = OmikujiTexts.phrase(s, 8);
                    assertTrue(cols.size() <= 2, cat + ": " + s);
                    assertEquals(s, String.join(" ", cols), "낱말 가운데서 끊기지 않는다");
                    for (String c : cols) assertTrue(OmikujiTexts.length(c) <= 8, cat + ": " + s);
                }
            }
        }
        distinct(d.directions, 8, "방위");
        distinct(d.charms, 24, "물건");
        distinct(d.teachings, 12, "가르침");
        for (String s : d.teachings) assertTrue(OmikujiTexts.columns(s, 18).size() <= 7, s);
    }

    /** 총운은 다섯 문장을 이어 붙이므로 나올 수 있는 모든 조합의 길이를 본다 (길한 방위·물건은 가장 긴 것으로). */
    @Test
    void everyGeneralFortuneFits() {
        OmikujiTexts.Data d = OmikujiTexts.data();
        String lucky = OmikujiTexts.lucky(longest(d.directions), longest(d.charms));
        for (Fortunes.Fortune f : Fortunes.ALL) for (String a : d.opening.get(f.key())) for (String b : d.lines.get("wish").get(f.key()))
            for (String c : d.lines.get("money").get(f.key())) for (String e : d.lines.get("love").get(f.key())) {
                String s = a + " " + b + " " + c + " " + e + " " + lucky;
                assertTrue(OmikujiTexts.columns(s, 11).size() <= 14, s);
            }
    }

    @Test
    void columnsKeepEveryLetterAndNeverStartWithAMark() {
        for (String s : OmikujiTexts.data().teachings) {
            List<String> cols = OmikujiTexts.columns(s, 7);
            assertEquals(s.replace(" ", ""), String.join("", cols).replace(" ", ""));
            for (String c : cols) {
                assertFalse(c.isEmpty() || c.startsWith(" ") || c.endsWith(" ") || OmikujiTexts.hangs(c.charAt(0)), c);
                assertTrue(OmikujiTexts.length(c) <= 8, c);
            }
        }
    }

    /** 같은 종이는 늘 같은 글, 다른 종이는 거의 다 다른 글. 같은 등급끼리도 모든 문구가 고루 나온다. */
    @Test
    void papersAreStableAndVaried() {
        Random r = new Random(1);
        for (int result = 0; result < Fortunes.ALL.length; result++) {
            Set<String> fronts = new HashSet<>(), teachings = new HashSet<>();
            Set<String> wishAndGuest = new HashSet<>();
            for (int i = 0; i < 3000; i++) {
                int seed = r.nextInt() | 1;
                OmikujiTexts.Text a = OmikujiTexts.of(result, 5, 1000L + i, seed), b = OmikujiTexts.of(result, 5, 77L, seed);
                assertArrayEquals(a.upper(), b.upper());
                assertEquals(a.general(), b.general());
                assertEquals(a.teaching(), b.teaching());
                fronts.add(String.join("|", a.upper()) + String.join("|", a.lower()) + a.general());
                teachings.add(a.teaching());
                wishAndGuest.add(a.upper()[0] + "|" + a.upper()[1]);
            }
            assertEquals(3000, fronts.size());
            assertEquals(OmikujiTexts.data().teachings.size(), teachings.size());
            int tier = Fortunes.get(result).tier();
            int n = OmikujiTexts.data().items.get("wish").of(tier).size() * OmikujiTexts.data().items.get("guest").of(tier).size();
            assertEquals(n, wishAndGuest.size(), "분야끼리 따로 골라진다");
        }
    }

    /** seed 가 없던 때의 기록은 그때 보던 소원·재물·연애 글을 그대로 보여 준다 (예전 OmikujiPaper.variant 의 식). */
    @Test
    void oldRecordsKeepTheirLines() {
        Random r = new Random(2);
        for (int i = 0; i < 500; i++) {
            int result = r.nextInt(Fortunes.ALL.length), number = 1 + r.nextInt(100);
            long time = 1_798_000_000_000L + r.nextInt();
            String general = OmikujiTexts.of(result, number, time, 0).general();
            for (String cat : new String[] {"wish", "money", "love"}) {
                long h = time * 31L + number * 1_000_003L + cat.hashCode() * 7919L;
                h ^= (h >>> 17);
                h *= 0x9E3779B97F4A7C15L;
                String line = OmikujiTexts.data().lines.get(cat).get(Fortunes.get(result).key()).get((int) Math.floorMod(h >>> 33, 5L));
                assertTrue(general.contains(line), general);
            }
        }
    }

    /** 어느 자리의 종이를 고르든 등급 확률은 정해 둔 가중치 그대로다. */
    @Test
    void anySlipHasTheSameOdds() {
        int total = 0;
        for (Fortunes.Fortune f : Fortunes.ALL) total += f.weight();
        int piles = 40_000;
        int[][] seen = new int[2][Fortunes.ALL.length];
        Random r = new Random(3);
        for (int i = 0; i < piles; i++) {
            OmikujiPile pile = new OmikujiPile(r);
            seen[0][pile.get(0).result()]++;
            seen[1][pile.get(OmikujiPile.SIZE - 1).result()]++;
            assertTrue(pile.get(i % OmikujiPile.SIZE).seed() != 0);
        }
        for (int[] s : seen) for (int f = 0; f < s.length; f++) {
            assertEquals(Fortunes.ALL[f].weight() / (double) total, s[f] / (double) piles, 0.01, Fortunes.ALL[f].key());
        }
        OmikujiPile pile = new OmikujiPile(r);
        assertTrue(pile.has(0) && pile.has(OmikujiPile.SIZE - 1) && !pile.has(-1) && !pile.has(OmikujiPile.SIZE));
    }
}
