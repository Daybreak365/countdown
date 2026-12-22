package dev.newyear.countdown.casino;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
 * 룰렛 한 판의 진행 (서버 권위). 상태는 블록 엔티티 동기화(NBT)로 주변 클라이언트에 그대로 보낸다.
 *
 * 흐름: 열림(OPEN) — 첫 칩이 놓이면 BET_TICKS 뒤 자동 스핀. 베팅한 사람이 모두 휠을 누르면 VOTE_TICKS 뒤로 당겨진다.
 * → 스핀(SPINNING) — 서버가 결과를 정하고 SPIN_TICKS 동안 휠이 돈다(궤적은 RouletteSpin 이 양쪽에서 같게 계산).
 * → 결과(RESULT) — 정산(당첨 칩은 바로 지급, 접속하지 않은 사람은 다음 접속 때)·기록 후 RESULT_TICKS 동안 결과를 보여 주고 다시 열림.
 * 테이블이 사라지면 정산 전 베팅은 모두 돌려준다. 게임 시각 기준이라 저장·재시작 뒤에도 이어진다.
 */
public class RouletteBlockEntity extends BlockEntity implements ChipHolder {
    public static final int OPEN = 0, SPINNING = 1, RESULT = 2;
    public static final int BET_TICKS = 400, VOTE_TICKS = 60, RESULT_TICKS = 110;
    /** 한 사람이 한 판에 걸 수 있는 최대 금액과 자리 수. */
    public static final long MAX_STAKE = 20_000;
    public static final int MAX_SPOTS = 40;
    public static final int HISTORY = 12;
    private static final SecureRandom RNG = new SecureRandom();

    public static final class Bet {
        public final UUID player;
        public String name;
        public final int spot;
        public final int[] chips = new int[CasinoChips.TIERS];
        /** 마지막으로 칩이 올라간 게임 시각 (떨어지는 연출). */
        public long at;

        public Bet(UUID player, String name, int spot) {
            this.player = player;
            this.name = name;
            this.spot = spot;
        }

        public long value() {
            return CasinoChips.value(chips);
        }

        public int count() {
            int n = 0;
            for (int c : chips) n += c;
            return n;
        }
    }

    public int phase = OPEN;
    /** 열림 상태에서 자동 스핀 시각 (-1 = 아직 베팅 없음). */
    public long deadline = -1;
    /** 마지막 스핀 시작 시각. */
    public long spinStart = Long.MIN_VALUE / 4;
    /** 지금(마지막) 결과. 공은 이 칸에 놓여 있다. -1 = 아직 돌린 적 없음. */
    public int result = -1;
    /** 이번(마지막) 스핀에서 공이 출발한 칸의 숫자. */
    public int from = 0;
    /** 지난 스핀들이 로터를 더 돌린 양의 합 (라디안). */
    public double rotorBase;
    /** 결과 보여 주기가 끝나는 시각. */
    public long phaseEnd;
    public final List<Integer> history = new ArrayList<>();
    public final List<Bet> bets = new ArrayList<>();
    public final Set<UUID> votes = new HashSet<>();

    public RouletteBlockEntity(BlockPos pos, BlockState state) {
        super(Casino.ROULETTE_BE, pos, state);
    }

    public Direction facing() {
        BlockState s = getBlockState();
        return s.hasProperty(RouletteBlock.FACING) ? s.getValue(RouletteBlock.FACING) : Direction.NORTH;
    }

    public Vec3 local(Vec3 world) {
        double[] l = RouletteLayout.toLocal(worldPosition, facing(), world);
        return new Vec3(l[0], l[1], l[2]);
    }

    public Vec3 world(double x, double y, double z) {
        return RouletteLayout.toWorld(worldPosition, facing(), x, y, z);
    }

    /** 공이 지금 놓여 있는(또는 다음에 출발할) 칸의 숫자. */
    public int restingNumber() {
        return result < 0 ? 0 : result;
    }

    public double rotorAngle(double time) {
        return RouletteSpin.rotor(rotorBase, time, spinStart);
    }

