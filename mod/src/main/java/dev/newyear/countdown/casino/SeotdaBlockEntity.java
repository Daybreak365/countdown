package dev.newyear.countdown.casino;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * 세장섯다 한 판의 진행 (서버 권위).
 *
 * 열림(OPEN) — 자리를 누르면 앉고, − + 로 판돈을 정하고 "참가"를 누른다. 모두 참가하면 바로, 몇 사람만이면 READY_TICKS 뒤에 참가한 사람끼리.
 * 두 사람 이상: 판돈을 모으고 → 두 장씩 돌리고(DEAL) → 저마다 공개할 한 장을 고르고(SHOW) 베팅(BET) → 한 장씩 더 돌리고 베팅
 * → 세 장 가운데 쓸 두 장을 고르고(PICK) → 고른 두 장을 펼쳐(REVEAL) 가장 센 사람이 모인 칩을 모두 갖는다(RESULT).
 * 눈사람은 패만 돌린다. 구사가 나오면 남은 사람끼리 처음부터 다시 돌린다.
 * 한 사람: 눈사람과 둘이 한다. 두 장씩 돌리고 눈사람의 한 장은 펼쳐 놓는다. 다이(판돈을 잃는다)나 콜(판돈만큼 더 낸다)을 고르고,
 * 콜이면 한 장씩 더 받아 쓸 두 장을 고른다. 눈사람은 늘 끗이 가장 높은 두 장을 쓴다.
 *
 * 한 번 참가하면 일어날 때까지 다음 판도 저절로 함께한다. 판과 판 사이 NEXT_TICKS 동안 판돈을 바꾸거나 쉴 수 있고, 판 도중에 일어나겠다고 하면 그 판이 끝난 뒤 일어난다.
 * 칩이 참가할 만큼 없으면 저절로 일어나고, 시간이 다 되도록 고르지 않은 사람은 다음 판을 쉰다.
 *
 * 칩은 낼 때마다 가방에서 바로 나간다. 펼치지 않은 패와 무엇을 골랐는지는 그 주인에게만 보낸다.
 */
public class SeotdaBlockEntity extends CasinoTableEntity {
    public static final int OPEN = 0, DEAL = 1, BET = 2, REVEAL = 3, RESULT = 4, SHOW = 5, PICK = 6;
    public static final int GAP = 4, FLY = 7, TURN_TICKS = 400, SHOW_TICKS = 240, PICK_TICKS = 400, READY_TICKS = 200, START_TICKS = 12, NEXT_TICKS = 80, REVEAL_TICKS = 34, RESULT_TICKS = 130, IDLE_TICKS = 1200, REMATCHES = 2;
    /** 버튼: 0 ~ 6 은 SeotdaBets 의 동작, 그 뒤는 열려 있을 때의 것. */
    public static final int MINUS = 10, JOIN = 11, PLUS = 12;
    /** 공개할 장 (+ 0·1), 쓸 두 장 (+ PAIRS 의 번호). */
    public static final int SHOW_CARD = 20, PICK_PAIR = 30;
    /** 조준점이 가리키는 곳. */
    public static final int NONE = 0, BUTTON = 1, RACK = 2, SIGN = 3, SNOWMAN = 4, SEAT = 5;
    private static final int[] NO_BUTTONS = new int[0], OPEN_BUTTONS = {MINUS, JOIN, PLUS}, SOLO_BUTTONS = {SeotdaBets.DIE, SeotdaBets.CALL}, SHOW_BUTTONS = {SHOW_CARD, SHOW_CARD + 1},
            PICK_BUTTONS = {PICK_PAIR, PICK_PAIR + 1, PICK_PAIR + 2};
    private static final String K = "casino.newyearcountdown.seotda.";
    private static final SecureRandom RNG = new SecureRandom();

    public static final class Seat {
        public UUID player;
        public String name = "";
        public boolean ready;
        /** 이번 판에 함께하는 중 (다이한 뒤에도). */
        public boolean playing;
        /** 패 세 장 (서버만 안다. 클라이언트에는 펼친 것만 온다). */
        public final int[] cards = {SeotdaRules.HIDDEN, SeotdaRules.HIDDEN, SeotdaRules.HIDDEN};
        /** 공개한 장 (0·1), 쓰기로 고른 두 장 (PAIRS 의 번호), 아직이면 -1. */
        public int shown = -1, pick = -1;
        /** 이번에 고를 것을 골랐는지 (무엇인지는 몰라도 남에게도 보인다). */
        public boolean chosen;
        /** 이번 판이 끝나면 일어난다. */
        public boolean leaving;
        /** 마지막으로 고를 것을 시간이 다 되도록 고르지 않았다: 자리를 비운 사이 칩이 계속 나가지 않게 다음 판은 쉰다. */
        boolean late;
        /** 마지막으로 한 동작 (-1 = 없음), 그때 낸 칩과 시각. */
        public int last = -1;
        public long lastCost, lastAt = NEVER;
        /** 결과: 따거나 잃은 칩, 이겼는지. */
        public long net;
        public boolean won;
        long idleSince;

