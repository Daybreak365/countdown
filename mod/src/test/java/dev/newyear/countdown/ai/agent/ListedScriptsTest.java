package dev.newyear.countdown.ai.agent;

import dev.newyear.countdown.ai.script.ScriptRecord;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 끝난 스크립트가 많아도 실행 중인 능력은 AI 가 보는 목록에서 빠지지 않는다 (common_Mango 사례: 33개 중 실행 중 5개가 잘림). */
class ListedScriptsTest {
    private static final String ME = "me", OTHER = "other";
    private static final long NOW = 10_000_000_000L;
    private int n;

    private ScriptRecord script(String owner, ScriptRecord.State state, boolean lasting, long created) {
        ScriptRecord r = new ScriptRecord();
        r.id = "s-" + (n++);
        r.owner = owner;
        r.state = state;
        r.lasting = lasting;
        r.created = created;
        return r;
    }

    @Test void liveScriptsSavedLastAreNotCutByOlderEndedOnes() {
        List<ScriptRecord> all = new ArrayList<>();
        for (int i = 0; i < 28; i++) all.add(script(ME, ScriptRecord.State.STOPPED, i % 3 == 0, NOW - 100_000 + i));
        for (int i = 0; i < 6; i++) all.add(script(OTHER, ScriptRecord.State.ACTIVE, true, NOW - 50_000 + i));
        List<ScriptRecord> live = new ArrayList<>();
        live.add(script(ME, ScriptRecord.State.ACTIVE, true, NOW - 40_000));
        for (int i = 0; i < 4; i++) live.add(script(ME, ScriptRecord.State.ACTIVE, false, NOW - 1000 + i));
        all.addAll(live);
        List<ScriptRecord> listed = ContextBuilder.listedScripts(all, ME, NOW);
        assertEquals(ContextBuilder.SCRIPT_LIST_LIMIT, listed.size());
        assertTrue(listed.subList(0, 5).containsAll(live), "the player's live scripts come first");
        assertEquals(live.get(4), listed.get(0), "newest first");
        assertTrue(listed.subList(5, 11).stream().allMatch(r -> OTHER.equals(r.owner) && r.lasting), "then other players' running lasting scripts");
        assertTrue(listed.subList(11, 20).stream().allMatch(r -> ME.equals(r.owner) && r.state.ended()));
    }

    @Test void oldEndedAndOtherPlayersTemporaryScriptsStayOut() {
        List<ScriptRecord> all = List.of(
                script(ME, ScriptRecord.State.EXPIRED, false, NOW - ContextBuilder.RECENTLY_ENDED_MS - 1),
                script(OTHER, ScriptRecord.State.ACTIVE, false, NOW),
                script(OTHER, ScriptRecord.State.STOPPED, true, NOW),
                script(ME, ScriptRecord.State.SUSPENDED, true, NOW - 5),
                script(ME, ScriptRecord.State.PENDING_APPROVAL, false, NOW - 6));
        List<ScriptRecord> listed = ContextBuilder.listedScripts(all, ME, NOW);
        assertEquals(List.of(all.get(3), all.get(4)), listed);
    }

    @Test void theWholeWorldListShowsEveryLiveScript() {
        List<ScriptRecord> all = new ArrayList<>();
        for (int i = 0; i < 30; i++) all.add(script("p" + i, ScriptRecord.State.ACTIVE, false, NOW - i));
        assertEquals(30, ContextBuilder.listedScripts(all, null, NOW).size());
    }
}
