package dev.newyear.countdown.fireworks.music;

import dev.newyear.countdown.fireworks.Cue;
import dev.newyear.countdown.fireworks.ShowScript;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 음악 분석·자동 대본: 박자와 마디·구간을 아는 합성 곡으로 맞는지 본다. */
class MusicAnalysisTest {
    private static final int SR = MusicAnalysis.SR;

    /** 구간: 마디 수, 쓰는 소리. */
    private record Part(int bars, double pad, double kick, boolean fourOnFloor, double snare, double hats, boolean bright) {}

    private static final double LEAD = 1.0;

    /** 4/4 합성 곡. 마디마다 화음이 바뀐다 (C Am F G). */
    public static float[] song(double bpm, List<Part> parts, long seed) {
        int totalBars = parts.stream().mapToInt(Part::bars).sum();
        double beat = 60 / bpm;
        int n = (int) ((LEAD + totalBars * 4 * beat + 3) * SR);
        float[] out = new float[n];
        Random rnd = new Random(seed);
        int[][] chords = {{60, 64, 67}, {57, 60, 64}, {53, 57, 60}, {55, 59, 62}};
        int bar = 0;
        for (Part p : parts) {
            for (int b = 0; b < p.bars; b++, bar++) {
                double t0 = LEAD + bar * 4 * beat;
                int[] ch = chords[bar % 4];
                // 화음: 마디 내내 (밝은 구간은 배음이 많다)
                for (int note : ch) {
                    double f = 440 * Math.pow(2, (note - 69) / 12.0);
                    tone(out, t0, 4 * beat, f, p.pad, p.bright ? 5 : 1, 0.02);
                }
                for (int k = 0; k < 4; k++) {
                    double tb = t0 + k * beat;
                    if (p.kick > 0 && (p.fourOnFloor || k % 2 == 0)) kick(out, tb, p.kick);
                    if (p.snare > 0 && k % 2 == 1) snare(out, tb, p.snare, rnd);
                    if (p.hats > 0) {
                        hat(out, tb, p.hats, rnd);
                        hat(out, tb + beat / 2, p.hats * 0.7, rnd);
                    }
                }
            }
        }
        return out;
    }

    private static void tone(float[] out, double t0, double len, double f, double amp, int harmonics, double attack) {
        if (amp <= 0) return;
        int a = (int) (t0 * SR), n = (int) (len * SR);
        for (int i = 0; i < n && a + i < out.length; i++) {
            double t = i / (double) SR;
            double env = Math.min(1, t / attack) * Math.min(1, (len - t) / 0.05);
            double v = 0;
            for (int h = 1; h <= harmonics; h++) v += Math.sin(2 * Math.PI * f * h * t) / h;
            out[a + i] += (float) (amp * env * v);
        }
    }

    private static void kick(float[] out, double t0, double amp) {
        int a = (int) (t0 * SR);
        double ph = 0;
        for (int i = 0; i < SR / 3 && a + i < out.length; i++) {
            double t = i / (double) SR;
            double f = 45 + 80 * Math.exp(-t * 30);
            ph += 2 * Math.PI * f / SR;
            out[a + i] += (float) (amp * Math.sin(ph) * Math.exp(-t * 9));
        }
    }

    private static void snare(float[] out, double t0, double amp, Random r) {
        int a = (int) (t0 * SR);
        for (int i = 0; i < SR / 5 && a + i < out.length; i++) {
            double t = i / (double) SR;
            double v = (r.nextDouble() * 2 - 1) * 0.8 + 0.4 * Math.sin(2 * Math.PI * 190 * t);
            out[a + i] += (float) (amp * v * Math.exp(-t * 22));
        }
    }

    private static void hat(float[] out, double t0, double amp, Random r) {
        int a = (int) (t0 * SR);
        double prev = 0;
        for (int i = 0; i < SR / 20 && a + i < out.length; i++) {
            double t = i / (double) SR;
            double w = r.nextDouble() * 2 - 1;
            out[a + i] += (float) (amp * (w - prev) * Math.exp(-t * 80));
            prev = w;
        }
    }

    private static List<Part> pop() {
        return List.of(
                new Part(8, 0.05, 0, false, 0, 0.02, false),         // 전주: 잔잔
                new Part(16, 0.06, 0.35, false, 0.12, 0.04, false),  // 벌스
                new Part(16, 0.10, 0.6, true, 0.25, 0.08, true),     // 후렴: 셈
                new Part(8, 0.05, 0, false, 0, 0.0, false),          // 브레이크: 잔잔
                new Part(16, 0.10, 0.6, true, 0.25, 0.08, true),     // 후렴
                new Part(8, 0.04, 0.2, false, 0.05, 0.02, false));   // 끝
    }

