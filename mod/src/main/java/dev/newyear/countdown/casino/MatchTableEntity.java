package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * 솜씨로 겨루는 게임(포켓볼·다트)의 공통 부분: 참가와 판돈, 시작, 차례, 자리를 비운 사람, 모인 칩을 이긴 사람에게 주기.
 *
 * 두 사람 이상이면 저마다 판돈을 내고 이긴 사람이 모두 갖는다 (수수료 없음). 혼자면 칩 없이 한다:
 * 솜씨로 이기는 게임에 기계가 칩을 걸면 잘하는 사람이 끝없이 벌 수 있기 때문이다.
 */
public abstract class MatchTableEntity extends CasinoTableEntity {
    /** 참가를 받는 중, 끝나고 결과를 보여 주는 중. 그 사이는 게임마다 다르다 (1 ~ 8). */
    public static final int OPEN = 0, OVER = 9;
    public static final int[] STAKES = {0, 50, 100, 250, 500, 1000, 2500, 5000};
    /** 결과를 보여 주는 틱, 자리를 비워도 기다려 주는 틱. */
    public static final int OVER_TICKS = 160, AWAY_TICKS = 300;
    /** 판이 끝난 뒤 한 판 더 할지 기다려 주는 틱 (그 안에 누르지 않으면 자리에서 빠진다). */
    public static final int AGAIN_TICKS = 400;
    protected static final String K = "casino.newyearcountdown.match.";
    /** 눈사람 상대. */
    public static final UUID SNOWMAN = new UUID(0, 0x534E4F57);

    public static final class Seat {
        public final UUID id;
        public String name;
        /** 이번 판에 낸 칩. */
        public long paid;
        /** 도중에 떠났다. */
        public boolean out;
        /** 이겼다 (OVER). */
        public boolean won;
        /** 앞 판을 하고 남아 있을 뿐, 다음 판을 하겠다고 아직 누르지 않았다 (OPEN). 모르는 새에 판돈을 다시 내지 않게. */
        public boolean rest;
        /** 서버: 연달아 시간을 넘긴 횟수, 자리를 비운 틱. */
        int late, away;

        Seat(UUID id, String name) {
            this.id = id;
            this.name = name;
        }

        public boolean snowman() {
            return SNOWMAN.equals(id);
        }
    }

    public int phase = OPEN, stakeLevel = 2, turn;
    public final List<Seat> seats = new ArrayList<>();
    public long overAt = NEVER;
    /** 서버: 이 객체에서 시작한 판인지. 서버가 다시 켜졌으면 하던 판은 돌려주고 닫는다. */
    private boolean live;
    /** 서버: 참가를 다시 받기 시작한 때. */
    private long openedAt = NEVER;
    /** 서버: 지금 판을 하고 있는 기계들 (한 사람이 두 기계에서 한꺼번에 겨루지 않게). */
    private static final Map<MatchTableEntity, Boolean> LIVE = new WeakHashMap<>();

    protected MatchTableEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    // ------------------------------------------------------------------ 게임마다 다른 것

    /** 언어 키에 쓰는 이름 (pool · darts). */
    public abstract String key();

    public abstract int maxSeats();

    /** 모두 준비됐다: 첫 차례로. */
    protected abstract void begin(ServerLevel sl, long now);

    /** 하던 사람이 떠났다 (out 은 이미 true). */
    protected abstract void left(ServerLevel sl, Seat s, long now);

    protected abstract void play(ServerLevel sl, long now);

    /** 판을 치우고 참가를 받는 모습으로. */
    protected abstract void reset();

    /** 소리와 알림의 자리. */
    protected abstract Vec3 center();

    // ------------------------------------------------------------------ 상태 읽기

    public boolean playing() {
        return phase != OPEN && phase != OVER;
    }

    public int stake() {
        return STAKES[Math.max(0, Math.min(STAKES.length - 1, stakeLevel))];
    }

    public Seat seat(UUID id) {
        for (Seat s : seats) if (s.id.equals(id)) return s;
        return null;
    }

    /** 지금 차례인 사람 (없으면 null). */
    public Seat active() {
        return playing() && turn >= 0 && turn < seats.size() ? seats.get(turn) : null;
    }

