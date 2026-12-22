package dev.newyear.countdown.casino;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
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
 * 파클 한 판의 진행 (서버 권위).
 *
 * 열림(OPEN) — 칩을 들고 빈자리를 누르면 앉으면서 그 칩이 판돈이 되고, 다음 사람은 자리를 누르면 같은 판돈을 내고 앉는다. 점수판을 누르면 목표 점수가 바뀐다.
 * 둘 이상이면 모두 "준비"를 눌러 시작하고, 혼자면 "눈사람전"으로 눈사람과 겨룬다.
 * → 차례마다: 던지기 기다림(WAIT) → 컵을 흔들어 던짐(ROLLING) → 점수가 되는 주사위를 눌러 고름(CHOOSE) → 더 굴리거나(ROLL) 멈춰서 적는다(BANK → BANKED).
 *   던진 주사위에 점수가 없으면 파클(FARKLE): 이번 차례에 모은 점수를 잃는다. 여섯을 모두 고르면 여섯을 다시 굴린다.
 * → 누군가 목표에 닿으면 나머지가 한 번씩 더 → 결과(RESULT): 가장 높은 사람이 판돈을 모두 가져간다. 자리는 그대로 두어 "준비"만 누르면 같은 판돈으로 한 판 더.
 *
 * 차례 시간이 지나면 고를 수 있는 가장 높은 점수로 멈춘 것으로 치고, 두 번 이어서 자리를 비우면 기권이다.
 * 판 도중 테이블이 사라지면 낸 판돈을 돌려준다. 게임 시각 기준이라 저장·재시작 뒤에도 이어진다.
 */
public class FarkleBlockEntity extends BlockEntity implements ChipHolder {
    public static final int OPEN = 0, WAIT = 1, ROLLING = 2, CHOOSE = 3, FARKLE = 4, BANKED = 5, RESULT = 6;
    /** 던지기: 컵을 흔드는 시간 + 주사위가 굴러 멈추는 시간 (client/FarkleRenderer 와 tools/sounds/farkle.py 가 같은 값을 쓴다). */
    public static final int SHAKE = 9, FLY = 20, ROLL_TICKS = SHAKE + FLY;
    public static final int TURN_TICKS = 600, FARKLE_TICKS = 34, BANK_TICKS = 20, RESULT_TICKS = 130, START_TICKS = 12, READY_TICKS = 300, IDLE_TICKS = 1200;
    /** 눈사람이 던지기 전에, 고르기 전에, 고른 뒤에 뜸 들이는 시간. */
    private static final int SNOW_WAIT = 14, SNOW_LOOK = 14, SNOW_PICKED = 16;

    /** 버튼(동작). */
    public static final int READY = 0, SOLO = 1, ROLL = 2, BANK = 3;
    public static final String[] ACTION_IDS = {"ready", "solo", "roll", "bank"};
    /** 조준점이 가리키는 곳. */
    public static final int NONE = 0, BUTTON = 1, DIE = 2, CUP = 3, TRAY = 4, RACK = 5, SIGN = 6, SNOWMAN = 7, SEAT = 8;
    /** 주사위 상태: 판 위, 이번에 고름, 앞서 골라 둠. */
    public static final int FREE = 0, PICKED = 1, LOCKED = 2;
    private static final int[] NO_BUTTONS = new int[0];
    private static final SecureRandom RNG = new SecureRandom();
    private static final long NEVER = Long.MIN_VALUE / 4;

    public static final class Seat {
        public UUID player;
        public String name = "";
        /** 낸 판돈 (0 = 앉아만 있음). */
        public long paid;
        /** 판돈이 올라간 시각 (떨어지는 연출). */
        public long paidAt = NEVER;
        public boolean ready;
        /** 이번 판에 겨루는 중 (기권하면 꺼진다). */
        public boolean playing;
        public int total;
        /** 마지막 차례에 얻은 점수 (0 = 파클·넘김) 와 그 시각. */
        public int gain;
        public long gainAt = NEVER;
        /** 이어서 비운 차례 수. */
        int missed;
        /** 결과에서 받은 칩 (-1 = 아직). */
        public long won = -1;
        /** 앉아서 아무것도 하지 않은 때부터. */
        long idleSince;

        public boolean taken() {
            return player != null;
        }

        void clear() {
            player = null;
            name = "";
            paid = 0;
            paidAt = NEVER;
            reset();
        }

        void reset() {
            ready = false;
            playing = false;
            total = 0;
            gain = 0;
            gainAt = NEVER;
            missed = 0;
            won = -1;
        }
    }

    /** 자리 넷과 눈사람(FarkleTable.SNOW). */
    public final Seat[] seats = new Seat[FarkleTable.ALL];
    public int phase = OPEN;
    /** 목표 점수 (FarkleRules.TARGETS 의 번호) 와 한 사람이 내는 판돈. */
    public int target = FarkleRules.DEFAULT_TARGET;
    public long stake;
    public boolean solo;
    public int turn = -1;
    /** 이번 차례에 앞서 골라 둔 점수의 합. */
    public int turnPts;
    /** 주사위 여섯: 눈, 상태, 상태가 바뀐 시각. kept = 고른 순서. */
    public final int[] face = new int[FarkleRules.DICE], state = new int[FarkleRules.DICE];
    public final long[] movedAt = new long[FarkleRules.DICE];
    public final List<Integer> kept = new ArrayList<>();
    /** 마지막에 던진 주사위들 (mask), 멈추는 자리의 씨앗, 던진 시각, 이번 차례에 던진 횟수. */
    public int rolled;
    public long seed, rollAt = NEVER;
    public int rolls;
    /** 바로 앞 던짐이 핫 다이스(여섯을 모두 골라 다시 던짐)였는지. */
    public boolean hot;
    public long phaseEnd, turnEnd;
    /** 열림: 준비된 사람끼리 시작할 시각 (-1 = 아직). */
    public long deadline = -1;
    /** 목표에 처음 닿은 자리 (-1 = 아직) 와 마지막 한 차례가 남은 자리들 (mask). */
    public int reached = -1;
    private int lastTurns;
    /** 이번 차례에 눈사람이 대충 두는지. */
    private boolean careless;
    private long snowAt;
    private FarkleRules.Choice snowChoice;
    /** 기권하려고 한 번 누른 사람과 시각. */
    private UUID quitBy;
    private long quitAt = NEVER;
    /** 누르고 있는 마우스가 같은 곳을 되풀이해 누르지 않게: 사람마다 마지막에 누른 {시각, 곳}. */
    private final Map<UUID, long[]> held = new HashMap<>();

