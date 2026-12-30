package dev.newyear.countdown.client;

import java.util.Random;

/**
 * 크기를 마음대로 정하는 오미쿠지 종이: 옅은 얼룩과 섬유결, 접었다 편 자국, 물결 테두리와 칸의 줄.
 * 운세 종이의 그림(tools/omikuji/textures.py 의 paper, Lines)과 같은 모양이고, 해상도도 같다. 자리는 단위로 준다.
 */
final class OmikujiSheet {
    /** 단위당 픽셀. */
    static final int K = 2;
    private static final int INK = 0x2C282A, FOLD = 61;
    private static final float AMP = 1.3f, PERIOD = 5f, WAVE = 0.95f, LINE = 0.6f;

    final OmikujiCanvas.Image image;
    private final int[] px;
    private final int w, h;

    /** @param tint 종이색 (rgb) */
    OmikujiSheet(int width, int height, int tint) {
        w = width * K;
        h = height * K;
        px = new int[w * h];
        image = new OmikujiCanvas.Image(px, w, h);
        Random rnd = new Random(7);
        float[][] wide = grid(rnd, 60), fine = grid(rnd, 5);
        for (int y = 0; y < h; y++) {
            int fold = Math.round(y / (float) (FOLD * K));          // 가장 가까운 접은 줄. 줄마다 밝기가 번갈아 바뀐다
            int d = y - fold * FOLD * K;
            boolean folded = fold > 0 && fold * FOLD * K < h - 20;
            float shade = folded ? (fold % 2 == 1 ? 0.022f : -0.022f) * (float) Math.exp(-Math.abs(d) / 26f) * Math.signum(d) - (d == 0 || d == -1 ? 0.035f : 0) : 0;
            for (int x = 0; x < w; x++) {
                float v = 0.955f + shade + noise(wide, x, y, 60) * 0.02f + noise(fine, x, y, 5) * 0.012f + (rnd.nextFloat() - 0.5f) * 0.012f;
                px[y * w + x] = paint(v, v * 0.992f, v * 0.965f, tint);
            }
        }
        for (int i = (int) (260L * w * h / (400 * 980)); i > 0; i--) {      // 섬유
            float x = rnd.nextInt(w), y = rnd.nextInt(h), a = rnd.nextFloat() * (float) Math.PI, c = 214 + rnd.nextInt(18);
            for (int n = 4 + rnd.nextInt(10); n > 0; n--, x += (float) Math.cos(a), y += (float) Math.sin(a)) {
                if (x >= 0 && x < w && y < h) px[(int) y * w + (int) x] = paint(c / 255, (c - 3) / 255, (c - 10) / 255, tint);
            }
        }
        for (int x = 0; x < w; x++) px[x] = px[(h - 1) * w + x] = paint(0.804f, 0.776f, 0.722f, tint);
        for (int y = 0; y < h; y++) px[y * w] = px[y * w + w - 1] = paint(0.804f, 0.776f, 0.722f, tint);
    }

    private static int paint(float r, float g, float b, int tint) {
        return 0xFF000000 | level(r, tint >> 16) << 16 | level(g, tint >> 8) << 8 | level(b, tint);
    }

    private static int level(float v, int tint) {
        return Math.round(Math.clamp(v, 0f, 1f) * (tint & 255));
    }

    private float[][] grid(Random rnd, int cell) {
        float[][] g = new float[h / cell + 2][w / cell + 2];
        for (float[] row : g) for (int i = 0; i < row.length; i++) row[i] = rnd.nextFloat() - 0.5f;
        return g;
    }

    private static float noise(float[][] g, int x, int y, int cell) {
        int i = x / cell, j = y / cell;
        float u = x % cell / (float) cell, v = y % cell / (float) cell;
        u = u * u * (3 - 2 * u);
        v = v * v * (3 - 2 * v);
        return (g[j][i] * (1 - u) + g[j][i + 1] * u) * (1 - v) + (g[j + 1][i] * (1 - u) + g[j + 1][i + 1] * u) * v;
    }

    /** 물결 테두리. */
    void frame(float x0, float y0, float x1, float y1) {
        wave(x0, y0, x1, y0);
        wave(x0, y1, x1, y1);
        wave(x0, y0, x0, y1);
        wave(x1, y0, x1, y1);
    }

    /** 가로나 세로로 곧은 줄. */
    void line(float x0, float y0, float x1, float y1) {
        stroke(x0, y0, x1, y1, 0, LINE);
    }

    void wave(float x0, float y0, float x1, float y1) {
        stroke(x0, y0, x1, y1, AMP, WAVE);
    }

    private void stroke(float x0, float y0, float x1, float y1, float amp, float thick) {
        boolean across = y0 == y1;
        float from = across ? x0 : y0, to = across ? x1 : y1, mid = across ? y0 : x0;
        float turn = 2 * (float) Math.PI / ((to - from) / Math.round((to - from) / PERIOD));      // 귀퉁이에서 물결이 딱 맞게
        int reach = (int) Math.ceil((amp + thick) * K) + 1, m = Math.round(mid * K);
        for (int a = Math.round(from * K); a < Math.round(to * K); a++) {
            float q = (a + 0.5f) / K - from, off = amp * (float) Math.sin(q * turn), slope = amp * turn * (float) Math.cos(q * turn);
            for (int b = m - reach; b <= m + reach; b++) {
                float away = Math.abs((b + 0.5f) / K - mid - off) / (float) Math.sqrt(1 + slope * slope);
                float cover = Math.clamp((thick / 2 - away) * K + 0.5f, 0f, 1f);
                int x = across ? a : b, y = across ? b : a;
                if (cover > 0 && x >= 0 && y >= 0 && x < w && y < h) px[y * w + x] = OmikujiCanvas.mix(px[y * w + x], INK, cover);
            }
        }
    }
}