    public boolean myTurn(UUID id) {
        Seat s = active();
        return s != null && s.id.equals(id);
    }

    public long pot() {
        long v = 0;
        for (Seat s : seats) v += s.paid;
        return v;
    }

    /** 혼자(또는 눈사람과) 하는 판인지: 칩이 걸리지 않는다. */
    public boolean solo() {
        int n = 0;
        for (Seat s : seats) if (!s.snowman()) n++;
        return n <= 1;
    }

    @Override
    public long chipsOf(UUID id) {
        Seat s = seat(id);
        return s == null || s.out || !playing() ? 0 : s.paid;
    }

    // ------------------------------------------------------------------ 참가 (서버)

    protected void changeStake(ServerPlayer p, int by, Vec3 hit) {
        if (phase != OPEN) return;
        // 이미 참가한 사람이 모르는 새에 판돈이 바뀌지 않게
        if (seats.size() > 1 || seats.size() == 1 && seat(p.getUUID()) == null) {
            p.sendOverlayMessage(Component.translatable(K + "stake_locked"));
            return;
        }
        int next = Math.max(0, Math.min(STAKES.length - 1, stakeLevel + by));
        playAt(hit, next == stakeLevel ? SoundEvents.STONE_BUTTON_CLICK_OFF : Casino.CHIP, 0.5f, next == stakeLevel ? 0.7f : by > 0 ? 1.2f : 0.95f);
        if (next == stakeLevel) return;
        stakeLevel = next;
        sync();
    }

    /** "참가" 단추: 들어오거나 나간다. */
    protected boolean toggle(ServerPlayer p, Vec3 hit) {
        if (phase == OVER) open();
        if (phase != OPEN) {
            p.sendOverlayMessage(Component.translatable(K + "busy"));
            return false;
        }
        Seat s = seat(p.getUUID());
        if (s != null) seats.remove(s);
        else {
            if (!freeUp(p)) return false;
            if (seats.size() >= maxSeats()) {
                p.sendOverlayMessage(Component.translatable(K + "full"));
                return false;
            }
            // 혼자면 칩이 필요 없으므로 모자라도 들어올 수 있지만, 둘째부터는 판돈이 있어야 한다
            if (!seats.isEmpty() && CasinoBank.chipValue(p) < stake()) {
                p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.zone.cant_afford", CasinoChips.format(stake())));
                return false;
            }
            seats.add(new Seat(p.getUUID(), p.getGameProfile().name()));
            for (Seat o : seats) {
                ServerPlayer q = player(o.id);
                if (q != null && q != p) q.sendOverlayMessage(Component.translatable(K + "joined", p.getGameProfile().name()));
            }
        }
        playAt(hit, s == null ? Casino.DICE_SET : SoundEvents.UI_BUTTON_CLICK.value(), 0.5f, s == null ? 1.2f : 0.9f);
        sync();
        return true;
    }

    /** "시작" 단추. 참가하지 않은 사람이 누르면 참가부터 한다. */
    protected void start(ServerPlayer p, Vec3 hit) {
        if (phase == OVER) open();
        if (phase != OPEN) return;
        if (seat(p.getUUID()) == null ? !toggle(p, hit) : !freeUp(p)) return;
        if (seats.removeIf(s -> !present(s.id) || busyElsewhere(s.id))) sync();
        Seat me = seat(p.getUUID());
        if (me == null) return;
        if (me.rest) {
            me.rest = false;
            sync();
        }
        // 앞 판을 하고 남아 있는 사람에게는 판돈을 다시 낼지 물어본다
        for (Seat s : seats) if (s.rest) {
            p.sendOverlayMessage(Component.translatableWithFallback(K + "wait_again", "%s님이 시작을 누르면 다시 시작합니다", s.name));
            ServerPlayer q = player(s.id);
            q.sendOverlayMessage(Component.translatableWithFallback(K + "again", "%s님이 한 판 더 하자고 합니다 · %s · 하려면 시작을 누르세요", me.name, stakeText()));
            notify(q, SoundEvents.NOTE_BLOCK_CHIME.value(), 0.5f, 1.4f);
            return;
        }
        if (seats.size() > 1) {
            int stake = stake();
            for (Seat s : List.copyOf(seats)) {
                ServerPlayer q = player(s.id);
                if (q != null && CasinoBank.chipValue(q) >= stake) continue;
                seats.remove(s);
                Component no = Component.translatable(K + "cant_pay", s.name);
                for (Seat o : seats) if (player(o.id) != null) player(o.id).sendOverlayMessage(no);
                if (q != null) q.sendOverlayMessage(Component.translatable("casino.newyearcountdown.zone.cant_afford", CasinoChips.format(stake)));
                sync();
                return;   // 상대가 바뀌었으니 다시 눌러 시작한다
            }
            for (Seat s : seats) if (stake > 0 && CasinoBank.pay(player(s.id), stake)) s.paid = stake;
        }
        for (Seat s : seats) {
            s.out = s.won = false;
            s.late = s.away = 0;
        }
        live = true;
        LIVE.put(this, true);
        turn = 0;
        begin((ServerLevel) level, level.getGameTime());
        playAt(center(), Casino.CHIP, 0.8f, 1.0f);
        sync();
    }

