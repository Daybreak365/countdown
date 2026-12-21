package dev.newyear.countdown.fishing;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.random.RandomGenerator;

/**
 * 겨울 낚시 규칙: 물고기 종류, 사는 곳과 때, 크기와 값 (서버·클라이언트·테스트 공용, 마인크래프트에 기대지 않는다).
 *
 * <p>한 번 낚는 데 15초쯤 걸리고, 등급은 {@link #TIER_WEIGHT} 대로 나온다. 어디서 언제 낚아도 시간당 벌이가 비슷하도록 곳·때마다
 * 모든 등급에 물고기가 있다(FishRulesTest 가 확인한다). 값은 길이를 따라 0.4 ~ 2.4배로 달라진다.
 */
public final class FishRules {
    private FishRules() {}

    /** 물의 종류: 민물(강·호수) · 바다 · 얼음 구멍. */
    public enum Place {
        FRESH, SEA, ICE;

        public final String id = name().toLowerCase(Locale.ROOT);
        public final int bit = 1 << ordinal();
    }

    /** 등급. 색은 이름과 카드 테두리에 쓴다. */
    public enum Tier {
        COMMON(0xFFDDE7F1), NORMAL(0xFF8FD6A0), FINE(0xFF7FBEF5), RARE(0xFFC79BF2), LEGEND(0xFFFFCF5C), JUNK(0xFFA79C8E);

        public final String id = name().toLowerCase(Locale.ROOT);
        public final int color;

        Tier(int color) {
            this.color = color;
        }

        /** 귀한 정도 (물건은 0). */
        public int rank() {
            return this == JUNK ? 0 : ordinal();
        }
    }

    /** 등급이 나올 확률 (COMMON, NORMAL, FINE, RARE, LEGEND, JUNK). */
    public static final double[] TIER_WEIGHT = {0.60, 0.25, 0.10, 0.026, 0.004, 0.02};

    private static final int F = Place.FRESH.bit, S = Place.SEA.bit, I = Place.ICE.bit, ALL = F | S | I;
    /** 때: 낮 · 밤. */
    private static final int D = 1, N = 2, DN = 3;

    /** 물고기 종류. 순서는 도감 순서다. 저장은 id 로 하므로 순서를 바꿔도 된다. */
    public enum Kind {
        // 흔함
        SMELT(Tier.COMMON, F | I, DN, 120, 6, 0.20, false),
        CHUB(Tier.COMMON, F, DN, 130, 6, 0.22, false),
        CRUCIAN(Tier.COMMON, F | I, DN, 220, 6, 0.32, false),
        SAURY(Tier.COMMON, S, DN, 300, 6, 0.30, false),
        SANDFISH(Tier.COMMON, S, DN, 200, 6, 0.26, false),
        SNOWFLAKE(Tier.COMMON, ALL, DN, 140, 6, 0.22, true),
        HOPPANG(Tier.COMMON, S | I, DN, 160, 6, 0.28, true),
        ICICLE(Tier.COMMON, F | I, DN, 260, 6, 0.30, true),
        // 보통
        TROUT(Tier.NORMAL, F | I, DN, 400, 12, 0.62, false),
        CATFISH(Tier.NORMAL, F, DN, 520, 13, 0.66, false),
        MACKEREL(Tier.NORMAL, S, DN, 350, 12, 0.62, false),
        POLLOCK(Tier.NORMAL, S, DN, 480, 12, 0.62, false),
        SQUID(Tier.NORMAL, S, DN, 340, 12, 0.60, false),
        INJEOLMI(Tier.NORMAL, F | I, DN, 580, 12, 0.64, true),
        STAR_SMELT(Tier.NORMAL, ALL, N, 180, 12, 0.58, true),
        // 귀함
        MASU(Tier.FINE, F | I, DN, 360, 30, 0.72, false),
        MANDARIN(Tier.FINE, F, DN, 450, 32, 0.74, false),
        COD(Tier.FINE, S, DN, 760, 32, 0.74, false),
        FLOUNDER(Tier.FINE, S, DN, 600, 30, 0.72, false),
        SNOW_CRAB(Tier.FINE, S, DN, 420, 33, 0.70, false),
        BELL_PUFFER(Tier.FINE, ALL, DN, 300, 32, 0.73, true),
        MOON_SQUID(Tier.FINE, S | I, N, 380, 33, 0.72, true),
        CLOUD_RAY(Tier.FINE, F | S, D, 700, 32, 0.75, true),
        // 희귀
        YELLOWTAIL(Tier.RARE, S, DN, 1100, 95, 0.86, false),
        STURGEON(Tier.RARE, F | I, DN, 1300, 95, 0.87, false),
        LANTERN_ANGLER(Tier.RARE, ALL, N, 640, 95, 0.84, true),
        TTEOKGUK_WHALE(Tier.RARE, ALL, DN, 900, 100, 0.87, true),
        AURORA(Tier.RARE, ALL, N, 1400, 100, 0.85, true),
        MOON_SUNFISH(Tier.RARE, S, N, 1200, 100, 0.86, true),
        // 전설
        GOLDEN_CARP(Tier.LEGEND, F | I, DN, 850, 500, 0.93, true),
        SUNRISE_BREAM(Tier.LEGEND, S, DN, 900, 500, 0.93, true),
        FIREWORK_GOLDFISH(Tier.LEGEND, ALL, N, 620, 520, 0.93, true),
        IMUGI(Tier.LEGEND, ALL, DN, 1700, 550, 0.96, true),
        RED_SHEEP(Tier.LEGEND, ALL, DN, 700, 520, 0.94, true),
        // 물건
        BOOT(Tier.JUNK, ALL, DN, 280, 2, 0.25, false),
        BOTTLE(Tier.JUNK, ALL, DN, 240, 25, 0.22, false),
        CHIP_BOX(Tier.JUNK, ALL, DN, 340, 90, 0.62, false);

