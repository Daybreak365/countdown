package dev.newyear.countdown.jjan;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 짠 모드 전용 술과 동작: 취기 내리기(꿀물·헛개수·숙취해소 음료), 앉은뱅이술, 샷 룰렛, 같이 마시는 사발,
 * 샴페인 타워 시간표, 타이타닉·젓가락 소맥, 카지노 칩으로 파는 술, 새해 · 겨울 분류.
 */
class JjanExtrasTest {
    private static final JjanCatalog CAT = JjanCatalog.load();

    @Test
    void reliefLowersTargetByDrankFraction() {
        assertEquals(0.55, JjanRules.relieve(1.0, 0.45, 1.0), 1e-12, "한 잔을 다 마시면 relief 만큼");
        assertEquals(1.0 - 0.45 * 0.34, JjanRules.relieve(1.0, 0.45, 0.34), 1e-12, "한 모금이면 그 비율만큼");
        assertEquals(0, JjanRules.relieve(0.2, 0.45, 1.0), 1e-12, "0 아래로는 안 간다");
        assertEquals(0.7, JjanRules.relieve(0.7, 0, 1.0), 1e-12);
        assertEquals(0.7, JjanRules.relieve(0.7, 0.3, 0), 1e-12);
        assertEquals(0.55, JjanRules.relieve(1.0, 0.45, 3.0), 1e-12, "한 잔보다 많이 내리지 않는다");
        for (String id : new String[]{"honeywater", "hutgae", "remedy"}) {
            JjanCatalog.Look l = CAT.drink(id).look();
            assertTrue(l.relief() > 0, id);
            assertEquals(0, l.abv(), id + ": 무알코올");
        }
        assertTrue(CAT.drink("remedy").look().relief() > CAT.drink("honeywater").look().relief(), "숙취해소 음료가 더 세다");
    }

    @Test
    void sitDownLiquorAccumulatesAndCaps() {
        assertEquals(JjanRules.LEGS_PER_GLASS, JjanRules.legsAfter(0, 1), 1e-12);
        assertEquals(5 + JjanRules.LEGS_PER_GLASS * 0.5, JjanRules.legsAfter(5, 0.5), 1e-12);
        assertEquals(JjanRules.LEGS_MAX, JjanRules.legsAfter(JjanRules.LEGS_MAX - 1, 1), 1e-12, "오래 쌓여도 최대까지만");
        assertEquals(0, JjanRules.legsAfter(-3, 0), 1e-12);
        assertEquals("legs", CAT.drink("sogokju").look().effect());
    }

    @Test
    void rouletteIsOneInSix() {
        int hits = 0;
        for (int roll = 0; roll < JjanRules.ROULETTE_ODDS * 100; roll++) if (JjanRules.rouletteHit(roll)) hits++;
        assertEquals(100, hits);
        JjanCatalog.Drink r = CAT.drink("roulette");
        assertTrue(r.look().is("roulette") && r.shot(), "한 번에 비우는 샷");
        assertTrue(r.look().abv() >= 40, "걸리면 고량주");
    }

