package dev.newyear.countdown.casino;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * 칩 밀어내기 한 대 (서버 권위). 칩 한 닢(25칩)을 넣으면 판 위에 떨어지고, 밀려서 앞으로 떨어진 칩은 그때 넣던 사람의 것이다.
 *
 * <p>기계에서 나오는 칩은 모두 누군가 넣은 칩이다. 양옆 틈으로 빠진 칩은 기계가 모으는데, 넣은 칩의 5% 만 남기고
 * 나머지는 다이아·네더라이트 칩으로 바꿔 다시 떨어뜨린다. 그래서 오래 보면 넣은 칩의 95% 를 넘게 나올 수 없다.
 * 앞사람이 쌓아 두고 간 더미는 그대로 남는다.</p>
 *
 * <p>칩의 움직임(PusherSim)은 서버와 클라이언트가 똑같이 셈하고, 칩을 넣을 때와 떨어질 때마다 서버의 상태를 다시 보낸다.</p>
 */
public class PusherBlockEntity extends CasinoTableEntity {
    /** 한 닢의 값과, 칩 종류마다의 칩 단계 (금 · 다이아 · 네더라이트). */
    public static final int COST = 25, HOUSE_PERCENT = 5;
    public static final int[] TIER = {2, 3, 4};
    /** 이만큼 넣지 않으면 자리를 비운 것으로 본다. 넣는 사이의 가장 짧은 틈. */
    public static final int LEAVE_TICKS = 160, GAP = 5, FALL_TICKS = 16;
    private static final String K = "casino.newyearcountdown.pusher.";
    private static final SecureRandom RNG = new SecureRandom();

    /** 기계를 떠난 칩 (클라이언트가 떨어지는 모습을 그린다). */
    public record Fall(int kind, float x, float z, float y, long tick, boolean won) {}

    public final PusherSim sim = new PusherSim();
    /** 지금 넣고 있는 사람, 마지막으로 넣은 때, 이번에 넣은 칩과 떨어진 칩. */
    public UUID user;
    public String userName = "";
    public long lastAt = NEVER, in, won;
    /** 옆으로 빠져 모인 칩 × 100, 다음에 떨어뜨릴 덤의 종류. */
    private long fund;
    private int bonus = 1;
    public final List<Fall> falls = new ArrayList<>();
    private long seen = NEVER;
    /** 클라이언트: 투입구가 지금 있는 x 와 그때의 시각. */
    public double spoutX, spoutAt;

    public PusherBlockEntity(BlockPos pos, BlockState state) {
        super(Casino.PUSHER.type, pos, state);
    }

    static long value(int kind) {
        return CasinoChips.VALUES[TIER[Math.max(0, Math.min(TIER.length - 1, kind))]];
    }

    /** 다른 사람이 쓰고 있는지. */
    public boolean busy(UUID id, long now) {
        return user != null && !user.equals(id) && now - lastAt < LEAVE_TICKS;
    }

    @Override
    public void use(ServerPlayer p, ItemStack chip, Vec3 hit) {
        Vec3 l = local(hit), eye = local(p.getEyePosition());
        long now = level.getGameTime();
        int z = PusherTable.zone(l.x, l.y, l.z);
        boolean held = repeated(p, now, z);
        if (z == PusherTable.TRAYS) {
            if (!held) ChipExchangeMenu.open(p, getBlockPos());
        } else if (z == PusherTable.SIGN) {
            if (!held) rules(p, "pusher", 6, COST);
        } else insert(p, PusherTable.aim(eye.x, eye.z, l.x, l.z), now);
    }

