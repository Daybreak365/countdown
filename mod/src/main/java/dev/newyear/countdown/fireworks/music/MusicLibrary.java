package dev.newyear.countdown.fireworks.music;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.newyear.countdown.NewYearCountdown;
import dev.newyear.countdown.fireworks.FireworksConfig;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.stream.Stream;

/**
 * 서버의 곡 보관함: config/newyearcountdown-fireworks/music/ 에 영상 ID 마다 OGG Vorbis(48 kHz 스테레오) 하나와 정보 JSON.
 * 한 번 받은 곡은 다시 받지 않는다 (자정 쇼처럼 나중에 다시 쓸 때도).
 */
public final class MusicLibrary {
    private MusicLibrary() {}

    /** 받아 둔 곡. hash 는 OGG 파일의 sha1 (클라이언트 캐시 열쇠). */
    public record Track(String videoId, String title, double duration, Path ogg, String hash, int size) {}

    public static Path dir() {
        return FireworksConfig.scriptDir().resolve("music");
    }

    /** 파일 이름 (윈도우는 대소문자를 가리지 않으므로 ID 의 해시를 붙인다). */
    private static String key(String id) {
        return id + "_" + Integer.toHexString(id.hashCode());
    }

    /** 받아 둔 곡 (없으면 null). */
    public static Track cached(String videoId) {
        Path meta = dir().resolve(key(videoId) + ".json"), ogg = dir().resolve(key(videoId) + ".ogg");
        if (!Files.isRegularFile(meta) || !Files.isRegularFile(ogg)) return null;
        try {
            JsonObject o = JsonParser.parseString(Files.readString(meta, StandardCharsets.UTF_8)).getAsJsonObject();
            int size = o.get("size").getAsInt();
            if (Files.size(ogg) != size) return null;
            return new Track(videoId, o.get("title").getAsString(), o.get("duration").getAsDouble(), ogg, o.get("sha1").getAsString(), size);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 유튜브에서 받아 OGG 로 바꿔 둔다 (이미 있으면 그대로). 오래 걸리므로 작업 스레드에서 부른다.
     * say: 사람에게 보일 진행 문구, progress: 받는 정도 0..1.
     */
    public static Track fetch(String videoId, Consumer<String> say, DoubleConsumer progress) throws IOException {
        Track have = cached(videoId);
        if (have != null) return have;
        String yt = MusicTools.ytDlp(say);
        String ff = MusicTools.ffmpeg();
        Files.createDirectories(dir());
        Path tmp = Files.createTempDirectory(dir(), "dl-");
        try {
            say.accept("유튜브에서 음악을 받는 중…");
            MusicTools.Result r = download(yt, ff, videoId, tmp, progress);
            Path audio = audioIn(tmp);
            if (audio == null && MusicTools.forceUpdate(yt)) {
                say.accept("yt-dlp 를 업데이트하고 다시 받는 중…");
                r = download(yt, ff, videoId, tmp, progress);
                audio = audioIn(tmp);
            }
            if (audio == null) throw new IOException(explain(r));

            String title = videoId;
            double duration = 0;
            Path info = tmp.resolve("a.info.json");
            if (Files.isRegularFile(info)) {
                try {
                    JsonObject o = JsonParser.parseString(Files.readString(info, StandardCharsets.UTF_8)).getAsJsonObject();
                    String t = str(o, "title"), track = str(o, "track"), artist = str(o, "artist");
                    if (artist == null) artist = str(o, "creator");
                    if (track != null && artist != null) title = artist.split(",")[0].trim() + " - " + track;
                    else if (t != null) title = t;
                    if (o.has("duration") && !o.get("duration").isJsonNull()) duration = o.get("duration").getAsDouble();
                } catch (Exception e) {
                    NewYearCountdown.LOGGER.warn("[불꽃 음악] 영상 정보를 읽지 못했습니다: {}", e.toString());
                }
            }

            say.accept("소리를 바꾸는 중…");
            Path ogg = dir().resolve(key(videoId) + ".ogg");
            Path part = tmp.resolve("out.ogg");
            encodeOgg(ff, audio, part);
            long size = Files.size(part);
            if (size > MusicPackets.MAX_SIZE) throw new IOException("곡이 너무 큽니다 (" + size / 1048576 + " MB)");
            String sha1 = sha1(part);
            Files.move(part, ogg, StandardCopyOption.REPLACE_EXISTING);
            if (duration <= 0) duration = probeDuration(ff, ogg);
            JsonObject meta = new JsonObject();
            meta.addProperty("id", videoId);
            meta.addProperty("title", title);
            meta.addProperty("duration", duration);
            meta.addProperty("sha1", sha1);
            meta.addProperty("size", size);
            Files.writeString(dir().resolve(key(videoId) + ".json"), meta.toString(), StandardCharsets.UTF_8);
            NewYearCountdown.LOGGER.info("[불꽃 음악] '{}' ({}) 받음: {} KB", title, videoId, size / 1024);
            return new Track(videoId, title, duration, ogg, sha1, (int) size);
        } finally {
            deleteTree(tmp);
        }
    }

    /** 클라이언트에 보낼 OGG Vorbis (48 kHz 스테레오, 약 128 kbps). */
    public static void encodeOgg(String ff, Path in, Path out) throws IOException {
        MusicTools.Result c = MusicTools.run(List.of(ff, "-y", "-hide_banner", "-loglevel", "error", "-i", in.toString(),
                "-vn", "-map_metadata", "-1", "-ac", "2", "-ar", "48000", "-c:a", "libvorbis", "-q:a", "4", "-f", "ogg", out.toString()), 300, null);
        if (c.code() != 0 || !Files.isRegularFile(out)) {
            // libvorbis 가 없는 ffmpeg: 내장 vorbis 인코더 (스테레오만)
            c = MusicTools.run(List.of(ff, "-y", "-hide_banner", "-loglevel", "error", "-i", in.toString(),
                    "-vn", "-map_metadata", "-1", "-ac", "2", "-ar", "48000", "-c:a", "vorbis", "-strict", "-2", "-q:a", "4", "-f", "ogg", out.toString()), 300, null);
        }
        if (c.code() != 0 || !Files.isRegularFile(out)) throw new IOException("ffmpeg 변환 실패: " + c.tail(300));
    }

    private static MusicTools.Result download(String yt, String ff, String id, Path tmp, DoubleConsumer progress) throws IOException {
        int maxSec = (int) Math.round(FireworksConfig.get().musicMaxMinutes * 60);
        List<String> cmd = new ArrayList<>(List.of(yt,
                "--no-playlist", "--no-colors", "--newline", "--no-mtime", "--no-part",
                "-f", "bestaudio/best",
                "--match-filter", "!is_live & duration <= " + maxSec,
                "--write-info-json", "--no-write-playlist-metafiles",
                "--ffmpeg-location", ff,
                "--progress-template", "download:FWPROG %(progress.downloaded_bytes)s %(progress.total_bytes)s %(progress.total_bytes_estimate)s",
                "-o", tmp.resolve("a.%(ext)s").toString()));
        cmd.addAll(MusicTools.jsRuntimeArgs());
        cmd.add(YouTube.watchUrl(id));
        MusicTools.Result r = MusicTools.run(cmd, 900, line -> {
            if (!line.startsWith("FWPROG ")) return;
            String[] p = line.split(" ");
            try {
                double got = Double.parseDouble(p[1]);
                double total = !p[2].equals("NA") ? Double.parseDouble(p[2]) : !p[3].equals("NA") ? Double.parseDouble(p[3]) : 0;
                if (total > 0) progress.accept(Math.min(1, got / total));
            } catch (Exception ignored) {
                // 모르는 형식은 건너뛴다
            }
        });
        // 자바스크립트 실행기 옵션을 모르는 옛 yt-dlp
        if (r.out().contains("no such option: --js-runtimes")) {
            cmd.removeAll(MusicTools.jsRuntimeArgs());
            r = MusicTools.run(cmd, 900, null);
        }
        return r;
    }

    private static Path audioIn(Path tmp) throws IOException {
        try (Stream<Path> s = Files.list(tmp)) {
            return s.filter(p -> {
                String n = p.getFileName().toString();
                return n.startsWith("a.") && !n.endsWith(".json") && !n.endsWith(".part") && !n.endsWith(".ytdl");
            }).findFirst().orElse(null);
        }
    }

    /** yt-dlp 가 실패한 까닭을 사람 말로. */
    private static String explain(MusicTools.Result r) {
        String out = r.out();
        String low = out.toLowerCase(Locale.ROOT);
        if (low.contains("does not pass filter")) {
            return "생방송이거나 " + Math.round(FireworksConfig.get().musicMaxMinutes) + "분보다 긴 영상이라 쓸 수 없습니다";
        }
        if (low.contains("private video")) return "비공개 영상입니다";
        if (low.contains("video unavailable")) return "볼 수 없는 영상입니다 (삭제·지역 제한)";
        if (low.contains("confirm your age") || low.contains("age-restricted")) return "연령 제한 영상이라 받을 수 없습니다";
        if (low.contains("not a bot")) return "유튜브가 봇 확인을 요구합니다. 잠시 뒤 다시 해 보세요";
        String err = null;
        for (String line : out.split("\n")) if (line.startsWith("ERROR")) err = line;
        return "받지 못했습니다: " + (err != null ? err : r.tail(300));
    }

    /** 분석용: 모노 22050 Hz float. */
    public static float[] decodeMono(Track t) throws IOException {
        return decodeMono(MusicTools.ffmpeg(), t.ogg(), t.duration());
    }

    public static float[] decodeMono(String ff, Path file, double duration) throws IOException {
        Process p = new ProcessBuilder(ff, "-v", "error", "-i", file.toString(), "-ac", "1", "-ar", Integer.toString(MusicAnalysis.SR), "-f", "f32le", "pipe:1")
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        p.getOutputStream().close();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(Math.max(1 << 20, (int) (duration * MusicAnalysis.SR * 4) + 4096));
        try (InputStream in = p.getInputStream()) {
            in.transferTo(bytes);
        }
        try {
            p.waitFor();
        } catch (InterruptedException e) {
            p.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("취소됨");
        }
        if (p.exitValue() != 0) throw new IOException("ffmpeg 이 소리를 풀지 못했습니다");
        ByteBuffer bb = ByteBuffer.wrap(bytes.toByteArray()).order(ByteOrder.LITTLE_ENDIAN);
        float[] out = new float[bb.remaining() / 4];
        bb.asFloatBuffer().get(out);
        return out;
    }

    private static double probeDuration(String ff, Path ogg) {
        try {
            MusicTools.Result r = MusicTools.run(List.of(ff, "-hide_banner", "-i", ogg.toString()), 30, null);
            int i = r.out().indexOf("Duration: ");
            if (i < 0) return 0;
            String[] hms = r.out().substring(i + 10, i + 21).split(":");
            return Integer.parseInt(hms[0]) * 3600 + Integer.parseInt(hms[1]) * 60 + Double.parseDouble(hms[2]);
        } catch (Exception e) {
            return 0;
        }
    }

    static String sha1(Path p) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            try (InputStream in = Files.newInputStream(p)) {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() && !o.get(k).getAsString().isBlank() ? o.get(k).getAsString() : null;
    }

    private static void deleteTree(Path p) {
        try (Stream<Path> s = Files.walk(p)) {
            s.sorted(Comparator.reverseOrder()).forEach(f -> {
                try {
                    Files.deleteIfExists(f);
                } catch (IOException ignored) {
                    // 다음에 지운다
                }
            });
        } catch (IOException ignored) {
            // 없으면 그만
        }
    }
}