    public FarkleBlockEntity(BlockPos pos, BlockState state) {
        super(Casino.FARKLE_BE, pos, state);
        for (int i = 0; i < seats.length; i++) seats[i] = new Seat();
        Arrays.fill(face, 1);
    }

    public Direction facing() {
        BlockState s = getBlockState();
        return s.hasProperty(FarkleBlock.FACING) ? s.getValue(FarkleBlock.FACING) : Direction.NORTH;
    }

    public Vec3 local(Vec3 world) {
        double[] l = RouletteLayout.toLocal(worldPosition, facing(), world);
        return new Vec3(l[0], l[1], l[2]);
    }

    public Vec3 world(double x, double y, double z) {
        return RouletteLayout.toWorld(worldPosition, facing(), x, y, z);
    }

    // ------------------------------------------------------------------ 상태 읽기 (서버·클라이언트 공용)

    public int targetScore() {
        return FarkleRules.TARGETS[target];
    }

    public int seated() {
        int n = 0;
        for (int i = 0; i < FarkleTable.SEATS; i++) if (seats[i].taken()) n++;
        return n;
    }

    public int seatOf(UUID id) {
        for (int i = 0; i < FarkleTable.SEATS; i++) if (id != null && id.equals(seats[i].player)) return i;
        return -1;
    }

    public boolean inGame() {
        return phase != OPEN;
    }

    /** 지금 결정할 사람의 자리 (눈사람 차례나 움직이는 중이면 -1). */
    public int deciding() {
        return (phase == WAIT || phase == CHOOSE) && turn >= 0 && turn < FarkleTable.SEATS ? turn : -1;
    }

    /** 판 위에 있는 주사위 수. */
    public int free() {
        int n = 0;
        for (int s : state) if (s == FREE) n++;
        return n;
    }

    /** 이번에 고른 주사위의 점수 (0 = 아직 없거나 그렇게는 고를 수 없음). */
    public int pickedScore() {
        int[] c = new int[7];
        for (int i = 0; i < state.length; i++) if (state[i] == PICKED) c[face[i]]++;
        return FarkleRules.score(c);
    }

    public int pickedCount() {
        int n = 0;
        for (int s : state) if (s == PICKED) n++;
        return n;
    }

    /** 지금 고른 채로 굴리면 던질 주사위 수. */
    public int nextDice() {
        if (phase == WAIT) return FarkleRules.DICE;
        int n = free();
        return n == 0 ? FarkleRules.DICE : n;
    }

    /** 이번 던짐에서 고를 수 있는 주사위 (mask, 주사위 번호 기준). */
    public int usable() {
        if (phase != CHOOSE) return 0;
        int[] idx = trayDice();
        int m = FarkleRules.usable(faces(idx)), out = 0;
        for (int k = 0; k < idx.length; k++) if ((m >> k & 1) != 0) out |= 1 << idx[k];
        return out;
    }

    /** 이번에 던져서 아직 잠기지 않은 주사위 번호들 (고른 것 포함). */
    private int[] trayDice() {
        int[] out = new int[FarkleRules.DICE];
        int n = 0;
        for (int i = 0; i < state.length; i++) if (state[i] != LOCKED) out[n++] = i;
        return Arrays.copyOf(out, n);
    }

    private int[] faces(int[] idx) {
        int[] f = new int[idx.length];
        for (int k = 0; k < idx.length; k++) f[k] = face[idx[k]];
        return f;
    }

    private long spotSeed;
    private int spotMask = -1;
    private double[][] spots;

    /** 주사위 i 가 던져져 멈춘 자리 {x, z, 도는 각}. 지난번에 던지지 않았으면 null. */
    public double[] spot(int i) {
        if (spots == null || spotSeed != seed || spotMask != rolled) {
            double[][] p = FarkleTable.spots(seed, Integer.bitCount(rolled));
            spots = new double[FarkleRules.DICE][];
            for (int d = 0, k = 0; d < FarkleRules.DICE; d++) if ((rolled >> d & 1) != 0) spots[d] = p[k++];
            spotSeed = seed;
            spotMask = rolled;
        }
        return spots[i];
    }

    /** 새로 던지기 전에 주사위가 있던 자리 {x, z} (클라이언트: 컵으로 모으는 연출). */
    public final double[][] before = new double[FarkleRules.DICE][];

    private void rememberSpots() {
        for (int i = 0; i < FarkleRules.DICE; i++) {
            before[i] = turn < 0 || rolls == 0 ? null : state[i] != FREE ? FarkleTable.keptPos(turn, kept.indexOf(i)) : spot(i);
        }
    }

