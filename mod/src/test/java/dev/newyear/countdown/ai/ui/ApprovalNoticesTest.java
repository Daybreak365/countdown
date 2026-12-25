package dev.newyear.countdown.ai.ui;

import dev.newyear.countdown.ai.script.ScriptRecord;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ApprovalNoticesTest {
    private static ScriptRecord pending(String id, long created) {
        ScriptRecord r = new ScriptRecord();
        r.id = id;
        r.name = "wall";
        r.abilityLabel = "거대한 성벽";
        r.ownerName = "눈송이";
        r.created = created;
        r.state = ScriptRecord.State.PENDING_APPROVAL;
        r.stateReason = "1025 blocks";
        return r;
    }

    private static void commands(Component c, List<String> out) {
        if (c.getStyle().getClickEvent() instanceof ClickEvent.RunCommand run) out.add(run.command());
        for (Component s : c.getSiblings()) commands(s, out);
        if (c.getContents() instanceof TranslatableContents t) for (Object o : t.getArgs()) if (o instanceof Component s) commands(s, out);
    }

    @Test void buttonsRunTheApprovalCommands() {
        ScriptRecord r = pending("s-1", 1);
        List<String> found = new ArrayList<>();
        commands(ApprovalNotices.buttons(r), found);
        assertEquals(List.of("/wishai approve s-1", "/wishai deny s-1"), found, "nothing to preview without blocks");

        r.preview.add(new ScriptRecord.BlockChange());
        found.clear();
        commands(ApprovalNotices.buttons(r), found);
        assertEquals(List.of("/wishai script s-1 preview", "/wishai approve s-1", "/wishai deny s-1"), found);
        assertTrue(ApprovalNotices.buttons(r).getString().startsWith(" "), "belongs to the line above");
        assertEquals("승인 요청 — 눈송이님의 소원 '거대한 성벽'", ApprovalNotices.head(r).getString());
    }

    @Test void reasonsAreShortAndKorean() {
        assertEquals("블록 2,109칸을 바꿉니다", ApprovalNotices.reason("changes 2109 blocks (threshold 1024)").getString());
        assertEquals("uses world.explode", ApprovalNotices.reason("uses world.explode").getString());
        assertEquals(91, ApprovalNotices.reason("x".repeat(200)).getString().length());
    }

    @Test void onlyWaitingScriptsAreShownOldestFirst() {
        ScriptRecord late = pending("late", 9), early = pending("early", 3), done = pending("done", 1);
        done.state = ScriptRecord.State.ACTIVE;
        assertEquals(List.of(early, late), ApprovalNotices.pending(List.of(late, done, early)));
    }
}
