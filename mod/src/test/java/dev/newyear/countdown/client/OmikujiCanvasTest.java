package dev.newyear.countdown.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class OmikujiCanvasTest {
    /** 단위 하나가 세 픽셀. 도형 밖은 그대로이고, 비치는 색은 섞인다. */
    @Test
    void fillsExactlyItsPixels() {
        OmikujiCanvas c = new OmikujiCanvas(null, 4, 4, 3);
        c.clear(0xFF000000);
        c.fill(1, 1, 3, 2, 0xFFFFFFFF);
        c.fill(0, 3, 1, 9, 0x80FFFFFF);
        for (int y = 0; y < 12; y++) for (int x = 0; x < 12; x++) {
            int want = x >= 3 && x < 9 && y >= 3 && y < 6 ? 0xFFFFFFFF : x < 3 && y >= 9 ? 0xFF808080 : 0xFF000000;
            assertEquals(Integer.toHexString(want), Integer.toHexString(c.pixel(x, y)), x + "," + y);
        }
    }

    @Test
    void imagesKeepTheirDots() {
        OmikujiCanvas c = new OmikujiCanvas(null, 2, 2, 4);
        c.image(new OmikujiCanvas.Image(new int[] {0xFF102030, 0xFFFFFFFF, 0, 0xFF0000FF}, 2, 2), 0, 0, 2, 2, 0xFFFF80FF);
        byte[] rgb = new byte[24];
        c.row(3, rgb);
        assertArrayEquals(new byte[] {0x10, 0x10, 0x30}, java.util.Arrays.copyOfRange(rgb, 9, 12));
        assertArrayEquals(new byte[] {-1, (byte) 0x80, -1}, java.util.Arrays.copyOfRange(rgb, 12, 15));
        assertEquals(0, c.pixel(0, 4));
        assertEquals(0xFF0000FF, c.pixel(7, 7));
    }

    /** 한글은 앞의 한 점을 비운 열다섯 점, 다른 글자는 켜진 점의 폭 (게임과 같다). */
    @Test
    void glyphsAreAsWideAsInTheGame() {
        OmikujiFont.Glyph ga = OmikujiFont.unifont(0xAC00, "0001".repeat(8) + "4000".repeat(8));
        assertEquals(15, ga.w());
        assertEquals(8, ga.advance());
        assertEquals(1, ga.rows()[0]);
        assertEquals(1 << 14, ga.rows()[15]);
        OmikujiFont.Glyph e = OmikujiFont.unifont(0xE9, "3C".repeat(16));
        assertEquals(4, e.w());
        assertEquals(3, e.advance());
        assertEquals(15, e.rows()[3]);
    }

    /** 종이는 크기가 달라도 빈틈없이 칠해지고, 테두리는 정한 자리에만 있다. */
    @Test
    void sheetsOfAnySize() {
        for (int[] size : new int[][] {{262, 331}, {766, 900}}) {
            OmikujiSheet s = new OmikujiSheet(size[0], size[1], 0xFFF8EA);
            s.frame(10, 34, size[0] - 10, size[1] - 15);
            int dark = 0;
            for (int i = 0; i < s.image.px().length; i++) {
                assertEquals(255, s.image.px()[i] >>> 24);
                int x = i % s.image.w() / OmikujiSheet.K, y = i / s.image.w() / OmikujiSheet.K;
                if ((s.image.px()[i] & 255) > 100) continue;
                dark++;
                boolean near = Math.abs(x - 10) < 4 || Math.abs(x - size[0] + 10) < 4 || Math.abs(y - 34) < 4 || Math.abs(y - size[1] + 15) < 4;
                assertEquals(true, near, x + "," + y);
            }
            assertEquals(true, dark > size[0] * 4);
        }
    }

    /** 첫 운세는 몇 명이든 쪽마다 인원이 한 명까지만 다르고, 단 수(높이)가 같다. */
    @Test
    void firstFortunesSplitEvenly() {
        assertArrayEquals(new int[] {20}, OmikujiPdfJob.split(20));
        assertArrayEquals(new int[] {11, 10}, OmikujiPdfJob.split(21));
        assertArrayEquals(new int[] {13, 12}, OmikujiPdfJob.split(25));
        assertArrayEquals(new int[] {15, 15, 15}, OmikujiPdfJob.split(45));
        for (int n = 2; n < 500; n++) {
            int[] sizes = OmikujiPdfJob.split(n);
            int across = OmikujiPdfJob.perTier(sizes[0]), sum = 0;
            assertEquals(true, across <= 10, n + "명");
            for (int size : sizes) {
                sum += size;
                assertEquals(true, size <= 20 && sizes[0] - size <= 1, n + "명");
                assertEquals((sizes[0] + across - 1) / across, (size + across - 1) / across, n + "명");
            }
            assertEquals(n, sum);
        }
    }

    /** 한 유저가 한 쪽이라, 종이가 많으면 가로로도 늘어난다. */
    @Test
    void manyPapersGrowBothWays() {
        int[][] want = {{1, 4}, {4, 4}, {16, 4}, {17, 5}, {36, 6}, {120, 11}};
        for (int[] w : want) assertEquals(w[1], OmikujiPdfJob.across(w[0]));
    }

    /** 쪽이 커져도 언덕은 바닥에 있고, 같은 크기면 같은 그림이다. */
    @Test
    void nightFillsAnySize() {
        for (int[] size : new int[][] {{421, 298}, {626, 1500}}) {
            OmikujiNight n = OmikujiNight.of(size[0], size[1]);
            assertArrayEquals(n.dots(), OmikujiNight.of(size[0], size[1]).dots());
            for (int d : n.dots()) assertEquals(255, d >>> 24);
            assertEquals(0xD6, n.at(200, size[1] - 1) >> 16 & 255, 12);
            assertEquals(0x0D, n.at(3, 0) >> 16 & 255, 3);
        }
    }
}