        public boolean taken() {
            return player != null;
        }

        void clear() {
            player = null;
            name = "";
            reset();
        }

        void reset() {
            ready = playing = won = leaving = late = false;
            fresh();
            last = -1;
            lastCost = net = 0;
            lastAt = NEVER;
        }

        /** 새로 패를 받기 전으로. */
        void fresh() {
            Arrays.fill(cards, SeotdaRules.HIDDEN);
            shown = pick = -1;
            chosen = false;
        }

        /** 겨루는 두 장. 아직 고르지 않았거나 모르면 null. */
        public int[] hand() {
            if (pick < 0) return null;
            int[] h = SeotdaRules.pair(cards, pick);
            return h[0] < 0 || h[1] < 0 ? null : h;
        }
    }

    public final Seat[] seats = new Seat[SeotdaTable.ALL];
    /** 베팅 (눈사람 자리는 늘 비어 있다). */
    public final SeotdaBets bets = new SeotdaBets(SeotdaTable.SEATS);
    public int phase = OPEN, anteLevel = 1;
    public boolean solo;
    /** 돌린 장수 (사람마다), 구사로 다시 돌린 횟수, 판 번호, 먼저 하는 자리. */
    public int dealt, rematches, deal, first;
    /** 이번에 돌리기 시작한 시각과, 그때 돌리기 전의 장수. */
    public long dealAt = NEVER, phaseEnd, turnEnd, deadline = -1, resultAt = NEVER, shownAt = NEVER;
    public int dealtFrom;
    /** 패를 펼쳤는지, 구사로 다시 하게 된 판인지. */
    public boolean open, gusa;
    private int sounds;
    /** 이번 판을 시작한 시각 (그 뒤에 앉은 사람을 가려낸다). */
    private long startedAt;
    private int[] deck = SeotdaRules.shuffled(RNG);
    private int top;
    /** 두 장섯다 때 저장된 판: 이어 갈 수 없으므로 첫 틱에 칩을 돌려주고 연다. */
    private boolean old;

    public SeotdaBlockEntity(BlockPos pos, BlockState state) {
        super(Casino.SEOTDA.type, pos, state);
        for (int i = 0; i < seats.length; i++) seats[i] = new Seat();
    }

    // ------------------------------------------------------------------ 상태 읽기 (서버·클라이언트 공용)

    public int ante() {
        return SeotdaRules.ANTES[Math.max(0, Math.min(SeotdaRules.ANTES.length - 1, anteLevel))];
    }

    public int seatOf(UUID id) {
        for (int i = 0; i < SeotdaTable.SEATS; i++) if (id != null && id.equals(seats[i].player)) return i;
        return -1;
    }

    public int count(boolean ready) {
        int n = 0;
        for (int i = 0; i < SeotdaTable.SEATS; i++) if (seats[i].taken() && (!ready || seats[i].ready)) n++;
        return n;
    }

    public boolean inGame() {
        return phase != OPEN;
    }

    /** 지금 고를 차례인 자리 (없으면 -1). */
    public int deciding() {
        return phase == BET ? bets.turn : -1;
    }

    /** 자리 s 가 패를 받은 채 살아 있는지 (눈사람 포함). */
    public boolean live(int s) {
        return s == SeotdaTable.SNOW ? solo && inGame() : seats[s].playing && bets.live[s];
    }

    public int[] buttons(int s) {
        if (s >= SeotdaTable.SEATS || !seats[s].taken()) return NO_BUTTONS;
        if (phase == OPEN) return OPEN_BUTTONS;
        if (phase == SHOW || phase == PICK) return !live(s) || seats[s].chosen ? NO_BUTTONS : phase == SHOW ? SHOW_BUTTONS : PICK_BUTTONS;
        return s != deciding() ? NO_BUTTONS : solo ? SOLO_BUTTONS : bets.actions(s);
    }

    /** 버튼이 드는 칩. */
    public long cost(int s, int action) {
        return solo ? action == SeotdaBets.CALL ? bets.ante : 0 : Math.max(0, bets.cost(s, action));
    }

    /** 패를 받는 차례 (자리 번호들): 먼저 하는 자리부터, 눈사람은 마지막. */
    public List<Integer> order() {
        List<Integer> l = new ArrayList<>();
        for (int k = 0; k < SeotdaTable.SEATS; k++) {
            int s = (first + k) % SeotdaTable.SEATS;
            if (seats[s].playing && (bets.live[s] || phase == RESULT)) l.add(s);
        }
        if (solo) l.add(SeotdaTable.SNOW);
        return l;
    }

    /** 자리 s 의 k 번째 패가 손을 떠나는 시각 (이미 돌린 것은 아주 옛날). */
    public long cardAt(int s, int k) {
        if (k < dealtFrom) return NEVER;
        List<Integer> l = order();
        return dealAt + (long) ((k - dealtFrom) * l.size() + Math.max(0, l.indexOf(s))) * GAP;
    }

