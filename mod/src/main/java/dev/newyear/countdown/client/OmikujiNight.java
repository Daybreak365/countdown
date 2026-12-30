package dev.newyear.countdown.client;

import java.util.Random;

/**
 * PDF 쪽의 바탕인 겨울밤 도트 그림: 띠로 나뉜 하늘, 오로라, 별, 눈 덮인 언덕과 전나무.
 * 쪽이 커지면 하늘이 길어진다. 오로라는 늘 위에, 언덕은 늘 바닥에 있다. 같은 크기면 늘 같은 그림이다.
 */
record OmikujiNight(int[] dots, int w, int h) {
    /** 도트 하나의 크기 (pt). */
    static final int DOT = 2;
    private static final int[] SKY = {0x0D1226, 0x10172F, 0x141E3A, 0x192646, 0x1F3053, 0x283C61, 0x344B70};
    private static final int[] BAYER = {0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5};
    private static final int[] BULBS = {0xFFD75E, 0xF06E64, 0x96E2C8};
    /** 이 크기(A4 가로)일 때의 별과 눈송이 수. */
    private static final int STARS = 230, FLAKES = 120, USUAL = 421 * 298;

    static OmikujiNight of(int w, int h) {
        OmikujiNight n = new OmikujiNight(new int[w * h], w, h);
        n.paint(new Random(2027));
        return n;
    }

    int at(int x, int y) {
        return dots[Math.min(h - 1, y) * w + Math.min(w - 1, x)];
    }

    private void paint(Random rnd) {
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            float dither = BAYER[y % 4 * 4 + x % 4] / 16f - 0.47f;
            int c = 0xFF000000 | SKY[Math.clamp((int) Math.floor(y / (float) h * 7.2f + dither * 0.55f), 0, 6)];
            c = aurora(c, x, y, 74, 16, 190, 0.34f, dither);
            dots[y * w + x] = aurora(c, x, y, 108, 12, 130, 0.22f, dither);
        }
        for (int i = (int) ((long) STARS * w * h / USUAL); i > 0; i--) {
            int x = 1 + rnd.nextInt(w - 2), y = (int) (Math.abs(rnd.nextGaussian()) * 0.42 * h) % (h - 68), c = rnd.nextInt(4) == 0 ? 0xFFECBE : 0xE2ECFF;
            float b = rnd.nextFloat();
            if (x < 170 && y > 12 && y < 46) continue;      // 이름 옆에서 점처럼 보이지 않게
            glow(x, y, c, 0.35f + 0.6f * b);
            if (b > 0.93f) {
                glow(x + 1, y, c, 0.35f);
                glow(x - 1, y, c, 0.35f);
                glow(x, y + 1, c, 0.35f);
                glow(x, y - 1, c, 0.35f);
            }
        }

        int[] top = hill(h - 51, 7, 60, 0.6, 0x465E86, 0x5C769E);
        for (int at = 6; at < w; at += 15) {
            int x = at + rnd.nextInt(9) - 4;
            if (x > 0 && x < w) pine(x, top[x] + 2, 3 + rnd.nextInt(3), 0x203852, 0x1B2F48, 0x708AAE);
        }
        top = hill(h - 30, 6, 48, 2.4, 0x96AED0, 0xB8CCE6);
        for (int at = 14; at < w; at += 38) {
            int x = at + rnd.nextInt(19) - 9, y = top[Math.clamp(x, 0, w - 1)], n = 4 + rnd.nextInt(4);
            pine(x, y + 3, n, 0x24584E, 0x1B4442, 0xE2ECF8);
            for (int i = 0; i < n - 1; i++) box(x + rnd.nextInt(2 * (n - i) + 1) - (n - i), y - 2 - i * 5, 1, 1, BULBS[i % 3]);
        }
        hill(h - 13, 4, 70, 1.0, 0xD6E2F3, 0xF2F7FF);
        for (int i = (int) ((long) FLAKES * w * h / USUAL); i > 0; i--) box(rnd.nextInt(w), 60 + rnd.nextInt(Math.max(1, h - 60)), 1, 1, 0xDEE8FA);
    }

    private static int aurora(int c, int x, int y, int base, int amp, int length, float strength, float dither) {
        double low = base + amp * Math.sin(x / (double) length * 6.28 + base) + 6 * Math.sin(x / 37.0);
        double up = 1 - (y < low ? (low - y) / 46 : (y - low) / 13);
        if (up <= 0) return c;
        double veil = Math.pow(up, 1.6) * (0.72 + 0.28 * Math.sin(x / 5.5 + Math.sin(x / 23.0) * 3));
        veil = Math.clamp(Math.round((veil + dither * 0.16) * 5) / 5.0, 0, 1);
        return OmikujiCanvas.mix(c, 0x46D8B0, (float) veil * strength);
    }

    private void glow(int x, int y, int color, float t) {
        if (x >= 0 && y >= 0 && x < w && y < h) dots[y * w + x] = OmikujiCanvas.mix(dots[y * w + x], color, t);
    }

    private void box(int x, int y, int bw, int bh, int color) {
        for (int j = Math.max(0, y); j < Math.min(h, y + bh); j++) for (int i = Math.max(0, x); i < Math.min(w, x + bw); i++) dots[j * w + i] = 0xFF000000 | color;
    }

    /** @return 자리마다 언덕의 높이 */
    private int[] hill(int base, double amp, double length, double phase, int color, int crest) {
        int[] top = new int[w];
        for (int x = 0; x < w; x++) {
            top[x] = (int) (base + amp * Math.sin(x / length + phase) + amp * 0.4 * Math.sin(x / length * 2.7));
            box(x, top[x], 1, h, color);
            box(x, top[x], 1, 2, crest);
        }
        return top;
    }

    private void pine(int x, int y, int n, int leaf, int dark, int snow) {
        box(x - 1, y - 2, 2, 4, 0x3E2E2C);
        for (int i = 0; i < n; i++) {                       // 아래 단부터
            int top = y - 3 - i * 5, half = 2 + (n - i) * 2;
            for (int k = 0; k < 6; k++) {
                int q = half - k * half / 6;
                box(x - q, top - k, 2 * q, 1, leaf);
                box(x + q / 3, top - k, q - q / 3, 1, dark);
            }
            box(x - half, top, 3, 1, snow);
            box(x - half / 2 - 1, top - 3, half / 2 + 1, 1, snow);
        }
        box(x - 1, y - 5 - n * 5, 2, 3, snow);
    }
}
