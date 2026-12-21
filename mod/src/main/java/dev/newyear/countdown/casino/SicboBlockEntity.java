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
 * 다이사이 한 판의 진행 (서버 권위).
 *
 * 열림(OPEN) — 누구나 칸에 칩을 놓는다. 첫 칩 뒤 BET_TICKS 에 저절로, 건 사람이 모두 "시작"을 누르면 바로 마감한다.
 * → 흔들기(SHAKE): 눈사람이 통을 들고 흔든다. → 열기(LIFT): 뚜껑을 든다. 주사위의 눈은 이때 정해져 처음으로 클라이언트에 간다.
 * → 결과(RESULT): 정산하고 전광판에 적은 뒤 뚜껑을 덮고 다시 열린다.
 */
public class SicboBlockEntity extends ZoneTableEntity {
    public static final int OPEN = 0, SHAKE = 1, LIFT = 2, RESULT = 3;
    public static final int SHAKE_TICKS = 46, LIFT_TICKS = 18, RESULT_TICKS = 104, CLEAR_TICKS = 14;
    public static final int HISTORY = 24;
    public static final int BTN_START = 0, BTN_AGAIN = 1;
    /** 조준점이 가리키는 곳. */
    public static final int NONE = 0, ZONE = 1, BUTTON = 2, CUP = 3, RACK = 4, SNOWMAN = 5, BOARD = 6;
    private static final SecureRandom RNG = new SecureRandom();

    public int phase = OPEN;
    public long phaseEnd;
    /** 지난(또는 지금) 나온 눈과, 통 안에서 돌아간 각을 정하는 씨앗. */
    public final int[] dice = {1, 2, 3};
    public int seed;
    public long settledAt = NEVER;
    /** 지난 결과 (오래된 것부터, SicboRules.record). */
    public final List<Integer> history = new ArrayList<>();

    public SicboBlockEntity(BlockPos pos, BlockState state) {
        super(Casino.SICBO.type, pos, state);
    }

    @Override
    public String key() {
        return "sicbo";
    }

    @Override
    public int zones() {
        return SicboRules.ZONES;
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
        return SicboTable.stackSpot(zone, x, z, taken);
    }

    @Override
    public Component zoneName(int zone) {
        String k = "casino.newyearcountdown.sicbo.zone.";
        if (zone >= SicboRules.SINGLE) return Component.translatable(k + "single", zone - SicboRules.SINGLE + 1);
        if (zone >= SicboRules.TOTAL) return Component.translatable(k + "total", zone - SicboRules.TOTAL + 4);
        if (zone >= SicboRules.TRIPLE) return Component.translatable(k + "triple", zone - SicboRules.TRIPLE + 1);
        return Component.translatable(k + (zone == SicboRules.SMALL ? "small" : zone == SicboRules.BIG ? "big" : "any"));
    }

    @Override
    public String mult(int zone) {
        return zone >= SicboRules.SINGLE ? "×2~4" : SicboRules.mult(SicboRules.tenths(zone));
    }

    @Override
    public int[] zone(Vec3 h) {
        if (BaccaratTable.onBoard(h.x, h.y, h.z)) return new int[]{BOARD, 0};
        if (SicboTable.onCup(h.x, h.y, h.z)) return new int[]{CUP, 0};
        if (BlackjackTable.onSnowman(h.x, h.y, h.z)) return new int[]{SNOWMAN, 0};
        if (BlackjackTable.onRack(h.x, h.y, h.z)) return new int[]{RACK, 0};
        int b = phase == OPEN ? SicboTable.buttonAt(h.x, h.y, h.z) : -1;
        if (b >= 0) return new int[]{BUTTON, b};
        int z = SicboTable.zoneAt(h.x, h.y, h.z);
        return z >= 0 ? new int[]{ZONE, z} : new int[]{NONE, 0};
    }