    private Component stakeText() {
        return stake() == 0 ? Component.translatable(K + "free") : Component.translatable(K + "stake", CasinoChips.format(stake()));
    }

    /** 이 사람이 겨루는 중인 다른 기계 (없으면 null). */
    private MatchTableEntity elsewhere(UUID id) {
        for (MatchTableEntity m : LIVE.keySet()) {
            if (m == this || m.isRemoved() || m.level != level || !m.playing()) continue;
            Seat s = m.seat(id);
            if (s != null && !s.out) return m;
        }
        return null;
    }

    private boolean busyElsewhere(UUID id) {
        return elsewhere(id) != null;
    }

    /** 다른 기계에 두고 온 판이 있으면: 혼자 하던 판은 그냥 접고, 사람과 겨루던 판이면 막고 false. */
    private boolean freeUp(ServerPlayer p) {
        MatchTableEntity m = elsewhere(p.getUUID());
        if (m == null) return true;
        if (m.solo()) {
            m.forfeit(m.seat(p.getUUID()), level.getGameTime());
            return true;
        }
        p.sendOverlayMessage(Component.translatableWithFallback(K + "elsewhere", "다른 기계에서 하던 판을 먼저 끝내세요"));
        return false;
    }

    /** 하던 판에서 떠난다 (기권). */
    protected void forfeit(Seat s, long now) {
        if (!playing() || s.out) return;
        s.out = true;
        for (Seat o : seats) {
            ServerPlayer q = player(o.id);
            if (q != null) q.sendSystemMessage(Component.translatable(K + "left", s.name).withStyle(ChatFormatting.GRAY));
        }
        left((ServerLevel) level, s, now);
        sync();
    }

    /** 이긴 사람들이 모인 칩을 나누어 갖는다. text = 결과 줄의 앞부분. winners 가 비면 모두 돌려준다. */
    protected void finish(List<Seat> winners, Component text, long now) {
        long pot = pot();
        int n = 0;
        for (Seat s : winners) if (!s.snowman()) n++;
        for (Seat s : seats) {
            s.won = winners.contains(s);
            if (s.snowman()) continue;
            ServerPlayer p = player(s.id);
            if (pot > 0) {
                long back = winners.isEmpty() ? s.paid : s.won ? pot / n + (s == winners.get(0) ? pot % n : 0) : 0;   // 나누고 남은 칩은 첫 사람에게
                settle(s.id, s.name, s.paid, back, text);
            } else if (p != null) {
                p.sendSystemMessage(Component.translatable(K + (s.won ? "won" : winners.isEmpty() ? "done" : "lost"), text).withStyle(s.won ? ChatFormatting.GOLD : ChatFormatting.GRAY));
                if (s.won) notify(p, Casino.WIN, 0.9f, 1.0f);
            }
            s.paid = 0;
        }
        phase = OVER;
        overAt = now;
        live = false;
        LIVE.remove(this);
        sync();
    }

