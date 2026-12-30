package dev.newyear.countdown.jjan;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 짠 도메인 규칙: 카탈로그 수량·제공량, 한 모금·원샷, 취기, 짠 세기. 명세(MINECRAFT_PORT_SPEC)의 검증 수치를 그대로 쓴다. */
class JjanRulesTest {
    private static final JjanCatalog CAT = JjanCatalog.load();

    private static int capacity(String drink, String glass) {
        return CAT.glass(glass).capacity(CAT.drink(drink).look().fill());
    }

    @Test
    void catalogCounts() {
        assertEquals(97, CAT.drinks().size());
        assertEquals(8, CAT.categories().size());
        assertEquals(24, CAT.publicGlasses().size());
        assertEquals(25, CAT.glasses().size());
        assertTrue(CAT.glass("dropshot").hidden());
        assertFalse(CAT.phrases().isEmpty());
        int inCategories = 0;
        for (JjanCatalog.Category c : CAT.categories()) inCategories += CAT.drinksIn(c.id()).size();
        assertEquals(97, inCategories, "모든 술이 분류 하나에 들어 있다");
        for (JjanCatalog.Drink d : CAT.drinks()) {
            JjanCatalog.Glass g = CAT.glass(d.glass());
            assertNotNull(g, d.id() + " 의 추천 잔");
            assertFalse(g.hidden(), d.id() + " 의 추천 잔은 메뉴에 보이는 잔");
            assertEquals(d, CAT.drinks().get(d.index()));
            for (JjanCatalog.Variant v : d.variants()) assertEquals(v, d.variants().get(v.index()));
        }
        for (JjanCatalog.Glass g : CAT.glasses()) {
            assertEquals(g, CAT.glasses().get(g.index()));
            assertTrue(g.voxels().length > 0 && g.voxels().length % 4 == 0);
            assertTrue(g.contactR() > 0);
        }
    }

    @Test
    void servingCapacitiesMatchTheOriginal() {
        assertEquals(264, capacity("lager", "pint"));
        assertEquals(52, capacity("soju", "soju"));
        assertEquals(104, capacity("red", "wine"));
        assertEquals(228, capacity("makgeolli", "bowl"));
        assertEquals(224, capacity("highball", "highball"));
        assertEquals(208, capacity("cola", "highball"));
        assertEquals(5.0, CAT.drink("lager").look().abv());
        assertEquals(16.5, CAT.drink("soju").look().abv());
        assertEquals(0.0, CAT.drink("cola").look().abv());
    }

    @Test
    void stageEffectTimeLeft() {
        assertEquals(0, JjanRules.stage(Double.NaN), "이상한 값은 말짱");
        assertEquals(0, JjanRules.stageSecondsLeft(0.05, 0.05));
        // 깨는 중: 목표가 단계 바닥까지 초당 0.0035
        assertEquals((0.5 - 0.3) / 0.0035, JjanRules.stageSecondsLeft(0.5, 0.5), 1e-9);
        assertEquals((1.6 - 0.8) / 0.0035, JjanRules.stageSecondsLeft(1.6, 1.6), 1e-9);
        // 오르는 중: 다음 단계까지 초당 0.06
        assertEquals((0.3 - 0.2) / 0.06, JjanRules.stageSecondsLeft(0.2, 1.0), 1e-9);
        // 목표가 이미 아래: 표시값이 초당 0.12 로 내려간다
        assertEquals((0.6 - 0.55) / 0.12, JjanRules.stageSecondsLeft(0.6, 0.2), 1e-9);
    }

    @Test
    void stageEffectTimeMatchesTheTicks() {
        // 서버처럼 20분의 1초씩 깨고 따라가게 돌려서, 단계가 실제로 바뀌는 때와 남은 시간 계산이 1초 안으로 맞는지
        double[][] starts = {{0.7, 0.7}, {1.6, 1.6}, {0.2, 1.2}, {0.35, 0.5}, {0.9, 0.2}};
        for (double[] st : starts) {
            double d = st[0], t = st[1];
            int stage = JjanRules.stage(d);
            double predicted = JjanRules.stageSecondsLeft(d, t), elapsed = 0;
            while (JjanRules.stage(d) == stage && elapsed < 1000) {
                t = JjanRules.decay(t, 0.05);
                d = JjanRules.approachDisplayed(d, t, 0.05);
                elapsed += 0.05;
            }
            assertEquals(predicted, elapsed, 1.0, "표시 " + st[0] + ", 목표 " + st[1]);
        }
    }

