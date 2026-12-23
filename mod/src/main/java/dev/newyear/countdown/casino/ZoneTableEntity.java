package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * 자리 없이 몇 명이든 둘러서서 같은 칸에 거는 테이블(바카라·다이사이·크랩스)의 공통 부분:
 * 칸에 놓은 칩 더미, 되찾기, 지난 판 그대로 걸기, "시작" 투표와 저절로 시작하는 시각, 돌려주기와 저장.
 * 무엇이 이기는지와 판의 진행은 각 게임이 갖는다.
 */
public abstract class ZoneTableEntity extends CasinoTableEntity {
    /** 첫 칩 뒤 저절로 시작할 때까지, 모두 "시작"을 누른 뒤 시작할 때까지. */
    public static final int BET_TICKS = 400, VOTE_TICKS = 20;
    /** 한 사람이 한 판에 걸 수 있는 최대 금액. */
    public static final long MAX_STAKE = 20_000;
    private static final String K = "casino.newyearcountdown.";

    /** 한 사람이 한 칸에 건 칩. */
    public static final class Bet {
        public final UUID player;
        public String name;
        public final int zone;
        public final int[] chips = new int[CasinoChips.TIERS];
        /** 칩 더미가 놓인 자리 (처음 누른 곳 근처) 와 마지막으로 칩이 올라간 시각. */
        public final double x, z;
        public long at;
        /** 결과: 돌려받는 칩 (건 것 포함, 0 = 잃음), -1 = 아직 가려지지 않음. */
        public long back = -1;
        /** 땄지만 건 칩은 그 자리에 남는다 (크랩스의 숫자 칸). */
        public boolean stay;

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

        /** 이미 정산되어 테이블을 떠난 칩인지 (돌려줄 것이 없다). */
        boolean gone() {
            return back >= 0 && !stay;
        }
    }

    /** 지난 판에 건 것 (버튼 하나로 그대로 다시 건다). */
    private record Again(int zone, double x, double z, long value) {}

    public final List<Bet> bets = new ArrayList<>();
    public final Set<UUID> votes = new HashSet<>();
    private final Map<UUID, List<Again>> again = new LinkedHashMap<>();
    /** 저절로 시작할 시각 (-1 = 아직 베팅 없음). */
    public long deadline = -1;

    protected ZoneTableEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    // ------------------------------------------------------------------ 게임마다 다른 것

    /** 언어 키에 쓰는 이름 (baccarat · sicbo · craps · crash). */
    public abstract String key();

    public abstract int zones();

    /** 지금 칩을 놓고 되찾을 수 있는 때인지. */
    public abstract boolean open();

    /** 결과를 보여 주는 중인지. */
    public abstract boolean settled();

    public abstract Component zoneName(int zone);

    /** 화면 안내에 붙이는 배수 (없으면 빈 글). */
    public String mult(int zone) {
        return "";
    }

    /** hit 이 가리키는 곳 {종류, 칸·버튼} (로컬 좌표). 서버와 클라이언트가 함께 쓴다. */
    public abstract int[] zone(Vec3 h);

    /** 칸 안에서 새 칩 더미가 놓일 자리 (taken = 이미 있는 더미들). */
    protected abstract double[] spot(int zone, double x, double z, List<double[]> taken);

    /** 이 칸에 지금 걸 수 있는지 / 이 칸의 칩을 지금 되찾을 수 있는지. */
    public boolean canBet(int zone) {
        return open();
    }

    public boolean canTake(int zone) {
        return open();
    }

    /** 첫 칩 뒤 저절로 시작할 때까지. */
    protected int betTicks() {
        return BET_TICKS;
    }

    /** 규칙 설명의 줄 수. */
    protected int ruleLines() {
        return 6;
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

    // ------------------------------------------------------------------ 상호작용 (서버)

    public void sendRules(ServerPlayer p) {
        p.sendSystemMessage(Component.translatable(K + key() + ".rules.title").withStyle(ChatFormatting.GOLD));
        for (int i = 1; i <= ruleLines(); i++) {
            p.sendSystemMessage(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.translatable(K + key() + ".rules." + i).withStyle(ChatFormatting.WHITE)));
        }
    }

    /** 칸을 눌렀다: 웅크리면 되찾고, 칩을 들었으면 건다. l = 로컬 좌표, held = 누르고 있어 되풀이된 것. */
    protected void useZone(ServerPlayer p, ItemStack chip, int zone, Vec3 l, Vec3 hit, boolean held) {
        if (p.isSecondaryUseActive()) {
            if (!held) withdraw(p, zone, hit);
        } else if (Casino.tierOf(chip) >= 0) placeBet(p, chip, zone, l, hit);
        else if (!held) p.sendOverlayMessage(Component.translatable(canBet(zone) ? K + "zone.need_chip" : K + "closed"));
    }

