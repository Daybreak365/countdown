package dev.newyear.countdown.casino;

import com.mojang.serialization.Codec;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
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
 * → 펼치기(REVEAL): 플레이어 손, 뱅커 손 차례로 딜러가 한 장씩 뒤집는다. 규칙대로 셋째 장을 돌리고 같은 식으로 편다.
 * → 결과(RESULT): 정산하고 전적에 적은 뒤 다시 열린다.
 *
 * 엎은 카드의 정체는 뒤집을 때까지 클라이언트에 보내지 않는다. 슈의 남은 순서도 서버에만 있다.
 */
public class BaccaratBlockEntity extends ZoneTableEntity {
    public static final int OPEN = 0, SHUFFLE = 1, DEAL = 2, REVEAL = 3, RESULT = 4;
    public static final int SHUFFLE_TICKS = 46, RESULT_TICKS = 104, CLEAR_TICKS = 14;
    /** 카드 사이 간격, 슈에서 날아오는 시간, 뒤집히는 시간. */
    public static final int STEP = 6, FLY = 8, FLIP = 6;
    /** 딜러가 뒤집기 전에 기다리는 시간, 다 펼친 뒤 뜸. */
    private static final int DEALER = 9, PAUSE = 14;
    /** 전적판에 남기는 판 수 (새 슈를 섞으면 비운다). */
    public static final int HISTORY = 90;
    /** 버튼. */
    public static final int BTN_DEAL = 0, BTN_AGAIN = 1;
    /** 조준점이 가리키는 곳. */
    public static final int NONE = 0, ZONE = 1, BUTTON = 2, HAND = 3, SHOE = 4, RACK = 5, SNOWMAN = 6, BOARD = 7;
    private static final SecureRandom RNG = new SecureRandom();

    public int phase = OPEN;
    public long phaseEnd;
    /** 두 손의 카드 [플레이어, 뱅커], 놓이기 시작한 시각, 뒤집힌 시각 (NEVER = 엎은 채). */
    @SuppressWarnings("unchecked")
    public final List<Integer>[] cards = new List[]{new ArrayList<Integer>(), new ArrayList<Integer>()};
    public final long[][] dealtAt = new long[2][3], openAt = new long[2][3];
    /** 지금 펼치는 손. */
    public int turn;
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

    @Override
    public String key() {
        return "baccarat";
    }

    @Override
    public int zones() {
        return BaccaratRules.ZONES;
    }

    @Override
    public boolean open() {
        return phase == OPEN;
    }

    @Override
    public boolean settled() {
        return phase == RESULT;
    }

    @Override
    protected double[] spot(int zone, double x, double z, List<double[]> taken) {
        return BaccaratTable.stackSpot(zone, x, z, taken);
    }

    /** side 손에서 아직 엎어져 있는 첫 카드 (없으면 -1). */
    public int closed(int side) {
        for (int k = 0; k < cards[side].size(); k++) if (openAt[side][k] == NEVER) return k;
        return -1;
    }

    /** 이미 펼친 카드만 (화면에 합을 보여 줄 때). */
    public List<Integer> shown(int side, double time) {
        List<Integer> out = new ArrayList<>();
        for (int k = 0; k < cards[side].size(); k++) if (openAt[side][k] != NEVER && time >= openAt[side][k] + FLIP / 2.0) out.add(cards[side].get(k));
        return out;
    }

