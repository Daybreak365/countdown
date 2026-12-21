package dev.newyear.countdown.casino;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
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
 * 크랩스의 진행 (서버 권위).
 *
 * 열림(OPEN) — 칩을 놓는다. 던지는 사람(줄의 맨 앞에서 건 칩이 있는 사람)이 던지는 곳을 꾹 누르면 흔들고(SHAKE), 놓으면 던진다(ROLL).
 *   BET_TICKS 동안 아무도 던지지 않으면 눈사람이 던진다.
 * → 굴림마다 결과(RESULT): 가려진 칩만 정산하고 나머지는 그 자리에 남는다. 포인트가 정해지면 패스·돈패스는 잠긴다.
 * → 포인트를 노리다 7 이 나오면 던지는 사람이 줄의 맨 뒤로 간다.
 */
public class CrapsBlockEntity extends ZoneTableEntity {
    public static final int OPEN = 0, SHAKE = 1, ROLL = 2, RESULT = 3;
    /** 날아가 멈출 때까지, 가려진 칩이 있을 때와 없을 때 결과를 보여 주는 시간, 칩을 치우는 시간. */
    public static final int ROLL_TICKS = 30, RESULT_TICKS = 76, SHORT_TICKS = 30, CLEAR_TICKS = 12;
    /** 여럿이 하면 굴림 사이에 걸 시간을 준다. */
    public static final int GRACE = 80;
    private static final int MIN_SHAKE = 8, MAX_SHAKE = 60;
    public static final int HISTORY = 24;
    /** 조준점이 가리키는 곳. */
    public static final int NONE = 0, ZONE = 1, AGAIN = 2, MAT = 3, RACK = 4, SNOWMAN = 5, BOARD = 6;
    private static final SecureRandom RNG = new SecureRandom();

    public int phase = OPEN;
    public long phaseEnd;
    /** 지금 노리는 수 (0 = 첫 굴림). lastPoint = 이번 굴림을 던질 때의 포인트. */
    public int point, lastPoint;
    /** 던지는 사람 (없으면 null: 아무도 안 걸었거나 모두 자리를 비웠다). */
    public UUID shooter;
    public String shooterName = "";
    /** 던지는 차례 (한 번이라도 건 순서, 7 이 나오면 맨 뒤로). */
    private final List<UUID> line = new ArrayList<>();
    /** 나온 눈과 멈춘 자리 {x, z, 도는 각}. */
    public final int[] dice = {3, 4};
    public double[][] spots = {CrapsTable.REST[0].clone(), CrapsTable.REST[1].clone()};
    public long shakeAt = NEVER, rollAt = NEVER, settledAt = NEVER, openedAt = NEVER;
    /** 흔든 만큼 센 힘 (0 ~ 1): 날아가는 높이에만 쓰고 눈과는 상관없다. */
    public double power;
    private long heldAt = NEVER;
    public final List<Integer> history = new ArrayList<>();

    public CrapsBlockEntity(BlockPos pos, BlockState state) {
        super(Casino.CRAPS.type, pos, state);
    }

    // ------------------------------------------------------------------ 상태 읽기

    @Override
    public String key() {
        return "craps";
    }

    @Override
    public int zones() {
        return CrapsRules.ZONES;
    }

    @Override
    public boolean open() {
        return phase == OPEN;
    }

    @Override
    public boolean settled() {
        return phase == RESULT;
    }

    /** 포인트가 정해지면 패스·돈패스는 잠긴다 (더 걸 수도, 뺄 수도 없다). */
    @Override
    public boolean canBet(int zone) {
        return open() && (point == 0 || zone > CrapsRules.DONT);
    }

    @Override
    public boolean canTake(int zone) {
        return canBet(zone);
    }

    @Override
    public boolean holding() {
        return phase == SHAKE;
    }

    @Override
    protected double[] spot(int zone, double x, double z, List<double[]> taken) {
        return CrapsTable.stackSpot(zone, x, z, taken);
    }

    @Override
    public Component zoneName(int zone) {
        String k = "casino.newyearcountdown.craps.zone.";
        if (zone >= CrapsRules.NUMBER) return Component.translatable(k + "number", CrapsRules.NUMBERS[zone - CrapsRules.NUMBER]);
        return Component.translatable(k + (zone == CrapsRules.PASS ? "pass" : zone == CrapsRules.DONT ? "dont" : "field"));
    }

