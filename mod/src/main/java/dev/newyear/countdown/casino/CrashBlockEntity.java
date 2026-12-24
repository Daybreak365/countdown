package dev.newyear.countdown.casino;

import dev.newyear.countdown.ModSounds;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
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
 * 불꽃 크래시 한 판의 진행 (서버 권위).
 *
 * 열림(OPEN) — 누구나 난간에 칩을 놓는다. 첫 칩 뒤 15초에, 또는 건 사람이 모두 "발사"를 누르면 마감한다.
 * → 비행(FLY): 도화선이 타고 불꽃이 0.5배에서 떠나 오르내린다(CrashFlight). 건 사람은 우클릭한 순간의 배수로 바로 받는다. 모두 내리면 남은 길을 빨리 감아 보여 준다.
 * → 끝(BURST): 큰 불꽃이 터지고, 그때까지 내리지 못한 칩은 잃는다.
 * 비행은 떠날 때 모두 정해지지만, 앞으로 꺾일 곳과 터질 때는 클라이언트에 보내지 않는다 (getUpdateTag 에서 뺀다). 내린 순간도 서버가 판정한다.
 */
public class CrashBlockEntity extends ZoneTableEntity {
    public static final int OPEN = 0, FLY = 1, BURST = 2;
    public static final int FUSE_TICKS = 24, HISTORY = 12;
    private static final int[] BURST_TICKS = {60, 84, 130, 210};
    private static final SecureRandom RNG = new SecureRandom();
    private static final String K = "casino.newyearcountdown.crash.";

    public int phase = OPEN;
    /** 불꽃이 떠난 시각(도화선이 다 탄 때), 터진 시각, 다음 판이 열리는 시각. */
    public long flyAt = NEVER, burstAt = NEVER, phaseEnd;
    /** 모두 내린 때 (떠난 뒤 틱, 없으면 -1). */
    public long rushAt = -1;
    /** 지난 판이 터진 배수 × 100, 불꽃 모양의 씨앗. */
    public int lastCents = 100, seed;
    /** 내린 사람과 그때 (떠난 뒤 틱). */
    public final Map<UUID, Integer> outs = new HashMap<>();
    public final List<Integer> history = new ArrayList<>();
    /** 꺾인 곳들 (CrashFlight.turns). 서버는 앞일까지 알고, 클라이언트는 지나온 것만 안다. */
    public int[] turns = {};
    /** 끝나는 틱과, 터지지 않고 끝까지 가는지 (클라이언트에는 끝난 뒤에야 온다, 그 전에는 -1). */
    public int end = -1;
    public boolean top;
    /** 알린 꺾임의 수. 예전 규칙으로 저장된 판이면 첫 틱에 칩을 돌려준다. */
    private int told;
    private boolean old;
    /** 클라이언트가 이 기계의 작은 불꽃 쇼를 달아 두는 자리. */
    public Object fx;

    /** 날고 있는 불꽃들. */
    private static final Set<CrashBlockEntity> FLYING = Collections.newSetFromMap(new WeakHashMap<>());

