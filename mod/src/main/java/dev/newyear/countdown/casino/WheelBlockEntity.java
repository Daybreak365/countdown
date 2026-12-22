package dev.newyear.countdown.casino;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
 * 돌림판 한 판의 진행 (서버 권위). 상태는 블록 엔티티 동기화(NBT)로 주변 클라이언트에 그대로 보낸다.
 *
 * 열림(OPEN) — 칩을 들고 앞 테이블을 누르면 그 위에 칩이 쌓인다(일반 돌림판은 누른 배수 칸에, 복불복은 휠에 건다. 휠을 눌러도 된다).
 * 칩을 건 사람이 틀 옆 레버를 당기면 → 스핀(SPINNING) — 서버가 결과 칸과 칸 안에서 멈출 자리를 정하고, 휠이
 * WheelSpin 의 궤적대로 돌다 바늘 아래 그 칸을 세운다. → 결과(RESULT) — 정산(당첨 칩은 바로 지급, 접속하지 않은 사람은 다음 접속 때)·기록 후
 * RESULT_TICKS 동안 보여 주고 다시 열림. 돌림판이 사라지면 정산 전 베팅은 모두 돌려준다. 게임 시각 기준이라 저장·재시작 뒤에도 이어진다.
 */
public class WheelBlockEntity extends BlockEntity implements ChipHolder {
    public static final int OPEN = 0, SPINNING = 1, RESULT = 2;
    public static final int RESULT_TICKS = 100;
    /** 레버를 당긴 뒤 휠이 출발하기까지(틱): 레버가 끝까지 내려가는 동안. */
    public static final int LEVER_DELAY = 5;
    /** 레버가 내려갔다 돌아오기까지(틱). 그동안은 다시 당기지 못한다. */
    public static final int LEVER_TICKS = 16;
    /** 한 사람이 한 판에 걸 수 있는 최대 금액. */
    public static final long MAX_STAKE = 20_000;
    public static final int HISTORY = 12;
    /** 저장한 베팅 자리의 뜻: 2 부터 일반 돌림판의 자리는 배수 종류 (그전에는 휠 칸 번호). */
    private static final int BET_VERSION = 2;
    private static final SecureRandom RNG = new SecureRandom();

    public static final class Bet {
        public final UUID player;
        public String name;
        /** 일반 돌림판: 건 배수 종류 (WheelRules 0 ~ 5, 테이블의 그 배수 칸에 쌓인다). 복불복은 늘 0. */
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
    /** 마지막으로 레버를 당긴 시각과, 그 당김으로 휠이 돌았는지 (아니면 레버만 덜컥 흔들린다). */
    public long leverAt = Long.MIN_VALUE / 4;
    public boolean leverOk;
    /** 마지막 스핀 시작 시각 (레버를 당기고 LEVER_DELAY 뒤). */
    public long spinStart = Long.MIN_VALUE / 4;
    /** 지금(마지막) 결과 칸. -1 = 아직 돌린 적 없음 (칸 0 이 바늘 아래). */
    public int result = -1;
    /** 결과 칸 안에서 바늘이 멈춘 자리 (칸 폭 비율, ±WheelSpin.MAX_OFFSET). */
    public double offset;
    /** 이번(마지막) 스핀이 출발한 휠 각도. */
    public double from;
    /** 결과 보여 주기가 끝나는 시각. */
    public long phaseEnd;
    /** 최근 결과 칸 (가장 최근이 앞). */
    public final List<Integer> history = new ArrayList<>();
    public final List<Bet> bets = new ArrayList<>();

    public WheelBlockEntity(BlockPos pos, BlockState state) {
        super(Casino.WHEEL_BE, pos, state);
    }

    /** 이 돌림판의 종류 (기준 블록이 정한다). */
    public WheelGame game() {
        return getBlockState().getBlock() instanceof WheelBlock b ? b.game : WheelGame.FORTUNE;
    }

    public Direction facing() {
        BlockState s = getBlockState();
        return s.hasProperty(WheelBlock.FACING) ? s.getValue(WheelBlock.FACING) : Direction.NORTH;
    }

    public Vec3 local(Vec3 world) {
        double[] l = RouletteLayout.toLocal(worldPosition, facing(), world);
        return new Vec3(l[0], l[1], l[2]);
    }