    /** 자리 s 앞에 지금 떠 있는 버튼들 (서버의 누름 판정과 클라이언트 그림이 같은 목록을 쓴다). */
    public int[] buttons(int s) {
        if (s >= FarkleTable.SEATS || !seats[s].taken()) return NO_BUTTONS;
        if (phase == OPEN) return new int[]{seated() >= 2 ? READY : SOLO};
        if (s != turn) return NO_BUTTONS;
        if (phase == WAIT) return new int[]{ROLL};
        if (phase == CHOOSE) return new int[]{ROLL, BANK};
        return NO_BUTTONS;
    }

    /** 눈(eye)에서 hit 을 보는 시선이 가리키는 곳 {종류, 자리 또는 주사위, 동작} (로컬 좌표). 서버와 클라이언트가 함께 쓴다. */
    public int[] zone(Vec3 eye, Vec3 hit) {
        double[] e = {eye.x, eye.y, eye.z}, h = {hit.x, hit.y, hit.z};
        if (phase == CHOOSE && turn < FarkleTable.SEATS) {
            int best = -1;
            double miss = 0.088;
            for (int i = 0; i < state.length; i++) {
                if (state[i] == LOCKED) continue;
                double[] p = state[i] == PICKED ? FarkleTable.keptPos(turn, kept.indexOf(i)) : spot(i);
                if (p == null) continue;
                double m = FarkleTable.miss(e, h, p[0], p[1]);
                if (m < miss) {
                    best = i;
                    miss = m;
                }
            }
            if (best >= 0) return new int[]{DIE, best, 0};
        }
        if (deciding() >= 0 && FarkleTable.cupHit(turn, e, h)) return new int[]{CUP, turn, 0};
        for (int s = 0; s < FarkleTable.SEATS; s++) {
            int[] b = buttons(s);
            int k = FarkleTable.buttonAt(s, b.length, hit.x, hit.y, hit.z);
            if (k >= 0) return new int[]{BUTTON, s, b[k]};
        }
        if (FarkleTable.onRack(hit.x, hit.y, hit.z)) return new int[]{RACK, 0, 0};
        if (FarkleTable.onSign(hit.x, hit.y, hit.z)) return new int[]{SIGN, 0, 0};
        if (FarkleTable.onSnowman(hit.x, hit.y, hit.z)) return new int[]{SNOWMAN, 0, 0};
        if (FarkleTable.onTray(hit.x, hit.y, hit.z)) return new int[]{TRAY, 0, 0};
        int s = FarkleTable.seatAt(hit.x, hit.y, hit.z);
        return s >= 0 ? new int[]{SEAT, s, 0} : new int[]{NONE, 0, 0};
    }

    /** 자리 s 말고 가장 높은 점수. */
    public int rival(int s) {
        int best = 0;
        for (int i = 0; i < seats.length; i++) if (i != s && seats[i].playing) best = Math.max(best, seats[i].total);
        return best;
    }

    public Component nameOf(int s) {
        return s == FarkleTable.SNOW ? Component.translatable("casino.newyearcountdown.farkle.snowman") : Component.literal(seats[s].name);
    }

    // ------------------------------------------------------------------ 상호작용 (서버)

    public void use(ServerPlayer p, ItemStack chip, Vec3 hit) {
        int[] z = zone(local(p.getEyePosition()), local(hit));
        // 마우스를 누르고 있으면 4틱마다 다시 들어온다: 자리에 칩을 쌓는 것 말고는 한 번 누른 것으로 친다
        long now = level.getGameTime(), key = z[0] * 100L + z[1] * 10L + z[2];
        if (held.size() > 64) held.clear();
        long[] last = held.put(p.getUUID(), new long[]{now, key});
        boolean stacking = z[0] == SEAT && !p.isSecondaryUseActive();
        if (!stacking && last != null && now - last[0] <= 5 && last[1] == key) return;

        switch (z[0]) {
            case BUTTON -> press(p, z[1], z[2]);
            case DIE -> {
                if (mine(p, turn)) toggle(p, z[1]);
            }
            case CUP -> {
                if (mine(p, turn)) press(p, turn, ROLL);
            }
            case TRAY -> {
                if (phase == OPEN) p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.farkle.hint.seat"));
                else if (deciding() >= 0 && mine(p, turn)) {
                    if (phase == WAIT) press(p, turn, ROLL);
                    else if (p.isSecondaryUseActive()) pickBest();
                }
            }
            case RACK -> ChipExchangeMenu.open(p, getBlockPos());
            case SIGN -> nextTarget(p);
            case SNOWMAN -> {
                sendRules(p);
                playAt(world(FarkleTable.SNOW_X, FarkleTable.HEAD_Y, FarkleTable.SNOW_Z), SoundEvents.SNOW_STEP, 0.7f, 1.4f);
            }
            case SEAT -> seatClick(p, z[1], chip, hit);
            default -> {
            }
        }
    }

    private boolean mine(ServerPlayer p, int s) {
        if (p.getUUID().equals(seats[s].player)) return true;
        p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.farkle.not_yours", nameOf(s)));
        return false;
    }

