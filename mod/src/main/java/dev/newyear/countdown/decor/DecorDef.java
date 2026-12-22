package dev.newyear.countdown.decor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 꾸미기 블록 하나의 정의. 모드 안의 decor_blocks.json (tools/decor/generate.py 가 만든다) 에서 읽는다.
 * 모델·텍스처·번역·문서도 같은 생성기가 만들므로 블록 이름·속성·모양이 서로 어긋나지 않는다.
 */
public final class DecorDef {
    public static final String FILE = "/decor_blocks.json";

    /** props 값: "facing"(수평 4방향) · "facing_all"(6방향) · "bool" · 정수 범위 {min,max} · 문자열 목록. */
    public final Map<String, Object> props = new LinkedHashMap<>();
    public final Map<String, String> defaults = new LinkedHashMap<>();
    public final List<Shape> shapes = new ArrayList<>();
    public final List<DecorField> data = new ArrayList<>();
    /** 여러 칸을 차지하는 구조물: part 번호마다 {x, y, z} (북쪽을 볼 때 기준 칸에서). */
    public final List<int[]> parts = new ArrayList<>();
    /** 앉는 곳 {x, y, z} (1/16 칸, 북쪽을 볼 때). */
    public final List<double[]> seats = new ArrayList<>();
    /** 크리에이티브 탭에 따로 보일 상태들. */
    public final List<Map<String, String>> items = new ArrayList<>();
    public final String id, kind, place, tab, sound, collision, lightProp, lightWhen, toggle, map, beWhen;
    public final int light;
    public final boolean full, support;

    /** 조건이 맞는 상태의 충돌·선택 상자들 (1/16 칸). 앞에서부터 처음 맞는 것을 쓴다. */
    public record Shape(Map<String, String> when, List<double[]> boxes, List<double[]> collision) {}

    private DecorDef(JsonObject o) {
        id = o.get("id").getAsString();
        kind = str(o, "kind", "plain");
        place = str(o, "place", "floor");
        tab = str(o, "tab", "");
        sound = str(o, "sound", "wood");
        collision = str(o, "collision", "same");
        lightProp = str(o, "light_prop", "");
        lightWhen = str(o, "light_when", "");
        toggle = str(o, "toggle", "");
        beWhen = str(o, "be_when", "");
        map = str(o, "map", "wood");
        light = o.has("light") ? o.get("light").getAsInt() : 0;
        full = o.has("full") && o.get("full").getAsBoolean();
        support = o.has("support") && o.get("support").getAsBoolean();
        if (o.has("props")) for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("props").entrySet()) {
            JsonElement v = e.getValue();
            if (v instanceof JsonArray a) {
                List<String> l = new ArrayList<>();
                for (JsonElement x : a) l.add(x.getAsString());
                props.put(e.getKey(), List.copyOf(l));
            } else if (v instanceof JsonObject r) {
                props.put(e.getKey(), new int[]{r.get("min").getAsInt(), r.get("max").getAsInt()});
            } else {
                props.put(e.getKey(), v.getAsString());
            }
        }
        if (o.has("defaults")) defaults.putAll(strings(o.getAsJsonObject("defaults")));
        if (o.has("shapes")) for (JsonElement e : o.getAsJsonArray("shapes")) {
            JsonObject s = e.getAsJsonObject();
            shapes.add(new Shape(s.has("when") ? strings(s.getAsJsonObject("when")) : Map.of(), boxes(s.getAsJsonArray("boxes")),
                    s.has("collision") ? boxes(s.getAsJsonArray("collision")) : null));
        }
        if (o.has("data")) for (JsonElement e : o.getAsJsonArray("data")) data.add(DecorField.of(e.getAsJsonObject()));
        if (o.has("parts")) for (double[] p : boxes(o.getAsJsonArray("parts"))) parts.add(new int[]{(int) p[0], (int) p[1], (int) p[2]});
        if (o.has("seats")) seats.addAll(boxes(o.getAsJsonArray("seats")));
        if (o.has("items")) for (JsonElement e : o.getAsJsonArray("items")) items.add(strings(e.getAsJsonObject()));
    }

    /** 빛을 내는 블록인지 (조명 그룹에 넣을 수 있고, 보호 구역의 '조명' 규칙을 따른다). */
    public boolean isLight() {
        return light > 0 || !lightProp.isEmpty() || field("Group") != null;
    }

    /** 이 상태의 칸에 블록 엔티티가 있는지 (be_when: 채움 칸·조립식 유리판처럼 없는 상태도 있는 블록). */
    public boolean hasEntity(net.minecraft.world.level.block.state.BlockState s) {
        if (beWhen.isEmpty()) return true;
        String[] kv = beWhen.split("=");
        return DecorBlock.get(s, kv[0]).equals(kv[1]);
    }

    public DecorField field(String key) {
        for (DecorField f : data) if (f.key().equals(key)) return f;
        return null;
    }

    private static String str(JsonObject o, String k, String d) {
        return o.has(k) ? o.get(k).getAsString() : d;
    }

    private static Map<String, String> strings(JsonObject o) {
        Map<String, String> m = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> e : o.entrySet()) m.put(e.getKey(), e.getValue().getAsString());
        return m;
    }

    private static List<double[]> boxes(JsonArray a) {
        List<double[]> out = new ArrayList<>();
        for (JsonElement e : a) {
            JsonArray b = e.getAsJsonArray();
            double[] d = new double[b.size()];
            for (int i = 0; i < d.length; i++) d[i] = b.get(i).getAsDouble();
            out.add(d);
        }
        return out;
    }

    public static List<DecorDef> load() {
        try (InputStream in = DecorDef.class.getResourceAsStream(FILE)) {
            if (in == null) throw new IOException(FILE + " 없음");
            List<DecorDef> out = new ArrayList<>();
            for (JsonElement e : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray()) out.add(new DecorDef(e.getAsJsonObject()));
            return out;
        } catch (IOException e) {
            throw new IllegalStateException("꾸미기 블록 정의를 읽지 못했습니다", e);
        }
    }

    /** 북쪽 기준 상자를 시계 방향으로 turns×90° 돌린다 (1/16 칸 좌표). */
    public static double[] turn(double[] b, int turns) {
        double[] r = b.clone();
        for (int i = 0; i < (turns & 3); i++) r = new double[]{16 - r[5], r[1], r[0], 16 - r[2], r[4], r[3]};
        return r;
    }

    /** 북쪽 기준 칸 (x, z) 를 시계 방향으로 turns×90° 돌린다. */
    public static int[] turnCell(int x, int z, int turns) {
        for (int i = 0; i < (turns & 3); i++) {
            int t = x;
            x = -z;
            z = t;
        }
        return new int[]{x, z};
    }
}
