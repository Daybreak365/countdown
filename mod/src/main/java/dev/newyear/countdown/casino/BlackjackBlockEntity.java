package dev.newyear.countdown.casino;

import dev.newyear.countdown.casino.BlackjackRules.Hand;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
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
import net.minecraft.server.permissions.Permissions;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * 블랙잭 한 판의 진행 (서버 권위). 상태는 블록 엔티티 동기화로 주변 클라이언트에 보내되, 딜러의 엎은 카드와 슈의 카드 순서는 보내지 않는다.
 *
 * 열림(OPEN) — 칩을 들고 빈 자리의 베팅 동그라미를 누르면 그 자리에 앉아 칩이 쌓인다. 첫 칩 뒤 BET_TICKS 가 지나거나
 * 건 사람이 모두 동그라미 앞 "딜" 버튼을 누르면 시작한다 (혼자면 바로). → (카드가 모자라면 섞기 SHUFFLE) → 딜(DEALING) — 자리 순서대로
 * 한 장씩 두 바퀴, 딜러는 한 장은 보이게 한 장은 엎어서. → 딜러가 A 를 보이면 보험(INSURANCE). → 딜러가 A·10 을 보이면 엎은 카드를 몰래
 * 확인해 블랙잭이면 바로 공개하고 정산. → 차례(PLAYING) — 0 번 자리부터 손마다 펠트에 뜬 버튼(히트·스탠드·더블·스플릿·서렌더)으로
 * 결정한다. TURN_TICKS 안에 안 고르거나 자리를 비우면 스탠드. → 딜러(DEALER) — 엎은 카드를 뒤집고 규칙대로 받는다.
 * → 결과(RESULT) — 손마다 정산(당첨 칩은 바로 지급, 접속하지 않은 사람은 다음 접속 때)·기록 후 카드를 걷고 다시 열림.
 * 테이블이 사라지면 정산 전에 낸 칩(첫 베팅·더블·스플릿·보험)은 모두 돌려준다. 게임 시각 기준이라 저장·재시작 뒤에도 이어진다.
 */
public class BlackjackBlockEntity extends BlockEntity implements ChipHolder {
    public static final int OPEN = 0, SHUFFLE = 1, DEALING = 2, INSURANCE = 3, PLAYING = 4, DEALER = 5, RESULT = 6;
    public static final int BET_TICKS = 400, READY_TICKS = 12, SHUFFLE_TICKS = 44, DEAL_GAP = 7, FLY = 6, INSURANCE_TICKS = 200,
            TURN_TICKS = 400, DEALER_GAP = 16, RESULT_TICKS = 120, CLEAR_TICKS = 14;
    /** 버튼(동작). */
    public static final int HIT = 0, STAND = 1, DOUBLE = 2, SPLIT = 3, SURRENDER = 4, INS_YES = 5, INS_NO = 6, DEAL = 7;
    public static final String[] ACTION_IDS = {"hit", "stand", "double", "split", "surrender", "insure", "no_insure", "deal"};
    public static final int HISTORY = 10;
    /** 최근 딜러 결과의 특별한 값: 버스트, 블랙잭. */
    public static final int DEALER_BUST = 22, DEALER_BJ = 99;
    private static final int[] NONE = new int[0];
    private static final SecureRandom RNG = new SecureRandom();
    private static final ThreadLocal<Boolean> PUBLIC = ThreadLocal.withInitial(() -> false);

    public static final class Seat {
        public UUID player;
        public String name = "";
        /** 처음 건 칩 (단계별 개수). */
        public final int[] chips = new int[CasinoChips.TIERS];
        /** 마지막으로 칩이 올라간 시각 (떨어지는 연출). */
        public long at;
        public final List<Hand> hands = new ArrayList<>();
        /** 보험: 낸 금액, 상태 (-1 대상 아님, 0 고르는 중, 1 들었음, 2 안 들었음). */
        public long insurance;
        public int ins = -1;
        /** 이번 판에 낸 칩 전부 (첫 베팅 + 더블·스플릿·보험). */
        public long wagered;

        public boolean taken() {
            return player != null;
        }

        public long bet() {
            return CasinoChips.value(chips);
        }

        void clear() {
            player = null;
            name = "";
            java.util.Arrays.fill(chips, 0);
            hands.clear();
            insurance = 0;
            ins = -1;
            wagered = 0;
        }
    }

    public final Seat[] seats = new Seat[BlackjackTable.SEATS];
    /** 딜러 카드 (두 번째가 엎은 카드: 공개 전에는 클라이언트에 HIDDEN 으로 간다). */
    public final List<Integer> dealer = new ArrayList<>();
    public final List<Long> dealerTimes = new ArrayList<>();
    public boolean holeShown;
    public long revealAt = Long.MIN_VALUE / 4;
    public int phase = OPEN;
    /** 열림: 자동으로 딜을 시작할 시각 (-1 = 아직 베팅 없음). */
    public long deadline = -1;
    /** 섞기·보험·결과가 끝나는 시각. */
    public long phaseEnd;
    /** 딜·딜러 차례의 다음 동작 시각. */
    public long nextAt;
    public int activeSeat = -1, activeHand = -1;
    public long turnEnd;
    /** 딜 순서 (자리 번호, -1 = 딜러) 와 다음 차례. */
    public final List<Integer> dealOrder = new ArrayList<>();
    public int dealStep;
    /** 딜을 누른 사람들. */
    public final Set<UUID> ready = new HashSet<>();
    /** 최근 딜러 결과 (가장 최근이 앞): 17 ~ 21, DEALER_BUST, DEALER_BJ. */
    public final List<Integer> history = new ArrayList<>();
    /** 보험이 정리된 시각 (보험 칩을 걷는 연출) 과 정산 시각. */
    public long insuranceAt = Long.MIN_VALUE / 4, settledAt = Long.MIN_VALUE / 4;
    /** 섞기를 시작한 시각 (눈사람 섞는 몸짓). */
    public long shuffleAt = Long.MIN_VALUE / 4;
    private List<Integer> shoe = new ArrayList<>();
    /** 슈에 남은 카드 수 (클라이언트용)와 버린 카드 통에 쌓인 수. */
    public int shoeLeft, discards;
    public BlackjackRules.Config config = BlackjackRules.Config.defaults();
    /** 판 도중에 바꾼 규칙 (다음 판부터). */
    public BlackjackRules.Config pending;

