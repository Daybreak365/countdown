package dev.newyear.countdown.casino;

/**
 * 칩 5종과 그 위의 화폐 (순수 데이터): 나무 1 · 철 5 · 금 25 · 다이아몬드 100 · 네더라이트 500 · 자정의 회중시계 2,500.
 * 회중시계는 네더라이트 칩 다섯 개를 합친 것으로 칩과 똑같이 쓰지만, 재료가 없어 칩 교환소에서 바로 바꿀 수는 없다.
 * 색은 테이블 위 복셀 칩과 아이템 그림(tools/casino/Assets.java)이 함께 쓴다.
 */
public final class CasinoChips {
    private CasinoChips() {}

    public static final String[] IDS = {"wood", "iron", "gold", "diamond", "netherite", "watch"};
    public static final int[] VALUES = {1, 5, 25, 100, 500, 2500};
    public static final int TIERS = VALUES.length;
    /** 자정의 회중시계의 단계. */
    public static final int WATCH = 5;
    /** 재료가 있는 단계(칩 5종)의 수: 칩 교환소의 칸, 테이블에 꾸며 놓은 칩 더미. */
    public static final int MATERIALS = 5;

    /** 몸통 · 테두리 무늬 · 가운데 장식 · 몸통 그늘 (RGB). */
    public static final int[] BODY = {0xB07A45, 0xD9DEE3, 0xF4CB3C, 0x4ED6CE, 0x4B4347, 0x2B376B};
    public static final int[] SPOT = {0xF6E7C8, 0x4F5A66, 0xFFF8D2, 0xFFFFFF, 0xE8C46A, 0xF1C75A};
    public static final int[] INLAY = {0x7A532E, 0xAEB7C1, 0xC9971E, 0x2AA3A0, 0x2E292C, 0xF8F2DF};
    public static final int[] SHADE = {0x8A5C33, 0xA9B0B8, 0xC79A22, 0x2F9C96, 0x2F2A2D, 0x1C2550};

    /**
     * 칩 교환소: 한 번 바꾸는 데 드는 재료 개수 [원목, 철 주괴, 금 주괴, 다이아몬드, 네더라이트 주괴]와 그때 받는 같은 단계 칩 개수.
     * 재료 t 를 COST 개 넣을 때마다 칩 GIVES 개가 되고, 모자란 나머지는 칸에 남는다.
     * (재료 하나의 값: 원목 0.5 · 철 5 · 금 25 · 다이아몬드 200 · 네더라이트 1,000칩. 2026-12-21 에 전체 물가를 두 배로 올렸다.)
     */
    public static final int[] EXCHANGE_COST = {2, 1, 1, 1, 1};
    public static final int[] EXCHANGE_GIVES = {1, 1, 1, 2, 2};

    /** 재료 count 개를 바꿔 받는 칩 개수. */
    public static int exchangeChips(int tier, int count) {
        return Math.max(0, count) / EXCHANGE_COST[tier] * EXCHANGE_GIVES[tier];
    }

    /** 단계별 재료 개수를 모두 바꿨을 때 받는 칩 값의 합. */
    public static long exchangeValue(int[] materials) {
        long v = 0;
        for (int t = 0; t < MATERIALS && t < materials.length; t++) v += (long) exchangeChips(t, materials[t]) * VALUES[t];
        return v;
    }

    public static int tierOf(String id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return i;
        return -1;
    }

    /** 금액을 큰 칩부터 나눈 개수 [나무, 철, 금, 다이아, 네더라이트, 회중시계]. */
    public static int[] breakdown(long value) {
        int[] out = new int[TIERS];
        long left = Math.max(0, value);
        for (int t = TIERS - 1; t >= 0; t--) {
            long n = left / VALUES[t];
            out[t] = (int) Math.min(Integer.MAX_VALUE, n);
            left -= n * VALUES[t];
        }
        return out;
    }

    public static long value(int[] counts) {
        long v = 0;
        for (int t = 0; t < TIERS && t < counts.length; t++) v += (long) counts[t] * VALUES[t];
        return v;
    }

    /** 한 단계 아래 칩 몇 개로 바뀌는지 (나무는 더 쪼갤 수 없어 0). */
    public static int splitInto(int tier) {
        return tier <= 0 ? 0 : VALUES[tier] / VALUES[tier - 1];
    }

    /** 천 단위 쉼표. */
    public static String format(long v) {
        return String.format(java.util.Locale.ROOT, "%,d", v);
    }
}