    @Test
    void findsTempoBeatsDownbeatsAndSections() {
        double bpm = 128;
        float[] pcm = song(bpm, pop(), 1);
        long t0 = System.nanoTime();
        MusicAnalysis a = MusicAnalysis.analyze(pcm);
        double ms = (System.nanoTime() - t0) / 1e6;
        System.out.printf("analysis %.0f ms, bpm %.2f, beats %d, phase %d, sections %d%n", ms, a.bpm, a.beats.length, a.phase, a.sections.size());
        for (MusicAnalysis.Section s : a.sections) {
            System.out.printf("  section beats %d-%d (%.1fs) energy %.2f label %d bright %.2f drop %s build %s%n",
                    s.from(), s.to(), a.beats[s.from()], s.energy(), s.label(), s.bright(), s.drop(), s.build());
        }

        assertEquals(bpm, a.bpm, bpm * 0.02, "빠르기");

        // 박: 맞는 박에서 35 ms 안
        double beat = 60 / bpm;
        int good = 0, down = 0, downOk = 0;
        for (int i = 0; i < a.beats.length; i++) {
            double k = (a.beats[i] - LEAD) / beat;
            long kr = Math.round(k);
            if (Math.abs(k - kr) * beat < 0.035) good++;
            else System.out.printf("  off beat %d at %.3f (err %.0f ms)%n", i, a.beats[i], (k - kr) * beat * 1000);
            if (a.downbeat(i)) {
                down++;
                if (Math.floorMod(kr, 4) == 0) downOk++;
            }
        }
        assertTrue(good >= a.beats.length * 0.95, "박 정확도 " + good + "/" + a.beats.length);
        int expectBeats = 64 * 4;   // 소리가 있는 마디 (잔잔한 전주는 빠질 수 있다)
        assertTrue(a.beats.length >= expectBeats, "박 수 " + a.beats.length);
        assertTrue(downOk >= down * 0.9, "마디 첫 박 " + downOk + "/" + down);

        // 구간 경계: 마디 8, 24, 40, 48, 64 근처 (2 마디 안)
        int[] truth = {8, 24, 40, 48, 64};
        int found = 0;
        for (int tb : truth) {
            double tt = LEAD + tb * 4 * beat;
            for (MusicAnalysis.Section s : a.sections) {
                if (s.from() > 0 && Math.abs(a.beats[s.from()] - tt) <= 2 * 4 * beat + 0.05) {
                    found++;
                    break;
                }
            }
        }
        assertTrue(found >= 4, "구간 경계 " + found + "/5");

        // 두 후렴은 같은 이름표, 후렴이 벌스·브레이크보다 세다
        MusicAnalysis.Section c1 = at(a, LEAD + 32 * 4 * beat), c2 = at(a, LEAD + 56 * 4 * beat);
        MusicAnalysis.Section verse = at(a, LEAD + 16 * 4 * beat), brk = at(a, LEAD + 44 * 4 * beat);
        assertEquals(c1.label(), c2.label(), "되풀이 후렴");
        assertTrue(c1.energy() > verse.energy() + 0.1 && verse.energy() > brk.energy(), "세기 순서");
    }

    private static MusicAnalysis.Section at(MusicAnalysis a, double t) {
        int best = 0;
        for (int i = 0; i < a.beats.length; i++) if (Math.abs(a.beats[i] - t) < Math.abs(a.beats[best] - t)) best = i;
        return a.sectionAt(best);
    }

    @Test
    void otherTempos() {
        for (double bpm : new double[]{92, 100, 140, 174}) {
            MusicAnalysis a = MusicAnalysis.analyze(song(bpm, pop(), 7));
            // 174 는 87 로 잡혀도 박에 맞다 (반 빠르기)
            double got = a.bpm < bpm * 0.75 ? a.bpm * 2 : a.bpm;
            assertEquals(bpm, got, bpm * 0.02, "빠르기 " + bpm + " → " + a.bpm);
        }
    }

