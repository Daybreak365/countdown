package dev.newyear.countdown.fireworks.music;

import dev.newyear.countdown.NewYearCountdown;
import dev.newyear.countdown.fireworks.FireworksConfig;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * 음악을 받는 데 쓰는 바깥 프로그램 (서버 쪽에서만).
 * <ul>
 * <li>yt-dlp: 설정 폴더 tools/ → PATH 순서로 찾고, 없으면 공식 GitHub 릴리스에서 tools/ 로 받는다.
 *     유튜브가 자주 바뀌므로 받은 것은 하루에 한 번 스스로 업데이트(-U)한다.</li>
 * <li>ffmpeg: tools/ → PATH → 흔한 설치 자리. 없으면 알려 주기만 한다 (크기가 커서 자동으로 받지 않는다).</li>
 * <li>유튜브 서명 풀이에 쓰는 자바스크립트 실행기: deno 가 있으면 yt-dlp 가 알아서 쓰고, 없으면 node 를 알려 준다.</li>
 * </ul>
 */
public final class MusicTools {
    private MusicTools() {}

    private static final boolean WIN = System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    private static final long UPDATE_EVERY_MS = 24L * 3600 * 1000;

    public static Path toolsDir() {
        return FireworksConfig.scriptDir().resolve("tools");
    }

    /** yt-dlp 경로. 없으면 받는다. */
    public static String ytDlp(Consumer<String> say) throws IOException {
        Path local = toolsDir().resolve(WIN ? "yt-dlp.exe" : "yt-dlp");
        if (Files.isRegularFile(local)) {
            selfUpdate(local);
            return local.toString();
        }
        String onPath = onPath(WIN ? "yt-dlp.exe" : "yt-dlp");
        if (onPath != null) return onPath;
        if (!FireworksConfig.get().musicAutoInstall) {
            throw new IOException("yt-dlp 가 없습니다. " + local + " 에 두거나 PATH 에 넣어 주세요");
        }
        String asset = WIN ? "yt-dlp.exe" : (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("mac") ? "yt-dlp_macos" : "yt-dlp_linux");
        say.accept("yt-dlp 를 공식 GitHub 릴리스에서 받는 중…");
        download("https://github.com/yt-dlp/yt-dlp/releases/latest/download/" + asset, local);
        if (!WIN) local.toFile().setExecutable(true);
        Files.writeString(toolsDir().resolve("yt-dlp.checked"), Long.toString(System.currentTimeMillis()));
        NewYearCountdown.LOGGER.info("[불꽃 음악] yt-dlp 를 받았습니다: {}", local);
        return local.toString();
    }

    /** 우리가 받아 둔 yt-dlp 는 하루에 한 번 업데이트한다 (실패해도 그대로 쓴다). */
    private static void selfUpdate(Path exe) {
        Path mark = toolsDir().resolve("yt-dlp.checked");
        try {
            long last = Files.exists(mark) ? Long.parseLong(Files.readString(mark).trim()) : 0;
            if (System.currentTimeMillis() - last < UPDATE_EVERY_MS) return;
            Files.writeString(mark, Long.toString(System.currentTimeMillis()));
            Result r = run(List.of(exe.toString(), "-U"), 120, null);
            NewYearCountdown.LOGGER.info("[불꽃 음악] yt-dlp -U: {}", r.tail(200));
        } catch (Exception e) {
            NewYearCountdown.LOGGER.warn("[불꽃 음악] yt-dlp 업데이트 실패: {}", e.toString());
        }
    }

    /** 유튜브가 바뀌어 받기가 실패했을 때 한 번 더 업데이트해 본다. 업데이트됐으면 true. */
    static boolean forceUpdate(String exe) {
        if (!exe.startsWith(toolsDir().toString())) return false;
        try {
            Result r = run(List.of(exe, "-U"), 120, null);
            Files.writeString(toolsDir().resolve("yt-dlp.checked"), Long.toString(System.currentTimeMillis()));
            return r.out.toLowerCase(Locale.ROOT).contains("updated yt-dlp to");
        } catch (Exception e) {
            return false;
        }
    }

    /** ffmpeg 경로. 없으면 예외. */
    public static String ffmpeg() throws IOException {
        String exe = WIN ? "ffmpeg.exe" : "ffmpeg";
        List<String> cands = new ArrayList<>();
        cands.add(toolsDir().resolve(exe).toString());
        cands.add(toolsDir().resolve("ffmpeg/bin/" + exe).toString());
        String p = onPath(exe);
        if (p != null) cands.add(p);
        if (WIN) {
            cands.add("C:/ffmpeg/bin/ffmpeg.exe");
            String la = System.getenv("LOCALAPPDATA");
            if (la != null) cands.add(la + "/Microsoft/WinGet/Links/ffmpeg.exe");
        } else {
            cands.add("/usr/bin/ffmpeg");
            cands.add("/usr/local/bin/ffmpeg");
            cands.add("/opt/homebrew/bin/ffmpeg");
        }
        for (String c : cands) if (new File(c).isFile()) return c;
        throw new IOException("ffmpeg 이 없습니다. " + toolsDir().resolve(exe) + " 에 두거나 PATH 에 넣어 주세요 (https://ffmpeg.org/download.html)");
    }