    private void insert(ServerPlayer p, double x, long now) {
        if (busy(p.getUUID(), now)) {
            p.sendOverlayMessage(Component.translatable(K + "busy", userName));
            return;
        }
        if (now - lastAt < GAP) return;
        if (sim.n + sim.queued > PusherSim.MAX - 8) {
            p.sendOverlayMessage(Component.translatable(K + "full"));
            return;
        }
        if (!CasinoBank.pay(p, COST)) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.zone.cant_afford", CasinoChips.format(COST)));
            return;
        }
        if (!p.getUUID().equals(user) || now - lastAt >= LEAVE_TICKS) {
            in = 0;
            won = 0;
        }
        user = p.getUUID();
        userName = p.getGameProfile().name();
        lastAt = now;
        in += COST;
        sim.advance(now, this::left);
        sim.drop(now + PusherSim.DROP_TICKS, (float) (x + (RNG.nextDouble() - 0.5) * 0.02), 0);
        fund -= COST * HOUSE_PERCENT;
        if (fund >= value(bonus) * 100 && RNG.nextInt(3) == 0 && sim.drop(now + PusherSim.DROP_TICKS + 14, (float) ((RNG.nextDouble() - 0.5) * 0.3), bonus)) {
            fund -= value(bonus) * 100;
            bonus = RNG.nextInt(5) == 0 ? 2 : 1;
            playAt(world(0, PusherTable.SPOUT_Y, PusherSim.CHUTE), net.minecraft.sounds.SoundEvents.NOTE_BLOCK_CHIME.value(), 0.6f, 1.3f);
        }
        CasinoBank.record(level.getServer(), user, userName, COST, 0);
        playAt(world(0, 1.4, PusherTable.GLASS_Z), Casino.CHIP, 0.55f, 1.15f + level.getRandom().nextFloat() * 0.15f);
        sync();
    }

    /** 칩 하나가 기계를 떠났다 (서버). */
    private void left(int kind, float x, float z, float y, boolean out) {
        long v = value(kind);
        if (!out || user == null || level.getGameTime() - lastAt >= LEAVE_TICKS) {
            fund += v * 100;
            return;
        }
        won += v;
        dropped += v;
        CasinoBank.credit(level.getServer(), user, userName, v);
        CasinoBank.recordReturn(level.getServer(), user, userName, v, won - in);
        if (kind == 2) {
            Vec3 c = world(x, 0.6, PusherTable.FRONT + 0.1);
            ((ServerLevel) level).sendParticles(ParticleTypes.TOTEM_OF_UNDYING, c.x, c.y, c.z, 24, 0.2, 0.2, 0.1, 0.2);
            ServerPlayer p = player(user);
            if (p != null) notify(p, Casino.WIN, 0.8f, 1.0f);
        }
    }

    private long dropped;

    @Override
    protected void tick(ServerLevel sl, long now) {
        if (sim.n == 0 && sim.queued == 0) fill(now);
        if (user != null && now - lastAt == LEAVE_TICKS) CasinoRescue.check(sl.getServer(), user);
        if (sim.asleep()) return;
        dropped = 0;
        sim.advance(now, this::left);
        if (dropped > 0) {
            ServerPlayer p = player(user);
            playAt(world(0, 0.5, PusherTable.FRONT), Casino.CHIP, 0.7f, 0.85f + level.getRandom().nextFloat() * 0.1f);
            if (dropped >= COST * 3) playAt(world(0, 0.5, PusherTable.FRONT), Casino.CHIP, 0.6f, 1.05f);
            if (p != null) p.sendOverlayMessage(Component.translatable(K + "won", CasinoChips.format(dropped)).withStyle(dropped >= COST * 4 ? ChatFormatting.GOLD : ChatFormatting.YELLOW));
            sync();
        } else if (sim.asleep()) sync();
    }

    /** 새 기계: 칩을 여러 번 넣어 본 것처럼 더미를 쌓아 둔다 (한 번뿐). */
    private void fill(long now) {
        PusherSim s = new PusherSim();
        Random r = new Random(RNG.nextLong());
        PusherSim.fill(s, r);
        s.moved = now - (s.tick - s.moved);
        // 판의 자리는 시각이 정하므로, 같은 위상에서 이어 간다
        s.tick = now;
        sim.copy(s);
        sync();
    }

    // ------------------------------------------------------------------ 클라이언트

    /** 그리기 전에 부른다: 지금 시각까지 셈하고, 새로 떨어진 칩을 적는다. */
    public void run(long now) {
        if (now - sim.tick > 400) {
            seen = now;
            falls.clear();
        }
        sim.advance(now, (kind, x, z, y, w) -> {
            if (sim.tick > seen) falls.add(new Fall(kind, x, z, y, sim.tick, w));
        });
        seen = Math.max(seen, sim.tick);
        falls.removeIf(f -> now - f.tick > FALL_TICKS || f.tick > now + 5);
    }

    // ------------------------------------------------------------------ 돌려주기·저장

    /** 더미의 칩에는 주인이 없다. */
    @Override
    public void refundAll() {}

    /** 방금 넣은 칩이 아직 밀리는 동안에는 다 잃은 것이 아니다. */
    @Override
    public long chipsOf(UUID id) {
        return level != null && id.equals(user) && level.getGameTime() - lastAt < LEAVE_TICKS ? COST : 0;
    }

    private static int[] bits(float[] v, int n) {
        int[] out = new int[n];
        for (int i = 0; i < n; i++) out[i] = Float.floatToRawIntBits(v[i]);
        return out;
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        int n = sim.n, q = sim.queued;
        int[] kinds = new int[n], qk = new int[q], qt = new int[q];
        for (int i = 0; i < n; i++) kinds[i] = sim.on[i] | sim.layer[i] << 4 | sim.kind[i] << 8 | sim.spin[i] << 12;
        for (int i = 0; i < q; i++) {
            qk[i] = sim.dropKind[i];
            qt[i] = (int) (sim.dropAt[i] - sim.tick);
        }
        // x·y·z 는 블록 엔티티의 좌표가 쓰는 이름이라 겹치면 지워진다
        out.putIntArray("chip_x", bits(sim.x, n));
        out.putIntArray("chip_z", bits(sim.z, n));
        out.putIntArray("chip_y", bits(sim.y, n));
        out.putIntArray("k", kinds);
        out.putIntArray("qx", bits(sim.dropX, q));
        out.putIntArray("qk", qk);
        out.putIntArray("qt", qt);
        out.putLong("tick", sim.tick);
        out.putLong("moved", sim.moved);
        if (user != null) out.store("user", UUIDUtil.CODEC, user);
        out.putString("name", userName);
        out.putLong("last", lastAt);
        out.putLong("in", in);
        out.putLong("won", won);
        out.putLong("fund", fund);
        out.putInt("bonus", bonus);
    }

    private static void floats(ValueInput in, String key, float[] to) {
        int[] v = in.getIntArray(key).orElse(new int[0]);
        for (int i = 0; i < to.length && i < v.length; i++) {
            float f = Float.intBitsToFloat(v[i]);
            to[i] = Float.isFinite(f) ? f : 0;
        }
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        int[] kinds = in.getIntArray("k").orElse(new int[0]), qk = in.getIntArray("qk").orElse(new int[0]), qt = in.getIntArray("qt").orElse(new int[0]);
        sim.n = Math.min(PusherSim.MAX, kinds.length);
        floats(in, "chip_x", sim.x);
        floats(in, "chip_z", sim.z);
        floats(in, "chip_y", sim.y);
        // 예전에 자리를 잃고 저장된 기계: 비워 두면 새 더미로 채운다
        boolean lost = in.getIntArray("chip_x").isEmpty();
        if (lost) sim.n = 0;
        for (int i = 0; i < sim.n; i++) {
            sim.on[i] = (byte) (kinds[i] & 1);
            sim.layer[i] = (byte) Math.min(PusherSim.LAYERS - 1, kinds[i] >> 4 & 15);
            sim.kind[i] = (byte) Math.min(TIER.length - 1, kinds[i] >> 8 & 15);
            sim.spin[i] = (byte) (kinds[i] >> 12 & 3);
        }
        sim.tick = in.getLongOr("tick", 0);
        sim.moved = in.getLongOr("moved", 0);
        sim.queued = Math.min(sim.dropAt.length, Math.min(qk.length, qt.length));
        floats(in, "qx", sim.dropX);
        if (lost) sim.queued = 0;
        for (int i = 0; i < sim.queued; i++) {
            sim.dropKind[i] = (byte) qk[i];
            sim.dropAt[i] = sim.tick + qt[i];
        }
        sim.still();
        user = in.read("user", UUIDUtil.CODEC).orElse(null);
        userName = in.getStringOr("name", "");
        lastAt = in.getLongOr("last", NEVER);
        this.in = in.getLongOr("in", 0);
        won = in.getLongOr("won", 0);
        fund = in.getLongOr("fund", 0);
        bonus = Math.max(1, Math.min(2, in.getIntOr("bonus", 1)));
    }
}
