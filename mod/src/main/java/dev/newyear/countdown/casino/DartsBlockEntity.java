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
 * 다트 기계 한 대 (서버 권위). 차례인 사람이 선 뒤에서 꾹 눌러 겨누고 놓으면 다트가 날아간다.
 * 어디를 겨눴는지는 클라이언트가 알려 주고, 겨눈 시간에 따른 흩어짐과 점수는 서버가 정한다. 세 발씩 던지고 차례가 넘어간다.
 */
public class DartsBlockEntity extends MatchTableEntity {
    public static final int THROW = 1, FLY = 2, SHOW = 3;
    /** 다트가 손을 떠나 판에 꽂히기까지, 다음 다트를 쥐기까지, 세 발의 합을 보여 주는 틱, 한 발에 쓸 수 있는 틱. */
    public static final int FLIGHT = 6, NEXT = 12, SHOW_TICKS = 50, THROW_TICKS = 600;
    private static final SecureRandom RNG = new SecureRandom();

    /** 꽂힌 다트: 자리와 맞힌 곳, 판에 닿은 시각. */
    public record Dart(double x, double y, int base, int mult, long at) {
        public int points() {
            return base * mult;
        }
    }

    public int mode = DartsRules.COUNT_UP, round;
    /** 자리마다 점수, 이번 차례를 시작할 때의 점수, 버스트했는지. */
    public int[] scores = new int[4];
    public int before;
    public boolean bust;
    /** 이번 차례에 꽂힌 다트 (다음 사람이 던지기 전까지 남는다). */
    public final List<Dart> darts = new ArrayList<>();
    /** 겨누기 시작한 시각 (NEVER = 안 겨눔), 손을 떠난 시각, 지금 단계가 끝나는 시각. */
    public long aimAt = NEVER, throwAt = NEVER, until = NEVER;
    /** 날아가는 다트가 꽂힐 자리. */
    public double flyX, flyY;
    /** 이 기계의 최고 기록: 카운트업 점수, 301 을 끝낸 다트 수. */
    public final int[] best = new int[DartsRules.MODES];
    public final String[] bestName = {"", ""};
    private int thrown;

    public DartsBlockEntity(BlockPos pos, BlockState state) {
        super(Casino.DARTS.type, pos, state);
    }

    @Override
    public String key() {
        return "darts";
    }

    @Override
    public int maxSeats() {
        return 4;
    }

    @Override
    protected Vec3 center() {
        return world(0, DartsTable.BOARD_Y, DartsTable.BOARD_Z + 0.1);
    }

    /** 이번 차례에 지금까지 던진 다트의 합. */
    public int turnPoints() {
        int n = 0;
        for (Dart d : darts) n += d.points();
        return n;
    }

    @Override
    public boolean holding() {
        return phase == THROW;
    }

    @Override
    public void use(ServerPlayer p, ItemStack chip, Vec3 hit) {
        Vec3 l = local(hit);
        long now = level.getGameTime();
        int z = DartsTable.zone(l.x, l.y, l.z);
        if (repeated(p, now, z)) return;
        switch (z) {
            case DartsTable.TRAY -> ChipExchangeMenu.open(p, getBlockPos());
            case DartsTable.RULES -> rules(p, "darts", 7);
            case DartsTable.MINUS, DartsTable.PLUS -> changeStake(p, z == DartsTable.PLUS ? 1 : -1, hit);
            case DartsTable.MODE -> {
                if (phase != OPEN) return;
                if (seats.size() > 1 || seats.size() == 1 && seat(p.getUUID()) == null) {
                    p.sendOverlayMessage(Component.translatableWithFallback(K + "mode_locked", "두 명이 참가한 뒤에는 바꿀 수 없습니다"));
                    return;
                }
                mode = (mode + 1) % DartsRules.MODES;
                playAt(hit, SoundEvents.UI_BUTTON_CLICK.value(), 0.35f, 1.3f);
                sync();
            }
            case DartsTable.JOIN -> {
                Seat s = seat(p.getUUID());
                if (playing() && s != null) {
                    if (p.isSecondaryUseActive()) forfeit(s, now);
                    else p.sendOverlayMessage(Component.translatable(K + "quit_hint"));
                } else toggle(p, hit);
            }
            case DartsTable.START -> start(p, hit);
            default -> {
                if (phase == OPEN || phase == OVER) p.sendOverlayMessage(Component.translatable(K + "press_start"));
                else if (!myTurn(p.getUUID())) p.sendOverlayMessage(Component.translatable(K + "turn_of", active() == null ? "" : active().name));
                else if (!DartsTable.behindLine(local(p.position()))) p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.darts.line"));
            }
        }
    }

    // ------------------------------------------------------------------ 진행

