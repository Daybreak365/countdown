package dev.newyear.countdown.ai.wish;

import dev.newyear.countdown.ai.script.ScriptRecord;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 소원이 끝날 때: 실제로 해 준 것이 있어야 완료, 시간이 정해진 능력은 그 시간까지 계속. */
class WishEndingTest {
    private final Map<String, ScriptRecord> scripts = new HashMap<>();
    private final Map<String, Quest> quests = new HashMap<>();

    private ScriptRecord script(Wish w, ScriptRecord.State state, long duration, long runs) {
        ScriptRecord r = new ScriptRecord();
        r.id = "s" + scripts.size();
        r.state = state;
        r.durationTicks = duration;
        r.runs = (int) runs;
        scripts.put(r.id, r);
        w.scriptIds.add(r.id);
        return r;
    }

    private Quest quest(Wish w, Quest.State state, String script) {
        Quest q = new Quest();
        q.id = "q" + quests.size();
        q.state = state;
        q.scriptId = script;
        quests.put(q.id, q);
        w.questIds.add(q.id);
        return q;
    }

    @Test void talkingAloneDeliversNothing() {
        Wish w = new Wish();
        assertFalse(WishManager.delivered(w, scripts, quests));
        script(w, ScriptRecord.State.PENDING_APPROVAL, 1200, 0);
        quest(w, Quest.State.ACTIVE, null);
        assertFalse(WishManager.delivered(w, scripts, quests), "a script that never ran is not a result");
    }

    @Test void anythingRealCounts() {
        Wish ran = new Wish();
        script(ran, ScriptRecord.State.STOPPED, 2400, 1);
        assertTrue(WishManager.delivered(ran, scripts, quests));

        Wish quest = new Wish();
        quest(quest, Quest.State.COMPLETED, null);
        assertTrue(WishManager.delivered(quest, scripts, quests));

        Wish repairedAnOldAbility = new Wish();
        repairedAnOldAbility.results = 1;
        assertTrue(WishManager.delivered(repairedAnOldAbility, scripts, quests));
    }

    @Test void timedAbilityOutlivesItsCompletedWish() {
        Wish w = new Wish();
        w.state = Wish.State.COMPLETED;
        ScriptRecord ability = script(w, ScriptRecord.State.ACTIVE, 36000, 3);
        ScriptRecord endless = script(w, ScriptRecord.State.ACTIVE, -1, 3);
        ScriptRecord tracker = script(w, ScriptRecord.State.ACTIVE, 36000, 3);
        quest(w, Quest.State.COMPLETED, tracker.id);
        assertTrue(WishManager.runsOn(w, ability, quests, null));
        assertFalse(WishManager.runsOn(w, ability, quests, ability.id), "it called wish.complete itself");
        assertFalse(WishManager.runsOn(w, endless, quests, null));
        assertFalse(WishManager.runsOn(w, tracker, quests, null));
        w.state = Wish.State.FAILED;
        assertFalse(WishManager.runsOn(w, ability, quests, null));
    }

    @Test void closedIsAnEnd() {
        assertTrue(Wish.State.CLOSED.terminal());
        assertFalse(Wish.State.CLOSED.conversational());
    }
}
