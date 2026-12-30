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
 * 앞면: 시 → 총운 → 운세 등급 → 풀이 13가지, 뒷면: 신의 가르침.
 * 무엇을 적을지(총운의 주제, 길한 것의 종류, 풀이의 분야)도, 거기에 어떤 글을 적을지도 종이마다 따로 고른다.
 * 같은 종이는 언제 다시 펴도 같은 글이다.
 */
public final class OmikujiTexts {
    /** 앞면 풀이의 분야들 (적히는 차례). 첫째인 소원은 늘 적히고, 나머지는 종이마다 골라 모두 윗단 7가지, 아랫단 6가지. */
    public static final List<String> CATS = List.of("wish", "guest", "lost", "travel", "trade", "study", "market", "money", "adventure",
            "dispute", "friend", "love", "family", "move", "birth", "health", "food", "hobby", "promise", "match");
    public static final int UPPER = 7, LOWER = 6;
    /** 총운에서 시의 풀이 뒤에 붙는 주제: 앞의 셋은 등급마다, 뒤의 넷은 좋고 나쁨 다섯 단계마다 글이 있다. 종이마다 하나를 고른다. */
    static final List<String> LINES = List.of("wish", "money", "love"), TOPICS = List.of("work", "people", "body", "home");
    private static final int THEMES = 1, LUCKY = 2;
    private static final String PATH = "/assets/newyearcountdown/omikuji/papers.json";

    /** 시 한 편과 그 시의 운세. 둘은 짝이라 늘 함께 적힌다. 시는 "/" 로 줄을 나눈다. */
    public static final class Poem {
        public String poem, fortune;
    }

    /** papers.json 그대로. */
    public static final class Data {
        public Map<String, List<Poem>> poems;
        public Map<String, Map<String, List<String>>> lines;
        public Map<String, Item> topics, items;
        /** 총운 끝에 붙는 길한 것들: "방위는" → 방위들. */
        public Map<String, List<String>> lucky;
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

    /** 풀이 하나: 분야 이름과 글. */
    public record Line(String label, String text) {}

    /** 종이 한 장의 글. */
    public record Text(String[] poem, String general, List<Line> upper, List<Line> lower, String teaching) {}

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
        Poem poem = pick(d.poems.get(f.key()), base, "poem");
        StringBuilder general = new StringBuilder(poem.fortune);
        if (seed == 0) {        // 옛 글 세 가지를 다 적으면 칸이 차서 길한 것은 적지 않는다
            for (String cat : LINES) {
                List<String> pool = d.lines.get(cat).get(f.key());
                general.append(' ').append(pool.get(oldVariant(base, cat, OLD_POOL)));
            }
        } else {
            List<String> all = new ArrayList<>(LINES);
            all.addAll(TOPICS);
            for (String cat : some(all, THEMES, base, "theme")) {
                general.append(' ').append(pick(LINES.contains(cat) ? d.lines.get(cat).get(f.key()) : d.topics.get(cat).of(f.tier()), base, "line." + cat));
            }
            List<String> kinds = some(new ArrayList<>(d.lucky.keySet()), LUCKY, base, "lucky");
            String a = kinds.get(0), b = kinds.get(1);
            general.append(' ').append(lucky(a, pick(d.lucky.get(a), base, a), b, pick(d.lucky.get(b), base, b)));
        }

        List<String> cats = new ArrayList<>(List.of(CATS.get(0)));
        cats.addAll(some(CATS.subList(1, CATS.size()), UPPER + LOWER - 1, base, "cat"));
        List<Line> lines = new ArrayList<>();
        for (String cat : cats) {
            Item item = d.items.get(cat);
            lines.add(new Line(item.label, pick(item.of(f.tier()), base, "item." + cat)));
        }
        return new Text(poem.poem.split("/"), general.toString(),
                List.copyOf(lines.subList(0, UPPER)), List.copyOf(lines.subList(UPPER, UPPER + LOWER)), pick(d.teachings, base, "teaching"));
    }

    static String lucky(String kindA, String a, String kindB, String b) {
        return "길한 " + kindA + " " + a + ", 길한 " + kindB + " " + b + "입니다.";
    }

    /** from 가운데 n 가지를 고른다. 차례는 from 그대로. */
    private static List<String> some(List<String> from, int n, long base, String part) {
        List<String> order = new ArrayList<>(from);
        order.sort(java.util.Comparator.comparingLong(s -> mix(base ^ mix((part + "." + s).hashCode()))));
        List<String> chosen = order.subList(0, n), out = new ArrayList<>();
        for (String s : from) if (chosen.contains(s)) out.add(s);
        return out;
    }

    private static <T> T pick(List<T> pool, long base, String part) {
        return pool.get((int) Math.floorMod(mix(base ^ mix(part.hashCode())), (long) pool.size()));
    }

    /** SplitMix64: 조각끼리 서로 상관없이 골라지게 고루 섞는다. */
    private static long mix(long z) {
        z += 0x9E3779B97F4A7C15L;
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    /** seed 가 없던 때에는 문구가 다섯 개씩이었다. 새 문구를 더해도 옛 기록은 그 다섯 가운데서 나온다. */
    private static final int OLD_POOL = 5;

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