    @Test
    void towerTimeline() {
        assertEquals((int) Math.ceil(JjanTower.SECONDS * 20), JjanTower.ticks());
        assertEquals(JjanTower.ticks(), JjanPour.ticksFor(CAT, CAT.drink("champagnetower").look(), true, 0), "새 탑은 탑 시간표");
        assertNotEquals(JjanTower.ticks(), JjanPour.ticksFor(CAT, CAT.drink("champagnetower").look(), false, 0.3), "채우기는 병으로 그냥 따른다");
        assertTrue(JjanTower.CORK < JjanTower.POUR0 && JjanTower.POUR0 < JjanTower.POUR1 && JjanTower.POUR1 < JjanTower.BOTTLE_OUT);
        for (int levels = JjanTower.MIN_LEVELS; levels <= JjanTower.MAX_LEVELS; levels++) {
            // 위층부터 차고, 위층이 다 차 갈 무렵 넘쳐 아래층이 차기 시작한다
            for (int lv = 0; lv < levels; lv++) {
                double last = 0;
                for (double t = 0; t <= JjanTower.SECONDS; t += 0.05) {
                    double f = JjanTower.levelFill(levels, lv, t);
                    assertTrue(f >= last - 1e-12, levels + "층 탑 " + lv + "층: 잔량은 줄지 않는다");
                    last = f;
                }
                assertEquals(1, JjanTower.levelFill(levels, lv, JjanTower.POUR1), 1e-9, "다 붓기 전에 모든 층이 찬다");
                if (lv > 0) {
                    double startBelow = firstAbove(levels, lv, 0.001);
                    assertTrue(JjanTower.levelFill(levels, lv - 1, startBelow) > 0.8, levels + "층 탑 " + lv + "층: 위층이 거의 찼을 때 넘친다");
                    assertTrue(JjanTower.overflowing(levels, lv - 1, startBelow + 0.1));
                }
                assertEquals(1, JjanTower.appear(levels, lv, 2.0), 1e-9);
                assertEquals(0, JjanTower.appear(levels, lv, JjanTower.SECONDS), 1e-9, "끝나면 탑은 없다");
            }
            assertFalse(JjanTower.overflowing(levels, levels - 1, 3), "맨 아래층은 넘쳐 흐를 곳이 없다");
        }
        // 나눠 주기: 병을 세워 치운 뒤에 잔을 들기 시작하고, 사람이 많아도 남은 탑이 사라지기 전에 마지막 잔을 들고, 끝나기 전에 모두 놓인다
        assertEquals(0, JjanTower.tilt(JjanTower.SERVE0), 1e-9, "병이 세워진 뒤에 잔을 든다");
        int most = JjanTables.ALL.stream().mapToInt(d -> d.capacity).max().orElse(0);
        for (int n = 1; n <= most; n++) {
            assertEquals(JjanTower.SERVE0, JjanTower.depart(0, n), 1e-12);
            for (int k = 0; k < n; k++) {
                assertTrue(JjanTower.depart(k, n) < JjanTower.FADE0, n + "명 " + k + "번째: 남은 탑이 사라지기 전에 든다");
                assertTrue(JjanTower.arrive(k, n) <= JjanTower.SECONDS - 0.2, n + "명 " + k + "번째: 끝나기 전에 놓인다");
                if (k > 0) assertTrue(JjanTower.depart(k, n) > JjanTower.depart(k - 1, n), "한 잔씩 차례로");
            }
        }
        assertEquals(0, JjanTower.carry(1, 4, JjanTower.depart(1, 4)), 1e-12);
        assertEquals(1, JjanTower.carry(1, 4, JjanTower.arrive(1, 4)), 1e-12);
    }

    private static double firstAbove(int levels, int level, double v) {
        for (double t = 0; t <= JjanTower.SECONDS; t += 0.01) if (JjanTower.levelFill(levels, level, t) > v) return t;
        return Double.NaN;
    }

    @Test
    void towerFitsOnEveryTableWithAGlassForEveryone() {
        JjanCatalog.Glass coupe = CAT.glass(CAT.drink("champagnetower").glass());
        double pitch = coupe.rimR() * 2 - 0.3;
        assertEquals(3, JjanTower.levelsFor(4));
        assertEquals(3, JjanTower.levelsFor(14));
        assertEquals(4, JjanTower.levelsFor(15));
        for (JjanTables.Def def : JjanTables.ALL) {
            JjanTower.Place at = JjanTower.place(def, pitch);
            assertTrue(JjanTower.glasses(at.levels()) >= def.capacity, def.id + ": 앉은 사람 모두에게 한 잔씩");
            assertTrue(def.inRegion(at.x(), at.z()), def.id + ": 탑이 테이블 위에 있다");
            double half = JjanTower.halfWidth(at.levels(), pitch, at.scale());
            assertTrue(half <= JjanTower.room(def, at.x(), at.z()) + 1e-9,
                    def.id + ": 탑(반 너비 " + half + ")이 테이블 가장자리나 앉은 자리 잔에 닿지 않는다 (여유 " + JjanTower.room(def, at.x(), at.z()) + ")");
            assertTrue(at.scale() >= JjanTower.MIN_SCALE && at.scale() <= JjanTower.SCALE, def.id + ": 크기 " + at.scale());
        }
        // 동그란 탁자는 한가운데, ㄷ자 탁자는 비어 있는 가운데가 아니라 탁자 위
        JjanTower.Place round = JjanTower.place(JjanTables.byId("round"), pitch);
        assertEquals(0, round.x(), 1e-9);
        assertEquals(0, round.z(), 1e-9);
        assertEquals(JjanTower.SCALE, round.scale(), 1e-12);
        JjanTower.Place u = JjanTower.place(JjanTables.byId("ushape"), pitch);
        assertTrue(JjanTower.room(JjanTables.byId("ushape"), u.x(), u.z()) > 0);
    }

