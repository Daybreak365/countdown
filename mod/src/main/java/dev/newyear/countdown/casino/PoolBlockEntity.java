package dev.newyear.countdown.casino;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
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
 * 당구대 하나 (서버 권위). 차례인 사람이 큐를 잡고 겨눈 방향·세기·당점을 보내면 서버가 공을 굴려(PoolSim) 판정하고(PoolRules),
 * 클라이언트는 같은 계산으로 굴러가는 모습을 그린다. 혼자면 눈사람이 상대한다.
 */
public class PoolBlockEntity extends MatchTableEntity {
    public static final int AIM = 1, ROLL = 2;
    /** 큐를 내질러 큐볼에 닿기까지, 공이 멈춘 뒤 다음 차례까지, 사람끼리일 때와 눈사람과 할 때 한 번에 쓸 수 있는 틱. */
    public static final int STRIKE = 3, PAUSE = 10, AIM_TICKS = 1200, SOLO_TICKS = 6000;
    private static final int THINK = 14, PRACTICE = 34;
    private static final String P = "casino.newyearcountdown.pool.";
    private static final SecureRandom RNG = new SecureRandom();

    /** 공의 자리 (경기면 좌표). ROLL 동안은 치기 직전의 자리다. */
    public final double[] x = new double[PoolSim.BALLS], z = new double[PoolSim.BALLS];
    public final boolean[] on = new boolean[PoolSim.BALLS];
    /** 자리마다의 공 무리. */
    public final int[] group = new int[2];
    /** 처음 치기인지, 큐볼을 옮길 수 있는지. */
    public boolean breaking = true, inHand;
    /** 마지막으로 친 것. */
    public PoolSim.Shot shot = new PoolSim.Shot(1, 0, 0, 0, 0);
    public long shotAt = NEVER, until = NEVER;

    // 겨누는 모습 (자주 바뀌므로 따로 보낸다)
    public double aimX = 1, aimZ;
    public float pull, side, top;
    /** 당구대에 몸을 숙이고 큐를 겨누는 중인지. */
    public boolean stance;

    private PoolSim.Run run;
    private long runAt = NEVER;
    /** 서버: 눈사람이 칠 것. 클라이언트: 치기 전 공의 모습과 소리를 낸 데까지. */
    private PoolAi.Plan plan;
    private long planAt;
    public float[] turnNow = PoolSim.upright();
    public int heard;
    public long heardAt = NEVER;

    public PoolBlockEntity(BlockPos pos, BlockState state) {
        super(Casino.POOL.type, pos, state);
        reset();
    }

    @Override
    public String key() {
        return "pool";
    }

    @Override
    public int maxSeats() {
        return 2;
    }

    @Override
    protected Vec3 center() {
        return world(0, PoolTable.TOP + 0.1, PoolTable.CZ);
    }

    /** 이번(마지막) 치기의 길. draw = 그릴 것까지. */
    public PoolSim.Run run(boolean draw) {
        if (run == null || runAt != shotAt) {
            run = PoolSim.run(x, z, on, shot, draw, turnNow);
            runAt = shotAt;
        }
        return run;
    }

    /** 지금 차례의 무리 (안 정해졌으면 OPEN). */
    public int activeGroup() {
        return turn >= 0 && turn < 2 ? group[turn] : PoolRules.OPEN;
    }

