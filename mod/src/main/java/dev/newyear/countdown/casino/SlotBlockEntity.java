package dev.newyear.countdown.casino;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * 슬롯머신 한 대 (서버 권위). 상태는 블록 엔티티 동기화(NBT)로 주변 클라이언트에 그대로 보낸다.
 *
 * 쉼(IDLE) — 누구나 받침대의 −·+ 버튼으로 줄 베팅을 고르고, SPIN 버튼이나 릴 창을 누르거나 레버를 당기면 판돈(줄 베팅 × 5)을
 * 가방의 칩에서 바로 내고 → 돌림(SPINNING) — 서버가 릴마다 멈출 칸을 고르게 뽑고, 릴이 차례로 멈춘 뒤 정산(당첨 칩은 바로 가방에,
 * 접속하지 않았으면 다음 접속 때)·기록하고 다시 쉼. 마지막 결과(당첨 줄)는 다음 판까지 창에 남는다.
 * 판돈의 2% 는 서버 전체가 함께 쌓는 잭팟(CasinoData)에 들어가고, 눈꽃 셋이 서면 줄 베팅만큼의 몫을 받는다.
 */
public class SlotBlockEntity extends BlockEntity implements ChipHolder {
    public static final int IDLE = 0, SPINNING = 1;
    /** 레버를 당긴 뒤 릴이 출발하기까지, 레버가 돌아오기까지 (틱). */
    public static final int LEVER_DELAY = 5, LEVER_TICKS = 16;
    /** 버튼으로 돌릴 때 릴이 출발하기까지 (틱). */
    public static final int BUTTON_DELAY = 2;
    /** 출발부터 릴마다 멈추는 때 (틱). */
    public static final int[] REEL_STOP = {26, 36, 46};
    /** 출발부터 정산까지 (틱): 마지막 릴이 멈추고 살짝 뒤. */
    public static final int RESOLVE = 50;
    /** 릴이 멈추기 전에 적어도 몇 바퀴 도는지 (릴마다 하나씩 더). */
    public static final int MIN_TURNS = 2;
    private static final SecureRandom RNG = new SecureRandom();

    public int phase = IDLE;
    /** 줄 베팅 단계 (SlotRules.LINE_BETS 의 번호). */
    public int betLevel = 2;
    /** 이번(마지막) 판이 출발한 칸과 멈출(멈춘) 칸. */
    public final int[] from = new int[SlotRules.REELS], stops = new int[SlotRules.REELS];
    public long spinStart = Long.MIN_VALUE / 4;
    public long leverAt = Long.MIN_VALUE / 4;
    public boolean leverOk;
    /** 이번(마지막) 판을 돌린 사람, 그 판의 줄 베팅. */
    public UUID player;
    public String playerName = "";
    public int lineBet;
    /** 마지막 정산: 줄마다 배당(줄 베팅 배수), 받은 칩, 잭팟 몫, 잭팟 줄(-1 = 없음), 정산 시각. */
    public final int[] lineMult = new int[SlotRules.LINES.length];
    public long lastWin, lastJackpot;
    public int jackpotLine = -1;
    public long settledAt = Long.MIN_VALUE / 4;
    /** 간판에 보이는 잭팟 (칩, 서버 값이 바뀌면 가끔 다시 보낸다). */
    public long jackpotShown = SlotRules.JACKPOT_SEED;
    /** 이번 판에 이미 멈춘 릴 수와 도는 소리를 틀었는지 (저장하지 않는다, 소리용). */
    private int reelsStopped = SlotRules.REELS;
    private boolean whirring = true;

    public SlotBlockEntity(BlockPos pos, BlockState state) {
        super(Casino.SLOT_BE, pos, state);
    }

    public Direction facing() {
        BlockState s = getBlockState();
        return s.hasProperty(SlotBlock.FACING) ? s.getValue(SlotBlock.FACING) : Direction.NORTH;
    }

    public Vec3 local(Vec3 world) {
        double[] l = RouletteLayout.toLocal(worldPosition, facing(), world);
        return new Vec3(l[0], l[1], l[2]);
    }

    public Vec3 world(double x, double y, double z) {
        return RouletteLayout.toWorld(worldPosition, facing(), x, y, z);
    }

