package dev.newyear.countdown.client.fireworks;

import dev.newyear.countdown.fireworks.music.MusicAnalysis;
import dev.newyear.countdown.fireworks.music.MusicLibrary;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.stream.Stream;
import net.minecraft.client.sounds.AudioStream;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * 곡의 두 시간축이 같은지: 서버가 분석하는 소리(ffmpeg → 22050 Hz 모노)와 클라이언트가 트는 소리(마인크래프트 Vorbis 해독기 → PCM).
 * 둘이 어긋나면 불꽃이 박에서 그만큼 밀린다. 그리고 재생이 정한 자리(쇼 중간, 곡 시작 전)부터 정확히 시작하는지.
 * ffmpeg 이 없으면 건너뛴다.
 */
class MusicPcmTest {
    private static final double[] CLICKS = {1.000, 2.500, 7.250, 13.003, 18.500};
    private static final int WAV_RATE = 44100;

    private static String ffmpeg() {
        String exe = System.getProperty("os.name", "").toLowerCase().contains("win") ? "ffmpeg.exe" : "ffmpeg";
        String path = System.getenv("PATH");
        if (path == null) return null;
        for (String d : path.split(File.pathSeparator)) {
            File f = new File(d.replace("\"", ""), exe);
            if (f.isFile()) return f.getPath();
        }
        return null;
    }

    /** 20초 44.1 kHz 스테레오: 잔잔한 화음 + 정해진 때의 짧은 딱 소리. */
    private static void writeWav(Path p) throws IOException {
        int n = WAV_RATE * 20;
        ByteBuffer b = ByteBuffer.allocate(44 + n * 4).order(ByteOrder.LITTLE_ENDIAN);
        b.put("RIFF".getBytes()).putInt(36 + n * 4).put("WAVE".getBytes());
        b.put("fmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 2).putInt(WAV_RATE).putInt(WAV_RATE * 4).putShort((short) 4).putShort((short) 16);
        b.put("data".getBytes()).putInt(n * 4);
        for (int i = 0; i < n; i++) {
            double t = i / (double) WAV_RATE;
            double v = 0.05 * (Math.sin(2 * Math.PI * 220 * t) + Math.sin(2 * Math.PI * 277.2 * t));
            for (double c : CLICKS) {
                double d = t - c;
                if (d >= 0 && d < 0.01) v += 0.7 * Math.sin(2 * Math.PI * 3000 * d) * Math.exp(-d * 600);
            }
            short s = (short) Math.max(-32768, Math.min(32767, Math.round(v * 32767)));
            b.putShort(s).putShort(s);
        }
        Files.write(p, b.array());
    }

    /** 1 ms 에너지가 가장 큰 때 (초). */
    private static double peak(float[] x, int stride, int rate, double from, double to) {
        int w = Math.max(1, rate / 1000);
        int a = (int) (from * rate), b = Math.min(x.length / stride - w, (int) (to * rate));
        double best = -1, at = from;
        for (int i = Math.max(0, a); i < b; i++) {
            double e = 0;
            for (int j = 0; j < w; j++) {
                float v = x[(i + j) * stride];
                e += v * v;
            }
            if (e > best) {
                best = e;
                at = (i + w / 2.0) / rate;
            }
        }
        return at;
    }

    @Test
    void analysisAndPlaybackShareOneTimeline() throws Exception {
        String ff = ffmpeg();
        assumeTrue(ff != null, "ffmpeg 이 없어 건너뜀");
        Path dir = Files.createTempDirectory("fwmusic");
        try {
            Path wav = dir.resolve("a.wav"), ogg = dir.resolve("a.ogg");
            writeWav(wav);
            MusicLibrary.encodeOgg(ff, wav, ogg);
            float[] mono = MusicLibrary.decodeMono(ff, ogg, 20);
            MusicPcm pcm = MusicPcm.decode(ogg, dir.resolve("a.pcm"));
            assertEquals(48000, pcm.rate());
            assertEquals(2, pcm.channels());
            assertEquals(20.0, pcm.seconds(), 0.03, "길이");
            assertEquals(20.0, mono.length / (double) MusicAnalysis.SR, 0.03, "분석 길이");
            MusicPcm again = MusicPcm.open(dir.resolve("a.pcm"));
            assertNotNull(again);
            assertEquals(pcm.frames(), again.frames());

            for (double c : CLICKS) {
                double tA = peak(mono, 1, MusicAnalysis.SR, c - 0.05, c + 0.05);
                float[] seg = pcm.read(c - 0.05, 4800, 48000);
                double tP = c - 0.05 + peak(seg, 2, 48000, 0, 0.1);
                System.out.printf("click %.3f: analysis %.4f, playback %.4f%n", c, tA, tP);
                assertEquals(c, tA, 0.004, "분석 시간축");
                assertEquals(c, tP, 0.004, "재생 시간축");
                assertEquals(tA, tP, 0.0015, "두 시간축 차이");
            }

            // 쇼 중간(7초)에서 시작: 첫 프레임이 파일의 7초 자리
            float[] ref = pcm.read(7.0, 2000, 48000);
            try (AudioStream st = pcm.stream(() -> 7.0)) {
                ByteBuffer b = st.read(48000 * 4);
                assertEquals(48000 * 4, b.remaining());
                for (int i = 0; i < 2000; i++) {
                    assertEquals(ref[i * 2], b.getShort(i * 4) / 32768f, 1e-4, "7초 자리 " + i);
                }
                ByteBuffer next = st.read(48000 * 4);   // 이어 읽기
                float[] ref8 = pcm.read(8.0, 10, 48000);
                assertEquals(ref8[0], next.getShort(0) / 32768f, 1e-4, "이어 읽기");
            }
            // 곡 시작 0.25초 전: 그만큼 조용하고 곡 0초가 이어진다
            float[] ref0 = pcm.read(0, 100, 48000);
            try (AudioStream st = pcm.stream(() -> -0.25)) {
                ByteBuffer b = st.read(48000 * 4);
                for (int i = 0; i < 12000; i++) assertEquals(0, b.getShort(i * 4), "앞 조용함 " + i);
                for (int i = 0; i < 100; i++) assertEquals(ref0[i * 2], b.getShort((12000 + i) * 4) / 32768f, 1e-4, "곡 0초 " + i);
            }
            // 곡이 끝난 뒤: 읽을 것이 없다
            try (AudioStream st = pcm.stream(() -> 25.0)) {
                assertNull(st.read(48000 * 4));
            }
        } finally {
            try (Stream<Path> s = Files.walk(dir)) {
                s.sorted(Comparator.reverseOrder()).forEach(f -> f.toFile().delete());
            }
        }
    }
}
