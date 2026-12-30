package dev.newyear.countdown.client;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.InflaterInputStream;
import org.junit.jupiter.api.Test;

class OmikujiPdfTest {
    private static byte[] picture(int seed, int w, int h) {
        byte[] rgb = new byte[w * h * 3];
        new Random(seed).nextBytes(rgb);
        return rgb;
    }

    private static void add(OmikujiPdf pdf, int seed, int w, int h, float x, float y, float pw, float ph) throws Exception {
        byte[] rgb = picture(seed, w, h);
        pdf.picture(w, h, (row, out) -> System.arraycopy(rgb, row * w * 3, out, 0, w * 3), x, y, pw, ph, true);
    }

    /** 앞에 누르는 자리 셋이 있는 쪽, 그 뒤로 크기가 다른 세 쪽. */
    private static byte[] pdf() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        OmikujiPdf pdf = new OmikujiPdf(out);
        pdf.page(null, 842, 595);
        add(pdf, 0, 7, 13, 0, 0, 842, 595);
        for (int i = 0; i < 3; i++) pdf.link(24, 100 + 30 * i, 818, 130 + 30 * i, i);
        for (int k = 0; k < 3; k++) {
            pdf.page("새벽 (" + k + ")", 842, new int[] {595, 1074, 28800}[k]);
            for (int i = 0; i <= k; i++) add(pdf, i, 7, 13, 24, 100, 192, 471);
        }
        pdf.finish();
        return out.toByteArray();
    }

    private static String text() throws Exception {
        String s = new String(pdf(), StandardCharsets.ISO_8859_1);
        assertTrue(s.startsWith("%PDF-1.4") && s.endsWith("%%EOF\n"));
        return s;
    }

    private static List<String> found(String pattern, String s) {
        List<String> out = new ArrayList<>();
        Matcher m = Pattern.compile(pattern).matcher(s);
        while (m.find()) out.add(m.group(1));
        return out;
    }

    /** 쪽마다 제 크기. 너무 긴 쪽은 그림과 함께 통째로 줄인다. */
    @Test
    void pagesHaveTheirOwnSize() throws Exception {
        String s = text();
        assertEquals(List.of("842.00 595.00", "842.00 595.00", "842.00 1074.00", "421.00 14400.00"), found("/MediaBox \\[0 0 (.*?)\\]", s));
        assertEquals(1, found("stream\n(0\\.50000 0 0 0\\.50000 0 0 cm)\n", s).size());
        assertEquals(7, found("(/Subtype /Image)", s).size());
        assertTrue(s.contains("/Count 4 /Kids"));
    }

    /** n 번째 자리는 n 번째 책갈피가 달린 쪽으로 간다. */
    @Test
    void linksLeadToMarkedPages() throws Exception {
        String s = text();
        List<String> links = found("/Subtype /Link .*?/Dest \\[(\\d+) 0 R", s), marks = found("/Title <FEFFC0C8BCBD[0-9A-F]+> .*?/Dest \\[(\\d+) 0 R", s);
        assertEquals(3, links.size());
        assertEquals(marks, links);
        assertEquals(marks, found("(\\d+) 0 obj\n<< /Type /Page ", s).subList(1, 4));
        assertTrue(s.contains("/Rect [24.00 465.00 818.00 495.00]"), "위에서부터 잰 자리를 아래에서부터로");
    }

    /** 한 번 담은 그림을 여러 쪽에 놓을 수 있고, 비치는 색을 정할 수 있다. */
    @Test
    void onePictureOnManyPages() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        OmikujiPdf pdf = new OmikujiPdf(out);
        int id = pdf.image(1, 1, (y, rgb) -> {}, 0x0A14FF);
        for (int i = 0; i < 2; i++) {
            pdf.page(null, 100, 100);
            pdf.place(id, 0, 0, 10, 10, false);
        }
        pdf.finish();
        String s = out.toString(StandardCharsets.ISO_8859_1);
        assertEquals(1, found("(/Subtype /Image .*?/Mask \\[10 10 20 20 255 255\\])", s).size());
        assertEquals(2, found("(/XObject << /P0 " + id + " 0 R >>)", s).size());
    }

    /** 찾아보기 표의 자리마다 정말 그 번호의 객체가 있다. */
    @Test
    void everyOffsetPointsAtItsObject() throws Exception {
        String s = text();
        int xref = Integer.parseInt(s.substring(s.lastIndexOf("startxref\n") + 10, s.lastIndexOf("\n%%EOF")));
        assertTrue(s.startsWith("xref\n", xref));
        Matcher m = Pattern.compile("(\\d{10}) 00000 n ").matcher(s.substring(xref));
        int id = 0;
        while (m.find()) assertTrue(s.startsWith(++id + " 0 obj\n", Integer.parseInt(m.group(1))), "객체 " + id);
        assertEquals(3 + 7 + 3 + 4 * 2 + 3, id);            // 머리, 그림, 누르는 자리, 쪽(내용과 틀), 책갈피
        assertTrue(s.contains("/Size " + (id + 1) + " "));
    }

    /** 압축을 풀고 이웃과의 차이를 되돌리면 처음 그림 그대로다. */
    @Test
    void picturesSurvive() throws Exception {
        int w = 7, h = 13, row = w * 3;
        byte[] rgb = picture(0, w, h), file = pdf();
        String s = new String(file, StandardCharsets.ISO_8859_1);
        int from = s.indexOf("stream\n", s.indexOf("\n4 0 obj")) + 7;
        byte[] lines = new InflaterInputStream(new ByteArrayInputStream(Arrays.copyOfRange(file, from, s.indexOf("\nendstream", from)))).readAllBytes();
        assertEquals(h * (row + 1), lines.length);
        byte[] back = new byte[rgb.length];
        for (int y = 0; y < h; y++) {
            assertEquals(4, lines[y * (row + 1)]);
            for (int x = 0; x < row; x++) {
                int i = y * row + x;
                int a = x >= 3 ? back[i - 3] & 255 : 0, b = y > 0 ? back[i - row] & 255 : 0, c = x >= 3 && y > 0 ? back[i - row - 3] & 255 : 0;
                int p = a + b - c, pa = Math.abs(p - a), pb = Math.abs(p - b), pc = Math.abs(p - c);
                back[i] = (byte) (lines[y * (row + 1) + 1 + x] + (pa <= pb && pa <= pc ? a : pb <= pc ? b : c));
            }
        }
        assertArrayEquals(rgb, back);
    }
}