    public int[] zone(Vec3 h) {
        for (int s = 0; s < SeotdaTable.SEATS; s++) {
            int[] b = buttons(s);
            int k = SeotdaTable.buttonAt(s, b.length, h.x, h.y, h.z);
            if (k >= 0) return new int[]{BUTTON, s, b[k]};
        }
        if (FarkleTable.onRack(h.x, h.y, h.z)) return new int[]{RACK, 0, 0};
        if (FarkleTable.onSign(h.x, h.y, h.z)) return new int[]{SIGN, 0, 0};
        if (FarkleTable.onSnowman(h.x, h.y, h.z)) return new int[]{SNOWMAN, 0, 0};
        int s = SeotdaTable.seatAt(h.x, h.y, h.z);
        return s >= 0 ? new int[]{SEAT, s, 0} : new int[]{NONE, 0, 0};
    }

    /** 패의 이름 ("구땡", "세륙", "7끗 · 암행어사"). */
    public static Component handName(int a, int b) {
        int[] n = SeotdaRules.name(SeotdaRules.score(a, b));
        int sp = SeotdaRules.special(a, b);
        String id = SeotdaRules.IDS[n[0]];
        Component t = Component.translatable(n[0] == SeotdaRules.TTAENG || n[0] == SeotdaRules.KKEUT ? K + "hand." + id + "." + n[1] : K + "hand." + id);
        return sp == SeotdaRules.PLAIN ? t : Component.translatable(K + "hand.special", t, Component.translatable(K + "hand." + SeotdaRules.SPECIAL[sp]));
    }

    // ------------------------------------------------------------------ 상호작용 (서버)

    @Override
    public void use(ServerPlayer p, ItemStack chip, Vec3 hit) {
        long now = level.getGameTime();
        int[] z = zone(local(hit));
        if (repeated(p, now, z[0] * 100L + z[1])) return;
        switch (z[0]) {
            case BUTTON -> press(p, z[1], z[2], now);
            case RACK -> ChipExchangeMenu.open(p, getBlockPos());
            case SIGN, SNOWMAN -> rules(p, "seotda", 9, SeotdaRules.NEED, SeotdaRules.CAP, SeotdaRules.SNOW_MIN, SeotdaRules.BONUS_38);
            case SEAT -> seatClick(p, z[1], now);
            default -> {
            }
        }
    }

    private static void tell(ServerPlayer p, String key, Object... args) {
        p.sendOverlayMessage(Component.translatable(K + key, args));
    }

    private void seatClick(ServerPlayer p, int s, long now) {
        int at = seatOf(p.getUUID());
        Seat seat = seats[s];
        if (p.isSecondaryUseActive()) {
            if (at != s) return;
            if (inGame() && seat.playing) {
                seat.leaving = !seat.leaving;
                tell(p, seat.leaving ? "leaving" : "staying");
            } else {
                seat.clear();
                checkReady(now, NEXT_TICKS);
            }
            sync();
        } else if (seat.taken()) {
            if (at != s) tell(p, "seat_taken", seat.name);
        } else if (at >= 0) tell(p, "already");
        else {
            seat.clear();
            seat.player = p.getUUID();
            seat.name = p.getGameProfile().name();
            seat.idleSince = now;
            playAt(world(0, 0.9, 0), SoundEvents.WOOL_PLACE, 0.5f, 1.1f);
            checkReady(now, NEXT_TICKS);
            sync();
        }
    }

    private void press(ServerPlayer p, int s, int action, long now) {
        Seat seat = seats[s];
        if (!p.getUUID().equals(seat.player)) {
            tell(p, "seat_taken", seat.name);
            return;
        }
        seat.idleSince = now;
        seat.late = false;
        if (phase == BET) {
            if (s == deciding()) act(s, action, now);
            return;
        }
        if (phase == SHOW || phase == PICK) {
            choose(s, action, now);
            return;
        }
        if (phase != OPEN) return;
        double[] b = SeotdaTable.buttonPos(s, 1, 3);
        playAt(world(b[0], SeotdaTable.TOP + 0.05, b[1]), SoundEvents.UI_BUTTON_CLICK.value(), 0.35f, 1.4f);
        if (action == JOIN) {
            if (!seat.ready && CasinoBank.chipValue(p) < need()) {
                tell(p, "need", CasinoChips.format(need()));
                return;
            }
            seat.ready = !seat.ready;
            checkReady(now, START_TICKS * (count(false) == 1 ? 1 : 2));
        } else {
            int next = Math.max(0, Math.min(SeotdaRules.ANTES.length - 1, anteLevel + (action == PLUS ? 1 : -1)));
            if (next == anteLevel) return;
            anteLevel = next;
            // 판돈을 바꾼 사람은 그대로 참가하고, 다른 사람은 바뀐 판돈으로 다시 참가를 누른다
            for (Seat q : seats) {
                boolean was = q.ready;
                q.ready &= q == seat && CasinoBank.chipValue(p) >= need();
                ServerPlayer o = was && !q.ready ? player(q.player) : null;
                if (o != null) tell(o, "changed", CasinoChips.format(ante()));
            }
            checkReady(now, NEXT_TICKS);
        }
        sync();
    }