    public BlackjackBlockEntity(BlockPos pos, BlockState state) {
        super(Casino.BLACKJACK_BE, pos, state);
        for (int i = 0; i < seats.length; i++) seats[i] = new Seat();
    }

    public Direction facing() {
        BlockState s = getBlockState();
        return s.hasProperty(BlackjackBlock.FACING) ? s.getValue(BlackjackBlock.FACING) : Direction.NORTH;
    }

    public Vec3 local(Vec3 world) {
        double[] l = RouletteLayout.toLocal(worldPosition, facing(), world);
        return new Vec3(l[0], l[1], l[2]);
    }

    public Vec3 world(double x, double y, double z) {
        return RouletteLayout.toWorld(worldPosition, facing(), x, y, z);
    }

    public boolean anyTaken() {
        for (Seat s : seats) if (s.taken()) return true;
        return false;
    }

    /** 자리에 앉은 사람들 (중복 없이). */
    public Set<UUID> players() {
        Set<UUID> out = new HashSet<>();
        for (Seat s : seats) if (s.taken()) out.add(s.player);
        return out;
    }

    public long stakeOf(UUID id) {
        long v = 0;
        for (Seat s : seats) if (id.equals(s.player)) v += phase == OPEN ? s.bet() : s.wagered;
        return v;
    }

    public Hand hand() {
        if (activeSeat < 0 || activeSeat >= seats.length) return null;
        List<Hand> hs = seats[activeSeat].hands;
        return activeHand >= 0 && activeHand < hs.size() ? hs.get(activeHand) : null;
    }

    /** 자리 s 앞 펠트에 지금 떠 있는 버튼들 (서버의 누름 판정과 클라이언트 그림이 같은 목록을 쓴다). */
    public int[] buttons(int s) {
        Seat seat = seats[s];
        if (!seat.taken()) return NONE;
        switch (phase) {
            case OPEN -> {
                return new int[]{DEAL};
            }
            case INSURANCE -> {
                return seat.ins == 0 ? new int[]{INS_YES, INS_NO} : NONE;
            }
            case PLAYING -> {
                Hand h = hand();
                if (s != activeSeat || h == null || h.done) return NONE;
                int[] out = new int[5];
                int n = 0;
                if (BlackjackRules.canHit(h, config)) out[n++] = HIT;
                out[n++] = STAND;
                if (BlackjackRules.canDouble(h, config)) out[n++] = DOUBLE;
                if (BlackjackRules.canSplit(h, seat.hands.size(), config)) out[n++] = SPLIT;
                if (BlackjackRules.canSurrender(h, seat.hands.size(), config)) out[n++] = SURRENDER;
                return java.util.Arrays.copyOf(out, n);
            }
            default -> {
                return NONE;
            }
        }
    }

    /** 돈이 더 드는 버튼의 금액 (더블·스플릿·보험). */
    public long cost(int s, int action) {
        Seat seat = seats[s];
        return switch (action) {
            case DOUBLE, SPLIT -> s == activeSeat && hand() != null ? hand().stake : 0;
            case INS_YES -> seat.hands.isEmpty() ? 0 : BlackjackRules.insuranceCost(seat.hands.get(0).stake);
            default -> 0;
        };
    }

    /** 로컬 점 아래의 버튼 {자리, 동작} (없으면 null). */
    public int[] buttonAt(Vec3 l) {
        for (int s = 0; s < seats.length; s++) {
            int[] b = buttons(s);
            int k = BlackjackTable.buttonAt(s, b.length, l.x, l.y, l.z);
            if (k >= 0) return new int[]{s, b[k]};
        }
        return null;
    }

