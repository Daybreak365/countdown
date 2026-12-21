package dev.newyear.countdown.casino;

import com.mojang.serialization.Codec;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * 바카라 한 판의 진행 (서버 권위).
 *
 * 열림(OPEN) — 누구나 칸(플레이어·뱅커·타이·페어)에 칩을 놓는다. 첫 칩 뒤 BET_TICKS 에 저절로, 건 사람이 모두 "딜"을 누르면 바로 돌린다.
 * → (슈가 떨어졌으면 SHUFFLE) → 돌리기(DEAL): 두 장씩 엎어서 놓는다.
 * → 펼치기(REVEAL): 플레이어 손, 뱅커 손 차례로. 그쪽에 가장 많이 건 사람이 카드를 꾹 눌러 조금씩 쪼아 보고(peel), 다 쪼면 뒤집힌다.
 *   손대지 않으면 딜러가 뒤집는다. 규칙대로 셋째 장을 돌리고 같은 식으로 편다.
 * → 결과(RESULT): 정산하고 전적에 적은 뒤 다시 열린다.
 *
 * 카드가 놓일 때는 이미 베팅이 끝났으므로 엎은 카드의 정체는 클라이언트에 보낸다(쪼는 그림에 필요하다). 슈의 남은 순서만 서버에 숨긴다.
 */
public class BaccaratBlockEntity extends CasinoTableEntity {
    public static final int OPEN = 0, SHUFFLE = 1, DEAL = 2, REVEAL = 3, RESULT = 4;
    public static final int BET_TICKS = 400, VOTE_TICKS = 20, SHUFFLE_TICKS = 46, RESULT_TICKS = 104, CLEAR_TICKS = 14;
    /** 카드 사이 간격, 슈에서 날아오는 시간, 뒤집히는 시간. */
    public static final int STEP = 6, FLY = 8, FLIP = 6;
    /** 다 쪼기까지 누르는 횟수 (꾹 누르면 4틱마다 한 번). */
    public static final int PEEL = 9;
    /** 쪼는 사람이 손대지 않으면 딜러가 뒤집을 때까지, 딜러가 바로 뒤집을 때 기다리는 시간, 다 펼친 뒤 뜸. */
    private static final int IDLE = 80, DEALER = 9, PAUSE = 14;
    /** 한 사람이 한 판에 걸 수 있는 최대 금액. */
    public static final long MAX_STAKE = 20_000;
    /** 전적판에 남기는 판 수 (새 슈를 섞으면 비운다). */
    public static final int HISTORY = 90;
    /** 버튼. */
    public static final int BTN_DEAL = 0, BTN_AGAIN = 1;
    /** 조준점이 가리키는 곳. */
    public static final int NONE = 0, ZONE = 1, BUTTON = 2, HAND = 3, SHOE = 4, RACK = 5, SNOWMAN = 6, BOARD = 7;
    private static final SecureRandom RNG = new SecureRandom();

    /** 한 사람이 한 칸에 건 칩. */
    public static final class Bet {
        public final UUID player;
        public String name;
        public final int zone;
        public final int[] chips = new int[CasinoChips.TIERS];
        /** 칩 더미가 놓인 자리 (처음 누른 곳 근처) 와 마지막으로 칩이 올라간 시각. */
        public final double x, z;
        public long at;

        Bet(UUID player, String name, int zone, double x, double z) {
            this.player = player;
            this.name = name;
            this.zone = zone;
            this.x = x;
            this.z = z;
        }

        public long value() {
            return CasinoChips.value(chips);
        }
    }

    /** 지난 판에 건 것 (버튼 하나로 그대로 다시 건다). */
    private record Again(int zone, double x, double z, long value) {}