    /** 참가하려면 가지고 있어야 하는 칩. */
    public long need() {
        return (long) ante() * SeotdaRules.NEED;
    }

    /** 시작할 시각을 정한다: 모두 참가했으면 wait 틱 뒤, 아직인 사람이 있으면 READY_TICKS 뒤. */
    private void checkReady(long now, int wait) {
        int n = count(false), r = count(true);
        if (phase != OPEN || r == 0) deadline = -1;
        else if (r == n) deadline = now + wait;
        else if (deadline <= now + NEXT_TICKS) deadline = now + READY_TICKS;
    }

    // ------------------------------------------------------------------ 진행

    @Override
    protected void tick(ServerLevel sl, long now) {
        if (old) {
            old = false;
            if (inGame()) {
                refundAll();
                reopen(now);
                return;
            }
        }
        switch (phase) {
            case OPEN -> {
                if (deadline >= 0 && now >= deadline) start(now);
                else if (now % 20 == 0) dropIdle(now);
            }
            case DEAL -> {
                int cards = order().size() * (dealt - dealtFrom);
                if (sounds < cards && now >= dealAt + (long) sounds * GAP) {
                    sounds++;
                    playAt(world(SeotdaTable.DECK_X, SeotdaTable.TOP + 0.1, SeotdaTable.DECK_Z), Casino.CARD_DEAL, 0.7f, 0.9f + sl.getRandom().nextFloat() * 0.2f);
                }
                if (now < phaseEnd) return;
                if (solo ? dealt == SeotdaRules.HAND : dealt < SeotdaRules.HAND) ask(solo ? PICK : SHOW, now);
                else bet(now);
            }
            case BET -> {
                int t = deciding();
                if (t < 0) advance(now);
                else if (now >= turnEnd || now >= turnEnd - TURN_TICKS + 20 && !present(seats[t].player)) {
                    seats[t].late = true;
                    act(t, solo || bets.toCall(t) > 0 ? SeotdaBets.DIE : SeotdaBets.CHECK, now);
                }
            }
            case SHOW, PICK -> {
                int limit = phase == SHOW ? SHOW_TICKS : PICK_TICKS;
                for (int i = 0; i < SeotdaTable.SEATS && (phase == SHOW || phase == PICK); i++) {
                    if (!live(i) || seats[i].chosen) continue;
                    if (now >= phaseEnd || now >= phaseEnd - limit + 20 && !present(seats[i].player)) {
                        seats[i].late = true;
                        choose(i, phase == SHOW ? SHOW_CARD : PICK_PAIR + SeotdaRules.best(seats[i].cards), now);
                    }
                }
            }
            case REVEAL -> {
                if (now >= phaseEnd) finish(now);
            }
            default -> {
                if (now >= phaseEnd) reopen(now);
            }
        }
    }

    /** 앉아만 있는 사람(멀리 갔거나, 나갔거나, 오래 가만히 있는)을 내보낸다. */
    private void dropIdle(long now) {
        boolean changed = false;
        for (int i = 0; i < SeotdaTable.SEATS; i++) {
            Seat s = seats[i];
            if (!s.taken() || present(s.player) && (s.ready || now - s.idleSince < IDLE_TICKS)) continue;
            s.clear();
            changed = true;
        }
        if (!changed) return;
        checkReady(now, NEXT_TICKS);
        sync();
    }

    private void start(long now) {
        deadline = -1;
        startedAt = now;
        long ante = ante(), cap = ante * SeotdaRules.CAP;
        boolean[] in = new boolean[SeotdaTable.SEATS];
        int n = 0;
        for (int i = 0; i < in.length; i++) {
            Seat s = seats[i];
            ServerPlayer p = s.ready && present(s.player) ? player(s.player) : null;
            long has = p == null ? 0 : CasinoBank.chipValue(p);
            boolean ok = has >= need() && CasinoBank.pay(p, ante);
            if (s.ready && !ok) {
                broke(s);
                continue;
            }
            s.reset();
            if (!ok) continue;
            in[i] = s.playing = true;
            cap = Math.min(cap, has);
            n++;
        }
        if (n == 0) {
            sync();
            return;
        }
        solo = n == 1;
        bets.start(in, ante, cap);
        if (!in[first]) for (int k = 1; k <= in.length && !in[first]; k++) first = (first + 1) % in.length;
        seats[SeotdaTable.SNOW].reset();
        deal++;
        rematches = dealt = 0;
        open = gusa = false;
        playAt(world(0, SeotdaTable.TOP + 0.1, 0), Casino.CHIP, 0.8f, 1.0f);
        shuffle();
        give(2, now);
    }

