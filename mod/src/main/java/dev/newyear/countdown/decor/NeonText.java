package dev.newyear.countdown.decor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.IntFunction;

/**
 * 네온관 글자: 글자를 선분으로 바꾼다. 영문·숫자·기호는 여기 그려 둔 획을, 한글과 나머지는 유니폰트(16줄 점 글꼴)의 획을 따라간다.
 * {spade} {cocktail} 같은 이름은 그림이 된다. Minecraft 에 기대지 않는다.
 */
public final class NeonText {
    private NeonText() {}

    /** 선분 하나 (글자 높이를 1 로 본 좌표, y 는 위로). rgb 가 -1 이면 간판의 글자색. index = 몇 번째 글자인지. */
    public record Stroke(float x0, float y0, float x1, float y1, int rgb, int index) {}

    /** 선분들과 전체 폭. */
    public record Line(List<Stroke> strokes, float width) {}

    /** 점 글꼴 한 글자: 줄마다 비트 (가장 왼쪽 점이 1<<(width-1)). */
    public record Bitmap(int[] rows, int width) {}

    // 점은 두 글자: x(0~8) y(0~c=12), 획은 쉼표, 이어진 점은 빈칸 없이
    private static final Map<Character, String> GLYPHS = new HashMap<>();
    private static final Map<Character, Integer> WIDTHS = new HashMap<>();
    /** 그림: 12×12 칸. "색:점들" 을 쉼표로 잇고, 색은 r y g b w o p c, 없으면 글자색. o(cx,cy,r) 은 동그라미. */
    public static final Map<String, String> ICONS = new java.util.LinkedHashMap<>();

    private static void g(String c, int width, String strokes) {
        for (char ch : c.toCharArray()) {
            GLYPHS.put(ch, strokes);
            WIDTHS.put(ch, width);
        }
    }