    public int sum() {
        return dice[0] + dice[1];
    }

    /** 이만큼(틱) 더 기다려야 던질 수 있다. 혼자면 바로 던진다. */
    public long grace(long now) {
        return bettors().size() < 2 ? 0 : Math.max(0, openedAt + GRACE - now);
    }

    @Override
    public String mult(int zone) {
        return zone >= CrapsRules.NUMBER ? CrapsRules.mult(zone) : zone == CrapsRules.FIELD ? "×2~4" : "×2";
    }

    @Override
    public int[] zone(Vec3 h) {
        if (CrapsTable.onBoard(h.x, h.y, h.z)) return new int[]{BOARD, 0};
        if (CrapsTable.onRack(h.x, h.y, h.z)) return new int[]{RACK, 0};
        if (CrapsTable.onSnowman(h.x, h.y, h.z)) return new int[]{SNOWMAN, 0};
        if (phase == OPEN && CrapsTable.onButton(h.x, h.y, h.z)) return new int[]{AGAIN, 0};
        if (CrapsTable.onMat(h.x, h.y, h.z)) return new int[]{MAT, 0};
        int z = CrapsTable.zoneAt(h.x, h.y, h.z);
        return z >= 0 ? new int[]{ZONE, z} : new int[]{NONE, 0};
    }

    // ------------------------------------------------------------------ 상호작용 (서버)

    @Override
    public void use(ServerPlayer p, ItemStack chip, Vec3 hit) {
        Vec3 l = local(hit);
        int[] z = zone(l);
        long now = level.getGameTime();
        boolean held = repeated(p, now, z[0] * 100L + z[1]);
        // 흔드는 동안에는 어디를 보든 누르고 있기만 하면 된다
        if (phase == SHAKE && p.getUUID().equals(shooter)) {
            heldAt = now;
            return;
        }
        switch (z[0]) {
            case ZONE -> useZone(p, chip, z[1], l, hit, held);
            case MAT -> grab(p, now, held);
            case AGAIN -> {
                if (!held && againValue(p.getUUID()) > 0 && stakeOf(p.getUUID()) == 0) betAgain(p, hit);
                else grab(p, now, held);
            }
            case RACK -> {
                if (!held) ChipExchangeMenu.open(p, getBlockPos());
            }
            case SNOWMAN, BOARD -> {
                if (!held) sendRules(p);
            }
            default -> {
            }
        }
    }

    /** 주사위를 쥐고 흔들기 시작한다. */
    private void grab(ServerPlayer p, long now, boolean held) {
        if (phase != OPEN) return;
        String k = "casino.newyearcountdown.craps.";
        if (p.isSecondaryUseActive()) {
            if (!held) withdraw(p, -1, world(CrapsTable.MAT_X, CrapsTable.TOP, 0));
            return;
        }
        if (!p.getUUID().equals(shooter)) {
            if (!held) p.sendOverlayMessage(shooter == null || stakeOf(p.getUUID()) == 0 ? Component.translatable("casino.newyearcountdown.zone.bet_first") : Component.translatable(k + "not_yours", shooterName));
            return;
        }
        if (grace(now) > 0) {
            if (!held) p.sendOverlayMessage(Component.translatable(k + "wait", (grace(now) + 19) / 20));
            return;
        }
        phase = SHAKE;
        shakeAt = heldAt = now;
        shakeSound();
        sync();
    }

    private void shakeSound() {
        playAt(world(CrapsTable.FIST[0], CrapsTable.FIST[1], CrapsTable.FIST[2]), Casino.CHINCHIRO_SHAKE, 0.6f, 0.9f + level.getRandom().nextFloat() * 0.12f);
    }

    @Override
    protected void onBet(ServerPlayer p) {
        if (!line.contains(p.getUUID())) line.add(p.getUUID());
        pickShooter();
    }

