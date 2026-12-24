package dev.newyear.countdown.casino;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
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
 * 볼링 레인 하나 (서버 권위). 차례인 사람이 공을 놓으면 서버가 손 떨림을 더해 끝까지 풀어 판정하고,
 * 클라이언트는 같은 값으로 BowlSim 을 다시 풀어 보여 준다. 그 뒤 기계가 쓰러진 핀을 쓸어 내고 핀을 다시 세운다.
 */
public class BowlBlockEntity extends MatchTableEntity {
    public static final int AIM = 1, ROLL = 2, CLEAR = 3;
    /** 한 번에 겨눌 수 있는 틱, 핀이 멈춘 뒤 기계가 움직이기까지, 기계가 일하는 틱. */
    public static final int AIM_TICKS = 900, PAUSE = 8, CLEAR_TICKS = 62;
    private static final SecureRandom RNG = new SecureRandom();

    /** 던진 공 하나: 그때 서 있던 핀과 자리, 공의 자리·기울기·회전·빠르기, 놓은 때의 어긋남(틱), 레인 기름. */
    public record Throw(int pins, double[] px, double[] pz, double x, double slope, double spin, double speed, float off, int oil) {
        public BowlSim sim() {
            return new BowlSim(pins, px, pz, x, slope, spin, speed, oil);
        }
    }

    /** 고른 판의 길이 (BowlRules.FRAMES 의 번호). */
    public int mode;
    /** 이번 판의 레인 기름 (BowlSim.OIL 의 번호): 모두 같은 레인에서 던진다. */
    public int oil = 1;
    /** 자리마다 던진 공의 기록. */
    public final int[][] rolls = new int[4][BowlRules.MAX_ROLLS];
    public final int[] count = new int[4];
    /** 서 있는 핀과 자리 (BowlSim 좌표). CLEAR 동안에는 기계가 세울 다음 모습이다. */
    public int pins = BowlRules.ALL;
    public final double[] px = new double[BowlRules.PINS], pz = new double[BowlRules.PINS];
    /** 겨누는 모습: 공의 자리, 기울기, 회전, 레인 앞에 서 있는지. */
    public double aimX, aimSlope, aimSpin;
    public boolean stance;
    /** 걸어 나가기 시작한 때, 공을 놓은 때, 기계가 움직이기 시작한 때, 지금 단계가 끝나는 때. */
    public long runAt = NEVER, throwAt = NEVER, clearAt = NEVER, until = NEVER;
    public Throw last;
    /** 마지막 공이 넘어뜨린 핀 수, 첫 공이었는지 (글과 축하). */
    public int knocked;
    public boolean spare;
    /** 이 레인의 최고 기록 (판 길이마다). */
    public final int[] best = new int[BowlRules.FRAMES.length];
    public final String[] bestName = {"", ""};
    /** 서버: 지금 구르는 공의 결과. */
    private BowlSim result;
    /** 클라이언트: 다시 푸는 중인 공. */
    private BowlSim shown;
    private long shownAt = NEVER;
    public int heard;

    public BowlBlockEntity(BlockPos pos, BlockState state) {
        super(Casino.BOWL.type, pos, state);
        rack();
    }

    @Override
    public String key() {
        return "bowl";
    }

    @Override
    public int maxSeats() {
        return 4;
    }

    @Override
    protected Vec3 center() {
        return world(0, 1.4, BowlTable.MASK_Z + 0.4);
    }

    public int frames() {
        return BowlRules.FRAMES[mode];
    }

    /** 자리 i 의 점수. */
    public int score(int i) {
        return BowlRules.score(rolls[i], count[i], frames());
    }

    /** 지금 차례인 사람의 프레임 번호. */
    public int frame() {
        return Math.min(frames() - 1, BowlRules.current(rolls[turn], count[turn], frames()));
    }

    /** 지금 공 다음에 던질 자리: 프레임이 남았으면 그대로, 아니면 아직 다 던지지 않은 다음 사람. 없으면 -1. */
    public int next() {
        if (turn >= seats.size()) return -1;
        int f = frameOf(turn);
        if (f < frames() && BowlRules.frames(rolls[turn], count[turn], frames())[f].count() > 0) return turn;
        for (int k = 1; k <= seats.size(); k++) {
            int i = (turn + k) % seats.size();
            if (!seats.get(i).out && frameOf(i) < frames()) return i;
        }
        return -1;
    }

    /** 던져서 구르는 (또는 막 멈춘) 공. 클라이언트가 시각에 맞춰 이어 푼다. */
    public BowlSim run() {
        if (last == null || phase != ROLL && phase != CLEAR) return null;
        if (shown == null || shownAt != throwAt) {
            shown = last.sim();
            shownAt = throwAt;
            heard = 0;
        }
        return shown;
    }

