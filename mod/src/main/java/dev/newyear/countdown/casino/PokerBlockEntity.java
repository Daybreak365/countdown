package dev.newyear.countdown.casino;

import dev.newyear.countdown.casino.PokerRules.Betting;
import dev.newyear.countdown.casino.PokerRules.Pot;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * 포커 한 판의 진행 (서버 권위). 한 테이블에서 두 가지를 한다:
 *
 * 텍사스 홀덤 (둘 이상) — 자리에 앉을 때 바이인한 칩(스택)으로 친구끼리 겨룬다. 둘 이상 앉으면 START_TICKS 뒤에(모두 "딜" 을 누르면 바로)
 * 섞기(SHUFFLE) → 블라인드 → 딜(DEALING, 작은 블라인드부터 한 장씩 두 바퀴) → 베팅(BETTING) ↔ 공용 카드(STREET: 플랍 셋·턴·리버, 카드마다 한 장 버림)
 * → 쇼다운 또는 모두 폴드 → 결과(RESULT: 팟·사이드 팟 정산, 수수료) → 다음 판은 NEXT_TICKS 뒤 (버튼이 한 칸 돈다).
 * 베팅은 PokerRules.Betting (노리밋). 차례에 TURN 안에 안 고르면 체크(못 하면 폴드), 접속이 끊기면 차례에 체크·폴드, 일어나면 바로 폴드.
 * 모두 올인이면 남은 패를 모두 공개하고 공용 카드를 천천히 깐다.
 *
 * 카지노 홀덤 (혼자) — 혼자 앉아 있으면 "딜러와 한 판" 을 눌러 앤티를 고르고 바로 시작한다. 두 장씩 받고 플랍 셋을 본 뒤(C_DECIDE)
 * 폴드하거나 앤티 두 배로 콜. 콜하면 턴·리버를 깔고(C_RUNOUT) 딜러가 카드를 뒤집어 PokerRules 배당표대로 정산한다.
 * 같이 하고 싶으면 그냥 앉아서 기다리면 되고, 누가 앉으면 다음 판은 홀덤이다.
 *
 * 칩: 앉을 때 금액 창(AskS2C)으로 바이인해 가방의 칩이 테이블 스택이 된다. 판 밖에서는 내 자리를 눌러 칩을 더 올리고, 웅크리고 누르면 일어나 스택을 돌려받는다.
 * 접속이 끊긴 사람의 스택은 판이 끝나면 다음 접속 때 받도록 맡겨 둔다(CasinoBank). 테이블이 사라지면 스택과 이번 판에 낸 칩을 모두 돌려준다.
 * 개인 카드는 블록 엔티티 동기화에서 엎은 카드로 보내고, 주인에게만 HoleS2C 로 따로 보낸다. 덱 순서는 보내지 않는다.
 */
public class PokerBlockEntity extends BlockEntity implements ChipHolder {
    public static final int OPEN = 0, SHUFFLE = 1, DEALING = 2, BETTING = 3, STREET = 4, RESULT = 5, C_DECIDE = 6, C_RUNOUT = 7;
    public static final int HOLDEM = 0, CASINO = 1;
    public static final int START_TICKS = 300, NEXT_TICKS = 100, READY_TICKS = 12, SHUFFLE_TICKS = 30, DEAL_GAP = 5, FLY = 6,
            STREET_GAP = 18, BOARD_GAP = 7, RUNOUT_GAP = 30, REVEAL_GAP = 18, RESULT_TICKS = 150, CLEAR_TICKS = 14, COLLECT_TICKS = 10;
    /** 버튼(동작). */
    public static final int FOLD = 0, CHECK = 1, CALL = 2, BET = 3, RAISE = 4, ALLIN = 5, DEAL = 6, SOLO = 7, C_FOLD = 8, C_CALL = 9;
    public static final String[] ACTION_IDS = {"fold", "check", "call", "bet", "raise", "allin", "deal", "solo", "c_fold", "c_call"};
    /** 자리 위에 뜨는 마지막 동작 (ACTION 번호 또는 블라인드). */
    public static final int LAST_SB = 20, LAST_BB = 21;
    /** 금액 창 종류. */
    public static final int ASK_BUYIN = 0, ASK_TOPUP = 1, ASK_RAISE = 2, ASK_ANTE = 3;
    public static final int HIDDEN = PokerRules.HIDDEN;
    private static final int[] NONE = new int[0];
    private static final SecureRandom RNG = new SecureRandom();
    private static final ThreadLocal<Boolean> PUBLIC = ThreadLocal.withInitial(() -> false);

    public static final class Seat {
        public UUID player;
        public String name = "";
        /** 테이블에 둔 칩 (판 도중에는 베팅하고 남은 칩). */
        public long stack;
        public final int[] hole = {HIDDEN, HIDDEN};
        public final long[] holeT = {0, 0};
        public int holeN;
        /** 이번 판에 카드를 받았는지, 패를 공개했는지, 판이 끝나면 일어날지. */
        public boolean inHand, shown, leaving;
        public int last = -1;
        public long lastAmt, lastAt;
        /** 결과: 받은 칩 (-1 = 아직), 족보 점수. */
        public long won = -1;
        public int score = -1;
        /** 카지노 홀덤: 앤티, 콜 (0 = 안 함), 지난번 앤티. */
        public long ante, call, lastAnte;
        /** 이번 판에 낸 칩 전부 (기록용). */
        public long wagered;
        /** 마지막으로 칩이 올라온 시각 (바이인 연출). */
        public long chipsAt;

        public boolean taken() {
            return player != null;
        }

        void clearHand() {
            hole[0] = hole[1] = HIDDEN;
            holeT[0] = holeT[1] = 0;
            holeN = 0;
            inHand = shown = false;
            last = -1;
            lastAmt = 0;
            won = -1;
            score = -1;
            ante = call = 0;
            wagered = 0;
        }

        void clear() {
            clearHand();
            player = null;
            name = "";
            stack = 0;
            leaving = false;
            lastAnte = 0;
        }

        public List<Integer> holeList() {
            List<Integer> l = new ArrayList<>(2);
            for (int k = 0; k < holeN; k++) l.add(hole[k]);
            return l;
        }
    }

    public final Seat[] seats = new Seat[PokerTable.SEATS];
    /** 텍사스 홀덤 판의 베팅 상태 (판 밖·카지노 홀덤에서는 null). */
    public Betting bet;
    public final List<Integer> board = new ArrayList<>();
    public final List<Long> boardT = new ArrayList<>();
    /** 카지노 홀덤 딜러 카드 (공개 전에는 클라이언트에 HIDDEN 으로 간다). */
    public final List<Integer> dealer = new ArrayList<>();
    public final List<Long> dealerT = new ArrayList<>();
    public boolean dealerShown;
    public long revealAt = Long.MIN_VALUE / 4;
    public int phase = OPEN, mode = HOLDEM;
    /** 열림: 홀덤을 자동으로 시작할 시각 (-1 = 아직 둘이 안 됨). */
    public long deadline = -1;
    public long phaseEnd, nextAt, turnEnd;
    public int button = -1;
    /** 판 번호 (개인 카드 패킷이 이번 판 것인지 가린다). */
    public int handNo;
    /** 딜 순서: 자리 번호, -1 = 딜러, -2 = 공용 카드. */
    public final List<Integer> dealOrder = new ArrayList<>();
    public int dealStep;
    public int boardTarget;
    private int burnAt = -1;
    public final Set<UUID> ready = new HashSet<>();
    /** 베팅을 팟으로 모은 시각과 그때 모은 자리별 베팅 (연출), 정산·섞기 시각. */
    public long collectAt = Long.MIN_VALUE / 4, settledAt = Long.MIN_VALUE / 4, shuffleAt = Long.MIN_VALUE / 4;
    public final long[] lastBets = new long[PokerTable.SEATS];
    private List<Integer> deck = new ArrayList<>();
    public int discards;
    public int casinoSeat = -1;
    public boolean casinoFolded;
    /** 이번 판 수수료 (안내). */
    public long rakeTaken;
    public PokerRules.Config config = PokerRules.Config.defaults();
    public PokerRules.Config pending;

