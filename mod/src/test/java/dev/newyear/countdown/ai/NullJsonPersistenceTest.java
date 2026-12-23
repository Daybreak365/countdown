package dev.newyear.countdown.ai;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.newyear.countdown.ai.script.ScriptRecord;
import dev.newyear.countdown.ai.wish.Wish;
import java.nio.file.Path;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 비어 있는(null) JSON 항목이 하나라도 있으면 재시작할 때 소원과 스크립트를 통째로 잃던 문제. */
class NullJsonPersistenceTest {
    @TempDir Path dir;

    @Test
    void wishesAndScriptsSurviveARestart() {
        AiState s = new AiState();
        Wish empty = new Wish(), full = new Wish();
        empty.id = "w1";
        full.id = "w2";
        full.lastBuildPreview = JsonParser.parseString("{\"a\":null,\"b\":[1,{\"c\":\"눈\"}]}").getAsJsonObject();
        s.wishes.put("w1", empty);
        s.wishes.put("w2", full);
        ScriptRecord r = new ScriptRecord();
        r.id = "s1";
        r.stateJson.add("k", com.google.gson.JsonNull.INSTANCE);
        s.scripts.put("s1", r);

        AiStorage out = new AiStorage(dir);
        out.write(out.snapshot(s, new ArrayList<>(), new AiStorage.UsageFile(), new JsonObject()));
        AiState back = new AiStorage(dir).loadState();

        assertEquals(2, back.wishes.size());
        assertNull(back.wishes.get("w1").lastBuildPreview);
        assertEquals(full.lastBuildPreview, back.wishes.get("w2").lastBuildPreview);
        assertEquals(1, back.scripts.size());
        assertNull(back.scripts.get("s1").continuations);
        assertTrue(back.scripts.get("s1").stateJson.get("k").isJsonNull());
    }
}