        public final Tier tier;
        /** 평균 길이(mm)와 그 길이일 때 값(칩). */
        public final int length, value;
        /** 힘 0 ~ 1 (FishFight). */
        public final float power;
        /** 이 세상에 없는 물고기. */
        public final boolean myth;
        public final String id = name().toLowerCase(Locale.ROOT);
        private final int places, times;

        Kind(Tier tier, int places, int times, int length, int value, double power, boolean myth) {
            this.tier = tier;
            this.places = places;
            this.times = times;
            this.length = length;
            this.value = value;
            this.power = (float) power;
            this.myth = myth;
        }

        public boolean lives(Place place) {
            return (places & place.bit) != 0;
        }

        public boolean lives(Place place, boolean night) {
            return lives(place) && (times & (night ? N : D)) != 0;
        }

        public boolean nightOnly() {
            return times == N;
        }

        public boolean dayOnly() {
            return times == D;
        }

        public boolean junk() {
            return tier == Tier.JUNK;
        }

        /** 글로 적힌 종류. 모르는 이름이면 null. */
        public static Kind byId(String id) {
            for (Kind k : KINDS) if (k.id.equals(id)) return k;
            return null;
        }
    }

    public static final Kind[] KINDS = Kind.values();
    /** 도감에 오르는 물고기 수 (물건 제외). */
    public static final int FISH;

    static {
        int n = 0;
        for (Kind k : KINDS) if (!k.junk()) n++;
        FISH = n;
    }

    // ------------------------------------------------------------------ 물의 상태

    /**
     * 찌가 떠 있는 물.
     *
     * @param depth  찌 밑 물 깊이(칸)
     * @param open   찌 둘레 7×7 칸 중 물(얼음 포함)인 칸 수
     * @param school 물고기 떼가 모인 자리인지
     */
    public record Water(Place place, boolean night, int depth, int open, boolean school) {
        /** 웅덩이: 물이 너무 좁다. 흔한 물고기만, 더디게 문다. */
        public boolean puddle() {
            return open < 12;
        }

        /** 깊은 물일수록, 물고기 떼에서는 귀한 물고기가 더 문다 (귀함 이상에 곱하는 값). */
        public double luck() {
            if (puddle()) return 0;
            return (depth <= 1 ? 0.6 : depth >= 6 ? 1.25 : 1) * (school ? 1.6 : 1);
        }

        /** 기다리는 시간에 곱하는 값. */
        public double patience() {
            return puddle() ? 1.8 : school ? 0.6 : 1;
        }
    }

    // ------------------------------------------------------------------ 무엇이 무는가

    /** 이 물의 등급별 확률 (합 1). 운이 좋아지면 흔함이 줄고 귀함 이상이 는다. */
    public static double[] tierOdds(Water water) {
        double[] w = TIER_WEIGHT.clone();
        double luck = water.luck();
        for (Tier t : new Tier[] {Tier.FINE, Tier.RARE, Tier.LEGEND}) w[t.ordinal()] *= luck;
        if (water.puddle()) w[Tier.NORMAL.ordinal()] *= 0.3;
        double sum = 0;
        for (double x : w) sum += x;
        for (int i = 0; i < w.length; i++) w[i] /= sum;
        return w;
    }

