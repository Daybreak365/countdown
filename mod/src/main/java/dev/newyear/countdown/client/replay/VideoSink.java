package dev.newyear.countdown.client.replay;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.MemoryCacheImageOutputStream;

/**
 * 프레임을 받아 영상 파일로 쓰는 곳. 쓰기는 따로 도는 스레드가 하고, 밀리면 게임 쪽이 잠깐 기다린다.
 * <ul>
 * <li>ffmpeg 이 있으면 MP4 (H.264 + AAC): 가장 작고 어디서나 열린다.</li>
 * <li>없으면 모드가 직접 쓰는 AVI (Motion JPEG + PCM, 720p 이하·30fps): 크지만 대부분의 재생기에서 열린다.</li>
 * </ul>
 */
abstract class VideoSink {
    final int width, height, fps;
    final File file;
    private final BlockingQueue<byte[]> queue = new ArrayBlockingQueue<>(4);
    private final BlockingQueue<byte[]> pool = new ArrayBlockingQueue<>(8);
    private final Thread writer;
    private volatile Throwable error;
    private volatile boolean closing;
    private static final byte[] END = new byte[0];

    VideoSink(int width, int height, int fps, File file) {
        this.width = width;
        this.height = height;
        this.fps = fps;
        this.file = file;
        writer = new Thread(this::loop, "newyearcountdown-video");
        writer.setDaemon(true);
    }

    void startWriter() {
        writer.start();
    }

    /** 위에서 아래로 RGBA 한 장 (width × height × 4) 을 담을 버퍼 (다 쓰면 다시 쓴다). */
    byte[] buffer() {
        byte[] b = pool.poll();
        return b != null ? b : new byte[width * height * 4];
    }

