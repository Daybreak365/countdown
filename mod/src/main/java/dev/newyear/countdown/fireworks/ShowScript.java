package dev.newyear.countdown.fireworks;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 불꽃 쇼 대본 (JSON). 서버가 읽어 검사하고, 그대로 클라이언트에 보내 각자 같은 쇼를 계산한다.
 *
 * <pre>
 * {
 *   "name": "midnight",
 *   "wind": [1.5, 0],                      // 바람(블록/초): [오른쪽, 먼 쪽]. 연기와 느린 불티가 흐른다
 *   "cues": [
 *     {"t": 0, "type": "salute", "x": 0, "h": 90},
 *     {"t": 0.4, "type": "peony", "x": -40, "color": "red", "pistil": "white"},
 *     {"t": 2, "type": "willow", "repeat": {"count": 5, "dt": 0.25, "dx": 20, "mirror": true}}
 *   ]
 * }
 * </pre>
 * 키 설명은 {@link Cue} 와 docs/FIREWORKS.md.
 */
public final class ShowScript {
    public static final int MAX_CUES = 4000;
    /** 연기가 다 걷히기까지 남겨 두는 시간(초). */
    public static final double SMOKE_TAIL = 45.0;

    public final String name;
    public final double windX, windZ;
    public final List<Cue> cues;
    /** 함께 트는 음악 (없으면 null). */
    public final Music music;

    /**
     * 대본에 붙은 음악: {@code "music": {"url": "https://youtu.be/…", "title": "…", "start": 0}}.
     * start 는 곡의 0초가 오는 쇼 시각(초). 서버가 유튜브에서 받아 모두에게 나눠 주고, 쇼 시계에 맞춰 튼다.
     */
    public record Music(String url, String videoId, String title, double start) {}

    private ShowScript(String name, double windX, double windZ, List<Cue> cues, Music music) {
        this.name = name;
        this.windX = windX;
        this.windZ = windZ;
        this.cues = Collections.unmodifiableList(cues);
        this.music = music;
    }

    public static ShowScript of(String name, double windX, double windZ, List<Cue> cues) {
        return of(name, windX, windZ, cues, null);
    }

    public static ShowScript of(String name, double windX, double windZ, List<Cue> cues, Music music) {
        List<Cue> list = new ArrayList<>(cues);
        list.sort(Comparator.comparingDouble(Cue::launchTime));
        for (int i = 0; i < list.size(); i++) list.get(i).index = i;
        return new ShowScript(name, windX, windZ, list, music);
    }

    /** 빛이 남는 마지막 시각(연기 제외). */
    public double visualEnd() {
        double end = 0;
        for (Cue c : cues) end = Math.max(end, c.visualEnd());
        return end;
    }

    /** 연기까지 다 사라지는 시각. */
    public double end() {
        return visualEnd() + SMOKE_TAIL;
    }

    public double firstLaunch() {
        return cues.isEmpty() ? 0 : cues.get(0).launchTime();
    }

    public static final class ScriptException extends Exception {
        public ScriptException(String message) {
            super(message);
        }
    }

    public static ShowScript parse(String json) throws ScriptException {
        JsonElement root;
        try {
            root = JsonParser.parseString(json);
        } catch (Exception e) {
            throw new ScriptException("JSON 형식 오류: " + e.getMessage());
        }
        if (!root.isJsonObject()) throw new ScriptException("대본은 { ... } 객체여야 합니다");
        JsonObject o = root.getAsJsonObject();
        String name = o.has("name") ? o.get("name").getAsString() : "show";
        double wx = 0, wz = 0;
        if (o.has("wind")) {
            JsonArray w = o.getAsJsonArray("wind");
            if (w.size() >= 1) wx = w.get(0).getAsDouble();
            if (w.size() >= 2) wz = w.get(1).getAsDouble();
        }
        Music music = null;
        if (o.has("music") && !o.get("music").isJsonNull()) {
            if (!o.get("music").isJsonObject()) throw new ScriptException("\"music\" 은 {\"url\": \"유튜브 링크\"} 객체여야 합니다");
            JsonObject m = o.getAsJsonObject("music");
            String url = m.has("url") ? m.get("url").getAsString() : "";
            String id = dev.newyear.countdown.fireworks.music.YouTube.videoId(url);
            if (id == null) throw new ScriptException("music.url 은 유튜브·유튜브 뮤직 곡 링크여야 합니다: " + url);
            String title = m.has("title") && !m.get("title").isJsonNull() ? m.get("title").getAsString() : "";
            music = new Music(url, id, title, num(m, "start", 0));
        }
        if (!o.has("cues") || !o.get("cues").isJsonArray()) throw new ScriptException("\"cues\" 배열이 없습니다");
        List<Cue> list = new ArrayList<>();
        JsonArray arr = o.getAsJsonArray("cues");
        for (int i = 0; i < arr.size(); i++) {
            if (!arr.get(i).isJsonObject()) throw new ScriptException("cues[" + i + "] 는 객체여야 합니다");
            JsonObject c = arr.get(i).getAsJsonObject();
            Cue base;
            try {
                base = cue(c);
            } catch (ScriptException e) {
                throw new ScriptException("cues[" + i + "]: " + e.getMessage());
            } catch (Exception e) {
                throw new ScriptException("cues[" + i + "]: 값 형식 오류 (" + e.getMessage() + ")");
            }
            if (c.has("repeat")) {
                try {
                    expand(base, c.getAsJsonObject("repeat"), list);
                } catch (ScriptException e) {
                    throw new ScriptException("cues[" + i + "].repeat: " + e.getMessage());
                }
            } else {
                list.add(base);
            }
            if (list.size() > MAX_CUES) throw new ScriptException("불꽃이 너무 많습니다 (최대 " + MAX_CUES + ")");
        }
        return of(name, wx, wz, list, music);
    }