    @Test
    void faustSinksCassisUnderTwoRums() {
        // 151 럼 → 화이트 럼 → 카시스가 바닥으로 가라앉는다 (데킬라 선라이즈의 그레나딘처럼). 가장 독한 술
        JjanCatalog.Drink d = CAT.drink("faust");
        assertNotNull(d);
        assertEquals("cocktail", d.category());
        assertEquals("rocks", d.glass());
        java.util.List<JjanCatalog.Step> pour = d.look().pour();
        assertEquals(3, pour.size());
        assertEquals(0.4, pour.get(0).to(), 1e-9);
        assertEquals(0.8, pour.get(1).to(), 1e-9);
        assertTrue(pour.get(2).sink(), "카시스는 가라앉는다");
        assertFalse(pour.get(0).sink() || pour.get(1).sink());
        assertEquals(49.0, d.look().abv());
        for (JjanCatalog.Drink o : CAT.drinks()) assertTrue(o.look().abv() <= d.look().abv(), o.id());
    }

    @Test
    void sipSequenceEmptiesInThree() {
        double f = 1.0;
        f = JjanRules.afterSip(f, false);
        assertEquals(0.66, f, 1e-9);
        f = JjanRules.afterSip(f, false);
        assertEquals(0.32, f, 1e-9);
        f = JjanRules.afterSip(f, false);
        assertEquals(0.0, f, 1e-9);
        assertTrue(JjanRules.isEmpty(f));
        assertFalse(JjanRules.isEmpty(0.32));
    }

    @Test
    void shotRule() {
        assertTrue(JjanRules.sipEmpties(false, "soju"));
        assertTrue(JjanRules.sipEmpties(false, "shot"));
        assertTrue(JjanRules.sipEmpties(true, "pint"));
        assertFalse(JjanRules.sipEmpties(false, "pint"));
        assertEquals(0.0, JjanRules.afterSip(1.0, true));
        assertEquals(0.0, JjanRules.afterSip(0.5, true));
    }

    @Test
    void lagerFirstSip() {
        int cap = capacity("lager", "pint");
        double ml = JjanRules.consumedMl(1.0, JjanRules.afterSip(1.0, false), cap);
        assertEquals(89.76, ml, 1e-6);
        double alcohol = JjanRules.alcoholMl(ml, 5);
        assertEquals(4.488, alcohol, 1e-6);
        assertEquals(0.0748, JjanRules.addIntox(0, alcohol), 1e-6);
    }

    @Test
    void softDrinksAndRefillsAddNothing() {
        double ml = JjanRules.consumedMl(1.0, 0.0, capacity("cola", "highball"));
        assertEquals(0.0, JjanRules.addIntox(0.3, JjanRules.alcoholMl(ml, 0)) - 0.3, 1e-12);
        assertEquals(0.0, JjanRules.consumedMl(0.2, 1.0, 264), "채우기는 마신 양이 아니다");
    }

    @Test
    void intoxCapDecayAndDisplay() {
        assertEquals(JjanRules.INTOX_MAX, JjanRules.addIntox(1.5, 1000));
        assertEquals(1.0 - 0.0035 * 60, JjanRules.decay(1.0, 60), 1e-9);
        assertEquals(0.0, JjanRules.decay(0.1, 100000));
        assertEquals(0.7, JjanRules.decay(0.7, -500), "시계가 뒤로 가면 깎지 않는다");
        assertEquals(0.06, JjanRules.approachDisplayed(0, 1, 1), 1e-9);
        assertEquals(0.88, JjanRules.approachDisplayed(1, 0, 1), 1e-9);
        assertEquals(0.5, JjanRules.approachDisplayed(0.49, 0.5, 1), 1e-9);
        assertEquals(0.5, JjanRules.approachDisplayed(0.55, 0.5, 1), 1e-9);
    }