    public static boolean isAdmin(ServerPlayer p) {
        return p.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER);
    }

    // ------------------------------------------------------------------ 상호작용 (서버)

    /** 칩을 들고 우클릭: 버튼·칩 받침·안내판은 그 동작, 베팅 동그라미면 그 자리에 칩 한 개. */
    public void useChip(ServerPlayer p, ItemStack stack, Vec3 hit) {
        Vec3 l = local(hit);
        if (common(p, l)) return;
        int s = BlackjackTable.seatAt(l.x, l.y, l.z);
        if (s >= 0) {
            placeBet(p, stack, s, hit);
            return;
        }
        p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.blackjack.hint.circle"));
    }

    /** 칩 없이 우클릭. 웅크리고 내 자리를 누르면 칩을 되찾는다. */
    public void useEmpty(ServerPlayer p, Vec3 hit) {
        Vec3 l = local(hit);
        if (common(p, l)) return;
        int s = BlackjackTable.seatAt(l.x, l.y, l.z);
        if (s >= 0 && p.isSecondaryUseActive()) {
            withdraw(p, s, hit);
            return;
        }
        if (s >= 0 || BlackjackTable.onFelt(l.x, l.z)) {
            p.sendOverlayMessage(Component.translatable(phase == OPEN ? "casino.newyearcountdown.blackjack.hint.need_chip" : "casino.newyearcountdown.blackjack.hint.wait"));
        }
    }

    /** 칩을 들었든 아니든 같은 자리: 버튼, 칩 받침(칩 교환소), 규칙 안내판, 눈사람. 처리했으면 true. */
    private boolean common(ServerPlayer p, Vec3 l) {
        int[] b = buttonAt(l);
        if (b != null) {
            act(p, b[0], b[1]);
            return true;
        }
        if (BlackjackTable.onRack(l.x, l.y, l.z)) {
            ChipExchangeMenu.open(p, getBlockPos());
            return true;
        }
        if (BlackjackTable.onSign(l.x, l.y, l.z)) {
            if (isAdmin(p)) BlackjackRulesMenu.open(p, this);
            else sendRules(p);
            return true;
        }
        if (BlackjackTable.onSnowman(l.x, l.y, l.z)) {
            sendRules(p);
            playAt(world(BlackjackTable.SNOW_X, BlackjackTable.HEAD_Y, BlackjackTable.SNOW_Z), SoundEvents.SNOW_STEP, 0.7f, 1.4f);
            return true;
        }
        return false;
    }

    /** 채팅으로 이 테이블의 규칙 요약. */
    public void sendRules(ServerPlayer p) {
        BlackjackRules.Config c = config;
        p.sendSystemMessage(Component.translatable("casino.newyearcountdown.blackjack.rules.title").withStyle(ChatFormatting.GOLD));
        for (int o = 0; o < BlackjackRules.OPTIONS; o++) {
            p.sendSystemMessage(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.translatable("casino.newyearcountdown.blackjack.opt." + BlackjackRules.OPT_IDS[o]).withStyle(ChatFormatting.GRAY))
                    .append(Component.literal(": ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(optionValue(o, c.get(o)).copy().withStyle(ChatFormatting.WHITE)));
        }
        p.sendSystemMessage(Component.translatable("casino.newyearcountdown.blackjack.rules.rtp", String.format(java.util.Locale.ROOT, "%.1f", BlackjackRules.rtp(c)))
                .withStyle(ChatFormatting.AQUA));
        if (pending != null) p.sendSystemMessage(Component.translatable("casino.newyearcountdown.blackjack.rules.pending").withStyle(ChatFormatting.YELLOW));
    }

    /** 규칙 선택지 값 이름 (덱 수·베팅 한도는 숫자). */
    public static Component optionValue(int opt, int v) {
        return switch (opt) {
            case BlackjackRules.OPT_DECKS -> Component.translatable("casino.newyearcountdown.blackjack.opt.decks.n", BlackjackRules.DECKS[v]);
            case BlackjackRules.OPT_MIN -> Component.literal(CasinoChips.format(BlackjackRules.MIN_BETS[v]));
            case BlackjackRules.OPT_MAX -> Component.literal(CasinoChips.format(BlackjackRules.MAX_BETS[v]));
            default -> Component.translatable("casino.newyearcountdown.blackjack.opt." + BlackjackRules.OPT_IDS[opt] + "." + v);
        };
    }

    /** 관리자가 규칙 화면에서 바꾼 규칙: 판이 비어 있으면 바로, 아니면 다음 판부터. */
    public void setConfig(BlackjackRules.Config next) {
        if (phase == OPEN && !anyTaken()) {
            boolean decks = next.decks() != config.decks();
            config = next;
            pending = null;
            if (decks) newShoe();
        } else {
            pending = next.equals(config) ? null : next;
        }
        sync();
    }

    private void placeBet(ServerPlayer p, ItemStack stack, int s, Vec3 hit) {
        if (phase != OPEN) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.blackjack.no_more_bets"));
            return;
        }
        Seat seat = seats[s];
        if (seat.taken() && !seat.player.equals(p.getUUID())) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.blackjack.seat_taken", seat.name));
            return;
        }
        int tier = Casino.tierOf(stack);
        if (tier < 0 || stack.isEmpty()) return;
        long value = CasinoChips.VALUES[tier];
        if (seat.bet() + value > config.maxBet()) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.blackjack.limit", CasinoChips.format(config.maxBet())));
            return;
        }
        stack.consume(1, p);
        seat.player = p.getUUID();
        seat.name = p.getGameProfile().name();
        seat.chips[tier]++;
        seat.at = level.getGameTime();
        if (deadline < 0) deadline = level.getGameTime() + BET_TICKS;
        long bet = seat.bet();
        p.sendOverlayMessage(Component.translatable(bet < config.minBet() ? "casino.newyearcountdown.blackjack.placed.low" : "casino.newyearcountdown.blackjack.placed",
                s + 1, CasinoChips.format(bet), CasinoChips.format(config.minBet())));
        playAt(hit, Casino.CHIP, 0.8f, 0.9f + level.getRandom().nextFloat() * 0.3f);
        sync();
    }

    private void withdraw(ServerPlayer p, int s, Vec3 hit) {
        Seat seat = seats[s];
        if (!seat.taken() || !seat.player.equals(p.getUUID())) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.nothing_here"));
            return;
        }
        if (phase != OPEN) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.blackjack.no_more_bets"));
            return;
        }
        long back = seat.bet();
        for (int t = CasinoChips.TIERS - 1; t >= 0; t--) if (seat.chips[t] > 0) CasinoBank.give(p, Casino.chip(t), seat.chips[t]);
        seat.clear();
        if (!players().contains(p.getUUID())) ready.remove(p.getUUID());
        if (!anyTaken()) deadline = -1;
        p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.withdrew", CasinoChips.format(back)));
        playAt(hit, Casino.CHIP, 0.7f, 0.8f);
        sync();
    }

    /** 버튼을 누른다 (그 자리 주인만). */
    private void act(ServerPlayer p, int s, int action) {
        Seat seat = seats[s];
        if (!seat.taken()) return;
        if (!seat.player.equals(p.getUUID())) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.blackjack.not_yours", seat.name));
            return;
        }
        long now = level.getGameTime();
        Vec3 at = world(BlackjackTable.buttonPos(s, 0, 1)[0], BlackjackTable.TOP + 0.05, BlackjackTable.buttonPos(s, 0, 1)[1]);
        switch (action) {
            case DEAL -> {
                if (phase != OPEN) return;
                ready.add(p.getUUID());
                Set<UUID> all = players();
                int n = 0;
                for (UUID id : all) if (ready.contains(id)) n++;
                if (n >= all.size()) {
                    deadline = Math.min(deadline < 0 ? Long.MAX_VALUE : deadline, now + READY_TICKS);
                    for (ServerPlayer q : nearby(16)) q.sendOverlayMessage(Component.translatable("casino.newyearcountdown.blackjack.dealing"));
                } else {
                    p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.blackjack.ready", n, all.size()));
                }
                playAt(at, SoundEvents.UI_BUTTON_CLICK.value(), 0.35f, 1.4f);
                sync();
            }
            case INS_YES, INS_NO -> {
                if (phase != INSURANCE || seat.ins != 0) return;
                if (action == INS_YES) {
                    long cost = cost(s, INS_YES);
                    if (!CasinoBank.pay(p, cost)) {
                        p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.blackjack.cant_afford", CasinoChips.format(cost)));
                        return;
                    }
                    seat.insurance = cost;
                    seat.wagered += cost;
                    seat.ins = 1;
                    playAt(at, Casino.CHIP, 0.8f, 1.0f);
                } else {
                    seat.ins = 2;
                    playAt(at, SoundEvents.UI_BUTTON_CLICK.value(), 0.35f, 1.2f);
                }
                if (insuranceDecided()) phaseEnd = now;
                sync();
            }
            default -> {
                if (phase != PLAYING || s != activeSeat) return;
                playerAction(p, seat, action, now, at);
            }
        }
    }

    private void playerAction(ServerPlayer p, Seat seat, int action, long now, Vec3 at) {
        Hand h = hand();
        if (h == null || h.done) return;
        switch (action) {
            case HIT -> {
                if (!BlackjackRules.canHit(h, config)) return;
                h.add(draw(), now);
                dealSound();
                if (h.busted()) {
                    h.done = true;
                    p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.blackjack.bust").withStyle(ChatFormatting.RED));
                } else if (h.total() == 21) h.done = true;
                else turnEnd = now + TURN_TICKS;
            }
            case STAND -> h.done = true;
            case DOUBLE -> {
                if (!BlackjackRules.canDouble(h, config)) return;
                if (!CasinoBank.pay(p, h.stake)) {
                    p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.blackjack.cant_afford", CasinoChips.format(h.stake)));
                    return;
                }
                seat.wagered += h.stake;
                h.stake *= 2;
                h.doubled = true;
                playAt(at, Casino.CHIP, 0.8f, 1.1f);
                h.add(draw(), now);
                dealSound();
                h.done = true;
                if (h.busted()) p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.blackjack.bust").withStyle(ChatFormatting.RED));
            }
            case SPLIT -> {
                if (!BlackjackRules.canSplit(h, seat.hands.size(), config)) return;
                long cost = h.stake;
                if (!CasinoBank.pay(p, cost)) {
                    p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.blackjack.cant_afford", CasinoChips.format(cost)));
                    return;
                }
                seat.wagered += cost;
                Hand second = new Hand();
                second.fromSplit = true;
                second.stake = cost;
                second.add(h.cards.remove(1), h.times.remove(1));
                h.fromSplit = true;
                seat.hands.add(activeHand + 1, second);
                playAt(at, Casino.CHIP, 0.8f, 1.05f);
                h.add(draw(), now);
                dealSound();
                if (h.splitAces() && !config.hitSplitAces() || h.total() >= 21) h.done = true;
                else turnEnd = now + TURN_TICKS;
            }
            case SURRENDER -> {
                if (!BlackjackRules.canSurrender(h, seat.hands.size(), config)) return;
                h.surrendered = true;
                h.done = true;
            }
            default -> {
                return;
            }
        }
        if (action == STAND || action == SURRENDER) playAt(at, SoundEvents.UI_BUTTON_CLICK.value(), 0.35f, action == STAND ? 1.0f : 0.8f);
        if (h.done) advance(now);
        sync();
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

    public static void serverTick(Level world, BlockPos pos, BlockState state, BlackjackBlockEntity be) {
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
                if (deadline >= 0 && now >= deadline) startRound(now);
            }
            case SHUFFLE -> {
                if (now >= phaseEnd) beginDeal(now);
            }
            case DEALING -> {
                if (now < nextAt) return;
                if (dealStep < dealOrder.size()) {
                    int s = dealOrder.get(dealStep++);
                    if (s < 0) {
                        dealer.add(draw());
                        dealerTimes.add(now);
                    } else if (seats[s].taken() && !seats[s].hands.isEmpty()) {
                        seats[s].hands.get(0).add(draw(), now);
                    }
                    dealSound();
                    nextAt = now + DEAL_GAP;
                    sync();
                } else afterDeal(now);
            }
            case INSURANCE -> {
                if (now >= phaseEnd || insuranceDecided()) {
                    for (Seat s : seats) if (s.ins == 0) s.ins = 2;
                    peek(now);
                }
            }
            case PLAYING -> {
                Hand h = hand();
                if (h == null) {
                    advance(now);
                    sync();
                    return;
                }
                Seat seat = seats[activeSeat];
                ServerPlayer owner = sl.getServer().getPlayerList().getPlayer(seat.player);
                if (now >= turnEnd || gone(owner, now)) {
                    h.done = true;
                    if (owner != null) owner.sendOverlayMessage(Component.translatable("casino.newyearcountdown.blackjack.timeout"));
                    advance(now);
                    sync();
                }
            }
            case DEALER -> {
                if (now < nextAt) return;
                if (!holeShown) {
                    holeShown = true;
                    revealAt = now;
                    playAt(world(0, BlackjackTable.TOP + 0.1, BlackjackTable.DEALER_Z), Casino.CARD_FLIP, 0.9f, 1.0f);
                    nextAt = now + DEALER_GAP;
                    sync();
                } else if (anyLive() && BlackjackRules.dealerHits(dealer, config)) {
                    dealer.add(draw());
                    dealerTimes.add(now);
                    dealSound();
                    nextAt = now + DEALER_GAP;
                    sync();
                } else settle(sl, now);
            }
            default -> {
                if (now >= phaseEnd) clearTable();
            }
        }
    }

    /** 판을 시작한다: 최소 베팅이 안 되는 자리는 돌려주고, 카드가 모자라면 먼저 섞는다. */
    private void startRound(long now) {
        applyPending();
        MinecraftServer server = level.getServer();
        for (Seat s : seats) {
            if (!s.taken() || s.bet() >= config.minBet()) continue;
            if (server != null) CasinoBank.credit(server, s.player, s.name, s.bet());
            ServerPlayer p = server == null ? null : server.getPlayerList().getPlayer(s.player);
            if (p != null) p.sendSystemMessage(Component.translatable("casino.newyearcountdown.blackjack.below_min", CasinoChips.format(config.minBet())).withStyle(ChatFormatting.GRAY));
            s.clear();
        }
        deadline = -1;
        ready.clear();
        if (!anyTaken()) {
            sync();
            return;
        }
        for (Seat s : seats) {
            if (!s.taken()) continue;
            s.hands.clear();
            Hand h = new Hand();
            h.stake = s.bet();
            s.hands.add(h);
            s.wagered = s.bet();
            s.ins = -1;
            s.insurance = 0;
        }
        dealer.clear();
        dealerTimes.clear();
        holeShown = false;
        if (BlackjackRules.needsShuffle(shoe.size(), config.decks())) {
            newShoe();
            phase = SHUFFLE;
            shuffleAt = now;
            phaseEnd = now + SHUFFLE_TICKS;
            playAt(world(BlackjackTable.SNOW_X, BlackjackTable.TOP + 0.1, BlackjackTable.ZB + 0.2), Casino.CARD_SHUFFLE, 0.9f, 1.0f);
            for (ServerPlayer p : nearby(16)) p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.blackjack.shuffle"));
            sync();
            return;
        }
        beginDeal(now);
    }

    private void beginDeal(long now) {
        phase = DEALING;
        dealOrder.clear();
        for (int round = 0; round < 2; round++) {
            for (int s = 0; s < seats.length; s++) if (seats[s].taken()) dealOrder.add(s);
            dealOrder.add(-1);
        }
        dealStep = 0;
        nextAt = now + 4;
        for (ServerPlayer p : nearby(16)) p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.blackjack.no_more_bets"));
        sync();
    }

    private void afterDeal(long now) {
        for (Seat s : seats) if (s.taken() && !s.hands.isEmpty() && s.hands.get(0).natural()) s.hands.get(0).done = true;
        int up = dealer.isEmpty() ? -1 : dealer.get(0);
        if (config.insurance() && up >= 0 && BlackjackRules.rank(up) == 0) {
            boolean any = false;
            for (Seat s : seats) {
                s.ins = s.taken() && !s.hands.isEmpty() && BlackjackRules.insuranceCost(s.hands.get(0).stake) > 0 ? 0 : -1;
                any |= s.ins == 0;
            }
            if (any) {
                phase = INSURANCE;
                phaseEnd = now + INSURANCE_TICKS;
                for (Seat s : seats) {
                    ServerPlayer p = s.ins == 0 ? player(s.player) : null;
                    if (p != null) {
                        p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.blackjack.insurance.ask"));
                        notify(p, SoundEvents.NOTE_BLOCK_BELL.value(), 0.6f, 1.2f);
                    }
                }
                sync();
                return;
            }
        }
        peek(now);
    }

    private boolean insuranceDecided() {
        for (Seat s : seats) if (s.ins == 0) return false;
        return true;
    }

    /** 딜러가 A·10 을 보이면 엎은 카드를 몰래 확인: 블랙잭이면 바로 공개하고 정산, 아니면 플레이어 차례. */
    private void peek(long now) {
        int up = dealer.isEmpty() ? -1 : dealer.get(0);
        insuranceAt = now;
        boolean peeked = BlackjackRules.peeks(up);
        if (peeked && BlackjackRules.natural(dealer, false)) {
            holeShown = true;
            revealAt = now;
            playAt(world(0, BlackjackTable.TOP + 0.1, BlackjackTable.DEALER_Z), Casino.CARD_FLIP, 0.9f, 1.0f);
            for (ServerPlayer p : nearby(16)) p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.blackjack.dealer_bj").withStyle(ChatFormatting.RED));
            if (level instanceof ServerLevel sl) settle(sl, now);
            return;
        }
        if (peeked) for (ServerPlayer p : nearby(16)) p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.blackjack.dealer_no_bj"));
        phase = PLAYING;
        activeSeat = -1;
        activeHand = -1;
        advance(now);
        sync();
    }

    /** 다음에 결정할 손으로 넘어간다 (나눈 손은 두 번째 카드를 이때 받는다). 남은 손이 없으면 딜러 차례. */
    private void advance(long now) {
        for (int s = 0; s < seats.length; s++) {
            Seat seat = seats[s];
            if (!seat.taken()) continue;
            for (int h = 0; h < seat.hands.size(); h++) {
                Hand hand = seat.hands.get(h);
                if (hand.done) continue;
                if (hand.cards.size() < 2) {
                    hand.add(draw(), now);
                    dealSound();
                    if (hand.splitAces() && !config.hitSplitAces() || hand.total() >= 21) {
                        hand.done = true;
                        continue;
                    }
                }
                ServerPlayer owner = player(seat.player);
                if (gone(owner, now)) {
                    hand.done = true;
                    continue;
                }
                activeSeat = s;
                activeHand = h;
                turnEnd = now + TURN_TICKS;
                if (owner == null) return;
                owner.sendOverlayMessage(Component.translatable("casino.newyearcountdown.blackjack.your_turn", s + 1));
                notify(owner, SoundEvents.NOTE_BLOCK_PLING.value(), 0.5f, 1.5f);
                return;
            }
        }
        activeSeat = -1;
        activeHand = -1;
        phase = DEALER;
        nextAt = now + 10;
    }

    /** 아직 딜러와 겨룰 손이 있는지 (모두 버스트·서렌더·블랙잭이면 딜러는 카드만 뒤집는다). */
    private boolean anyLive() {
        for (Seat s : seats) {
            if (!s.taken()) continue;
            for (Hand h : s.hands) if (!h.busted() && !h.surrendered && !h.natural()) return true;
        }
        return false;
    }

    private void settle(ServerLevel sl, long now) {
        phase = RESULT;
        settledAt = now;
        phaseEnd = now + RESULT_TICKS;
        boolean dealerBj = BlackjackRules.natural(dealer, false);
        int code = dealerBj ? DEALER_BJ : Math.min(DEALER_BUST, BlackjackRules.total(dealer));
        history.add(0, code);
        while (history.size() > HISTORY) history.remove(history.size() - 1);
        MinecraftServer server = sl.getServer();
        Component dealerText = dealerText(code);
        boolean anyBj = false;
        for (int i = 0; i < seats.length; i++) {
            Seat s = seats[i];
            if (!s.taken()) continue;
            long back = 0;
            boolean bj = false;
            MutableComponent hands = Component.empty();
            for (int k = 0; k < s.hands.size(); k++) {
                Hand h = s.hands.get(k);
                h.returned = BlackjackRules.returnFor(h, dealer, config);
                back += h.returned;
                int out = BlackjackRules.outcome(h, dealer);
                bj |= out == BlackjackRules.BLACKJACK;
                if (k > 0) hands.append(Component.literal(" · "));
                hands.append(handText(h, out));
            }
            if (s.insurance > 0 && dealerBj) back += s.insurance * 3;
            anyBj |= bj;
            CasinoBank.credit(server, s.player, s.name, back);
            CasinoBank.record(server, s.player, s.name, s.wagered, back);
            long net = back - s.wagered;
            Component text = Component.translatable("casino.newyearcountdown.blackjack.result", i + 1, hands, dealerText);
            ServerPlayer p = server.getPlayerList().getPlayer(s.player);
            if (p != null) {
                MutableComponent line = Component.translatable(net > 0 ? "casino.newyearcountdown.result.win" : back > 0 ? "casino.newyearcountdown.result.push" : "casino.newyearcountdown.result.lose",
                        text, CasinoChips.format(s.wagered), CasinoChips.format(back), CasinoChips.format(Math.abs(net)));
                p.sendSystemMessage(line.withStyle(net > 0 ? ChatFormatting.GOLD : back > 0 ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
                if (net > 0) notify(p, Casino.WIN, bj ? 1.0f : 0.8f, bj ? 1.15f : 1.0f);
            }
            if (net >= CasinoBank.BIG_WIN) {
                Component msg = Component.translatable("casino.newyearcountdown.result.big", s.name,
                        Component.translatable("block.newyearcountdown.blackjack_table"), CasinoChips.format(net)).withStyle(ChatFormatting.AQUA);
                for (ServerPlayer q : nearby(32)) if (q != p) q.sendSystemMessage(msg);   // 딴 사람은 위의 결과 줄로 이미 안다
            }
        }
        Vec3 c = world(0, BlackjackTable.TOP + 0.3, 0.3);
        if (anyBj) {
            sl.playSound(null, c.x, c.y, c.z, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 0.7f, 1.2f);
            sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, c.x, c.y, c.z, 30, 0.8, 0.2, 0.6, 0.25);
        }
        sl.sendParticles(ParticleTypes.SNOWFLAKE, c.x, c.y + 0.4, c.z, 10, 0.8, 0.15, 0.5, 0.01);
        sync();
    }

    /** 카드를 걷고 다시 열린다. 판 도중에 바꾼 규칙은 이때 들어간다. */
    private void clearTable() {
        int n = dealer.size();
        for (Seat s : seats) for (Hand h : s.hands) n += h.cards.size();
        discards += n;
        for (Seat s : seats) s.clear();
        dealer.clear();
        dealerTimes.clear();
        holeShown = false;
        activeSeat = -1;
        activeHand = -1;
        dealOrder.clear();
        phase = OPEN;
        deadline = -1;
        ready.clear();
        applyPending();
        sync();
    }

    private void applyPending() {
        if (pending == null) return;
        boolean decks = pending.decks() != config.decks();
        config = pending;
        pending = null;
        if (decks) newShoe();
    }

    private void newShoe() {
        shoe = BlackjackRules.shuffled(config.decks(), onTable(), RNG);
        shoeLeft = shoe.size();
        discards = 0;
    }

    /** 테이블 위에 나와 있는 카드 (새로 섞을 때 뺀다). */
    private List<Integer> onTable() {
        List<Integer> out = new ArrayList<>(dealer);
        for (Seat s : seats) for (Hand h : s.hands) out.addAll(h.cards);
        return out;
    }

    private int draw() {
        if (shoe.isEmpty()) {
            shoe = BlackjackRules.shuffled(config.decks(), onTable(), RNG);
            discards = 0;
        }
        int c = shoe.remove(shoe.size() - 1);
        shoeLeft = shoe.size();
        return c;
    }

    @Override
    public long chipsOf(UUID id) {
        return phase == RESULT ? 0 : stakeOf(id);
    }

    /** 정산 전에 낸 칩을 모두 주인에게 돌려준다 (테이블 철거·제거). */
    public void refundAll() {
        if (!(level instanceof ServerLevel sl)) return;
        for (Seat s : seats) {
            if (!s.taken()) continue;
            if (phase != RESULT) CasinoBank.credit(sl.getServer(), s.player, s.name, phase == OPEN ? s.bet() : s.wagered);
            s.clear();
        }
        phase = OPEN;
        deadline = -1;
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        refundAll();
        super.preRemoveSideEffects(pos, state);
    }

    // ------------------------------------------------------------------ 도우미

    /** 손 하나의 결과 글: "블랙잭", "20 승", "버스트" … */
    public static Component handText(Hand h, int outcome) {
        String key = "casino.newyearcountdown.blackjack.out." + switch (outcome) {
            case BlackjackRules.BLACKJACK -> "blackjack";
            case BlackjackRules.WIN -> "win";
            case BlackjackRules.PUSH -> "push";
            case BlackjackRules.SURRENDER -> "surrender";
            case BlackjackRules.BUST -> "bust";
            default -> "lose";
        };
        return Component.translatable(key, h.total());
    }

    /** 딜러 결과 글. */
    public static Component dealerText(int code) {
        if (code == DEALER_BJ) return Component.translatable("casino.newyearcountdown.blackjack.dealer.bj");
        if (code >= DEALER_BUST) return Component.translatable("casino.newyearcountdown.blackjack.dealer.bust");
        return Component.translatable("casino.newyearcountdown.blackjack.dealer.total", code);
    }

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
        Vec3 m = world(BlackjackTable.MOUTH_X, BlackjackTable.MOUTH_Y, BlackjackTable.MOUTH_Z);
        playAt(m, Casino.CARD_DEAL, 0.8f, 0.92f + level.getRandom().nextFloat() * 0.16f);
    }

    private void playAt(Vec3 at, SoundEvent sound, float volume, float pitch) {
        if (level != null) level.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, volume, pitch);
    }

    /** 그 사람에게만 들리는 소리. */
    private static void notify(ServerPlayer p, SoundEvent sound, float volume, float pitch) {
        p.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.MASTER,
                p.getX(), p.getY(), p.getZ(), volume, pitch, p.getRandom().nextLong()));
    }

    public void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    // ------------------------------------------------------------------ 저장·동기화

    private static int[] ints(List<Integer> l) {
        return l.stream().mapToInt(Integer::intValue).toArray();
    }

    private static final com.mojang.serialization.Codec<List<Long>> TIMES = com.mojang.serialization.Codec.LONG.listOf();

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        boolean pub = PUBLIC.get();
        out.putInt("phase", phase);
        out.putLong("deadline", deadline);
        out.putLong("phaseEnd", phaseEnd);
        out.putLong("nextAt", nextAt);
        out.putInt("activeSeat", activeSeat);
        out.putInt("activeHand", activeHand);
        out.putLong("turnEnd", turnEnd);
        out.putIntArray("order", ints(dealOrder));
        out.putInt("step", dealStep);
        out.putIntArray("history", ints(history));
        out.putLong("insAt", insuranceAt);
        out.putLong("settledAt", settledAt);
        out.putLong("shuffleAt", shuffleAt);
        out.putIntArray("rules", config.values());
        if (pending != null) out.putIntArray("pending", pending.values());
        out.putInt("shoeLeft", shoe.size());
        out.putInt("discards", discards);
        if (!pub) out.putIntArray("shoe", ints(shoe));
        List<Integer> d = new ArrayList<>(dealer);
        if (pub && !holeShown && d.size() > 1) d.set(1, BlackjackRules.HIDDEN);
        out.putIntArray("dealer", ints(d));
        out.store("dealerT", TIMES, new ArrayList<>(dealerTimes));
        out.putBoolean("hole", holeShown);
        out.putLong("revealAt", revealAt);
        ValueOutput.ValueOutputList r = out.childrenList("ready");
        for (UUID id : ready) r.addChild().store("p", UUIDUtil.CODEC, id);
        ValueOutput.ValueOutputList list = out.childrenList("seats");
        for (int i = 0; i < seats.length; i++) {
            Seat s = seats[i];
            if (!s.taken()) continue;
            ValueOutput c = list.addChild();
            c.putInt("i", i);
            c.store("p", UUIDUtil.CODEC, s.player);
            c.putString("n", s.name);
            c.putIntArray("c", s.chips.clone());   // 복사: 태그가 자리 배열을 그대로 물고 있으면 다시 읽을 때 clear() 가 지운다
            c.putLong("a", s.at);
            c.putLong("ins", s.insurance);
            c.putInt("insS", s.ins);
            c.putLong("w", s.wagered);
            ValueOutput.ValueOutputList hl = c.childrenList("h");
            for (Hand h : s.hands) {
                ValueOutput hc = hl.addChild();
                hc.putIntArray("c", ints(h.cards));
                hc.store("t", TIMES, new ArrayList<>(h.times));
                hc.putLong("s", h.stake);
                hc.putInt("f", (h.doubled ? 1 : 0) | (h.fromSplit ? 2 : 0) | (h.surrendered ? 4 : 0) | (h.done ? 8 : 0));
                hc.putLong("r", h.returned);
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        reloaded = true;
        phase = Math.max(OPEN, Math.min(RESULT, in.getIntOr("phase", OPEN)));
        deadline = in.getLongOr("deadline", -1);
        phaseEnd = in.getLongOr("phaseEnd", 0);
        nextAt = in.getLongOr("nextAt", 0);
        activeSeat = in.getIntOr("activeSeat", -1);
        activeHand = in.getIntOr("activeHand", -1);
        turnEnd = in.getLongOr("turnEnd", 0);
        dealOrder.clear();
        for (int s : in.getIntArray("order").orElse(new int[0])) if (s >= -1 && s < seats.length) dealOrder.add(s);
        dealStep = in.getIntOr("step", 0);
        history.clear();
        for (int h : in.getIntArray("history").orElse(new int[0])) history.add(h);
        insuranceAt = in.getLongOr("insAt", Long.MIN_VALUE / 4);
        settledAt = in.getLongOr("settledAt", Long.MIN_VALUE / 4);
        shuffleAt = in.getLongOr("shuffleAt", Long.MIN_VALUE / 4);
        config = new BlackjackRules.Config(in.getIntArray("rules").orElse(null));
        pending = in.getIntArray("pending").map(BlackjackRules.Config::new).orElse(null);
        int[] sh = in.getIntArray("shoe").orElse(null);
        if (sh != null) {
            shoe = new ArrayList<>(sh.length);
            for (int c : sh) if (c >= 0 && c < BlackjackRules.DECK) shoe.add(c);
            shoeLeft = shoe.size();
        } else shoeLeft = in.getIntOr("shoeLeft", 0);
        discards = in.getIntOr("discards", 0);
        dealer.clear();
        for (int c : in.getIntArray("dealer").orElse(new int[0])) dealer.add(c);
        dealerTimes.clear();
        dealerTimes.addAll(in.read("dealerT", TIMES).orElse(List.of()));
        while (dealerTimes.size() < dealer.size()) dealerTimes.add(0L);
        holeShown = in.getBooleanOr("hole", false);
        revealAt = in.getLongOr("revealAt", Long.MIN_VALUE / 4);
        ready.clear();
        for (ValueInput c : in.childrenListOrEmpty("ready")) c.read("p", UUIDUtil.CODEC).ifPresent(ready::add);
        for (Seat s : seats) s.clear();
        for (ValueInput c : in.childrenListOrEmpty("seats")) {
            int i = c.getIntOr("i", -1);
            UUID id = c.read("p", UUIDUtil.CODEC).orElse(null);
            if (i < 0 || i >= seats.length || id == null) continue;
            Seat s = seats[i];
            s.player = id;
            s.name = c.getStringOr("n", "");
            int[] chips = c.getIntArray("c").orElse(new int[0]);
            for (int t = 0; t < CasinoChips.TIERS && t < chips.length; t++) s.chips[t] = Math.max(0, chips[t]);
            s.at = c.getLongOr("a", 0);
            s.insurance = c.getLongOr("ins", 0);
            s.ins = c.getIntOr("insS", -1);
            s.wagered = c.getLongOr("w", 0);
            for (ValueInput hc : c.childrenListOrEmpty("h")) {
                Hand h = new Hand();
                int[] cards = hc.getIntArray("c").orElse(new int[0]);
                List<Long> times = hc.read("t", TIMES).orElse(List.of());
                for (int k = 0; k < cards.length; k++) h.add(cards[k], k < times.size() ? times.get(k) : 0);
                h.stake = hc.getLongOr("s", 0);
                int f = hc.getIntOr("f", 0);
                h.doubled = (f & 1) != 0;
                h.fromSplit = (f & 2) != 0;
                h.surrendered = (f & 4) != 0;
                h.done = (f & 8) != 0;
                h.returned = hc.getLongOr("r", -1);
                s.hands.add(h);
            }
        }
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    /** 클라이언트에 보내는 상태: 슈의 카드 순서와 딜러의 엎은 카드는 뺀다. */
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