    private static Cue cue(JsonObject c) throws ScriptException {
        Cue q = new Cue();
        if (!c.has("t")) throw new ScriptException("\"t\"(시각)가 없습니다");
        q.t = c.get("t").getAsDouble();
        String type = c.has("type") ? c.get("type").getAsString() : "peony";
        q.type = ShellType.byId(type);
        if (q.type == null) throw new ScriptException("모르는 종류 \"" + type + "\"");
        q.x = num(c, "x", 0);
        q.z = num(c, "z", 0);
        q.h = num(c, "h", Double.NaN);
        q.size = num(c, "size", Double.NaN);
        q.color = color(c, "color");
        q.color2 = color(c, "color2");
        q.change = color(c, "change");
        q.pistil = color(c, "pistil");
        q.count = (int) num(c, "count", 0);
        q.life = num(c, "life", Double.NaN);
        q.tilt = num(c, "tilt", 0);
        q.azimuth = num(c, "azimuth", 0);
        q.spread = num(c, "spread", Double.NaN);
        q.angle = num(c, "angle", Double.NaN);
        q.lift = num(c, "lift", Double.NaN);
        q.crackle = bool(c, "crackle");
        q.strobe = bool(c, "strobe");
        q.whistle = bool(c, "whistle");
        q.tail = bool(c, "tail");
        q.glitter = c.has("glitter") ? c.get("glitter").getAsBoolean() : null;
        q.intensity = Math.max(0.05, Math.min(4.0, num(c, "intensity", 1.0)));
        q.seed = c.has("seed") ? c.get("seed").getAsLong() : 0;
        q.text = c.has("text") ? c.get("text").getAsString() : null;
        q.shape = c.has("shape") ? c.get("shape").getAsString().toLowerCase(Locale.ROOT) : null;
        if (c.has("dots") && !c.get("dots").isJsonNull()) {
            try {
                q.dots = FwDots.decode(c.get("dots").getAsString());
            } catch (IllegalArgumentException e) {
                throw new ScriptException("dots 를 풀지 못했습니다: " + e.getMessage());
            }
        }
        if (q.type == ShellType.SHAPE) {
            if (q.text == null && q.shape == null && q.dots == null) q.shape = "heart";
            if (q.dots != null) {
                // 서버가 구운 점: 글자·모양보다 먼저
            } else if (q.text != null) {
                // 점 글꼴에 없는 글자(한글 등)는 서버가 dots 로 굽는다. 굽지 못한 글자는 그리지 않는다
                if (q.text.isBlank()) throw new ScriptException("text 가 비어 있습니다");
            } else if (!List.of("heart", "star", "smile", "ring", "circle").contains(q.shape)) {
                throw new ScriptException("모르는 모양 \"" + q.shape + "\" (heart, star, smile, ring)");
            }
        }
        if (q.count < 0 || q.count > 600) throw new ScriptException("count 는 0~600");
        if (!Double.isNaN(q.size) && (q.size < 1 || q.size > 200)) throw new ScriptException("size 는 1~200");
        if (!Double.isNaN(q.h) && (q.h < 0 || q.h > 400)) throw new ScriptException("h 는 0~400");
        return q;
    }

    private static void expand(Cue base, JsonObject r, List<Cue> out) throws ScriptException {
        int count = (int) num(r, "count", 1);
        if (count < 1 || count > 400) throw new ScriptException("count 는 1~400");
        double dt = num(r, "dt", 0), dx = num(r, "dx", 0), dz = num(r, "dz", 0), dh = num(r, "dh", 0), ds = num(r, "dsize", 0);
        double dtilt = num(r, "dtilt", 0), daz = num(r, "dazimuth", 0);
        boolean mirror = bool(r, "mirror");
        List<float[]> colors = new ArrayList<>();
        if (r.has("colors")) {
            for (JsonElement e : r.getAsJsonArray("colors")) {
                float[] c = FwColor.parse(e.getAsString());
                if (c == null) throw new ScriptException("모르는 색 \"" + e.getAsString() + "\"");
                colors.add(c);
            }
        }
        for (int k = 0; k < count; k++) {
            Cue c = base.copy();
            c.t = base.t + dt * k;
            c.x = base.x + dx * k;
            c.z = base.z + dz * k;
            if (!Double.isNaN(base.h) || dh != 0) c.h = base.height() + dh * k;
            if (!Double.isNaN(base.size) || ds != 0) c.size = Math.max(1, base.radius() + ds * k);
            c.tilt = base.tilt + dtilt * k;
            c.azimuth = base.azimuth + daz * k;
            if (!colors.isEmpty()) c.color = colors.get(k % colors.size());
            if (base.seed != 0) c.seed = base.seed + k * 7919L;
            out.add(c);
            if (mirror && Math.abs(c.x) > 1e-6) {
                Cue m = c.copy();
                m.x = -c.x;
                m.azimuth = 180 - c.azimuth;
                if (c.seed != 0) m.seed = c.seed ^ 0x5DEECE66DL;
                out.add(m);
            }
        }
    }

    private static double num(JsonObject o, String k, double def) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsDouble() : def;
    }

    private static boolean bool(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() && o.get(k).getAsBoolean();
    }

    private static float[] color(JsonObject o, String k) throws ScriptException {
        if (!o.has(k) || o.get(k).isJsonNull()) return null;
        String s = o.get(k).getAsString();
        float[] c = FwColor.parse(s);
        if (c == null) throw new ScriptException("모르는 색 \"" + s + "\" (" + String.join(", ", FwColor.names()) + " 또는 #RRGGBB)");
        return c;
    }
}
