package dev.newyear.countdown.omikuji;

import com.google.gson.Gson;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 운세 종이에 적히는 글 (assets/newyearcountdown/omikuji/papers.json, 한국어).
 * 앞면: 시 → 총운 → 운세 등급 → 분야 13가지, 뒷면: 신의 가르침. 조각마다 따로 고르므로 같은 종이는 거의 나오지 않는다.
 * 같은 종이는 언제 다시 펴도 같은 글이다.
 */
public final class OmikujiTexts {
    /** 앞면 풀이의 윗단 7가지, 아랫단 6가지 (오른쪽부터). */
    public static final String[] UPPER = {"wish", "guest", "lost", "travel", "trade", "study", "market"};
    public static final String[] LOWER = {"dispute", "love", "move", "birth", "health", "match"};
    private static final String[] LINES = {"wish", "money", "love"};
    private static final String PATH = "/assets/newyearcountdown/omikuji/papers.json";

    /** papers.json 그대로. 시는 "/" 로 줄을 나눈다. */
    public static final class Data {
        public Map<String, List<String>> poems, opening;
        public Map<String, Map<String, List<String>>> lines;
        public Map<String, Item> items;
        /** 총운 끝에 붙는 길한 방위와 물건. */
        public List<String> directions, charms;
        public List<String> teachings;
    }

    /** 분야 하나: 이름과, 운세의 좋고 나쁨(다섯 단계)마다의 짧은 풀이. */
    public static final class Item {
        public String label;
        public List<String> best, good, even, bad, worst;

        public List<String> of(int tier) {
            return switch (tier) {
                case 2 -> best;
                case 1 -> good;
                case 0 -> even;
                case -1 -> bad;
                default -> worst;
            };
        }
    }

    /** 종이 한 장의 글. upper/lower 는 {@link #UPPER}/{@link #LOWER} 순서. */
    public record Text(String[] poem, String general, String[] upper, String[] lower, String teaching) {}

    private static Data data;

    private OmikujiTexts() {}

    public static synchronized Data data() {
        if (data == null) {
            try (Reader in = new InputStreamReader(OmikujiTexts.class.getResourceAsStream(PATH), StandardCharsets.UTF_8)) {
                data = new Gson().fromJson(in, Data.class);
            } catch (Exception e) {
                throw new IllegalStateException(PATH, e);
            }
        }
        return data;
    }

    /** seed 가 0 이면 이 값이 없던 때의 기록: 번호와 뽑은 시각으로 정하고, 소원·재물·연애 글은 그때 보던 것 그대로 나온다. */
    public static Text of(int result, int number, long time, int seed) {
        Data d = data();
        Fortunes.Fortune f = Fortunes.get(result);
        long base = seed != 0 ? seed : time * 31L + number * 1_000_003L;
        StringBuilder general = new StringBuilder(pick(d.opening.get(f.key()), base, "opening"));
        for (String cat : LINES) {
            List<String> pool = d.lines.get(cat).get(f.key());
            general.append(' ').append(seed != 0 ? pick(pool, base, "line." + cat) : pool.get(oldVariant(base, cat, pool.size())));
        }
        general.append(' ').append(lucky(pick(d.directions, base, "direction"), pick(d.charms, base, "charm")));
        return new Text(pick(d.poems.get(f.key()), base, "poem").split("/"), general.toString(),
                items(UPPER, f, base), items(LOWER, f, base), pick(d.teachings, base, "teaching"));
    }

    static String lucky(String direction, String charm) {
        return "길한 방위는 " + direction + ", 길한 물건은 " + charm + "입니다.";
    }

    private static String[] items(String[] cats, Fortunes.Fortune f, long base) {
        String[] out = new String[cats.length];
        for (int i = 0; i < cats.length; i++) out[i] = pick(data().items.get(cats[i]).of(f.tier()), base, "item." + cats[i]);
        return out;
    }

    private static String pick(List<String> pool, long base, String part) {
        return pool.get((int) Math.floorMod(mix(base ^ mix(part.hashCode())), (long) pool.size()));
    }

    /** SplitMix64: 조각끼리 서로 상관없이 골라지게 고루 섞는다. */
    private static long mix(long z) {
        z += 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    private static int oldVariant(long base, String cat, int n) {
        long h = base + cat.hashCode() * 7919L;
        h ^= (h >>> 17);
        h *= 0x9E3779B97F4A7C15L;
        return (int) Math.floorMod(h >>> 33, (long) n);
    }

    // ------------------------------------------------------------------ 세로쓰기

    /** 세로쓰기에서 글자가 차지하는 길이 (한 글자 = 1). 빈칸과 마침표·쉼표는 반 칸. */
    public static float length(String s) {
        float n = 0;
        for (int i = 0; i < s.length(); i++) n += advance(s.charAt(i));
        return n;
    }

    public static float advance(char c) {
        return c == ' ' || hangs(c) ? 0.5f : 1f;
    }

    /** 앞 글자에 붙는 부호: 새 줄의 처음에 오지 않는다. */
    public static boolean hangs(char c) {
        return c == '.' || c == ',';
    }

    /** 한 줄에 rows 글자씩 나눈 세로줄들 (오른쪽 줄부터). 사진의 종이처럼 낱말 가운데서도 줄을 바꾼다. */
    public static List<String> columns(String text, int rows) {
        List<String> out = new ArrayList<>();
        StringBuilder col = new StringBuilder();
        float used = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (used + advance(c) > rows && !hangs(c)) {
                out.add(col.toString().stripTrailing());
                col.setLength(0);
                used = 0;
            }
            if (c == ' ' && col.isEmpty()) continue;
            col.append(c);
            used += advance(c);
        }
        if (!col.isEmpty()) out.add(col.toString().stripTrailing());
        return out;
    }

    /** 짧은 풀이용: 한 줄에 안 들어가면 두 줄 길이가 가장 비슷해지는 빈칸에서 나눈다 (한 글자만 넘어가지 않게). */
    public static List<String> phrase(String text, int rows) {
        if (length(text) <= rows) return List.of(text);
        int best = -1;
        float bestLonger = rows + 0.01f;
        for (int i = text.indexOf(' '); i >= 0; i = text.indexOf(' ', i + 1)) {
            float longer = Math.max(length(text.substring(0, i)), length(text.substring(i + 1)));
            if (longer < bestLonger) {
                best = i;
                bestLonger = longer;
            }
        }
        return best < 0 ? columns(text, rows) : List.of(text.substring(0, best), text.substring(best + 1));
    }
}
