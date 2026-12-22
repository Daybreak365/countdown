package dev.newyear.countdown.fishing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.newyear.countdown.fishing.FishFight.Move;
import dev.newyear.countdown.fishing.FishFight.Result;
import dev.newyear.countdown.fishing.FishRules.Kind;
import dev.newyear.countdown.fishing.FishRules.Water;
import java.util.LinkedList;
import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;

class FishFightTest {
    /**
     * 사람 흉내: 물고기의 움직임을 delay 틱, 바늘을 그 절반만큼 늦게 알아채고, 눈으로 보고 손이 움직이기까지 REACT 틱이 더 걸린다 (바늘을 보고 0.2 ~ 0.3초). 바늘이 0.52 쯤일 때 당기되 jitter 만큼 어긋나고, miss 확률로 달아나는 것을
     * 더 늦게 본다. track 이 클수록 끌려가는 시점을 마우스로 잘 따라 버틴다.
     */
    private record Skill(int delay, double jitter, double miss, double track, int idle) {}

    private static final int REACT = 2;
    private static final Skill CLUMSY = new Skill(9, 0.17, 0.30, 0.35, 95), USUAL = new Skill(7, 0.11, 0.15, 0.6, 85), SKILLED = new Skill(5, 0.06, 0.05, 0.85, 75);

    private static Result play(FishFight f, Skill k, SplittableRandom r) {
        float[] seen = new float[8];
        int eye = k.delay / 2 + REACT, last = -9, late = 0, since = 0;
        double aim = aim(k, r), yaw = 0, pitch = 0, speed = 0, give = 0;
        Move was = Move.CALM;
        for (int t = 0; t < 6000 && f.result() == Result.GOING; t++) {
            Move m = f.move();
            if (m != was) {
                yaw = pitch = speed = give = 0;
                late = r.nextDouble() < k.miss ? 6 : 0;
                was = m;
                since = 0;
            }
            since++;
            seen[t & 7] = f.tension();
            float see = t < eye ? 0.5f : seen[t - eye & 7];
            boolean knows = since > k.delay + late + REACT, still = m == Move.CALM ? knows || since > 3 : !knows, pull = still && see < aim && t - last > eye;
            if (pull) {
                last = t;
                aim = aim(k, r);
            }
            double o = f.along((float) yaw, (float) pitch), drag = f.drag((float) o);
            if (m != Move.CALM && m != Move.JUMP && knows) {
                give = see > 0.86 ? Math.min(26, give + 3 * k.track) : give * 0.93;   // 줄이 붉어지면 조금 내준다
                double want = drag + (o - give) * 0.35;
                speed += (want * (1 + r.nextGaussian() * (1 - k.track) * 0.8) - speed) * (0.25 + 0.5 * k.track);
                speed = Math.max(-14, Math.min(14, speed));
            } else speed = 0;
            double moved = drag - speed;
            switch (m) {
                case LEFT -> yaw -= moved;
                case RIGHT -> yaw += moved;
                case DIVE -> pitch += moved;
                default -> {
                }
            }
            f.tick(pull, (int) Math.round(yaw), (int) Math.round(pitch));
        }
        return f.result();
    }

    private static double aim(Skill k, SplittableRandom r) {
        return Math.max(0.16, Math.min(0.95, 0.52 + r.nextGaussian() * k.jitter));
    }

    private static double landed(float power, Skill k) {
        SplittableRandom r = new SplittableRandom(7);
        int ok = 0, n = 2000;
        for (int i = 0; i < n; i++) if (play(new FishFight(r.nextLong(), power, i % 3 == 0), k, r) == Result.LANDED) ok++;
        return ok / (double) n;
    }

    @Test
    void sameSeedAndInputGiveTheSameFight() {
        SplittableRandom r = new SplittableRandom(3);
        for (int i = 0; i < 300; i++) {
            long seed = r.nextLong();
            float power = 0.2f + 0.75f * (float) r.nextDouble();
            FishFight a = new FishFight(seed, power, i % 2 == 0), b = new FishFight(seed, power, i % 2 == 0);
            for (int t = 0; t < 2000 && a.result() == Result.GOING; t++) {
                boolean pull = r.nextInt(9) == 0;
                int yaw = r.nextInt(61) - 30, pitch = r.nextInt(61) - 30;
                assertEquals(a.tick(pull, yaw, pitch), b.tick(pull, yaw, pitch));
                assertEquals(a.dist(), b.dist());
                assertEquals(a.tension(), b.tension());
            }
        }
    }

    /** 생각 없이 하면 놓친다: 가만히 있기, 마구 누르기, 박자만 맞추고 버티지 않기. */
    @Test
    void mindlessPlayLoses() {
        SplittableRandom r = new SplittableRandom(4);
        int steady = 0;
        for (int i = 0; i < 400; i++) {
            FishFight idle = new FishFight(r.nextLong(), 0.3f, false), mash = new FishFight(r.nextLong(), 0.3f, false), beat = new FishFight(r.nextLong(), 0.64f, false);
            while (idle.result() == Result.GOING) idle.tick(false, 0, 0);
            for (int t = 0; mash.result() == Result.GOING; t++) mash.tick(t % 3 == 0, 0, 0);
            double o = 0;
            Move was = Move.CALM;
            for (int t = 0; beat.result() == Result.GOING; t++) {
                if (beat.move() != was) o = 0;
                was = beat.move();
                o += beat.drag((float) o);
                beat.tick(t % 10 == 0, was == Move.LEFT ? (int) -o : (int) o, (int) o);
            }
            assertNotEquals(Result.LANDED, idle.result());
            assertNotEquals(Result.LANDED, mash.result());
            if (beat.result() == Result.LANDED) steady++;
        }
        assertTrue(steady < 100, "박자만 맞춰 낚음 " + steady + "/400");
    }