    @Override
    protected void begin(ServerLevel sl, long now) {
        round = 0;
        thrown = 0;
        for (int i = 0; i < scores.length; i++) scores[i] = DartsRules.begin(mode);
        turn = 0;
        next(now);
    }

    /** 지금 차례의 첫 다트를 기다린다. */
    private void next(long now) {
        darts.clear();
        bust = false;
        before = scores[turn];
        aimAt = throwAt = NEVER;
        phase = THROW;
        until = now + THROW_TICKS;
        callTurn();
    }

    /** 겨누기 시작했거나 그만두었다. */
    void aim(ServerPlayer p, boolean on) {
        long now = level.getGameTime();
        if (phase != THROW || !myTurn(p.getUUID()) || now < throwAt + NEXT) return;
        if (on && !DartsTable.behindLine(local(p.position()))) return;
        aimAt = on ? now : NEVER;
        sync();
    }

    /** 다트를 놓았다: (x, y) 를 겨눴고 held 틱 동안 숨을 골랐다. */
    void toss(ServerPlayer p, float x, float y, float held) {
        long now = level.getGameTime();
        if (phase != THROW || !myTurn(p.getUUID()) || now < throwAt + NEXT || !Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(held)) return;
        if (!DartsTable.behindLine(local(p.position()))) return;
        active().late = 0;
        // 고리는 던지는 사람의 화면에서 움직인다: 서버가 잠깐 멈췄어도 본 그대로 던져지게 그 컴퓨터가 잰 시간을 쓴다
        double t = Math.max(0, held), r = DartsRules.spread(t) * Math.sqrt(RNG.nextDouble()), a = RNG.nextDouble() * Math.PI * 2;
        flyX = Math.max(-1.1, Math.min(1.1, x)) + Math.cos(a) * r;
        flyY = Math.max(-1.1, Math.min(0.9, y)) + Math.sin(a) * r;
        aimAt = NEVER;
        throwAt = now;
        phase = FLY;
        until = now + FLIGHT;
        thrown++;
        playAt(p.getEyePosition(), Casino.DART_THROW, 0.5f, 0.95f + level.getRandom().nextFloat() * 0.1f);
        sync();
    }

    /** 기계 앞에 있으면 화면의 안내가 알려 준다. */
    @Override
    protected void callTurn() {
        Seat s = active();
        ServerPlayer p = s == null ? null : player(s.id);
        if (p != null && local(p.position()).length() > 8.5) super.callTurn();
        else if (p != null && seats.size() > 1) notify(p, SoundEvents.NOTE_BLOCK_CHIME.value(), 0.5f, 1.4f);
    }

    private void land(ServerLevel sl, long now) {
        DartsRules.Spot s = DartsRules.spot(flyX, flyY);
        Vec3 at = world(flyX, DartsTable.BOARD_Y + flyY, DartsTable.BOARD_Z + 0.02);
        darts.add(new Dart(flyX, flyY, s.base(), s.mult(), now));
        int points = s.points();
        playAt(at, points > 0 ? Casino.DART_HIT : Casino.DART_MISS, 0.8f, 0.95f + sl.getRandom().nextFloat() * 0.1f);
        if (s.base() == 25) playAt(at, Casino.DART_BULL, 0.7f, s.mult() == 2 ? 1.0f : 0.85f);
        else if (s.mult() == 3) playAt(at, Casino.DART_TRIPLE, 0.6f, 1.0f);
        if (points >= 50) sl.sendParticles(ParticleTypes.FIREWORK, at.x, at.y, at.z, 6, 0.04, 0.04, 0.02, 0.03);
        int to = DartsRules.add(mode, scores[turn], points);
        if (to < 0) {
            bust = true;
            scores[turn] = before;
            playAt(at, Casino.DICE_FARKLE, 0.6f, 1.0f);
        } else scores[turn] = to;
        if (mode == DartsRules.ZERO_ONE && to == 0) {
            if (solo()) record(thrown, seats.get(turn).name, true);
            end(List.of(seats.get(turn)), now);
        } else if (bust || darts.size() >= DartsRules.DARTS) {
            phase = SHOW;
            until = now + SHOW_TICKS;
            sync();
        } else {
            phase = THROW;
            until = now + THROW_TICKS;
            sync();
        }
    }

    @Override
    protected void play(ServerLevel sl, long now) {
        if (now < until) return;
        if (phase == FLY) land(sl, now);
        else if (phase == SHOW) advance(now);
        else {
            // 너무 오래 던지지 않았다: 차례를 넘기고, 거듭되면 기권으로 본다
            Seat s = active();
            if (s == null || ++s.late >= 2) {
                if (s != null) forfeit(s, now);
                return;
            }
            ServerPlayer p = player(s.id);
            if (p != null) p.sendOverlayMessage(Component.translatable(K + "too_late"));
            advance(now);
        }
    }

