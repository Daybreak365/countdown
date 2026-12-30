package dev.newyear.countdown.client;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.Deflater;

/**
 * 크기가 저마다 다른 쪽에 그림을 놓는 작은 PDF 쓰개. 쪽에 책갈피를 달 수 있고, 누르면 그 쪽으로 가는 자리를 둘 수 있다.
 * 자리는 모두 쪽의 왼쪽 위에서부터 잰 pt. 그림은 한 줄씩 받아 압축하는 대로 내보내므로 쪽이 크고 많아도 메모리에 쌓이지 않는다.
 */
final class OmikujiPdf implements AutoCloseable {
    /** 그림을 한 줄씩 내준다. 위에서부터 차례로 한 번씩만 부른다. */
    interface Rows {
        /** @param rgb 채울 곳: 한 점에 3바이트 */
        void row(int y, byte[] rgb);
    }

    /** PDF 의 쪽은 이보다 길 수 없다. 넘으면 쪽을 통째로 줄인다. */
    static final float LONGEST = 14400;
    /** 그림자가 비키는 거리. */
    private static final float SHADOW = 3;
    private static final int CATALOG = 1, PAGES = 2, OUTLINES = 3;

    private record Mark(String title, int page) {}
    private record Link(int id, String box, int target) {}

    private final OutputStream out;
    private long at;
    /** 객체 번호 - 1 → 파일 안의 자리. */
    private final List<Long> offsets = new ArrayList<>();
    private final List<Integer> pages = new ArrayList<>();
    private final List<Mark> marks = new ArrayList<>();
    private final List<Link> links = new ArrayList<>();
    // 지금 쪽: 그리는 명령, 그림들, 누르는 자리들
    private final StringBuilder draw = new StringBuilder(), pictures = new StringBuilder(), annots = new StringBuilder();
    private String title;
    private float width, height;
    private int count;

    OmikujiPdf(OutputStream out) throws IOException {
        this.out = out;
        for (int i = 0; i < OUTLINES; i++) reserve();
        write("%PDF-1.4\n%");
        write(new byte[] {(byte) 0xE2, (byte) 0xE3, (byte) 0xCF, (byte) 0xD3, '\n'});
    }

    /** 새 쪽. title 이 있으면 책갈피를 단다. */
    void page(String title, float w, float h) throws IOException {
        flushPage();
        this.title = title;
        width = w;
        height = h;
    }

    /** 픽셀 크기가 pw×ph 인 그림을 지금 쪽의 (x, y) 에 w×h 로. */
    void picture(int pw, int ph, Rows rows, float x, float y, float w, float h, boolean shadow) throws IOException {
        place(image(pw, ph, rows, -1), x, y, w, h, shadow);
    }

    /**
     * 그림을 파일에 담기만 한다. 돌려준 번호로 몇 번이든, 어느 쪽에든 놓을 수 있다.
     * @param clear 이 색(rgb)의 점은 비친다. 없으면 -1
     */
    int image(int pw, int ph, Rows rows, int clear) throws IOException {
        int id = reserve(), r = clear >> 16 & 255, g = clear >> 8 & 255, b = clear & 255;
        stream(id, "/Type /XObject /Subtype /Image /Width " + pw + " /Height " + ph + " /ColorSpace /DeviceRGB /BitsPerComponent 8"
                + " /Filter /FlateDecode /DecodeParms << /Predictor 15 /Colors 3 /BitsPerComponent 8 /Columns " + pw + " >>"
                + (clear < 0 ? "" : " /Mask [" + r + " " + r + " " + g + " " + g + " " + b + " " + b + "]"), deflate(rows, pw, ph));
        return id;
    }

    void place(int id, float x, float y, float w, float h, boolean shadow) {
        float bottom = height - y - h;
        if (shadow) draw.append(String.format(Locale.ROOT, "q /Shade gs 0 g %.3f %.3f %.3f %.3f re f Q\n", x + SHADOW, bottom - SHADOW, w, h));
        draw.append(String.format(Locale.ROOT, "q %.3f 0 0 %.3f %.3f %.3f cm /P%d Do Q\n", w, h, x, bottom, count));
        pictures.append("/P").append(count++).append(' ').append(id).append(" 0 R ");
    }

    /** 지금 쪽의 이 자리를 누르면 책갈피가 달린 target 번째(0부터) 쪽으로 간다. 뒤에 올 쪽이어도 된다. */
    void link(float x0, float y0, float x1, float y1, int target) {
        float k = shrink();
        Link l = new Link(reserve(), String.format(Locale.ROOT, "%.2f %.2f %.2f %.2f", x0 * k, (height - y1) * k, x1 * k, (height - y0) * k), target);
        links.add(l);
        annots.append(l.id).append(" 0 R ");
    }

    private float shrink() {
        return Math.min(1, LONGEST / Math.max(width, height));
    }

