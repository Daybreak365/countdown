package dev.newyear.countdown.ai.agent;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.newyear.countdown.ai.AiStorage;
import dev.newyear.countdown.ai.usage.UsageTracker;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.*;

/** 이 컴퓨터의 실제 월드 데이터(임시 폴더에 복사한 것)를 새 코드로 읽는다. 데이터가 없는 곳(CI)에서는 건너뛴다. */
class SavedWishReplayTest {
    @TempDir Path dir;

    @ParameterizedTest
    @ValueSource(strings = {"world", "world_legacy"})
    void savedWishesScriptsAndUsageStillLoad(String world) throws Exception {
        Path src = Path.of("../server/" + world + "/newyearcountdown_ai");
        Assumptions.assumeTrue(Files.isRegularFile(src.resolve("state.json")));
        for (String f : new String[]{"state.json", "scripts.json", "memory.json", "usage.json"}) Files.copy(src.resolve(f), dir.resolve(f));
        AiStorage storage = new AiStorage(dir);
        var state = storage.loadState();
        JsonObject raw = JsonParser.parseString(Files.readString(src.resolve("state.json"))).getAsJsonObject();
        assertEquals(raw.getAsJsonObject("wishes").size(), state.wishes.size());
        assertEquals(JsonParser.parseString(Files.readString(src.resolve("scripts.json"))).getAsJsonArray().size(), state.scripts.size());
        assertEquals(JsonParser.parseString(Files.readString(src.resolve("memory.json"))).getAsJsonArray().size(), storage.loadMemory().size());

        AiStorage.UsageFile u = storage.loadUsage();
        UsageTracker t = new UsageTracker(ZoneId.of("Asia/Seoul"));
        t.load(u.today, u.lifetime, u.history);
        UsageTracker.Snapshot s = t.snapshot();
        AiStorage.UsageFile out = new AiStorage.UsageFile();
        out.today = s.today;
        out.lifetime = s.lifetime;
        out.history = s.history;
        storage.write(storage.snapshot(state, storage.loadMemory(), out, null));
        AiStorage.UsageFile again = storage.loadUsage();
        assertEquals(u.lifetime.costUsd, again.lifetime.costUsd);
        assertEquals(u.lifetime.inputTokens, again.lifetime.inputTokens);
        assertEquals(state.wishes.size(), storage.loadState().wishes.size());
    }
}