    private void placeBet(ServerPlayer p, ItemStack chip, int zone, Vec3 l, Vec3 hit) {
        if (!canBet(zone)) {
            p.sendOverlayMessage(Component.translatable(K + "closed"));
            return;
        }
        int tier = Casino.tierOf(chip);
        if (stakeOf(p.getUUID()) + CasinoChips.VALUES[tier] > maxStake()) {
            p.sendOverlayMessage(Component.translatable(K + "limit", CasinoChips.format(maxStake())));
            return;
        }
        chip.consume(1, p);
        Bet b = bet(p, zone, l.x, l.z);
        b.chips[tier]++;
        placed(p, b, hit);
    }

    private Bet bet(ServerPlayer p, int zone, double x, double z) {
        Bet b = betOf(p.getUUID(), zone);
        if (b == null) {
            List<double[]> taken = new ArrayList<>();
            for (Bet o : bets) if (o.zone == zone) taken.add(new double[]{o.x, o.z});
            double[] at = spot(zone, x, z, taken);
            bets.add(b = new Bet(p.getUUID(), p.getGameProfile().name(), zone, at[0], at[1]));
        }
        b.name = p.getGameProfile().name();
        return b;
    }

    /** 칩이 올라간 뒤: 시작 시각을 세고, 더 걸었으면 "시작"을 다시 눌러야 한다. */
    private void placed(ServerPlayer p, Bet b, Vec3 hit) {
        long now = level.getGameTime();
        b.at = now;
        if (deadline < 0) deadline = now + betTicks();
        votes.remove(p.getUUID());
        onBet(p);
        playAt(hit, Casino.CHIP, 0.8f, 0.9f + level.getRandom().nextFloat() * 0.3f);
        sync();
    }

    protected void onBet(ServerPlayer p) {}

    /** 한 사람이 한 판에 걸 수 있는 칩. */
    public long maxStake() {
        return MAX_STAKE;
    }

    protected void betAgain(ServerPlayer p, Vec3 hit) {
        List<Again> last = again.get(p.getUUID());
        if (last == null || stakeOf(p.getUUID()) > 0) return;
        for (Again a : last) if (!canBet(a.zone)) {
            p.sendOverlayMessage(Component.translatable(K + "closed"));
            return;
        }
        long need = againValue(p.getUUID());
        if (need > maxStake()) {
            p.sendOverlayMessage(Component.translatable(K + "limit", CasinoChips.format(maxStake())));
            return;
        }
        if (!CasinoBank.pay(p, need)) {
            p.sendOverlayMessage(Component.translatable(K + "zone.cant_afford", CasinoChips.format(need)));
            return;
        }
        Bet b = null;
        for (Again a : last) {
            b = bet(p, a.zone, a.x, a.z);
            int[] c = CasinoChips.breakdown(a.value);
            for (int t = 0; t < c.length; t++) b.chips[t] += c[t];
            b.at = level.getGameTime();
        }
        if (b != null) placed(p, b, hit);
    }

    /** 내 칩 되찾기 (zone < 0 이면 되찾을 수 있는 것 모두). */
    protected void withdraw(ServerPlayer p, int zone, Vec3 hit) {
        if (!open() || zone >= 0 && !canTake(zone)) {
            p.sendOverlayMessage(Component.translatable(open() && stakeOf(p.getUUID(), zone) > 0 ? K + "zone.locked" : K + "closed"));
            return;
        }
        long back = 0;
        for (int i = bets.size() - 1; i >= 0; i--) {
            Bet b = bets.get(i);
            if (!b.player.equals(p.getUUID()) || zone >= 0 && b.zone != zone || !canTake(b.zone)) continue;
            back += b.value();
            bets.remove(i);
        }
        if (back <= 0) {
            p.sendOverlayMessage(Component.translatable(K + "nothing_here"));
            return;
        }
        CasinoBank.giveValue(p, back);
        votes.remove(p.getUUID());
        if (bets.isEmpty()) deadline = -1;
        p.sendOverlayMessage(Component.translatable(zone < 0 ? K + "withdrew_all" : K + "withdrew", CasinoChips.format(back)));
        playAt(hit, Casino.CHIP, 0.7f, 0.8f);
        sync();
    }

    /** "시작": 건 사람이 모두 누르면 곧 시작한다. */
    protected void vote(ServerPlayer p, Vec3 at) {
        if (!open()) return;
        if (stakeOf(p.getUUID()) <= 0) {
            p.sendOverlayMessage(Component.translatable(K + "zone.bet_first"));
            return;
        }
        if (!votes.add(p.getUUID())) return;
        if (voted() >= bettors().size()) deadline = Math.min(deadline, level.getGameTime() + VOTE_TICKS);
        playAt(at, SoundEvents.UI_BUTTON_CLICK.value(), 0.35f, 1.4f);
        sync();
    }