    @Test
    void composesValidScript() throws Exception {
        MusicAnalysis a = MusicAnalysis.analyze(song(128, pop(), 3));
        Choreographer.Result r = Choreographer.compose(a, "music-test", "합성 곡 \"테스트\"", "https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=x", 42);
        ShowScript s = ShowScript.parse(r.json());
        System.out.println(r.summary());
        assertNotNull(s.music);
        assertEquals("dQw4w9WgXcQ", s.music.videoId());
        assertEquals("합성 곡 \"테스트\"", s.music.title());
        assertTrue(s.cues.size() > 150 && s.cues.size() <= 3600, "발 수 " + s.cues.size());
        // 터지는 순간이 박에 맞는다 (공중 불꽃의 t 는 터지는 시각)
        // 쏘아 올리는 순간(발사음)도 박·반 박 위에 온다
        int onBeat = 0, aerial = 0, launchOnGrid = 0;
        double maxLiftChange = 0;
        List<Double> ts = new ArrayList<>();
        for (Cue c : s.cues) {
            ts.add(c.t);
            if (c.type.ground) continue;
            aerial++;
            if (offGrid(c.t, 128) < 0.025) onBeat++;
            // 분석한 박 격자 위에 (그 격자가 소리와 맞는지는 위 tempoAndBeats 와 실제 곡 측정이 본다)
            if (Math.abs(c.launchTime() - Choreographer.gridPoint(a, c.launchTime(), 0.5)) < 0.002) launchOnGrid++;
            maxLiftChange = Math.max(maxLiftChange, Math.abs(c.liftSeconds() - dev.newyear.countdown.fireworks.ShellType.liftTime(c.height())));
        }
        System.out.printf("터짐 박 위 %d/%d, 발사 박 위 %d/%d, 오르는 시간 최대 변화 %.2f초%n", onBeat, aerial, launchOnGrid, aerial, maxLiftChange);
        assertTrue(onBeat >= aerial * 0.85, "박(반 박)에 맞춘 공중 불꽃 " + onBeat + "/" + aerial);
        assertTrue(launchOnGrid >= aerial * 0.97, "박(반 박)에 쏘아 올리는 공중 불꽃 " + launchOnGrid + "/" + aerial);
        assertTrue(maxLiftChange <= 0.41, "오르는 시간을 너무 바꿈 " + maxLiftChange);
        // 1초 안에 너무 많이 몰리지 않는다
        ts.sort(Double::compare);
        int worst = 0;
        for (int i = 0, j = 0; i < ts.size(); i++) {
            while (ts.get(i) - ts.get(j) >= 1.0) j++;
            worst = Math.max(worst, i - j + 1);
        }
        assertTrue(worst <= 44, "1초에 가장 많이 " + worst);
        // 같은 분석·시드면 같은 대본
        assertEquals(r.json(), Choreographer.compose(a, "music-test", "합성 곡 \"테스트\"", "https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=x", 42).json());
    }

    @Test
    void savedScriptVersions() {
        MusicAnalysis a = MusicAnalysis.analyze(song(120, pop(), 5));
        String json = Choreographer.compose(a, "music-v", "v", "https://youtu.be/dQw4w9WgXcQ", 7).json();
        assertEquals(Choreographer.Saved.CURRENT, Choreographer.check(json));
        String old = json.replace("\"gen\": " + Choreographer.VERSION, "\"gen\": 1");
        assertEquals(Choreographer.Saved.OUTDATED, Choreographer.check(old));
        // 빈칸·줄바꿈만 바뀐 것은 고친 것이 아니다
        String pretty = new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(com.google.gson.JsonParser.parseString(old));
        assertEquals(Choreographer.Saved.OUTDATED, Choreographer.check(pretty));
        // 값을 하나라도 바꾸면 고친 것
        String edited = old.replaceFirst("(\"cues\": \\[\\s*\\{\"t\": )[0-9.]+", "$1123.456");
        assertNotEquals(old, edited);
        assertEquals(Choreographer.Saved.EDITED, Choreographer.check(edited));
        // 지문이 없던 예전 판
        String older = old.replaceFirst("\"gen\": 1, \"sig\": \"[0-9a-f]+\", ", "");
        assertEquals(Choreographer.Saved.OUTDATED_UNKNOWN, Choreographer.check(older));
        // 손으로 짠 대본
        assertEquals(Choreographer.Saved.EDITED, Choreographer.check("{\"cues\": [{\"t\": 1}]}"));
    }

    /** t 가 합성 곡의 반 박 격자에서 떨어진 정도(초). */
    private static double offGrid(double t, double bpm) {
        double half = 30 / bpm, k = (t - LEAD) / half;
        return Math.abs(k - Math.round(k)) * half;
    }

    @Test
    void rejectsSilence() {
        assertThrows(IllegalArgumentException.class, () -> MusicAnalysis.analyze(new float[SR * 20]));
        assertThrows(IllegalArgumentException.class, () -> MusicAnalysis.analyze(new float[SR * 2]));
    }

    @Test
    void youtubeLinks() {
        String id = "dQw4w9WgXcQ";
        for (String s : new String[]{
                "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
                "https://youtube.com/watch?feature=share&v=dQw4w9WgXcQ&t=42s",
                "https://music.youtube.com/watch?v=dQw4w9WgXcQ&si=AbCdEf",
                "https://m.youtube.com/watch?v=dQw4w9WgXcQ&list=RDdQw4w9WgXcQ",
                "https://youtu.be/dQw4w9WgXcQ?si=abc",
                "youtu.be/dQw4w9WgXcQ",
                "https://www.youtube.com/shorts/dQw4w9WgXcQ",
                "https://www.youtube.com/embed/dQw4w9WgXcQ",
                "https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ",
                "<https://www.youtube.com/live/dQw4w9WgXcQ>",
                "dQw4w9WgXcQ"}) {
            assertEquals(id, YouTube.videoId(s), s);
        }
        for (String s : new String[]{
                "https://www.youtube.com/playlist?list=PL123",
                "https://example.com/watch?v=dQw4w9WgXcQ",
                "https://youtube.com.evil.example/watch?v=dQw4w9WgXcQ",
                "https://www.youtube.com/watch?v=short",
                "https://www.youtube.com/watch?v=dQw4w9WgXcQ;rm",
                "", "hello world"}) {
            assertNull(YouTube.videoId(s), s);
        }
    }
}