    public int phase = OPEN;
    public final List<Bet> bets = new ArrayList<>();
    public final Set<UUID> votes = new HashSet<>();
    private final Map<UUID, List<Again>> again = new LinkedHashMap<>();
    /** 열림: 저절로 돌릴 시각 (-1 = 아직 베팅 없음). */
    public long deadline = -1;
    public long phaseEnd;
    /** 두 손의 카드 [플레이어, 뱅커], 놓이기 시작한 시각, 뒤집힌 시각 (NEVER = 엎은 채). */
    @SuppressWarnings("unchecked")
    public final List<Integer>[] cards = new List[]{new ArrayList<Integer>(), new ArrayList<Integer>()};
    public final long[][] dealtAt = new long[2][3], openAt = new long[2][3];
    /** 지금 펼치는 손과, 그 손의 카드를 쪼는 사람 (없으면 딜러가 뒤집는다). */
    public int turn;
    public final UUID[] squeezer = new UUID[2];
    public final String[] squeezerName = {"", ""};
    /** 지금 펼칠 카드를 쪼은 정도 (0 ~ PEEL) 와 마지막으로 쪼은 시각. */
    public int peel;
    public long peelAt = NEVER;
    /** 마지막으로 뒤집은 카드를 그때까지 쪼은 정도 (0 = 쪼지 않고 뒤집었다): 화면에서 접힌 데서부터 이어서 뒤집는다. */
    public int openFrom;
    /** 이 손을 펼칠 차례가 온 시각. */
    private long turnAt;
    /** 정산한 시각. */
    public long settledAt = NEVER;
    /** 전적 (오래된 것부터, BaccaratRules.record). */
    public final List<Integer> history = new ArrayList<>();
    /** 버린 카드 통에 쌓인 장수. */
    public int discards;
    /** 남은 카드 순서 (서버에만). */
    private final List<Integer> shoe = new ArrayList<>();

    public BaccaratBlockEntity(BlockPos pos, BlockState state) {
        super(Casino.BACCARAT.type, pos, state);
        for (long[] t : openAt) Arrays.fill(t, NEVER);
    }

    // ------------------------------------------------------------------ 상태 읽기 (서버·클라이언트 공용)

    public long stakeOf(UUID id) {
        long v = 0;
        for (Bet b : bets) if (b.player.equals(id)) v += b.value();
        return v;
    }

    public long stakeOf(UUID id, int zone) {
        Bet b = betOf(id, zone);
        return b == null ? 0 : b.value();
    }

    public Bet betOf(UUID id, int zone) {
        for (Bet b : bets) if (b.zone == zone && b.player.equals(id)) return b;
        return null;
    }

    /** 건 사람들 (처음 건 순서). */
    public Set<UUID> bettors() {
        Set<UUID> s = new LinkedHashSet<>();
        for (Bet b : bets) s.add(b.player);
        return s;
    }

    public int voted() {
        int n = 0;
        for (UUID id : bettors()) if (votes.contains(id)) n++;
        return n;
    }

    /** 지난 판에 건 금액의 합 (다시 걸 것이 없으면 0). */
    public long againValue(UUID id) {
        long v = 0;
        for (Again a : again.getOrDefault(id, List.of())) v += a.value;
        return v;
    }

    /** side 손에서 아직 엎어져 있는 첫 카드 (없으면 -1). */
    public int closed(int side) {
        for (int k = 0; k < cards[side].size(); k++) if (openAt[side][k] == NEVER) return k;
        return -1;
    }

    /** 지금 꾹 눌러 쪼아 볼 수 있는 카드 (펼치는 손의 첫 엎은 카드, 없으면 -1). */
    public int peeling() {
        return phase == REVEAL && squeezer[turn] != null ? closed(turn) : -1;
    }

    /** 이미 펼친 카드만 (화면에 합을 보여 줄 때). */
    public List<Integer> shown(int side, double time) {
        List<Integer> out = new ArrayList<>();
        for (int k = 0; k < cards[side].size(); k++) if (openAt[side][k] != NEVER && time >= openAt[side][k] + FLIP / 2.0) out.add(cards[side].get(k));
        return out;
    }

    @Override
    public boolean holding() {
        return phase == REVEAL;
    }

    /** hit 이 가리키는 곳 {종류, 칸·버튼·손} (로컬 좌표). 서버와 클라이언트가 함께 쓴다. */
    public int[] zone(Vec3 h) {
        if (BaccaratTable.onBoard(h.x, h.y, h.z)) return new int[]{BOARD, 0};
        if (BlackjackTable.onSnowman(h.x, h.y, h.z)) return new int[]{SNOWMAN, 0};
        if (BlackjackTable.onRack(h.x, h.y, h.z)) return new int[]{RACK, 0};
        if (BlackjackTable.onShoe(h.x, h.y, h.z)) return new int[]{SHOE, 0};
        int b = phase == OPEN ? BaccaratTable.buttonAt(h.x, h.y, h.z) : -1;
        if (b >= 0) return new int[]{BUTTON, b};
        int s = BaccaratTable.handAt(h.x, h.y, h.z);
        if (s >= 0) return new int[]{HAND, s};
        int z = BaccaratTable.zoneAt(h.x, h.y, h.z);
        return z >= 0 ? new int[]{ZONE, z} : new int[]{NONE, 0};
    }