    /** 이 물에서 이 등급으로 물 수 있는 종류들. */
    public static List<Kind> kinds(Tier tier, Place place, boolean night) {
        List<Kind> out = new ArrayList<>();
        for (Kind k : KINDS) if (k.tier == tier && k.lives(place, night)) out.add(k);
        return out;
    }

    public static Kind pickKind(Water water, RandomGenerator r) {
        double[] odds = tierOdds(water);
        double x = r.nextDouble();
        Tier tier = Tier.COMMON;
        for (Tier t : Tier.values()) {
            if (x < odds[t.ordinal()]) {
                tier = t;
                break;
            }
            x -= odds[t.ordinal()];
        }
        if (tier == Tier.JUNK) {
            // 헌 장화 절반, 병 편지 셋에 하나, 나머지는 칩 상자
            double j = r.nextDouble();
            return j < 0.5 ? Kind.BOOT : j < 0.83 ? Kind.BOTTLE : Kind.CHIP_BOX;
        }
        List<Kind> list = kinds(tier, water.place(), water.night());
        return list.get(r.nextInt(list.size()));
    }

    // ------------------------------------------------------------------ 크기와 값

    /** 병에 든 편지의 가짓수. */
    public static final int LETTERS = 12;
    private static final double SPREAD = 0.22;
    /** 평균 길이의 이 배를 넘으면 대물. */
    public static final double TROPHY = 1.5;

    /** 길이(mm). 가운데가 평균이고 가끔 아주 큰 것이 나온다. */
    public static int pickLength(Kind kind, RandomGenerator r) {
        // 병에 든 편지는 길이가 곧 몇 번째 편지인지다
        if (kind == Kind.BOTTLE) return kind.length + r.nextInt(LETTERS);
        if (kind.junk()) return kind.length;
        double k = Math.exp(r.nextGaussian() * SPREAD - SPREAD * SPREAD / 2);
        return (int) Math.round(kind.length * Math.max(0.55, Math.min(1.8, k)));
    }

    public static boolean trophy(Kind kind, int mm) {
        return !kind.junk() && mm >= kind.length * TROPHY;
    }

    /** 어판장에서 받는 값 (칩). */
    public static long value(Kind kind, int mm) {
        if (kind.junk()) return kind.value;
        double k = Math.pow(mm / (double) kind.length, 1.8);
        return Math.max(1, Math.round(kind.value * Math.max(0.4, Math.min(2.4, k))));
    }

    /** "23.4" 처럼 cm 로 적는다. 1m 를 넘으면 소수점을 뺀다. */
    public static String cm(int mm) {
        return mm >= 1000 ? String.valueOf(Math.round(mm / 10f)) : String.format(Locale.ROOT, "%.1f", mm / 10f);
    }

    // ------------------------------------------------------------------ 시간

    /** 던지고 나서 물 때까지(틱). 물고기 그림자는 물기 {@link #APPROACH} 틱 전에 나타난다. */
    public static int pickWait(Water water, RandomGenerator r) {
        return (int) Math.round((APPROACH + 6 + r.nextInt(84)) * water.patience());
    }

    public static final int APPROACH = 38;
    /** 챔질할 수 있는 시간(틱)과, 이 안에 채면 완벽. */
    public static final int BITE = 13, PERFECT = 7;

    // ------------------------------------------------------------------ 낚싯대

    /** 낚싯대. cast 는 가장 멀리 던지는 거리(칸), reel 은 감는 빠르기, load 는 감을 때 줄에 걸리는 힘, grace 는 줄이 붉어지고 버티는 틱. */
    public enum Rod {
        WINTER("winter_rod", 0, 17, 1.0f, 0.54f, 8, 0),
        STURDY("sturdy_rod", 600, 20, 1.08f, 0.50f, 11, 0),
        MASTER("master_rod", 3000, 26, 1.16f, 0.48f, 13, 3);

        public final String id;
        public final long price;
        public final int cast, grace;
        /** 챔질 여유에 더하는 틱. */
        public final int bite;
        public final float reel, load;

        Rod(String id, long price, int cast, float reel, float load, int grace, int bite) {
            this.id = id;
            this.price = price;
            this.cast = cast;
            this.reel = reel;
            this.load = load;
            this.grace = grace;
            this.bite = bite;
        }
    }

    public static final Rod[] RODS = Rod.values();
}