    /** 결과를 치우고 다시 참가를 받는다. 떠난 사람과 눈사람은 빠지고, 남은 사람은 한 판 더 하겠다고 누를 때까지 자리만 지킨다. */
    protected void open() {
        phase = OPEN;
        seats.removeIf(s -> s.out || s.snowman() || !present(s.id));
        for (Seat s : seats) {
            s.won = false;
            s.rest = true;
        }
        openedAt = level.getGameTime();
        turn = 0;
        reset();
        sync();
    }

    /** 차례가 된 사람에게 알린다. */
    protected void callTurn() {
        Seat s = active();
        ServerPlayer p = s == null ? null : player(s.id);
        if (p == null) return;
        p.sendOverlayMessage(Component.translatable("casino.newyearcountdown." + key() + ".your_turn"));
        if (seats.size() > 1) notify(p, SoundEvents.NOTE_BLOCK_CHIME.value(), 0.5f, 1.4f);
    }

    @Override
    protected void tick(ServerLevel sl, long now) {
        if (phase == OPEN) {
            if (now % 20 == 0 && seats.removeIf(s -> !present(s.id) || s.rest && now - openedAt >= AGAIN_TICKS)) sync();
            return;
        }
        if (phase == OVER) {
            if (now - overAt >= OVER_TICKS) open();
            return;
        }
        if (!live) {
            refundAll();
            sync();
            return;
        }
        boolean anyone = false, late = false;
        for (Seat s : seats) {
            if (s.snowman() || s.out) continue;
            s.away = present(s.id) ? 0 : s.away + 1;
            anyone |= s.away == 0;
            late |= s.away >= AWAY_TICKS;
        }
        if (late && !anyone && !solo()) {
            // 모두 함께 자리를 떴다 (다 같이 불꽃을 보러 갔다): 앞자리 사람만 지지 않게 판을 물린다
            for (Seat s : seats) if (player(s.id) != null) player(s.id).sendSystemMessage(Component.translatableWithFallback(K + "all_left", "모두 자리를 비워 판을 물렸습니다. 낸 칩은 돌려드렸습니다").withStyle(ChatFormatting.GRAY));
            refundAll();
            sync();
            return;
        }
        for (Seat s : List.copyOf(seats)) {
            if (s.snowman() || s.out) continue;
            if (s.away >= AWAY_TICKS || s.away > 0 && player(s.id) == null && solo()) forfeit(s, now);
            if (!playing()) return;
        }
        play(sl, now);
    }

    @Override
    public void refundAll() {
        if (level != null && level.getServer() != null) for (Seat s : seats) if (s.paid > 0) CasinoBank.credit(level.getServer(), s.id, s.name, s.paid);
        for (Seat s : seats) s.paid = 0;
        seats.clear();
        phase = OPEN;
        turn = 0;
        live = false;
        LIVE.remove(this);
        reset();
    }

    // ------------------------------------------------------------------ 저장·동기화

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("phase", phase);
        out.putInt("stake", stakeLevel);
        out.putInt("turn", turn);
        out.putLong("over", overAt);
        ValueOutput.ValueOutputList list = out.childrenList("seats");
        for (Seat s : seats) {
            ValueOutput c = list.addChild();
            c.store("p", UUIDUtil.CODEC, s.id);
            c.putString("n", s.name);
            c.putLong("c", s.paid);
            c.putBoolean("o", s.out);
            c.putBoolean("w", s.won);
            c.putBoolean("r", s.rest);
        }
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        phase = Math.max(OPEN, Math.min(OVER, in.getIntOr("phase", OPEN)));
        stakeLevel = Math.max(0, Math.min(STAKES.length - 1, in.getIntOr("stake", 2)));
        turn = in.getIntOr("turn", 0);
        overAt = in.getLongOr("over", NEVER);
        seats.clear();
        for (ValueInput c : in.childrenListOrEmpty("seats")) {
            UUID id = c.read("p", UUIDUtil.CODEC).orElse(null);
            if (id == null) continue;
            Seat s = new Seat(id, c.getStringOr("n", ""));
            s.paid = Math.max(0, c.getLongOr("c", 0));
            s.out = c.getBooleanOr("o", false);
            s.won = c.getBooleanOr("w", false);
            s.rest = c.getBooleanOr("r", false);
            seats.add(s);
        }
        if (seats.isEmpty()) phase = OPEN;
    }
}