    public PokerBlockEntity(BlockPos pos, BlockState state) {
        super(Casino.POKER_BE, pos, state);
        for (int i = 0; i < seats.length; i++) seats[i] = new Seat();
    }

    public Direction facing() {
        BlockState s = getBlockState();
        return s.hasProperty(PokerBlock.FACING) ? s.getValue(PokerBlock.FACING) : Direction.NORTH;
    }

    public Vec3 local(Vec3 world) {
        double[] l = RouletteLayout.toLocal(worldPosition, facing(), world);
        return new Vec3(l[0], l[1], l[2]);
    }

    public Vec3 world(double x, double y, double z) {
        return RouletteLayout.toWorld(worldPosition, facing(), x, y, z);
    }

    // ------------------------------------------------------------------ 상태 읽기 (서버·클라이언트 공용)

    public int seatedCount() {
        int n = 0;
        for (Seat s : seats) if (s.taken()) n++;
        return n;
    }

    public int seatOf(UUID id) {
        for (int i = 0; i < seats.length; i++) if (id != null && id.equals(seats[i].player)) return i;
        return -1;
    }

    /** 지금 결정할 자리 (없으면 -1). */
    public int activeSeat() {
        if (phase == BETTING && bet != null) return bet.toAct;
        if (phase == C_DECIDE) return casinoSeat;
        return -1;
    }

    public boolean inHand() {
        return phase != OPEN;
    }

    /** 가운데 팟 (앞 줄까지 모인 칩). */
    public long pot() {
        if (bet != null) return bet.collected();
        return 0;
    }

    /** 이번 줄에 자리 s 가 낸 칩 (테이블 위 베팅 칩). */
    public long betOf(int s) {
        return bet != null && phase != RESULT ? bet.bet[s] : 0;
    }

    /** 자리 s 앞 펠트에 지금 떠 있는 버튼들 (서버의 누름 판정과 클라이언트 그림이 같은 목록을 쓴다). */
    public int[] buttons(int s) {
        Seat seat = seats[s];
        if (!seat.taken()) return NONE;
        switch (phase) {
            case OPEN -> {
                int n = seatedCount();
                if (n >= 2) return new int[]{DEAL};
                if (n == 1 && config.casino()) return new int[]{SOLO};
                return NONE;
            }
            case BETTING -> {
                if (bet == null || bet.toAct != s) return NONE;
                int[] out = new int[4];
                int k = 0;
                long call = bet.toCall(s);
                if (call > 0) out[k++] = FOLD;
                out[k++] = bet.canCheck(s) ? CHECK : CALL;
                if (bet.mayRaise(s)) {
                    if (bet.minRaiseTo(s) < bet.maxRaiseTo(s)) out[k++] = bet.current == 0 ? BET : RAISE;
                    out[k++] = ALLIN;
                }
                return Arrays.copyOf(out, k);
            }
            case C_DECIDE -> {
                return s == casinoSeat ? new int[]{C_FOLD, C_CALL} : NONE;
            }
            default -> {
                return NONE;
            }
        }
    }

    /** 버튼이 드는 칩 (콜·올인·카지노 콜). */
    public long cost(int s, int action) {
        Seat seat = seats[s];
        return switch (action) {
            case CALL -> bet == null ? 0 : Math.min(bet.toCall(s), seat.stack);
            case ALLIN -> seat.stack;
            case C_CALL -> seat.ante * 2;
            default -> 0;
        };
    }

    /** 로컬 점 아래의 버튼 {자리, 동작} (없으면 null). */
    public int[] buttonAt(Vec3 l) {
        for (int s = 0; s < seats.length; s++) {
            int[] b = buttons(s);
            int k = PokerTable.buttonAt(s, b.length, l.x, l.y, l.z);
            if (k >= 0) return new int[]{s, b[k]};
        }
        return null;
    }

    public static boolean isAdmin(ServerPlayer p) {
        return BlackjackBlockEntity.isAdmin(p);
    }

    // ------------------------------------------------------------------ 상호작용 (서버)

    /** 우클릭: 버튼, 칩 받침(칩 교환소), 규칙판, 눈사람, 자리(앉기·칩 더 올리기·웅크리면 일어나기). */
    public void use(ServerPlayer p, Vec3 hit) {
        Vec3 l = local(hit);
        int[] b = buttonAt(l);
        if (b != null) {
            act(p, b[0], b[1]);
            return;
        }
        if (PokerTable.onRack(l.x, l.y, l.z)) {
            ChipExchangeMenu.open(p, getBlockPos());
            return;
        }
        if (PokerTable.onSign(l.x, l.y, l.z)) {
            if (isAdmin(p)) PokerRulesMenu.open(p, this);
            else sendRules(p);
            return;
        }
        if (PokerTable.onSnowman(l.x, l.y, l.z)) {
            sendRules(p);
            playAt(world(PokerTable.SNOW_X, PokerTable.HEAD_Y, PokerTable.SNOW_Z), SoundEvents.SNOW_STEP, 0.7f, 1.4f);
            return;
        }
        int s = PokerTable.seatAt(l.x, l.y, l.z);
        if (s >= 0) {
            seatClick(p, s);
            return;
        }
        if (PokerTable.onFelt(l.x, l.z)) p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.hint.seat"));
    }