    private void shuffle() {
        deck = SeotdaRules.shuffled(RNG);
        top = 0;
    }

    /** 사람마다 cards 장씩 더 돌린다. */
    private void give(int cards, long now) {
        dealtFrom = dealt;
        dealt += cards;
        dealAt = now + 4;
        List<Integer> l = order();
        for (int k = dealtFrom; k < dealt; k++) for (int s : l) seats[s].cards[k] = deck[top++];
        phase = DEAL;
        sounds = 0;
        phaseEnd = dealAt + (long) l.size() * cards * GAP + FLY + 4;
        sync();
    }

    /** 저마다 고르게 한다: 공개할 한 장(SHOW)이나 쓸 두 장(PICK). 모두 고르거나 시간이 다 되면 넘어간다. */
    private void ask(int what, long now) {
        phase = what;
        phaseEnd = now + (what == SHOW ? SHOW_TICKS : PICK_TICKS);
        for (int i = 0; i < SeotdaTable.SEATS; i++) {
            seats[i].chosen = false;
            seats[i].last = seats[i].last == SeotdaBets.DIE ? seats[i].last : -1;
            ServerPlayer p = live(i) ? player(seats[i].player) : null;
            if (p != null) notify(p, SoundEvents.NOTE_BLOCK_PLING.value(), 0.5f, 1.5f);
        }
        sync();
    }

    private void choose(int s, int action, long now) {
        if (Arrays.stream(buttons(s)).noneMatch(a -> a == action)) return;
        Seat seat = seats[s];
        if (phase == SHOW) seat.shown = action - SHOW_CARD;
        else seat.pick = action - PICK_PAIR;
        seat.chosen = true;
        double[] b = SeotdaTable.bet(s);
        playAt(world(b[0], SeotdaTable.TOP + 0.05, b[1]), Casino.CARD_FLIP, 0.35f, 1.3f);
        for (int i = 0; i < SeotdaTable.SEATS; i++) if (live(i) && !seats[i].chosen) {
            sync();
            return;
        }
        if (phase == PICK) {
            reveal(now);
            return;
        }
        shownAt = now;
        playAt(world(0, SeotdaTable.TOP + 0.1, 0), Casino.CARD_FLIP, 0.8f, 1.0f);
        bet(now);
    }

    private void bet(long now) {
        phase = BET;
        if (solo) bets.turn = first;
        else bets.street(first);
        for (Seat s : seats) s.last = s.last == SeotdaBets.DIE ? s.last : -1;
        turn(now);
        if (deciding() < 0) advance(now);
        else sync();
    }

    private void turn(long now) {
        turnEnd = now + TURN_TICKS;
        ServerPlayer p = deciding() < 0 ? null : player(seats[deciding()].player);
        if (p != null) notify(p, SoundEvents.NOTE_BLOCK_PLING.value(), 0.5f, 1.5f);
    }

    private void act(int s, int action, long now) {
        if (Arrays.stream(buttons(s)).noneMatch(a -> a == action)) return;   // 그 사이에 할 수 없게 된 동작
        Seat seat = seats[s];
        long cost = cost(s, action);
        ServerPlayer p = player(seat.player);
        if (cost > 0 && (p == null || !CasinoBank.pay(p, cost))) {
            if (p != null) p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.zone.cant_afford", CasinoChips.format(cost)));
            return;
        }
        seat.last = action;
        seat.lastCost = cost;
        seat.lastAt = now;
        double[] b = SeotdaTable.bet(s);
        Vec3 at = world(b[0], SeotdaTable.TOP + 0.05, b[1]);
        if (cost > 0) playAt(at, Casino.CHIP, 0.8f, 0.95f + level.getRandom().nextFloat() * 0.15f);
        else playAt(at, action == SeotdaBets.DIE ? Casino.CARD_FLIP : SoundEvents.WOOD_HIT, 0.6f, action == SeotdaBets.DIE ? 0.75f : 1.3f);
        if (solo) {
            if (action == SeotdaBets.CALL) {
                bets.paid[s] += cost;
                bets.street[s] += cost;
                bets.pot += cost;
            } else bets.live[s] = false;
            bets.turn = -1;
            if (action == SeotdaBets.CALL) give(1, now);
            else reveal(now);
            return;
        }
        bets.act(s, action);
        if (action == SeotdaBets.DIE) settle(seat.player, seat.name, bets.paid[s], 0, Component.translatable(K + "result.die"));
        turn(now);
        sync();
    }

    /** 이번 베팅이 끝났다: 한 사람만 남았으면 그 사람이 갖고, 아니면 다음 장이나 두 장 고르기. */
    private void advance(long now) {
        if (bets.alive() < 2) {
            finish(now);
            return;
        }
        for (Seat s : seats) if (s.last != SeotdaBets.DIE) s.last = -1;
        if (dealt < SeotdaRules.HAND) give(1, now);
        else ask(PICK, now);
    }