    private void advance(long now) {
        for (int k = 0; k < seats.size(); k++) {
            if (++turn >= seats.size()) {
                turn = 0;
                if (++round >= DartsRules.rounds(mode)) {
                    end(leaders(), now);
                    return;
                }
            }
            if (!seats.get(turn).out) break;
        }
        next(now);
        sync();
    }

    /** 지금 가장 앞선 사람들. */
    private List<Seat> leaders() {
        List<Seat> out = new ArrayList<>();
        int top = 0;
        for (int i = 0; i < seats.size(); i++) {
            if (seats.get(i).out) continue;
            if (out.isEmpty() || DartsRules.ahead(mode, scores[i], top)) {
                out.clear();
                top = scores[i];
            }
            if (scores[i] == top) out.add(seats.get(i));
        }
        return out;
    }

    private void end(List<Seat> winners, long now) {
        round = Math.min(round, DartsRules.rounds(mode) - 1);
        turn = Math.min(turn, seats.size() - 1);
        boolean alone = solo();
        if (mode == DartsRules.COUNT_UP) for (int i = 0; i < seats.size(); i++) if (!seats.get(i).out) record(scores[i], seats.get(i).name, false);
        // 혼자 한 판은 이기고 지는 것이 없다 (301 을 끝냈으면 해낸 것)
        List<Seat> won = alone && !(mode == DartsRules.ZERO_ONE && scores[turn] == 0) ? List.of() : winners;
        int shown = winners.isEmpty() ? 0 : scores[seats.indexOf(winners.get(0))];
        finish(won, Component.translatable("casino.newyearcountdown.darts.result." + mode, shown), now);
        if (!won.isEmpty()) {
            Vec3 c = center();
            ((ServerLevel) level).sendParticles(ParticleTypes.TOTEM_OF_UNDYING, c.x, c.y + 0.6, c.z, 40, 0.3, 0.3, 0.1, 0.3);
        }
    }

    private void record(int value, String name, boolean fewer) {
        if (value <= 0 || best[mode] > 0 && (fewer ? value >= best[mode] : value <= best[mode])) return;
        best[mode] = value;
        bestName[mode] = name;
    }

    @Override
    protected void left(ServerLevel sl, Seat s, long now) {
        List<Seat> stay = new ArrayList<>();
        for (Seat o : seats) if (!o.out) stay.add(o);
        if (stay.size() <= 1) {
            finish(stay, Component.translatable("casino.newyearcountdown.darts.result.left"), now);
            return;
        }
        if (seats.get(turn) == s) advance(now);
    }

    @Override
    protected void reset() {
        darts.clear();
        bust = false;
        aimAt = throwAt = NEVER;
    }

    // ------------------------------------------------------------------ 저장·동기화

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("mode", mode);
        out.putInt("round", round);
        out.putIntArray("scores", scores.clone());
        out.putInt("before", before);
        out.putBoolean("bust", bust);
        out.putLong("aim", aimAt);
        out.putLong("throw", throwAt);
        out.putLong("until", until);
        out.putDouble("fly_x", flyX);
        out.putDouble("fly_y", flyY);
        out.putIntArray("best", best.clone());
        out.putString("best_0", bestName[0]);
        out.putString("best_1", bestName[1]);
        ValueOutput.ValueOutputList list = out.childrenList("darts");
        for (Dart d : darts) {
            ValueOutput c = list.addChild();
            c.putDouble("dx", d.x);
            c.putDouble("dy", d.y);
            c.putInt("b", d.base);
            c.putInt("m", d.mult);
            c.putLong("t", d.at);
        }
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        mode = Math.floorMod(in.getIntOr("mode", 0), DartsRules.MODES);
        round = in.getIntOr("round", 0);
        copy(in, "scores", scores);
        before = in.getIntOr("before", 0);
        bust = in.getBooleanOr("bust", false);
        aimAt = in.getLongOr("aim", NEVER);
        throwAt = in.getLongOr("throw", NEVER);
        until = in.getLongOr("until", NEVER);
        flyX = in.getDoubleOr("fly_x", 0);
        flyY = in.getDoubleOr("fly_y", 0);
        copy(in, "best", best);
        bestName[0] = in.getStringOr("best_0", "");
        bestName[1] = in.getStringOr("best_1", "");
        darts.clear();
        for (ValueInput c : in.childrenListOrEmpty("darts")) {
            if (darts.size() >= DartsRules.DARTS) break;
            darts.add(new Dart(c.getDoubleOr("dx", 0), c.getDoubleOr("dy", 0), c.getIntOr("b", 0), c.getIntOr("m", 0), c.getLongOr("t", 0)));
        }
    }

    static void copy(ValueInput in, String key, int[] to) {
        int[] v = in.getIntArray(key).orElse(new int[0]);
        for (int i = 0; i < to.length; i++) to[i] = i < v.length ? v[i] : 0;
    }
}
