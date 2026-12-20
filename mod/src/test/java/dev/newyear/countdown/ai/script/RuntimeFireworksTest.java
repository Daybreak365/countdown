package dev.newyear.countdown.ai.script;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RuntimeFireworksTest {
    private static ScriptValidator.Report check(String code) {
        ScriptRecord rec = new ScriptRecord();
        rec.id = "fw-test";
        rec.name = "fw-test";
        rec.code = code;
        return ScriptValidator.validate(rec, List.of(), 0);
    }

    @Test
    void showAndBurstValidateInDryRun() {
        // 한글 글꼴이 없는 곳(리눅스 CI)에서는 점 글꼴로 그릴 수 있는 글자로
        String text = dev.newyear.countdown.fireworks.FwArt.text("새해 복") != null ? "새해 복" : "HAPPY 2027";
        var r = check("let end = fireworks.show([{t:3, text:'" + text + "', color:'gold'}, {t:2, type:'peony', x:-30, color:'red'}]);"
                + "fireworks.burst(pos(10, 120, 10), {type:'ring', color:'pink'}); log(end);");
        assertTrue(r.ok, () -> String.join("\n", r.errors));
        assertTrue(r.effects.stream().anyMatch(e -> e.startsWith("fireworks show (2 shells")), r.effects::toString);
        assertTrue(r.effects.stream().anyMatch(e -> e.startsWith("firework burst ring")), r.effects::toString);
    }

    @Test
    void badShowsAreRejected() {
        assertFalse(check("fireworks.show([]);").ok);
        assertFalse(check("fireworks.show([{t:2, type:'no-such-shell'}]);").ok);
        StringBuilder many = new StringBuilder("fireworks.show([");
        for (int i = 0; i < RuntimeFireworks.MAX_CUES + 1; i++) many.append("{t:").append(i % 10).append("},");
        many.append("]);");
        assertFalse(check(many.toString()).ok);
    }
}
