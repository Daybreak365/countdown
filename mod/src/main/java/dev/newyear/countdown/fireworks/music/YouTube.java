package dev.newyear.countdown.fireworks.music;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 유튜브·유튜브 뮤직 링크에서 영상 ID(11자)를 꺼낸다. 받을 때는 이 ID 로 만든 표준 주소만 쓴다
 * (사람이 준 문자열을 그대로 프로그램 인자로 넘기지 않는다).
 */
public final class YouTube {
    private YouTube() {}

    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_-]{11}");

    /** 영상 ID. 유튜브 링크가 아니거나 곡 하나를 가리키지 않으면 null. */
    public static String videoId(String link) {
        if (link == null) return null;
        String s = link.trim();
        if (s.startsWith("<") && s.endsWith(">")) s = s.substring(1, s.length() - 1).trim();
        if (ID.matcher(s).matches()) return s;
        if (!s.contains("://")) s = "https://" + s;
        URI u;
        try {
            u = new URI(s);
        } catch (Exception e) {
            return null;
        }
        String host = u.getHost();
        if (host == null) return null;
        host = host.toLowerCase(Locale.ROOT);
        if (host.startsWith("www.")) host = host.substring(4);
        String path = u.getRawPath() == null ? "" : u.getRawPath();
        String[] parts = path.split("/");
        if (host.equals("youtu.be")) {
            return parts.length >= 2 ? id(parts[1]) : null;
        }
        if (!(host.equals("youtube.com") || host.endsWith(".youtube.com") || host.equals("youtube-nocookie.com"))) return null;
        // music.youtube.com/watch?v=, m.youtube.com/watch?v=, youtube.com/watch?v=
        if (path.equals("/watch") || path.equals("/watch/")) return id(query(u.getRawQuery(), "v"));
        // youtube.com/shorts/ID, /embed/ID, /live/ID, /v/ID
        if (parts.length >= 3 && (parts[1].equals("shorts") || parts[1].equals("embed") || parts[1].equals("live") || parts[1].equals("v"))) {
            return id(parts[2]);
        }
        return null;
    }

    /** 표준 주소. */
    public static String watchUrl(String id) {
        return "https://www.youtube.com/watch?v=" + id;
    }

    private static String id(String s) {
        return s != null && ID.matcher(s).matches() ? s : null;
    }

    private static String query(String q, String key) {
        if (q == null) return null;
        for (String kv : q.split("&")) {
            int eq = kv.indexOf('=');
            if (eq > 0 && kv.substring(0, eq).equals(key)) return kv.substring(eq + 1);
        }
        return null;
    }
}