    // ------------------------------------------------------------------ 상호작용 (서버)

    @Override
    public void use(ServerPlayer p, ItemStack chip, Vec3 hit) {
        Vec3 l = local(hit);
        int[] z = zone(l);
        long now = level.getGameTime();
        boolean again = repeated(p, now, z[0] * 10L + z[1]);
        switch (z[0]) {
            case ZONE -> {
                if (phase == REVEAL && p.getUUID().equals(squeezer[turn])) return;   // 쪼다가 손이 미끄러진 것
                if (p.isSecondaryUseActive()) {
                    if (!again) withdraw(p, z[1], hit);
                } else if (Casino.tierOf(chip) >= 0) placeBet(p, chip, z[1], l, hit);
                else if (!again) p.sendOverlayMessage(Component.translatable(phase == OPEN ? "casino.newyearcountdown.baccarat.need_chip" : "casino.newyearcountdown.closed"));
            }
            case HAND -> squeeze(p, z[1], again, now);
            case BUTTON -> {
                if (again) return;
                if (z[1] == BTN_AGAIN) betAgain(p, hit);
                else if (p.isSecondaryUseActive()) withdraw(p, -1, hit);
                else vote(p, now);
            }
            case SHOE -> {
                if (!again) vote(p, now);
            }
            case RACK -> {
                if (!again) ChipExchangeMenu.open(p, getBlockPos());
            }
            case SNOWMAN, BOARD -> {
                if (!again) sendRules(p);
            }
            default -> {
            }
        }
    }