    @Test
    void nauseaFollowsIntox() {
        assertEquals(0.0, JjanRules.nausea(0.0, false));
        assertEquals(0.0, JjanRules.nausea(0.1, false));
        assertEquals(1.0, JjanRules.nausea(1.4, false), 1e-9);
        assertEquals(1.0, JjanRules.nausea(2.0, false), 1e-9);
        double prev = 0;
        for (double d = 0.15; d <= 1.4; d += 0.05) {
            double n = JjanRules.nausea(d, false);
            assertTrue(n > prev, "more drunk, more dizzy: " + d);
            assertEquals(n * 0.4, JjanRules.nausea(d, true), 1e-9);
            prev = n;
        }
    }

    @Test
    void heldGlassWobblesOnlyWhenDrunk() {
        assertArrayEquals(new double[]{0, 0}, JjanRules.heldWobble(3.7, 0, false), 1e-12);
        double max = 0;
        for (double t = 0; t < 10; t += 0.01) {
            double[] w = JjanRules.heldWobble(t, 1.0, false);
            max = Math.max(max, Math.hypot(w[0], w[1]));
            double[] r = JjanRules.heldWobble(t, 1.0, true);
            assertEquals(w[0] * 0.4, r[0], 1e-12);
        }
        assertTrue(max > 5 * JjanRules.CM && max < 12 * JjanRules.CM, "원작: 많이 취하면 손끝이 몇 cm 흔들린다");
        assertArrayEquals(JjanRules.heldWobble(1.2, 1.4, false), JjanRules.heldWobble(1.2, 5.0, false), 1e-12, "1.4 에서 더 커지지 않는다");
    }

    @Test
    void stages() {
        assertEquals(0, JjanRules.stage(0.0));
        assertEquals(0, JjanRules.stage(0.0999));
        assertEquals(1, JjanRules.stage(0.1));
        assertEquals(2, JjanRules.stage(0.3));
        assertEquals(3, JjanRules.stage(0.55));
        assertEquals(4, JjanRules.stage(0.8));
        assertEquals(4, JjanRules.stage(1.6));
        assertEquals(5, JjanRules.STAGE_KEYS.length);
    }

    @Test
    void clinkStrength() {
        // 원작 strengthOf: (속도 − 6cm/s) / 170cm/s, 0.05..1
        assertEquals(0.05, JjanRules.clinkStrength(JjanRules.CLINK_MIN_SPEED), 1e-9);
        assertEquals((100 - 6) / 170.0, JjanRules.clinkStrength(100 * JjanRules.CM), 1e-9);
        assertEquals(1.0, JjanRules.clinkStrength(400 * JjanRules.CM));
        assertTrue(JjanRules.SOUND_COOLDOWN < JjanRules.COUNT_COOLDOWN);
        assertTrue(JjanRules.SOUND_REARM_GAP < JjanRules.COUNT_REARM_GAP);
    }

    @Test
    void durations() {
        assertEquals(31, JjanRules.sipTicks());
        assertEquals(51, JjanRules.chugTicks(1.0));
        assertTrue(JjanRules.chugTicks(0.3) < JjanRules.chugTicks(1.0));
    }

    @Test
    void 만취에서_더_마셔야만_쓰러질_수_있다() {
        double soju = JjanRules.alcoholMl(50, 17);
        assertEquals(0, JjanRules.blackoutChance(0, soju));
        assertEquals(0, JjanRules.blackoutChance(0.79, 100), "만취 전에는 아무리 마셔도 괜찮다");
        assertEquals(0, JjanRules.blackoutChance(JjanRules.INTOX_MAX, 0), "물·숙취 음료는 괜찮다");
        assertEquals(0.19, JjanRules.blackoutChance(0.8, soju), 0.01);
        assertEquals(JjanRules.blackoutChance(0.8, soju), JjanRules.blackoutChance(1.6, soju), "만취 안에서는 똑같다");
        assertTrue(JjanRules.blackoutChance(1, 18) > JjanRules.blackoutChance(1, soju) && JjanRules.blackoutChance(1, 1000) <= 1);
        // 반씩 두 번 = 한 번에
        double half = JjanRules.blackoutChance(1, soju / 2);
        assertEquals(JjanRules.blackoutChance(1, soju), 1 - (1 - half) * (1 - half), 1e-12);
        assertEquals(0, JjanRules.blackoutChance(Double.NaN, soju), "이상한 값은 말짱");
        assertEquals(0, JjanRules.blackoutChance(1, Double.NaN));
    }
}
