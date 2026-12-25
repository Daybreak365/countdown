package dev.newyear.countdown.decor;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class DecorTest {
    private static final String A = "/assets/newyearcountdown/";

    private static JsonElement json(String path) throws Exception {
        try (var in = DecorTest.class.getResourceAsStream(path)) {
            assertNotNull(in, path);
            try (Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(r);
            }
        }
    }

    private static boolean exists(String path) {
        return DecorTest.class.getResource(path) != null;
    }

    private static String path(String id, String dir, String ext) {
        String[] s = id.split(":");
        return "/assets/" + s[0] + "/" + dir + "/" + s[1] + ext;
    }

    // ------------------------------------------------------------------ 줄

    @Test
    void curveMeetsBothEndsAndSagsInTheMiddle() {
        LinkCurve c = new LinkCurve(0, 5, 0, 24, 9, 10, 10);
        double[] a = c.at(0), b = c.at(1), m = c.at(0.5);
        assertArrayEquals(new double[]{0, 5, 0}, a, 1e-9);
        assertArrayEquals(new double[]{24, 9, 10}, b, 1e-9);
        assertEquals(7 - 26 * 0.10, m[1], 0.02);   // 수평 26칸의 10%
        assertTrue(c.length > Math.sqrt(26 * 26 + 16));
    }

    @Test
    void straightUpLineDoesNotBreak() {
        LinkCurve c = new LinkCurve(1, 0, 1, 1, 8, 1, 30);
        for (double t : new double[]{0, 0.3, 1}) for (double v : c.at(t)) assertTrue(Double.isFinite(v));
        assertTrue(c.segments() >= 1);
    }

    @Test
    void bulbsAreEvenlySpacedAlongTheWire() {
        LinkCurve c = new LinkCurve(0, 0, 0, 32, 3, 0, 12);
        double[] t = c.bulbs(10);
        assertTrue(t.length > 40, "32칸이면 10/16칸 간격으로 50개쯤: " + t.length);
        double min = 9, max = 0;
        for (int i = 1; i < t.length; i++) {
            double[] p = c.at(t[i - 1]), q = c.at(t[i]);
            double d = Math.sqrt(Math.pow(p[0] - q[0], 2) + Math.pow(p[1] - q[1], 2) + Math.pow(p[2] - q[2], 2));
            min = Math.min(min, d);
            max = Math.max(max, d);
        }
        assertTrue(max - min < 0.03, min + " ~ " + max);
        assertEquals(10 / 16.0, (min + max) / 2, 0.06);
    }

    // ------------------------------------------------------------------ 네온 글자

    @Test
    void everyLetterDigitAndIconHasStrokesInsideItsBox() {
        String all = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789!?&+-.,:'/%";
        for (char ch : all.toCharArray()) {
            NeonText.Line l = NeonText.line(String.valueOf(ch), c -> null);
            assertFalse(l.strokes().isEmpty(), "획 없음: " + ch);
        }
        for (String icon : NeonText.ICONS.keySet()) {
            NeonText.Line l = NeonText.line("{" + icon + "}", c -> null);
            assertFalse(l.strokes().isEmpty(), icon);
            for (NeonText.Stroke s : l.strokes()) for (float v : new float[]{s.x0(), s.x1()}) assertTrue(v >= -0.05f && v <= l.width() + 0.05f, icon + " " + v);
        }
    }

    @Test
    void lowercaseReadsAsUppercaseAndUnknownIconIsPlainText() {
        assertEquals(NeonText.line("CASINO", c -> null).strokes().size(), NeonText.line("casino", c -> null).strokes().size());
        assertDoesNotThrow(() -> NeonText.line("{nothing} {", c -> null));
        assertEquals(0, NeonText.line("", c -> null).strokes().size());
    }

    @Test
    void hangulBitmapBecomesJoinedStrokes() {
        int[] rows = new int[16];
        rows[4] = 0b1111111;                              // 가로획
        for (int y = 5; y < 12; y++) rows[y] = 0b1000000;  // 세로획
        List<float[]> s = NeonText.trace(new NeonText.Bitmap(rows, 7));
        assertTrue(s.size() <= 3, "점마다가 아니라 획으로 이어져야 한다: " + s.size());
        assertFalse(NeonText.line("가", c -> new NeonText.Bitmap(rows, 7)).strokes().isEmpty());
    }

    // ------------------------------------------------------------------ 설정 값

    private static DecorField field(String json) {
        return DecorField.of(JsonParser.parseString(json).getAsJsonObject());
    }

    @Test
    void valuesFromPlayersAndCommandsAreCleaned() {
        DecorField n = field("{key:Width,type:int,default:5,min:1,max:16}");
        assertEquals(16, n.clean(4000));
        assertEquals(1, n.clean(-3));
        assertEquals(5, n.clean("열"));
        DecorField e = field("{key:Mode,type:enum,default:steady,values:[steady,blink]}");
        assertEquals("steady", e.clean("explode"));
        assertEquals("blink", e.clean("blink"));
        DecorField c = field("{key:Color,type:color,default:'#ff3b30'}");
        assertEquals("#00ff7f", c.clean("#00FF7F"));
        assertEquals("#ff3b30", c.clean("#zzz"));
        DecorField t = field("{key:Text,type:string,default:'',max:8}");
        assertTrue(((String) t.clean("가".repeat(500))).length() <= 8);
        assertFalse(((String) t.clean("a§kb")).contains("§"));
    }

    // ------------------------------------------------------------------ 정의와 자원

    @Test
    void fourTurnsBringEverythingBack() {
        double[] b = {1, 2, 3, 6, 8, 12};
        assertArrayEquals(b, DecorDef.turn(b, 4), 1e-9);
        assertArrayEquals(new int[]{-1, 0}, DecorDef.turnCell(0, -1, 3), "북쪽 칸은 반시계로 돌리면 서쪽");
        assertArrayEquals(new int[]{1, 0}, DecorDef.turnCell(0, -1, 1), "북쪽 칸은 시계로 돌리면 동쪽");
    }

    @Test
    void definitionsAreConsistent() {
        Set<String> ids = new HashSet<>();
        for (DecorDef d : DecorDef.load()) {
            assertTrue(ids.add(d.id), "같은 ID: " + d.id);
            for (Map.Entry<String, String> e : d.defaults.entrySet()) {
                Object p = d.props.get(e.getKey());
                assertNotNull(p, d.id + " 없는 속성 " + e.getKey());
                if (p instanceof List<?> l) assertTrue(l.contains(e.getValue()), d.id + " " + e);
            }
            for (Map<String, String> item : d.items) for (Map.Entry<String, String> e : item.entrySet()) {
                if (d.props.get(e.getKey()) instanceof List<?> l) assertTrue(l.contains(e.getValue()), d.id + " 아이템 " + e);
            }
            for (DecorField f : d.data) assertEquals(f.def(), f.clean(f.def()), d.id + " 기본값이 허용 범위 밖: " + f.key());
            if (!d.parts.isEmpty()) assertArrayEquals(new int[]{0, 0, 0}, d.parts.getFirst(), d.id + " 첫 칸은 놓은 칸");
        }
        assertTrue(ids.size() >= 50);
    }

    /** 신문지 자리: 밟아도 걸리지 않는 바닥 자리 하나, 노래는 길어서 흘려 읽는다. */
    @Test
    void newspaperSeatHasItsSong() throws Exception {
        DecorDef d = DecorDef.load().stream().filter(x -> x.id.equals("newspaper_seat")).findFirst().orElseThrow();
        assertEquals(1, d.seats.size());
        assertTrue(d.seats.getFirst()[1] < 2, "바닥에 앉는다");
        assertEquals("none", d.collision);
        JsonObject song = json(A + "sounds.json").getAsJsonObject().getAsJsonObject("newspaper_seat").getAsJsonArray("sounds").get(0).getAsJsonObject();
        assertTrue(song.get("stream").getAsBoolean());
        assertTrue(exists(A + "sounds/newspaper_seat.ogg"));
    }

    @Test
    void everyModelTextureAndNameExists() throws Exception {
        JsonObject ko = json(A + "lang/ko_kr.json").getAsJsonObject(), en = json(A + "lang/en_us.json").getAsJsonObject();
        for (DecorDef d : DecorDef.load()) {
            String name = "block.newyearcountdown." + d.id;
            assertTrue(ko.has(name) && en.has(name), name);
            for (DecorField f : d.data) assertTrue(ko.has("decor.newyearcountdown.field." + f.key()) && en.has("decor.newyearcountdown.field." + f.key()), f.key());
            JsonObject state = json(A + "blockstates/" + d.id + ".json").getAsJsonObject().getAsJsonObject("variants").getAsJsonObject("");
            if (state.get("fabric:type").getAsString().endsWith(":mesh")) mesh(d, state);
            else if (state.has("parts")) for (JsonElement p : state.getAsJsonArray("parts")) model(p.getAsJsonObject().get("model").getAsString());
            items(json(A + "items/" + d.id + ".json"));
        }
        for (String i : List.of("decor_tool", "string_lights", "pine_garland_line", "velvet_rope")) {
            items(json(A + "items/" + i + ".json"));
            assertTrue(ko.has("item.newyearcountdown." + i));
        }
    }

    /** 다각형 블록: 재질이 모두 있고, 조각의 조건이 있는 속성·값만 쓰며, 면이 이웃 칸 너머로 나가지 않는다. */
    private static void mesh(DecorDef d, JsonObject s) {
        Set<String> tex = new HashSet<>();
        for (JsonElement t : s.getAsJsonArray("textures")) {
            String v = t.getAsString();
            if (v.startsWith("$")) for (Map.Entry<String, JsonElement> e : s.getAsJsonObject("slots").getAsJsonObject(v).getAsJsonObject("values").entrySet()) tex.add(e.getValue().getAsString());
            else tex.add(v);
        }
        for (String t : tex) assertTrue(exists(A + "textures/block/decor/" + t + ".png"), d.id + " 텍스처 " + t);
        int n = s.getAsJsonArray("textures").size();
        for (JsonElement e : s.getAsJsonArray("parts")) {
            JsonObject p = e.getAsJsonObject();
            if (p.has("when")) for (Map.Entry<String, JsonElement> w : p.getAsJsonObject("when").entrySet()) {
                assertTrue(d.props.containsKey(w.getKey()), d.id + " 조각 조건 " + w);
                if (d.props.get(w.getKey()) instanceof List<?> l) for (String v : w.getValue().getAsString().split("\\|")) assertTrue(l.contains(v), d.id + " " + w);
            }
            JsonArray q = p.getAsJsonArray("quads");
            assertEquals(0, q.size() % 22, d.id);
            for (int i = 0; i < q.size(); i += 22) {
                assertTrue(q.get(i).getAsInt() < n);
                for (int k = 2; k < 14; k++) assertTrue(q.get(i + k).getAsDouble() >= -33 && q.get(i + k).getAsDouble() <= 49, d.id + " 범위 밖 " + q.get(i + k));
                for (int k = 14; k < 22; k++) assertTrue(q.get(i + k).getAsDouble() >= 0 && q.get(i + k).getAsDouble() <= 1, d.id + " uv");
            }
        }
    }

    private final Set<String> seen = new HashSet<>();

    private void items(JsonElement e) throws Exception {
        if (e instanceof JsonArray a) for (JsonElement x : a) items(x);
        if (!(e instanceof JsonObject o)) return;
        for (Map.Entry<String, JsonElement> x : o.entrySet()) {
            if (x.getKey().equals("model") && x.getValue().isJsonPrimitive()) model(x.getValue().getAsString());
            else items(x.getValue());
        }
    }

    private void model(String id) throws Exception {
        if (!seen.add(id) || id.startsWith("minecraft:")) return;
        JsonObject m = json(path(id, "models", ".json")).getAsJsonObject();
        if (m.has("parent")) model(m.get("parent").getAsString());
        if (m.has("textures")) for (Map.Entry<String, JsonElement> t : m.getAsJsonObject("textures").entrySet()) {
            String v = t.getValue().getAsString();
            if (!v.startsWith("#") && !v.startsWith("minecraft:")) assertTrue(exists(path(v, "textures", ".png")), id + " → " + v);
        }
        if (m.has("elements")) for (JsonElement e : m.getAsJsonArray("elements")) for (String k : List.of("from", "to")) for (JsonElement v : e.getAsJsonObject().getAsJsonArray(k)) {
            assertTrue(v.getAsDouble() >= -16 && v.getAsDouble() <= 32, id + " 모델 범위 밖 " + v);
        }
    }
}