    /** 던지는 사람 = 줄에서 곁에 있고 건 칩이 있는 첫 사람. 바뀌었으면 true. */
    private boolean pickShooter() {
        UUID next = null;
        for (UUID id : line) if (stakeOf(id) > 0 && present(id)) {
            next = id;
            break;
        }
        if (next == null ? shooter == null : next.equals(shooter)) return false;
        shooter = next;
        ServerPlayer p = player(next);
        shooterName = p == null ? "" : p.getGameProfile().name();
        if (p != null && bettors().size() > 1) notify(p, SoundEvents.NOTE_BLOCK_PLING.value(), 0.45f, 1.5f);
        return true;
    }

    // ------------------------------------------------------------------ 진행

    @Override
    protected void tick(ServerLevel sl, long now) {
        switch (phase) {
            case OPEN -> {
                if (bets.isEmpty()) {
                    // 모두 거둬 갔다: 다음 사람은 첫 굴림부터
                    if (point != 0 || shooter != null || deadline >= 0) {
                        point = 0;
                        shooter = null;
                        deadline = -1;
                        sync();
                    }
                    return;
                }
                if (now % 10 == 0) {
                    line.removeIf(id -> stakeOf(id) == 0 && !present(id));
                    if (pickShooter()) sync();
                }
                if (due(now, world(CrapsTable.MAT_X, CrapsTable.TOP, 0))) {
                    returnAbsent(sl);
                    if (bets.isEmpty()) return;
                    power = 0.4;
                    roll(now);
                }
            }
            case SHAKE -> {
                long e = now - shakeAt;
                if (e > 0 && e % 5 == 0) shakeSound();
                if (e >= MIN_SHAKE && (e >= MAX_SHAKE || now - heldAt > 5)) {
                    power = Math.min(1, e / 36.0);
                    roll(now);
                }
            }
            case ROLL -> {
                if (now >= phaseEnd) landed(sl, now);
            }
            default -> {
                if (now < phaseEnd) return;
                clearSettled();
                phase = OPEN;
                openedAt = now;
                deadline = bets.isEmpty() ? -1 : now + BET_TICKS;
                pickShooter();
                sync();
            }
        }
    }

    /** 눈사람이 대신 던지기 전에, 자리를 비운 사람의 칩 가운데 되찾을 수 있는 것은 돌려준다 (숫자 칸이 혼자 계속 굴러가지 않게). */
    private void returnAbsent(ServerLevel sl) {
        for (int i = bets.size() - 1; i >= 0; i--) {
            Bet b = bets.get(i);
            if (present(b.player) || !canTake(b.zone)) continue;
            CasinoBank.credit(sl.getServer(), b.player, b.name, b.value());
            bets.remove(i);
        }
    }

    private void roll(long now) {
        if (point == 0) closeBets();
        deadline = -1;
        lastPoint = point;
        for (int i = 0; i < dice.length; i++) dice[i] = 1 + RNG.nextInt(6);
        List<double[]> taken = new ArrayList<>();
        for (Bet b : bets) taken.add(new double[]{b.x, b.z});
        spots = CrapsTable.spots(new Random(RNG.nextLong()), taken);
        phase = ROLL;
        rollAt = now;
        phaseEnd = now + ROLL_TICKS;
        playAt(world(0.9, CrapsTable.TOP + 0.1, 0), Casino.CRAPS_ROLL, 1.0f, 0.97f + level.getRandom().nextFloat() * 0.06f);
        sync();
    }

    private void landed(ServerLevel sl, long now) {
        int sum = sum();
        boolean any = false, won = false;
        for (Bet b : bets) {
            b.back = CrapsRules.returned(b.zone, b.value(), point, sum);
            b.stay = b.zone >= CrapsRules.NUMBER && b.back > 0;
            any |= b.back >= 0;
            won |= b.back > b.value();
        }
        point = CrapsRules.next(lastPoint, sum);
        history.add(CrapsRules.record(dice));
        while (history.size() > HISTORY) history.remove(0);
        if (any) settleBets(resultText());
        phase = RESULT;
        settledAt = now;
        phaseEnd = now + (any ? RESULT_TICKS : SHORT_TICKS);
        Vec3 c = world((spots[0][0] + spots[1][0]) / 2, CrapsTable.TOP + 0.25, (spots[0][1] + spots[1][1]) / 2);
        if (CrapsRules.sevenOut(lastPoint, sum)) {
            if (shooter != null && line.remove(shooter)) line.add(shooter);
            playAt(c, Casino.DICE_FARKLE, 0.7f, 1.0f);
        } else if (lastPoint > 0 && point == 0) playAt(c, Casino.DICE_HOT, 0.8f, 1.0f);
        else playAt(c, SoundEvents.NOTE_BLOCK_CHIME.value(), 0.6f, point > 0 && lastPoint == 0 ? 1.3f : 1.0f);
        if (won) sl.sendParticles(ParticleTypes.SNOWFLAKE, c.x, c.y, c.z, 14, 0.3, 0.1, 0.2, 0.01);
        sync();
    }