    /** 줄이 붉어진 것을 보고(0.25초) 손을 떼도 늦지 않다. 계속 버티면 0.5초 안에 끊어진다. */
    @Test
    void lettingGoAfterSeeingRedSavesTheLine() {
        SplittableRandom r = new SplittableRandom(5);
        int red = 0;
        for (int i = 0; i < 600; i++) {
            for (boolean react : new boolean[]{true, false}) {
                FishFight f = new FishFight(r.nextLong(), 0.93f, false);
                int seen = -1;
                for (int t = 0; t < 200 && f.result() == Result.GOING; t++) {
                    if (seen < 0 && f.tension() > 1) seen = t;
                    boolean go = react && seen >= 0 && t - seen >= 5;
                    if (go && f.tension() < 0.9f) break;
                    // 물고기 반대쪽으로 끝까지 버티다가, 붉은 것을 보면 끌려가 준다
                    int o = go ? 26 : -16;
                    f.tick(false, f.move() == Move.LEFT ? -o : o, o);
                }
                if (seen < 0) continue;
                red++;
                if (react) assertNotEquals(Result.SNAPPED, f.result());
                else if (f.result() == Result.SNAPPED) assertTrue(f.ticks() - seen <= 40, "너무 오래 버팀 " + (f.ticks() - seen));
            }
        }
        assertTrue(red > 300, "붉어진 적이 드물다 " + red);
    }

    /** 귀한 물고기까지는 붉은 줄을 보고 손을 떼는 사람이면 거의 낚고, 가장 힘센 물고기에서 솜씨가 갈린다. */
    @Test
    void strongerFishAskForMoreSkill() {
        assertTrue(landed(0.25f, CLUMSY) > 0.95, "흔함");
        double[] normal = {landed(0.63f, CLUMSY), landed(0.63f, SKILLED)}, fine = {landed(0.73f, CLUMSY), landed(0.73f, SKILLED)}, legend = {landed(0.93f, CLUMSY), landed(0.93f, SKILLED)};
        assertTrue(normal[0] > 0.95, "보통 " + normal[0] + " " + normal[1]);
        assertTrue(fine[0] > 0.9, "귀함 " + fine[0] + " " + fine[1]);
        assertTrue(legend[0] < 0.5 && legend[1] > 0.7 && legend[1] < 0.95, "전설 " + legend[0] + " " + legend[1]);
    }

    /** 착실한 낚시 = 시간당 2,000 ~ 4,000칩 (소원 열 번 안팎), 낚싯대를 다 손질하면 조금 더. 던지고 거두는 데 드는 시간까지 넣어 셈한다. */
    @Test
    void steadyFishingEarnsTheIntendedWage() {
        double clumsy = wage(CLUMSY, 0), usual = wage(USUAL, 0), skilled = wage(SKILLED, 0), best = wage(SKILLED, 3);
        System.out.printf("낚시 시간당 벌이: 서툰 사람 %.0f칩, 보통 %.0f칩, 능숙한 사람 %.0f칩 (다 손질한 낚싯대 %.0f칩)%n", clumsy, usual, skilled, best);
        assertTrue(clumsy > 1600 && clumsy < usual, "서툰 " + clumsy);
        assertTrue(usual > 2400 && usual < 3400, "보통 " + usual);
        assertTrue(skilled > usual && skilled < 4400, "능숙한 " + skilled);
        assertTrue(best > skilled && best < 5200, "다 손질 " + best);
    }

    /** idle 은 한 마리마다 던지고, 찌가 날고, 물고기를 받아 드는 데 쓰는 틱. 어판장을 오가고 쉬는 데 시간의 2할을 쓴다. */
    private static double wage(Skill s, int charm) {
        SplittableRandom r = new SplittableRandom(11);
        LinkedList<Kind> recent = new LinkedList<>();
        long chips = 0, ticks = 0;
        for (int i = 0; i < 20_000; i++) {
            Water w = new Water(FishRules.Place.FRESH, i % 2 == 0, 3, 49, i % 7 == 0);
            ticks += s.idle + FishRules.pickWait(w, charm, r);
            Kind k = FishRules.pickKind(w, charm, recent, r);
            if (r.nextDouble() < s.miss * 0.5 + (s.delay >= FishRules.window(k.power) - 2 ? 0.1 : 0)) {
                ticks += 50;   // 너무 일찍 채거나 늦어서 다시 기다린다
                continue;
            }
            FishFight f = new FishFight(r.nextLong(), k.power, r.nextInt(100) < 40 - s.delay * 4);
            Result got = play(f, s, r);
            ticks += s.delay + f.ticks();
            if (got != Result.LANDED) continue;
            chips += FishRules.value(k, FishRules.pickLength(k, r));
            recent.addFirst(k);
            if (recent.size() > FishRules.RECENT) recent.removeLast();
        }
        return 0.8 * chips / (ticks / 72000.0);
    }
}