    static {
        g("Aa", 8, "00084c8880,0484");
        g("Bb", 8, "000c6c8a88660666,66848260 00".replace(" ", ""));
        g("Cc", 8, "8a6c2c0a02206082");
        g("Dd", 8, "000c5c89835000");
        g("Ee", 7, "7c0c0070,0656");
        g("Ff", 7, "7c0c00,0656");
        g("Gg", 8, "8a6c2c0a02206082 8656".replace(" ", ""));
        g("Hh", 8, "000c,808c,0686");
        g("Ii", 4, "0040,0c4c,202c");
        g("Jj", 7, "7c72502002 04".replace(" ", ""));
        g("Kk", 8, "000c,8c0580");
        g("Ll", 7, "0c0070");
        g("Mm", 8, "000c458c80");
        g("Nn", 8, "000c808c");
        g("Oo", 8, "2002 0a2c6c8a8260 20".replace(" ", ""));
        g("Pp", 8, "000c6c8a876505");
        g("Qq", 8, "20020a2c6c8a826020,5380");
        g("Rr", 8, "000c6c8a876505,4580");
        g("Ss", 8, "8a6c2c0a08268684 82602002".replace(" ", ""));
        g("Tt", 8, "0c8c,4c40");
        g("Uu", 8, "0c022060828c");
        g("Vv", 8, "0c408c");
        g("Ww", 8, "0c20476 08c".replace(" ", ""));
        g("Xx", 8, "0c80,008c");
        g("Yy", 8, "0c468c,4640");
        g("Zz", 8, "0c8c0080");
        g("0", 8, "20020a2c6c8a826020");
        g("1", 5, "093c30,0060");
        g("2", 8, "0a2c6c8a870080");
        g("3", 8, "0b2c6c8a886686826020 01,6636".replace(" ", ""));
        g("4", 8, "606c0484");
        g("5", 8, "8c0c07678582602001");
        g("6", 8, "7c4c0702206082856707");
        g("7", 8, "0c8c30");
        g("8", 8, "26080a2c6c8a8866260402206082 8466".replace(" ", ""));
        g("9", 8, "85652507 0a2c6c8a8541 10".replace(" ", ""));
        g("!", 2, "1c14,1110");
        g("?", 7, "0a2c5c7a784534,3130");
        g(".", 2, "1011");
        g(",", 2, "1201");
        g(":", 2, "1213,1819");
        g("-", 6, "1656");
        g("+", 7, "1666,4349");
        g("'", 2, "1c19");
        g("\"", 4, "1c19,3c39");
        g("/", 7, "007c");
        g("&", 8, "8037 283a5a6845 02021030 5084".replace(" ", "").replace("0202", "02"));
        g("%", 8, "008c,1a1b2b2a1a,6162727161");
        g("$", 8, "8a6c2c0a08268684826020 02,4d4f".replace(" ", "").replace("4d4f", "404c"));
        g("#", 8, "202c,606c,0484,0888");
        g("(", 3, "3c1a1230");
        g(")", 3, "0c2a2200");
        g("*", 6, "3339,1458,1854");
        g("=", 6, "1454,1858");
        g("_", 7, "0070");
        g("~", 7, "052737556 7".replace(" ", ""));
        g("<", 6, "5b0651");
        g(">", 6, "0b5601");
        g(" ", 5, "");

        ICONS.put("spade", "w:p6,12 1.5,7 1,4.5 2.5,3 4.5,3 6,4.5 7.5,3 9.5,3 11,4.5 10.5,7 6,12;w:p6,4.5 5.4,1.5 4,0 8,0 6.6,1.5 6,4.5");
        ICONS.put("heart", "r:p6,1 1.2,6 0.8,9 2.4,11 4.6,11 6,9.2 7.4,11 9.6,11 11.2,9 10.8,6 6,1");
        ICONS.put("diamond", "r:p6,12 10,6 6,0 2,6 6,12");
        ICONS.put("club", "w:o6,9,2.6;w:o3.1,5,2.6;w:o8.9,5,2.6;w:p6,5.5 5.4,1.6 4,0 8,0 6.6,1.6 6,5.5");
        ICONS.put("star", "y:p6,12 7.6,7.6 12,7.4 8.5,4.6 9.8,0.2 6,2.8 2.2,0.2 3.5,4.6 0,7.4 4.4,7.6 6,12");
        ICONS.put("snowflake", "c:p6,0 6,12;c:p0.8,3 11.2,9;c:p0.8,9 11.2,3;c:p4.4,1.4 6,3 7.6,1.4;c:p4.4,10.6 6,9 7.6,10.6;c:p1,5.4 2.9,4.2 2.4,2;c:p11,6.6 9.1,7.8 9.6,10;c:p1,6.6 2.9,7.8 2.4,10;c:p11,5.4 9.1,4.2 9.6,2");
        ICONS.put("bell", "y:p1,2.4 2.6,4.4 3,8.4 4.6,10.4 6,10.8 7.4,10.4 9,8.4 9.4,4.4 11,2.4 1,2.4;y:o6,1.1,1;y:p6,10.8 6,12");
        ICONS.put("dice", "w:p1,1 1,8 8,8 8,1 1,1;w:p1,8 4,11 11,11 8,8;w:p11,11 11,4 8,1;r:o2.8,6.2,0.6;r:o4.5,4.5,0.6;r:o6.2,2.8,0.6;r:o9.6,6.4,0.5");
        ICONS.put("chip", "r:o6,6,5.8;w:o6,6,3.6;w:p6,9.6 6,11.8;w:p6,0.2 6,2.4;w:p0.2,6 2.4,6;w:p9.6,6 11.8,6;y:p6,8 4.4,6 6,4 7.6,6 6,8");
        ICONS.put("cards", "w:p1,1.5 1,10 6.4,10 6.4,1.5 1,1.5;w:p7.2,10.6 11.4,9.2 8.6,1 7,1.5;r:p3.7,8 2.2,5.8 3.7,3.6 5.2,5.8 3.7,8");
        ICONS.put("seven", "r:p1.5,11 10.5,11 5.6,0.4;r:p1.5,11 1.5,8.6 7.2,8.6");
        ICONS.put("wheel", "y:o6,6,5.8;r:o6,6,4.2;w:o6,6,1.2;y:p6,7.2 6,10.2;y:p6,1.8 6,4.8;y:p1.8,6 4.8,6;y:p7.2,6 10.2,6;w:o9.6,9.2,0.7");
        ICONS.put("cocktail", "c:p0.6,11 11.4,11 6,5 0.6,11;c:p6,5 6,0.6;c:p3,0.4 9,0.4;p:p2.6,9 9.4,9;g:o8.6,11.2,1;g:p9.4,12 5.6,7.4");
        ICONS.put("wine", "w:p2.6,11.6 2.4,8 4,5.6 6,5 8,5.6 9.6,8 9.4,11.6 2.6,11.6;w:p6,5 6,0.6;w:p3.4,0.4 8.6,0.4;r:p2.6,8.8 9.4,8.8");
        ICONS.put("beer", "y:p2,0.6 2,8.6 8,8.6 8,0.6 2,0.6;y:p8,7 10.6,7 10.6,2.4 8,2.4;w:p1.4,8.8 1.6,10.4 3.2,11.4 5,10.6 6.6,11.4 8.4,10.4 8.6,8.8;y:p4,2.4 4,6.8;y:p6,2.4 6,6.8");
        ICONS.put("champagne", "y:p3,11.6 3.4,6 5,4.4 7,4.4 8.6,6 9,11.6;y:p5,4.4 5.4,0.6;y:p6.6,0.6 7,4.4;y:p3.6,0.4 8.4,0.4;w:o5,7.4,0.5;w:o7,9,0.5;w:o5.4,10.6,0.5");
        ICONS.put("crown", "y:p1,1.4 0.6,9 3.6,6 6,11 8.4,6 11.4,9 11,1.4 1,1.4;y:p1,3.2 11,3.2;r:o6,11.6,0.6");
        ICONS.put("firework", "y:p6,7.4 6,11.8;r:p7,7 10,10.4;c:p7.4,6 11.8,6;p:p7,5 10,1.8;y:p6,4.6 6,0.4;c:p5,5 2,1.8;r:p4.6,6 0.2,6;p:p5,7 2,10.4");
        ICONS.put("gift", "r:p1,0.6 1,7 11,7 11,0.6 1,0.6;r:p0.6,7 0.6,9 11.4,9 11.4,7 0.6,7;y:p6,0.6 6,9;y:p6,9 3.4,11.8 2,10.4 6,9 10,10.4 8.6,11.8 6,9");
        ICONS.put("tree", "g:p6,11 3.4,7.4 4.6,7.4 2,4.2 3.6,4.2 0.8,1.4 11.2,1.4 8.4,4.2 10,4.2 7.4,7.4 8.6,7.4 6,11;y:o6,11.6,0.5;o:p5.2,1.4 5.2,0 6.8,0 6.8,1.4");
        ICONS.put("music", "p:o2.8,1.8,1.7;p:o9,2.8,1.7;p:p4.5,1.8 4.5,10.4 10.7,11.4 10.7,2.8;p:p4.5,8.6 10.7,9.6");
        ICONS.put("arrow_right", "p0.6,6 11,6;p7.4,9.6 11,6 7.4,2.4");
        ICONS.put("arrow_left", "p11.4,6 1,6;p4.6,9.6 1,6 4.6,2.4");
        ICONS.put("arrow_up", "p6,0.6 6,11;p2.4,7.4 6,11 9.6,7.4");
        ICONS.put("arrow_down", "p6,11.4 6,1;p2.4,4.6 6,1 9.6,4.6");
    }

