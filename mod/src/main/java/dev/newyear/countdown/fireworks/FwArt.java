package dev.newyear.countdown.fireworks;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import javax.imageio.ImageIO;

/**
 * 서버에서 글자·그림을 불꽃 점({@link FwDots})으로 굽는다. 클라이언트는 구운 점만 받으므로 글꼴·그림 파일이 없어도 된다.
 *
 * <ul>
 * <li>글자: 5×7 점 글꼴에 없는 글자(한글 등)는 서버 글꼴(맑은 고딕 등)로 그려 칸마다 덮인 정도로 점을 찍는다.</li>
 * <li>그림: 투명 배경이면 그대로, 아니면 테두리와 같은 색 배경을 지운 뒤 칸마다 평균색으로 점을 찍는다.
 *     거의 검은 그림(선화·글씨)은 cue 의 색 한 가지로 터뜨린다.</li>
 * </ul>
 */
public final class FwArt {
    private FwArt() {}

    /** 그림의 긴 쪽 칸 수 기본값과 최댓값. */
    public static final int PICTURE_SIDE = 44, PICTURE_MAX_SIDE = 64;
    /** 글자 한 줄의 높이(칸). 점이 너무 많으면 줄인다. */
    private static final int[] LINE_CELLS = {14, 12, 10, 9, 8};
    private static final int CELL_PX = 4;

    // ------------------------------------------------------------------ 대본 굽기

    /**
     * 대본의 cue 가운데 picture(이름)·image(그림 파일)·한글 등 text 를 dots 로 바꾼 JSON. 바꿀 것이 없으면 그대로.
     * 구운 cue 는 type 이 shape 가 되고, text 는 label 로 옮긴다 (옛 클라이언트가 모르는 글자로 대본을 거부하지 않게).
     */
    public static String bake(String json, Function<String, FwDots> pictures, Path imageDir, List<String> notes) {
        if (json == null || !(json.contains("\"picture\"") || json.contains("\"image\"") || json.contains("\"text\""))) return json;
        JsonObject root;
        try {
            root = JsonParser.parseString(json).getAsJsonObject();
        } catch (RuntimeException e) {
            return json;
        }
        if (!root.has("cues") || !root.get("cues").isJsonArray()) return json;
        boolean changed = false;
        JsonArray cues = root.getAsJsonArray("cues");
        for (JsonElement e : cues) {
            if (!e.isJsonObject()) continue;
            JsonObject c = e.getAsJsonObject();
            if (c.has("dots")) continue;
            FwDots d = null;
            if (c.has("picture")) {
                String name = c.get("picture").getAsString();
                d = pictures == null ? null : pictures.apply(name);
                if (d == null && notes != null) notes.add("그림 '" + name + "' 을 찾지 못했습니다");
            } else if (c.has("image")) {
                String name = c.get("image").getAsString();
                d = file(imageDir, name, (int) num(c, "pixels", PICTURE_SIDE));
                if (d == null && notes != null) notes.add("그림 파일 '" + name + "' 을 읽지 못했습니다 (" + imageDir + ")");
            } else if (c.has("text") && !FwFont.supportsAll(c.get("text").getAsString())) {
                d = text(c.get("text").getAsString());
                if (d == null && notes != null) notes.add("글자 '" + c.get("text").getAsString() + "' 을 그릴 글꼴이 없습니다");
            }
            if (d == null) continue;
            c.addProperty("dots", d.encode());
            if (c.has("text")) c.add("label", c.remove("text"));
            c.addProperty("type", "shape");
            changed = true;
        }
        return changed ? root.toString() : json;
    }

    private static double num(JsonObject o, String k, double def) {
        try {
            return o.has(k) ? o.get(k).getAsDouble() : def;
        } catch (RuntimeException e) {
            return def;
        }
    }

    // ------------------------------------------------------------------ 글자