    @Override
    public boolean holding() {
        return phase == AIM;
    }

    @Override
    public void use(ServerPlayer p, ItemStack chip, Vec3 hit) {
        Vec3 l = local(hit);
        long now = level.getGameTime();
        int z = BowlTable.zone(l.x, l.y, l.z);
        if (repeated(p, now, z)) return;
        switch (z) {
            case BowlTable.TRAY -> ChipExchangeMenu.open(p, getBlockPos());
            case BowlTable.RULES -> rules(p, "bowl", 7);
            case BowlTable.MINUS, BowlTable.PLUS -> changeStake(p, z == BowlTable.PLUS ? 1 : -1, hit);
            case BowlTable.MODE -> {
                if (phase != OPEN) return;
                if (seats.size() > 1 || seats.size() == 1 && seat(p.getUUID()) == null) {
                    p.sendOverlayMessage(Component.translatableWithFallback(K + "mode_locked", "두 명이 참가한 뒤에는 바꿀 수 없습니다"));
                    return;
                }
                mode = (mode + 1) % BowlRules.FRAMES.length;
                playAt(hit, SoundEvents.UI_BUTTON_CLICK.value(), 0.35f, 1.3f);
                sync();
            }
            case BowlTable.JOIN -> {
                Seat s = seat(p.getUUID());
                if (playing() && s != null) {
                    if (p.isSecondaryUseActive()) forfeit(s, now);
                    else p.sendOverlayMessage(Component.translatable(K + "quit_hint"));
                } else toggle(p, hit);
            }
            case BowlTable.START -> start(p, hit);
            default -> {
                if (phase == OPEN || phase == OVER) p.sendOverlayMessage(Component.translatable(K + "press_start"));
                else if (seat(p.getUUID()) == null) p.sendOverlayMessage(Component.translatable(K + "busy"));
            }
        }
    }

    // ------------------------------------------------------------------ 진행

    /** 핀 열 개를 새로 세운다: 진짜 기계처럼 아주 조금씩 어긋난다. */
    private void rack() {
        pins = BowlRules.ALL;
        for (int i = 0; i < BowlRules.PINS; i++) {
            px[i] = BowlSim.SPOT[i][0] + (RNG.nextDouble() - 0.5) * 0.004;
            pz[i] = BowlSim.SPOT[i][1] + (RNG.nextDouble() - 0.5) * 0.004;
        }
    }

    @Override
    protected void begin(ServerLevel sl, long now) {
        java.util.Arrays.fill(count, 0);
        for (int[] r : rolls) java.util.Arrays.fill(r, 0);
        last = null;
        turn = 0;
        oil = RNG.nextInt(BowlSim.OIL.length);
        rack();
        next(now);
    }

    private void next(long now) {
        phase = AIM;
        runAt = throwAt = clearAt = NEVER;
        stance = false;
        aimX = aimSlope = aimSpin = 0;
        until = now + AIM_TICKS;
        callTurn();
    }

    /** 레인 곁에 있으면 화면의 안내가 알려 준다. */
    @Override
    protected void callTurn() {
        Seat s = active();
        ServerPlayer p = s == null ? null : player(s.id);
        if (p != null && !BowlTable.onApproach(local(p.position()))) super.callTurn();
        else if (p != null && seats.size() > 1) notify(p, SoundEvents.NOTE_BLOCK_CHIME.value(), 0.5f, 1.4f);
    }

    private static double clamp(double v, double m) {
        return Math.max(-m, Math.min(m, v));
    }

    /** 겨누는 모습 (바뀔 때마다). 받아들였으면 true. */
    boolean aim(ServerPlayer p, BowlPackets.AimC2S a) {
        long now = level.getGameTime();
        if (phase != AIM || !myTurn(p.getUUID()) || !Double.isFinite(a.x()) || !Double.isFinite(a.slope()) || !Double.isFinite(a.spin())) return false;
        aimX = clamp(a.x(), BowlRules.SIDE);
        aimSlope = clamp(a.slope(), BowlRules.SLOPE);
        aimSpin = clamp(a.spin(), 1);
        stance = a.stance() && BowlTable.onApproach(local(p.position()));
        if (a.running() != (runAt != NEVER)) runAt = a.running() ? now : NEVER;
        return true;
    }