    /** 채팅으로 점수표와 진행 방법. */
    public void sendRules(ServerPlayer p) {
        p.sendSystemMessage(Component.translatable("casino.newyearcountdown.farkle.rules.title").withStyle(ChatFormatting.GOLD));
        for (int i = 1; i <= 7; i++) {
            p.sendSystemMessage(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.translatable("casino.newyearcountdown.farkle.rules." + i, CasinoChips.format(targetScore()), FarkleRules.SOLO_FEE)
                            .withStyle(ChatFormatting.WHITE)));
        }
    }

    private void nextTarget(ServerPlayer p) {
        if (inGame()) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.farkle.target.locked"));
            return;
        }
        if (seated() > 0 && seatOf(p.getUUID()) < 0) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.farkle.target.seated"));
            return;
        }
        target = (target + 1) % FarkleRules.TARGETS.length;
        for (Seat s : seats) s.ready = false;   // 목표가 바뀌면 다시 준비
        deadline = -1;
        playAt(world((FarkleTable.SIGN_X0 + FarkleTable.SIGN_X1) / 2, FarkleTable.SIGN_Y1, FarkleTable.SIGN_Z), SoundEvents.UI_BUTTON_CLICK.value(), 0.35f, 1.3f);
        sync();
    }

    private void seatClick(ServerPlayer p, int s, ItemStack chip, Vec3 hit) {
        Seat seat = seats[s];
        int at = seatOf(p.getUUID());
        if (p.isSecondaryUseActive()) {
            if (at == s) leave(p, s, hit);
            return;
        }
        if (seat.taken() && at != s) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.farkle.seat_taken", seat.name));
            return;
        }
        if (inGame()) {
            p.sendOverlayMessage(Component.translatable(at == s ? "casino.newyearcountdown.farkle.in_game" : "casino.newyearcountdown.farkle.hint.wait"));
            return;
        }
        if (at >= 0 && at != s) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.farkle.already", at + 1));
            return;
        }
        int others = seated() - (at == s ? 1 : 0);
        if (others > 0) {
            // 판돈은 먼저 앉은 사람이 정했다: 같은 만큼 한 번에 낸다
            if (seat.paid > 0) p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.farkle.stake_fixed", CasinoChips.format(stake)));
            else if (payStake(p, seat, hit)) sit(p, seat);
            return;
        }
        int tier = Casino.tierOf(chip);
        if (tier < 0) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.farkle.need_chip"));
            return;
        }
        long value = CasinoChips.VALUES[tier];
        if (seat.paid + value > FarkleRules.MAX_STAKE) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.farkle.limit", CasinoChips.format(FarkleRules.MAX_STAKE)));
            return;
        }
        chip.consume(1, p);
        seat.paid += value;
        seat.paidAt = level.getGameTime();
        stake = seat.paid;
        playAt(hit, Casino.CHIP, 0.8f, 0.9f + level.getRandom().nextFloat() * 0.3f);
        sit(p, seat);
    }

    private void sit(ServerPlayer p, Seat seat) {
        seat.player = p.getUUID();
        seat.name = p.getGameProfile().name();
        seat.idleSince = level.getGameTime();
        sync();
    }

    /** 판돈을 아직 안 냈으면 가방에서 낸다. 모자라면 안내하고 false. */
    private boolean payStake(ServerPlayer p, Seat seat, Vec3 at) {
        long need = stake - seat.paid;
        if (stake <= 0) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.farkle.need_chip"));
            return false;
        }
        if (need <= 0) return true;
        if (!CasinoBank.pay(p, need)) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.farkle.cant_afford", CasinoChips.format(need)));
            return false;
        }
        seat.paid = stake;
        seat.paidAt = level.getGameTime();
        playAt(at, Casino.CHIP, 0.8f, 1.0f);
        return true;
    }

    /** 일어나기: 판 밖에서는 판돈을 돌려받고, 판 도중에는 한 번 더 눌러야 기권한다. */
    private void leave(ServerPlayer p, int s, Vec3 hit) {
        Seat seat = seats[s];
        long now = level.getGameTime();
        if (phase == RESULT) return;   // 곧 열린다
        if (inGame()) {
            if (!seat.playing) return;
            if (!p.getUUID().equals(quitBy) || now - quitAt > 80) {
                quitAt = now;
                quitBy = p.getUUID();
                p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.farkle.quit_confirm", CasinoChips.format(seat.paid)));
                return;
            }
            quitBy = null;
            forfeit(s, now);
            return;
        }
        long back = seat.paid;
        CasinoBank.giveValue(p, back);
        seat.clear();
        afterLeave();
        if (back > 0) p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.withdrew", CasinoChips.format(back)));
        playAt(hit, Casino.CHIP, 0.7f, 0.8f);
        sync();
    }

    /** 누가 일어난 뒤: 아무도 없으면 판돈을 비우고, 시작 시각을 다시 센다. */
    private void afterLeave() {
        if (seated() == 0) stake = 0;
        else if (seated() == 1) for (Seat s : seats) s.ready = false;
        deadline = -1;
        checkReady(level.getGameTime());
    }

    private void press(ServerPlayer p, int s, int action) {
        if (!mine(p, s)) return;
        Seat seat = seats[s];
        long now = level.getGameTime();
        double[] b = FarkleTable.buttonPos(s, 0, 1);
        Vec3 at = world(b[0], FarkleTable.TOP + 0.05, b[1]);
        switch (action) {
            case READY -> {
                if (phase != OPEN || seat.ready || tooSmall(p) || !payStake(p, seat, at)) return;
                seat.ready = true;
                seat.idleSince = now;
                playAt(at, SoundEvents.UI_BUTTON_CLICK.value(), 0.35f, 1.4f);
                checkReady(now);
                sync();
            }
            case SOLO -> {
                if (phase != OPEN || seated() != 1) return;
                if (stake > FarkleRules.SOLO_MAX) {
                    p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.farkle.solo_limit", CasinoChips.format(FarkleRules.SOLO_MAX)));
                    return;
                }
                if (!tooSmall(p) && payStake(p, seat, at)) start(now, true);
            }
            case ROLL, BANK -> {
                if (s != turn || phase != CHOOSE && !(phase == WAIT && action == ROLL)) return;
                if (phase == CHOOSE && pickedScore() == 0) {
                    p.sendOverlayMessage(Component.translatable(pickedCount() == 0 ? "casino.newyearcountdown.farkle.pick_first" : "casino.newyearcountdown.farkle.pick_invalid"));
                    return;
                }
                seat.missed = 0;
                if (action == ROLL) roll(now);
                else bank(now);
            }
            default -> {
            }
        }
    }

    private boolean tooSmall(ServerPlayer p) {
        if (stake >= FarkleRules.MIN_STAKE) return false;
        p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.farkle.min", CasinoChips.format(FarkleRules.MIN_STAKE)));
        return true;
    }

    private void toggle(ServerPlayer p, int i) {
        if (phase != CHOOSE || state[i] == LOCKED) return;
        if (state[i] == FREE && (usable() >> i & 1) == 0) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.farkle.no_score", face[i]));
            return;
        }
        seats[turn].missed = 0;
        set(i, state[i] == FREE ? PICKED : FREE);
        dieSound(i);
        sync();
    }

    private void set(int i, int to) {
        if (state[i] == to) return;
        if (to == FREE) kept.remove((Integer) i);
        else if (!kept.contains(i)) kept.add(i);
        state[i] = to;
        movedAt[i] = level.getGameTime();
    }

    /** 점수가 가장 높은 조합을 한 번에 고른다. 이미 그렇게 골랐으면 모두 내려놓는다. */
    private void pickBest() {
        int[] idx = trayDice();
        int m = FarkleRules.bestMask(faces(idx));
        boolean same = true;
        for (int k = 0; k < idx.length; k++) same &= (state[idx[k]] == PICKED) == ((m >> k & 1) != 0);
        choose(idx, same ? 0 : m);
        sync();
    }

    private void choose(int[] idx, int mask) {
        int moved = -1;
        for (int k = 0; k < idx.length; k++) {
            int to = (mask >> k & 1) != 0 ? PICKED : FREE;
            if (state[idx[k]] != to) moved = idx[k];
            set(idx[k], to);
        }
        if (moved >= 0) dieSound(moved);
    }

    // ------------------------------------------------------------------ 진행

    public static void serverTick(Level world, BlockPos pos, BlockState state, FarkleBlockEntity be) {
        if (world instanceof ServerLevel sl) be.tick(sl);
    }

    private void tick(ServerLevel sl) {
        long now = sl.getGameTime();
        switch (phase) {
            case OPEN -> {
                if (deadline >= 0 && now >= deadline) start(now, false);
                else if (now % 20 == 0 && seated() > 0) dropIdle(sl, now);
            }
            case WAIT -> {
                if (turn == FarkleTable.SNOW) {
                    if (now >= snowAt) roll(now);
                } else if (now >= turnEnd) timeout(now);
            }
            case ROLLING -> {
                if (now >= phaseEnd) landed(now);
            }
            case CHOOSE -> {
                if (turn == FarkleTable.SNOW) snowThink(now);
                else if (now >= turnEnd) timeout(now);
            }
            case FARKLE, BANKED -> {
                if (now >= phaseEnd) nextTurn(now);
            }
            default -> {
                if (now >= phaseEnd) reopen(now);
            }
        }
    }

    /** 준비 상태를 보고 시작 시각을 정한다: 모두 준비면 바로, 둘 이상이면 READY_TICKS 뒤에 준비된 사람끼리. */
    private void checkReady(long now) {
        int n = seated(), r = 0;
        for (Seat s : seats) if (s.ready) r++;
        if (n < 2 || r < 2) deadline = -1;
        else if (r == n) deadline = now + START_TICKS;
        else if (deadline < 0) deadline = now + READY_TICKS;
    }

    /** 앉아만 있는 사람(멀리 갔거나, 나갔거나, 오래 준비하지 않은)을 내보내고 판돈을 돌려준다. */
    private void dropIdle(ServerLevel sl, long now) {
        boolean changed = false;
        for (int i = 0; i < FarkleTable.SEATS; i++) {
            Seat s = seats[i];
            if (!s.taken()) continue;
            ServerPlayer p = player(s.player);
            boolean gone = p == null || p.level() != sl || p.position().distanceToSqr(Vec3.atCenterOf(worldPosition)) > 16 * 16;
            if (!gone && (s.ready || now - s.idleSince < IDLE_TICKS)) continue;
            CasinoBank.credit(sl.getServer(), s.player, s.name, s.paid);
            if (p != null) p.sendSystemMessage(Component.translatable("casino.newyearcountdown.farkle.idle").withStyle(ChatFormatting.GRAY));
            s.clear();
            changed = true;
        }
        if (changed) {
            afterLeave();
            sync();
        }
    }

    private void start(long now, boolean withSnowman) {
        deadline = -1;
        MinecraftServer server = level.getServer();
        solo = withSnowman;
        List<Integer> in = new ArrayList<>();
        for (int i = 0; i < FarkleTable.SEATS; i++) {
            Seat s = seats[i];
            if (!s.taken()) continue;
            if (!solo && !s.ready) {
                // 준비하지 않은 사람은 이번 판에서 빠진다
                if (server != null) CasinoBank.credit(server, s.player, s.name, s.paid);
                s.clear();
                continue;
            }
            s.reset();
            s.playing = true;
            in.add(i);
        }
        Seat snow = seats[FarkleTable.SNOW];
        snow.clear();
        if (solo) {
            snow.playing = true;
            snow.paid = stake;
            snow.paidAt = now;
            in.add(FarkleTable.SNOW);
        }
        reached = -1;
        lastTurns = 0;
        beginTurn(in.get(RNG.nextInt(in.size())), now);
        sync();
    }

    private void beginTurn(int s, long now) {
        turn = s;
        turnPts = 0;
        rolls = 0;
        rolled = 0;
        hot = false;
        kept.clear();
        Arrays.fill(state, FREE);
        phase = WAIT;
        turnEnd = now + TURN_TICKS;
        if (s == FarkleTable.SNOW) {
            snowAt = now + SNOW_WAIT;
            careless = RNG.nextDouble() < FarkleRules.careless(target);
            return;
        }
        ServerPlayer p = player(seats[s].player);
        if (p == null) return;
        // 평소의 "내 차례"는 화면 오른쪽 위와 소리로 충분하다. 넘어야 할 점수가 정해진 마지막 차례만 글로 알린다
        if (reached >= 0) p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.farkle.last_turn", CasinoChips.format(rival(s))));
        notify(p, SoundEvents.NOTE_BLOCK_PLING.value(), 0.5f, reached >= 0 ? 1.2f : 1.5f);
    }

    /** 고른 주사위를 잠그고 남은 주사위를 던진다. 여섯을 모두 골랐으면 여섯을 다시. */
    private void roll(long now) {
        hot = false;
        if (phase == CHOOSE) {
            turnPts += pickedScore();
            lockPicked();
            if (free() == 0) {
                hot = true;
                kept.clear();
                Arrays.fill(state, FREE);
            }
        }
        rolled = 0;
        for (int i = 0; i < state.length; i++) {
            if (state[i] != FREE) continue;
            rolled |= 1 << i;
            face[i] = 1 + RNG.nextInt(6);
            movedAt[i] = NEVER;
        }
        seed = RNG.nextLong();
        rollAt = now;
        rolls++;
        phase = ROLLING;
        phaseEnd = now + ROLL_TICKS;
        double[] c = FarkleTable.cup(turn);
        Vec3 at = world(c[0] * 0.6, FarkleTable.TOP + 0.1, c[1] * 0.6);
        playAt(at, Integer.bitCount(rolled) >= 4 ? Casino.DICE_ROLL : Casino.DICE_ROLL_FEW, 0.9f, 0.97f + level.getRandom().nextFloat() * 0.06f);
        if (hot) playAt(at, Casino.DICE_HOT, 0.8f, 1.0f);
        sync();
    }

    private void lockPicked() {
        for (int i = 0; i < state.length; i++) if (state[i] == PICKED) state[i] = LOCKED;
    }

    private void landed(long now) {
        int[] idx = trayDice();
        int[] f = faces(idx);
        if (FarkleRules.farkled(f)) {
            Seat s = seats[turn];
            s.gain = 0;
            s.gainAt = now;
            phase = FARKLE;
            phaseEnd = now + FARKLE_TICKS;
            playAt(world(0, FarkleTable.TOP + 0.1, 0), Casino.DICE_FARKLE, 0.9f, 1.0f);
            sync();
            return;
        }
        phase = CHOOSE;
        turnEnd = now + TURN_TICKS;
        if (turn == FarkleTable.SNOW) {
            snowChoice = null;
            snowAt = now + SNOW_LOOK;
        } else {
            // 고를 수 있는 것이 하나뿐이면 골라 놓는다
            List<Integer> o = FarkleRules.options(f);
            if (o.size() == 1) choose(idx, o.get(0));
        }
        sync();
    }

    private void bank(long now) {
        Seat s = seats[turn];
        s.gain = turnPts + pickedScore();
        s.gainAt = now;
        s.total += s.gain;
        turnPts = s.gain;
        lockPicked();
        phase = BANKED;
        phaseEnd = now + BANK_TICKS;
        double[] c = FarkleTable.seat(turn);
        playAt(world(c[0], FarkleTable.TOP + 0.1, c[1]), SoundEvents.EXPERIENCE_ORB_PICKUP, 0.35f, 0.8f + Math.min(0.8f, s.gain / 2000f));
        if (reached < 0 && s.total >= targetScore()) {
            reached = turn;
            Component msg = Component.translatable("casino.newyearcountdown.farkle.reached", nameOf(turn), CasinoChips.format(s.total));
            for (int i = 0; i < seats.length; i++) {
                if (i == turn || !seats[i].playing) continue;
                lastTurns |= 1 << i;
                ServerPlayer p = player(seats[i].player);
                if (p != null) p.sendOverlayMessage(msg);
            }
        }
        sync();
    }

    /** 다음 사람에게 넘긴다. 마지막 한 바퀴가 끝났으면 정산. */
    private void nextTurn(long now) {
        lastTurns &= ~(1 << turn);
        for (int k = 1; k <= seats.length; k++) {
            int s = (turn + k) % seats.length;
            if (!seats[s].playing || reached >= 0 && (lastTurns >> s & 1) == 0) continue;
            beginTurn(s, now);
            sync();
            return;
        }
        settle(now);
    }

    /** 차례 시간이 다 됐다: 던진 주사위가 있으면 가장 높은 점수로 멈추고, 이어서 두 번 비우거나 접속을 끊었으면 기권. */
    private void timeout(long now) {
        Seat s = seats[turn];
        s.missed++;
        ServerPlayer p = player(s.player);
        if (s.missed >= 2 || p == null) {
            if (p != null) p.sendSystemMessage(Component.translatable("casino.newyearcountdown.farkle.forfeit_idle").withStyle(ChatFormatting.GRAY));
            forfeit(turn, now);
            return;
        }
        p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.farkle.timeout"));
        if (phase == CHOOSE) {
            if (pickedScore() == 0) {
                int[] idx = trayDice();
                choose(idx, FarkleRules.bestMask(faces(idx)));
            }
            bank(now);
            return;
        }
        s.gain = 0;
        s.gainAt = now;
        nextTurn(now);
    }

    private void forfeit(int s, long now) {
        seats[s].playing = false;
        lastTurns &= ~(1 << s);
        int left = 0;
        for (Seat x : seats) if (x.playing) left++;
        if (left <= 1) settle(now);
        else if (s == turn) nextTurn(now);
        else sync();
    }

    /** 눈사람의 결정: 잠깐 보고, 고르고, 다시 던지거나 멈춘다. */
    private void snowThink(long now) {
        if (now < snowAt) return;
        if (snowChoice == null) {
            int[] idx = trayDice();
            int me = FarkleTable.SNOW;
            snowChoice = FarkleRules.decide(faces(idx), turnPts, seats[me].total, rival(me), targetScore(), reached >= 0, careless);
            choose(idx, snowChoice.mask());
            snowAt = now + SNOW_PICKED;
            sync();
        } else if (snowChoice.roll()) roll(now);
        else bank(now);
    }

    private void settle(long now) {
        phase = RESULT;
        phaseEnd = now + RESULT_TICKS;
        if (!(level instanceof ServerLevel sl)) return;
        MinecraftServer server = sl.getServer();
        int best = -1, winners = 0;
        long pot = 0;
        Component top = Component.empty();
        for (Seat s : seats) {
            pot += s.paid;
            if (s.playing) best = Math.max(best, s.total);
        }
        for (int i = 0; i < seats.length; i++) {
            if (!seats[i].playing || seats[i].total != best) continue;
            if (winners++ == 0) top = nameOf(i);
        }
        boolean first = true;
        for (int i = 0; i < seats.length; i++) {
            Seat s = seats[i];
            if (s.paid <= 0) continue;
            boolean won = s.playing && s.total == best;
            long back = 0;
            if (won) {
                back = solo && winners == 1 ? FarkleRules.soloReturn(stake) : pot / winners;
                if (!solo && first) back += pot % winners;
                first = false;
            }
            s.won = back;
            if (i == FarkleTable.SNOW) continue;
            CasinoBank.credit(server, s.player, s.name, back);
            CasinoBank.record(server, s.player, s.name, s.paid, back);
            long net = back - s.paid;
            ServerPlayer p = player(s.player);
            if (p != null) {
                Component text = won && winners == 1 ? Component.translatable("casino.newyearcountdown.farkle.result.first", CasinoChips.format(s.total))
                        : Component.translatable("casino.newyearcountdown.farkle.result.other", CasinoChips.format(s.total), top, CasinoChips.format(Math.max(0, best)));
                MutableComponent line = Component.translatable(net > 0 ? "casino.newyearcountdown.result.win" : back > 0 ? "casino.newyearcountdown.result.push" : "casino.newyearcountdown.result.lose",
                        text, CasinoChips.format(s.paid), CasinoChips.format(back), CasinoChips.format(Math.abs(net)));
                p.sendSystemMessage(line.withStyle(net > 0 ? ChatFormatting.GOLD : back > 0 ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
                if (net > 0) notify(p, Casino.WIN, 0.9f, 1.0f);
            }
            if (net >= CasinoBank.BIG_WIN) {
                Component msg = Component.translatable("casino.newyearcountdown.result.big", s.name,
                        Component.translatable("block.newyearcountdown.farkle_table"), CasinoChips.format(net)).withStyle(ChatFormatting.AQUA);
                for (ServerPlayer q : nearby(32)) if (q != p) q.sendSystemMessage(msg);   // 딴 사람은 위의 결과 줄로 이미 안다
            }
        }
        Vec3 c = world(0, FarkleTable.TOP + 0.4, 0);
        sl.sendParticles(ParticleTypes.SNOWFLAKE, c.x, c.y, c.z, 14, 0.6, 0.2, 0.6, 0.01);
        sync();
    }

    /** 결과를 다 보여 주고 다시 연다: 자리는 그대로, 판돈은 "준비"나 "눈사람전"을 누를 때 다시 낸다. */
    private void reopen(long now) {
        for (Seat s : seats) {
            s.paid = 0;
            s.paidAt = NEVER;
            s.reset();
            s.idleSince = now;
        }
        phase = OPEN;
        turn = -1;
        turnPts = 0;
        rolled = 0;
        kept.clear();
        Arrays.fill(state, FREE);
        reached = -1;
        lastTurns = 0;
        deadline = -1;
        sync();
    }

    @Override
    public long chipsOf(UUID id) {
        long v = 0;
        if (phase != RESULT) for (Seat s : seats) if (id.equals(s.player)) v += s.paid;
        return v;
    }

    /** 정산 전에 낸 판돈을 모두 주인에게 돌려준다 (테이블 철거·제거). */
    public void refundAll() {
        if (!(level instanceof ServerLevel sl)) return;
        for (int i = 0; i < FarkleTable.SEATS; i++) {
            Seat s = seats[i];
            if (s.taken() && phase != RESULT) CasinoBank.credit(sl.getServer(), s.player, s.name, s.paid);
        }
        for (Seat s : seats) s.clear();
        phase = OPEN;
        turn = -1;
        stake = 0;
        deadline = -1;
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        refundAll();
        super.preRemoveSideEffects(pos, state);
    }

    // ------------------------------------------------------------------ 도우미

    private ServerPlayer player(UUID id) {
        MinecraftServer server = level == null ? null : level.getServer();
        return server == null || id == null ? null : server.getPlayerList().getPlayer(id);
    }

    private List<ServerPlayer> nearby(double r) {
        List<ServerPlayer> out = new ArrayList<>();
        if (!(level instanceof ServerLevel sl)) return out;
        Vec3 c = Vec3.atCenterOf(worldPosition);
        for (ServerPlayer p : sl.players()) if (p.position().distanceToSqr(c) <= r * r) out.add(p);
        return out;
    }

    private void dieSound(int i) {
        double[] p = state[i] == PICKED ? FarkleTable.keptPos(turn, kept.indexOf(i)) : spot(i);
        if (p != null) playAt(world(p[0], FarkleTable.TOP + 0.05, p[1]), Casino.DICE_SET, 0.7f, (state[i] == PICKED ? 1.05f : 0.9f) + level.getRandom().nextFloat() * 0.1f);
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

    private static final com.mojang.serialization.Codec<List<Long>> TIMES = com.mojang.serialization.Codec.LONG.listOf();

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putInt("phase", phase);
        out.putInt("target", target);
        out.putLong("stake", stake);
        out.putBoolean("solo", solo);
        out.putInt("turn", turn);
        out.putInt("pts", turnPts);
        out.putIntArray("face", face.clone());   // 복사: 태그가 이 배열을 그대로 물고 있으면 나중에 바뀐 값이 저장된다
        out.putIntArray("state", state.clone());
        out.store("moved", TIMES, Arrays.stream(movedAt).boxed().toList());
        out.putIntArray("kept", kept.stream().mapToInt(Integer::intValue).toArray());
        out.putInt("rolled", rolled);
        out.putLong("seed", seed);
        out.putLong("rollAt", rollAt);
        out.putInt("rolls", rolls);
        out.putBoolean("hot", hot);
        out.putLong("phaseEnd", phaseEnd);
        out.putLong("turnEnd", turnEnd);
        out.putLong("deadline", deadline);
        out.putInt("reached", reached);
        out.putInt("last", lastTurns);
        out.putBoolean("lazy", careless);
        out.putLong("snowAt", snowAt);
        ValueOutput.ValueOutputList list = out.childrenList("seats");
        for (int i = 0; i < seats.length; i++) {
            Seat s = seats[i];
            if (!s.taken() && s.paid <= 0) continue;
            ValueOutput c = list.addChild();
            c.putInt("i", i);
            if (s.player != null) c.store("p", UUIDUtil.CODEC, s.player);
            c.putString("n", s.name);
            c.putLong("paid", s.paid);
            c.putLong("paidAt", s.paidAt);
            c.putInt("f", (s.ready ? 1 : 0) | (s.playing ? 2 : 0));
            c.putInt("t", s.total);
            c.putInt("g", s.gain);
            c.putLong("gAt", s.gainAt);
            c.putInt("m", s.missed);
            c.putLong("w", s.won);
            c.putLong("idle", s.idleSince);
        }
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        if (in.getLongOr("seed", 0) != seed) rememberSpots();
        phase = Math.max(OPEN, Math.min(RESULT, in.getIntOr("phase", OPEN)));
        target = Math.max(0, Math.min(FarkleRules.TARGETS.length - 1, in.getIntOr("target", FarkleRules.DEFAULT_TARGET)));
        stake = Math.max(0, in.getLongOr("stake", 0));
        solo = in.getBooleanOr("solo", false);
        turn = Math.max(-1, Math.min(FarkleTable.SNOW, in.getIntOr("turn", -1)));
        turnPts = in.getIntOr("pts", 0);
        int[] f = in.getIntArray("face").orElse(new int[0]), st = in.getIntArray("state").orElse(new int[0]);
        List<Long> mv = in.read("moved", TIMES).orElse(List.of());
        for (int i = 0; i < FarkleRules.DICE; i++) {
            face[i] = i < f.length ? Math.max(1, Math.min(6, f[i])) : 1;
            state[i] = i < st.length ? Math.max(FREE, Math.min(LOCKED, st[i])) : FREE;
            movedAt[i] = i < mv.size() ? mv.get(i) : NEVER;
        }
        kept.clear();
        for (int i : in.getIntArray("kept").orElse(new int[0])) if (i >= 0 && i < FarkleRules.DICE && state[i] != FREE && !kept.contains(i)) kept.add(i);
        for (int i = 0; i < FarkleRules.DICE; i++) if (state[i] != FREE && !kept.contains(i)) kept.add(i);
        rolled = in.getIntOr("rolled", 0) & 63;
        seed = in.getLongOr("seed", 0);
        rollAt = in.getLongOr("rollAt", NEVER);
        rolls = in.getIntOr("rolls", 0);
        hot = in.getBooleanOr("hot", false);
        phaseEnd = in.getLongOr("phaseEnd", 0);
        turnEnd = in.getLongOr("turnEnd", 0);
        deadline = in.getLongOr("deadline", -1);
        reached = in.getIntOr("reached", -1);
        lastTurns = in.getIntOr("last", 0);
        careless = in.getBooleanOr("lazy", false);
        snowAt = in.getLongOr("snowAt", 0);
        snowChoice = null;
        for (Seat s : seats) s.clear();
        for (ValueInput c : in.childrenListOrEmpty("seats")) {
            int i = c.getIntOr("i", -1);
            if (i < 0 || i >= seats.length) continue;
            UUID id = c.read("p", UUIDUtil.CODEC).orElse(null);
            if ((id == null) != (i == FarkleTable.SNOW)) continue;
            Seat s = seats[i];
            s.player = id;
            s.name = c.getStringOr("n", "");
            s.paid = Math.max(0, c.getLongOr("paid", 0));
            s.paidAt = c.getLongOr("paidAt", NEVER);
            int fl = c.getIntOr("f", 0);
            s.ready = (fl & 1) != 0;
            s.playing = (fl & 2) != 0;
            s.total = c.getIntOr("t", 0);
            s.gain = c.getIntOr("g", 0);
            s.gainAt = c.getLongOr("gAt", NEVER);
            s.missed = c.getIntOr("m", 0);
            s.won = c.getLongOr("w", -1);
            s.idleSince = c.getLongOr("idle", 0);
        }
        if (phase != OPEN && phase != RESULT && turn < 0) phase = OPEN;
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