    private void reveal(long now) {
        phase = REVEAL;
        phaseEnd = now + REVEAL_TICKS;
        Seat snow = seats[SeotdaTable.SNOW];
        if (solo && dealt == SeotdaRules.HAND) snow.pick = SeotdaRules.best(snow.cards);
        open = true;
        resultAt = now;
        playAt(world(0, SeotdaTable.TOP + 0.1, 0), Casino.CARD_FLIP, 0.9f, 0.9f);
        sync();
    }

    private void finish(long now) {
        MinecraftServer server = level.getServer();
        if (solo) {
            finishSolo(now);
            return;
        }
        int[][] h = new int[SeotdaTable.SEATS][];
        for (int i = 0; i < h.length; i++) if (live(i)) h[i] = seats[i].hand();
        List<Integer> w = bets.alive() < 2 ? List.of() : SeotdaRules.winners(h, rematches < REMATCHES);
        if (bets.alive() >= 2 && w.isEmpty()) {
            // 구사: 모인 칩은 그대로 두고 남은 사람끼리 처음부터 다시
            rematches++;
            for (ServerPlayer p : nearby(16)) if (seatOf(p.getUUID()) >= 0) tell(p, "rematch");
            open = false;
            gusa = true;
            dealt = 0;
            for (Seat s : seats) s.fresh();
            Arrays.fill(bets.street, 0);
            shuffle();
            deal++;
            give(2, now);
            return;
        }
        if (w.isEmpty()) for (int i = 0; i < h.length; i++) if (live(i)) w = List.of(i);
        long pot = bets.pot, share = w.isEmpty() ? 0 : pot / w.size(), odd = w.isEmpty() ? 0 : pot - share * w.size();
        for (int i = 0; i < h.length; i++) {
            Seat s = seats[i];
            if (!s.playing) continue;
            s.won = w.contains(i);
            long back = s.won ? share + (i == w.get(0) ? odd : 0) : 0;
            s.net = back - bets.paid[i];
            if (!bets.live[i]) continue;   // 다이한 사람은 그때 이미 정산했다
            Component text = open ? Component.translatable(K + "result", handName(h[i][0], h[i][1])) : Component.translatable(K + "result.alone");
            settle(s.player, s.name, bets.paid[i], back, text);
        }
        if (!w.isEmpty()) {
            first = w.get(0);
            if (open) cheer(h[first], first);
        }
        end(now);
    }

    private void finishSolo(long now) {
        Seat me = seats[first], snow = seats[SeotdaTable.SNOW];
        boolean called = bets.live[first];
        long staked = bets.paid[first], back = called ? SeotdaRules.solo(me.hand(), snow.hand(), bets.ante, true) : 0;
        me.net = back - staked;
        me.won = back > staked;
        snow.won = back < staked;
        settle(me.player, me.name, staked, back, called ? Component.translatable(K + "result.solo", handName(me.hand()[0], me.hand()[1]), handName(snow.hand()[0], snow.hand()[1]))
                : Component.translatable(K + "result.die"));
        if (me.won) cheer(me.hand(), first);
        end(now);
    }

    /** 땡 이상으로 이기면 자리 위에 눈꽃이 튄다. */
    private void cheer(int[] c, int s) {
        int score = SeotdaRules.score(c[0], c[1]);
        if (score < 80 || !(level instanceof ServerLevel sl)) return;
        double[] at = SeotdaTable.bet(s);
        Vec3 v = world(at[0], SeotdaTable.TOP + 0.3, at[1]);
        sl.sendParticles(score >= 99 ? ParticleTypes.TOTEM_OF_UNDYING : ParticleTypes.SNOWFLAKE, v.x, v.y, v.z, score >= 99 ? 50 : 18, 0.25, 0.15, 0.25, score >= 99 ? 0.3 : 0.03);
        playAt(v, Casino.DICE_HOT, 0.8f, score >= 99 ? 1.15f : 1.0f);
    }

    private void end(long now) {
        phase = RESULT;
        resultAt = now;
        phaseEnd = now + RESULT_TICKS;
        sync();
    }

    /** 참가할 칩이 모자라 자리에서 일어난다. */
    private void broke(Seat s) {
        ServerPlayer p = player(s.player);
        if (p != null) tell(p, "broke", CasinoChips.format(need()));
        s.clear();
    }

