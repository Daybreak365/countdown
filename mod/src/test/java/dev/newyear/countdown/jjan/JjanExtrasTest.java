package dev.newyear.countdown.jjan;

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
        // 위층부터 차고, 위층이 다 차 갈 무렵 넘쳐 아래층이 차기 시작한다
        for (int lv = 0; lv < JjanTower.LEVELS; lv++) {
            double last = 0;
            for (double t = 0; t <= JjanTower.SECONDS; t += 0.05) {
                double f = JjanTower.levelFill(lv, t);
                assertTrue(f >= last - 1e-12, "층 " + lv + " 잔량은 줄지 않는다");
                last = f;
            }
            assertEquals(1, JjanTower.levelFill(lv, JjanTower.POUR1), 1e-9, "다 붓기 전에 모든 층이 찬다");
            if (lv > 0) {
                double startBelow = firstAbove(lv, 0.001);
                assertTrue(JjanTower.levelFill(lv - 1, startBelow) > 0.8, "층 " + lv + ": 위층이 거의 찼을 때 넘친다");
                assertTrue(JjanTower.overflowing(lv - 1, startBelow + 0.1));
            }
        }
        assertFalse(JjanTower.overflowing(JjanTower.LEVELS - 1, 3), "맨 아래층은 넘쳐 흐를 곳이 없다");
        // 앉은 자리 잔은 탑이 다 찬 뒤에 차고, 탑은 다 나눠 준 뒤에 사라진다
        assertEquals(0, JjanTower.seatFill(JjanTower.SERVE0), 1e-12);
        assertEquals(1, JjanTower.seatFill(JjanTower.SERVE1), 1e-12);
        assertTrue(JjanTower.SERVE1 < JjanTower.SECONDS);
        for (int lv = 0; lv < JjanTower.LEVELS; lv++) {
            assertEquals(1, JjanTower.appear(lv, 2.0), 1e-9);
            assertEquals(0, JjanTower.appear(lv, JjanTower.SECONDS), 1e-9, "끝나면 탑은 없다");
        }
    }

    private static double firstAbove(int level, double v) {
        for (double t = 0; t <= JjanTower.SECONDS; t += 0.01) if (JjanTower.levelFill(level, t) > v) return t;
        return Double.NaN;
    }

    @Test
    void towerGlassesFormACenteredSquarePyramid() {
        for (int lv = 0; lv < JjanTower.LEVELS; lv++) {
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
        double[] top = JjanTower.spot(0, 0, 10);
        assertArrayEquals(new double[]{0, 0}, top, 1e-12);
        assertArrayEquals(new double[]{-5, -5}, JjanTower.spot(1, 0, 10), 1e-12);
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
    void premiumDrinksCostChipsAndRestAreFree() {
        assertEquals(500, CAT.drink("champagnetower").look().price());
        assertTrue(CAT.drink("cognac").look().price() > 0);
        assertTrue(CAT.drink("cognac").variant("louis13").look().price() > CAT.drink("cognac").look().price(), "루이 13세가 더 비싸다");
        assertTrue(CAT.drink("neat").variant("royalsalute21").look().price() > 0);
        assertEquals(0, CAT.drink("neat").look().price(), "기본 스트레이트는 공짜");
        assertEquals(0, CAT.drink("soju").look().price());
        assertEquals("share", CAT.drink("scorpion").look().effect());
        assertEquals("tiki", CAT.drink("scorpion").glass());
        assertEquals("snifter", CAT.drink("cognac").glass());
    }

    @Test
    void winterCategoryAndCounts() {
        assertTrue(CAT.categories().stream().anyMatch(c -> c.id().equals("winter")));
        assertEquals(5, CAT.drinksIn("winter").size());
        assertEquals("tankard", CAT.drink("eggnog").glass(), "나무 잔을 쓰는 술이 생겼다");
        assertEquals(98, CAT.drinks().size());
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