    /** 공을 놓았다. */
    void roll(ServerPlayer p, BowlPackets.RollC2S r) {
        long now = level.getGameTime();
        if (phase != AIM || !myTurn(p.getUUID()) || !BowlTable.onApproach(local(p.position()))) return;
        if (!Double.isFinite(r.x()) || !Double.isFinite(r.slope()) || !Double.isFinite(r.spin()) || !Float.isFinite(r.off())) return;
        active().late = 0;
        aimX = clamp(r.x(), BowlRules.SIDE);
        aimSlope = clamp(r.slope(), BowlRules.SLOPE);
        aimSpin = clamp(r.spin(), 1);
        double off = Math.max(BowlRules.SHORT - BowlRules.RELEASE, Math.min(BowlRules.LAST - BowlRules.RELEASE, r.off()));
        double slope = aimSlope + BowlRules.drift(off) + (RNG.nextDouble() + RNG.nextDouble() - 1) * BowlRules.JITTER;
        launch(new Throw(pins, px.clone(), pz.clone(), aimX, slope, aimSpin, BowlSim.SPEED * (1 + (RNG.nextDouble() * 2 - 1) * BowlRules.SPEED_JITTER), (float) off, oil), now);
    }

    private void launch(Throw t, long now) {
        last = t;
        result = t.sim();
        phase = ROLL;
        throwAt = now;
        until = now + result.finish() + PAUSE;
        if (runAt == NEVER) runAt = now - (long) BowlRules.RELEASE;
        sync();
    }

    /** 핀이 멈췄다: 점수를 적고 기계를 움직인다. */
    private void judge(ServerLevel sl, long now) {
        int stay = result.standing(), was = last.pins();
        knocked = Integer.bitCount(was) - Integer.bitCount(stay);
        spare = was != BowlRules.ALL && stay == 0;
        record(turn, knocked);
        Vec3 deck = world(0, BowlTable.LANE_Y + 0.5, BowlTable.FOUL + BowlSim.HEAD + 0.2);
        if (stay == 0) {
            playAt(deck, was == BowlRules.ALL ? Casino.BOWL_STRIKE : Casino.BOWL_SPARE, 0.9f, 1.0f);
            sl.sendParticles(ParticleTypes.FIREWORK, deck.x, deck.y, deck.z, was == BowlRules.ALL ? 18 : 9, 0.35, 0.15, 0.25, 0.07);
        }
        if (stay != 0 && !BowlRules.fresh(rolls[turn], count[turn], frames())) {
            // 남은 핀은 밀려난 자리에 그대로 다시 놓인다
            pins = stay;
            for (int i = 0; i < BowlRules.PINS; i++) if ((stay >> i & 1) != 0) {
                px[i] = result.x[i + 1];
                pz[i] = result.z[i + 1];
            }
        } else rack();
        result = null;
        phase = CLEAR;
        clearAt = now;
        until = now + CLEAR_TICKS;
        playAt(deck, Casino.BOWL_MACHINE, 0.55f, 1.0f);
        sync();
    }

    private int frameOf(int i) {
        return BowlRules.current(rolls[i], count[i], frames());
    }

    private void record(int i, int v) {
        if (count[i] < BowlRules.MAX_ROLLS) rolls[i][count[i]++] = v;
    }

    @Override
    protected void play(ServerLevel sl, long now) {
        if (now < until) return;
        if (phase == ROLL) {
            if (result == null) result = last.sim();
            result.finish();
            judge(sl, now);
        } else if (phase == CLEAR) {
            // 핀은 judge 가 이미 다음 공에 맞게 놓아 두었다
            int n = next();
            if (n < 0) end(now);
            else {
                turn = n;
                next(now);
                sync();
            }
        } else {
            // 너무 오래 던지지 않았다: 이 프레임은 0점, 거듭되면 기권으로 본다
            Seat s = active();
            if (s == null || ++s.late >= 2) {
                if (s != null) forfeit(s, now);
                return;
            }
            ServerPlayer p = player(s.id);
            if (p != null) p.sendOverlayMessage(Component.translatable(K + "too_late"));
            int f = frameOf(turn);
            while (frameOf(turn) == f && f < frames()) record(turn, 0);
            rack();
            advance(now);
        }
    }

    /** 다음 사람에게. 모두 다 던졌으면 끝. */
    private void advance(long now) {
        for (int k = 0; k < seats.size(); k++) {
            turn = (turn + 1) % seats.size();
            if (!seats.get(turn).out && frameOf(turn) < frames()) {
                rack();
                next(now);
                sync();
                return;
            }
        }
        end(now);
    }

    private void end(long now) {
        List<Seat> top = new ArrayList<>();
        int most = -1;
        for (int i = 0; i < seats.size(); i++) {
            Seat s = seats.get(i);
            if (s.out) continue;
            int v = score(i);
            if (v > best[mode]) {
                best[mode] = v;
                bestName[mode] = s.name;
            }
            if (v > most) {
                most = v;
                top.clear();
            }
            if (v == most) top.add(s);
        }
        // 혼자 한 판은 이기고 지는 것이 없다
        finish(solo() ? List.of() : top, Component.translatable("casino.newyearcountdown.bowl.result", most), now);
        if (!solo()) {
            Vec3 c = center();
            ((ServerLevel) level).sendParticles(ParticleTypes.TOTEM_OF_UNDYING, c.x, c.y, c.z, 50, 0.8, 0.4, 0.1, 0.35);
        }
    }