    /** "6 + 2 = 8 · 포인트 8" 꼴의 결과. */
    public Component resultText() {
        return Component.translatable("casino.newyearcountdown.craps.result", dice[0], dice[1], sum(), outcome());
    }

    /** 이번 굴림이 뜻하는 것 (결과를 보여 주는 동안). */
    public Component outcome() {
        String k = "casino.newyearcountdown.craps.outcome.";
        int s = sum();
        if (lastPoint == 0) return Component.translatable(k + (s == 7 || s == 11 ? "pass" : s == 2 || s == 3 || s == 12 ? "craps" : "point"), s);
        return Component.translatable(k + (s == lastPoint ? "made" : s == 7 ? "seven" : "again"), lastPoint);
    }

    @Override
    protected void onRefund() {
        phase = OPEN;
        point = 0;
        shooter = null;
    }

    // ------------------------------------------------------------------ 저장·동기화

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("phase", phase);
        out.putLong("phaseEnd", phaseEnd);
        out.putInt("point", point);
        out.putInt("lastPoint", lastPoint);
        if (shooter != null) out.store("shooter", UUIDUtil.CODEC, shooter);
        out.putString("shooterName", shooterName);
        ValueOutput.TypedOutputList<UUID> l = out.list("line", UUIDUtil.CODEC);
        for (UUID id : line) l.add(id);
        out.putInt("dice", CrapsRules.record(dice));
        for (int i = 0; i < dice.length; i++) {
            out.putDouble("x" + i, spots[i][0]);
            out.putDouble("z" + i, spots[i][1]);
            out.putDouble("r" + i, spots[i][2]);
        }
        out.putLong("shakeAt", shakeAt);
        out.putLong("rollAt", rollAt);
        out.putLong("settledAt", settledAt);
        out.putLong("openedAt", openedAt);
        out.putDouble("power", power);
        out.putIntArray("history", ints(history));
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        phase = Math.max(OPEN, Math.min(RESULT, in.getIntOr("phase", OPEN)));
        phaseEnd = in.getLongOr("phaseEnd", 0);
        point = CrapsRules.number(in.getIntOr("point", 0)) < 0 ? 0 : in.getIntOr("point", 0);
        lastPoint = CrapsRules.number(in.getIntOr("lastPoint", 0)) < 0 ? 0 : in.getIntOr("lastPoint", 0);
        shooter = in.read("shooter", UUIDUtil.CODEC).orElse(null);
        shooterName = in.getStringOr("shooterName", "");
        line.clear();
        for (UUID id : in.listOrEmpty("line", UUIDUtil.CODEC)) line.add(id);
        int[] d = CrapsRules.dice(in.getIntOr("dice", CrapsRules.record(dice)));
        for (int i = 0; i < dice.length; i++) {
            dice[i] = Math.max(1, Math.min(6, d[i]));
            spots[i] = new double[]{in.getDoubleOr("x" + i, CrapsTable.REST[i][0]), in.getDoubleOr("z" + i, CrapsTable.REST[i][1]), in.getDoubleOr("r" + i, 0)};
        }
        shakeAt = in.getLongOr("shakeAt", NEVER);
        rollAt = in.getLongOr("rollAt", NEVER);
        settledAt = in.getLongOr("settledAt", NEVER);
        openedAt = in.getLongOr("openedAt", NEVER);
        power = in.getDoubleOr("power", 0);
        history.clear();
        for (int h : in.getIntArray("history").orElse(new int[0])) history.add(h);
    }
}