    private void seatClick(ServerPlayer p, int s) {
        Seat seat = seats[s];
        int mine = seatOf(p.getUUID());
        boolean shift = p.isSecondaryUseActive();
        if (!seat.taken()) {
            if (mine >= 0) p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.already", mine + 1));
            else if (!shift) askBuyIn(p, s);
            return;
        }
        if (!seat.player.equals(p.getUUID())) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.seat_taken", seat.name));
            return;
        }
        if (shift) standUp(p, s);
        else if (seat.inHand && inHand()) p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.in_hand"));
        else askTopUp(p, s);
    }

    private void ask(ServerPlayer p, int mode, int s, long... values) {
        ServerPlayNetworking.send(p, new PokerPackets.AskS2C(getBlockPos(), mode, s, values));
    }

    private void askBuyIn(ServerPlayer p, int s) {
        long have = CasinoBank.chipValue(p), min = config.minBuyIn();
        if (have < min) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.need_buyin", CasinoChips.format(min), CasinoChips.format(have)));
            return;
        }
        long max = Math.min(config.maxBuyIn(), have);
        long start = Math.max(min, Math.min(max, config.bb() * 50));
        ask(p, ASK_BUYIN, s, min, max, start, have);
    }

    private void askTopUp(ServerPlayer p, int s) {
        Seat seat = seats[s];
        long room = config.maxBuyIn() - seat.stack, have = CasinoBank.chipValue(p);
        if (room <= 0) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.max_stack", CasinoChips.format(config.maxBuyIn())));
            return;
        }
        if (have <= 0) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.no_chips"));
            return;
        }
        long max = Math.min(room, have);
        ask(p, ASK_TOPUP, s, 1, max, max, have);
    }

    private void askRaise(ServerPlayer p, int s) {
        if (phase != BETTING || bet == null || bet.toAct != s || !bet.mayRaise(s)) return;
        long min = bet.minRaiseTo(s), max = bet.maxRaiseTo(s);
        long onTable = 0;
        for (long b : bet.bet) onTable += b;
        long after = bet.collected() + onTable + (bet.current - bet.bet[s]);
        long half = Math.max(min, Math.min(max, bet.current + after / 2));
        long full = bet.potRaiseTo(s, bet.collected());
        ask(p, ASK_RAISE, s, min, max, min, half, full, bet.current, bet.bet[s], bet.collected() + onTable, config.bb());
    }

    private void askAnte(ServerPlayer p, int s) {
        Seat seat = seats[s];
        long min = config.anteMin(), max = Math.min(config.anteMax(), seat.stack / 3);
        if (max < min) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.ante_short", CasinoChips.format(min * 3)));
            return;
        }
        long start = seat.lastAnte > 0 ? Math.max(min, Math.min(max, seat.lastAnte)) : min;
        ask(p, ASK_ANTE, s, min, max, start, seat.stack);
    }

    /** 금액 창에서 고른 금액 (AmountC2S). */
    public void amount(ServerPlayer p, int mode, int s, long amount) {
        if (s < 0 || s >= seats.length || isRemoved()) return;
        Seat seat = seats[s];
        long now = level.getGameTime();
        switch (mode) {
            case ASK_BUYIN -> {
                if (seat.taken()) {
                    p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.seat_taken", seat.name));
                    return;
                }
                if (seatOf(p.getUUID()) >= 0 || amount < config.minBuyIn() || amount > config.maxBuyIn()) return;
                if (!CasinoBank.pay(p, amount)) {
                    p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.cant_afford", CasinoChips.format(amount)));
                    return;
                }
                seat.clear();
                seat.player = p.getUUID();
                seat.name = p.getGameProfile().name();
                seat.stack = amount;
                seat.chipsAt = now;
                playAt(world(PokerTable.stackPos(s)[0], PokerTable.TOP + 0.05, PokerTable.stackPos(s)[1]), Casino.CHIP, 0.8f, 1.0f);
                int n = seatedCount();
                Component msg;
                if (inHand()) msg = Component.translatable("casino.newyearcountdown.poker.sat_wait", s + 1, CasinoChips.format(amount));
                else if (n >= 2) {
                    msg = Component.translatable("casino.newyearcountdown.poker.sat_holdem", s + 1, CasinoChips.format(amount));
                    if (deadline < 0) deadline = now + START_TICKS;
                } else msg = Component.translatable(config.casino() ? "casino.newyearcountdown.poker.sat_alone" : "casino.newyearcountdown.poker.sat_alone_wait",
                        s + 1, CasinoChips.format(amount));
                p.sendOverlayMessage(msg);
                if (n >= 2 && !inHand()) for (ServerPlayer q : nearby(12)) if (q != p) q.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.joined", seat.name));
                sync();
            }
            case ASK_TOPUP -> {
                if (!p.getUUID().equals(seat.player) || seat.inHand && inHand()) return;
                if (amount < 1 || amount > config.maxBuyIn() - seat.stack) return;
                if (!CasinoBank.pay(p, amount)) {
                    p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.cant_afford", CasinoChips.format(amount)));
                    return;
                }
                seat.stack += amount;
                seat.chipsAt = now;
                p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.topped", CasinoChips.format(amount), CasinoChips.format(seat.stack)));
                playAt(world(PokerTable.stackPos(s)[0], PokerTable.TOP + 0.05, PokerTable.stackPos(s)[1]), Casino.CHIP, 0.8f, 1.1f);
                sync();
            }
            case ASK_RAISE -> {
                if (!p.getUUID().equals(seat.player) || bet == null) return;
                holdemAction(p, s, amount >= bet.maxRaiseTo(s) ? ALLIN : bet.current == 0 ? BET : RAISE, amount);
            }
            case ASK_ANTE -> {
                if (p.getUUID().equals(seat.player)) startCasino(p, s, amount);
            }
            default -> {
            }
        }
    }

    /** 펠트 버튼을 누른다 (그 자리 주인만). */
    private void act(ServerPlayer p, int s, int action) {
        Seat seat = seats[s];
        if (!seat.taken()) return;
        if (!seat.player.equals(p.getUUID())) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.not_yours", seat.name));
            return;
        }
        long now = level.getGameTime();
        switch (action) {
            case DEAL -> {
                if (phase != OPEN || seatedCount() < 2) return;
                ready.add(p.getUUID());
                int n = 0, all = 0;
                for (Seat t : seats) {
                    if (!t.taken()) continue;
                    all++;
                    if (ready.contains(t.player)) n++;
                }
                if (n >= all) {
                    deadline = Math.min(deadline < 0 ? Long.MAX_VALUE : deadline, now + READY_TICKS);
                    for (ServerPlayer q : nearby(16)) q.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.starting"));
                } else p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.ready", n, all));
                playAt(buttonWorld(s), SoundEvents.UI_BUTTON_CLICK.value(), 0.35f, 1.4f);
                sync();
            }
            case SOLO -> {
                if (phase == OPEN && seatedCount() == 1 && config.casino()) askAnte(p, s);
            }
            case BET, RAISE -> askRaise(p, s);
            case FOLD, CHECK, CALL, ALLIN -> holdemAction(p, s, action, 0);
            case C_FOLD, C_CALL -> casinoAction(p, s, action);
            default -> {
            }
        }
    }

    private Vec3 buttonWorld(int s) {
        double[] c = PokerTable.buttonPos(s, 0, 1);
        return world(c[0], PokerTable.TOP + 0.05, c[1]);
    }

    /** 일어나기: 판 밖이면 바로 스택을 돌려받고, 판 도중이면 (홀덤은 바로 폴드하고) 판이 끝날 때. */
    private void standUp(ServerPlayer p, int s) {
        Seat seat = seats[s];
        long now = level.getGameTime();
        if (!seat.inHand || !inHand()) {
            cashOut(s, true);
            if (seatedCount() < 2) deadline = -1;
            sync();
            return;
        }
        seat.leaving = true;
        p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.leaving"));
        if (mode == HOLDEM && bet != null && bet.live[s] && phase != RESULT) {
            bet.forceFold(s);
            seat.last = FOLD;
            seat.lastAt = now;
            playAt(world(PokerTable.seat(s)[0], PokerTable.TOP + 0.05, PokerTable.seat(s)[1]), Casino.CARD_DEAL, 0.6f, 0.8f);
            if (phase == BETTING) afterAction(now);
        } else if (mode == CASINO && phase == C_DECIDE && s == casinoSeat) {
            casinoAction(p, s, C_FOLD);
            return;
        }
        sync();
    }

    /** 스택을 주인에게 돌려주고 자리를 비운다 (접속하지 않았으면 다음 접속 때). */
    private void cashOut(int s, boolean tell) {
        Seat seat = seats[s];
        if (!seat.taken()) return;
        MinecraftServer server = level == null ? null : level.getServer();
        long back = seat.stack;
        if (server != null) CasinoBank.credit(server, seat.player, seat.name, back);
        ServerPlayer p = player(seat.player);
        if (tell && p != null) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.stood", CasinoChips.format(back)));
            playAt(world(PokerTable.stackPos(s)[0], PokerTable.TOP + 0.05, PokerTable.stackPos(s)[1]), Casino.CHIP, 0.7f, 0.8f);
        }
        ready.remove(seat.player);
        seat.clear();
    }

    /** 채팅으로 이 테이블의 규칙 요약 (블라인드·바이인·차례 시간·수수료, 카지노 홀덤 배당표). */
    public void sendRules(ServerPlayer p) {
        PokerRules.Config c = config;
        p.sendSystemMessage(Component.translatable("casino.newyearcountdown.poker.rules.title").withStyle(ChatFormatting.GOLD));
        for (int o = 0; o < PokerRules.OPTIONS; o++) {
            if (!c.casino() && (o == PokerRules.OPT_ANTE_MIN || o == PokerRules.OPT_ANTE_MAX)) continue;
            p.sendSystemMessage(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.translatable("casino.newyearcountdown.poker.opt." + PokerRules.OPT_IDS[o]).withStyle(ChatFormatting.GRAY))
                    .append(Component.literal(": ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(optionValue(o, c.get(o)).copy().withStyle(ChatFormatting.WHITE)));
        }
        if (c.casino()) {
            p.sendSystemMessage(Component.translatable("casino.newyearcountdown.poker.rules.casino").withStyle(ChatFormatting.AQUA));
            MutableComponent pays = Component.empty();
            for (int i = 0; i < PokerRules.PAYTABLE.length; i++) {
                if (i > 0) pays.append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY));
                int[] row = PokerRules.PAYTABLE[i];
                pays.append(Component.translatable("casino.newyearcountdown.poker.pay." + row[0]).withStyle(ChatFormatting.GRAY))
                        .append(Component.literal(" " + row[1] + ":1").withStyle(ChatFormatting.WHITE));
            }
            p.sendSystemMessage(pays);
        }
        if (pending != null) p.sendSystemMessage(Component.translatable("casino.newyearcountdown.poker.rules.pending").withStyle(ChatFormatting.YELLOW));
    }

    public static Component optionValue(int opt, int v) {
        return switch (opt) {
            case PokerRules.OPT_BLINDS -> Component.literal(CasinoChips.format(PokerRules.SMALL[v]) + " / " + CasinoChips.format(PokerRules.BIG[v]));
            case PokerRules.OPT_BUYIN_MIN -> Component.translatable("casino.newyearcountdown.poker.opt.bb", PokerRules.BUYIN_MIN_BB[v]);
            case PokerRules.OPT_BUYIN_MAX -> Component.translatable("casino.newyearcountdown.poker.opt.bb", PokerRules.BUYIN_MAX_BB[v]);
            case PokerRules.OPT_TURN -> Component.translatable("casino.newyearcountdown.poker.opt.secs", PokerRules.TURN_SECS[v]);
            case PokerRules.OPT_RAKE -> PokerRules.RAKE_PCT[v] == 0 ? Component.translatable("casino.newyearcountdown.poker.opt.rake.none")
                    : Component.translatable("casino.newyearcountdown.poker.opt.rake.pct", PokerRules.RAKE_PCT[v], PokerRules.RAKE_CAP_BB);
            case PokerRules.OPT_CASINO -> Component.translatable("casino.newyearcountdown.poker.opt.casino." + v);
            case PokerRules.OPT_ANTE_MIN -> Component.literal(CasinoChips.format(PokerRules.ANTE_MIN[v]));
            case PokerRules.OPT_ANTE_MAX -> Component.literal(CasinoChips.format(PokerRules.ANTE_MAX[v]));
            default -> Component.literal(String.valueOf(v));
        };
    }

    /** 관리자가 바꾼 규칙: 판 밖이면 바로, 판 도중이면 다음 판부터. */
    public void setConfig(PokerRules.Config next) {
        if (!inHand()) {
            config = next;
            pending = null;
        } else pending = next.equals(config) ? null : next;
        sync();
    }

    private void applyPending() {
        if (pending == null) return;
        config = pending;
        pending = null;
    }

    // ------------------------------------------------------------------ 텍사스 홀덤

    private boolean eligible(Seat s) {
        return s.taken() && s.stack > 0 && !s.leaving && player(s.player) != null;
    }

    private void startHoldem(long now) {
        applyPending();
        boolean[] dealt = new boolean[seats.length];
        int n = 0;
        for (int i = 0; i < seats.length; i++) if (dealt[i] = eligible(seats[i])) n++;
        deadline = -1;
        ready.clear();
        if (n < 2) {
            sync();
            return;
        }
        mode = HOLDEM;
        handNo++;
        deck = PokerRules.shuffled(RNG);
        burnAt = -1;
        board.clear();
        boardT.clear();
        dealer.clear();
        dealerT.clear();
        dealerShown = false;
        rakeTaken = 0;
        Arrays.fill(lastBets, 0);
        long[] stacks = new long[seats.length];
        for (int i = 0; i < seats.length; i++) {
            seats[i].clearHand();
            seats[i].inHand = dealt[i];
            stacks[i] = seats[i].stack;
        }
        // 버튼: 지난 버튼 다음 자리 (처음이면 아무나)
        int from = button < 0 ? RNG.nextInt(seats.length) : button;
        for (int k = 1; k <= seats.length; k++) {
            int s = Math.floorMod(from + k, seats.length);
            if (dealt[s]) {
                button = s;
                break;
            }
        }
        bet = new Betting(seats.length);
        bet.start(button, config.sb(), config.bb(), dealt, stacks);
        for (int i = 0; i < seats.length; i++) if (dealt[i]) seats[i].wagered = 0;
        markBlind(bet.sbSeat, LAST_SB, now);
        markBlind(bet.bbSeat, LAST_BB, now);
        syncStacks();
        dealOrder.clear();
        int first = bet.nextLive(button);
        for (int round = 0; round < 2; round++)
            for (int k = 0; k < seats.length; k++) {
                int s = Math.floorMod(first + k, seats.length);
                if (dealt[s]) dealOrder.add(s);
            }
        dealStep = 0;
        phase = SHUFFLE;
        shuffleAt = now;
        phaseEnd = now + SHUFFLE_TICKS;
        playAt(world(0, PokerTable.TOP + 0.1, PokerTable.DECK_Z), Casino.CARD_SHUFFLE, 0.9f, 1.0f);
        Component title = Component.translatable("casino.newyearcountdown.poker.new_hand", seats[button].name,
                CasinoChips.format(config.sb()), CasinoChips.format(config.bb()));
        for (ServerPlayer p : nearby(16)) p.sendOverlayMessage(title);
        sync();
    }

    private void markBlind(int s, int code, long now) {
        if (s < 0) return;
        seats[s].last = code;
        seats[s].lastAmt = bet.bet[s];
        seats[s].lastAt = now;
    }

    private void syncStacks() {
        if (bet == null) return;
        for (int i = 0; i < seats.length; i++) if (seats[i].inHand) {
            seats[i].stack = bet.stack[i];
            seats[i].wagered = bet.total[i];
        }
    }

    private void holdemAction(ServerPlayer p, int s, int action, long amount) {
        if (phase != BETTING || bet == null || bet.toAct != s) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.not_turn"));
            return;
        }
        long now = level.getGameTime();
        int kind = switch (action) {
            case FOLD -> PokerRules.FOLD;
            case CHECK -> PokerRules.CHECK;
            case CALL -> PokerRules.CALL;
            case BET, RAISE -> PokerRules.RAISE;
            case ALLIN -> PokerRules.ALL_IN;
            default -> -1;
        };
        if (kind < 0) return;
        long before = bet.current;
        if (!bet.act(s, kind, amount)) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.invalid"));
            return;
        }
        Seat seat = seats[s];
        int shown = action;
        if (kind == PokerRules.RAISE || kind == PokerRules.ALL_IN) shown = bet.current > before ? (before == 0 ? BET : RAISE) : CALL;
        if (bet.allIn[s] && action != FOLD) shown = ALLIN;
        seat.last = shown;
        seat.lastAmt = bet.bet[s];
        seat.lastAt = now;
        Vec3 at = world(PokerTable.betPos(s, 0)[0], PokerTable.TOP + 0.05, PokerTable.betPos(s, 0)[1]);
        switch (shown) {
            case FOLD -> playAt(at, Casino.CARD_DEAL, 0.6f, 0.8f);
            case CHECK -> playAt(at, SoundEvents.WOOD_HIT, 0.5f, 1.4f);
            default -> playAt(at, Casino.CHIP, 0.8f, shown == ALLIN ? 0.8f : 1.0f);
        }
        if (shown == ALLIN) for (ServerPlayer q : nearby(16)) q.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.allin_by", seat.name,
                CasinoChips.format(bet.bet[s])).withStyle(ChatFormatting.GOLD));
        syncStacks();
        afterAction(now);
        sync();
    }

    private void afterAction(long now) {
        if (bet.liveCount() <= 1) settle(now, false);
        else if (bet.streetDone()) streetEnd(now);
        else beginTurn(now);
    }

    private void beginTurn(long now) {
        int s = bet.toAct;
        if (s < 0) return;
        turnEnd = now + config.turnTicks();
        ServerPlayer owner = player(seats[s].player);
        if (owner != null) {
            long call = bet.toCall(s);
            owner.sendOverlayMessage(call > 0
                    ? Component.translatable("casino.newyearcountdown.poker.your_turn_call", CasinoChips.format(call))
                    : Component.translatable("casino.newyearcountdown.poker.your_turn"));
            notify(owner, SoundEvents.NOTE_BLOCK_PLING.value(), 0.5f, 1.5f);
        }
    }

    /** 이번 줄이 끝났다: 베팅을 팟으로 모으고 다음 공용 카드로 (리버였으면 쇼다운). 더 베팅할 수 없으면 패를 모두 공개한다. */
    private void streetEnd(long now) {
        System.arraycopy(bet.bet, 0, lastBets, 0, lastBets.length);
        collectAt = now;
        if (bet.street >= 3) {
            showdown(now);
            return;
        }
        boolean closed = bet.closed();
        if (closed) for (int i = 0; i < seats.length; i++) if (seats[i].inHand && bet.live[i]) seats[i].shown = true;
        bet.nextStreet();
        for (int i = 0; i < seats.length; i++) if (seats[i].inHand && bet.live[i] && seats[i].last != ALLIN) seats[i].last = -1;
        boardTarget = bet.street == 1 ? 3 : bet.street == 2 ? 4 : 5;
        phase = STREET;
        nextAt = now + (closed ? RUNOUT_GAP : STREET_GAP);
    }

    private void dealBoard(long now) {
        if (burnAt != board.size()) {
            burnAt = board.size();
            draw();
            discards++;
        }
        board.add(draw());
        boardT.add(now);
        dealSound();
    }

    private void showdown(long now) {
        for (int i = 0; i < seats.length; i++) {
            Seat s = seats[i];
            if (!s.inHand || !bet.live[i]) continue;
            s.shown = true;
            s.score = PokerRules.score(s.holeList(), board);
        }
        settle(now, true);
    }

    /** 팟을 나눠 준다 (쇼다운 또는 모두 폴드). */
    private void settle(long now, boolean showdown) {
        if (!showdown) {
            System.arraycopy(bet.bet, 0, lastBets, 0, lastBets.length);
            collectAt = now;
        }
        phase = RESULT;
        settledAt = now;
        phaseEnd = now + RESULT_TICKS;
        List<Pot> pots = new ArrayList<>(PokerRules.pots(bet.total, bet.live));
        rakeTaken = board.size() >= 3 ? PokerRules.rake(pots, config.rakePct(), config.bb() * PokerRules.RAKE_CAP_BB) : 0;
        int[] scores = new int[seats.length];
        for (int i = 0; i < seats.length; i++) scores[i] = seats[i].score;
        long[] won = PokerRules.award(pots, scores, Math.floorMod(button + 1, seats.length));
        MinecraftServer server = level.getServer();
        long best = 0;
        for (int i = 0; i < seats.length; i++) {
            Seat s = seats[i];
            if (!s.inHand) continue;
            s.stack += won[i];
            s.won = won[i];
            if (server != null) CasinoBank.record(server, s.player, s.name, bet.total[i], won[i]);
            long net = won[i] - bet.total[i];
            best = Math.max(best, net);
            ServerPlayer p = player(s.player);
            if (p != null && won[i] > 0) notify(p, Casino.WIN, 0.8f, 1.0f);
            if (won[i] > 0 && net > 0) {
                Component msg = showdown && s.score >= 0
                        ? Component.translatable("casino.newyearcountdown.poker.won_with", s.name, handName(s.score), CasinoChips.format(won[i]))
                        : Component.translatable("casino.newyearcountdown.poker.won_fold", s.name, CasinoChips.format(won[i]));
                for (ServerPlayer q : nearby(16)) q.sendSystemMessage(msg.copy().withStyle(ChatFormatting.GOLD));
            }
            if (net >= CasinoBank.BIG_WIN && server != null) {
                Component msg = Component.translatable("casino.newyearcountdown.result.big", s.name,
                        Component.translatable("block.newyearcountdown.poker_table"), CasinoChips.format(net)).withStyle(ChatFormatting.AQUA);
                for (ServerPlayer q : nearby(32)) if (q != p) q.sendSystemMessage(msg);
            }
        }
        if (rakeTaken > 0) for (ServerPlayer q : nearby(16)) q.sendSystemMessage(Component.translatable("casino.newyearcountdown.poker.raked",
                CasinoChips.format(rakeTaken)).withStyle(ChatFormatting.DARK_GRAY));
        celebrate(best >= config.bb() * 20);
        sync();
    }

    /** 족보 이름 (점수). */
    public static Component handName(int score) {
        if (score < 0) return Component.empty();
        int named = PokerRules.named(score);
        return Component.translatable("casino.newyearcountdown.poker.hand." + named,
                PokerRules.rankName(PokerRules.kicker(score, 0)), PokerRules.rankName(PokerRules.kicker(score, 1)));
    }

    // ------------------------------------------------------------------ 카지노 홀덤

    private void startCasino(ServerPlayer p, int s, long ante) {
        Seat seat = seats[s];
        if (phase != OPEN || seatedCount() != 1 || !config.casino() || !p.getUUID().equals(seat.player)) return;
        if (ante < config.anteMin() || ante > config.anteMax()) return;
        if (ante * 3 > seat.stack) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.ante_short", CasinoChips.format(ante * 3)));
            return;
        }
        applyPending();
        long now = level.getGameTime();
        mode = CASINO;
        handNo++;
        deck = PokerRules.shuffled(RNG);
        burnAt = -1;
        board.clear();
        boardT.clear();
        dealer.clear();
        dealerT.clear();
        dealerShown = false;
        casinoSeat = s;
        casinoFolded = false;
        bet = null;
        deadline = -1;
        ready.clear();
        Arrays.fill(lastBets, 0);
        for (Seat t : seats) t.clearHand();
        seat.inHand = true;
        seat.ante = ante;
        seat.lastAnte = ante;
        seat.stack -= ante;
        seat.wagered = ante;
        seat.lastAt = now;
        dealOrder.clear();
        dealOrder.addAll(List.of(s, -1, s, -1, -2, -2, -2));
        dealStep = 0;
        phase = SHUFFLE;
        shuffleAt = now;
        phaseEnd = now + SHUFFLE_TICKS;
        playAt(world(0, PokerTable.TOP + 0.1, PokerTable.DECK_Z), Casino.CARD_SHUFFLE, 0.9f, 1.0f);
        playAt(world(PokerTable.betPos(s, 0)[0], PokerTable.TOP + 0.05, PokerTable.betPos(s, 0)[1]), Casino.CHIP, 0.8f, 1.0f);
        p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.casino_start", CasinoChips.format(ante)));
        sync();
    }

    private void casinoAction(ServerPlayer p, int s, int action) {
        if (phase != C_DECIDE || s != casinoSeat) return;
        Seat seat = seats[s];
        long now = level.getGameTime();
        if (action == C_CALL) {
            long cost = seat.ante * 2;
            if (seat.stack < cost) {
                p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.cant_afford", CasinoChips.format(cost)));
                return;
            }
            seat.stack -= cost;
            seat.call = cost;
            seat.wagered += cost;
            seat.last = C_CALL;
            playAt(world(PokerTable.betPos(s, 1)[0], PokerTable.TOP + 0.05, PokerTable.betPos(s, 1)[1]), Casino.CHIP, 0.8f, 1.05f);
        } else {
            casinoFolded = true;
            seat.last = FOLD;
            playAt(world(PokerTable.seat(s)[0], PokerTable.TOP + 0.05, PokerTable.seat(s)[1]), Casino.CARD_DEAL, 0.6f, 0.8f);
        }
        seat.lastAt = now;
        phase = C_RUNOUT;
        nextAt = now + 10;
        sync();
    }

    private void settleCasino(long now) {
        Seat seat = seats[casinoSeat];
        int ps = PokerRules.score(seat.holeList(), board), ds = PokerRules.score(dealer, board);
        boolean called = !casinoFolded;
        long back = PokerRules.casinoReturn(seat.ante, called, ps, ds);
        int out = PokerRules.casinoOutcome(called, ps, ds);
        seat.stack += back;
        seat.won = back;
        seat.score = ps;
        seat.shown = true;
        phase = RESULT;
        settledAt = now;
        phaseEnd = now + RESULT_TICKS;
        MinecraftServer server = level.getServer();
        if (server != null) CasinoBank.record(server, seat.player, seat.name, seat.wagered, back);
        ServerPlayer p = player(seat.player);
        long net = back - seat.wagered;
        if (p != null) {
            Component line = Component.translatable("casino.newyearcountdown.poker.casino." + out, handName(ps), handName(ds),
                    PokerRules.antePays(ps), CasinoChips.format(Math.abs(net)));
            p.sendSystemMessage(line.copy().withStyle(net > 0 ? ChatFormatting.GOLD : net == 0 ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
            if (net > 0) notify(p, Casino.WIN, 0.8f, 1.0f);
        }
        if (net >= CasinoBank.BIG_WIN && server != null) {
            Component msg = Component.translatable("casino.newyearcountdown.result.big", seat.name,
                    Component.translatable("block.newyearcountdown.poker_table"), CasinoChips.format(net)).withStyle(ChatFormatting.AQUA);
            for (ServerPlayer q : nearby(32)) if (q != p) q.sendSystemMessage(msg);
        }
        celebrate(out == PokerRules.C_WIN || out == PokerRules.C_NO_QUALIFY ? PokerRules.antePays(ps) >= 3 : false);
        sync();
    }

    private void celebrate(boolean big) {
        if (!(level instanceof ServerLevel sl)) return;
        Vec3 c = world(PokerTable.POT_X, PokerTable.TOP + 0.3, PokerTable.POT_Z);
        if (big) {
            sl.playSound(null, c.x, c.y, c.z, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 0.7f, 1.2f);
            sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, c.x, c.y, c.z, 30, 0.8, 0.2, 0.5, 0.25);
        }
        sl.sendParticles(ParticleTypes.SNOWFLAKE, c.x, c.y + 0.4, c.z, 10, 0.8, 0.15, 0.4, 0.01);
    }

    // ------------------------------------------------------------------ 진행

    /** 서버가 다시 켜졌으면 모두 접속이 끊긴 것이다: 돌아올 때까지 이만큼은 자리를 비운 것으로 치지 않는다. */
    private static final int BACK_TICKS = 600;
    private boolean reloaded;
    private long waitUntil = Long.MIN_VALUE;

    /** 접속이 끊긴 사람이라 기다리지 않아도 되는지. */
    private boolean gone(ServerPlayer owner, long now) {
        return owner == null && now >= waitUntil;
    }

    public static void serverTick(Level world, BlockPos pos, BlockState state, PokerBlockEntity be) {
        if (world instanceof ServerLevel sl) be.tick(sl);
    }

    private void tick(ServerLevel sl) {
        long now = sl.getGameTime();
        if (reloaded) {
            reloaded = false;
            waitUntil = now + BACK_TICKS;
            turnEnd = Math.max(turnEnd, waitUntil);
        }
        switch (phase) {
            case OPEN -> {
                if (now % 40 == 0) dropOffline();
                if (seatedCount() >= 2) {
                    if (deadline < 0) {
                        deadline = now + START_TICKS;
                        sync();
                    } else if (now >= deadline) startHoldem(now);
                } else if (deadline >= 0) {
                    deadline = -1;
                    ready.clear();
                    sync();
                }
            }
            case SHUFFLE -> {
                if (now >= phaseEnd) {
                    phase = DEALING;
                    nextAt = now;
                    sync();
                }
            }
            case DEALING -> {
                if (now < nextAt) return;
                if (dealStep < dealOrder.size()) {
                    int t = dealOrder.get(dealStep++);
                    if (t >= 0) {
                        Seat s = seats[t];
                        if (s.holeN < 2) {
                            s.hole[s.holeN] = draw();
                            s.holeT[s.holeN] = now;
                            s.holeN++;
                        }
                    } else if (t == -1) {
                        dealer.add(draw());
                        dealerT.add(now);
                    } else {
                        if (burnAt != board.size()) {
                            burnAt = board.size();
                            draw();
                            discards++;
                        }
                        board.add(draw());
                        boardT.add(now);
                    }
                    dealSound();
                    nextAt = now + (t == -2 ? BOARD_GAP : DEAL_GAP);
                    sync();
                } else afterDeal(now);
            }
            case BETTING -> {
                int s = bet == null ? -1 : bet.toAct;
                if (s < 0) {
                    if (bet != null) {
                        afterAction(now);
                        sync();
                    }
                    return;
                }
                Seat seat = seats[s];
                ServerPlayer owner = player(seat.player);
                if (seat.leaving || gone(owner, now) || now >= turnEnd) {
                    int action = !seat.leaving && bet.canCheck(s) ? CHECK : FOLD;
                    if (owner != null && now >= turnEnd) owner.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.timeout"));
                    bet.act(s, action == CHECK ? PokerRules.CHECK : PokerRules.FOLD, 0);
                    seat.last = action;
                    seat.lastAt = now;
                    syncStacks();
                    afterAction(now);
                    sync();
                }
            }
            case STREET -> {
                if (bet.liveCount() <= 1) {
                    settle(now, false);
                    return;
                }
                if (now < nextAt) return;
                if (board.size() < boardTarget) {
                    dealBoard(now);
                    nextAt = now + BOARD_GAP;
                } else if (bet.toAct >= 0) {
                    phase = BETTING;
                    beginTurn(now);
                } else streetEnd(now);
                sync();
            }
            case C_DECIDE -> {
                Seat seat = seats[casinoSeat];
                ServerPlayer owner = player(seat.player);
                if (seat.leaving || gone(owner, now) || now >= turnEnd) {
                    if (owner != null) owner.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.timeout_fold"));
                    casinoFolded = true;
                    seat.last = FOLD;
                    seat.lastAt = now;
                    phase = C_RUNOUT;
                    nextAt = now + 10;
                    sync();
                }
            }
            case C_RUNOUT -> {
                if (now < nextAt) return;
                if (!casinoFolded && board.size() < 5) {
                    dealBoard(now);
                    nextAt = now + BOARD_GAP * 2;
                } else if (!dealerShown) {
                    dealerShown = true;
                    revealAt = now;
                    playAt(world(0, PokerTable.TOP + 0.1, PokerTable.DEALER_Z), Casino.CARD_FLIP, 0.9f, 1.0f);
                    nextAt = now + REVEAL_GAP;
                } else {
                    settleCasino(now);
                    return;
                }
                sync();
            }
            default -> {
                if (now >= phaseEnd) endHand(now);
            }
        }
    }

    private void afterDeal(long now) {
        if (mode == CASINO) {
            phase = C_DECIDE;
            turnEnd = now + config.turnTicks();
            ServerPlayer p = player(seats[casinoSeat].player);
            if (p != null) {
                p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.poker.casino_decide", CasinoChips.format(seats[casinoSeat].ante * 2)));
                notify(p, SoundEvents.NOTE_BLOCK_PLING.value(), 0.5f, 1.5f);
            }
        } else {
            phase = BETTING;
            // 돌리는 사이에 일어나 혼자 남았으면 바로 정산
            if (bet.toAct < 0 || bet.liveCount() <= 1) afterAction(now);
            else beginTurn(now);
        }
        sync();
    }

    /** 결과 다음: 카드를 걷고, 칩이 떨어진 사람·떠나는 사람·접속이 끊긴 사람은 일어나고, 둘 이상 남으면 다음 판 카운트다운. */
    private void endHand(long now) {
        discards += board.size() + dealer.size();
        for (Seat s : seats) discards += s.holeN;
        board.clear();
        boardT.clear();
        dealer.clear();
        dealerT.clear();
        dealerShown = false;
        dealOrder.clear();
        bet = null;
        casinoSeat = -1;
        casinoFolded = false;
        for (int i = 0; i < seats.length; i++) {
            Seat s = seats[i];
            s.clearHand();
            if (!s.taken()) continue;
            ServerPlayer p = player(s.player);
            if (s.stack <= 0) {
                if (p != null) p.sendSystemMessage(Component.translatable("casino.newyearcountdown.poker.busted").withStyle(ChatFormatting.GRAY));
                ready.remove(s.player);
                s.clear();
            } else if (s.leaving || p == null) cashOut(i, true);
        }
        if (discards > 40) discards = 40;
        mode = HOLDEM;
        phase = OPEN;
        ready.clear();
        deadline = seatedCount() >= 2 ? now + NEXT_TICKS : -1;
        applyPending();
        sync();
    }

    /** 판 밖에서 접속이 끊긴 사람의 자리를 비운다 (스택은 다음 접속 때). */
    private void dropOffline() {
        boolean changed = false;
        for (int i = 0; i < seats.length; i++) {
            Seat s = seats[i];
            if (s.taken() && player(s.player) == null) {
                cashOut(i, false);
                changed = true;
            }
        }
        if (changed) sync();
    }

    private int draw() {
        if (deck.isEmpty()) deck = PokerRules.shuffled(RNG);   // 있을 수 없지만 (한 판에 최대 6 × 2 + 5 + 3 장)
        return deck.remove(deck.size() - 1);
    }

    /** 자리의 칩과 정산 전 이번 판에 낸 칩. */
    private long chipsAt(int i) {
        Seat s = seats[i];
        long v = s.stack;
        if (phase != RESULT && s.inHand) v += mode == CASINO ? s.ante + s.call : bet != null ? bet.total[i] : 0;
        return v;
    }

    @Override
    public long chipsOf(UUID id) {
        long v = 0;
        for (int i = 0; i < seats.length; i++) if (id.equals(seats[i].player)) v += chipsAt(i);
        return v;
    }

    /** 테이블 위 칩(스택 + 정산 전 이번 판에 낸 칩)을 모두 주인에게 돌려준다 (테이블 철거·제거). */
    public void refundAll() {
        if (!(level instanceof ServerLevel sl)) return;
        for (int i = 0; i < seats.length; i++) {
            Seat s = seats[i];
            if (!s.taken()) continue;
            CasinoBank.credit(sl.getServer(), s.player, s.name, chipsAt(i));
            s.clear();
        }
        bet = null;
        phase = OPEN;
        deadline = -1;
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        refundAll();
        super.preRemoveSideEffects(pos, state);
    }

    // ------------------------------------------------------------------ 도우미

    private ServerPlayer player(UUID id) {
        MinecraftServer server = level == null ? null : level.getServer();
        return server == null || id == null ? null : server.getPlayerList().getPlayer(id);
    }

    private List<ServerPlayer> nearby(double r) {
        List<ServerPlayer> out = new ArrayList<>();
        if (!(level instanceof ServerLevel sl)) return out;
        Vec3 c = Vec3.atCenterOf(worldPosition);
        for (ServerPlayer p : sl.players()) if (p.position().distanceToSqr(c) <= r * r) out.add(p);
        return out;
    }

    private void dealSound() {
        Vec3 m = world(PokerTable.MOUTH_X, PokerTable.MOUTH_Y, PokerTable.MOUTH_Z);
        playAt(m, Casino.CARD_DEAL, 0.8f, 0.92f + level.getRandom().nextFloat() * 0.16f);
    }

    private void playAt(Vec3 at, SoundEvent sound, float volume, float pitch) {
        if (level != null) level.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, volume, pitch);
    }

    private static void notify(ServerPlayer p, SoundEvent sound, float volume, float pitch) {
        p.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.MASTER,
                p.getX(), p.getY(), p.getZ(), volume, pitch, p.getRandom().nextLong()));
    }

    /** 상태를 주변에 보내고, 카드를 받은 사람에게는 개인 카드를 따로 보낸다. */
    public void sync() {
        setChanged();
        if (level == null) return;
        level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        if (!(level instanceof ServerLevel)) return;
        for (int i = 0; i < seats.length; i++) {
            Seat s = seats[i];
            if (!s.inHand || s.holeN == 0) continue;
            ServerPlayer p = player(s.player);
            if (p != null) ServerPlayNetworking.send(p, new PokerPackets.HoleS2C(worldPosition, handNo, i, s.hole[0], s.holeN > 1 ? s.hole[1] : HIDDEN));
        }
    }

    // ------------------------------------------------------------------ 저장·동기화

    private static int[] ints(List<Integer> l) {
        return l.stream().mapToInt(Integer::intValue).toArray();
    }

    private static final com.mojang.serialization.Codec<List<Long>> LONGS = com.mojang.serialization.Codec.LONG.listOf();

    private static List<Long> longs(long[] a) {
        List<Long> l = new ArrayList<>(a.length);
        for (long v : a) l.add(v);
        return l;
    }

    private static void fill(long[] dst, List<Long> src) {
        Arrays.fill(dst, 0);
        for (int i = 0; i < dst.length && i < src.size(); i++) dst[i] = src.get(i);
    }

    private static int bits(boolean[] a) {
        int v = 0;
        for (int i = 0; i < a.length; i++) if (a[i]) v |= 1 << i;
        return v;
    }

    private static void unbits(boolean[] a, int v) {
        for (int i = 0; i < a.length; i++) a[i] = (v >> i & 1) != 0;
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        boolean pub = PUBLIC.get();
        out.putInt("phase", phase);
        out.putInt("mode", mode);
        out.putLong("deadline", deadline);
        out.putLong("phaseEnd", phaseEnd);
        out.putLong("nextAt", nextAt);
        out.putLong("turnEnd", turnEnd);
        out.putInt("button", button);
        out.putInt("hand", handNo);
        out.putIntArray("order", ints(dealOrder));
        out.putInt("step", dealStep);
        out.putInt("target", boardTarget);
        out.putInt("burn", burnAt);
        out.putLong("collectAt", collectAt);
        out.putLong("settledAt", settledAt);
        out.putLong("shuffleAt", shuffleAt);
        out.store("lastBets", LONGS, longs(lastBets));
        out.putInt("discards", discards);
        out.putInt("cSeat", casinoSeat);
        out.putBoolean("cFold", casinoFolded);
        out.putLong("rake", rakeTaken);
        out.putIntArray("rules", config.values());
        if (pending != null) out.putIntArray("pending", pending.values());
        if (!pub) out.putIntArray("deck", ints(deck));
        out.putIntArray("board", ints(board));
        out.store("boardT", LONGS, new ArrayList<>(boardT));
        List<Integer> d = new ArrayList<>(dealer);
        if (pub && !dealerShown) for (int k = 0; k < d.size(); k++) d.set(k, HIDDEN);
        out.putIntArray("dealer", ints(d));
        out.store("dealerT", LONGS, new ArrayList<>(dealerT));
        out.putBoolean("dShown", dealerShown);
        out.putLong("revealAt", revealAt);
        ValueOutput.ValueOutputList r = out.childrenList("ready");
        for (UUID id : ready) r.addChild().store("p", UUIDUtil.CODEC, id);
        if (bet != null) {
            ValueOutput b = out.child("bet");
            b.putInt("live", bits(bet.live));
            b.putInt("allIn", bits(bet.allIn));
            b.putInt("acted", bits(bet.acted));
            b.putInt("canRaise", bits(bet.canRaise));
            b.store("stack", LONGS, longs(bet.stack));
            b.store("bet", LONGS, longs(bet.bet));
            b.store("total", LONGS, longs(bet.total));
            b.putLong("current", bet.current);
            b.putLong("minRaise", bet.minRaise);
            b.putLong("bb", bet.bb);
            b.putInt("button", bet.button);
            b.putInt("sb", bet.sbSeat);
            b.putInt("bbs", bet.bbSeat);
            b.putInt("toAct", bet.toAct);
            b.putInt("street", bet.street);
        }
        ValueOutput.ValueOutputList list = out.childrenList("seats");
        for (int i = 0; i < seats.length; i++) {
            Seat s = seats[i];
            if (!s.taken()) continue;
            ValueOutput c = list.addChild();
            c.putInt("i", i);
            c.store("p", UUIDUtil.CODEC, s.player);
            c.putString("n", s.name);
            c.putLong("st", s.stack);
            boolean hide = pub && !s.shown;
            c.putIntArray("h", hide ? new int[]{HIDDEN, HIDDEN} : new int[]{s.hole[0], s.hole[1]});
            c.store("hT", LONGS, longs(s.holeT));
            c.putInt("hN", s.holeN);
            c.putInt("f", (s.inHand ? 1 : 0) | (s.shown ? 2 : 0) | (s.leaving ? 4 : 0));
            c.putInt("last", s.last);
            c.putLong("lastAmt", s.lastAmt);
            c.putLong("lastAt", s.lastAt);
            c.putLong("won", s.won);
            c.putInt("score", s.score);
            c.putLong("ante", s.ante);
            c.putLong("call", s.call);
            c.putLong("lastAnte", s.lastAnte);
            c.putLong("w", s.wagered);
            c.putLong("chipsAt", s.chipsAt);
        }
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        reloaded = true;
        phase = Math.max(OPEN, Math.min(C_RUNOUT, in.getIntOr("phase", OPEN)));
        mode = in.getIntOr("mode", HOLDEM) == CASINO ? CASINO : HOLDEM;
        deadline = in.getLongOr("deadline", -1);
        phaseEnd = in.getLongOr("phaseEnd", 0);
        nextAt = in.getLongOr("nextAt", 0);
        turnEnd = in.getLongOr("turnEnd", 0);
        button = in.getIntOr("button", -1);
        handNo = in.getIntOr("hand", 0);
        dealOrder.clear();
        for (int s : in.getIntArray("order").orElse(new int[0])) if (s >= -2 && s < seats.length) dealOrder.add(s);
        dealStep = in.getIntOr("step", 0);
        boardTarget = in.getIntOr("target", 0);
        burnAt = in.getIntOr("burn", -1);
        collectAt = in.getLongOr("collectAt", Long.MIN_VALUE / 4);
        settledAt = in.getLongOr("settledAt", Long.MIN_VALUE / 4);
        shuffleAt = in.getLongOr("shuffleAt", Long.MIN_VALUE / 4);
        fill(lastBets, in.read("lastBets", LONGS).orElse(List.of()));
        discards = in.getIntOr("discards", 0);
        casinoSeat = in.getIntOr("cSeat", -1);
        casinoFolded = in.getBooleanOr("cFold", false);
        rakeTaken = in.getLongOr("rake", 0);
        config = new PokerRules.Config(in.getIntArray("rules").orElse(null));
        pending = in.getIntArray("pending").map(PokerRules.Config::new).orElse(null);
        int[] dk = in.getIntArray("deck").orElse(null);
        if (dk != null) {
            deck = new ArrayList<>(dk.length);
            for (int c : dk) if (c >= 0 && c < PokerRules.DECK) deck.add(c);
        }
        board.clear();
        for (int c : in.getIntArray("board").orElse(new int[0])) board.add(c);
        boardT.clear();
        boardT.addAll(in.read("boardT", LONGS).orElse(List.of()));
        while (boardT.size() < board.size()) boardT.add(0L);
        dealer.clear();
        for (int c : in.getIntArray("dealer").orElse(new int[0])) dealer.add(c);
        dealerT.clear();
        dealerT.addAll(in.read("dealerT", LONGS).orElse(List.of()));
        while (dealerT.size() < dealer.size()) dealerT.add(0L);
        dealerShown = in.getBooleanOr("dShown", false);
        revealAt = in.getLongOr("revealAt", Long.MIN_VALUE / 4);
        ready.clear();
        for (ValueInput c : in.childrenListOrEmpty("ready")) c.read("p", UUIDUtil.CODEC).ifPresent(ready::add);
        bet = in.child("bet").map(b -> {
            Betting t = new Betting(seats.length);
            unbits(t.live, b.getIntOr("live", 0));
            unbits(t.allIn, b.getIntOr("allIn", 0));
            unbits(t.acted, b.getIntOr("acted", 0));
            unbits(t.canRaise, b.getIntOr("canRaise", 0));
            fill(t.stack, b.read("stack", LONGS).orElse(List.of()));
            fill(t.bet, b.read("bet", LONGS).orElse(List.of()));
            fill(t.total, b.read("total", LONGS).orElse(List.of()));
            t.current = b.getLongOr("current", 0);
            t.minRaise = b.getLongOr("minRaise", 0);
            t.bb = b.getLongOr("bb", 0);
            t.button = b.getIntOr("button", 0);
            t.sbSeat = b.getIntOr("sb", -1);
            t.bbSeat = b.getIntOr("bbs", -1);
            t.toAct = b.getIntOr("toAct", -1);
            t.street = b.getIntOr("street", 0);
            return t;
        }).orElse(null);
        for (Seat s : seats) s.clear();
        for (ValueInput c : in.childrenListOrEmpty("seats")) {
            int i = c.getIntOr("i", -1);
            UUID id = c.read("p", UUIDUtil.CODEC).orElse(null);
            if (i < 0 || i >= seats.length || id == null) continue;
            Seat s = seats[i];
            s.player = id;
            s.name = c.getStringOr("n", "");
            s.stack = Math.max(0, c.getLongOr("st", 0));
            int[] h = c.getIntArray("h").orElse(new int[]{HIDDEN, HIDDEN});
            s.hole[0] = h.length > 0 ? h[0] : HIDDEN;
            s.hole[1] = h.length > 1 ? h[1] : HIDDEN;
            fill(s.holeT, c.read("hT", LONGS).orElse(List.of()));
            s.holeN = Math.max(0, Math.min(2, c.getIntOr("hN", 0)));
            int f = c.getIntOr("f", 0);
            s.inHand = (f & 1) != 0;
            s.shown = (f & 2) != 0;
            s.leaving = (f & 4) != 0;
            s.last = c.getIntOr("last", -1);
            s.lastAmt = c.getLongOr("lastAmt", 0);
            s.lastAt = c.getLongOr("lastAt", 0);
            s.won = c.getLongOr("won", -1);
            s.score = c.getIntOr("score", -1);
            s.ante = c.getLongOr("ante", 0);
            s.call = c.getLongOr("call", 0);
            s.lastAnte = c.getLongOr("lastAnte", 0);
            s.wagered = c.getLongOr("w", 0);
            s.chipsAt = c.getLongOr("chipsAt", 0);
        }
        if (phase != OPEN && phase != RESULT && mode == HOLDEM && bet == null) phase = OPEN;   // 깨진 저장 보호
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** 클라이언트에 보내는 상태: 덱 순서, 공개하지 않은 개인 카드, 뒤집지 않은 딜러 카드는 뺀다. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        PUBLIC.set(true);
        try {
            return saveWithoutMetadata(lookup);
        } finally {
            PUBLIC.set(false);
        }
    }
}
