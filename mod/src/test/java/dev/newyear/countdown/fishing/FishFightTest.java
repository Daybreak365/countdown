package dev.newyear.countdown.fishing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.newyear.countdown.fishing.FishFight.Result;
import dev.newyear.countdown.fishing.FishRules.Kind;
import dev.newyear.countdown.fishing.FishRules.Rod;
import dev.newyear.countdown.fishing.FishRules.Water;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class FishFightTest {
    /** 사람 흉내: 물고기의 움직임을 delay 틱 늦게 알아채고, 눕히는 쪽을 miss 확률로 틀리거나 잊는다. */
    private static final class Hand {
        final int delay;
        final double miss;
        final SplittableRandom r;
        final int[] seen = new int[64];
        int lean, last, late;

        Hand(int delay, double miss, SplittableRandom r) {
            this.delay = delay;
            this.miss = miss;
            this.r = r;
        }

        Result play(FishFight f) {
            for (int t = 0; t < 4000 && f.result() == Result.GOING; t++) {
                seen[t & 63] = f.running() ? 2 + f.dir() : 0;
                int s = t < delay + late ? 0 : seen[t - delay - late & 63];
                if (s != last) {
                    last = s;
                    late = r.nextDouble() < miss ? 5 : 0;
                    lean = s == 0 || s == 2 || r.nextDouble() < miss ? 0 : -(s - 2);
                }
                f.tick(s == 0, lean);
            }
            return f.result();
        }
    }

    private static double landed(float power, Rod rod, int delay, double miss, int n) {
        SplittableRandom r = new SplittableRandom(7);
        int ok = 0;
        for (int i = 0; i < n; i++) if (new Hand(delay, miss, r).play(new FishFight(r.nextLong(), power, rod, false)) == Result.LANDED) ok++;
        return ok / (double) n;
    }

    @Test
    void sameSeedAndInputGiveTheSameFight() {
        SplittableRandom r = new SplittableRandom(3);
        for (int i = 0; i < 300; i++) {
            long seed = r.nextLong();
            float power = 0.2f + 0.75f * (float) r.nextDouble();
            FishFight a = new FishFight(seed, power, Rod.STURDY, i % 2 == 0), b = new FishFight(seed, power, Rod.STURDY, i % 2 == 0);
            for (int t = 0; t < 2000 && a.result() == Result.GOING; t++) {
                boolean reel = r.nextInt(3) > 0;
                int lean = r.nextInt(3) - 1;
                assertEquals(a.tick(reel, lean), b.tick(reel, lean));
                assertEquals(a.dist(), b.dist());
                assertEquals(a.tension(), b.tension());
            }
        }
    }

    /** 손을 놓고 있으면 놓치고, 힘센 물고기를 무작정 감으면 줄이 끊어진다. */
    @Test
    void mindlessPlayLosesStrongFish() {
        SplittableRandom r = new SplittableRandom(4);
        int snapped = 0;
        for (int i = 0; i < 400; i++) {
            FishFight idle = new FishFight(r.nextLong(), 0.7f, Rod.WINTER, false), pull = new FishFight(r.nextLong(), 0.85f, Rod.WINTER, false);
            while (idle.result() == Result.GOING) idle.tick(false, 0);
            while (pull.result() == Result.GOING) pull.tick(true, 0);
            assertNotEquals(Result.LANDED, idle.result());
            if (pull.result() == Result.SNAPPED) snapped++;
        }
        assertTrue(snapped > 340, "끊어짐 " + snapped + "/400");
    }

    @Test
    void ordinaryPlayLandsAlmostEverything() {
        assertTrue(landed(0.25f, Rod.WINTER, 7, 0.2, 2000) > 0.97, "흔함");
        assertTrue(landed(0.63f, Rod.WINTER, 7, 0.2, 2000) > 0.9, "보통");
        assertTrue(landed(0.73f, Rod.WINTER, 7, 0.2, 2000) > 0.8, "귀함");
        assertTrue(landed(0.93f, Rod.MASTER, 5, 0.1, 2000) > 0.6, "전설");
    }

    /** 착실한 낚시 = 시간당 2,000 ~ 3,900칩 (소원 열 번 안팎). 던지고 거두는 데 드는 시간까지 넣어 셈한다. */
    @Test
    void steadyFishingEarnsTheIntendedWage() {
        double slow = wage(Rod.WINTER, 9, 0.35, 90), good = wage(Rod.STURDY, 6, 0.08, 74);
        System.out.printf("낚시 시간당 벌이: 서툰 사람 %.0f칩, 능숙한 사람 %.0f칩%n", slow, good);
        assertTrue(slow > 1700 && slow < 3000, "서툰 " + slow);
        assertTrue(good > 2700 && good < 4300, "능숙한 " + good);
        assertTrue(good > slow);
    }

    /** idle 은 한 마리마다 힘을 모으고, 찌가 날고, 물고기를 받아 드는 데 쓰는 틱. 어판장을 오가고 쉬는 데 시간의 2할을 쓴다. */
    private static double wage(Rod rod, int delay, double miss, int idle) {
        SplittableRandom r = new SplittableRandom(11);
        long chips = 0, ticks = 0;
        for (int i = 0; i < 20_000; i++) {
            Water w = new Water(FishRules.Place.FRESH, i % 2 == 0, 3, 49, i % 7 == 0);
            ticks += idle + FishRules.pickWait(w, r) + delay;
            if (r.nextDouble() < miss * 0.35) ticks += 80;   // 너무 일찍 채거나 늦어서 다시 기다린다
            Kind k = FishRules.pickKind(w, r);
            FishFight f = new FishFight(r.nextLong(), k.power, rod, delay <= FishRules.PERFECT);
            Result got = new Hand(delay, miss, r).play(f);
            ticks += f.ticks();
            if (got == Result.LANDED) chips += FishRules.value(k, FishRules.pickLength(k, r));
        }
        return 0.8 * chips / (ticks / 72000.0);
    }
}