    @Override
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
            case ZONE -> useZone(p, chip, z[1], l, hit, again);
            case BUTTON -> {
                if (again) return;
                if (z[1] == BTN_AGAIN) betAgain(p, hit);
                else if (p.isSecondaryUseActive()) withdraw(p, -1, hit);
                else vote(p, buttonAt());
            }
            case SHOE -> {
                if (!again) vote(p, buttonAt());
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

    private Vec3 buttonAt() {
        return world(0, BaccaratTable.TOP, BaccaratTable.CARD_Z);
    }

    @Override
    protected int ruleLines() {
        return 5;
    }

    @Override
    public Component zoneName(int zone) {
        return name(zone);
    }

    public static Component name(int zone) {
        return Component.translatable("casino.newyearcountdown.baccarat.zone." + BaccaratRules.ZONE_IDS[zone]);
    }

    private long lastOpen(int side) {
        long t = NEVER;
        for (long o : openAt[side]) t = Math.max(t, o);
        return t;
    }

    private void open(int side, int k, long now) {
        openAt[side][k] = now;
        double[] c = BaccaratTable.cardPos(side, k);
        playAt(world(c[0], BaccaratTable.TOP + 0.05, c[1]), Casino.CARD_FLIP, 0.9f, 0.95f + level.getRandom().nextFloat() * 0.1f);
        sync();
    }

    // ------------------------------------------------------------------ 진행

    @Override
    protected void tick(ServerLevel sl, long now) {
        switch (phase) {
            case OPEN -> {
                if (!due(now, world(0, BaccaratTable.TOP, 0))) return;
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
        closeBets();
        for (List<Integer> c : cards) c.clear();
        for (int i = 0; i < 4; i++) draw(i % 2, now + (long) i * STEP);
        phaseEnd = now + 3 * STEP + FLY + PAUSE / 2;
        dealSound();
        sync();
    }

    private void startTurn(int side, long now) {
        turn = side;
        turnAt = now;
    }

    private void reveal(long now) {
        int k = closed(turn);
        if (k >= 0) {
            if (now >= Math.max(turnAt, dealtAt[turn][k] + FLY) + DEALER && now >= lastOpen(turn) + DEALER) open(turn, k, now);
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
        for (Bet b : bets) b.back = BaccaratRules.returned(b.zone, b.value(), cards[0], cards[1]);
        settleBets(resultText());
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
        phase = OPEN;
        deadline = -1;
        sync();
    }

    @Override
    protected void onRefund() {
        phase = OPEN;
        for (List<Integer> c : cards) c.clear();
    }

    // ------------------------------------------------------------------ 저장·동기화

    private static final Codec<List<Long>> TIMES = Codec.LONG.listOf();

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("phase", phase);
        out.putLong("phaseEnd", phaseEnd);
        out.putInt("turn", turn);
        out.putLong("turnAt", turnAt);
        out.putLong("settledAt", settledAt);
        out.putInt("discards", discards);
        out.putIntArray("history", ints(history));
        out.putIntArray("shoe", ints(shoe));
        for (int s = 0; s < 2; s++) {
            out.putIntArray("cards" + s, ints(cards[s]));
            out.store("dealt" + s, TIMES, Arrays.stream(dealtAt[s]).boxed().toList());
            out.store("open" + s, TIMES, Arrays.stream(openAt[s]).boxed().toList());
        }
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        phase = Math.max(OPEN, Math.min(RESULT, in.getIntOr("phase", OPEN)));
        phaseEnd = in.getLongOr("phaseEnd", 0);
        turn = in.getIntOr("turn", 0) == 1 ? 1 : 0;
        turnAt = in.getLongOr("turnAt", 0);
        settledAt = in.getLongOr("settledAt", NEVER);
        discards = Math.max(0, in.getIntOr("discards", 0));
        history.clear();
        for (int h : in.getIntArray("history").orElse(new int[0])) history.add(h);
        shoe.clear();
        for (int c : in.getIntArray("shoe").orElse(new int[0])) if (c >= 0 && c < BlackjackRules.DECK) shoe.add(c);
        for (int s = 0; s < 2; s++) {
            cards[s].clear();
            for (int c : in.getIntArray("cards" + s).orElse(new int[0])) if (c >= BlackjackRules.HIDDEN && c < BlackjackRules.DECK && cards[s].size() < 3) cards[s].add(c);
            List<Long> d = in.read("dealt" + s, TIMES).orElse(List.of()), o = in.read("open" + s, TIMES).orElse(List.of());
            for (int k = 0; k < 3; k++) {
                dealtAt[s][k] = k < d.size() ? d.get(k) : 0;
                openAt[s][k] = k < o.size() ? o.get(k) : NEVER;
            }
        }
        // 카드 없이 판이 진행 중일 수는 없다 (망가진 저장)
        if ((phase == DEAL || phase == REVEAL || phase == RESULT) && (cards[0].size() < 2 || cards[1].size() < 2)) phase = OPEN;
    }

    /** 클라이언트로는 슈의 남은 순서와 아직 엎은 카드를 보내지 않는다. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        CompoundTag tag = super.getUpdateTag(lookup);
        tag.remove("shoe");
        for (int s = 0; s < 2; s++) {
            int[] shown = ints(cards[s]);
            for (int k = 0; k < shown.length; k++) if (openAt[s][k] == NEVER) shown[k] = BlackjackRules.HIDDEN;
            tag.putIntArray("cards" + s, shown);
        }
        return tag;
    }
}
