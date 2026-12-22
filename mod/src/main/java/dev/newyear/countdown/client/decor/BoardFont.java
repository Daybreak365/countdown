package dev.newyear.countdown.client.decor;

import com.mojang.blaze3d.platform.NativeImage;
import dev.newyear.countdown.NewYearCountdown;
import dev.newyear.countdown.decor.NeonText;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * 순위 전광판의 글자. 영문·숫자는 게임의 굵은 8점 글꼴(닉네임이 게임에서 보이는 그대로), 한글은 유니폰트를 반으로 줄여 획을 조금 굵게 쓴다.
 * 글자마다 네모 몇 개로 묶어 두고 되풀이해 쓴다. 좌표의 단위는 8점 글꼴의 한 점, 글자 높이는 8점.
 */
final class BoardFont {
    private BoardFont() {}

    /** 네모들 {x0, y0, x1, y1} (y 는 아래에서 위로)와 다음 글자까지의 폭. */
    private record Glyph(float[][] boxes, float advance) {}

    private static final Map<Integer, Glyph> GLYPHS = new HashMap<>();
    private static final Map<String, int[][]> IMAGES = new HashMap<>();
    private static final Glyph SPACE = new Glyph(new float[0][], 4);

    static void forget() {
        GLYPHS.clear();
        IMAGES.clear();
    }

    /** 유니폰트를 아직 읽는 중이면 false: 글자가 빈 채로 굳지 않게 다시 만든다. */
    static boolean ready() {
        return PixelFont.glyph('가') != null;
    }

