package dev.newyear.countdown.ai.agent;

import dev.newyear.countdown.ai.wish.Quest;
import dev.newyear.countdown.ai.wish.Wish;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class WishContinuationTest {
    @Test void uiTurnsKeepTheStoredOwnerEvenWithoutAnOnlinePlayer() {
        Wish wish = new Wish();
        wish.id = "wish";
        UUID owner = UUID.randomUUID();
        wish.player = owner.toString();
        TurnRequest answer = TurnRequest.ui(wish, "friend declined");
        assertEquals(wish.id, answer.wishId());
        assertEquals(owner, answer.player());
        assertEquals(TurnRequest.Kind.UI, answer.kind());

        wish.player = null;
        assertNull(TurnRequest.ui(wish, "timed out").player());
    }

    @Test void resumingWithSeveralDraftsRequiresAnUnambiguousMatch() {
        Quest gift = draft("gift", "선물하기");
        Quest walk = draft("walk", "산책하기");
        Map<String, Quest> quests = Map.of(gift.id, gift, walk.id, walk);
        Wish wish = new Wish();
        wish.questIds = List.of(gift.id, walk.id);

        assertSame(walk, Tools.reusableDraft(wish, quests, wish.questIds, walk.title));
        assertThrows(Tools.ToolError.class, () -> Tools.reusableDraft(wish, quests, wish.questIds, "새 제목"));
        assertNull(Tools.reusableDraft(wish, quests, List.of(), "서로 다른 새 과제"));

        gift.state = Quest.State.CANCELLED;
        assertSame(walk, Tools.reusableDraft(wish, quests, wish.questIds, "새 제목"));
        walk.preparing = false;
        assertNull(Tools.reusableDraft(wish, quests, wish.questIds, walk.title));
    }

    private static Quest draft(String id, String title) {
        Quest q = new Quest();
        q.id = id;
        q.title = title;
        q.preparing = true;
        return q;
    }
}