    public Vec3 world(double x, double y, double z) {
        return RouletteLayout.toWorld(worldPosition, facing(), x, y, z);
    }

    /** 지금 멈춰 있는(다음 스핀이 출발할) 휠 각도. */
    public double restingAngle() {
        return result < 0 ? 0 : WheelSpin.restAngle(result, offset, game().segments);
    }

    /** time(게임 틱, 소수 가능) 의 휠 각도. */
    public double angle(double time) {
        if (result < 0) return 0;
        return WheelSpin.angle(from, WheelSpin.restAngle(result, offset, game().segments), (time - spinStart) / 20.0);
    }

    /** 휠이 돌고 있는 중인지 (SETTLE 전). */
    public boolean turning(double time) {
        double sec = (time - spinStart) / 20.0;
        return result >= 0 && sec >= 0 && sec < WheelSpin.SETTLE;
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

    /** 이 사람의 첫 베팅 (복불복은 한 사람에 칩 더미 하나). */
    public Bet firstBetOf(UUID id) {
        for (Bet b : bets) if (b.player.equals(id)) return b;
        return null;
    }

    /** 베팅한 사람들 (처음 건 순서). */
    public Map<UUID, String> bettors() {
        Map<UUID, String> m = new LinkedHashMap<>();
        for (Bet b : bets) m.putIfAbsent(b.player, b.name);
        return m;
    }

    // ------------------------------------------------------------------ 상호작용 (서버)

    /** 칩 교환소 자리: 테이블의 칩 받침과 받침대. */
    private static boolean onExchange(Vec3 l) {
        return WheelStand.onRack(l.x, l.y, l.z) || !WheelStand.onTable(l.x, l.y, l.z) && WheelStand.onBase(l.x, l.y, l.z);
    }

    /**
     * 누른 자리가 거는 자리 (spot). 복불복은 테이블이나 휠 어디든 0. 일반 돌림판은 테이블의 배수 칸, 또는 휠 칸의 배수.
     * 걸 수 없는 자리면 -1, 일반 돌림판의 가운데 원판이면 -2.
     */
    private int spotAt(Vec3 l) {
        WheelGame game = game();
        if (WheelStand.onTable(l.x, l.y, l.z)) return game.luck() ? 0 : WheelStand.boxAt(l.x, l.y, l.z);
        int seg = WheelStand.faceSegment(game, l.x, l.y, l.z, restingAngle());
        if (seg < 0) return seg;
        return game.luck() ? 0 : WheelRules.kindAt(seg);
    }

    /**
     * 칩을 들고 우클릭: 일반 돌림판은 테이블의 누른 배수 칸(휠의 칸을 누르면 그 칸의 배수 칸)에, 복불복은 테이블이나 휠 어디를 눌러도
     * 테이블의 내 칩 더미에 얹는다. 레버·칩 교환소는 그 동작.
     */
    public void useChip(ServerPlayer p, ItemStack stack, Vec3 hit) {
        Vec3 l = local(hit);
        if (WheelStand.onLever(l.x, l.y, l.z)) {
            pull(p);
            return;
        }
        if (onExchange(l)) {
            ChipExchangeMenu.open(p, getBlockPos());
            return;
        }
        int spot = spotAt(l);
        if (spot < 0) {
            p.sendOverlayMessage(Component.translatable(spot == -2 ? "casino.newyearcountdown.wheel.hint.hub" : game().key("hint.face")));
            return;
        }
        placeBet(p, stack, spot, hit);
    }

    /** 칩 없이(또는 다른 물건을 들고) 우클릭. 웅크리면 회수. */
    public void useEmpty(ServerPlayer p, Vec3 hit) {
        Vec3 l = local(hit);
        WheelGame game = game();
        if (WheelStand.onLever(l.x, l.y, l.z)) {
            pull(p);
            return;
        }
        if (onExchange(l)) {
            ChipExchangeMenu.open(p, getBlockPos());
            return;
        }
        if (p.isSecondaryUseActive()) {
            withdraw(p, hit);
            return;
        }
        int spot = spotAt(l);
        p.sendOverlayMessage(Component.translatable(spot >= 0 || spot == -2 ? game.key("hint.need_chip") : game.key("hint.face")));
    }

    /** 웅크리고 우클릭: 일반 돌림판은 누른 배수 칸의 내 칩(없으면 이번 판 내 칩 전부), 복불복은 내 칩 전부를 돌려받는다. */
    public void withdraw(ServerPlayer p, Vec3 hit) {
        Vec3 l = local(hit);
        if (phase != OPEN) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.closed"));
            return;
        }
        int seg = spotAt(l);
        boolean all = game().luck() || seg < 0 || betOf(p.getUUID(), seg) == null;
        long back = 0;
        for (int i = bets.size() - 1; i >= 0; i--) {
            Bet b = bets.get(i);
            if (!b.player.equals(p.getUUID()) || (!all && b.spot != seg)) continue;
            back += b.value();
            for (int t = CasinoChips.TIERS - 1; t >= 0; t--) if (b.chips[t] > 0) CasinoBank.give(p, Casino.chip(t), b.chips[t]);
            bets.remove(i);
        }
        if (back <= 0) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.nothing_here"));
            return;
        }
        p.sendOverlayMessage(Component.translatable(all ? "casino.newyearcountdown.withdrew_all" : "casino.newyearcountdown.withdrew", CasinoChips.format(back)));
        playAt(hit, Casino.CHIP, 0.7f, 0.8f);
        sync();
    }