    public void sendRules(ServerPlayer p) {
        p.sendSystemMessage(Component.translatable("casino.newyearcountdown.baccarat.rules.title").withStyle(ChatFormatting.GOLD));
        for (int i = 1; i <= 6; i++) {
            p.sendSystemMessage(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.translatable("casino.newyearcountdown.baccarat.rules." + i).withStyle(ChatFormatting.WHITE)));
        }
    }

    public static Component zoneName(int zone) {
        return Component.translatable("casino.newyearcountdown.baccarat.zone." + BaccaratRules.ZONE_IDS[zone]);
    }

    private void placeBet(ServerPlayer p, ItemStack chip, int zone, Vec3 l, Vec3 hit) {
        if (phase != OPEN) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.closed"));
            return;
        }
        int tier = Casino.tierOf(chip);
        if (stakeOf(p.getUUID()) + CasinoChips.VALUES[tier] > MAX_STAKE) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.limit", CasinoChips.format(MAX_STAKE)));
            return;
        }
        chip.consume(1, p);
        Bet b = bet(p, zone, l.x, l.z);
        b.chips[tier]++;
        opened(p, b, hit);
    }

    private Bet bet(ServerPlayer p, int zone, double x, double z) {
        Bet b = betOf(p.getUUID(), zone);
        if (b == null) {
            List<double[]> taken = new ArrayList<>();
            for (Bet o : bets) if (o.zone == zone) taken.add(new double[]{o.x, o.z});
            double[] at = BaccaratTable.stackSpot(zone, x, z, taken);
            bets.add(b = new Bet(p.getUUID(), p.getGameProfile().name(), zone, at[0], at[1]));
        }
        b.name = p.getGameProfile().name();
        return b;
    }

    /** 칩이 올라간 뒤: 시작 시각을 세고, 더 걸었으면 "딜"을 다시 눌러야 한다. */
    private void opened(ServerPlayer p, Bet b, Vec3 hit) {
        long now = level.getGameTime();
        b.at = now;
        if (deadline < 0) deadline = now + BET_TICKS;
        votes.remove(p.getUUID());
        playAt(hit, Casino.CHIP, 0.8f, 0.9f + level.getRandom().nextFloat() * 0.3f);
        sync();
    }

    private void betAgain(ServerPlayer p, Vec3 hit) {
        List<Again> last = again.get(p.getUUID());
        if (last == null || stakeOf(p.getUUID()) > 0) return;
        long need = againValue(p.getUUID());
        if (!CasinoBank.pay(p, need)) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.baccarat.cant_afford", CasinoChips.format(need)));
            return;
        }
        Bet b = null;
        for (Again a : last) {
            b = bet(p, a.zone, a.x, a.z);
            int[] c = CasinoChips.breakdown(a.value);
            for (int t = 0; t < c.length; t++) b.chips[t] += c[t];
            b.at = level.getGameTime();
        }
        if (b != null) opened(p, b, hit);
    }

    /** 내 칩 되찾기 (zone < 0 이면 모두). */
    private void withdraw(ServerPlayer p, int zone, Vec3 hit) {
        if (phase != OPEN) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.closed"));
            return;
        }
        long back = 0;
        for (int i = bets.size() - 1; i >= 0; i--) {
            Bet b = bets.get(i);
            if (!b.player.equals(p.getUUID()) || zone >= 0 && b.zone != zone) continue;
            back += b.value();
            bets.remove(i);
        }
        if (back <= 0) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.nothing_here"));
            return;
        }
        CasinoBank.giveValue(p, back);
        votes.remove(p.getUUID());
        if (bets.isEmpty()) deadline = -1;
        p.sendOverlayMessage(Component.translatable(zone < 0 ? "casino.newyearcountdown.withdrew_all" : "casino.newyearcountdown.withdrew", CasinoChips.format(back)));
        playAt(hit, Casino.CHIP, 0.7f, 0.8f);
        sync();
    }

    /** "딜": 건 사람이 모두 누르면 곧 돌린다. */
    private void vote(ServerPlayer p, long now) {
        if (phase != OPEN) return;
        if (stakeOf(p.getUUID()) <= 0) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.baccarat.bet_first"));
            return;
        }
        if (!votes.add(p.getUUID())) return;
        if (voted() >= bettors().size()) deadline = Math.min(deadline, now + VOTE_TICKS);
        playAt(world(0, BaccaratTable.TOP, BaccaratTable.CARD_Z), SoundEvents.UI_BUTTON_CLICK.value(), 0.35f, 1.4f);
        sync();
    }

    /** 카드 쪼기: 꾹 누르고 있으면 조금씩, 웅크리고 누르면 바로 뒤집는다. */
    private void squeeze(ServerPlayer p, int side, boolean again, long now) {
        if (phase == OPEN || phase == RESULT) return;
        int k = peeling();
        if (k < 0 || side != turn || !p.getUUID().equals(squeezer[turn])) {
            if (!again && phase == REVEAL && squeezer[turn] != null && !p.getUUID().equals(squeezer[turn]))
                p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.baccarat.not_yours", squeezerName[turn]));
            return;
        }
        if (now < dealtAt[side][k] + FLY) return;
        // 한 장을 다 쪼고도 계속 누르고 있으면 잠깐 쉬었다가 다음 장으로 넘어간다
        if (again && peel == 0 && lastOpen(side) > now - 12) return;
        if (p.isSecondaryUseActive()) {
            open(side, k, now);
            return;
        }
        peel++;
        peelAt = now;
        double[] c = BaccaratTable.cardPos(side, k);
        if (peel >= PEEL) open(side, k, now);
        else {
            if (peel % 2 == 1) playAt(world(c[0], BaccaratTable.TOP + 0.05, c[1]), Casino.CARD_SQUEEZE, 0.6f, 0.9f + peel * 0.03f);
            sync();
        }
    }

    private long lastOpen(int side) {
        long t = NEVER;
        for (long o : openAt[side]) t = Math.max(t, o);
        return t;
    }

    private void open(int side, int k, long now) {
        openAt[side][k] = now;
        openFrom = peel;
        peel = 0;
        peelAt = now;
        double[] c = BaccaratTable.cardPos(side, k);
        playAt(world(c[0], BaccaratTable.TOP + 0.05, c[1]), Casino.CARD_FLIP, 0.9f, 0.95f + level.getRandom().nextFloat() * 0.1f);
        sync();
    }

    // ------------------------------------------------------------------ 진행

    @Override
    protected void tick(ServerLevel sl, long now) {
        switch (phase) {
            case OPEN -> {
                if (deadline < 0) return;
                if (bets.isEmpty()) {
                    deadline = -1;
                    sync();
                    return;
                }
                long left = deadline - now;
                if (left == 60 || left == 40 || left == 20) playAt(world(0, BaccaratTable.TOP, 0), SoundEvents.NOTE_BLOCK_HAT.value(), 0.6f, 1.6f);
                if (left > 0) return;
                if (shoe.size() < BaccaratRules.CUT) {
                    shoe.clear();
                    shoe.addAll(BlackjackRules.shuffled(BaccaratRules.DECKS, List.of(), RNG));
                    history.clear();
                    discards = 0;
                    phase = SHUFFLE;
                    phaseEnd = now + SHUFFLE_TICKS;
                    playAt(world(0, BaccaratTable.TOP + 0.1, BaccaratTable.CARD_Z), Casino.CARD_SHUFFLE, 0.9f, 1.0f);
                    sync();
                } else deal(now);
            }
            case SHUFFLE -> {
                if (now >= phaseEnd) deal(now);
            }
            case DEAL -> {
                for (int i = 1; i < 4; i++) if (now == phaseEnd - FLY - PAUSE / 2 - (3 - i) * STEP) dealSound();
                if (now >= phaseEnd) {
                    phase = REVEAL;
                    startTurn(BaccaratRules.PLAYER, now);
                    sync();
                }
            }
            case REVEAL -> reveal(now);
            default -> {
                if (now >= phaseEnd) reopen();
            }
        }
    }

    private void dealSound() {
        playAt(world(BaccaratTable.MOUTH_X, BaccaratTable.MOUTH_Y, BaccaratTable.MOUTH_Z), Casino.CARD_DEAL, 0.8f, 0.95f + level.getRandom().nextFloat() * 0.1f);
    }

    private void draw(int side, long at) {
        int k = cards[side].size();
        cards[side].add(shoe.remove(shoe.size() - 1));
        dealtAt[side][k] = at;
        openAt[side][k] = NEVER;
    }

    private void deal(long now) {
        phase = DEAL;
        deadline = -1;
        votes.clear();
        again.keySet().removeAll(bettors());
        for (Bet b : bets) again.computeIfAbsent(b.player, k -> new ArrayList<>()).add(new Again(b.zone, b.x, b.z, b.value()));
        while (again.size() > 24) again.remove(again.keySet().iterator().next());
        for (List<Integer> c : cards) c.clear();
        for (int i = 0; i < 4; i++) draw(i % 2, now + (long) i * STEP);
        phaseEnd = now + 3 * STEP + FLY + PAUSE / 2;
        dealSound();
        // 손마다 그쪽에 가장 많이 건 사람이 카드를 쪼아 본다
        for (int s = 0; s < 2; s++) {
            squeezer[s] = null;
            squeezerName[s] = "";
            long best = 0;
            for (Bet b : bets) {
                if (b.zone != s || b.value() <= best || !present(b.player)) continue;
                best = b.value();
                squeezer[s] = b.player;
                squeezerName[s] = b.name;
            }
        }
        for (UUID id : bettors()) {
            ServerPlayer p = player(id);
            if (p != null) p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.baccarat.no_more"));
        }
        sync();
    }

    private void startTurn(int side, long now) {
        turn = side;
        turnAt = now;
        peel = 0;
        peelAt = now;
        if (squeezer[side] != null && !present(squeezer[side])) squeezer[side] = null;
        ServerPlayer p = player(squeezer[side]);
        if (p != null) notify(p, SoundEvents.NOTE_BLOCK_PLING.value(), 0.45f, 1.5f);
    }

    private void reveal(long now) {
        int k = closed(turn);
        if (k >= 0) {
            boolean dealer = squeezer[turn] == null;
            long since = Math.max(Math.max(turnAt, peelAt), dealtAt[turn][k] + FLY);
            if (now >= since + (dealer ? DEALER : IDLE)) {
                if (!dealer) squeezer[turn] = null;   // 손을 놓았다: 나머지는 딜러가 편다
                open(turn, k, now);
            }
            return;
        }
        if (now < lastOpen(turn) + FLIP + PAUSE) return;
        if (turn == BaccaratRules.PLAYER && closed(BaccaratRules.BANKER) >= 0) {
            startTurn(BaccaratRules.BANKER, now);
            sync();
            return;
        }
        int next = BaccaratRules.next(cards[0], cards[1]);
        if (next < 0) {
            finish(now);
            return;
        }
        draw(next, now);
        dealSound();
        startTurn(next, now);
        sync();
    }

    private void finish(long now) {
        phase = RESULT;
        phaseEnd = now + RESULT_TICKS;
        settledAt = now;
        int rec = BaccaratRules.record(cards[0], cards[1]);
        history.add(rec);
        while (history.size() > HISTORY) history.remove(0);
        discards += cards[0].size() + cards[1].size();
        Component text = resultText();
        for (UUID id : bettors()) {
            long staked = 0, back = 0;
            String name = "";
            for (Bet b : bets) {
                if (!b.player.equals(id)) continue;
                name = b.name;
                staked += b.value();
                back += BaccaratRules.returned(b.zone, b.value(), cards[0], cards[1]);
            }
            settle(id, name, staked, back, text);
        }
        if (level instanceof ServerLevel sl) {
            double x = BaccaratRules.recordWinner(rec) == BaccaratRules.TIE ? 0 : (BaccaratRules.recordWinner(rec) == BaccaratRules.PLAYER ? -1 : 1) * 0.55;
            Vec3 c = world(x, BaccaratTable.TOP + 0.25, BaccaratTable.CARD_Z);
            sl.sendParticles(ParticleTypes.SNOWFLAKE, c.x, c.y, c.z, 12, 0.3, 0.1, 0.2, 0.01);
        }
        playAt(world(0, BaccaratTable.TOP + 0.3, BaccaratTable.CARD_Z), SoundEvents.NOTE_BLOCK_CHIME.value(), 0.7f, 1.0f);
        sync();
    }

    /** "플레이어 7 : 4 뱅커 — 플레이어 승" 꼴의 결과 (채팅 줄의 앞부분). */
    private Component resultText() {
        int p = BaccaratRules.total(cards[0]), b = BaccaratRules.total(cards[1]), w = BaccaratRules.winner(cards[0], cards[1]);
        return Component.translatable("casino.newyearcountdown.baccarat.result." + BaccaratRules.ZONE_IDS[w], p, b);
    }

    private void reopen() {
        bets.clear();
        for (List<Integer> c : cards) c.clear();
        for (long[] t : openAt) Arrays.fill(t, NEVER);
        squeezer[0] = squeezer[1] = null;
        phase = OPEN;
        deadline = -1;
        sync();
    }

    @Override
    public void refundAll() {
        if (!(level instanceof ServerLevel sl)) return;
        if (phase != RESULT) for (Bet b : bets) CasinoBank.credit(sl.getServer(), b.player, b.name, b.value());
        bets.clear();
        votes.clear();
        deadline = -1;
        phase = OPEN;
        for (List<Integer> c : cards) c.clear();
    }

    // ------------------------------------------------------------------ 저장·동기화

    private static final Codec<List<Long>> TIMES = Codec.LONG.listOf();

    private static int[] ints(List<Integer> l) {
        return l.stream().mapToInt(Integer::intValue).toArray();
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("phase", phase);
        out.putLong("deadline", deadline);
        out.putLong("phaseEnd", phaseEnd);
        out.putInt("turn", turn);
        out.putInt("peel", peel);
        out.putInt("openFrom", openFrom);
        out.putLong("peelAt", peelAt);
        out.putLong("turnAt", turnAt);
        out.putLong("settledAt", settledAt);
        out.putInt("discards", discards);
        out.putIntArray("history", ints(history));
        out.putIntArray("shoe", ints(shoe));
        for (int s = 0; s < 2; s++) {
            out.putIntArray("cards" + s, ints(cards[s]));
            out.store("dealt" + s, TIMES, Arrays.stream(dealtAt[s]).boxed().toList());
            out.store("open" + s, TIMES, Arrays.stream(openAt[s]).boxed().toList());
            if (squeezer[s] != null) {
                out.store("squeezer" + s, UUIDUtil.CODEC, squeezer[s]);
                out.putString("squeezerName" + s, squeezerName[s]);
            }
        }
        ValueOutput.TypedOutputList<UUID> v = out.list("votes", UUIDUtil.CODEC);
        for (UUID id : votes) v.add(id);
        ValueOutput.ValueOutputList list = out.childrenList("bets");
        for (Bet b : bets) {
            ValueOutput c = list.addChild();
            c.store("p", UUIDUtil.CODEC, b.player);
            c.putString("n", b.name);
            c.putInt("s", b.zone);
            c.putIntArray("c", b.chips.clone());
            c.putDouble("x", b.x);
            c.putDouble("z", b.z);
            c.putLong("a", b.at);
        }
        ValueOutput.ValueOutputList last = out.childrenList("again");
        for (Map.Entry<UUID, List<Again>> e : again.entrySet()) {
            for (Again a : e.getValue()) {
                ValueOutput c = last.addChild();
                c.store("p", UUIDUtil.CODEC, e.getKey());
                c.putInt("s", a.zone);
                c.putDouble("x", a.x);
                c.putDouble("z", a.z);
                c.putLong("v", a.value);
            }
        }
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        phase = Math.max(OPEN, Math.min(RESULT, in.getIntOr("phase", OPEN)));
        deadline = in.getLongOr("deadline", -1);
        phaseEnd = in.getLongOr("phaseEnd", 0);
        turn = in.getIntOr("turn", 0) == 1 ? 1 : 0;
        peel = Math.max(0, Math.min(PEEL, in.getIntOr("peel", 0)));
        openFrom = Math.max(0, Math.min(PEEL, in.getIntOr("openFrom", 0)));
        peelAt = in.getLongOr("peelAt", NEVER);
        turnAt = in.getLongOr("turnAt", 0);
        settledAt = in.getLongOr("settledAt", NEVER);
        discards = Math.max(0, in.getIntOr("discards", 0));
        history.clear();
        for (int h : in.getIntArray("history").orElse(new int[0])) history.add(h);
        shoe.clear();
        for (int c : in.getIntArray("shoe").orElse(new int[0])) if (c >= 0 && c < BlackjackRules.DECK) shoe.add(c);
        for (int s = 0; s < 2; s++) {
            cards[s].clear();
            for (int c : in.getIntArray("cards" + s).orElse(new int[0])) if (c >= 0 && c < BlackjackRules.DECK && cards[s].size() < 3) cards[s].add(c);
            List<Long> d = in.read("dealt" + s, TIMES).orElse(List.of()), o = in.read("open" + s, TIMES).orElse(List.of());
            for (int k = 0; k < 3; k++) {
                dealtAt[s][k] = k < d.size() ? d.get(k) : 0;
                openAt[s][k] = k < o.size() ? o.get(k) : NEVER;
            }
            squeezer[s] = in.read("squeezer" + s, UUIDUtil.CODEC).orElse(null);
            squeezerName[s] = in.getStringOr("squeezerName" + s, "");
        }
        votes.clear();
        for (UUID id : in.listOrEmpty("votes", UUIDUtil.CODEC)) votes.add(id);
        bets.clear();
        for (ValueInput c : in.childrenListOrEmpty("bets")) {
            UUID id = c.read("p", UUIDUtil.CODEC).orElse(null);
            int zone = c.getIntOr("s", -1);
            if (id == null || zone < 0 || zone >= BaccaratRules.ZONES) continue;
            Bet b = new Bet(id, c.getStringOr("n", ""), zone, c.getDoubleOr("x", 0), c.getDoubleOr("z", 0));
            int[] chips = c.getIntArray("c").orElse(new int[0]);
            for (int t = 0; t < CasinoChips.TIERS && t < chips.length; t++) b.chips[t] = Math.max(0, chips[t]);
            b.at = c.getLongOr("a", 0);
            if (b.value() > 0) bets.add(b);
        }
        again.clear();
        for (ValueInput c : in.childrenListOrEmpty("again")) {
            UUID id = c.read("p", UUIDUtil.CODEC).orElse(null);
            int zone = c.getIntOr("s", -1);
            long v = c.getLongOr("v", 0);
            if (id == null || zone < 0 || zone >= BaccaratRules.ZONES || v <= 0) continue;
            again.computeIfAbsent(id, k -> new ArrayList<>()).add(new Again(zone, c.getDoubleOr("x", 0), c.getDoubleOr("z", 0), v));
        }
        // 카드 없이 판이 진행 중일 수는 없다 (망가진 저장)
        if ((phase == DEAL || phase == REVEAL || phase == RESULT) && (cards[0].size() < 2 || cards[1].size() < 2)) phase = OPEN;
    }

    /** 클라이언트로는 슈의 남은 순서를 보내지 않는다. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        CompoundTag tag = super.getUpdateTag(lookup);
        tag.remove("shoe");
        return tag;
    }
}