    private static final Map<Integer, String> SYMBOLS = Map.ofEntries(Map.entry(0x2660, "spade"), Map.entry(0x2665, "heart"), Map.entry(0x2666, "diamond"),
            Map.entry(0x2663, "club"), Map.entry(0x2605, "star"), Map.entry(0x2744, "snowflake"), Map.entry(0x2192, "arrow_right"), Map.entry(0x2190, "arrow_left"),
            Map.entry(0x2191, "arrow_up"), Map.entry(0x2193, "arrow_down"), Map.entry(0x266A, "music"));

    private static int palette(char c) {
        return switch (c) {
            case 'r' -> 0xFF3B30;
            case 'y' -> 0xFFC93C;
            case 'g' -> 0x3DDC6A;
            case 'b' -> 0x3B82FF;
            case 'w' -> 0xFFF4E0;
            case 'o' -> 0xFF8A2A;
            case 'p' -> 0xFF4FA3;
            case 'c' -> 0x45D8FF;
            default -> -1;
        };
    }

    /** 한 줄. bitmap = 획을 그려 두지 않은 글자의 점 글꼴 (없으면 null 을 준다). */
    public static Line line(String text, IntFunction<Bitmap> bitmap) {
        List<Stroke> out = new ArrayList<>();
        float x = 0, gap = 0.22f;
        int index = 0;
        for (int i = 0; i < text.length(); ) {
            int c = text.codePointAt(i), used = Character.charCount(c);
            String icon = SYMBOLS.get(c);
            if (c == '{') {
                int end = text.indexOf('}', i);
                if (end > 0 && ICONS.containsKey(text.substring(i + 1, end))) {
                    icon = text.substring(i + 1, end);
                    used = end + 1 - i;
                }
            }
            float w;
            if (icon != null) {
                w = 1;
                icon(out, ICONS.get(icon), x, index);
            } else if (c < 128 && GLYPHS.containsKey((char) c)) {
                w = WIDTHS.get((char) c) / 12f;
                for (String s : GLYPHS.get((char) c).split(",")) {
                    for (int k = 0; k + 3 < s.length(); k += 2) {
                        out.add(new Stroke(x + d(s, k) / 12f, d(s, k + 1) / 12f, x + d(s, k + 2) / 12f, d(s, k + 3) / 12f, -1, index));
                    }
                }
            } else {
                Bitmap b = bitmap.apply(c);
                if (b == null) w = 0.4f;
                else {
                    // 한글은 획이 많아 영문보다 조금 크게 (점 하나 = 1/13)
                    w = b.width / 13f;
                    for (float[] s : trace(b)) out.add(new Stroke(x + s[0] / 13f, s[1] / 13f - 0.09f, x + s[2] / 13f, s[3] / 13f - 0.09f, -1, index));
                }
            }
            x += w + gap;
            i += used;
            index++;
        }
        return new Line(out, Math.max(0, x - gap));
    }