    // ------------------------------------------------------------------ 진행

    /** 거는 동안 매 틱: 마감 직전 똑딱거리고, 시작할 때가 되면 true. */
    protected boolean due(long now, Vec3 at) {
        if (deadline < 0) return false;
        if (bets.isEmpty()) {
            deadline = -1;
            sync();
            return false;
        }
        long left = deadline - now;
        if (left == 60 || left == 40 || left == 20) playAt(at, SoundEvents.NOTE_BLOCK_HAT.value(), 0.6f, 1.6f);
        return left <= 0;
    }

    /** 마감: 이번에 건 것을 기억하고(다음 판의 "그대로"), 건 사람에게 알린다. */
    protected void closeBets() {
        deadline = -1;
        votes.clear();
        again.keySet().removeAll(bettors());
        for (Bet b : bets) again.computeIfAbsent(b.player, k -> new ArrayList<>()).add(new Again(b.zone, b.x, b.z, b.value()));
        while (again.size() > 24) again.remove(again.keySet().iterator().next());
        for (UUID id : bettors()) {
            ServerPlayer p = player(id);
            if (p != null) p.sendOverlayMessage(Component.translatable(K + "zone.no_more"));
        }
    }

    /** back 이 정해진 칩을 사람마다 모아 정산한다. text = 결과 줄의 앞부분. */
    protected void settleBets(Component text) {
        for (UUID id : bettors()) {
            long staked = 0, back = 0, keep = 0;
            String name = "";
            boolean any = false;
            for (Bet b : bets) {
                if (!b.player.equals(id) || b.back < 0) continue;
                any = true;
                name = b.name;
                staked += b.value();
                back += b.back;
                if (b.stay) keep += b.value();
            }
            if (any) settle(id, name, staked, back, keep, text);
        }
    }

    /** 결과를 다 보여 준 뒤: 끝난 칩은 치우고, 남는 칩은 다음 굴림을 기다린다. */
    protected void clearSettled() {
        bets.removeIf(Bet::gone);
        for (Bet b : bets) {
            b.back = -1;
            b.stay = false;
        }
    }

    @Override
    public long chipsOf(UUID id) {
        long v = 0;
        for (Bet b : bets) if (!b.gone() && b.player.equals(id)) v += b.value();
        return v;
    }

    @Override
    public void refundAll() {
        if (!(level instanceof ServerLevel sl)) return;
        for (Bet b : bets) if (!b.gone()) CasinoBank.credit(sl.getServer(), b.player, b.name, b.value());
        bets.clear();
        votes.clear();
        deadline = -1;
        onRefund();
    }

    /** 모두 돌려준 뒤 판을 처음으로. */
    protected abstract void onRefund();

    // ------------------------------------------------------------------ 저장·동기화

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putLong("deadline", deadline);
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
            c.putLong("b", b.back);
            c.putBoolean("k", b.stay);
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
        deadline = in.getLongOr("deadline", -1);
        votes.clear();
        for (UUID id : in.listOrEmpty("votes", UUIDUtil.CODEC)) votes.add(id);
        bets.clear();
        for (ValueInput c : in.childrenListOrEmpty("bets")) {
            UUID id = c.read("p", UUIDUtil.CODEC).orElse(null);
            int zone = c.getIntOr("s", -1);
            if (id == null || zone < 0 || zone >= zones()) continue;
            Bet b = new Bet(id, c.getStringOr("n", ""), zone, c.getDoubleOr("x", 0), c.getDoubleOr("z", 0));
            int[] chips = c.getIntArray("c").orElse(new int[0]);
            for (int t = 0; t < CasinoChips.TIERS && t < chips.length; t++) b.chips[t] = Math.max(0, chips[t]);
            b.at = c.getLongOr("a", 0);
            b.back = c.getLongOr("b", -1);
            b.stay = c.getBooleanOr("k", false);
            if (b.value() > 0) bets.add(b);
        }
        again.clear();
        for (ValueInput c : in.childrenListOrEmpty("again")) {
            UUID id = c.read("p", UUIDUtil.CODEC).orElse(null);
            int zone = c.getIntOr("s", -1);
            long v = c.getLongOr("v", 0);
            if (id == null || zone < 0 || zone >= zones() || v <= 0) continue;
            again.computeIfAbsent(id, k -> new ArrayList<>()).add(new Again(zone, c.getDoubleOr("x", 0), c.getDoubleOr("z", 0), v));
        }
    }

    static int[] ints(List<Integer> l) {
        return l.stream().mapToInt(Integer::intValue).toArray();
    }
}
