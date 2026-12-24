package dev.newyear.countdown.jjan;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 안주와 술이 채우는 배고픔. */
class JjanFoodTest {
    private static final JjanCatalog CAT = JjanCatalog.load();

    @Test
    void everyDishAndDrinkFills() {
        for (JjanCatalog.Anju a : CAT.anju()) {
            assertTrue(JjanFood.ANJU.containsKey(a.id()), a.id() + ": 값이 정해져 있다");
            double f = JjanFood.bite(a.id()).food();
            assertTrue(f >= 1 && f <= 4 && f == Math.rint(f), a.id());
            float sat = JjanFood.bite(a.id()).saturation();
            assertTrue(sat >= 0.6f && sat <= 1.2f, a.id() + ": 포만감도 빵 이상, 황금 당근 이하");
        }
        for (JjanCatalog.Drink d : CAT.drinks()) {
            assertTrue(JjanFood.CATEGORY.containsKey(d.category()), d.category());
            int g = JjanFood.glass(d.id(), d.category());
            assertTrue(g >= 1 && g <= 6, d.id());
        }
        for (String id : JjanFood.DRINK.keySet()) assertNotNull(CAT.drink(id), id + ": 있는 술이다");
        for (String id : JjanFood.ANJU.keySet()) assertTrue(CAT.anju().stream().anyMatch(a -> a.id().equals(id)), id);
    }

    @Test
    void heartyOnesFillMore() {
        assertTrue(JjanFood.bite("chicken").food() > JjanFood.bite("tteokbokki").food());
        assertTrue(JjanFood.bite("tteokbokki").food() > JjanFood.bite("peanuts").food());
        assertTrue(JjanFood.glass("makgeolli", "korean") > JjanFood.glass("lager", "beer"));
        assertTrue(JjanFood.glass("lager", "beer") > JjanFood.glass("soju", "korean"));
    }

    @Test
    void sipsAddUpToOneGlass() {
        for (int glass = 1; glass <= 6; glass++) {
            double[] belly = new double[1];
            double fill = 1;
            int sum = 0;
            while (!JjanRules.isEmpty(fill)) {
                double after = JjanRules.afterSip(fill, false);
                sum += JjanFood.swallow(belly, glass * (fill - after));
                fill = after;
            }
            assertEquals(glass, sum, "나눠 마셔도 한 잔 값 그대로");
        }
        double[] belly = new double[1];
        assertEquals(0, JjanFood.swallow(belly, 0));
        assertEquals(0, JjanFood.swallow(belly, Double.NaN));
    }
}