    /** 다음 판을 연다: 함께한 사람은 일어나기로 했거나 칩이 모자라지 않으면 그대로 참가한다. */
    private void reopen(long now) {
        for (Seat s : seats) {
            boolean played = s.playing, leaving = s.leaving, late = s.late;
            s.reset();
            if (played || s.idleSince >= startedAt) s.idleSince = now;   // 쉬는 사람은 이어서 센다
            if (!s.taken() || !played) continue;
            if (leaving || !present(s.player)) s.clear();
            else if (CasinoBank.chipValue(player(s.player)) < need()) broke(s);
            else if (late) tell(player(s.player), "rest");
            else s.ready = true;
        }
        Arrays.fill(bets.paid, 0);
        Arrays.fill(bets.street, 0);
        Arrays.fill(bets.live, false);
        bets.pot = 0;
        phase = OPEN;
        solo = open = gusa = false;
        dealt = dealtFrom = 0;
        checkReady(now, NEXT_TICKS);
        sync();
    }

    // ------------------------------------------------------------------ 칩 돌려주기

    /** 이번 판에 냈고 아직 정산되지 않은 칩 (다이한 사람은 그때 정산했다). */
    private long staked(int i) {
        return phase == OPEN || phase == RESULT || !seats[i].playing ? 0 : solo || bets.live[i] ? bets.paid[i] : 0;
    }

    @Override
    public long chipsOf(UUID id) {
        int s = seatOf(id);
        return s < 0 ? 0 : staked(s);
    }

    @Override
    public void refundAll() {
        if (!(level instanceof ServerLevel sl)) return;
        // 다이한 사람이 두고 간 칩은 남은 사람들이 나눈다
        long left = solo ? 0 : bets.pot;
        int n = 0;
        for (int i = 0; i < SeotdaTable.SEATS; i++) if (staked(i) > 0) {
            left -= staked(i);
            n++;
        }
        for (int i = 0; i < SeotdaTable.SEATS; i++) {
            long v = staked(i);
            if (v <= 0) continue;
            long more = Math.max(0, left) / n;
            left -= more;
            n--;
            CasinoBank.credit(sl.getServer(), seats[i].player, seats[i].name, v + more);
        }
        for (Seat s : seats) s.clear();
        phase = OPEN;
        deadline = -1;
    }

    // ------------------------------------------------------------------ 저장·동기화

    @Override
    public void sync() {
        super.sync();
        if (!inGame()) return;
        for (int i = 0; i < SeotdaTable.SEATS; i++) {
            Seat s = seats[i];
            ServerPlayer p = s.playing ? player(s.player) : null;
            if (p != null && ServerPlayNetworking.canSend(p, SeotdaPackets.HandS2C.ID)) ServerPlayNetworking.send(p, new SeotdaPackets.HandS2C(getBlockPos(), deal, i, SeotdaPackets.HandS2C.pack(s.cards, s.shown, s.pick)));
        }
    }

