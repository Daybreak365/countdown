package dev.newyear.countdown.omikuji;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class OmikujiTextsTest {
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

    private static List<String> poems(Fortunes.Fortune f) {
        return OmikujiTexts.data().poems.get(f.key()).stream().map(p -> p.poem).toList();
    }

    private static List<String> fortunes(Fortunes.Fortune f) {
        return OmikujiTexts.data().poems.get(f.key()).stream().map(p -> p.fortune).toList();
    }

    /** 시 바로 다음 총운은 언제나 그 시와 짝인 운세로 시작한다. */
    @Test
    void everyPoemKeepsItsOwnFortune() {
        Random r = new Random(5);
        for (int i = 0; i < 5000; i++) {
            int result = i % Fortunes.ALL.length;
            OmikujiTexts.Text text = OmikujiTexts.of(result, 1 + r.nextInt(100), r.nextLong(), i % 5 == 0 ? 0 : r.nextInt() | 1);
            Fortunes.Fortune f = Fortunes.get(result);
            int at = poems(f).indexOf(String.join("/", text.poem()));
            assertTrue(text.general().startsWith(fortunes(f).get(at) + " "), text.general());
        }
    }

    /** 모든 등급·분야에 글이 있고, 겹치지 않고, 한국어이고, 종이의 칸(OmikujiPaper)에 들어간다. */
    @Test
    void everyTextFitsThePaper() {
        OmikujiTexts.Data d = OmikujiTexts.data();
        for (Fortunes.Fortune f : Fortunes.ALL) {
            distinct(poems(f), 20, "시 " + f.key());
            distinct(fortunes(f), 20, "시의 운세 " + f.key());
            for (String poem : poems(f)) {
                String[] lines = poem.split("/");
                assertEquals(6, lines.length, poem);
                // 시 칸은 80: 한 글자 9, 줄마다 4씩 어긋난다 (OmikujiPaper 의 STEP, POEM_DROP)
                for (int i = 0; i < 6; i++) assertTrue(OmikujiTexts.length(lines[i]) * 9 + i % 3 * 4 <= 80, poem);
            }
            for (String cat : new String[] {"wish", "money", "love"}) distinct(d.lines.get(cat).get(f.key()), 5, cat + " " + f.key());
        }
        assertEquals(d.items.keySet(), Set.copyOf(OmikujiTexts.CATS), "적히지 않는 분야가 없다");
        assertEquals(d.topics.keySet(), Set.copyOf(OmikujiTexts.TOPICS));
        for (String cat : OmikujiTexts.TOPICS) for (int tier = -2; tier <= 2; tier++) distinct(d.topics.get(cat).of(tier), 5, cat + " " + tier);
        for (String cat : OmikujiTexts.CATS) {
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
        assertTrue(d.lucky.size() >= 8);
        d.lucky.forEach((kind, pool) -> distinct(pool, 8, kind));
        distinct(d.teachings, 30, "가르침");
        for (String s : d.teachings) assertTrue(OmikujiTexts.columns(s, 18).size() <= 7, s);
    }

    /** 총운은 어떤 주제가 골라지든, 문장마다 가장 긴 것이 나와도 칸에 들어간다. 한 줄에는 적어도 10칸이 찬다. */
    @Test
    void everyGeneralFortuneFits() {
        OmikujiTexts.Data d = OmikujiTexts.data();
        for (Fortunes.Fortune f : Fortunes.ALL) {
            List<Float> themes = new java.util.ArrayList<>(), kinds = new java.util.ArrayList<>();
            for (String cat : OmikujiTexts.LINES) themes.add(OmikujiTexts.length(longest(d.lines.get(cat).get(f.key()))) + 0.5f);
            for (String cat : OmikujiTexts.TOPICS) themes.add(OmikujiTexts.length(longest(d.topics.get(cat).of(f.tier()))) + 0.5f);
            d.lucky.forEach((kind, pool) -> kinds.add(OmikujiTexts.length(kind + longest(pool))));
            themes.sort(java.util.Comparator.reverseOrder());
            kinds.sort(java.util.Comparator.reverseOrder());
            float fortune = OmikujiTexts.length(longest(fortunes(f)));
            float most = fortune + themes.get(0) + OmikujiTexts.length(" " + OmikujiTexts.lucky("", "", "", "")) + kinds.get(0) + kinds.get(1);
            assertTrue(most / 10 + 1 <= 14, f.key() + " " + most);
            float old = fortune;        // seed 가 없던 옛 기록: 소원·재물·연애 셋을 다 적는다
            for (String cat : OmikujiTexts.LINES) old += OmikujiTexts.length(longest(d.lines.get(cat).get(f.key()))) + 0.5f;
            assertTrue(old / 10 + 1 <= 14, f.key() + " 옛 기록 " + old);
        }
        Random r = new Random(4);
        for (int i = 0; i < 20_000; i++) {
            String s = OmikujiTexts.of(i % Fortunes.ALL.length, 1, 0, r.nextInt() | 1).general();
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
            Set<String> seen = new HashSet<>(), poems = new HashSet<>();
            Set<Set<String>> layouts = new HashSet<>();
            for (int i = 0; i < 3000; i++) {
                int seed = r.nextInt() | 1;
                OmikujiTexts.Text a = OmikujiTexts.of(result, 5, 1000L + i, seed), b = OmikujiTexts.of(result, 5, 77L, seed);
                assertEquals(a.upper(), b.upper());
                assertEquals(OmikujiTexts.UPPER, a.upper().size());
                assertEquals(OmikujiTexts.LOWER, a.lower().size());
                Set<String> labels = new HashSet<>();
                a.upper().forEach(l -> labels.add(l.label()));
                a.lower().forEach(l -> labels.add(l.label()));
                assertEquals(OmikujiTexts.UPPER + OmikujiTexts.LOWER, labels.size(), "한 종이에 같은 분야가 두 번 나오지 않는다");
                assertEquals("소원", a.upper().get(0).label());
                seen.addAll(labels);
                layouts.add(labels);
                assertEquals(a.general(), b.general());
                assertEquals(a.teaching(), b.teaching());
                fronts.add(a.upper() + "" + a.lower() + a.general());
                teachings.add(a.teaching());
                poems.add(String.join("/", a.poem()));
            }
            assertEquals(3000, fronts.size());
            assertEquals(OmikujiTexts.data().teachings.size(), teachings.size());
            assertEquals(new HashSet<>(poems(Fortunes.get(result))), poems);
            assertEquals(OmikujiTexts.CATS.size(), seen.size(), "모든 분야가 나온다");
            assertTrue(layouts.size() > 2500, "종이마다 적히는 분야가 다르다: " + layouts.size());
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
