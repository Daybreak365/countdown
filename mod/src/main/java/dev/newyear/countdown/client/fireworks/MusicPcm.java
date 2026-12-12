package dev.newyear.countdown.client.fireworks;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.function.DoubleSupplier;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import org.lwjgl.BufferUtils;

/**
 * 곡을 푼 16비트 PCM 파일 (머리 16바이트: "FWPC", 표본률, 채널 수, 0). 어느 자리든 곧바로 찾아 읽을 수 있어
 * 쇼 중간에 들어오거나 다시 맞출 때 그 순간부터 바로 튼다.
 */
record MusicPcm(Path path, int rate, int channels, long frames) {
    private static final int HEADER = 16;
    private static final int MAGIC = 0x46575043; // FWPC

    int frameBytes() {
        return 2 * channels;
    }

    double seconds() {
        return frames / (double) rate;
    }

    /** 이미 풀어 둔 파일 (없거나 망가졌으면 null). */
    static MusicPcm open(Path pcm) {
        if (!Files.isRegularFile(pcm)) return null;
        try (FileChannel ch = FileChannel.open(pcm, StandardOpenOption.READ)) {
            ByteBuffer h = ByteBuffer.allocate(HEADER).order(ByteOrder.LITTLE_ENDIAN);
            while (h.hasRemaining() && ch.read(h) > 0) {
                // 머리를 다 읽는다
            }
            h.flip();
            if (h.remaining() < HEADER || h.getInt() != MAGIC) return null;
            int rate = h.getInt(), channels = h.getInt();
            if (rate < 8000 || rate > 192000 || channels < 1 || channels > 2) return null;
            long frames = (ch.size() - HEADER) / (2L * channels);
            return new MusicPcm(pcm, rate, channels, frames);
        } catch (IOException e) {
            return null;
        }
    }

    /** OGG Vorbis 를 풀어 PCM 파일로 쓴다 (마인크래프트의 Vorbis 해독기). */
    static MusicPcm decode(Path ogg, Path pcm) throws IOException {
        Path tmp = pcm.resolveSibling(pcm.getFileName() + ".tmp");
        int rate, channels;
        try (InputStream in = new BufferedInputStream(Files.newInputStream(ogg), 1 << 16);
             JOrbisAudioStream st = new JOrbisAudioStream(in);
             FileChannel out = FileChannel.open(tmp, StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
            AudioFormat f = st.getFormat();
            rate = (int) f.getSampleRate();
            channels = f.getChannels();
            if (channels < 1 || channels > 2) throw new IOException("채널 수 " + channels);
            ByteBuffer h = ByteBuffer.allocate(HEADER).order(ByteOrder.LITTLE_ENDIAN);
            h.putInt(MAGIC).putInt(rate).putInt(channels).putInt(0).flip();
            out.write(h);
            ByteBuffer buf = ByteBuffer.allocateDirect(1 << 16).order(ByteOrder.nativeOrder());
            try {
                while (st.readChunk(v -> {
                    if (!buf.hasRemaining()) flush(out, buf);
                    buf.putShort((short) Math.max(-32768, Math.min(32767, (int) (v * 32767.5f - 0.5f))));
                })) {
                    if (Thread.currentThread().isInterrupted()) throw new IOException("취소됨");
                }
            } catch (UncheckedIOException e) {
                throw e.getCause();
            }
            flush(out, buf);
        } catch (IOException e) {
            Files.deleteIfExists(tmp);
            throw e;
        }
        Files.move(tmp, pcm, StandardCopyOption.REPLACE_EXISTING);
        MusicPcm m = open(pcm);
        if (m == null) throw new IOException("풀어 둔 파일을 읽지 못했습니다");
        return m;
    }

    private static void flush(FileChannel out, ByteBuffer buf) {
        buf.flip();
        try {
            while (buf.hasRemaining()) out.write(buf);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        buf.clear();
    }

    /** t0 초부터 n 개 프레임 (L R 번갈아, -1..1). 곡 밖은 0. */
    float[] read(double t0, int n, int outRate) throws IOException {
        float[] out = new float[n * 2];
        double step = rate / (double) outRate;
        long first = (long) Math.floor(t0 * rate);
        long last = (long) Math.ceil((t0 + n / (double) outRate) * rate) + 2;
        long a = Math.max(0, first), b = Math.min(frames, last);
        if (b <= a) return out;
        ByteBuffer bb = ByteBuffer.allocate((int) ((b - a) * frameBytes())).order(ByteOrder.nativeOrder());
        try (FileChannel ch = FileChannel.open(path, StandardOpenOption.READ)) {
            long pos = HEADER + a * frameBytes();
            while (bb.hasRemaining()) {
                int r = ch.read(bb, pos);
                if (r <= 0) break;
                pos += r;
            }
        }
        bb.flip();
        int have = bb.remaining() / frameBytes();
        for (int i = 0; i < n; i++) {
            double src = t0 * rate + i * step - a;
            int s0 = (int) Math.floor(src);
            if (s0 < 0 || s0 + 1 >= have) continue;
            float f = (float) (src - s0);
            for (int c = 0; c < 2; c++) {
                int cc = Math.min(c, channels - 1);
                float x0 = bb.getShort((s0 * channels + cc) * 2) / 32768f, x1 = bb.getShort(((s0 + 1) * channels + cc) * 2) / 32768f;
                out[i * 2 + c] = x0 + (x1 - x0) * f;
            }
        }
        return out;
    }

    /**
     * 마인크래프트 소리 엔진에 넘길 흐름. 처음 읽을 때 그 순간의 곡 자리(pos)를 물어 거기서부터 읽는다
     * (곡이 시작하기 전이면 그만큼 조용함을 먼저 낸다). 그 뒤로는 끊김 없이 이어 읽는다.
     */
    AudioStream stream(DoubleSupplier pos) throws IOException {
        FileChannel ch = FileChannel.open(path, StandardOpenOption.READ);
        AudioFormat fmt = new AudioFormat(rate, 16, channels, true, ByteOrder.nativeOrder() == ByteOrder.BIG_ENDIAN);
        return new AudioStream() {
            private long at = Long.MIN_VALUE;

            @Override
            public AudioFormat getFormat() {
                return fmt;
            }

            @Override
            public ByteBuffer read(int expectedSize) throws IOException {
                if (at == Long.MIN_VALUE) at = Math.round(pos.getAsDouble() * rate);
                if (at >= frames) return null;
                int want = Math.max(1, expectedSize / frameBytes());
                ByteBuffer out = BufferUtils.createByteBuffer(want * frameBytes());
                int filled = 0;
                if (at < 0) {
                    int z = (int) Math.min(want, -at);
                    for (int i = 0; i < z * frameBytes(); i++) out.put((byte) 0);
                    filled = z;
                    at += z;
                }
                int n = (int) Math.min(want - filled, frames - at);
                if (n > 0) {
                    out.limit(out.position() + n * frameBytes());
                    long p = HEADER + at * frameBytes();
                    while (out.hasRemaining()) {
                        int r = ch.read(out, p);
                        if (r <= 0) break;
                        p += r;
                    }
                    at += n;
                }
                out.flip();
                return out.remaining() == 0 ? null : out;
            }

            @Override
            public void close() throws IOException {
                ch.close();
            }
        };
    }
}