    @Override
    public void use(ServerPlayer p, ItemStack chip, Vec3 hit) {
        Vec3 l = local(hit);
        int[] z = zone(l);
        boolean held = repeated(p, level.getGameTime(), z[0] * 100L + z[1]);
        if (z[0] == ZONE) {
            useZone(p, chip, z[1], l, hit, held);
            return;
        }
        if (held) return;
        switch (z[0]) {
            case BUTTON, CUP -> {
                if (z[0] == BUTTON && z[1] == BTN_AGAIN) betAgain(p, hit);
                else if (p.isSecondaryUseActive()) withdraw(p, -1, hit);
                else vote(p, cup(0.1));
            }
            case RACK -> ChipExchangeMenu.open(p, getBlockPos());
            case SNOWMAN, BOARD -> sendRules(p);
            default -> {
            }
        }
    }

    private Vec3 cup(double up) {
        return world(SicboTable.CUP_X, SicboTable.TOP + up, SicboTable.CUP_Z);
    }

    // ------------------------------------------------------------------ 진행

    @Override
    protected void tick(ServerLevel sl, long now) {
        switch (phase) {
            case OPEN -> {
                if (!due(now, cup(0.1))) return;
                closeBets();
                phase = SHAKE;
                phaseEnd = now + SHAKE_TICKS;
                playAt(cup(0.5), Casino.SICBO_SHAKE, 0.9f, 0.97f + level.getRandom().nextFloat() * 0.06f);
                sync();
            }
            case SHAKE -> {
                if (now < phaseEnd) return;
                for (int i = 0; i < dice.length; i++) dice[i] = 1 + RNG.nextInt(6);
                seed = RNG.nextInt(1 << 20);
                phase = LIFT;
                phaseEnd = now + LIFT_TICKS;
                playAt(cup(0.2), Casino.SICBO_LID, 0.9f, 1.0f);
                sync();
            }
            case LIFT -> {
                if (now >= phaseEnd) finish(sl, now);
            }
            default -> {
                if (now < phaseEnd) return;
                bets.clear();
                phase = OPEN;
                deadline = -1;
                sync();
            }
        }
    }

    private void finish(ServerLevel sl, long now) {
        phase = RESULT;
        phaseEnd = now + RESULT_TICKS;
        settledAt = now;
        history.add(SicboRules.record(dice));
        while (history.size() > HISTORY) history.remove(0);
        for (Bet b : bets) b.back = SicboRules.returned(b.zone, b.value(), dice);
        settleBets(resultText());
        Vec3 c = cup(0.25);
        boolean triple = SicboRules.triple(dice);
        sl.sendParticles(ParticleTypes.SNOWFLAKE, c.x, c.y, c.z, triple ? 40 : 12, 0.3, 0.1, 0.2, 0.01);
        playAt(c, triple ? Casino.DICE_HOT : SoundEvents.NOTE_BLOCK_CHIME.value(), 0.8f, 1.0f);
        sync();
    }

    /** "2 · 5 · 6 = 13 · 대" 꼴의 결과. */
    public Component resultText() {
        String k = "casino.newyearcountdown.sicbo.result.";
        int sum = SicboRules.sum(dice);
        return Component.translatable(k + (SicboRules.triple(dice) ? "triple" : sum <= 10 ? "small" : "big"), dice[0], dice[1], dice[2], sum);
    }

    @Override
    protected void onRefund() {
        phase = OPEN;
    }

    // ------------------------------------------------------------------ 저장·동기화

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("phase", phase);
        out.putLong("phaseEnd", phaseEnd);
        out.putLong("settledAt", settledAt);
        out.putInt("dice", SicboRules.record(dice));
        out.putInt("seed", seed);
        out.putIntArray("history", ints(history));
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        phase = Math.max(OPEN, Math.min(RESULT, in.getIntOr("phase", OPEN)));
        phaseEnd = in.getLongOr("phaseEnd", 0);
        settledAt = in.getLongOr("settledAt", NEVER);
        int[] d = SicboRules.dice(in.getIntOr("dice", SicboRules.record(dice)));
        for (int i = 0; i < dice.length; i++) dice[i] = Math.max(1, Math.min(6, d[i]));
        seed = in.getIntOr("seed", 0);
        history.clear();
        for (int h : in.getIntArray("history").orElse(new int[0])) history.add(h);
    }
}
