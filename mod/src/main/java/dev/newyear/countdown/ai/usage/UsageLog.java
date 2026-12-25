package dev.newyear.countdown.ai.usage;

import com.google.gson.JsonObject;
import dev.newyear.countdown.ai.openai.ApiResponse;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;

/**
 * 요청 하나에 한 줄(약 200바이트)씩 남기는 비용 기록: 월드/newyearcountdown_ai/usage-log/2026-12.jsonl.
 * 토큰 수와 비용, 번호(턴·소원·플레이어 UUID)만 적는다. 소원 내용·이름·API 키는 적지 않는다.
 * AI 작업 스레드에서 부른다 (서버 스레드에서 디스크를 기다리지 않는다). 분석: mod/tools/wishcost.
 */
public final class UsageLog {
    static final long MAX_BYTES = 32L << 20;   // 한 달 약 16만 요청
    private final Path dir;
    private final ZoneId zone;

    public UsageLog(Path dir, ZoneId zone) {
        this.dir = dir;
        this.zone = zone;
    }

    /** 누가·무엇 때문에 보낸 요청인지. 모르는 값은 null. */
    public record Source(String player, String wish, String turn, String feature, String model, String effort, String layout) {}

    public void request(Source s, ApiResponse.Usage u, double usd, double uncachedUsd) {
        JsonObject o = line("req", s);
        o.addProperty("in", u.input());
        o.addProperty("cached", u.cachedInput());
        o.addProperty("w30", u.cacheWrite30m());
        o.addProperty("w12", u.cacheWrite12h());
        o.addProperty("out", u.output());
        o.addProperty("reason", u.reasoning());
        o.addProperty("usd", Math.round(usd * 1e7) / 1e7);
        o.addProperty("nocache", Math.round(uncachedUsd * 1e7) / 1e7);
        append(o);
    }

    public void turn(Source s, int calls, int tools, long ms, String error) {
        JsonObject o = line("turn", s);
        o.addProperty("calls", calls);
        o.addProperty("tools", tools);
        o.addProperty("ms", ms);
        if (error != null) o.addProperty("error", error);
        append(o);
    }

    private static JsonObject line(String kind, Source s) {
        JsonObject o = new JsonObject();
        o.addProperty("k", kind);
        o.addProperty("t", System.currentTimeMillis());
        add(o, "turn", s.turn());
        add(o, "wish", s.wish());
        add(o, "player", s.player());
        add(o, "feature", s.feature());
        add(o, "model", s.model());
        add(o, "effort", s.effort());
        add(o, "layout", s.layout());
        return o;
    }

    private static void add(JsonObject o, String k, String v) {
        if (v != null) o.addProperty(k, v);
    }

    private synchronized void append(JsonObject o) {
        try {
            Path f = dir.resolve(YearMonth.from(Instant.now().atZone(zone)) + ".jsonl");
            if (Files.exists(f)) {
                if (Files.size(f) > MAX_BYTES) return;
            } else {
                Files.createDirectories(dir);
            }
            Files.writeString(f, o + "\n", StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            // 기록을 못 남겨도 소원은 계속된다 (합계는 usage.json 에 있다)
        }
    }
}