    public long stakeOf(UUID id) {
        long v = 0;
        for (Bet b : bets) if (b.player.equals(id)) v += b.value();
        return v;
    }

    public Bet betOf(UUID id, int spot) {
        for (Bet b : bets) if (b.spot == spot && b.player.equals(id)) return b;
        return null;
    }

    /** 베팅한 사람들 (처음 건 순서). */
    public Map<UUID, String> bettors() {
        Map<UUID, String> m = new LinkedHashMap<>();
        for (Bet b : bets) m.putIfAbsent(b.player, b.name);
        return m;
    }

    // ------------------------------------------------------------------ 상호작용 (서버)

    /** 칩을 들고 우클릭. */
    public void useChip(ServerPlayer p, ItemStack stack, Vec3 hit) {
        Vec3 l = local(hit);
        if (RouletteTable.onTray(l.x, l.z)) {
            ChipExchangeMenu.open(p, getBlockPos());
            return;
        }
        if (RouletteTable.onWheel(l.x, l.z)) {
            vote(p);
            return;
        }
        int spot = RouletteTable.spotAtLocal(l.x, l.y, l.z);
        if (spot < 0) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.hint.layout"));
            return;
        }
        placeBet(p, stack, spot, hit);
    }

    /** 칩 없이(또는 다른 물건을 들고) 우클릭. 웅크리면 회수. */
    public void useEmpty(ServerPlayer p, Vec3 hit) {
        Vec3 l = local(hit);
        if (RouletteTable.onTray(l.x, l.z)) {
            ChipExchangeMenu.open(p, getBlockPos());
            return;
        }
        if (p.isSecondaryUseActive()) {
            withdraw(p, hit);
            return;
        }
        if (RouletteTable.onWheel(l.x, l.z)) {
            vote(p);
            return;
        }
        int spot = RouletteTable.spotAtLocal(l.x, l.y, l.z);
        p.sendOverlayMessage(Component.translatable(spot >= 0 ? "casino.newyearcountdown.hint.need_chip" : "casino.newyearcountdown.hint.table"));
    }

    /** 웅크리고 우클릭: 베팅판이면 그 자리의 내 칩, 휠이면 내 베팅 전부를 돌려받는다. */
    public void withdraw(ServerPlayer p, Vec3 hit) {
        Vec3 l = local(hit);
        if (RouletteTable.onTray(l.x, l.z)) {
            ChipExchangeMenu.open(p, getBlockPos());
            return;
        }
        if (phase != OPEN) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.closed"));
            return;
        }
        boolean all = RouletteTable.onWheel(l.x, l.z);
        int spot = all ? -1 : RouletteTable.spotAtLocal(l.x, l.y, l.z);
        long back = 0;
        for (int i = bets.size() - 1; i >= 0; i--) {
            Bet b = bets.get(i);
            if (!b.player.equals(p.getUUID()) || (!all && b.spot != spot)) continue;
            back += b.value();
            for (int t = CasinoChips.TIERS - 1; t >= 0; t--) if (b.chips[t] > 0) CasinoBank.give(p, Casino.chip(t), b.chips[t]);
            bets.remove(i);
        }
        if (back <= 0) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.nothing_here"));
            return;
        }
        votes.remove(p.getUUID());
        if (bets.isEmpty()) deadline = -1;
        p.sendOverlayMessage(Component.translatable(all ? "casino.newyearcountdown.withdrew_all" : "casino.newyearcountdown.withdrew", CasinoChips.format(back)));
        playAt(hit, Casino.CHIP, 0.7f, 0.8f);
        sync();
    }

    private void placeBet(ServerPlayer p, ItemStack stack, int spot, Vec3 hit) {
        if (phase != OPEN) {
            p.sendOverlayMessage(Component.translatable(phase == SPINNING ? "casino.newyearcountdown.no_more_bets" : "casino.newyearcountdown.closed"));
            return;
        }
        int tier = Casino.tierOf(stack);
        if (tier < 0 || stack.isEmpty()) return;
        long value = CasinoChips.VALUES[tier];
        if (stakeOf(p.getUUID()) + value > MAX_STAKE) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.limit", CasinoChips.format(MAX_STAKE)));
            return;
        }
        Bet bet = betOf(p.getUUID(), spot);
        if (bet == null) {
            long spots = bets.stream().filter(b -> b.player.equals(p.getUUID())).count();
            if (spots >= MAX_SPOTS) {
                p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.spots", MAX_SPOTS));
                return;
            }
            bet = new Bet(p.getUUID(), p.getGameProfile().name(), spot);
            bets.add(bet);
        }
        stack.consume(1, p);
        bet.chips[tier]++;
        long now = level.getGameTime();
        bet.at = now;
        bet.name = p.getGameProfile().name();
        if (deadline < 0) deadline = now + BET_TICKS;
        votes.remove(p.getUUID());   // 더 걸었으면 다시 눌러야 스핀을 앞당긴다
        RouletteRules.Spot s = RouletteRules.spot(spot);
        p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.placed", spotName(s), s.kind().payout,
                CasinoChips.format(bet.value()), CasinoChips.format(stakeOf(p.getUUID()))));
        playAt(hit, Casino.CHIP, 0.8f, 0.9f + level.getRandom().nextFloat() * 0.3f);
        sync();
    }

    /** 휠을 눌러 스핀을 청한다. 베팅한 사람이 모두 청하면 곧 돌린다. */
    private void vote(ServerPlayer p) {
        if (phase != OPEN) {
            p.sendOverlayMessage(Component.translatable(phase == SPINNING ? "casino.newyearcountdown.spinning" : "casino.newyearcountdown.closed"));
            return;
        }
        if (stakeOf(p.getUUID()) <= 0) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.vote.need_bet"));
            return;
        }
        votes.add(p.getUUID());
        Set<UUID> who = bettors().keySet();
        int ready = 0;
        for (UUID id : who) if (votes.contains(id)) ready++;
        long now = level.getGameTime();
        if (ready >= who.size()) {
            if (deadline < 0 || deadline > now + VOTE_TICKS) deadline = now + VOTE_TICKS;
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.vote.go"));
        } else {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.vote.wait", ready, who.size()));
        }
        playAt(Vec3.atCenterOf(worldPosition), SoundEvents.NOTE_BLOCK_BELL.value(), 0.5f, 1.4f);
        sync();
    }

    // ------------------------------------------------------------------ 진행

    public static void serverTick(Level world, BlockPos pos, BlockState state, RouletteBlockEntity be) {
        if (world instanceof ServerLevel sl) be.tick(sl);
    }

    private void tick(ServerLevel sl) {
        long now = sl.getGameTime();
        switch (phase) {
            case OPEN -> {
                if (deadline >= 0 && bets.isEmpty()) {
                    deadline = -1;
                    sync();
                } else if (deadline >= 0) {
                    long left = deadline - now;
                    if (left == 60 || left == 40 || left == 20) playAt(Vec3.atCenterOf(worldPosition), SoundEvents.NOTE_BLOCK_HAT.value(), 0.6f, 1.6f);
                    if (left <= 0) startSpin(sl, now);
                }
            }
            case SPINNING -> {
                if (now >= spinStart + RouletteSpin.SPIN_TICKS) resolve(sl, now);
            }
            default -> {
                if (now >= phaseEnd) {
                    bets.clear();
                    votes.clear();
                    phase = OPEN;
                    deadline = -1;
                    sync();
                }
            }
        }
    }

    private void startSpin(ServerLevel sl, long now) {
        rotorBase += RouletteSpin.rotorExtra(now - spinStart);
        rotorBase %= RouletteSpin.TAU;
        from = restingNumber();
        result = RNG.nextInt(RouletteRules.POCKETS);
        spinStart = now;
        phase = SPINNING;
        deadline = -1;
        votes.clear();
        Vec3 wheel = world(RouletteTable.WX, RouletteTable.TOP + 0.1, RouletteTable.WZ);
        sl.playSound(null, wheel.x, wheel.y, wheel.z, Casino.SPIN, SoundSource.BLOCKS, 1.0f, 1.0f);
        sl.playSound(null, wheel.x, wheel.y, wheel.z, SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.BLOCKS, 0.7f, 1.2f);
        for (ServerPlayer p : nearby(sl, 24)) p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.no_more_bets"));
        sync();
    }

    private void resolve(ServerLevel sl, long now) {
        phase = RESULT;
        phaseEnd = now + RESULT_TICKS;
        history.add(0, result);
        while (history.size() > HISTORY) history.remove(history.size() - 1);
        MinecraftServer server = sl.getServer();
        Component number = numberText(result);
        Vec3 wheel = world(RouletteTable.WX, RouletteTable.TOP + 0.3, RouletteTable.WZ);
        sl.playSound(null, wheel.x, wheel.y, wheel.z, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.8f, 1.0f);

        // 사람마다 정산
        for (Map.Entry<UUID, String> e : bettors().entrySet()) {
            long staked = 0, back = 0, bestPayout = 0;
            for (Bet b : bets) {
                if (!b.player.equals(e.getKey())) continue;
                RouletteRules.Spot s = RouletteRules.spot(b.spot);
                staked += b.value();
                long r = s == null ? 0 : s.returnFor(b.value(), result);
                back += r;
                if (r > 0) bestPayout = Math.max(bestPayout, s.kind().payout);
            }
            CasinoBank.credit(server, e.getKey(), e.getValue(), back);
            CasinoBank.record(server, e.getKey(), e.getValue(), staked, back);
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            long net = back - staked;
            if (p != null) {
                MutableComponent line = Component.translatable(net > 0 ? "casino.newyearcountdown.result.win" : back > 0 ? "casino.newyearcountdown.result.push" : "casino.newyearcountdown.result.lose",
                        number, CasinoChips.format(staked), CasinoChips.format(back), CasinoChips.format(Math.abs(net)));
                p.sendSystemMessage(line.withStyle(net > 0 ? ChatFormatting.GOLD : back > 0 ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
                if (net > 0) notify(p, Casino.WIN, bestPayout >= 17 ? 1.0f : 0.8f, bestPayout >= 17 ? 1.15f : 1.0f);
            }
            // 큰 당첨은 주변에 알린다 (딴 사람은 위의 결과 줄로 이미 안다)
            if (net >= CasinoBank.BIG_WIN || bestPayout == 35) {
                Component msg = Component.translatable("casino.newyearcountdown.result.big", e.getValue(), number, CasinoChips.format(net)).withStyle(ChatFormatting.AQUA);
                for (ServerPlayer q : nearby(sl, 32)) if (q != p) q.sendSystemMessage(msg);
                sl.sendParticles(ParticleTypes.SNOWFLAKE, wheel.x, wheel.y + 0.4, wheel.z, 40, 1.2, 0.4, 0.6, 0.02);
                sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, wheel.x, wheel.y + 0.4, wheel.z, 30, 0.8, 0.3, 0.5, 0.25);
            }
        }
        sl.sendParticles(ParticleTypes.SNOWFLAKE, wheel.x, wheel.y, wheel.z, 12, 0.5, 0.1, 0.5, 0.01);
        sync();
    }

    @Override
    public long chipsOf(UUID id) {
        long v = 0;
        if (phase != RESULT) for (Bet b : bets) if (b.player.equals(id)) v += b.value();
        return v;
    }

    /** 정산 전 베팅을 모두 주인에게 돌려준다 (테이블 철거·제거). */
    public void refundAll() {
        if (!(level instanceof ServerLevel sl) || bets.isEmpty()) return;
        if (phase != RESULT) {
            for (Bet b : bets) CasinoBank.credit(sl.getServer(), b.player, b.name, b.value());
        }
        bets.clear();
        votes.clear();
        deadline = -1;
        if (phase == SPINNING) phase = OPEN;
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        refundAll();
        super.preRemoveSideEffects(pos, state);
    }

    // ------------------------------------------------------------------ 도우미

    public static Component numberText(int n) {
        ChatFormatting color = switch (RouletteRules.color(n)) {
            case RouletteRules.RED_COLOR -> ChatFormatting.RED;
            case RouletteRules.BLACK_COLOR -> ChatFormatting.DARK_GRAY;
            default -> ChatFormatting.GREEN;
        };
        String key = switch (RouletteRules.color(n)) {
            case RouletteRules.RED_COLOR -> "casino.newyearcountdown.color.red";
            case RouletteRules.BLACK_COLOR -> "casino.newyearcountdown.color.black";
            default -> "casino.newyearcountdown.color.green";
        };
        return Component.translatable("casino.newyearcountdown.number", n, Component.translatable(key)).withStyle(color, ChatFormatting.BOLD);
    }

    /** 베팅 자리 이름 (예: "스플릿 17·18", "빨강", "2번째 12"). */
    public static Component spotName(RouletteRules.Spot s) {
        if (s == null) return Component.literal("?");
        String key = "casino.newyearcountdown.bet." + s.kind().key;
        if (s.kind() == RouletteRules.Kind.COLUMN || s.kind() == RouletteRules.Kind.DOZEN) return Component.translatable(key, s.ordinalLabel());
        if (s.kind().outside()) return Component.translatable(key);
        return Component.translatable(key, s.numbersLabel());
    }

    private List<ServerPlayer> nearby(ServerLevel sl, double r) {
        Vec3 c = Vec3.atCenterOf(worldPosition);
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : sl.players()) if (p.position().distanceToSqr(c) <= r * r) out.add(p);
        return out;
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

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("phase", phase);
        out.putLong("deadline", deadline);
        out.putLong("spinStart", spinStart);
        out.putInt("result", result);
        out.putInt("from", from);
        out.putDouble("rotor", rotorBase);
        out.putLong("phaseEnd", phaseEnd);
        out.putIntArray("history", history.stream().mapToInt(Integer::intValue).toArray());
        ValueOutput.TypedOutputList<UUID> v = out.list("votes", UUIDUtil.CODEC);
        for (UUID id : votes) v.add(id);
        ValueOutput.ValueOutputList list = out.childrenList("bets");
        for (Bet b : bets) {
            ValueOutput c = list.addChild();
            c.store("p", UUIDUtil.CODEC, b.player);
            c.putString("n", b.name);
            c.putInt("s", b.spot);
            c.putIntArray("c", b.chips);
            c.putLong("a", b.at);
        }
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        phase = in.getIntOr("phase", OPEN);
        deadline = in.getLongOr("deadline", -1);
        spinStart = in.getLongOr("spinStart", Long.MIN_VALUE / 4);
        result = in.getIntOr("result", -1);
        from = in.getIntOr("from", 0);
        rotorBase = in.getDoubleOr("rotor", 0);
        phaseEnd = in.getLongOr("phaseEnd", 0);
        history.clear();
        for (int n : in.getIntArray("history").orElse(new int[0])) if (n >= 0 && n <= 36) history.add(n);
        votes.clear();
        for (UUID id : in.listOrEmpty("votes", UUIDUtil.CODEC)) votes.add(id);
        bets.clear();
        for (ValueInput c : in.childrenListOrEmpty("bets")) {
            UUID id = c.read("p", UUIDUtil.CODEC).orElse(null);
            int spot = c.getIntOr("s", -1);
            if (id == null || RouletteRules.spot(spot) == null) continue;
            Bet b = new Bet(id, c.getStringOr("n", ""), spot);
            int[] chips = c.getIntArray("c").orElse(new int[0]);
            for (int t = 0; t < CasinoChips.TIERS && t < chips.length; t++) b.chips[t] = Math.max(0, chips[t]);
            b.at = c.getLongOr("a", 0);
            if (b.count() > 0) bets.add(b);
        }
        if (result > 36) result = -1;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        return saveWithoutMetadata(lookup);
    }
}
