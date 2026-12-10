package dev.newyear.countdown.fireworks;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 불꽃 색. 실제 화약의 발색에 맞춘 이름 팔레트와 #RRGGBB 를 받는다.
 * 값은 가장 밝은 채널이 1 인 색조(hue)다. 밝기는 별의 세기가 따로 정한다(가산 혼합이라 겹치면 하얗게 타오른다).
 */
public final class FwColor {
    private FwColor() {}

    private static final Map<String, float[]> NAMES = new LinkedHashMap<>();

    static {
        put("red", 1.00f, 0.13f, 0.07f);        // 스트론튬
        put("crimson", 1.00f, 0.04f, 0.10f);
        put("orange", 1.00f, 0.42f, 0.06f);     // 칼슘
        put("gold", 1.00f, 0.60f, 0.20f);       // 숯 불티 (빛이 따뜻하고 꼬리가 길다)
        put("yellow", 1.00f, 0.84f, 0.22f);     // 나트륨
        put("lemon", 0.92f, 1.00f, 0.30f);
        put("green", 0.32f, 1.00f, 0.26f);      // 바륨
        put("lime", 0.62f, 1.00f, 0.18f);
        put("aqua", 0.20f, 1.00f, 0.82f);
        put("cyan", 0.25f, 0.85f, 1.00f);
        put("blue", 0.22f, 0.42f, 1.00f);       // 구리 (진짜 불꽃처럼 옅다)
        put("purple", 0.66f, 0.28f, 1.00f);     // 스트론튬 + 구리
        put("violet", 0.80f, 0.40f, 1.00f);
        put("pink", 1.00f, 0.36f, 0.72f);
        put("magenta", 1.00f, 0.20f, 0.85f);
        put("white", 0.93f, 0.96f, 1.00f);      // 마그네슘
        put("silver", 0.86f, 0.92f, 1.00f);     // 티타늄
        put("warm", 1.00f, 0.90f, 0.74f);
    }

    private static void put(String name, float r, float g, float b) {
        NAMES.put(name, new float[]{r, g, b});
    }

    public static Iterable<String> names() {
        return NAMES.keySet();
    }

    public static boolean isSpark(float[] c) {
        return c == NAMES.get("gold") || c == NAMES.get("silver");
    }

    /** 이름 또는 #RRGGBB. 모르면 null. */
    public static float[] parse(String s) {
        if (s == null) return null;
        String k = s.trim().toLowerCase(Locale.ROOT);
        if (k.isEmpty()) return null;
        float[] named = NAMES.get(k);
        if (named != null) return named;
        if (k.startsWith("#")) k = k.substring(1);
        if (k.length() != 6) return null;
        try {
            int v = Integer.parseInt(k, 16);
            float r = (v >> 16 & 255) / 255f, g = (v >> 8 & 255) / 255f, b = (v & 255) / 255f;
            float m = Math.max(r, Math.max(g, b));
            if (m <= 0.001f) return new float[]{0.2f, 0.2f, 0.2f};
            return new float[]{r / m, g / m, b / m};
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static float[] named(String name) {
        return NAMES.get(name);
    }

    public static float[] lerp(float[] a, float[] b, float t, float[] out) {
        out[0] = a[0] + (b[0] - a[0]) * t;
        out[1] = a[1] + (b[1] - a[1]) * t;
        out[2] = a[2] + (b[2] - a[2]) * t;
        return out;
    }
}