    @Test
    void towerGlassesFormACenteredSquarePyramid() {
        for (int lv = 0; lv < JjanTower.MAX_LEVELS; lv++) {
            assertEquals((lv + 1) * (lv + 1), JjanTower.count(lv));
            double sx = 0, sz = 0;
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < JjanTower.count(lv); i++) {
                double[] p = JjanTower.spot(lv, i, 10);
                sx += p[0];
                sz += p[1];
                assertTrue(seen.add(p[0] + "," + p[1]), "잔끼리 겹치지 않는다");
            }
            assertEquals(0, sx, 1e-9, "층마다 가운데 정렬");
            assertEquals(0, sz, 1e-9);
        }
        // 위층 잔은 아래층 네 잔이 만나는 곳 위에 얹힌다
        assertArrayEquals(new double[]{0, 0}, JjanTower.spot(0, 0, 10), 1e-12);
        assertArrayEquals(new double[]{-5, -5}, JjanTower.spot(1, 0, 10), 1e-12);
        assertEquals(14, JjanTower.glasses(3));
        assertEquals(30, JjanTower.glasses(4));
    }

    @Test
    void towerGlassesAreTakenFromTheTopTowardEachSeat() {
        assertArrayEquals(new int[]{0, 0}, JjanTower.assign(3, new double[][]{{1, 0}})[0], "혼자면 꼭대기 잔");
        // 다섯 명: 꼭대기 한 잔, 그다음 둘째 층 네 잔을 각자 자기 쪽에서
        double[][] dirs = {{0, 1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1}};
        int[][] p = JjanTower.assign(3, dirs);
        assertArrayEquals(new int[]{0, 0}, p[0]);
        Set<Integer> seen = new HashSet<>();
        for (int k = 1; k < dirs.length; k++) {
            assertEquals(1, p[k][0], "위층을 다 비운 뒤 다음 층");
            assertTrue(seen.add(p[k][1]), "같은 잔을 두 번 집지 않는다");
            double[] s = JjanTower.spot(1, p[k][1], 1);
            assertEquals(Math.signum(dirs[k][0]), Math.signum(s[0]), "자기 쪽 잔");
            assertEquals(Math.signum(dirs[k][1]), Math.signum(s[1]), "자기 쪽 잔");
        }
        // 탑보다 사람이 많으면 남는 사람은 집을 잔이 없다
        double[][] many = new double[JjanTower.glasses(3) + 2][];
        Arrays.fill(many, new double[]{1, 0});
        int[][] q = JjanTower.assign(3, many);
        Set<String> all = new HashSet<>();
        for (int k = 0; k < JjanTower.glasses(3); k++) assertTrue(all.add(q[k][0] + "/" + q[k][1]));
        assertNull(q[JjanTower.glasses(3)]);
    }

    @Test
    void newBombsDropAShotGlassAfterPouring() {
        JjanCatalog.Look titanic = CAT.drink("titanic").look(), chop = CAT.drink("chopstick").look();
        assertTrue(JjanPour.drops("titanic", titanic) && JjanPour.drops("chopstick", chop));
        assertFalse(JjanPour.drops("gojingamrae", CAT.drink("gojingamrae").look()), "고진감래는 처음부터 잔 속에");
        assertFalse(JjanPour.shotBomb(CAT.drink("somaek").look()), "회오리는 샷잔이 없다");
        int H = CAT.glass("pint").height();
        double level = CAT.glass("pint").level(titanic.fill(), 1.0);
        double sink = JjanPour.shotSplash(titanic, H, level);
        assertTrue(sink > JjanPour.FLOAT_SINK0 && sink < JjanPour.FLOAT_SINK1, "타이타닉은 가라앉는 도중에 잠긴다");
        assertTrue(JjanPour.shotSplash(chop, H, level) > JjanPour.CHOP_BANG, "젓가락은 쾅 친 뒤에 풍덩");
        assertTrue(JjanPour.shotDone(titanic) > JjanPour.FLOAT_SINK1);
        assertTrue(JjanPour.shotDone(chop) > JjanPour.shotSplash(chop, H, level));
    }

    @Test
    void drinksCostAFewChipsByWhatIsInThem() {
        // 생색만 내는 값: 보통 술은 한 자릿수, 루이 13세나 모두가 마시는 샴페인 타워도 26칩을 넘지 않는다
        int sum = 0, n = 0;
        for (JjanCatalog.Drink d : CAT.drinks()) {
            java.util.List<JjanCatalog.Look> looks = new java.util.ArrayList<>(java.util.List.of(d.look()));
            for (JjanCatalog.Variant v : d.variants()) looks.add(v.look());
            for (JjanCatalog.Look l : looks) {
                assertTrue(d.id().equals("tea") ? l.price() == 0 : l.price() >= 1, d.id() + " " + l.price());
                assertTrue(l.price() <= 26, d.id() + " " + l.price());
                sum += l.price();
                n++;
            }
        }
        assertTrue(sum / (double) n > 4 && sum / (double) n < 10, "평균 " + sum / (double) n);
        // 재료와 병값만큼 차이가 난다
        assertTrue(price("soju", null) < price("lager", null) && price("lager", null) < price("negroni", null));
        assertTrue(price("negroni", null) < price("neat", "macallan12") && price("neat", "macallan12") < price("neat", "royalsalute21"));
        assertTrue(price("neat", "royalsalute21") < price("cognac", "hennessyxo") && price("cognac", "hennessyxo") < price("cognac", "louis13"));
        assertTrue(price("champagne", null) < price("champagne", "dom"));
        assertTrue(price("cognac", null) < price("cognac", "remyxo") && price("champagnetower", null) <= price("cognac", "louis13"));
        assertEquals("share", CAT.drink("scorpion").look().effect());
        assertEquals("tiki", CAT.drink("scorpion").glass());
        assertEquals("snifter", CAT.drink("cognac").glass());
    }

    private static int price(String drink, String variant) {
        JjanCatalog.Drink d = CAT.drink(drink);
        return d.look(d.variant(variant)).price();
    }

    @Test
    void refillCostsOnlyWhatWasDrunk() {
        assertEquals(0, JjanRules.refillPrice(0, 0));
        assertEquals(1, JjanRules.refillPrice(1, 0.9), "공짜가 아닌 술은 조금만 채워도 하나");
        assertEquals(8, JjanRules.refillPrice(8, 0));
        assertEquals(4, JjanRules.refillPrice(8, 0.5));
        assertEquals(3, JjanRules.refillPrice(8, 1 - JjanRules.SIP));
        assertEquals(1, JjanRules.refillPrice(3, 1 - JjanRules.SIP), "맥주 한 모금");
        assertEquals(26, JjanRules.refillPrice(26, 0));
    }

    @Test
    void winterCategoryAndCounts() {
        assertTrue(CAT.categories().stream().anyMatch(c -> c.id().equals("winter")));
        assertEquals(3, CAT.drinksIn("winter").size());
        assertEquals("tankard", CAT.drink("eggnog").glass(), "나무 잔을 쓰는 술이 생겼다");
        assertEquals(97, CAT.drinks().size());
        assertEquals("cocktail", CAT.drink("midorisour").category(), "미도리 사워");
        for (JjanCatalog.Drink d : CAT.drinks()) {
            assertNotNull(CAT.anjuFor(d), d.id() + ": 곁들이는 안주");
            for (JjanCatalog.Variant v : d.variants()) {
                assertTrue(JjanCatalog.EFFECTS.contains(v.look().effect()));
                assertEquals(d.look().effect(), v.look().effect(), d.id() + "/" + v.id() + ": 상품을 바꿔도 동작은 같다");
            }
        }
    }

    @Test
    void variantsCanSwitchToBlender() {
        assertEquals("blend", CAT.drink("margarita").variant("frozen").look().pour().get(0).prep());
        assertEquals("shake", CAT.drink("margarita").look().pour().get(0).prep());
        JjanCatalog.Step strawberry = CAT.drink("daiquiri").variant("strawberry").look().pour().get(0);
        assertEquals("blend", strawberry.prep());
        assertEquals(4, strawberry.build().size(), "딸기까지 넣는다");
    }
}