    /** 펼치지 않은 패와 남은 패의 차례는 보내지 않는다. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        CompoundTag t = super.getUpdateTag(lookup);
        t.remove("deck");
        if (!t.contains("seats")) return t;
        for (var e : t.getListOrEmpty("seats")) {
            if (!(e instanceof CompoundTag c)) continue;
            int i = c.getIntOr("i", 0);
            int[] cards = seats[i].cards.clone();
            Seat s = seats[i];
            boolean snow = i == SeotdaTable.SNOW, laid = open && (snow || live(i) || phase == RESULT && solo), told = phase != SHOW;
            for (int k = 0; k < cards.length; k++) {
                // 공개한 장(눈사람은 첫 장)은 늘 보이고, 펼칠 때는 고른 두 장만 펼친다. 눈사람과 할 때는 남은 한 장도 보여 준다
                boolean up = snow && solo && k == 0 || told && k == s.shown;
                if (laid) up |= solo || s.pick >= 0 && (SeotdaRules.PAIRS[s.pick][0] == k || SeotdaRules.PAIRS[s.pick][1] == k);
                if (!up) cards[k] = SeotdaRules.HIDDEN;
            }
            c.putIntArray("cards", cards);
            if (!told) c.putInt("shown", -1);
            if (!laid) c.putInt("pick", -1);
        }
        return t;
    }

    private static int bits(boolean[] a) {
        int v = 0;
        for (int i = 0; i < a.length; i++) if (a[i]) v |= 1 << i;
        return v;
    }

    @Override
    protected void saveAdditional(ValueOutput o) {
        super.saveAdditional(o);
        o.putInt("rules", SeotdaRules.HAND);
        o.putInt("phase", phase);
        o.putInt("ante", anteLevel);
        o.putInt("flags", (solo ? 1 : 0) | (open ? 2 : 0) | (gusa ? 4 : 0));
        o.putIntArray("count", new int[]{dealt, dealtFrom, rematches, deal, first, top, bets.raises, bets.turn, bits(bets.live), bits(bets.acted)});
        o.putLong("dealAt", dealAt);
        o.putLong("phaseEnd", phaseEnd);
        o.putLong("turnEnd", turnEnd);
        o.putLong("deadline", deadline);
        o.putLong("resultAt", resultAt);
        o.putLong("shownAt", shownAt);
        o.putLong("bAnte", bets.ante);
        o.putLong("bCap", bets.cap);
        o.putLong("bPot", bets.pot);
        o.putIntArray("deck", deck.clone());
        ValueOutput.ValueOutputList list = o.childrenList("seats");
        for (int i = 0; i < seats.length; i++) {
            Seat s = seats[i];
            if (!s.taken() && i != SeotdaTable.SNOW) continue;
            ValueOutput c = list.addChild();
            c.putInt("i", i);
            if (s.player != null) c.store("p", UUIDUtil.CODEC, s.player);
            c.putString("n", s.name);
            c.putInt("f", (s.ready ? 1 : 0) | (s.playing ? 2 : 0) | (s.won ? 4 : 0) | (s.chosen ? 8 : 0) | (s.leaving ? 16 : 0) | (s.late ? 32 : 0));
            c.putIntArray("cards", s.cards.clone());
            c.putInt("shown", s.shown);
            c.putInt("pick", s.pick);
            c.putInt("last", s.last);
            c.putLong("cost", s.lastCost);
            c.putLong("at", s.lastAt);
            c.putLong("net", s.net);
            c.putLong("idle", s.idleSince);
            if (i < SeotdaTable.SEATS) {
                c.putLong("paid", bets.paid[i]);
                c.putLong("street", bets.street[i]);
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        old = in.getIntOr("rules", 2) != SeotdaRules.HAND;
        phase = Math.max(OPEN, Math.min(PICK, in.getIntOr("phase", OPEN)));
        anteLevel = in.getIntOr("ante", 1);
        int f = in.getIntOr("flags", 0);
        solo = (f & 1) != 0;
        open = (f & 2) != 0;
        gusa = (f & 4) != 0;
        int[] c = Arrays.copyOf(in.getIntArray("count").orElse(new int[]{0, 0, 0, 0, 0, 0, 0, -1, 0, 0}), 10);
        dealt = Math.max(0, Math.min(SeotdaRules.HAND, c[0]));
        dealtFrom = Math.max(0, Math.min(SeotdaRules.HAND, c[1]));
        rematches = c[2];
        deal = c[3];
        first = Math.floorMod(c[4], SeotdaTable.SEATS);
        top = Math.floorMod(c[5], SeotdaRules.CARDS + 1);
        bets.raises = c[6];
        bets.turn = Math.max(-1, Math.min(SeotdaTable.SEATS - 1, c[7]));
        for (int i = 0; i < SeotdaTable.SEATS; i++) {
            bets.live[i] = (c[8] >> i & 1) != 0;
            bets.acted[i] = (c[9] >> i & 1) != 0;
            bets.paid[i] = bets.street[i] = 0;
        }
        dealAt = in.getLongOr("dealAt", NEVER);
        phaseEnd = in.getLongOr("phaseEnd", 0);
        turnEnd = in.getLongOr("turnEnd", 0);
        deadline = in.getLongOr("deadline", -1);
        resultAt = in.getLongOr("resultAt", NEVER);
        shownAt = in.getLongOr("shownAt", NEVER);
        bets.ante = in.getLongOr("bAnte", 0);
        bets.cap = in.getLongOr("bCap", 0);
        bets.pot = in.getLongOr("bPot", 0);
        int[] d = in.getIntArray("deck").orElse(new int[0]);
        if (d.length == SeotdaRules.CARDS) deck = d.clone();
        for (Seat s : seats) s.clear();
        for (ValueInput q : in.childrenListOrEmpty("seats")) {
            int i = q.getIntOr("i", -1);
            if (i < 0 || i >= seats.length) continue;
            Seat s = seats[i];
            s.player = q.read("p", UUIDUtil.CODEC).orElse(null);
            s.name = q.getStringOr("n", "");
            int g = q.getIntOr("f", 0);
            s.ready = (g & 1) != 0;
            s.playing = (g & 2) != 0;
            s.won = (g & 4) != 0;
            s.chosen = (g & 8) != 0;
            s.leaving = (g & 16) != 0;
            s.late = (g & 32) != 0;
            s.shown = Math.max(-1, Math.min(1, q.getIntOr("shown", -1)));
            s.pick = Math.max(-1, Math.min(SeotdaRules.PAIRS.length - 1, q.getIntOr("pick", -1)));
            int[] cards = q.getIntArray("cards").orElse(new int[0]);
            for (int k = 0; k < SeotdaRules.HAND && k < cards.length; k++) s.cards[k] = Math.max(SeotdaRules.HIDDEN, Math.min(SeotdaRules.CARDS - 1, cards[k]));
            s.last = q.getIntOr("last", -1);
            s.lastCost = q.getLongOr("cost", 0);
            s.lastAt = q.getLongOr("at", NEVER);
            s.net = q.getLongOr("net", 0);
            s.idleSince = q.getLongOr("idle", 0);
            if (i < SeotdaTable.SEATS) {
                bets.paid[i] = q.getLongOr("paid", 0);
                bets.street[i] = q.getLongOr("street", 0);
            }
        }
    }
}