    @Override
    public void use(ServerPlayer p, ItemStack chip, Vec3 hit) {
        Vec3 l = local(hit);
        long now = level.getGameTime();
        int k = PoolTable.zone(l.x, l.y, l.z);
        if (repeated(p, now, k)) return;
        Seat me = seat(p.getUUID());
        switch (k) {
            case PoolTable.TRAY -> ChipExchangeMenu.open(p, getBlockPos());
            case PoolTable.RULES -> rules(p, "pool", 8);
            case PoolTable.MINUS, PoolTable.PLUS -> {
                if (!playing()) changeStake(p, k == PoolTable.PLUS ? 1 : -1, hit);
            }
            case PoolTable.JOIN -> {
                if (playing() && me != null) {
                    if (p.isSecondaryUseActive()) forfeit(me, now);
                    else p.sendOverlayMessage(Component.translatable(K + "quit_hint"));
                } else toggle(p, hit);
            }
            case PoolTable.START -> start(p, hit);
            default -> {
                // 내 차례에 당구대를 누르면 클라이언트가 큐를 잡는다
                if (!playing()) p.sendOverlayMessage(Component.translatable(K + "press_start"));
                else if (!myTurn(p.getUUID()) && active() != null) p.sendOverlayMessage(Component.translatable(K + "turn_of", active().name));
            }
        }
    }

    // ------------------------------------------------------------------ 진행

    @Override
    protected void begin(ServerLevel sl, long now) {
        if (seats.size() == 1) seats.add(new Seat(SNOWMAN, ""));
        reset();
        Arrays.fill(group, PoolRules.OPEN);
        PoolSim.rack(x, z, RNG.nextLong());
        breaking = inHand = true;
        // 사람끼리는 누가 먼저 칠지 뽑는다. 눈사람은 양보한다
        turn = solo() ? 0 : RNG.nextInt(2);
        next(now);
    }

    private void next(long now) {
        phase = AIM;
        stance = false;
        pull = side = top = 0;
        plan = null;
        until = now + (solo() ? SOLO_TICKS : AIM_TICKS);
        // 놓치지 않게 처음에는 가장 가까운 칠 만한 공 쪽을 본다
        int near = -1;
        for (int b = 1; b < PoolSim.BALLS; b++) if (on[b] && (breaking || PoolRules.legal(on, activeGroup(), b)) && (near < 0 || d2(b) < d2(near))) near = b;
        if (breaking) near = 1;
        if (near > 0) point(x[near] - x[0], z[near] - z[0]);
        callTurn();
    }

    private double d2(int b) {
        return (x[b] - x[0]) * (x[b] - x[0]) + (z[b] - z[0]) * (z[b] - z[0]);
    }

    private boolean point(double dx, double dz) {
        double l = Math.sqrt(dx * dx + dz * dz);
        if (!(l > 1e-6) || !Double.isFinite(l)) return false;
        aimX = dx / l;
        aimZ = dz / l;
        return true;
    }

    /** 겨누는 모습이 바뀌었다. 보여 줄 만하면 true. */
    boolean aim(ServerPlayer p, PoolPackets.AimC2S a) {
        if (phase != AIM || !myTurn(p.getUUID()) || !Float.isFinite(a.pull()) || !Float.isFinite(a.side()) || !Float.isFinite(a.top()) || !point(a.dx(), a.dz())) return false;
        stance = a.stance();
        pull = clamp(a.pull(), 0, 1);
        side = clamp(a.side(), -1, 1);
        top = clamp(a.top(), -1, 1);
        putCue(a.cueX(), a.cueZ());
        return true;
    }

    private void putCue(double cx, double cz) {
        if (!inHand || !PoolSim.canPlace(x, z, on, cx, cz, breaking)) return;
        x[0] = cx;
        z[0] = cz;
    }

    void shoot(ServerPlayer p, PoolPackets.ShootC2S s) {
        if (phase != AIM || !myTurn(p.getUUID()) || !Float.isFinite(s.power()) || !Float.isFinite(s.side()) || !Float.isFinite(s.top()) || !point(s.dx(), s.dz())) return;
        putCue(s.cueX(), s.cueZ());
        active().late = 0;
        strike(new PoolSim.Shot(aimX, aimZ, clamp(s.power(), 0.02f, 1), clamp(s.side(), -1, 1), clamp(s.top(), -1, 1)));
    }

