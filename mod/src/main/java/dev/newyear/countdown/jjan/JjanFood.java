package dev.newyear.countdown.jjan;

import java.util.Map;

/**
 * 짠: 안주와 술이 채우는 배고픔 (바닐라 수치, 20 = 가득). 안주는 한 입마다, 술은 한 잔을 다 비웠을 때의 값이고 마신 만큼만 찬다.
 * 든든한 것일수록 많이 찬다: 치킨·꼬치·컵라면 > 떡볶이·두부김치 > 땅콩·과일, 막걸리·에그노그 > 맥주 > 와인·칵테일 > 독한 술.
 */
public final class JjanFood {
    /** food = 한 입(한 잔)이 채우는 배고픔, saturation = 포만감 배율 (바닐라 음식과 같은 뜻: 빵 0.6, 스테이크 0.8, 황금 당근 1.2). 포만감은 배고픔 × 배율 × 2 만큼 찬다. */
    public record Fill(double food, float saturation) {}

    static final Map<String, Fill> ANJU = Map.ofEntries(
            Map.entry("chicken", new Fill(3, 1.2f)),
            Map.entry("yakitori", new Fill(3, 1.2f)),
            Map.entry("cupramen", new Fill(3, 1f)),
            Map.entry("pajeon", new Fill(3, 1f)),
            Map.entry("tteokbokki", new Fill(2, 1f)),
            Map.entry("dubu", new Fill(2, 1.2f)),
            Map.entry("odeng", new Fill(2, 1f)),
            Map.entry("eggroll", new Fill(2, 1f)),
            Map.entry("cheese", new Fill(2, 1f)),
            Map.entry("nogari", new Fill(2, 0.8f)),
            Map.entry("fries", new Fill(1, 0.8f)),
            Map.entry("nachos", new Fill(1, 0.8f)),
            Map.entry("peanuts", new Fill(1, 1f)),
            Map.entry("fruit", new Fill(1, 0.6f)));

    /** 분류마다 한 잔에. */
    static final Map<String, Integer> CATEGORY = Map.of(
            "beer", 3, "wine", 2, "whisky", 1, "cocktail", 2, "korean", 1, "bomb", 3, "soft", 2, "winter", 3);

    /** 분류와 다른 것: 곡물·우유·달걀이 든 것은 든든하고, 물에 가까운 것은 조금만. */
    static final Map<String, Integer> DRINK = Map.ofEntries(
            Map.entry("stout", 4), Map.entry("wheat", 4),
            Map.entry("vinchaud", 3), Map.entry("sangria", 3),
            Map.entry("irish", 4), Map.entry("hottoddy", 2), Map.entry("highball", 2),
            Map.entry("pinacolada", 4), Map.entry("whiterussian", 4), Map.entry("espressomartini", 3), Map.entry("scorpion", 4),
            Map.entry("tequila", 1), Map.entry("sambuca", 1), Map.entry("faust", 1),
            Map.entry("makgeolli", 5), Map.entry("dongdongju", 5), Map.entry("maksa", 5),
            Map.entry("osipseju", 1), Map.entry("roulette", 1),
            Map.entry("cocoa", 5), Map.entry("bananamilk", 5), Map.entry("bubbletea", 5), Map.entry("sikhye", 4), Map.entry("ssanghwa", 4),
            Map.entry("yuja", 3), Map.entry("honeywater", 3), Map.entry("eggplant", 3), Map.entry("sujeonggwa", 3),
            Map.entry("tea", 1), Map.entry("greentea", 1), Map.entry("coffee", 1), Map.entry("iceame", 1), Map.entry("hutgae", 1), Map.entry("remedy", 1),
            Map.entry("eggnog", 6), Map.entry("hotbutteredrum", 4), Map.entry("champagnetower", 2));


    private JjanFood() {}

    /** 안주 한 입. */
    public static Fill bite(String anju) {
        return ANJU.getOrDefault(anju, new Fill(1, 0.8f));
    }

    /** 한 잔을 다 마셨을 때. */
    public static int glass(String drink, String category) {
        Integer own = DRINK.get(drink);
        return own != null ? own : CATEGORY.getOrDefault(category, 1);
    }

    /** 술의 포만감 배율: 든든한 것(한 잔에 4 이상)은 스테이크, 나머지는 빵만큼. */
    static float drinkSaturation(int glass) {
        return glass >= 4 ? 0.8f : 0.6f;
    }

    /**
     * 배고픔은 정수로만 차므로 한 모금의 우수리는 모아 둔다. belly = {지금까지의 우수리}, 돌려주는 값 = 이번에 채울 만큼.
     */
    static int swallow(double[] belly, double amount) {
        if (!(amount > 0)) return 0;
        belly[0] += amount;
        int whole = (int) Math.floor(belly[0] + 1e-6);
        belly[0] = Math.max(0, belly[0] - whole);
        return whole;
    }
}