    static void init() {
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            for (CrashBlockEntity be : List.copyOf(FLYING)) if (!be.isRemoved() && be.level != null && be.level.getServer() == server) be.stopping();
            FLYING.clear();
        });
    }

    public CrashBlockEntity(BlockPos pos, BlockState state) {
        super(Casino.CRASH.type, pos, state);
    }

    @Override
    public String key() {
        return "crash";
    }

    @Override
    public int zones() {
        return 1;
    }

    @Override
    public boolean open() {
        return phase == OPEN;
    }

    @Override
    public boolean settled() {
        return phase == BURST;
    }

    @Override
    public long maxStake() {
        return CrashRules.MAX_STAKE;
    }

    @Override
    protected int betTicks() {
        return 300;
    }

    @Override
    protected double[] spot(int zone, double x, double z, List<double[]> taken) {
        return CrashTable.stackSpot(x, z, taken);
    }

    @Override
    public Component zoneName(int zone) {
        return Component.translatable(K + "zone");
    }

    @Override
    public int[] zone(Vec3 h) {
        return new int[]{CrashTable.zone(h.x, h.y, h.z), 0};
    }

    /** 떠난 뒤 흐른 틱 (빨리 감기까지 넣은 것). time 은 소수 가능. */
    public double flown(double time) {
        double t = CrashRules.flown(time - flyAt, rushAt);
        return phase == BURST && end >= 0 ? Math.min(t, end) : t;
    }

    public int cents(double t) {
        return CrashFlight.cents(turns, t);
    }

    /** 새로 꺾였으면 소리를 내고 true. */
    private boolean turned(long e) {
        int n = CrashFlight.known(turns, e);
        if (n == told) return false;
        double[] r = CrashFlight.rocket(turns, seed, e);
        if (CrashFlight.factor(turns[n - 1]) < 1) {
            playAt(world(r[0], r[1], r[2]), Casino.PINBALL_DRAIN, 0.9f, 0.9f);
            playAt(world(r[0], r[1], r[2]), ModSounds.FW_CRACKLE, 0.3f, 1.5f);
        } else playAt(world(r[0], r[1], r[2]), ModSounds.FW_LIFT, 0.5f, 1.8f);
        told = n;
        return true;
    }

    /** 이 사람이 아직 타고 있는지 (걸었고, 내리지 않았고, 터지지 않았다). */
    public boolean riding(UUID id) {
        Bet b = betOf(id, 0);
        return phase == FLY && b != null && b.back < 0;
    }

    @Override
    public void use(ServerPlayer p, ItemStack chip, Vec3 hit) {
        Vec3 l = local(hit);
        long now = level.getGameTime();
        boolean held = repeated(p, now, 0);
        if (phase == FLY) {
            if (!held) cashOut(p, now);
            else if (riding(p.getUUID()) && now >= flyAt) p.sendOverlayMessage(Component.translatableWithFallback(K + "release", "손을 뗐다가 다시 누르면 내립니다"));   // 계속 누르고 있던 손: 한 번 떼야 내린다
            return;
        }
        int z = CrashTable.zone(l.x, l.y, l.z);
        if (z == CrashTable.PANELS) {
            if (!held) sendRules(p);
            return;
        }
        long stake = stakeOf(p.getUUID());
        if (p.isSecondaryUseActive() || Casino.tierOf(chip) >= 0 && (z == CrashTable.RAIL || stake == 0) || !open()) useZone(p, chip, 0, l, hit, held);
        else if (held) return;
        else if (stake > 0) vote(p, world(0, CrashTable.TOP + 0.3, 0));
        else if (againValue(p.getUUID()) > 0) betAgain(p, hit);
        else useZone(p, chip, 0, l, hit, false);
    }

    private void cashOut(ServerPlayer p, long now) {
        Bet b = betOf(p.getUUID(), 0);
        if (b == null || b.back >= 0) {
            p.sendOverlayMessage(Component.translatable(K + (b == null ? "watching" : "already")));
            return;
        }
        long e = now - flyAt;
        if (e < 0) return;
        if (e >= end) {
            burst(now);   // 이 틱에 이미 터졌다
            return;
        }
        turned(e);
        pay(b, (int) e);
        boolean all = true;
        for (Bet o : bets) all &= o.back >= 0;
        if (all) rushAt = e;
        sync();
    }

    private void pay(Bet b, int e) {
        int cents = cents(e);
        b.back = CrashRules.returned(b.value(), cents);
        outs.put(b.player, e);
        settle(b.player, b.name, b.value(), b.back, Component.translatable(K + "result.out", CrashRules.format(cents)));
        playAt(world(b.x, CrashTable.TOP + 0.6, b.z), ModSounds.FW_BURST_NEAR, 0.28f, 1.7f);
        playAt(world(b.x, CrashTable.TOP + 0.6, b.z), SoundEvents.NOTE_BLOCK_CHIME.value(), 0.5f, 1.2f);
    }

    // ------------------------------------------------------------------ 진행

    @Override
    protected void tick(ServerLevel sl, long now) {
        FLYING.remove(this);
        if (phase == FLY) FLYING.add(this);
        if (old) {
            old = false;
            if (phase == FLY) {
                refundAll();
                sync();
                return;
            }
        }
        if (phase == OPEN) {
            if (!due(now, world(0, CrashTable.TOP + 0.3, 0))) return;
            closeBets();
            phase = FLY;
            flyAt = now + FUSE_TICKS;
            rushAt = -1;
            outs.clear();
            CrashFlight f = CrashFlight.plan(RNG);
            turns = f.turns();
            end = f.end();
            top = f.top();
            told = 0;
            seed = RNG.nextInt(1 << 20);
            playAt(world(0, CrashTable.LAUNCH_Y, 0), ModSounds.FW_SPARKLER_LIGHT, 0.6f, 1.2f);
            sync();
        } else if (phase == FLY) {
            if (now < flyAt) return;
            if (now == flyAt) playAt(world(0, CrashTable.LAUNCH_Y, 0), ModSounds.FW_LIFT, 0.4f, 1.5f);
            long e = Math.round(flown(now));
            if (e >= end) burst(now);
            else if (e > 0 && turned(e)) sync();
        } else if (now >= phaseEnd) {
            bets.clear();
            outs.clear();
            phase = OPEN;
            deadline = -1;
            sync();
        } else if (CrashRules.tier(lastCents) == 3) {
            for (int k = 1; k < CrashTable.FINALE.length; k++) if (now == burstAt + CrashTable.FINALE[k])
                playAt(world(0, CrashTable.HOVER_Y, 0), ModSounds.FW_BURST_NEAR, 0.6f, 1.2f + 0.1f * (k % 3));
        }
    }

    private void burst(long now) {
        if (top) for (Bet b : bets) if (b.back < 0) pay(b, end);
        lastCents = cents(end);
        phase = BURST;
        burstAt = now;
        int tier = CrashRules.tier(lastCents);
        phaseEnd = now + BURST_TICKS[tier];
        history.add(lastCents);
        while (history.size() > HISTORY) history.remove(0);
        Component text = Component.translatable(K + "result.burst", CrashRules.format(lastCents));
        for (Bet b : bets) if (b.back < 0) {
            b.back = 0;
            settle(b.player, b.name, b.value(), 0, text);
        }
        double[] r = CrashFlight.rocket(turns, seed, end);
        Vec3 at = world(r[0], r[1], r[2]);
        if (tier == 0) playAt(at, ModSounds.FW_CRACKLE, 0.45f, 1.3f);
        playAt(at, ModSounds.FW_BURST_NEAR, tier == 0 ? 0.35f : 0.6f, tier == 0 ? 1.8f : 1.35f - tier * 0.08f);
        if (tier >= 2) playAt(at, ModSounds.FW_CRACKLE, 0.6f, 1.1f);
        sync();
    }

    /** 서버가 꺼진다: 날고 있던 사람은 지금 배수로 내려 준다 (다시 켜지면 돌아오기 전에 터져 버린다). */
    void stopping() {
        if (phase != FLY || level == null) return;
        long now = level.getGameTime(), e = Math.round(flown(now));
        if (now < flyAt) {
            refundAll();
            setChanged();
            return;
        }
        if (e >= end) {
            burst(now);
            return;
        }
        for (Bet b : bets) if (b.back < 0) pay(b, (int) e);
        if (rushAt < 0) rushAt = e;
        setChanged();
    }

    @Override
    protected void onRefund() {
        phase = OPEN;
        outs.clear();
    }

    // ------------------------------------------------------------------ 저장·동기화

    /** 날고 있는 동안 클라이언트에는 앞일을 뺀 상태를 보낸다. */
    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        CompoundTag tag = super.getUpdateTag(lookup);
        if (phase == FLY) {
            tag.remove("end");
            tag.remove("top");
            tag.putIntArray("turns", Arrays.copyOf(turns, level == null ? 0 : CrashFlight.known(turns, flown(level.getGameTime()))));
        }
        return tag;
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("phase", phase);
        out.putLong("flyAt", flyAt);
        out.putLong("burstAt", burstAt);
        out.putLong("phaseEnd", phaseEnd);
        out.putLong("rushAt", rushAt);
        out.putInt("lastCents", lastCents);
        out.putInt("seed", seed);
        out.putIntArray("turns", turns.clone());
        out.putInt("end", end);
        out.putBoolean("top", top);
        out.putIntArray("history", ints(history));
        ValueOutput.ValueOutputList list = out.childrenList("outs");
        for (Map.Entry<UUID, Integer> e : outs.entrySet()) {
            ValueOutput c = list.addChild();
            c.store("p", UUIDUtil.CODEC, e.getKey());
            c.putInt("t", e.getValue());
        }
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        phase = Math.max(OPEN, Math.min(BURST, in.getIntOr("phase", OPEN)));
        flyAt = in.getLongOr("flyAt", NEVER);
        burstAt = in.getLongOr("burstAt", NEVER);
        phaseEnd = in.getLongOr("phaseEnd", 0);
        rushAt = in.getLongOr("rushAt", -1);
        lastCents = in.getIntOr("lastCents", 100);
        seed = in.getIntOr("seed", 0);
        turns = in.getIntArray("turns").orElse(new int[0]).clone();
        end = in.getIntOr("end", -1);
        top = in.getBooleanOr("top", false);
        told = 0;
        old = end < 0;
        history.clear();
        for (int h : in.getIntArray("history").orElse(new int[0])) history.add(h);
        outs.clear();
        for (ValueInput c : in.childrenListOrEmpty("outs")) c.read("p", UUIDUtil.CODEC).ifPresent(id -> outs.put(id, c.getIntOr("t", 0)));
    }
}
