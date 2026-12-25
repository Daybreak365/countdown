package dev.newyear.countdown.ai.agent;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/** 비용 분석 도구(tools/wishcost)가 쓰는 고정 프롬프트 덤프: build/wishcost/static-prompt.json. 유료 호출 없음. */
class PromptDumpTest {
    @Test
    void staticPromptIsDeterministicAndDumped() throws Exception {
        assertEquals(Prompts.instructions(), Prompts.instructions());
        assertEquals(Tools.definitions().toString(), Tools.definitions().toString());
        JsonObject o = new JsonObject();
        o.addProperty("version", Prompts.VERSION);
        o.addProperty("instructions", Prompts.instructions());
        o.add("tools", Tools.definitions());
        o.add("schema", Prompts.outputSchema());
        Path out = Path.of("build/wishcost/static-prompt.json");
        Files.createDirectories(out.getParent());
        Files.writeString(out, o.toString());
    }
}
