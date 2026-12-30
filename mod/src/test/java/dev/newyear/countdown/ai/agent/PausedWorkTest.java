package dev.newyear.countdown.ai.agent;

import static org.junit.jupiter.api.Assertions.*;

import dev.newyear.countdown.ai.wish.Wish;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 한도에 걸려 멈춘 소원: 같은 대화에서 이어 갈 수 있는 상태와, 이어 갈 때 다시 보내는 '이미 한 일'. */
class PausedWorkTest {
    private static AgentRunner.ToolTrace call(String name, String args, String out) {
        return new AgentRunner.ToolTrace(name, args, out, 0);
    }

    @Test
    void aPausedWishIsStillAnOpenConversation() {
        assertTrue(Wish.State.PAUSED.conversational());
        assertFalse(Wish.State.PAUSED.terminal());
        Wish w = new Wish();
        assertFalse(w.hasPausedWork());
        w.pausedWork = null;   // 예전 기록
        assertFalse(w.hasPausedWork());
    }

    @Test
    void callsAreKeptInOrderAcrossSeveralPauses() {
        String first = PausedWork.add("", List.of(call("inspect_region", "{}", "ok1"), call("validate_script", "{\"code\":\"a\\nb\"}", "ok2")));
        String both = PausedWork.add(first, List.of(call("activate_script", "{}", "ok3")));
        assertTrue(both.startsWith(first));
        assertTrue(both.indexOf("ok1") < both.indexOf("ok2") && both.indexOf("ok2") < both.indexOf("ok3"));
        assertEquals(3, both.lines().count());
        assertEquals(first, PausedWork.add(first, List.of()));
        assertEquals("", PausedWork.add(null, List.of()));
    }

    @Test
    void theNoteStaysShortAndKeepsTheNewestWork() {
        List<AgentRunner.ToolTrace> many = new ArrayList<>();
        for (int i = 0; i < 30; i++) many.add(call("validate_script", "x".repeat(9000), "result" + i + "y".repeat(9000)));
        String note = PausedWork.add("- old {} => gone\n".repeat(900), many);
        assertTrue(note.length() <= PausedWork.MAX, "" + note.length());
        assertTrue(note.contains("result29"));
        assertFalse(note.contains("result0y"));
        String later = PausedWork.add(note, List.of(call("notify", "{}", "last")));
        assertTrue(later.length() <= PausedWork.MAX);
        assertTrue(later.endsWith("last\n"));
        for (String line : later.split("\n")) assertTrue(line.startsWith("- "), "줄 가운데를 자르지 않는다");
    }
}