    private static Glyph glyph(int c) {
        if (c == ' ') return SPACE;
        Glyph g = GLYPHS.get(c);
        if (g != null) return g;
        if (c > 32 && c < 127) {
            int[][] img = image("minecraft", "textures/font/ascii.png");
            int s = img.length / 16, x0 = c % 16 * s, y0 = c / 16 * s, w = 0;
            boolean[][] on = new boolean[8][8];
            if (s >= 8) for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) if (img[y0 + y * s / 8][x0 + x * s / 8] >>> 24 > 127) {
                on[y][x] = true;
                w = Math.max(w, x + 1);
            }
            g = new Glyph(merge(on, 1, 0, 1), w + 1);      // 8점 칸의 맨 아랫줄은 g·y 의 꼬리
        } else {
            NeonText.Bitmap b = PixelFont.glyph(c);
            if (b == null) return SPACE;
            boolean[][] on = new boolean[16][b.width()];
            for (int y = 0; y < 16; y++) for (int x = 0; x < b.width(); x++) on[y][x] = (b.rows()[y] >> (b.width() - 1 - x) & 1) != 0;
            g = new Glyph(merge(on, 0.62f, -0.9f, 1.22f), b.width() * 0.62f + 1);
        }
        GLYPHS.put(c, g);
        return g;
    }

    /** 켜진 점들을 되도록 적은 네모로. fat = 네모를 이만큼 넓혀 획을 굵게 (1 이면 그대로). */
    private static float[][] merge(boolean[][] on, float px, float drop, float fat) {
        List<float[]> out = new ArrayList<>();
        int h = on.length, w = on[0].length;
        boolean[][] used = new boolean[h][w];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            if (!on[y][x] || used[y][x]) continue;
            int a = 1, b = 1;
            while (x + a < w && on[y][x + a] && !used[y][x + a]) a++;
            grow:
            while (y + b < h) {
                for (int i = 0; i < a; i++) if (!on[y + b][x + i] || used[y + b][x + i]) break grow;
                b++;
            }
            for (int i = 0; i < b; i++) for (int k = 0; k < a; k++) used[y + i][x + k] = true;
            float e = (fat - 1) / 2 * px;
            out.add(new float[]{x * px - e, (h - y - b) * px + drop - e, (x + a) * px + e, (h - y) * px + drop + e});
        }
        return out.toArray(new float[0][]);
    }

    /** 한 줄의 폭 (점). */
    static float width(String s) {
        float w = 0;
        for (int c : s.codePoints().toArray()) w += glyph(c).advance;
        return Math.max(0, w - 1);
    }

    /** (x, y) = 글자의 왼쪽 아래, px = 한 점의 크기. */
    static void draw(DecorMesh m, Frame f, String s, float x, float y, float px, float z, int argb, long anim) {
        for (int c : s.codePoints().toArray()) {
            Glyph g = glyph(c);
            for (float[] b : g.boxes) m.plate(DecorMesh.SOLID, f, "mat/white", x + b[0] * px, y + b[1] * px, x + b[2] * px, y + b[3] * px, z, argb, anim);
            x += g.advance * px;
        }
    }

    /** 폭 room 안에 들어갈 때까지 뒤를 잘라 … 을 붙인다. */
    static String clip(String s, float room) {
        if (width(s) <= room + 0.01f) return s;
        int[] c = s.codePoints().toArray();
        for (int n = c.length - 1; n > 0; n--) {
            String t = new String(c, 0, n) + "..";
            if (width(t) <= room) return t;
        }
        return "";
    }

    // ------------------------------------------------------------------ 점 그림

    /** 그림 파일을 [줄][칸] argb 로. 읽지 못하면 빈 그림. */
    private static int[][] image(String space, String path) {
        return IMAGES.computeIfAbsent(space + ":" + path, k -> {
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(Identifier.fromNamespaceAndPath(space, path)); NativeImage img = NativeImage.read(in)) {
                int[][] out = new int[img.getHeight()][img.getWidth()];
                for (int y = 0; y < out.length; y++) for (int x = 0; x < out[y].length; x++) out[y][x] = img.getPixel(x, y);
                return out;
            } catch (IOException e) {
                NewYearCountdown.LOGGER.error("[꾸미기] 전광판 그림을 읽지 못했습니다: {}", path, e);
                return new int[1][1];
            }
        });
    }

    /** 흰 주사위 (눈 다섯). */
    static void die(DecorMesh m, Frame f, float x, float y, float size, float z, long anim) {
        float p = size / 11;
        m.plate(DecorMesh.SOLID, f, "mat/white", x - 5.5f * p, y - 4.5f * p, x + 5.5f * p, y + 4.5f * p, z, 0xFFB9B2A4, anim);
        m.plate(DecorMesh.SOLID, f, "mat/white", x - 4.5f * p, y - 5.5f * p, x + 4.5f * p, y + 5.5f * p, z + 0.002f, 0xFFB9B2A4, anim);
        m.plate(DecorMesh.SOLID, f, "mat/white", x - 4.5f * p, y - 4.5f * p, x + 4.5f * p, y + 4.5f * p, z + 0.004f, 0xFFF6F1E4, anim);
        for (int[] d : new int[][]{{0, 0}, {-3, -3}, {3, -3}, {-3, 3}, {3, 3}}) {
            float r = 1.1f * p, cx = x + d[0] * p, cy = y + d[1] * p;
            m.plate(DecorMesh.SOLID, f, "mat/white", cx - r, cy - r, cx + r, cy + r, z + 0.006f, 0xFF7A1E2C, anim);
        }
    }

    /** 모드의 점 그림 하나를 (x, y) 가운데에 한 변 size 로. */
    static void picture(DecorMesh m, Frame f, String path, float x, float y, float size, float z, long anim) {
        int[][] img = image("newyearcountdown", path);
        int h = img.length, w = img[0].length;
        float p = size / Math.max(w, h), x0 = x - w * p / 2, y1 = y + h * p / 2;
        for (int j = 0; j < h; j++) for (int i = 0; i < w; ) {
            int c = img[j][i], n = 1;
            while (i + n < w && img[j][i + n] == c) n++;
            if (c >>> 24 > 127) m.plate(DecorMesh.SOLID, f, "mat/white", x0 + i * p, y1 - (j + 1) * p, x0 + (i + n) * p, y1 - j * p, z, 0xFF000000 | c, anim);
            i += n;
        }
    }
}