    /** yt-dlp 에 넘길 자바스크립트 실행기 옵션 (deno 가 있으면 기본값이라 아무것도 안 붙인다). */
    static List<String> jsRuntimeArgs() {
        if (onPath(WIN ? "deno.exe" : "deno") != null) return List.of();
        String node = onPath(WIN ? "node.exe" : "node");
        if (node != null) return List.of("--js-runtimes", "node:" + node);
        String bun = onPath(WIN ? "bun.exe" : "bun");
        if (bun != null) return List.of("--js-runtimes", "bun:" + bun);
        return List.of();
    }

    static String onPath(String exe) {
        String path = System.getenv("PATH");
        if (path == null) return null;
        for (String dir : path.split(File.pathSeparator)) {
            if (dir.isBlank()) continue;
            File f = new File(dir.replace("\"", ""), exe);
            if (f.isFile()) return f.getPath();
        }
        return null;
    }

    private static void download(String url, Path to) throws IOException {
        Files.createDirectories(to.getParent());
        Path part = to.resolveSibling(to.getFileName() + ".part");
        HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.ALWAYS).connectTimeout(Duration.ofSeconds(20)).build();
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(5)).header("User-Agent", "newyear-countdown").GET().build();
        try {
            HttpResponse<Path> res = http.send(req, HttpResponse.BodyHandlers.ofFile(part));
            if (res.statusCode() != 200) throw new IOException("HTTP " + res.statusCode() + " (" + url + ")");
            if (Files.size(part) < 1_000_000) throw new IOException("받은 파일이 너무 작습니다 (" + Files.size(part) + " 바이트)");
            Files.move(part, to, StandardCopyOption.REPLACE_EXISTING);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("중단됨");
        } finally {
            Files.deleteIfExists(part);
        }
    }

    // ------------------------------------------------------------------ 실행

    /** 끝난 프로그램의 종료 코드와 출력(표준 출력+오류, UTF-8). */
    record Result(int code, String out) {
        String tail(int max) {
            String s = out.strip();
            return s.length() <= max ? s : "…" + s.substring(s.length() - max);
        }
    }

    /** 프로그램을 실행해 끝날 때까지 기다린다. line 이 있으면 줄마다 넘긴다. 시간이 넘으면 죽인다. */
    static Result run(List<String> cmd, int timeoutSec, Consumer<String> line) throws IOException {
        ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true);
        pb.environment().put("PYTHONIOENCODING", "utf-8");
        pb.environment().put("PYTHONUTF8", "1");
        Process p = pb.start();
        p.getOutputStream().close();
        StringBuilder all = new StringBuilder();
        Thread reader = new Thread(() -> {
            try (InputStream in = p.getInputStream()) {
                ByteArrayOutputStream cur = new ByteArrayOutputStream();
                int c;
                while ((c = in.read()) >= 0) {
                    if (c == '\n' || c == '\r') {
                        if (cur.size() > 0) {
                            String s = cur.toString(StandardCharsets.UTF_8);
                            cur.reset();
                            synchronized (all) {
                                if (all.length() < 200_000) all.append(s).append('\n');
                            }
                            if (line != null) line.accept(s);
                        }
                    } else {
                        cur.write(c);
                    }
                }
                if (cur.size() > 0) {
                    synchronized (all) {
                        all.append(cur.toString(StandardCharsets.UTF_8));
                    }
                }
            } catch (IOException ignored) {
                // 프로세스가 끝나면 닫힌다
            }
        }, "newyearcountdown-music-proc");
        reader.setDaemon(true);
        reader.start();
        try {
            if (!p.waitFor(timeoutSec, TimeUnit.SECONDS)) {
                p.descendants().forEach(ProcessHandle::destroyForcibly);
                p.destroyForcibly();
                throw new IOException("시간이 너무 오래 걸려 멈췄습니다 (" + timeoutSec + "초)");
            }
            reader.join(2000);
        } catch (InterruptedException e) {
            p.descendants().forEach(ProcessHandle::destroyForcibly);
            p.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("취소됨");
        }
        synchronized (all) {
            return new Result(p.exitValue(), all.toString());
        }
    }
}