    /** 마지막 쪽과 차례를 적고 파일을 닫는다. */
    void finish() throws IOException {
        flushPage();
        StringBuilder kids = new StringBuilder();
        for (int p : pages) kids.append(p).append(" 0 R ");
        object(PAGES, "<< /Type /Pages /Count " + pages.size() + " /Kids [" + kids + "] >>");
        for (Link l : links) {
            object(l.id, "<< /Type /Annot /Subtype /Link /Border [0 0 0] /Rect [" + l.box + "] /Dest [" + marks.get(l.target).page + " 0 R /Fit] >>");
        }
        int first = offsets.size() + 1, n = marks.size();
        for (int i = 0; i < n; i++) reserve();
        for (int i = 0; i < n; i++) {
            object(first + i, "<< /Title " + unicode(marks.get(i).title) + " /Parent " + OUTLINES + " 0 R /Dest [" + marks.get(i).page + " 0 R /Fit]"
                    + (i > 0 ? " /Prev " + (first + i - 1) + " 0 R" : "") + (i < n - 1 ? " /Next " + (first + i + 1) + " 0 R" : "") + " >>");
        }
        object(OUTLINES, "<< /Type /Outlines /Count " + n + (n == 0 ? "" : " /First " + first + " 0 R /Last " + (first + n - 1) + " 0 R") + " >>");
        object(CATALOG, "<< /Type /Catalog /Pages " + PAGES + " 0 R /Outlines " + OUTLINES + " 0 R >>");
        long xref = at;
        StringBuilder table = new StringBuilder("xref\n0 " + (offsets.size() + 1) + "\n0000000000 65535 f \n");
        for (long o : offsets) table.append(String.format(Locale.ROOT, "%010d 00000 n \n", o));
        write(table + "trailer\n<< /Size " + (offsets.size() + 1) + " /Root " + CATALOG + " 0 R >>\nstartxref\n" + xref + "\n%%EOF\n");
        close();
    }

    @Override
    public void close() throws IOException {
        out.close();
    }

    private static String unicode(String s) {
        StringBuilder hex = new StringBuilder("<FEFF");
        for (char c : s.toCharArray()) hex.append(String.format(Locale.ROOT, "%04X", (int) c));
        return hex.append('>').toString();
    }

    private void flushPage() throws IOException {
        if (width == 0) return;
        float k = shrink();
        int content = reserve(), page = reserve();
        stream(content, "", ((k < 1 ? String.format(Locale.ROOT, "%.5f 0 0 %.5f 0 0 cm\n", k, k) : "") + draw).getBytes(StandardCharsets.US_ASCII));
        object(page, "<< /Type /Page /Parent " + PAGES + " 0 R /MediaBox [0 0 " + String.format(Locale.ROOT, "%.2f %.2f", width * k, height * k) + "] /Contents " + content
                + " 0 R /Resources << /ExtGState << /Shade << /ca 0.35 >> >> /XObject << " + pictures + ">> >> /Annots [" + annots + "] >>");
        pages.add(page);
        if (title != null) marks.add(new Mark(title, page));
        draw.setLength(0);
        pictures.setLength(0);
        annots.setLength(0);
        count = 0;
        width = 0;
    }

    private int reserve() {
        offsets.add(0L);
        return offsets.size();
    }

    private void object(int id, String body) throws IOException {
        offsets.set(id - 1, at);
        write(id + " 0 obj\n" + body + "\nendobj\n");
    }

    private void stream(int id, String dict, byte[] data) throws IOException {
        offsets.set(id - 1, at);
        write(id + " 0 obj\n<< " + dict + " /Length " + data.length + " >>\nstream\n");
        write(data);
        write("\nendstream\nendobj\n");
    }

    private void write(String s) throws IOException {
        write(s.getBytes(StandardCharsets.US_ASCII));
    }

    private void write(byte[] b) throws IOException {
        out.write(b);
        at += b.length;
    }

    /** PNG 와 같은 방식(Paeth)으로 줄마다 이웃과의 차이를 적어 압축한다. */
    private static byte[] deflate(Rows rows, int w, int h) {
        int n = w * 3;
        byte[] up = new byte[n], row = new byte[n], line = new byte[n + 1], part = new byte[1 << 15];
        line[0] = 4;
        ByteArrayOutputStream packed = new ByteArrayOutputStream(1 << 16);
        Deflater deflater = new Deflater();
        try {
            for (int y = 0; y < h; y++) {
                rows.row(y, row);
                for (int x = 0; x < n; x++) {
                    int a = x >= 3 ? row[x - 3] & 255 : 0, b = up[x] & 255, c = x >= 3 ? up[x - 3] & 255 : 0;
                    int p = a + b - c, pa = Math.abs(p - a), pb = Math.abs(p - b), pc = Math.abs(p - c);
                    line[x + 1] = (byte) (row[x] - (pa <= pb && pa <= pc ? a : pb <= pc ? b : c));
                }
                deflater.setInput(line);
                while (!deflater.needsInput()) packed.write(part, 0, deflater.deflate(part));
                byte[] t = up;
                up = row;
                row = t;
            }
            deflater.finish();
            while (!deflater.finished()) packed.write(part, 0, deflater.deflate(part));
        } finally {
            deflater.end();
        }
        return packed.toByteArray();
    }
}