    private void strike(PoolSim.Shot s) {
        shot = s;
        shotAt = level.getGameTime();
        phase = ROLL;
        stance = true;
        inHand = false;
        until = shotAt + STRIKE + run(false).ticks() + PAUSE;
        sync();
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    @Override
    protected void play(ServerLevel sl, long now) {
        if (phase == ROLL) {
            if (now >= until) settleShot(now);
            return;
        }
        Seat s = active();
        if (s == null) return;
        if (s.snowman()) {
            snowman(sl, now);
            return;
        }
        if (now < until) return;
        if (solo() || ++s.late >= 3) {
            forfeit(s, now);
            return;
        }
        // 시간을 넘기면 반칙: 상대가 큐볼을 놓고 친다
        tell(PoolRules.TIME, s);
        hand(now);
    }

    /** 눈사람: 잠깐 생각하고, 큐를 겨눠 몇 번 흔들어 본 뒤 친다. */
    private void snowman(ServerLevel sl, long now) {
        long start = until - SOLO_TICKS;
        if (plan == null) {
            if (now < start + THINK) return;
            plan = PoolAi.plan(x, z, on, activeGroup(), breaking, inHand, new Random(RNG.nextLong()));
            planAt = now;
            if (inHand) {
                x[0] = plan.x();
                z[0] = plan.z();
            }
            point(plan.shot().dx(), plan.shot().dz());
            stance = true;
            sync();
        } else if (now >= planAt + PRACTICE) {
            PoolSim.Shot s = plan.shot();
            plan = null;
            strike(s);
        }
    }

    /** 공이 멈췄다: 판정하고 다음 차례로. */
    private void settleShot(long now) {
        PoolSim.Run r = run(false);
        PoolRules.Verdict v = PoolRules.judge(on, activeGroup(), breaking, r);
        System.arraycopy(r.x, 0, x, 0, PoolSim.BALLS);
        System.arraycopy(r.z, 0, z, 0, PoolSim.BALLS);
        System.arraycopy(r.on, 0, on, 0, PoolSim.BALLS);
        Seat s = active(), o = seats.get(1 - turn);
        if (v.won() || v.lost()) {
            Component how = Component.translatable(P + (v.won() ? "result.eight" : v.foul() == PoolRules.CLEAN ? "result.early" : "result.eight_foul"));
            end(v.won() ? s : o, how, now);
            return;
        }
        if (v.spot()) spot(PoolSim.EIGHT, PoolSim.FOOT);
        if (activeGroup() == PoolRules.OPEN && v.group() != PoolRules.OPEN) {
            group[turn] = v.group();
            group[1 - turn] = 3 - v.group();
            for (int i = 0; i < 2; i++) say(seats.get(i), Component.translatable(P + "group." + group[i]));
        }
        breaking = false;
        if (v.foul() != PoolRules.CLEAN) {
            tell(v.foul(), s);
            hand(now);
            return;
        }
        inHand = false;
        if (!v.again()) turn = 1 - turn;
        next(now);
        sync();
    }

    /** 반칙: 상대가 큐볼을 아무 데나 놓고 친다. */
    private void hand(long now) {
        turn = 1 - turn;
        breaking = false;
        if (!on[0]) {
            on[0] = false;
            spot(PoolSim.CUE, PoolSim.HEAD);
        }
        inHand = true;
        next(now);
        sync();
    }

    /** 공을 가운데 줄의 at 에서 가장 가까운 빈자리에 놓는다. */
    private void spot(int ball, double at) {
        on[ball] = false;
        for (int i = 0; i < 80; i++) {
            double px = at + (i % 2 == 0 ? 1 : -1) * (i + 1) / 2 * 0.02;
            if (Math.abs(px) > PoolSim.HX - 0.05) continue;
            boolean free = true;
            for (int b = 0; b < PoolSim.BALLS; b++) free &= !on[b] || (x[b] - px) * (x[b] - px) + z[b] * z[b] > 4.05 * PoolSim.R * PoolSim.R;
            if (!free) continue;
            at = px;
            break;
        }
        x[ball] = at;
        z[ball] = 0;
        on[ball] = true;
    }

    private void tell(int foul, Seat s) {
        Component why = Component.translatable(P + "foul." + foul);
        Seat o = seats.get(1 - seats.indexOf(s));
        say(s, Component.translatable(P + "foul.mine", why));
        say(o, Component.translatable(P + "foul.theirs", why));
    }

    private void say(Seat s, Component c) {
        ServerPlayer p = s == null ? null : player(s.id);
        if (p != null) p.sendSystemMessage(c.copy().withStyle(net.minecraft.ChatFormatting.AQUA));
    }

    private void end(Seat winner, Component how, long now) {
        stance = false;
        finish(List.of(winner), Component.translatable(P + "result", how), now);
        if (winner.snowman()) return;
        Vec3 c = center();
        ((ServerLevel) level).sendParticles(ParticleTypes.TOTEM_OF_UNDYING, c.x, c.y + 0.4, c.z, 50, 0.8, 0.2, 0.4, 0.25);
    }

    @Override
    protected void left(ServerLevel sl, Seat s, long now) {
        for (Seat o : seats) if (o != s) {
            end(o, Component.translatable(P + "result.left"), now);
            return;
        }
        refundAll();
    }

    @Override
    protected void reset() {
        Arrays.fill(on, true);
        PoolSim.rack(x, z, 2027);
        breaking = true;
        inHand = stance = false;
        shotAt = NEVER;
        plan = null;
        run = null;
        aimX = 1;
        aimZ = 0;
        pull = 0;
    }

    // ------------------------------------------------------------------ 저장·동기화

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        int mask = 0;
        ValueOutput.ValueOutputList list = out.childrenList("balls");
        for (int i = 0; i < PoolSim.BALLS; i++) {
            if (on[i]) mask |= 1 << i;
            ValueOutput c = list.addChild();
            c.putDouble("bx", x[i]);
            c.putDouble("bz", z[i]);
        }
        out.putInt("on", mask);
        out.putIntArray("group", group.clone());
        out.putBoolean("breaking", breaking);
        out.putBoolean("in_hand", inHand);
        out.putBoolean("stance", stance);
        out.putDouble("aim_x", aimX);
        out.putDouble("aim_z", aimZ);
        out.putDouble("shot_x", shot.dx());
        out.putDouble("shot_z", shot.dz());
        out.putDouble("power", shot.power());
        out.putDouble("side", shot.side());
        out.putDouble("top", shot.top());
        out.putLong("shot", shotAt);
        out.putLong("until", until);
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        // 바로 앞에 굴린 공이 멈춘 모습을 이어받는다 (클라이언트)
        if (run != null && runAt == shotAt && run.turn(1e9) != null) turnNow = run.turn(1e9);
        int i = 0, mask = in.getIntOr("on", 0xFFFF);
        for (ValueInput c : in.childrenListOrEmpty("balls")) {
            if (i >= PoolSim.BALLS) break;
            x[i] = c.getDoubleOr("bx", 0);
            z[i] = c.getDoubleOr("bz", 0);
            on[i] = (mask >> i & 1) != 0;
            i++;
        }
        DartsBlockEntity.copy(in, "group", group);
        breaking = in.getBooleanOr("breaking", true);
        inHand = in.getBooleanOr("in_hand", false);
        stance = in.getBooleanOr("stance", false);
        aimX = in.getDoubleOr("aim_x", 1);
        aimZ = in.getDoubleOr("aim_z", 0);
        shot = new PoolSim.Shot(in.getDoubleOr("shot_x", 1), in.getDoubleOr("shot_z", 0), in.getDoubleOr("power", 0), in.getDoubleOr("side", 0), in.getDoubleOr("top", 0));
        long at = in.getLongOr("shot", NEVER);
        if (at != shotAt) run = null;
        shotAt = at;
        until = in.getLongOr("until", NEVER);
        if (phase != AIM) pull = 0;
    }
}