    void frame(byte[] rgba) throws IOException {
        if (error != null) throw new IOException("영상 쓰기 실패: " + error.getMessage(), error);
        try {
            while (!queue.offer(rgba, 200, TimeUnit.MILLISECONDS)) {
                if (error != null) throw new IOException("영상 쓰기 실패: " + error.getMessage(), error);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        }
    }

    /** 남은 프레임을 다 쓰고 파일을 닫는다 (오래 걸릴 수 있다: 게임 스레드에서 부르지 말 것). */
    void finish() throws IOException {
        closing = true;
        try {
            queue.put(END);
            writer.join();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        if (error != null) throw new IOException(error.getMessage(), error);
        close();
    }

    void abort() {
        closing = true;
        writer.interrupt();
        try {
            kill();
        } catch (RuntimeException ignored) {
        }
    }

    private void loop() {
        try {
            while (true) {
                byte[] f = queue.take();
                if (f == END) break;
                write(f);
                pool.offer(f);
            }
        } catch (InterruptedException e) {
            if (!closing) error = e;
        } catch (Throwable t) {
            error = t;
        }
    }

    abstract void write(byte[] rgba) throws IOException;

    abstract void close() throws IOException;

    abstract void kill();

    /** abort 뒤 파일을 놓을 때까지 잠깐 기다린다. */
    void awaitKilled() {}

    abstract String describe();

    // ------------------------------------------------------------------ 만들기

    /** ffmpeg 을 찾는다: 설정 폴더의 ffmpeg 폴더, PATH, 흔한 설치 자리. 없으면 null. */
    static String findFfmpeg(File gameDir) {
        List<String> cands = new ArrayList<>();
        boolean win = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
        String exe = win ? "ffmpeg.exe" : "ffmpeg";
        cands.add(new File(gameDir, "ffmpeg/bin/" + exe).getPath());
        cands.add(new File(gameDir, "ffmpeg/" + exe).getPath());
        String path = System.getenv("PATH");
        if (path != null) for (String d : path.split(File.pathSeparator)) if (!d.isBlank()) cands.add(new File(d.trim(), exe).getPath());
        if (win) {
            cands.add("C:/ffmpeg/bin/ffmpeg.exe");
            cands.add(System.getenv("LOCALAPPDATA") + "/Microsoft/WinGet/Links/ffmpeg.exe");
        } else {
            cands.add("/usr/bin/ffmpeg");
            cands.add("/usr/local/bin/ffmpeg");
            cands.add("/opt/homebrew/bin/ffmpeg");
        }
        for (String c : cands) {
            File f = new File(c);
            if (f.isFile() && f.canExecute()) return f.getAbsolutePath();
        }
        return null;
    }

    // ------------------------------------------------------------------ ffmpeg

    static final class Ffmpeg extends VideoSink {
        private final Process proc;
        private final OutputStream stdin;
        private final StringBuilder log = new StringBuilder();
        private final String codec;

        Ffmpeg(String ffmpeg, int width, int height, int fps, File out, Path wav) throws IOException {
            super(width, height, fps, out);
            codec = pickCodec(ffmpeg);
            List<String> cmd = new ArrayList<>(List.of(ffmpeg, "-y", "-hide_banner", "-loglevel", "error",
                    "-f", "rawvideo", "-pix_fmt", "rgba", "-s", width + "x" + height, "-r", Integer.toString(fps), "-i", "-"));
            if (wav != null) cmd.addAll(List.of("-i", wav.toString()));
            String scale = height > 1080 ? "scale=-2:1080:flags=lanczos" : "scale=trunc(iw/2)*2:trunc(ih/2)*2";
            cmd.addAll(List.of("-vf", scale + ",format=yuv420p"));
            switch (codec) {
                case "libx264" -> cmd.addAll(List.of("-c:v", "libx264", "-preset", "medium", "-crf", "18", "-profile:v", "high"));
                case "h264_mf" -> cmd.addAll(List.of("-c:v", "h264_mf", "-b:v", "16M"));
                default -> cmd.addAll(List.of("-c:v", "mpeg4", "-q:v", "2"));
            }
            if (wav != null) cmd.addAll(List.of("-c:a", "aac", "-b:a", "192k", "-shortest"));
            cmd.addAll(List.of("-movflags", "+faststart", out.getAbsolutePath()));
            proc = new ProcessBuilder(cmd).redirectErrorStream(true).start();
            stdin = new BufferedOutputStream(proc.getOutputStream(), 1 << 20);
            Thread drain = new Thread(() -> {
                try (InputStream in = proc.getInputStream()) {
                    byte[] b = new byte[4096];
                    int n;
                    while ((n = in.read(b)) > 0) {
                        synchronized (log) {
                            log.append(new String(b, 0, n, StandardCharsets.UTF_8));
                            if (log.length() > 4000) log.delete(0, log.length() - 4000);
                        }
                    }
                } catch (IOException ignored) {
                }
            }, "newyearcountdown-ffmpeg-log");
            drain.setDaemon(true);
            drain.start();
            startWriter();
        }

        private static String pickCodec(String ffmpeg) {
            try {
                Process p = new ProcessBuilder(ffmpeg, "-hide_banner", "-encoders").redirectErrorStream(true).start();
                String s = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
                p.waitFor(10, TimeUnit.SECONDS);
                if (s.contains(" libx264 ")) return "libx264";
                if (s.contains(" h264_mf ")) return "h264_mf";
            } catch (IOException | InterruptedException ignored) {
            }
            return "mpeg4";
        }

        @Override
        void write(byte[] rgba) throws IOException {
            try {
                stdin.write(rgba);
            } catch (IOException e) {
                throw new IOException("ffmpeg: " + tail(), e);
            }
        }

        @Override
        void close() throws IOException {
            stdin.close();
            try {
                if (!proc.waitFor(10, TimeUnit.MINUTES)) {
                    proc.destroyForcibly();
                    throw new IOException("ffmpeg 이 끝나지 않았습니다");
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (proc.exitValue() != 0) throw new IOException("ffmpeg 오류: " + tail());
        }

        private String tail() {
            synchronized (log) {
                String s = log.toString().strip();
                int i = s.lastIndexOf('\n');
                return i >= 0 ? s.substring(i + 1) : s;
            }
        }

        @Override
        void kill() {
            proc.destroyForcibly();
        }

        @Override
        void awaitKilled() {
            try {
                proc.waitFor(5, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }

        @Override
        String describe() {
            return "MP4 (" + codec + ")";
        }
    }

    // ------------------------------------------------------------------ AVI (Motion JPEG + PCM), ffmpeg 이 없을 때

    static final class Avi extends VideoSink {
        private final RandomAccessFile raf;
        private final DataOutputStream out;
        private final int outW, outH;
        private final short[] audio;
        private int audioPos;
        private final int samplesPerFrame;
        private final ImageWriter jpeg;
        private final ImageWriteParam param;
        private final java.awt.image.BufferedImage src, dst;
        private final List<int[]> index = new ArrayList<>();
        private long moviStart, riffSizeAt, moviSizeAt, framesAt1, framesAt2, audioLenAt;
        private int frames;
        private long written;
        private float quality = 0.88f;

        Avi(int width, int height, int fps, File file, float[] mix) throws IOException {
            super(width, height, fps, file);
            double s = Math.min(1.0, 720.0 / height);
            outW = (int) Math.round(width * s) & ~1;
            outH = (int) Math.round(height * s) & ~1;
            audio = mix == null ? new short[0] : toPcm16(mix);
            samplesPerFrame = AudioMix.SR / fps;
            jpeg = ImageIO.getImageWritersByFormatName("jpeg").next();
            param = jpeg.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            src = new java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_RGB);
            dst = new java.awt.image.BufferedImage(outW, outH, java.awt.image.BufferedImage.TYPE_INT_RGB);
            Files.deleteIfExists(file.toPath());
            raf = new RandomAccessFile(file, "rw");
            out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(raf.getFD()), 1 << 20));
            header();
            startWriter();
        }

        private static short[] toPcm16(float[] f) {
            short[] s = new short[f.length];
            for (int i = 0; i < f.length; i++) s[i] = (short) Math.max(-32767, Math.min(32767, Math.round(f[i] * 32767)));
            return s;
        }

        private void fourcc(String s) throws IOException {
            out.write(s.getBytes(StandardCharsets.US_ASCII));
            written += 4;
        }

        private void i32(long v) throws IOException {
            out.writeInt(Integer.reverseBytes((int) v));
            written += 4;
        }

        private void i16(int v) throws IOException {
            out.writeShort(Short.reverseBytes((short) v));
            written += 2;
        }

        private void header() throws IOException {
            boolean hasAudio = audio.length > 0;
            fourcc("RIFF");
            riffSizeAt = written;
            i32(0);
            fourcc("AVI ");
            fourcc("LIST");
            i32(4 + 64 + (12 + 64 + 48) + (hasAudio ? 12 + 64 + 26 : 0));
            fourcc("hdrl");
            fourcc("avih");
            i32(56);
            i32(1_000_000 / fps);
            i32(0);
            i32(0);
            i32(0x10);   // 색인 있음
            framesAt1 = written;
            i32(0);
            i32(0);
            i32(hasAudio ? 2 : 1);
            i32(1 << 20);
            i32(outW);
            i32(outH);
            i32(0);
            i32(0);
            i32(0);
            i32(0);
            // 영상 줄기
            fourcc("LIST");
            i32(4 + 64 + 48);
            fourcc("strl");
            fourcc("strh");
            i32(56);
            fourcc("vids");
            fourcc("MJPG");
            i32(0);
            i16(0);
            i16(0);
            i32(0);
            i32(1);
            i32(fps);
            i32(0);
            framesAt2 = written;
            i32(0);
            i32(1 << 20);
            i32(-1);
            i32(0);
            i16(0);
            i16(0);
            i16(outW);
            i16(outH);
            fourcc("strf");
            i32(40);
            i32(40);
            i32(outW);
            i32(outH);
            i16(1);
            i16(24);
            fourcc("MJPG");
            i32((long) outW * outH * 3);
            i32(0);
            i32(0);
            i32(0);
            i32(0);
            if (hasAudio) {
                fourcc("LIST");
                i32(4 + 64 + 26);
                fourcc("strl");
                fourcc("strh");
                i32(56);
                fourcc("auds");
                i32(0);
                i32(0);
                i16(0);
                i16(0);
                i32(0);
                i32(4);
                i32(AudioMix.SR * 4);
                i32(0);
                audioLenAt = written;
                i32(0);
                i32(AudioMix.SR * 4);
                i32(-1);
                i32(4);
                i16(0);
                i16(0);
                i16(0);
                i16(0);
                fourcc("strf");
                i32(18);
                i16(1);
                i16(2);
                i32(AudioMix.SR);
                i32(AudioMix.SR * 4);
                i16(4);
                i16(16);
                i16(0);
            }
            fourcc("LIST");
            moviSizeAt = written;
            i32(0);
            moviStart = written;
            fourcc("movi");
        }

        private void chunk(String id, byte[] data, int len) throws IOException {
            index.add(new int[]{id.charAt(1) == '0' ? 0 : 1, (int) (written - moviStart), len});
            fourcc(id);
            i32(len);
            out.write(data, 0, len);
            written += len;
            if ((len & 1) != 0) {
                out.write(0);
                written++;
            }
        }

        @Override
        void write(byte[] rgba) throws IOException {
            int[] px = ((java.awt.image.DataBufferInt) src.getRaster().getDataBuffer()).getData();
            for (int i = 0, o = 0; i < px.length; i++, o += 4) px[i] = (rgba[o] & 255) << 16 | (rgba[o + 1] & 255) << 8 | (rgba[o + 2] & 255);
            java.awt.Graphics2D g = dst.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(src, 0, 0, outW, outH, null);
            g.dispose();
            // 1 GB 를 넘지 않게 (AVI 1.0) 남은 자리에 맞춰 화질을 낮춘다
            long budget = 950L << 20;
            if (written > budget * 0.5 && frames > 30) {
                double perFrame = (double) written / frames;
                if (perFrame * (frames * 1.0 + fps * 10) > budget) quality = Math.max(0.5f, quality - 0.05f);
            }
            param.setCompressionQuality(quality);
            ByteArrayOutputStream bos = new ByteArrayOutputStream(outW * outH / 4);
            try (MemoryCacheImageOutputStream ios = new MemoryCacheImageOutputStream(bos)) {
                jpeg.setOutput(ios);
                jpeg.write(null, new IIOImage(dst, null, null), param);
            }
            byte[] jb = bos.toByteArray();
            chunk("00dc", jb, jb.length);
            frames++;
            // 이 프레임 몫의 소리
            int want = Math.min(audio.length / 2, frames * samplesPerFrame) - audioPos;
            if (want > 0) {
                ByteBuffer bb = ByteBuffer.allocate(want * 4).order(ByteOrder.LITTLE_ENDIAN);
                for (int i = 0; i < want * 2; i++) bb.putShort(audio[audioPos * 2 + i]);
                audioPos += want;
                chunk("01wb", bb.array(), want * 4);
            }
        }

        @Override
        void close() throws IOException {
            long idxStart = written;
            fourcc("idx1");
            i32(index.size() * 16L);
            for (int[] e : index) {
                fourcc(e[0] == 0 ? "00dc" : "01wb");
                i32(0x10);
                i32(e[1]);
                i32(e[2]);
            }
            out.flush();
            long end = written;
            patch(riffSizeAt, end - 8);
            patch(moviSizeAt, idxStart - moviStart);
            patch(framesAt1, frames);
            patch(framesAt2, frames);
            if (audioLenAt > 0) patch(audioLenAt, audioPos);
            raf.close();
        }

        private void patch(long at, long v) throws IOException {
            raf.seek(at);
            raf.writeInt(Integer.reverseBytes((int) v));
        }

        @Override
        void kill() {
            try {
                raf.close();
            } catch (IOException ignored) {
            }
        }

        @Override
        String describe() {
            return "AVI (Motion JPEG " + outW + "×" + outH + ")";
        }
    }
}