    private static int d(String s, int i) {
        return Character.digit(s.charAt(i), 16);
    }

    private static void icon(List<Stroke> out, String def, float x, int index) {
        for (String part : def.split(";")) {
            int rgb = -1;
            if (part.charAt(1) == ':') {
                rgb = palette(part.charAt(0));
                part = part.substring(2);
            }
            List<float[]> pts = new ArrayList<>();
            if (part.charAt(0) == 'o') {
                String[] a = part.substring(1).split(",");
                float cx = Float.parseFloat(a[0]), cy = Float.parseFloat(a[1]), r = Float.parseFloat(a[2]);
                int n = r > 3 ? 16 : r > 1.2 ? 10 : 6;
                for (int i = 0; i <= n; i++) pts.add(new float[]{cx + r * (float) Math.cos(Math.PI * 2 * i / n), cy + r * (float) Math.sin(Math.PI * 2 * i / n)});
            } else {
                for (String p : part.substring(1).split(" ")) {
                    String[] a = p.split(",");
                    pts.add(new float[]{Float.parseFloat(a[0]), Float.parseFloat(a[1])});
                }
            }
            for (int i = 0; i + 1 < pts.size(); i++) {
                float[] a = pts.get(i), b = pts.get(i + 1);
                out.add(new Stroke(x + a[0] / 12, a[1] / 12, x + b[0] / 12, b[1] / 12, rgb, index));
            }
        }
    }

    /** 점 글꼴의 획을 선분으로: 가로줄, 세로줄, 비스듬한 줄, 외톨이 점. 좌표는 점 가운데, y 는 아래에서 위로. */
    static List<float[]> trace(Bitmap b) {
        int h = b.rows.length, w = b.width;
        boolean[][] on = new boolean[h + 2][w + 2], used = new boolean[h + 2][w + 2];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) on[y + 1][x + 1] = (b.rows[y] >> (w - 1 - x) & 1) != 0;
        List<float[]> out = new ArrayList<>();
        for (int y = 1; y <= h; y++) for (int x = 1; x <= w; x++) {
            if (!on[y][x] || on[y][x - 1] || !on[y][x + 1]) continue;
            int e = x;
            while (on[y][e + 1]) e++;
            for (int k = x; k <= e; k++) used[y][k] = true;
            out.add(seg(x, y, e, y, h));
        }
        for (int x = 1; x <= w; x++) for (int y = 1; y <= h; y++) {
            if (!on[y][x] || on[y - 1][x] || !on[y + 1][x]) continue;
            int e = y;
            while (on[e + 1][x]) e++;
            for (int k = y; k <= e; k++) used[k][x] = true;
            out.add(seg(x, y, x, e, h));
        }
        for (int s = -1; s <= 1; s += 2) for (int y = 1; y <= h; y++) for (int x = 1; x <= w; x++) {
            if (!diagonal(on, x, y, s) || y > 1 && diagonal(on, x - s, y - 1, s)) continue;
            int n = 0;
            while (diagonal(on, x + s * n, y + n, s)) n++;
            for (int k = 0; k <= n; k++) used[y + k][x + s * k] = true;
            out.add(seg(x, y, x + s * n, y + n, h));
        }
        for (int y = 1; y <= h; y++) for (int x = 1; x <= w; x++) if (on[y][x] && !used[y][x]) out.add(seg(x, y, x, y, h));
        return out;
    }

    /** (x,y) 와 비스듬한 아래 점이 이어지고, 그 사이를 메우는 점이 없다. */
    private static boolean diagonal(boolean[][] on, int x, int y, int s) {
        if (x < 0 || x >= on[0].length || x + s < 0 || x + s >= on[0].length || y < 0 || y + 1 >= on.length) return false;
        return on[y][x] && on[y + 1][x + s] && !on[y][x + s] && !on[y + 1][x];
    }

    private static float[] seg(int x0, int y0, int x1, int y1, int h) {
        return new float[]{x0 - 0.5f, h - y0 + 0.5f, x1 - 0.5f, h - y1 + 0.5f};
    }
}