    public int lineBetNow() {
        return SlotRules.LINE_BETS[Math.max(0, Math.min(SlotRules.LINE_BETS.length - 1, betLevel))];
    }

    /**
     * 릴 reel 의 time(게임 틱, 소수 가능) 자리 (칸 단위, 소수). 출발하면 빠르게 돌기 시작해 멈출 때 살짝 지나쳤다 돌아와 선다.
     * 정수 자리 s 에서 가운데 줄에 STRIP[s] 가 보인다.
     */
    public double reelPos(int reel, double time) {
        int n = SlotRules.stops(reel);
        double t = time - spinStart;
        if (t <= 0) return from[reel];
        double stopT = REEL_STOP[reel];
        int dist = Math.floorMod(stops[reel] - from[reel], n) + (MIN_TURNS + reel) * n;
        if (t >= stopT + 6) return stops[reel];
        if (t >= stopT) {
            // 멈춘 뒤 0.3초: 반 칸의 1/4 만큼 지나쳤다가 감쇠하며 제자리로
            double u = (t - stopT) / 6.0;
            return stops[reel] + 0.12 * Math.sin(u * Math.PI) * (1 - u);
        }
        // 처음 3틱 동안 속도를 올리고, 그 뒤로 같은 속도, 마지막 6틱에 조금 늦춘다 (거리를 정확히 맞춘다)
        double u = t / stopT;
        double e = ease(u);
        return from[reel] + dist * e;
    }

    /** 0..1 → 0..1: 출발 가속, 거의 등속, 끝에서 부드럽게 감속. */
    static double ease(double u) {
        double a = 0.08, b = 0.82;
        // 속도 곡선: 0→1 (0..a), 1 (a..b), 1→0.35 (b..1) 의 넓이로 나눈다
        double total = a / 2 + (b - a) + (1 - b) * (1 + 0.35) / 2;
        double s;
        if (u < a) s = u * u / (2 * a);
        else if (u < b) s = a / 2 + (u - a);
        else {
            double v = (u - b) / (1 - b);
            s = a / 2 + (b - a) + (1 - b) * (v - 0.65 * v * v / 2);
        }
        return Math.min(1, s / total);
    }

    /** 이번 판 릴이 아직 도는지. */
    public boolean spinning(double time) {
        return phase == SPINNING && time < spinStart + RESOLVE;
    }

    // ------------------------------------------------------------------ 누르기

    /** 우클릭 (무엇을 들었든). */
    public void use(ServerPlayer p, Vec3 hit) {
        Vec3 l = local(hit);
        if (SlotCabinet.onLever(l.x, l.y, l.z)) {
            pull(p);
            return;
        }
        int btn = SlotCabinet.buttonAt(l.x, l.y, l.z);
        if (btn == SlotCabinet.MINUS || btn == SlotCabinet.PLUS) {
            changeBet(p, btn == SlotCabinet.PLUS ? 1 : -1, hit);
            return;
        }
        if (btn == SlotCabinet.SPIN || SlotCabinet.onReels(l.x, l.y, l.z)) {
            spin(p, BUTTON_DELAY, false);
            return;
        }
        if (SlotCabinet.onTray(l.x, l.y, l.z)) {
            ChipExchangeMenu.open(p, getBlockPos());
            return;
        }
        p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.slot.hint.where"));
    }

