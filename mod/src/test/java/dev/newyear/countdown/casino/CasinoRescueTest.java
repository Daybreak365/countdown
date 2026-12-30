package dev.newyear.countdown.casino;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.newyear.countdown.casino.CasinoRescue.State;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class CasinoRescueTest {
    private static CasinoData.Account lost(Consumer<CasinoData.Account> change) {
        CasinoData.Account a = new CasinoData.Account();
        a.starter = true;
        a.rounds = 3;
        a.wagered = 2000;
        change.accept(a);
        return a;
    }

    @Test
    void onlyThoseWithNothingLeftAreBroke() {
        CasinoData.Account a = lost(x -> {});
        assertEquals(State.YES, CasinoRescue.state(a, 0, 0, false));
        assertEquals(State.YES, CasinoRescue.state(a, 24, 0, false));
        assertEquals(State.NO, CasinoRescue.state(a, 25, 0, false));
        assertEquals(State.WAIT, CasinoRescue.state(a, 0, 1, false), "테이블에 걸린 칩");
        assertEquals(State.WAIT, CasinoRescue.state(a, 0, 0, true), "안 긁은 복권");
        assertEquals(State.WAIT, CasinoRescue.state(lost(x -> x.pending = 5), 0, 0, false), "받을 상금");
        assertEquals(State.WAIT, CasinoRescue.state(lost(x -> x.wishHold = 5), 0, 0, false), "소원에 맡긴 칩");
    }

    @Test
    void neverPlayedOrFreeChipsLeftOrAlreadyHelpedIsNotBroke() {
        assertEquals(State.NO, CasinoRescue.state(lost(x -> x.rounds = 0), 0, 0, false));
        assertEquals(State.NO, CasinoRescue.state(lost(x -> x.starter = false), 0, 0, false));
        assertEquals(State.NO, CasinoRescue.state(lost(x -> x.rescue = CasinoRescue.DONE), 0, 0, false));
        assertEquals(State.NO, CasinoRescue.state(lost(x -> x.rescue = CasinoRescue.OFFERED), 0, 0, false), "내민 칩을 아직 안 받은 사람");
        assertEquals(State.YES, CasinoRescue.state(lost(x -> x.rescue = CasinoRescue.TALKING), 0, 0, false), "대사 도중에 나갔다 온 사람");
    }

    @Test
    void theOneTimeGiftIsRememberedAndIsTwoThousandChips() {
        CasinoData d = new CasinoData();
        UUID done = new UUID(0, 1), fresh = new UUID(0, 2);
        d.account(done).rescue = CasinoRescue.DONE;
        d.account(fresh);
        UUID offered = new UUID(0, 3);
        d.account(offered).rescue = CasinoRescue.OFFERED;
        var nbt = d.toNbt();
        assertEquals(CasinoRescue.DONE, CasinoData.fromNbt(nbt).account(done).rescue);
        assertEquals(CasinoRescue.NONE, CasinoData.fromNbt(nbt).account(fresh).rescue);
        assertEquals(CasinoRescue.OFFERED, CasinoData.fromNbt(nbt).account(offered).rescue);
        nbt.getListOrEmpty("Accounts").forEach(t -> ((net.minecraft.nbt.CompoundTag) t).remove("Rescue"));   // 예전 월드
        assertEquals(CasinoRescue.NONE, CasinoData.fromNbt(nbt).account(done).rescue);
        assertEquals(2000, CasinoRescue.CHIPS * CasinoChips.VALUES[CasinoRescue.GIFT_TIER]);
    }
}
