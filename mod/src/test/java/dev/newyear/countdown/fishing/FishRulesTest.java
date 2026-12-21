package dev.newyear.countdown.fishing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.newyear.countdown.fishing.FishRules.Kind;
import dev.newyear.countdown.fishing.FishRules.Place;
import dev.newyear.countdown.fishing.FishRules.Tier;
import dev.newyear.countdown.fishing.FishRules.Water;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class FishRulesTest {
    private static JsonObject json(String path) throws Exception {
        var in = FishRulesTest.class.getResourceAsStream("/assets/newyearcountdown/" + path);
        assertNotNull(in, path);
        try (var r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }

    /** 어느 물에서나 모든 물고기가 나오고, 제 고장 물고기가 더 잘 나온다. 한자리에서 서른 마리면 열다섯 종 넘게 본다. */
    @Test
    void placeBitsMatchTheConstants() {
        for (Kind k : Kind.values()) for (Place p : Place.values()) k.lives(p);
        assertTrue(Kind.CHUB.lives(Place.FRESH) && !Kind.CHUB.lives(Place.SEA) && !Kind.CHUB.lives(Place.ICE));
        assertTrue(Kind.COD.lives(Place.SEA) && !Kind.COD.lives(Place.FRESH) && !Kind.COD.lives(Place.ICE));
        assertTrue(Kind.ICICLE.lives(Place.ICE) && Kind.ICICLE.lives(Place.FRESH) && !Kind.ICICLE.lives(Place.SEA));
    }

    @Test
    void oneSpotGivesManyKinds() {
        SplittableRandom r = new SplittableRandom(8);
        for (Place p : Place.values()) {
            Water w = new Water(p, false, 3, 49, false);
            Set<Kind> all = EnumSet.noneOf(Kind.class);
            for (int i = 0; i < 60_000; i++) all.add(FishRules.pickKind(w, 0, List.of(), r));
            assertEquals(FishRules.KINDS.length, all.size(), p + " 에서 나온 종류");
            int kinds = 0;
            for (int t = 0; t < 400; t++) {
                Set<Kind> seen = EnumSet.noneOf(Kind.class);
                LinkedList<Kind> recent = new LinkedList<>();
                for (int i = 0; i < 30; i++) {
                    Kind k = FishRules.pickKind(w, 0, recent, r);
                    seen.add(k);
                    recent.addFirst(k);
                    if (recent.size() > FishRules.RECENT) recent.removeLast();
                }
                kinds += seen.size();
            }
            assertTrue(kinds / 400.0 > 15, p + " " + kinds / 400.0);
        }
        assertTrue(FishRules.weight(Kind.CHUB, Place.FRESH, false) > FishRules.weight(Kind.CHUB, Place.SEA, false));
        assertTrue(FishRules.weight(Kind.AURORA, Place.SEA, true) > FishRules.weight(Kind.AURORA, Place.SEA, false));
    }

    @Test
    void oddsSumToOneAndLuckHelps() {
        double sum = 0;
        for (double w : FishRules.TIER_WEIGHT) sum += w;
        assertEquals(1, sum, 1e-9);
        Water plain = new Water(Place.FRESH, false, 3, 49, false), school = new Water(Place.FRESH, false, 3, 49, true), puddle = new Water(Place.FRESH, false, 1, 4, false);
        for (Water w : new Water[] {plain, school, puddle}) {
            double s = 0;
            for (double x : FishRules.tierOdds(w, 0)) s += x;
            assertEquals(1, s, 1e-9);
        }
        assertTrue(FishRules.tierOdds(school, 0)[Tier.LEGEND.ordinal()] > FishRules.tierOdds(plain, 0)[Tier.LEGEND.ordinal()]);
        assertEquals(0, FishRules.tierOdds(puddle, 0)[Tier.FINE.ordinal()]);
        assertTrue(FishRules.tierOdds(plain, 3)[Tier.RARE.ordinal()] > FishRules.tierOdds(plain, 0)[Tier.RARE.ordinal()]);
        assertTrue(school.patience() < plain.patience() && puddle.patience() > plain.patience());
    }

    @Test
    void everyKindHasAModelAndWords() throws Exception {
        JsonObject ko = json("lang/ko_kr.json"), en = json("lang/en_us.json");
        for (Kind k : FishRules.KINDS) {
            assertNotNull(json("fish/" + k.id + ".json"));
            for (JsonObject l : new JsonObject[] {ko, en}) {
                assertTrue(l.has("fish.newyearcountdown." + k.id), k.id);
                assertTrue(l.has("fish.newyearcountdown." + k.id + ".desc"), k.id);
            }
            assertEquals(k, Kind.byId(k.id));
        }
        for (int i = 0; i < FishRules.LETTERS; i++) assertTrue(ko.has("fishing.newyearcountdown.letter." + i) && en.has("fishing.newyearcountdown.letter." + i));
        assertFalse(ko.has("fishing.newyearcountdown.letter." + FishRules.LETTERS));
    }

    @Test
    void biggerFishAreWorthMoreWithinBounds() {
        for (Kind k : FishRules.KINDS) {
            assertEquals(k.value, FishRules.value(k, k.length));
            if (k.junk()) continue;
            assertTrue(FishRules.value(k, k.length * 2) <= Math.round(k.value * 2.4) + 1);
            assertTrue(FishRules.value(k, k.length / 3) >= Math.round(k.value * 0.4) - 1);
            assertTrue(FishRules.trophy(k, (int) (k.length * 1.6)) && !FishRules.trophy(k, k.length));
        }
    }

    /** 어느 물에서 낚든 한 마리 값의 평균이 비슷하다: 바다만, 밤만 좋은 일이 없게. 물고기 떼는 조금 더. */
    @Test
    void averageCatchIsFairAcrossPlaces() {
        SplittableRandom r = new SplittableRandom(1);
        for (Place p : Place.values()) {
            for (boolean night : new boolean[] {false, true}) {
                double plain = average(new Water(p, night, 3, 49, false), r), school = average(new Water(p, night, 3, 49, true), r);
                assertTrue(plain > 24 && plain < 32, p + " " + night + " " + plain);
                assertTrue(school > plain * 1.1 && school < plain * 1.5, p + " 떼 " + school + " / " + plain);
            }
        }
    }

    private static double average(Water w, SplittableRandom r) {
        long sum = 0;
        int n = 400_000;
        for (int i = 0; i < n; i++) {
            Kind k = FishRules.pickKind(w, 0, List.of(), r);
            sum += FishRules.value(k, FishRules.pickLength(k, r));
        }
        return sum / (double) n;
    }

    /** 병에 든 편지는 길이가 몇 번째 편지인지를 뜻한다. */
    @Test
    void bottleLengthIsTheLetter() {
        SplittableRandom r = new SplittableRandom(2);
        for (int i = 0; i < 500; i++) {
            int letter = FishRules.pickLength(Kind.BOTTLE, r) - Kind.BOTTLE.length;
            assertTrue(letter >= 0 && letter < FishRules.LETTERS);
        }
    }
}
