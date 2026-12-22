package dev.newyear.countdown.gacha;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** 가챠를 돌려 칩을 불릴 수 없어야 한다. */
class GachaRulesTest {
    private static double mean(int[] chips, int[] weight) {
        double sum = 0, w = 0;
        for (int i = 0; i < chips.length; i++) {
            sum += (double) chips[i] * weight[i];
            w += weight[i];
        }
        return sum / w;
    }

    @Test
    void capsulesReturnLessThanHalf() throws Exception {
        int[] env = new int[GachaRules.WON.length];
        for (int i = 0; i < env.length; i++) env[i] = GachaRules.envelopeChips(i);
        // 굿즈 가중치는 아이템 등록 줄에서 읽는다
        String src = Files.readString(Path.of("src/main/java/dev/newyear/countdown/gacha/Souvenirs.java"));
        int total = 0, pouch = 0, envelope = 0;
        Matcher m = Pattern.compile("= add\\(\"(\\w+)\".*?, (\\d+)\\);", Pattern.DOTALL).matcher(src);
        while (m.find()) {
            int w = Integer.parseInt(m.group(2));
            total += w;
            if (m.group(1).equals("lucky_pouch")) pouch = w;
            if (m.group(1).equals("red_envelope")) envelope = w;
        }
        assertTrue(pouch > 0 && envelope > 0 && total > 100, total + " " + pouch + " " + envelope);
        // 복주머니의 다이아몬드(평균 1.5개 5%)와 금 조각(평균 6.5개 30%)도 칩으로 바꿀 수 있다
        double loot = 0.05 * 1.5 * 200 + 0.30 * 6.5 / 9 * 25;
        double back = (pouch * (mean(GachaRules.POUCH_CHIPS, GachaRules.POUCH_WEIGHT) + loot) + envelope * mean(env, GachaRules.WON_WEIGHT)) / total;
        assertTrue(back > GachaRules.PRICE * 0.3 && back < GachaRules.PRICE * 0.5, "돌려받는 칩 " + back);
    }

    @Test
    void everyPrizeComesUp() {
        Random r = new Random(7);
        double pouch = 0, env = 0;
        boolean[] seen = new boolean[GachaRules.WON.length];
        for (int i = 0; i < 200_000; i++) {
            pouch += GachaRules.pickPouch(r);
            int k = GachaRules.pickEnvelope(r);
            seen[k] = true;
            env += GachaRules.envelopeChips(k);
        }
        for (boolean b : seen) assertTrue(b);
        assertEquals(65.5, pouch / 200_000, 2);
        assertEquals(278, env / 200_000, 8);
    }
}
