package dev.newyear.countdown.client.ai;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.WString;
import com.sun.jna.win32.StdCallLibrary;
import com.sun.jna.win32.W32APIOptions;
import dev.newyear.countdown.NewYearCountdown;
import dev.newyear.countdown.ai.image.WishPhoto;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * 클립보드의 사진을 읽어 소원에 붙일 크기로 만든다. 게임은 AWT 를 헤드리스로 켜서 java.awt 클립보드를 쓸 수 없으므로
 * OS 마다 직접 읽는다: Windows 는 JNA(게임에 들어 있다)로 PNG → 비트맵 → 복사한 그림 파일, macOS 는 osascript,
 * Linux 는 wl-paste / xclip. 읽기·줄이기는 작업 스레드에서 한다 (4K 스크린샷도 화면이 멈추지 않게).
 */
public final class ClipboardImages {
    private ClipboardImages() {}

    /** 보낼 JPEG(긴 변 512px 이하)와 미리보기용 PNG. */
    public record Picture(byte[] jpeg, int width, int height, byte[] previewPng) {
        public int estimatedTokens() {
            return WishPhoto.estimatedTokens(width, height);
        }
    }

    private static final int PREVIEW_SIDE = 96;
    private static final long MAX_CLIPBOARD_BYTES = 200L * 1024 * 1024;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "wish-clipboard-photo");
        t.setDaemon(true);
        return t;
    });

    /** 클립보드에 사진이 없거나 읽지 못하면 null 로 끝난다. */
    public static CompletableFuture<Picture> read() {
        return CompletableFuture.supplyAsync(() -> {
            BufferedImage img = readImage();
            return img == null ? null : picture(img);
        }, WORKER);
    }

    static Picture picture(BufferedImage img) {
        if (img.getWidth() <= 0 || img.getHeight() <= 0) return null;
        BufferedImage fitted = WishPhoto.fit(img, WishPhoto.MAX_SIDE);
        byte[] jpeg = WishPhoto.jpeg(fitted, WishPhoto.JPEG_QUALITY);
        // 거의 없는 일이지만 너무 복잡한 사진이면 화질을 낮춰 서버 한도 안에 넣는다
        for (float q = 0.7f; jpeg.length > WishPhoto.CHUNK_BYTES * WishPhoto.MAX_CHUNKS && q > 0.3f; q -= 0.15f) jpeg = WishPhoto.jpeg(fitted, q);
        if (jpeg.length > WishPhoto.CHUNK_BYTES * WishPhoto.MAX_CHUNKS) return null;
        return new Picture(jpeg, fitted.getWidth(), fitted.getHeight(), WishPhoto.png(WishPhoto.fit(fitted, PREVIEW_SIDE)));
    }

    private static BufferedImage readImage() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        try {
            if (os.contains("win")) return Windows.read();
            if (os.contains("mac")) return mac();
            return linux();
        } catch (Throwable t) {
            NewYearCountdown.LOGGER.debug("[WishAI] clipboard photo unavailable", t);
            return null;
        }
    }

    private static BufferedImage bytes(byte[] data) throws IOException {
        return data == null || data.length == 0 ? null : ImageIO.read(new ByteArrayInputStream(data));
    }

    // ---------------------------------------------------------------- Windows

    private static final class Windows {
        private static final int CF_DIB = 8, CF_HDROP = 15;

        interface User32 extends StdCallLibrary {
            User32 I = Native.load("user32", User32.class, W32APIOptions.UNICODE_OPTIONS);

            boolean OpenClipboard(Pointer owner);
            boolean CloseClipboard();
            boolean IsClipboardFormatAvailable(int format);
            Pointer GetClipboardData(int format);
            int RegisterClipboardFormat(WString name);
        }

        interface Kernel32 extends StdCallLibrary {
            Kernel32 I = Native.load("kernel32", Kernel32.class, W32APIOptions.UNICODE_OPTIONS);

            Pointer GlobalLock(Pointer mem);
            boolean GlobalUnlock(Pointer mem);
            long GlobalSize(Pointer mem);
        }

        interface Shell32 extends StdCallLibrary {
            Shell32 I = Native.load("shell32", Shell32.class, W32APIOptions.UNICODE_OPTIONS);

            int DragQueryFile(Pointer drop, int index, char[] file, int length);
        }

        static BufferedImage read() throws IOException {
            int png = User32.I.RegisterClipboardFormat(new WString("PNG"));
            byte[] pngBytes = null, dib = null;
            Path file = null;
            // 다른 프로그램이 잠깐 쥐고 있을 수 있어 몇 번 다시 시도한다
            boolean open = false;
            for (int i = 0; i < 5 && !(open = User32.I.OpenClipboard(null)); i++) sleep(20);
            if (!open) return null;
            try {
                if (png != 0 && User32.I.IsClipboardFormatAvailable(png)) pngBytes = global(User32.I.GetClipboardData(png));
                if (pngBytes == null && User32.I.IsClipboardFormatAvailable(CF_DIB)) dib = global(User32.I.GetClipboardData(CF_DIB));
                if (pngBytes == null && dib == null && User32.I.IsClipboardFormatAvailable(CF_HDROP)) file = droppedImage(User32.I.GetClipboardData(CF_HDROP));
            } finally {
                User32.I.CloseClipboard();
            }
            BufferedImage img = bytes(pngBytes);
            if (img == null && dib != null) img = bytes(bmpFromDib(dib));
            if (img == null && file != null && Files.size(file) <= MAX_CLIPBOARD_BYTES) img = bytes(Files.readAllBytes(file));
            return img;
        }

        private static byte[] global(Pointer handle) {
            if (handle == null) return null;
            Pointer p = Kernel32.I.GlobalLock(handle);
            if (p == null) return null;
            try {
                long size = Kernel32.I.GlobalSize(handle);
                return size <= 0 || size > MAX_CLIPBOARD_BYTES ? null : p.getByteArray(0, (int) size);
            } finally {
                Kernel32.I.GlobalUnlock(handle);
            }
        }

        /** 탐색기에서 복사한 파일 중 첫 그림 파일. */
        private static Path droppedImage(Pointer drop) {
            if (drop == null) return null;
            int n = Shell32.I.DragQueryFile(drop, -1, null, 0);
            for (int i = 0; i < Math.min(n, 16); i++) {
                char[] buf = new char[1024];
                int len = Shell32.I.DragQueryFile(drop, i, buf, buf.length);
                if (len <= 0) continue;
                String name = new String(buf, 0, len);
                String lower = name.toLowerCase(Locale.ROOT);
                if (lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".bmp") || lower.endsWith(".gif")) {
                    Path p = Path.of(name);
                    if (Files.isRegularFile(p)) return p;
                }
            }
            return null;
        }
    }

    /** CF_DIB(파일 머리말이 없는 BMP)에 BITMAPFILEHEADER 를 붙여 ImageIO 가 읽게 한다. */
    static byte[] bmpFromDib(byte[] dib) {
        if (dib == null || dib.length < 40) return null;
        ByteBuffer in = ByteBuffer.wrap(dib).order(ByteOrder.LITTLE_ENDIAN);
        int headerSize = in.getInt(0), bitCount = in.getShort(14) & 0xffff, compression = in.getInt(16), colorsUsed = in.getInt(32);
        if (headerSize < 40 || headerSize > dib.length) return null;
        int masks = headerSize == 40 && compression == 3 ? 12 : headerSize == 40 && compression == 6 ? 16 : 0;
        int palette = colorsUsed != 0 ? colorsUsed * 4 : bitCount <= 8 ? (1 << bitCount) * 4 : 0;
        int offset = 14 + headerSize + masks + palette;
        ByteBuffer out = ByteBuffer.allocate(14 + dib.length).order(ByteOrder.LITTLE_ENDIAN);
        out.put((byte) 'B').put((byte) 'M').putInt(14 + dib.length).putInt(0).putInt(offset).put(dib);
        return out.array();
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ---------------------------------------------------------------- macOS · Linux

    private static BufferedImage mac() throws IOException {
        for (String kind : new String[]{"PNGf", "TIFF", "JPEG"}) {
            byte[] out = run(List.of("osascript", "-e", "the clipboard as «class " + kind + "»"));
            if (out == null) continue;
            String text = new String(out, StandardCharsets.UTF_8).trim();
            int start = text.indexOf("«data " + kind);
            if (start < 0) continue;
            int from = start + 6 + kind.length(), end = text.indexOf('»', from);
            if (end <= from) continue;
            BufferedImage img = bytes(hex(text.substring(from, end)));
            if (img != null) return img;
        }
        return null;
    }

    private static BufferedImage linux() throws IOException {
        String wayland = System.getenv("WAYLAND_DISPLAY");
        List<List<String>> commands = wayland != null && !wayland.isEmpty()
                ? List.of(List.of("wl-paste", "--no-newline", "--type", "image/png"), List.of("xclip", "-selection", "clipboard", "-t", "image/png", "-o"))
                : List.of(List.of("xclip", "-selection", "clipboard", "-t", "image/png", "-o"), List.of("wl-paste", "--no-newline", "--type", "image/png"));
        for (List<String> c : commands) {
            BufferedImage img = bytes(run(c));
            if (img != null) return img;
        }
        return null;
    }

    private static byte[] hex(String s) {
        int n = s.length() / 2;
        byte[] out = new byte[n];
        for (int i = 0; i < n; i++) {
            int hi = Character.digit(s.charAt(2 * i), 16), lo = Character.digit(s.charAt(2 * i + 1), 16);
            if (hi < 0 || lo < 0) return null;
            out[i] = (byte) (hi << 4 | lo);
        }
        return out;
    }

    /** 명령의 표준 출력 (5초, 200MB 한도). 명령이 없거나 실패하면 null. */
    private static byte[] run(List<String> command) {
        Process p;
        try {
            p = new ProcessBuilder(command).redirectError(ProcessBuilder.Redirect.DISCARD).start();
        } catch (IOException e) {
            return null;
        }
        try (InputStream in = p.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            long deadline = System.currentTimeMillis() + 5000;
            for (int r; (r = in.read(buf)) >= 0; ) {
                out.write(buf, 0, r);
                if (out.size() > MAX_CLIPBOARD_BYTES * 2 || System.currentTimeMillis() > deadline) return null;
            }
            if (!p.waitFor(5, TimeUnit.SECONDS) || p.exitValue() != 0) return null;
            return out.toByteArray();
        } catch (IOException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } finally {
            p.destroyForcibly();
        }
    }
}
