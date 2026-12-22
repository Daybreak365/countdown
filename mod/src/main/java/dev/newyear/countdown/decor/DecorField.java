package dev.newyear.countdown.decor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 블록 엔티티에 저장하는 설정 한 칸 (문자열·정수·켜고 끄기·고르기·색). 값은 그대로 최상위 NBT 키가 된다.
 * 클라이언트가 보낸 값도, /setblock 으로 적은 값도 {@link #clean} 을 거쳐 허용 범위 안으로 들어온다.
 */
public record DecorField(String key, Type type, Object def, int min, int max, List<String> values, String when) {
    public enum Type { STRING, INT, BOOL, ENUM, COLOR }

    public static DecorField of(JsonObject o) {
        Type t = Type.valueOf(o.get("type").getAsString().toUpperCase(Locale.ROOT));
        JsonElement d = o.get("default");
        Object def = switch (t) {
            case INT -> d.getAsInt();
            case BOOL -> d.getAsBoolean();
            default -> d.getAsString();
        };
        List<String> values = new ArrayList<>();
        if (o.get("values") instanceof JsonArray a) for (JsonElement e : a) values.add(e.getAsString());
        return new DecorField(o.get("key").getAsString(), t, def, o.has("min") ? o.get("min").getAsInt() : 0,
                o.has("max") ? o.get("max").getAsInt() : t == Type.STRING ? 64 : 100, List.copyOf(values), o.has("when") ? o.get("when").getAsString() : "");
    }

    /** 허용되는 값으로 바꾼다. 알아볼 수 없으면 기본값. */
    public Object clean(Object v) {
        return switch (type) {
            case INT -> v instanceof Number n ? Math.max(min, Math.min(max, n.intValue())) : def;
            case BOOL -> v instanceof Boolean b ? b : v instanceof Number n ? n.intValue() != 0 : def;
            case ENUM -> v instanceof String s ? values.contains(s) ? s : values.contains(s.toLowerCase(Locale.ROOT)) ? s.toLowerCase(Locale.ROOT) : def : def;
            case COLOR -> v instanceof String s && color(s) >= 0 ? hex(color(s)) : def;
            case STRING -> v instanceof String s ? text(s, max) : def;
        };
    }

    /** 제어 문자를 빼고 길이를 자른다 (줄바꿈은 남긴다). 글자 하나가 코드 유닛 둘이어도 반으로 자르지 않는다. */
    static String text(String s, int max) {
        StringBuilder b = new StringBuilder();
        s.codePoints().filter(c -> c == '\n' || c >= 32 && c != 127 && c != '§').limit(max).forEach(b::appendCodePoint);
        return b.toString();
    }

    /** "#rrggbb" → 0xRRGGBB. 잘못된 값은 -1. */
    public static int color(String s) {
        String h = s.startsWith("#") ? s.substring(1) : s;
        if (h.length() != 6) return -1;
        for (int i = 0; i < 6; i++) if (Character.digit(h.charAt(i), 16) < 0) return -1;
        return Integer.parseInt(h, 16);
    }

    public static String hex(int rgb) {
        return String.format(Locale.ROOT, "#%06x", rgb & 0xFFFFFF);
    }
}