    private static final Map<String, FwDots> TEXT_CACHE = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, FwDots> e) {
            return size() > 32;
        }
    };

    /** 글자를 점으로. 여러 줄은 '\n' 또는 '|'. 그릴 글꼴이 없으면 null. */
    public static synchronized FwDots text(String text) {
        if (text == null || text.isBlank()) return null;
        String key = text.strip();
        FwDots hit = TEXT_CACHE.get(key);
        if (hit != null) return hit;
        List<String> lines = new ArrayList<>();
        for (String l : key.replace('|', '\n').split("\n")) {
            String s = l.strip();
            if (!s.isEmpty()) lines.add(s.length() > 24 ? s.substring(0, 24) : s);
            if (lines.size() == 4) break;
        }
        if (lines.isEmpty()) return null;
        FwDots out = null;
        try {
            Font base = fontFor(String.join("", lines));
            if (base == null) return null;
            for (int cells : LINE_CELLS) {
                out = rasterText(lines, base.deriveFont(Font.BOLD, cells * CELL_PX * 1.05f), cells);
                if (out != null && out.n <= FwDots.MAX) break;
            }
        } catch (Throwable t) {
            // 글꼴 설정이 없는 서버(AWT 글꼴 오류): 그릴 수 없는 글자로 다룬다
            return null;
        }
        if (out == null || out.n == 0 || out.n > FwDots.MAX) return null;
        TEXT_CACHE.put(key, out);
        return out;
    }

    private static FwDots rasterText(List<String> lines, Font font, int lineCells) {
        BufferedImage probe = new BufferedImage(1, 1, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D pg = probe.createGraphics();
        FontMetrics fm = pg.getFontMetrics(font);
        pg.dispose();
        int lineH = lineCells * CELL_PX, gap = Math.max(CELL_PX, lineH / 4);
        int w = 0;
        for (String l : lines) w = Math.max(w, fm.stringWidth(l));
        w += CELL_PX * 2;
        int h = lines.size() * lineH + (lines.size() - 1) * gap + CELL_PX * 2;
        if (w / CELL_PX > 250 || h / CELL_PX > 250) return null;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_BYTE_GRAY);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setFont(font);
        g.setColor(java.awt.Color.WHITE);
        for (int i = 0; i < lines.size(); i++) {
            String l = lines.get(i);
            int top = CELL_PX + i * (lineH + gap);
            // 글자 높이(ascent 쪽)를 줄 칸 가운데에 맞춘다
            int baseY = top + (lineH + fm.getAscent() - fm.getDescent()) / 2;
            g.drawString(l, (w - fm.stringWidth(l)) / 2, baseY);
        }
        g.dispose();
        int gw = w / CELL_PX, gh = h / CELL_PX;
        var raster = img.getRaster();
        int[] px = new int[CELL_PX * CELL_PX];
        List<int[]> pts = new ArrayList<>();
        for (int cy = 0; cy < gh; cy++) {
            for (int cx = 0; cx < gw; cx++) {
                raster.getSamples(cx * CELL_PX, cy * CELL_PX, CELL_PX, CELL_PX, 0, px);
                int sum = 0;
                for (int v : px) sum += v;
                if (sum >= 0.36 * 255 * px.length) pts.add(new int[]{cx, gh - 1 - cy});
            }
        }
        return pack(pts, null, gw, gh);
    }

    private static Set<String> families;

    /** 글자를 모두 그릴 수 있는 글꼴: 한글 글꼴을 먼저 찾고, 없으면 논리 글꼴. */
    static Font fontFor(String text) {
        if (families == null) {
            try {
                families = Set.of(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames(Locale.ROOT));
            } catch (Throwable t) {
                families = Set.of();
            }
        }
        for (String name : List.of("Malgun Gothic", "맑은 고딕", "Apple SD Gothic Neo", "AppleGothic", "NanumGothic", "NanumBarunGothic",
                "Noto Sans CJK KR", "Noto Sans KR", "Source Han Sans KR", "UnDotum", "Gulim", "Dotum")) {
            if (!families.contains(name)) continue;
            Font f = new Font(name, Font.BOLD, 32);
            if (f.canDisplayUpTo(text) == -1) return f;
        }
        for (String name : List.of(Font.SANS_SERIF, Font.DIALOG)) {
            Font f = new Font(name, Font.BOLD, 32);
            if (f.canDisplayUpTo(text) == -1) return f;
        }
        return null;
    }

    // ------------------------------------------------------------------ 그림

    /** 그림 파일(png·jpg·gif·bmp)을 점으로. 이름에 폴더가 들어가거나 읽지 못하면 null. */
    public static FwDots file(Path dir, String name, int side) {
        if (dir == null || name == null || name.isBlank() || name.contains("/") || name.contains("\\") || name.contains("..")) return null;
        Path p = dir.resolve(name);
        if (!Files.isRegularFile(p)) {
            for (String ext : List.of(".png", ".jpg", ".jpeg", ".gif", ".bmp")) {
                if (Files.isRegularFile(dir.resolve(name + ext))) {
                    p = dir.resolve(name + ext);
                    break;
                }
            }
        }
        try {
            if (!Files.isRegularFile(p) || Files.size(p) > 16L << 20) return null;
            BufferedImage img = ImageIO.read(p.toFile());
            return img == null ? null : image(img, side);
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    /** 그림을 점으로. side = 긴 쪽 칸 수 (12~64). */
    public static FwDots image(BufferedImage src, int side) {
        side = Math.max(12, Math.min(PICTURE_MAX_SIDE, side));
        BufferedImage img = fitArgb(src, 256);
        int w = img.getWidth(), h = img.getHeight();
        int[] argb = img.getRGB(0, 0, w, h, null, 0, w);
        boolean[] fg = foreground(argb, w, h);
        // 남은 부분만 잘라 쓴다
        int x0 = w, x1 = -1, y0 = h, y1 = -1;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            if (!fg[y * w + x]) continue;
            x0 = Math.min(x0, x);
            x1 = Math.max(x1, x);
            y0 = Math.min(y0, y);
            y1 = Math.max(y1, y);
        }
        if (x1 < 0) return null;
        int bw = x1 - x0 + 1, bh = y1 - y0 + 1;
        for (int s = side; s >= 12; s = (int) (s * 0.85)) {
            double cell = Math.max(bw, bh) / (double) s;
            int gw = Math.max(1, (int) Math.ceil(bw / cell)), gh = Math.max(1, (int) Math.ceil(bh / cell));
            List<int[]> pts = new ArrayList<>();
            List<Integer> cols = new ArrayList<>();
            for (int cy = 0; cy < gh; cy++) {
                for (int cx = 0; cx < gw; cx++) {
                    int sx0 = x0 + (int) (cx * cell), sx1 = Math.min(x1 + 1, x0 + (int) Math.ceil((cx + 1) * cell));
                    int sy0 = y0 + (int) (cy * cell), sy1 = Math.min(y1 + 1, y0 + (int) Math.ceil((cy + 1) * cell));
                    long r = 0, g = 0, b = 0;
                    int on = 0, all = 0;
                    for (int y = sy0; y < sy1; y++) for (int x = sx0; x < sx1; x++) {
                        all++;
                        if (!fg[y * w + x]) continue;
                        int c = argb[y * w + x];
                        r += (c >> 16) & 255;
                        g += (c >> 8) & 255;
                        b += c & 255;
                        on++;
                    }
                    if (all == 0 || on < all * 0.45) continue;
                    pts.add(new int[]{cx, gh - 1 - cy});
                    cols.add((int) (r / on) << 16 | (int) (g / on) << 8 | (int) (b / on));
                }
            }
            if (pts.size() > FwDots.MAX) continue;
            return colour(pts, cols, gw, gh);
        }
        return null;
    }

    /** 작은 그림(텍스처 등) 그대로: 픽셀 하나 = 점 하나. 반투명 아래는 버린다. */
    public static FwDots pixels(int w, int h, int[] argb) {
        List<int[]> pts = new ArrayList<>();
        List<Integer> cols = new ArrayList<>();
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int c = argb[y * w + x];
            if ((c >>> 24) < 128) continue;
            pts.add(new int[]{x, h - 1 - y});
            cols.add(c & 0xFFFFFF);
        }
        if (pts.isEmpty() || pts.size() > FwDots.MAX) return null;
        return colour(pts, cols, w, h);
    }

    /**
     * 점마다 색을 붙인다. 밤하늘에 불꽃은 빛이라 검은 점은 보이지 않는다: 점 대부분이 어두우면(선화·검은 글씨) cue 색 한 가지로,
     * 아니면 아주 어두운 점만 빼고 제 색으로.
     */
    private static FwDots colour(List<int[]> pts, List<Integer> cols, int gw, int gh) {
        int dark = 0;
        for (int c : cols) if (value(c) < 0.25) dark++;
        if (dark > cols.size() * 0.6) return pack(pts, null, gw, gh);
        List<int[]> keep = new ArrayList<>();
        List<Integer> kc = new ArrayList<>();
        for (int i = 0; i < pts.size(); i++) {
            if (value(cols.get(i)) < 0.12) continue;
            keep.add(pts.get(i));
            kc.add(cols.get(i));
        }
        if (keep.isEmpty()) return pack(pts, null, gw, gh);
        int[] rgb = new int[kc.size()];
        for (int i = 0; i < rgb.length; i++) rgb[i] = kc.get(i);
        return pack(keep, rgb, gw, gh);
    }

    private static double value(int c) {
        return Math.max((c >> 16) & 255, Math.max((c >> 8) & 255, c & 255)) / 255.0;
    }

    /** 칸 좌표를 가운데 0 으로 옮겨 담는다. */
    private static FwDots pack(List<int[]> pts, int[] rgb, int gw, int gh) {
        int n = Math.min(pts.size(), FwDots.MAX + 1);
        byte[] x = new byte[n], y = new byte[n];
        int ox = gw / 2, oy = gh / 2;
        for (int i = 0; i < n; i++) {
            x[i] = (byte) Math.max(-127, Math.min(127, pts.get(i)[0] - ox));
            y[i] = (byte) Math.max(-127, Math.min(127, pts.get(i)[1] - oy));
        }
        return new FwDots(n, x, y, rgb == null ? null : Arrays.copyOf(rgb, n));
    }

    /** 긴 쪽이 max 를 넘지 않게 줄인 ARGB 그림. */
    public static BufferedImage fitArgb(BufferedImage src, int max) {
        double k = Math.min(1.0, max / (double) Math.max(src.getWidth(), src.getHeight()));
        int w = Math.max(1, (int) Math.round(src.getWidth() * k)), h = Math.max(1, (int) Math.round(src.getHeight() * k));
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    /**
     * 그릴 부분: 투명한 곳이 있으면 불투명한 곳, 아니면 테두리와 비슷한 색으로 이어진 배경을 뺀 곳.
     * 테두리 색이 고르지 않으면(배경이 복잡한 사진) 전부.
     */
    public static boolean[] foreground(int[] argb, int w, int h) {
        boolean[] fg = new boolean[w * h];
        int clear = 0;
        for (int i = 0; i < argb.length; i++) {
            fg[i] = (argb[i] >>> 24) >= 128;
            if (!fg[i]) clear++;
        }
        if (clear > argb.length / 50) return fg;
        // 테두리 색의 가운데 값
        List<Integer> border = new ArrayList<>();
        for (int x = 0; x < w; x++) {
            border.add(argb[x]);
            border.add(argb[(h - 1) * w + x]);
        }
        for (int y = 1; y < h - 1; y++) {
            border.add(argb[y * w]);
            border.add(argb[y * w + w - 1]);
        }
        int[] med = new int[3];
        for (int ch = 0; ch < 3; ch++) {
            int shift = 16 - ch * 8;
            int[] v = border.stream().mapToInt(c -> (c >> shift) & 255).sorted().toArray();
            med[ch] = v[v.length / 2];
        }
        int near = 0;
        for (int c : border) if (dist(c, med) < 60) near++;
        Arrays.fill(fg, true);
        if (near < border.size() * 0.55) return fg;
        ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int x = 0; x < w; x++) {
            q.add(x);
            q.add((h - 1) * w + x);
        }
        for (int y = 0; y < h; y++) {
            q.add(y * w);
            q.add(y * w + w - 1);
        }
        while (!q.isEmpty()) {
            int i = q.poll();
            if (!fg[i] || dist(argb[i], med) >= 60) continue;
            fg[i] = false;
            int x = i % w, y = i / w;
            if (x > 0) q.add(i - 1);
            if (x < w - 1) q.add(i + 1);
            if (y > 0) q.add(i - w);
            if (y < h - 1) q.add(i + w);
        }
        return fg;
    }

    private static double dist(int c, int[] m) {
        int dr = ((c >> 16) & 255) - m[0], dg = ((c >> 8) & 255) - m[1], db = (c & 255) - m[2];
        return Math.sqrt(dr * dr + dg * dg + db * db);
    }
}