    private void placeBet(ServerPlayer p, ItemStack stack, int seg, Vec3 hit) {
        if (phase != OPEN) {
            p.sendOverlayMessage(Component.translatable(phase == SPINNING ? "casino.newyearcountdown.wheel.no_more_bets" : "casino.newyearcountdown.closed"));
            return;
        }
        int tier = Casino.tierOf(stack);
        if (tier < 0 || stack.isEmpty()) return;
        long value = CasinoChips.VALUES[tier];
        if (stakeOf(p.getUUID()) + value > MAX_STAKE) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.limit", CasinoChips.format(MAX_STAKE)));
            return;
        }
        // 복불복은 어디를 눌러도 같은 휠에 거는 것이라 사람마다 테이블 위 더미 하나 (예전 저장의 다른 자리 더미가 있으면 그 위에)
        int spot = seg;
        if (game().luck()) {
            Bet mine = firstBetOf(p.getUUID());
            spot = mine != null ? mine.spot : 0;
        }
        Bet bet = betOf(p.getUUID(), spot);
        if (bet == null) {
            bet = new Bet(p.getUUID(), p.getGameProfile().name(), spot);
            bets.add(bet);
        }
        stack.consume(1, p);
        bet.chips[tier]++;
        bet.at = level.getGameTime();
        bet.name = p.getGameProfile().name();
        p.sendOverlayMessage(game().placedText(spot, bet.value(), stakeOf(p.getUUID())));
        playAt(hit, Casino.CHIP, 0.8f, 0.9f + level.getRandom().nextFloat() * 0.3f);
        sync();
    }

    /** 레버를 당긴다: 칩을 건 사람이 당기면 휠이 돈다. 아니면 레버만 덜컥. */
    private void pull(ServerPlayer p) {
        long now = level.getGameTime();
        if (now - leverAt < LEVER_TICKS) return;   // 아직 레버가 돌아오는 중
        leverAt = now;
        Vec3 knob = world(WheelStand.LEVER_X, WheelStand.LEVER_Y + WheelStand.LEVER_LEN, WheelStand.LEVER_Z);
        String refuse = phase == SPINNING ? "casino.newyearcountdown.spinning" : phase != OPEN ? "casino.newyearcountdown.closed"
                : bets.isEmpty() ? "casino.newyearcountdown.wheel.lever.need_bet"
                : stakeOf(p.getUUID()) <= 0 ? "casino.newyearcountdown.wheel.lever.own_bet" : null;
        leverOk = refuse == null;
        if (refuse != null) {
            p.sendOverlayMessage(Component.translatable(refuse));
            playAt(knob, SoundEvents.CHAIN_HIT, 0.6f, 1.3f);
            sync();
            return;
        }
        playAt(knob, Casino.WHEEL_LEVER, 1.0f, 0.95f + level.getRandom().nextFloat() * 0.1f);
        if (level instanceof ServerLevel sl) startSpin(sl, now + LEVER_DELAY);
    }

    // ------------------------------------------------------------------ 진행

    public static void serverTick(Level world, BlockPos pos, BlockState state, WheelBlockEntity be) {
        if (world instanceof ServerLevel sl) be.tick(sl);
    }

    private void tick(ServerLevel sl) {
        long now = sl.getGameTime();
        switch (phase) {
            case OPEN -> {
            }
            case SPINNING -> {
                if (now >= spinStart + WheelSpin.SPIN_TICKS) resolve(sl, now);
            }
            default -> {
                if (now >= phaseEnd) {
                    bets.clear();
                    phase = OPEN;
                    sync();
                }
            }
        }
    }

    /** 휠을 start 시각에 출발시킨다 (레버가 내려가는 동안 기다린다). */
    private void startSpin(ServerLevel sl, long start) {
        from = restingAngle();
        result = RNG.nextInt(game().segments);
        offset = (RNG.nextDouble() * 2 - 1) * WheelSpin.MAX_OFFSET;
        spinStart = start;
        phase = SPINNING;
        Vec3 c = wheelCenter(0);
        sl.playSound(null, c.x, c.y, c.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.BLOCKS, 0.55f, 0.6f);
        for (ServerPlayer p : nearby(sl, 24)) p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.wheel.no_more_bets"));
        sync();
    }

    private void resolve(ServerLevel sl, long now) {
        phase = RESULT;
        phaseEnd = now + RESULT_TICKS;
        history.add(0, result);
        while (history.size() > HISTORY) history.remove(history.size() - 1);
        MinecraftServer server = sl.getServer();
        WheelGame game = game();
        Component text = game.resultText(result);
        Vec3 top = wheelCenter(WheelStand.R_FRAME_IN);
        sl.playSound(null, top.x, top.y, top.z, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.8f, 1.0f);

        // 사람마다 정산
        for (Map.Entry<UUID, String> e : bettors().entrySet()) {
            long staked = 0, back = 0;
            boolean jackpot = false;
            for (Bet b : bets) {
                if (!b.player.equals(e.getKey())) continue;
                staked += b.value();
                back += game.returnFor(b.spot, b.value(), result);
                jackpot |= game.hitsJackpot(b.spot, result);
            }
            CasinoBank.credit(server, e.getKey(), e.getValue(), back);
            CasinoBank.record(server, e.getKey(), e.getValue(), staked, back);
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            long net = back - staked;
            if (p != null) {
                MutableComponent line = Component.translatable(net > 0 ? "casino.newyearcountdown.result.win" : back > 0 ? "casino.newyearcountdown.result.push" : "casino.newyearcountdown.result.lose",
                        text, CasinoChips.format(staked), CasinoChips.format(back), CasinoChips.format(Math.abs(net)));
                p.sendSystemMessage(line.withStyle(net > 0 ? ChatFormatting.GOLD : back > 0 ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
                if (net > 0) notify(p, Casino.WIN, jackpot ? 1.0f : 0.8f, jackpot ? 1.15f : 1.0f);
            }
            // 큰 당첨은 주변에 알린다 (딴 사람은 위의 결과 줄로 이미 안다)
            if (net >= CasinoBank.BIG_WIN || jackpot) {
                Component msg = Component.translatable("casino.newyearcountdown.result.big", e.getValue(), text, CasinoChips.format(net)).withStyle(ChatFormatting.AQUA);
                for (ServerPlayer q : nearby(sl, 32)) if (q != p) q.sendSystemMessage(msg);
            }
        }
        // 잔치 칸(일반 ×40 / 위험 높음 ×30): 건 사람이 없어도 잔치
        if (game.jackpot(result)) {
            sl.playSound(null, top.x, top.y, top.z, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 0.9f, 1.0f);
            Vec3 c = wheelCenter(0);
            sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, c.x, c.y, c.z, 70, 0.9, 0.9, 0.3, 0.35);
            sl.sendParticles(ParticleTypes.FIREWORK, top.x, top.y + 0.2, top.z, 40, 0.6, 0.2, 0.3, 0.12);
        } else if (game.big(result)) {
            sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, top.x, top.y, top.z, 25, 0.5, 0.2, 0.2, 0.2);
        }
        sl.sendParticles(ParticleTypes.SNOWFLAKE, top.x, top.y + 0.3, top.z, 14, 0.6, 0.15, 0.3, 0.01);
        sync();
    }

    @Override
    public long chipsOf(UUID id) {
        long v = 0;
        if (phase != RESULT) for (Bet b : bets) if (b.player.equals(id)) v += b.value();
        return v;
    }

    /** 정산 전 베팅을 모두 주인에게 돌려준다 (돌림판 철거·제거). */
    public void refundAll() {
        if (!(level instanceof ServerLevel sl) || bets.isEmpty()) return;
        if (phase != RESULT) {
            for (Bet b : bets) CasinoBank.credit(sl.getServer(), b.player, b.name, b.value());
        }
        bets.clear();
        if (phase == SPINNING) phase = OPEN;
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        refundAll();
        super.preRemoveSideEffects(pos, state);
    }

    // ------------------------------------------------------------------ 도우미

    /** 일반 돌림판 배수 칸 이름: "×10 적" (색으로 칠해서). */
    public static Component kindText(int kind) {
        ChatFormatting color = switch (kind) {
            case 0 -> ChatFormatting.WHITE;
            case 1 -> ChatFormatting.BLUE;
            case 2 -> ChatFormatting.YELLOW;
            case 3 -> ChatFormatting.RED;
            case 4 -> ChatFormatting.DARK_GRAY;
            default -> ChatFormatting.GOLD;
        };
        return Component.translatable("casino.newyearcountdown.wheel.kind", WheelRules.MULT[kind],
                Component.translatable("casino.newyearcountdown.wheel.kind." + WheelRules.IDS[kind])).withStyle(color, ChatFormatting.BOLD);
    }

    /** 휠 중심에서 위로 up 만큼 올라간 자리 (월드). */
    private Vec3 wheelCenter(double up) {
        return world(WheelStand.WX, WheelStand.WY + up, WheelStand.FACE_Z + 0.1);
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
        out.putLong("lever", leverAt);
        out.putBoolean("leverOk", leverOk);
        out.putLong("spinStart", spinStart);
        out.putInt("result", result);
        out.putDouble("offset", offset);
        out.putDouble("from", from);
        out.putLong("phaseEnd", phaseEnd);
        out.putIntArray("history", history.stream().mapToInt(Integer::intValue).toArray());
        out.putInt("bv", BET_VERSION);
        ValueOutput.ValueOutputList list = out.childrenList("bets");
        for (Bet b : bets) {
            ValueOutput c = list.addChild();
            c.store("p", UUIDUtil.CODEC, b.player);
            c.putString("n", b.name);
            c.putInt("k", b.spot);
            c.putIntArray("c", b.chips);
            c.putLong("a", b.at);
        }
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        phase = in.getIntOr("phase", OPEN);
        leverAt = in.getLongOr("lever", Long.MIN_VALUE / 4);
        leverOk = in.getBooleanOr("leverOk", false);
        spinStart = in.getLongOr("spinStart", Long.MIN_VALUE / 4);
        result = in.getIntOr("result", -1);
        offset = in.getDoubleOr("offset", 0);
        from = in.getDoubleOr("from", 0);
        phaseEnd = in.getLongOr("phaseEnd", 0);
        history.clear();
        WheelGame game = game();
        for (int n : in.getIntArray("history").orElse(new int[0])) if (n >= 0 && n < game.segments) history.add(n);
        bets.clear();
        // 1.2.53 까지 일반 돌림판의 자리는 칩이 붙은 휠 칸 번호였다: 그 칸의 배수로 바꾸고 같은 사람·배수 더미는 합친다
        boolean oldFortune = !game.luck() && in.getIntOr("bv", 1) < BET_VERSION;
        for (ValueInput c : in.childrenListOrEmpty("bets")) {
            UUID id = c.read("p", UUIDUtil.CODEC).orElse(null);
            int spot = c.getIntOr("k", -1);
            if (oldFortune && spot >= 0 && spot < WheelRules.SEGMENTS) spot = WheelRules.kindAt(spot);
            if (id == null || !game.validSpot(spot)) continue;
            Bet b = betOf(id, spot);
            if (b == null) b = new Bet(id, c.getStringOr("n", ""), spot);
            int[] chips = c.getIntArray("c").orElse(new int[0]);
            for (int t = 0; t < CasinoChips.TIERS && t < chips.length; t++) b.chips[t] += Math.max(0, chips[t]);
            b.at = Math.max(b.at, c.getLongOr("a", 0));
            if (b.count() > 0 && !bets.contains(b)) bets.add(b);
        }
        if (result >= game.segments) result = -1;
        if (Math.abs(offset) > WheelSpin.MAX_OFFSET) offset = 0;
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
