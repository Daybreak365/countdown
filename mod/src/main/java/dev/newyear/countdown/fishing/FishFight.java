package dev.newyear.countdown.fishing;

/**
 * 물고기와 줄다리기 한 판 (서버·클라이언트·테스트 공용, 마인크래프트에 기대지 않는다).
 *
 * <p>물고기는 달아나기(run)와 숨 고르기를 번갈아 한다. 달아날 때 감으면 줄이 팽팽해져 끊어지고, 숨 고를 때 감지 않으면 줄이 느슨해져
 * 바늘이 빠진다. 달아나는 쪽의 반대로 낚싯대를 눕히면(lean) 물고기가 빨리 지친다. 지칠수록 덜 세게, 짧게 달아난다.
 *
 * <p>같은 씨앗과 같은 입력이면 언제나 같은 결과다: 낚는 사람의 화면이 먼저 계산해 지연 없이 보여 주고, 입력을 서버로 보내면 서버가 똑같이
 * 다시 계산해 결과를 정한다. 그래서 셈은 float 사칙연산과 정수 난수만 쓴다.
 */
public final class FishFight {
    public enum Result { GOING, LANDED, SNAPPED, UNHOOKED, SPOOLED }

    /** 이보다 줄이 많이 풀리면 놓친다 (처음 거리 1). */
    public static final float SPOOL = 1.5f;
    /** 느슨한 채로 버티는 틱. */
    static final int SLACK_MAX = 30;

    private final float power;
    private final FishRules.Rod rod;
    /** 지구력: 클수록 천천히 지친다. */
    private final float heart;
    private long rng;

    /** 남은 거리 (1 에서 시작해 0 이면 낚는다), 줄 팽팽함 (1 을 넘으면 붉어진다), 물고기 힘 (1 → 0). */
    private float dist = 1, tension = 0.35f, stamina;
    private boolean run;
    /** 달아나는 쪽: -1 왼쪽, 1 오른쪽, 0 곧장. */
    private int dir;
    private int left;
    private float red, slack;
    private boolean lastDash;
    private int ticks;
    private float side;
    private boolean countered;
    private Result result = Result.GOING;

    public FishFight(long seed, float power, FishRules.Rod rod, boolean perfect) {
        this.rng = seed;
        this.power = power;
        this.rod = rod;
        this.stamina = perfect ? 0.75f : 1f;
        this.heart = 30f + 190f * power * power;
        this.lastDash = power < 0.5f;
        if (power < 0.4f) rest();
        else dash(8);
    }

    private int next(int bound) {
        rng += 0x9E3779B97F4A7C15L;
        long z = rng;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        z ^= z >>> 31;
        return (int) Long.remainderUnsigned(z, bound);
    }

    private void dash(int extra) {
        run = true;
        int d = next(5);
        dir = d < 2 ? -1 : d < 4 ? 1 : 0;
        left = 11 + extra + (int) ((4 + next(14)) * (0.5f + 0.7f * power) * (0.45f + 0.55f * stamina));
    }

    private void rest() {
        run = false;
        dir = 0;
        left = 15 + next(13) + (int) ((1 - stamina) * 16);
    }

    /**
     * 한 틱.
     *
     * @param reel 감고 있는지
     * @param lean 낚싯대를 눕힌 쪽 (-1 왼쪽, 1 오른쪽, 0 가운데)
     */
    public Result tick(boolean reel, int lean) {
        if (result != Result.GOING) return result;
        ticks++;
        float vigor = 0.55f + 0.45f * stamina;
        float pull = run ? power * vigor : power * 0.10f;
        countered = run && dir != 0 && lean == -dir;
        boolean wrong = run && dir != 0 && lean == dir;

        float target = reel ? pull + rod.load : pull * 0.6f + 0.02f;
        if (countered) target -= 0.10f;
        if (wrong && reel) target += 0.08f;
        tension += (target - tension) * 0.22f;

        float speed = 0.037f * rod.reel * (1f - 0.68f * power);
        if (reel) dist -= run ? speed * 0.22f : speed;
        else if (run) dist += power * 0.0125f * vigor * (countered ? 0.4f : 1f);

        float tire = run ? (countered ? 2.1f : wrong ? 0.8f : 1.15f) : reel ? 0.40f : 0.05f;
        stamina -= tire / heart;
        if (stamina < 0) stamina = 0;

        side += ((run ? dir : 0) - side) * (run ? 0.07f : 0.04f);

        if (tension > 1f) red += 1f;
        else red = Math.max(0, red - 0.6f);
        if (tension < 0.12f) slack += 1f;
        else slack = Math.max(0, slack - 0.7f);

        if (red > rod.grace) return result = Result.SNAPPED;
        if (slack > SLACK_MAX) return result = Result.UNHOOKED;
        if (dist >= SPOOL) return result = Result.SPOOLED;
        if (dist <= 0) {
            dist = 0;
            return result = Result.LANDED;
        }
        // 발 앞에서 마지막 저항
        if (!lastDash && dist < 0.2f && stamina > 0.25f) {
            lastDash = true;
            dash(6);
            return result;
        }
        if (--left <= 0) {
            if (run) rest();
            else dash(0);
        }
        return result;
    }

    public Result result() {
        return result;
    }

    public int ticks() {
        return ticks;
    }

    public float dist() {
        return dist;
    }

    public float tension() {
        return tension;
    }

    public float stamina() {
        return stamina;
    }

    public boolean running() {
        return run;
    }

    public int dir() {
        return dir;
    }

    /** 옆으로 벗어난 정도 -1 ~ 1. */
    public float side() {
        return side;
    }

    /** 지금 반대로 눕혀 버티고 있는지. */
    public boolean countered() {
        return countered;
    }

    /** 줄이 끊어지기까지 (0 멀쩡, 1 끊어짐). */
    public float strain() {
        return Math.min(1f, red / rod.grace);
    }

    /** 바늘이 빠지기까지 (0 멀쩡, 1 빠짐). */
    public float looseness() {
        return Math.min(1f, slack / SLACK_MAX);
    }
}