    private void changeBet(ServerPlayer p, int dir, Vec3 hit) {
        if (phase == SPINNING) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.slot.busy"));
            return;
        }
        int next = Math.max(0, Math.min(SlotRules.LINE_BETS.length - 1, betLevel + dir));
        if (next == betLevel) {
            playAt(hit, SoundEvents.STONE_BUTTON_CLICK_OFF, 0.5f, 0.7f);
            return;
        }
        betLevel = next;
        int lb = lineBetNow();
        p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.slot.bet_set", CasinoChips.format(lb), CasinoChips.format(SlotRules.totalBet(lb))));
        playAt(hit, Casino.CHIP, 0.6f, dir > 0 ? 1.2f : 0.95f);
        sync();
    }

    private void pull(ServerPlayer p) {
        long now = level.getGameTime();
        if (now - leverAt < LEVER_TICKS) return;   // 레버가 아직 돌아오는 중
        leverAt = now;
        leverOk = spin(p, LEVER_DELAY, true);
        if (!leverOk) {
            Vec3 knob = world(SlotCabinet.LEVER_X, SlotCabinet.LEVER_Y + SlotCabinet.LEVER_LEN, SlotCabinet.LEVER_Z);
            playAt(knob, SoundEvents.CHAIN_HIT, 0.6f, 1.3f);
        }
        sync();
    }

    /** 판돈을 내고 릴을 delay 틱 뒤에 출발시킨다. 못 돌리면 까닭을 알리고 false. */
    private boolean spin(ServerPlayer p, int delay, boolean lever) {
        if (!(level instanceof ServerLevel sl)) return false;
        long now = sl.getGameTime();
        if (phase == SPINNING) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.slot.busy"));
            return false;
        }
        int lb = lineBetNow();
        long total = SlotRules.totalBet(lb);
        if (!CasinoBank.pay(p, total)) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.slot.need_chips", CasinoChips.format(total), CasinoChips.format(CasinoBank.chipValue(p))));
            return false;
        }
        CasinoData data = CasinoData.get(sl.getServer());
        data.slotJackpotCents += total * SlotRules.JACKPOT_PERCENT;
        data.touch();
        jackpotShown = data.slotJackpotCents / 100;
        for (int r = 0; r < SlotRules.REELS; r++) {
            from[r] = stops[r];
            stops[r] = RNG.nextInt(SlotRules.stops(r));
        }
        spinStart = now + delay;
        player = p.getUUID();
        playerName = p.getGameProfile().name();
        lineBet = lb;
        java.util.Arrays.fill(lineMult, 0);
        lastWin = 0;
        lastJackpot = 0;
        jackpotLine = -1;
        reelsStopped = 0;
        phase = SPINNING;
        Vec3 c = world(0, SlotCabinet.AXIS_Y, SlotCabinet.FRONT);
        if (lever) sl.playSound(null, c.x, c.y, c.z, Casino.WHEEL_LEVER, SoundSource.BLOCKS, 1.0f, 1.05f + sl.getRandom().nextFloat() * 0.1f);
        else sl.playSound(null, c.x, c.y, c.z, SoundEvents.STONE_BUTTON_CLICK_ON, SoundSource.BLOCKS, 0.6f, 1.2f);
        whirring = false;
        sync();
        return true;
    }

    // ------------------------------------------------------------------ 진행

    public static void serverTick(Level world, BlockPos pos, BlockState state, SlotBlockEntity be) {
        if (world instanceof ServerLevel sl) be.tick(sl);
    }

    private void tick(ServerLevel sl) {
        long now = sl.getGameTime();
        if (phase == SPINNING) {
            if (!whirring && now >= spinStart) {
                whirring = true;
                Vec3 c = world(0, SlotCabinet.AXIS_Y, SlotCabinet.FRONT);
                sl.playSound(null, c.x, c.y, c.z, Casino.SLOT_SPIN, SoundSource.BLOCKS, 0.7f, 1.0f);
            }
            while (reelsStopped < SlotRules.REELS && now >= spinStart + REEL_STOP[reelsStopped]) {
                Vec3 c = world(SlotCabinet.REEL_X[reelsStopped], SlotCabinet.AXIS_Y, SlotCabinet.FRONT);
                sl.playSound(null, c.x, c.y, c.z, Casino.SLOT_STOP, SoundSource.BLOCKS, 0.8f, 0.95f + reelsStopped * 0.06f);
                reelsStopped++;
            }
            if (now >= spinStart + RESOLVE) resolve(sl, now);
        } else if (now % 40 == 0) {
            // 다른 슬롯머신에서 잭팟이 쌓였거나 터졌으면 간판 숫자를 맞춘다
            long pool = CasinoData.get(sl.getServer()).slotJackpotCents / 100;
            if (pool != jackpotShown) {
                jackpotShown = pool;
                sync();
            }
        }
    }

    private void resolve(ServerLevel sl, long now) {
        phase = IDLE;
        reelsStopped = SlotRules.REELS;
        settledAt = now;
        MinecraftServer server = sl.getServer();
        int[] mult = SlotRules.lineMultipliers(stops);
        System.arraycopy(mult, 0, lineMult, 0, mult.length);
        long win = SlotRules.fixedWin(stops, lineBet);
        jackpotLine = SlotRules.jackpotLine(stops);
        CasinoData data = CasinoData.get(server);
        if (data.slotJackpotCents < SlotRules.JACKPOT_SEED * 100) data.slotJackpotCents = SlotRules.JACKPOT_SEED * 100;
        if (jackpotLine >= 0) {
            lastJackpot = SlotRules.jackpotShare(data.slotJackpotCents, lineBet);
            data.slotJackpotCents = Math.max(SlotRules.JACKPOT_SEED * 100, data.slotJackpotCents - lastJackpot * 100);
            data.jackpotWinner = playerName;
            data.jackpotAmount = lastJackpot;
            data.jackpotTime = System.currentTimeMillis();
            data.touch();
            win += lastJackpot;
        }
        jackpotShown = data.slotJackpotCents / 100;
        lastWin = win;
        long staked = SlotRules.totalBet(lineBet);
        if (player != null) {
            CasinoBank.credit(server, player, playerName, win);
            CasinoBank.record(server, player, playerName, staked, win);
        }
        ServerPlayer p = player == null ? null : server.getPlayerList().getPlayer(player);
        Vec3 c = world(0, SlotCabinet.AXIS_Y, SlotCabinet.FRONT + 0.1);
        Vec3 sign = world(0, (SlotCabinet.SCREEN_Y0 + SlotCabinet.SCREEN_Y1) / 2, SlotCabinet.SIGN_Z + 0.1);
        if (p != null) {
            if (win > 0) {
                int lines = 0;
                for (int m : lineMult) if (m > 0) lines++;
                Component msg = jackpotLine >= 0
                        ? Component.translatable("casino.newyearcountdown.slot.win.jackpot", CasinoChips.format(win), CasinoChips.format(lastJackpot)).withStyle(ChatFormatting.GOLD)
                        : Component.translatable("casino.newyearcountdown.slot.win", lines, CasinoChips.format(win), CasinoChips.format(staked))
                        .withStyle(win > staked ? ChatFormatting.GOLD : ChatFormatting.YELLOW);
                p.sendOverlayMessage(msg);
                if (win >= staked * 10 || jackpotLine >= 0) p.sendSystemMessage(msg);
                if (win > staked) notify(p, Casino.WIN, jackpotLine >= 0 ? 1.0f : 0.7f, jackpotLine >= 0 ? 1.15f : 1.0f);
            } else {
                p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.slot.lose", CasinoChips.format(staked)).withStyle(ChatFormatting.GRAY));
            }
        }
        if (win > staked) sl.playSound(null, c.x, c.y, c.z, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.7f, win >= staked * 10 ? 1.2f : 1.0f);
        if (jackpotLine >= 0 || win - staked >= CasinoBank.BIG_WIN) {
            Component big = Component.translatable(jackpotLine >= 0 ? "casino.newyearcountdown.slot.big.jackpot" : "casino.newyearcountdown.slot.big",
                    playerName, CasinoChips.format(win)).withStyle(ChatFormatting.AQUA);
            for (ServerPlayer q : nearby(sl, 32)) if (q != p) q.sendSystemMessage(big);
        }
        if (jackpotLine >= 0) {
            sl.playSound(null, sign.x, sign.y, sign.z, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 0.9f, 1.0f);
            sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, sign.x, sign.y, sign.z, 60, 0.4, 0.3, 0.2, 0.35);
            sl.sendParticles(ParticleTypes.FIREWORK, sign.x, sign.y + 0.3, sign.z, 30, 0.3, 0.2, 0.2, 0.1);
        } else if (win >= staked * 10) {
            sl.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, c.x, c.y, c.z, 18, 0.3, 0.2, 0.1, 0.2);
        }
        if (win > 0) sl.sendParticles(ParticleTypes.SNOWFLAKE, sign.x, sign.y + 0.25, sign.z, 8, 0.3, 0.1, 0.15, 0.01);
        sync();
    }

    @Override
    public long chipsOf(UUID id) {
        return phase == SPINNING && id.equals(player) ? SlotRules.totalBet(lineBet) : 0;
    }

    /** 철거될 때: 돌고 있던 판은 판돈을 돌려준다 (결과를 보기 전이라). */
    public void refundAll() {
        if (!(level instanceof ServerLevel sl) || phase != SPINNING || player == null) return;
        long total = SlotRules.totalBet(lineBet);
        CasinoBank.credit(sl.getServer(), player, playerName, total);
        CasinoData data = CasinoData.get(sl.getServer());   // 잭팟에 보탰던 몫도 되돌린다
        data.slotJackpotCents = Math.max(SlotRules.JACKPOT_SEED * 100, data.slotJackpotCents - total * SlotRules.JACKPOT_PERCENT);
        data.touch();
        phase = IDLE;
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        refundAll();
        super.preRemoveSideEffects(pos, state);
    }

    // ------------------------------------------------------------------ 도움

    private List<ServerPlayer> nearby(ServerLevel sl, double r) {
        Vec3 c = Vec3.atCenterOf(worldPosition);
        List<ServerPlayer> out = new ArrayList<>();
        for (ServerPlayer p : sl.players()) if (p.position().distanceToSqr(c) <= r * r) out.add(p);
        return out;
    }

    private void playAt(Vec3 at, SoundEvent sound, float volume, float pitch) {
        if (level != null) level.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, volume, pitch);
    }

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
        out.putInt("bet", betLevel);
        out.putIntArray("from", from);
        out.putIntArray("stops", stops);
        out.putLong("spinStart", spinStart);
        out.putLong("lever", leverAt);
        out.putBoolean("leverOk", leverOk);
        if (player != null) out.store("player", UUIDUtil.CODEC, player);
        out.putString("name", playerName);
        out.putInt("lineBet", lineBet);
        out.putIntArray("mult", lineMult);
        out.putLong("win", lastWin);
        out.putLong("jack", lastJackpot);
        out.putInt("jackLine", jackpotLine);
        out.putLong("settled", settledAt);
        out.putLong("pool", jackpotShown);
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        phase = in.getIntOr("phase", IDLE) == SPINNING ? SPINNING : IDLE;
        betLevel = Math.max(0, Math.min(SlotRules.LINE_BETS.length - 1, in.getIntOr("bet", 2)));
        int[] f = in.getIntArray("from").orElse(new int[0]), s = in.getIntArray("stops").orElse(new int[0]);
        for (int r = 0; r < SlotRules.REELS; r++) {
            from[r] = r < f.length ? Math.floorMod(f[r], SlotRules.stops(r)) : 0;
            stops[r] = r < s.length ? Math.floorMod(s[r], SlotRules.stops(r)) : 0;
        }
        spinStart = in.getLongOr("spinStart", Long.MIN_VALUE / 4);
        leverAt = in.getLongOr("lever", Long.MIN_VALUE / 4);
        leverOk = in.getBooleanOr("leverOk", false);
        player = in.read("player", UUIDUtil.CODEC).orElse(null);
        playerName = in.getStringOr("name", "");
        lineBet = in.getIntOr("lineBet", 0);
        int[] m = in.getIntArray("mult").orElse(new int[0]);
        for (int k = 0; k < lineMult.length; k++) lineMult[k] = k < m.length ? Math.max(0, m[k]) : 0;
        lastWin = in.getLongOr("win", 0);
        lastJackpot = in.getLongOr("jack", 0);
        jackpotLine = in.getIntOr("jackLine", -1);
        settledAt = in.getLongOr("settled", Long.MIN_VALUE / 4);
        jackpotShown = in.getLongOr("pool", SlotRules.JACKPOT_SEED);
        // 돌던 중에 저장됐다면 멈춤 소리는 건너뛰고 정산만 한다
        reelsStopped = phase == SPINNING && level != null && level.getGameTime() >= spinStart + REEL_STOP[SlotRules.REELS - 1] ? SlotRules.REELS : 0;
        whirring = phase != SPINNING || level == null || level.getGameTime() > spinStart;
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
