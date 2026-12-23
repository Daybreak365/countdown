package dev.newyear.countdown.casino;

import java.security.SecureRandom;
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
 * 핀볼 한 대 (서버 권위). 놀이판을 누르면 판돈을 내고 손잡이를 당기기 시작하고, 놓으면 그 세기로 공을 쏜다.
 * 쏘는 순간 서버가 씨앗을 뽑아 공의 길 전부(PinballSim)를 정하고, 클라이언트는 같은 씨앗으로 같은 길을 그린다. 공이 빠지면 판돈 × 배수를 준다.
 */
public class PinballBlockEntity extends CasinoTableEntity {
    public static final int IDLE = 0, CHARGE = 1, FLYING = 2;
    public static final int[] BETS = {10, 25, 50, 100, 250, 500, 1000};
    /** 손잡이가 끝까지 갔다 돌아오는 데 걸리는 틱의 절반, 놓지 않으면 저절로 쏘는 틱. */
    public static final int PULL = 24, TIMEOUT = 200;
    private static final String K = "casino.newyearcountdown.pinball.";
    private static final SecureRandom RNG = new SecureRandom();

    public int phase = IDLE, betLevel = 1, lit;
    public long stake, seed, chargeAt = NEVER, launchAt = NEVER, settledAt = NEVER;
    public float power;
    public UUID user;
    public String userName = "", bestName = "";
    /** 마지막 판의 배수 × 100, 이 기계에서 가장 높았던 배수 × 100. */
    public int last, best;
    private PinballSim.Run run;
    private long runSeed;
    /** 클라이언트: 소리를 낸 마지막 일의 번호와 그 판. */
    public int heard;
    public long heardSeed;

    public PinballBlockEntity(BlockPos pos, BlockState state) {
        super(Casino.PINBALL.type, pos, state);
    }

    public int bet() {
        return BETS[Math.max(0, Math.min(BETS.length - 1, betLevel))];
    }

    /** 당긴 지 t 틱 뒤의 세기: 0 → 1 → 0 을 되풀이한다. */
    public static float power(double t) {
        double u = Math.max(0, t) / PULL % 2;
        return (float) (u < 1 ? u : 2 - u);
    }

    /** 이번(마지막) 판의 공. */
    public PinballSim.Run run() {
        if (run == null || runSeed != seed) {
            run = PinballSim.run(seed, power, lit);
            runSeed = seed;
        }
        return run;
    }

    @Override
    public boolean holding() {
        return phase == CHARGE;
    }

    @Override
    public void use(ServerPlayer p, ItemStack chip, Vec3 hit) {
        Vec3 l = local(hit);
        long now = level.getGameTime();
        int z = PinballTable.zone(l.x, l.y, l.z);
        if (repeated(p, now, z)) return;
        switch (z) {
            case PinballTable.TRAYS -> ChipExchangeMenu.open(p, getBlockPos());
            case PinballTable.SIGN -> rules(p, "pinball", 7);
            case PinballTable.MINUS, PinballTable.PLUS -> {
                if (phase != IDLE) {
                    p.sendOverlayMessage(Component.translatable(K + "busy", userName));
                    return;
                }
                int next = Math.max(0, Math.min(BETS.length - 1, betLevel + (z == PinballTable.PLUS ? 1 : -1)));
                playAt(hit, next == betLevel ? SoundEvents.STONE_BUTTON_CLICK_OFF : Casino.CHIP, 0.5f, next == betLevel ? 0.7f : z == PinballTable.PLUS ? 1.2f : 0.95f);
                if (next == betLevel) return;
                betLevel = next;
                sync();
            }
            default -> pull(p, now);
        }
    }

    private void pull(ServerPlayer p, long now) {
        if (phase != IDLE) {
            if (!p.getUUID().equals(user)) p.sendOverlayMessage(Component.translatable(K + "busy", userName));
            return;
        }
        if (now - settledAt < 10) return;
        int bet = bet();
        if (!CasinoBank.pay(p, bet)) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.zone.cant_afford", CasinoChips.format(bet)));
            return;
        }
        phase = CHARGE;
        user = p.getUUID();
        userName = p.getGameProfile().name();
        stake = bet;
        lit = RNG.nextInt(4);
        chargeAt = now;
        playAt(world(0, 0.9, 0.3), Casino.CHIP, 0.6f, 1.1f);
        sync();
    }

    /** 손잡이를 놓았다. */
    void release(ServerPlayer p, float at) {
        if (phase == CHARGE && p.getUUID().equals(user) && Float.isFinite(at)) launch(at);
    }

    private void launch(float at) {
        phase = FLYING;
        power = Math.max(0, Math.min(1, at));
        seed = RNG.nextLong();
        launchAt = level.getGameTime() + 1;
        sync();
    }

    @Override
    protected void tick(ServerLevel sl, long now) {
        if (phase == CHARGE && (now - chargeAt > TIMEOUT || !present(user))) launch(0.5f);
        else if (phase == FLYING && now >= launchAt + run().ticks()) {
            phase = IDLE;
            settledAt = now;
            last = run().cents();
            if (last > best) {
                best = last;
                bestName = userName;
            }
            long back = CrashRules.returned(stake, last), staked = stake;
            stake = 0;
            settle(user, userName, staked, back, Component.translatable(K + "result", CrashRules.format(last)));
            if (last >= 1000) {
                Vec3 c = world(0, 1.8, PinballTable.BOX_Z + 0.1);
                sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, c.x, c.y, c.z, 40, 0.3, 0.3, 0.1, 0.3);
            }
            sync();
        }
    }

    @Override
    public void refundAll() {
        if (stake > 0 && user != null && level != null && level.getServer() != null) CasinoBank.credit(level.getServer(), user, userName, stake);
        stake = 0;
        phase = IDLE;
    }

    @Override
    public long chipsOf(UUID id) {
        return id.equals(user) ? stake : 0;
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("phase", phase);
        out.putInt("bet", betLevel);
        out.putInt("lit", lit);
        out.putLong("stake", stake);
        out.putLong("seed", seed);
        out.putFloat("power", power);
        out.putLong("charge", chargeAt);
        out.putLong("launch", launchAt);
        out.putLong("settled", settledAt);
        if (user != null) out.store("user", UUIDUtil.CODEC, user);
        out.putString("name", userName);
        out.putString("best_name", bestName);
        out.putInt("last", last);
        out.putInt("best", best);
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        phase = Math.max(IDLE, Math.min(FLYING, in.getIntOr("phase", IDLE)));
        betLevel = in.getIntOr("bet", 1);
        lit = in.getIntOr("lit", 0) & 3;
        stake = in.getLongOr("stake", 0);
        seed = in.getLongOr("seed", 0);
        power = in.getFloatOr("power", 0);
        chargeAt = in.getLongOr("charge", NEVER);
        launchAt = in.getLongOr("launch", NEVER);
        settledAt = in.getLongOr("settled", NEVER);
        user = in.read("user", UUIDUtil.CODEC).orElse(null);
        userName = in.getStringOr("name", "");
        bestName = in.getStringOr("best_name", "");
        last = in.getIntOr("last", 0);
        best = in.getIntOr("best", 0);
        run = null;
    }
}