    @Override
    protected void left(ServerLevel sl, Seat s, long now) {
        List<Seat> stay = new ArrayList<>();
        for (Seat o : seats) if (!o.out) stay.add(o);
        if (stay.size() <= 1) {
            finish(stay, Component.translatable("casino.newyearcountdown.bowl.result.left"), now);
            return;
        }
        if (seats.get(turn) == s) {
            result = null;
            advance(now);
        }
    }

    @Override
    protected void reset() {
        last = null;
        result = null;
        stance = false;
        runAt = throwAt = clearAt = NEVER;
        java.util.Arrays.fill(count, 0);
        rack();
    }

    // ------------------------------------------------------------------ 저장·동기화

    private static void put(ValueOutput out, String key, double[] v) {
        for (int i = 0; i < v.length; i++) out.putDouble(key + i, v[i]);
    }

    private static double[] get(ValueInput in, String key) {
        double[] v = new double[BowlRules.PINS];
        for (int i = 0; i < v.length; i++) v[i] = in.getDoubleOr(key + i, 0);
        return v;
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("mode", mode);
        for (int i = 0; i < 4; i++) out.putIntArray("rolls_" + i, java.util.Arrays.copyOf(rolls[i], count[i]));
        out.putInt("oil", oil);
        out.putInt("pins", pins);
        put(out, "px", px);
        put(out, "pz", pz);
        out.putDouble("aim_x", aimX);
        out.putDouble("aim_slope", aimSlope);
        out.putDouble("aim_spin", aimSpin);
        out.putBoolean("stance", stance);
        out.putLong("run", runAt);
        out.putLong("throw", throwAt);
        out.putLong("clear", clearAt);
        out.putLong("until", until);
        out.putInt("knocked", knocked);
        out.putBoolean("spare", spare);
        out.putIntArray("best", best.clone());
        out.putString("best_0", bestName[0]);
        out.putString("best_1", bestName[1]);
        if (last == null) return;
        ValueOutput t = out.child("last");
        t.putInt("pins", last.pins);
        put(t, "px", last.px);
        put(t, "pz", last.pz);
        t.putDouble("x", last.x);
        t.putDouble("slope", last.slope);
        t.putDouble("spin", last.spin);
        t.putDouble("speed", last.speed);
        t.putFloat("off", last.off);
        t.putInt("oil", last.oil);
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        mode = Math.floorMod(in.getIntOr("mode", 0), BowlRules.FRAMES.length);
        for (int i = 0; i < 4; i++) {
            int[] r = in.getIntArray("rolls_" + i).orElse(new int[0]);
            count[i] = Math.min(r.length, BowlRules.MAX_ROLLS);
            for (int k = 0; k < BowlRules.MAX_ROLLS; k++) rolls[i][k] = k < count[i] ? Math.max(0, Math.min(BowlRules.PINS, r[k])) : 0;
        }
        turn = Math.max(0, Math.min(3, turn));
        oil = Math.floorMod(in.getIntOr("oil", 1), BowlSim.OIL.length);
        pins = in.getIntOr("pins", BowlRules.ALL) & BowlRules.ALL;
        System.arraycopy(get(in, "px"), 0, px, 0, px.length);
        System.arraycopy(get(in, "pz"), 0, pz, 0, pz.length);
        aimX = in.getDoubleOr("aim_x", 0);
        aimSlope = in.getDoubleOr("aim_slope", 0);
        aimSpin = in.getDoubleOr("aim_spin", 0);
        stance = in.getBooleanOr("stance", false);
        runAt = in.getLongOr("run", NEVER);
        throwAt = in.getLongOr("throw", NEVER);
        clearAt = in.getLongOr("clear", NEVER);
        until = in.getLongOr("until", NEVER);
        knocked = in.getIntOr("knocked", 0);
        spare = in.getBooleanOr("spare", false);
        DartsBlockEntity.copy(in, "best", best);
        bestName[0] = in.getStringOr("best_0", "");
        bestName[1] = in.getStringOr("best_1", "");
        last = in.child("last").map(t -> new Throw(t.getIntOr("pins", 0), get(t, "px"), get(t, "pz"), t.getDoubleOr("x", 0), t.getDoubleOr("slope", 0),
                t.getDoubleOr("spin", 0), t.getDoubleOr("speed", BowlSim.SPEED), t.getFloatOr("off", 0), Math.floorMod(t.getIntOr("oil", 1), BowlSim.OIL.length))).orElse(null);
    }
}
