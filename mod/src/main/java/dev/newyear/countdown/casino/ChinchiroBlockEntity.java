package dev.newyear.countdown.casino;

import dev.newyear.countdown.casino.ChinchiroRules.Hand;
import java.security.SecureRandom;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * 친치로 한 판의 진행 (서버 권위).
 *
 * 열림(OPEN) — 칩을 들고 자리를 누르면 앉으면서 건다(사람마다 다른 금액). 부모는 눈사람이고, 앉은 사람이 "부모 하기"를 누르면 그 사람이 맡는다.
 * 자식이 모두 "시작"을 누르면 바로, 몇 사람만 누르면 READY_TICKS 뒤에 누른 사람끼리 시작한다.
 * → 부모부터 차례로: 기다림(WAIT) → 사발을 꾹 누르는 동안 손안에서 흔들고(SHAKE) 놓으면 던진다(ROLL) → 나온 눈(LANDED). 눈이 없으면 세 번까지 다시.
 * → 결과(RESULT): 자식마다 부모와 겨뤄 배수만큼 주고받는다.
 *
 * 배수로 잃을 수 있으므로 시작할 때 건 칩의 다섯 배까지(가진 만큼) 맡아 두었다가 남은 것을 돌려준다. 가진 칩이 모자라면 따는 것도 그 배수까지다.
 */
public class ChinchiroBlockEntity extends CasinoTableEntity {
    public static final int OPEN = 0, WAIT = 1, SHAKE = 2, ROLL = 3, LANDED = 4, RESULT = 5;
    /** 던진 주사위가 사발을 돌다 멈추는 시간 (client/ChinchiroRenderer 와 tools/sounds/chinchiro.py 가 같은 값을 쓴다). */
    public static final int ROLL_TICKS = 28;
    public static final int TURN_TICKS = 300, RESULT_TICKS = 120, START_TICKS = 12, READY_TICKS = 200, IDLE_TICKS = 1200;
    private static final int MIN_SHAKE = 8, MAX_SHAKE = 60, RETRY = 16, DONE = 30, SNOW_WAIT = 14;

    /** 버튼(동작). */
    public static final int READY = 0, PARENT = 1, QUIT = 2, THROW = 3;
    /** 조준점이 가리키는 곳. */
    public static final int NONE = 0, BUTTON = 1, BOWL = 2, RACK = 3, SIGN = 4, SNOWMAN = 5, SEAT = 6;
    private static final int[] NO_BUTTONS = new int[0];
    private static final SecureRandom RNG = new SecureRandom();

    public static final class Seat {
        public UUID player;
        public String name = "";
        /** 테이블에 올린 칩, 올라간 시각, 지난 판에 건 칩 ("한 판 더"). */
        public long paid, paidAt = NEVER, last;
        public boolean ready;
        /** 이번 판에 겨루는 중 (부모 포함). */
        public boolean playing;
        /** 판이 끝날 때까지 더 맡아 둔 칩, 따고 잃는 배수의 한도. */
        public long held;
        public int cover;
        /** 나온 눈 (null = 아직) 과 그 주사위, 던진 횟수. */
        public Hand hand;
        public final int[] dice = {1, 2, 3};
        public int throwsDone;
        /** 결과: 따거나 잃은 칩과 배수. */
        public long net;
        public int mult;
        /** 앉아서 아무것도 하지 않은 때부터. */
        long idleSince;

        public boolean taken() {
            return player != null;
        }

        void clear() {
            player = null;
            name = "";
            paid = last = 0;
            paidAt = NEVER;
            reset();
        }

        /** 새 판을 위해: 건 칩과 앉은 사람은 그대로. */
        void reset() {
            ready = playing = false;
            held = net = 0;
            cover = mult = throwsDone = 0;
            hand = null;
        }
    }

    /** 자리 여섯과 눈사람(ChinchiroTable.SNOW). */
    public final Seat[] seats = new Seat[ChinchiroTable.ALL];
    public int phase = OPEN;
    /** 부모의 자리 (SNOW = 눈사람). */
    public int parent = ChinchiroTable.SNOW;
    public int turn = -1;
    /** 지금(마지막에) 던진 주사위의 눈, 사발 밖으로 튄 주사위 (-1 = 없음), 멈추는 자리의 씨앗, 던진 시각, 흔들기 시작한 시각. */
    public final int[] dice = {1, 2, 3};
    public int out = -1;
    /** 마지막으로 던진 자리. */
    public int thrower;
    public long seed, rollAt = NEVER, shakeAt = NEVER;
    public long phaseEnd, turnEnd;
    /** 열림: 시작할 시각 (-1 = 아직). */
    public long deadline = -1;
    /** 흔드는 사람이 마지막으로 누르고 있던 시각. */
    private long heldAt;

    public ChinchiroBlockEntity(BlockPos pos, BlockState state) {
        super(Casino.CHINCHIRO.type, pos, state);
        for (int i = 0; i < seats.length; i++) seats[i] = new Seat();
    }

    // ------------------------------------------------------------------ 상태 읽기 (서버·클라이언트 공용)

    public int seatOf(UUID id) {
        for (int i = 0; i < ChinchiroTable.SEATS; i++) if (id != null && id.equals(seats[i].player)) return i;
        return -1;
    }

    /** 앉은 자식 수. */
    public int children() {
        int n = 0;
        for (int i = 0; i < ChinchiroTable.SEATS; i++) if (seats[i].taken() && i != parent) n++;
        return n;
    }

    public int readyCount() {
        int n = 0;
        for (Seat s : seats) if (s.ready) n++;
        return n;
    }

    public boolean inGame() {
        return phase != OPEN;
    }

    /** 지금 던질 차례인 사람의 자리 (눈사람이거나 움직이는 중이면 -1). */
    public int deciding() {
        return (phase == WAIT || phase == SHAKE) && turn >= 0 && turn < ChinchiroTable.SEATS ? turn : -1;
    }

    @Override
    public boolean holding() {
        return phase == WAIT || phase == SHAKE;
    }

    /** 자리 s 앞에 지금 떠 있는 버튼들 (서버의 누름 판정과 클라이언트 그림이 같은 목록을 쓴다). */
    public int[] buttons(int s) {
        if (s >= ChinchiroTable.SEATS || !seats[s].taken()) return NO_BUTTONS;
        if (phase == OPEN) return s == parent ? new int[]{QUIT} : parent == ChinchiroTable.SNOW ? new int[]{READY, PARENT} : new int[]{READY};
        return s == deciding() ? new int[]{THROW} : NO_BUTTONS;
    }

    private long spotSeed;
    private int spotOut = -2;
    private double[][] spots;

    /** 던진 주사위가 멈추는 자리들 {x, z, 도는 각}. */
    public double[][] spots() {
        if (spots == null || spotSeed != seed || spotOut != out) {
            spots = ChinchiroTable.spots(seed, thrower, out);
            spotSeed = seed;
            spotOut = out;
        }
        return spots;
    }

    /** hit 이 가리키는 곳 {종류, 자리, 동작} (로컬 좌표). 서버와 클라이언트가 함께 쓴다. */
    public int[] zone(Vec3 h) {
        for (int s = 0; s < ChinchiroTable.SEATS; s++) {
            int[] b = buttons(s);
            int k = ChinchiroTable.buttonAt(s, b.length, h.x, h.y, h.z);
            if (k >= 0) return new int[]{BUTTON, s, b[k]};
        }
        if (ChinchiroTable.onBowl(h.x, h.y, h.z)) return new int[]{BOWL, 0, 0};
        if (FarkleTable.onRack(h.x, h.y, h.z)) return new int[]{RACK, 0, 0};
        if (FarkleTable.onSign(h.x, h.y, h.z)) return new int[]{SIGN, 0, 0};
        if (FarkleTable.onSnowman(h.x, h.y, h.z)) return new int[]{SNOWMAN, 0, 0};
        int s = ChinchiroTable.seatAt(h.x, h.y, h.z);
        return s >= 0 ? new int[]{SEAT, s, 0} : new int[]{NONE, 0, 0};
    }

    public Component nameOf(int s) {
        return s == ChinchiroTable.SNOW ? Component.translatable("casino.newyearcountdown.farkle.snowman") : Component.literal(seats[s].name);
    }

    /** 나온 눈의 이름 ("시고로 4·5·6", "눈 5"). */
    public static Component handName(Hand h) {
        return Component.translatable("casino.newyearcountdown.chinchiro.hand." + ChinchiroRules.IDS[h.type()], h.value());
    }

    // ------------------------------------------------------------------ 상호작용 (서버)

    @Override
    public void use(ServerPlayer p, ItemStack chip, Vec3 hit) {
        long now = level.getGameTime();
        // 꾹 누르는 동안 흔든다: 테이블 어디든 보고 있으면 된다
        if (phase == SHAKE && p.getUUID().equals(seats[turn].player)) {
            heldAt = now;
            return;
        }
        int[] z = zone(local(hit));
        boolean stacking = z[0] == SEAT && !p.isSecondaryUseActive() && !chip.isEmpty();
        if (repeated(p, now, z[0] * 100L + z[1] * 10L + z[2]) && !stacking) return;

        switch (z[0]) {
            case BUTTON -> press(p, z[1], z[2], now);
            case BOWL -> {
                if (phase == OPEN) p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.chinchiro.hint.seat"));
                else if (deciding() >= 0) press(p, turn, THROW, now);
            }
            case RACK -> ChipExchangeMenu.open(p, getBlockPos());
            case SIGN, SNOWMAN -> {
                sendRules(p);
                if (z[0] == SNOWMAN) playAt(world(ChinchiroTable.SNOW_X, FarkleTable.HEAD_Y, ChinchiroTable.SNOW_Z), SoundEvents.SNOW_STEP, 0.7f, 1.4f);
            }
            case SEAT -> seatClick(p, z[1], chip, hit, now);
            default -> {
            }
        }
    }

    public void sendRules(ServerPlayer p) {
        p.sendSystemMessage(Component.translatable("casino.newyearcountdown.chinchiro.rules.title").withStyle(ChatFormatting.GOLD));
        for (int i = 1; i <= 7; i++) {
            p.sendSystemMessage(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY)
                    .append(Component.translatable("casino.newyearcountdown.chinchiro.rules." + i, ChinchiroRules.FEE).withStyle(ChatFormatting.WHITE)));
        }
    }

    private void seatClick(ServerPlayer p, int s, ItemStack chip, Vec3 hit, long now) {
        Seat seat = seats[s];
        int at = seatOf(p.getUUID());
        if (p.isSecondaryUseActive()) {
            if (at != s) return;
            if (inGame()) p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.chinchiro.in_game"));
            else leave(p, s, hit);
            return;
        }
        if (seat.taken() && at != s) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.chinchiro.seat_taken", seat.name));
            return;
        }
        if (inGame()) {
            if (at < 0) p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.chinchiro.hint.wait"));
            return;
        }
        if (at >= 0 && at != s) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.chinchiro.already"));
            return;
        }
        if (s == parent) return;
        int tier = Casino.tierOf(chip);
        if (tier < 0) {
            if (at < 0) sit(p, seat, now);
            else p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.chinchiro.need_chip"));
            return;
        }
        long value = CasinoChips.VALUES[tier];
        if (seat.paid + value > ChinchiroRules.MAX_STAKE) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.chinchiro.limit", CasinoChips.format(ChinchiroRules.MAX_STAKE)));
            return;
        }
        chip.consume(1, p);
        seat.paid += value;
        seat.paidAt = now;
        seat.ready = false;
        playAt(hit, Casino.CHIP, 0.8f, 0.9f + level.getRandom().nextFloat() * 0.3f);
        sit(p, seat, now);
    }

    private void sit(ServerPlayer p, Seat seat, long now) {
        seat.player = p.getUUID();
        seat.name = p.getGameProfile().name();
        seat.idleSince = now;
        checkReady(now);
        sync();
    }

    private void leave(ServerPlayer p, int s, Vec3 hit) {
        long back = seats[s].paid;
        CasinoBank.giveValue(p, back);
        seats[s].clear();
        if (parent == s) parent = ChinchiroTable.SNOW;
        checkReady(level.getGameTime());
        if (back > 0) {
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.withdrew", CasinoChips.format(back)));
            playAt(hit, Casino.CHIP, 0.7f, 0.8f);
        }
        sync();
    }

    private void press(ServerPlayer p, int s, int action, long now) {
        Seat seat = seats[s];
        if (!p.getUUID().equals(seat.player)) {
            p.sendOverlayMessage(Component.translatable(phase == OPEN ? "casino.newyearcountdown.chinchiro.seat_taken" : "casino.newyearcountdown.chinchiro.not_yours", seat.name));
            return;
        }
        double[] b = ChinchiroTable.buttonPos(s, 0, 1);
        Vec3 at = world(b[0], ChinchiroTable.TOP + 0.05, b[1]);
        switch (action) {
            case READY -> {
                if (phase != OPEN || seat.ready || s == parent) return;
                if (seat.paid == 0 && seat.last > 0) {
                    // 한 판 더: 지난 판과 같은 칩을 다시 건다
                    if (!CasinoBank.pay(p, seat.last)) {
                        p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.baccarat.cant_afford", CasinoChips.format(seat.last)));
                        return;
                    }
                    seat.paid = seat.last;
                    seat.paidAt = now;
                    playAt(at, Casino.CHIP, 0.8f, 1.0f);
                }
                if (seat.paid < ChinchiroRules.MIN_STAKE) {
                    p.sendOverlayMessage(Component.translatable(seat.paid == 0 ? "casino.newyearcountdown.chinchiro.need_chip" : "casino.newyearcountdown.chinchiro.min",
                            CasinoChips.format(ChinchiroRules.MIN_STAKE)));
                    return;
                }
                seat.ready = true;
            }
            case PARENT -> {
                if (phase != OPEN || parent != ChinchiroTable.SNOW) return;
                CasinoBank.giveValue(p, seat.paid);   // 부모는 걸지 않고 모두를 상대한다
                seat.paid = 0;
                seat.ready = false;
                parent = s;
                p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.chinchiro.parent.now"));
            }
            case QUIT -> {
                if (phase != OPEN || parent != s) return;
                parent = ChinchiroTable.SNOW;
            }
            default -> {
                if (phase != WAIT || s != turn) return;
                grab(now);
                return;
            }
        }
        seat.idleSince = now;
        playAt(at, SoundEvents.UI_BUTTON_CLICK.value(), 0.35f, 1.4f);
        checkReady(now);
        sync();
    }

    // ------------------------------------------------------------------ 진행

    @Override
    protected void tick(ServerLevel sl, long now) {
        switch (phase) {
            case OPEN -> {
                if (deadline >= 0 && now >= deadline) start(now);
                else if (now % 20 == 0) dropIdle(sl, now);
            }
            case WAIT -> {
                // 눈사람의 차례거나, 시간이 다 됐거나, 자리를 비웠으면 저절로 던진다
                if (now >= turnEnd || turn < ChinchiroTable.SEATS && now >= turnEnd - TURN_TICKS + 20 && !present(seats[turn].player)) grab(now);
            }
            case SHAKE -> {
                long e = now - shakeAt;
                if (e > 0 && e % 5 == 0) shakeSound();
                if (e >= MIN_SHAKE && (e >= MAX_SHAKE || now - heldAt > 5)) roll(now);
            }
            case ROLL -> {
                if (now >= phaseEnd) landed(now);
            }
            case LANDED -> {
                if (now < phaseEnd) return;
                if (seats[turn].hand == null) waitThrow(now);
                else nextTurn(now);
            }
            default -> {
                if (now >= phaseEnd) reopen(now);
            }
        }
    }

    /** 준비 상태를 보고 시작 시각을 정한다: 앉은 자식이 모두 준비면 바로, 몇 사람만이면 READY_TICKS 뒤에 준비된 사람끼리. */
    private void checkReady(long now) {
        int n = children(), r = readyCount();
        if (r == 0) deadline = -1;
        else if (r == n) deadline = now + START_TICKS;
        else if (deadline <= now + START_TICKS) deadline = now + READY_TICKS;
    }

    /** 앉아만 있는 사람(멀리 갔거나, 나갔거나, 오래 가만히 있는)을 내보내고 건 칩을 돌려준다. */
    private void dropIdle(ServerLevel sl, long now) {
        boolean changed = false;
        for (int i = 0; i < ChinchiroTable.SEATS; i++) {
            Seat s = seats[i];
            if (!s.taken() || present(s.player) && (s.ready || now - s.idleSince < IDLE_TICKS)) continue;
            CasinoBank.credit(sl.getServer(), s.player, s.name, s.paid);
            ServerPlayer p = player(s.player);
            if (p != null) p.sendSystemMessage(Component.translatable("casino.newyearcountdown.chinchiro.idle").withStyle(ChatFormatting.GRAY));
            s.clear();
            if (parent == i) parent = ChinchiroTable.SNOW;
            changed = true;
        }
        if (changed) {
            checkReady(now);
            sync();
        }
    }

    private void start(long now) {
        deadline = -1;
        long sum = 0;
        for (Seat s : seats) if (s.ready) sum += s.paid;
        if (sum <= 0) return;
        // 사람이 부모면 모두에게 줄 수 있는 배수까지만 겨룬다. 한 배도 못 되면 눈사람이 맡는다
        int most = ChinchiroRules.MAX_MULT;
        if (parent != ChinchiroTable.SNOW) {
            ServerPlayer p = present(seats[parent].player) ? player(seats[parent].player) : null;
            most = p == null ? 0 : ChinchiroRules.cover(sum, CasinoBank.chipValue(p));
            if (most == 0) {
                if (p != null) p.sendSystemMessage(Component.translatable("casino.newyearcountdown.chinchiro.parent.short", CasinoChips.format(sum)).withStyle(ChatFormatting.GRAY));
                parent = ChinchiroTable.SNOW;
                most = ChinchiroRules.MAX_MULT;
            }
        }
        long risk = 0;
        for (int i = 0; i < ChinchiroTable.SEATS; i++) {
            Seat s = seats[i];
            boolean in = s.ready && i != parent;
            s.reset();
            if (!in) continue;
            s.playing = true;
            s.last = s.paid;
            ServerPlayer p = player(s.player);
            s.cover = Math.min(most, p == null ? 1 : ChinchiroRules.cover(s.paid, s.paid + CasinoBank.chipValue(p)));
            s.held = (s.cover - 1) * s.paid;
            if (s.held > 0) CasinoBank.pay(p, s.held);   // 바로 앞에서 가진 칩을 확인했다
            risk += s.cover * s.paid;
        }
        Seat boss = seats[parent];
        boss.reset();
        boss.playing = true;
        boss.cover = most;
        if (parent != ChinchiroTable.SNOW) {
            CasinoBank.pay(player(boss.player), risk);
            boss.held = risk;
        }
        beginTurn(parent, now);
    }

    private void beginTurn(int s, long now) {
        turn = s;
        seats[s].throwsDone = 0;
        seats[s].hand = null;
        waitThrow(now);
        ServerPlayer p = player(seats[s].player);
        if (p != null) notify(p, SoundEvents.NOTE_BLOCK_PLING.value(), 0.5f, 1.5f);
    }

    private void waitThrow(long now) {
        phase = WAIT;
        turnEnd = now + (turn == ChinchiroTable.SNOW ? SNOW_WAIT : TURN_TICKS);
        sync();
    }

    /** 주사위를 쥐고 흔들기 시작한다. */
    private void grab(long now) {
        phase = SHAKE;
        shakeAt = heldAt = now;
        shakeSound();
        sync();
    }

    private void shakeSound() {
        double[] f = ChinchiroTable.fist(turn);
        playAt(world(f[0], f[1], f[2]), Casino.CHINCHIRO_SHAKE, 0.6f, 0.94f + level.getRandom().nextFloat() * 0.12f);
    }

    private void roll(long now) {
        for (int i = 0; i < dice.length; i++) dice[i] = 1 + RNG.nextInt(6);
        out = RNG.nextDouble() < ChinchiroRules.OUT_CHANCE ? RNG.nextInt(ChinchiroRules.DICE) : -1;
        seed = RNG.nextLong();
        rollAt = now;
        thrower = turn;
        seats[turn].throwsDone++;
        phase = ROLL;
        phaseEnd = now + ROLL_TICKS;
        playAt(world(0, ChinchiroTable.TOP + 0.1, 0), out < 0 ? Casino.CHINCHIRO_ROLL : Casino.CHINCHIRO_OUT, 1.0f, 0.97f + level.getRandom().nextFloat() * 0.06f);
        sync();
    }

    private void landed(long now) {
        Seat s = seats[turn];
        Hand h = ChinchiroRules.hand(dice, out >= 0);
        boolean done = h.ends() || s.throwsDone >= ChinchiroRules.THROWS;
        phase = LANDED;
        phaseEnd = now + (done ? DONE : RETRY);
        if (done) {
            s.hand = h;
            System.arraycopy(dice, 0, s.dice, 0, dice.length);
        }
        Vec3 at = world(0, ChinchiroTable.TOP + 0.15, 0);
        if (h.special()) {
            playAt(at, Casino.DICE_HOT, 0.8f, h.type() == ChinchiroRules.PINZORO ? 1.15f : 1.0f);
            if (level instanceof ServerLevel sl) sl.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y + 0.1, at.z, 14, 0.25, 0.1, 0.25, 0.02);
        } else if (h.type() == ChinchiroRules.HIFUMI || h.type() == ChinchiroRules.OUT) playAt(at, Casino.DICE_FARKLE, 0.8f, 1.0f);
        sync();
    }

    private void nextTurn(long now) {
        for (int k = 0; k < ChinchiroTable.SEATS; k++) {
            Seat s = seats[k];
            if (k == parent || !s.playing || s.hand != null) continue;
            beginTurn(k, now);
            return;
        }
        finish(now);
    }

    private void finish(long now) {
        phase = RESULT;
        phaseEnd = now + RESULT_TICKS;
        MinecraftServer server = level.getServer();
        Seat boss = seats[parent];
        boolean house = parent == ChinchiroTable.SNOW;
        long total = 0;
        for (int i = 0; i < ChinchiroTable.SEATS; i++) {
            Seat s = seats[i];
            if (i == parent || !s.playing) continue;
            int m = ChinchiroRules.compare(s.hand, boss.hand);
            s.mult = Integer.signum(m) * Math.min(Math.abs(m), s.cover);
            s.net = m > 0 ? ChinchiroRules.gain(s.paid, s.mult, house) : s.paid * s.mult;
            total -= s.net;
            Component text = Component.translatable("casino.newyearcountdown.chinchiro.result", handName(s.hand), nameOf(parent), handName(boss.hand));
            // 진 사람은 배수만큼 잃고 맡긴 칩의 나머지를, 이기거나 비긴 사람은 맡긴 칩을 그대로 돌려받는다
            CasinoBank.credit(server, s.player, s.name, s.net < 0 ? s.paid + s.held + s.net : s.held);
            if (s.net < 0) settle(s.player, s.name, -s.net, 0, text);
            else settle(s.player, s.name, s.paid, s.paid + s.net, text);
        }
        if (!house) {
            boss.net = total;
            CasinoBank.credit(server, boss.player, boss.name, boss.held + total);
            CasinoBank.record(server, boss.player, boss.name, Math.max(0, -total), Math.max(0, total));
            ServerPlayer p = player(boss.player);
            if (p != null) {
                p.sendSystemMessage(Component.translatable(total < 0 ? "casino.newyearcountdown.chinchiro.result.parent_lost" : total == 0 ? "casino.newyearcountdown.chinchiro.result.parent_even" : "casino.newyearcountdown.chinchiro.result.parent",
                        handName(boss.hand), CasinoChips.format(Math.abs(total))).withStyle(total > 0 ? ChatFormatting.GOLD : ChatFormatting.GRAY));
                if (total > 0) notify(p, Casino.WIN, 0.9f, 1.0f);
            }
        }
        sync();
    }

    /** 결과를 다 보여 주고 다시 연다: 자리와 부모는 그대로, "한 판 더"를 누르면 같은 칩을 다시 건다. */
    private void reopen(long now) {
        for (Seat s : seats) {
            if (s.playing) {
                s.paid = 0;
                s.paidAt = NEVER;
            }
            s.reset();
            s.idleSince = now;
        }
        phase = OPEN;
        turn = -1;
        deadline = -1;
        sync();
    }

    @Override
    public long chipsOf(UUID id) {
        long v = 0;
        // 결과가 나온 뒤에는 겨룬 사람의 칩은 이미 돌려줬다
        for (int i = 0; i < ChinchiroTable.SEATS; i++) if (id.equals(seats[i].player) && !(phase == RESULT && seats[i].playing)) v += seats[i].paid + seats[i].held;
        return v;
    }

    @Override
    public void refundAll() {
        if (!(level instanceof ServerLevel sl)) return;
        for (int i = 0; i < ChinchiroTable.SEATS; i++) {
            Seat s = seats[i];
            // 결과가 나온 뒤에는 겨룬 사람의 칩은 이미 돌려줬다
            if (s.taken() && !(phase == RESULT && s.playing)) CasinoBank.credit(sl.getServer(), s.player, s.name, s.paid + s.held);
        }
        for (Seat s : seats) s.clear();
        phase = OPEN;
        parent = ChinchiroTable.SNOW;
        turn = -1;
        deadline = -1;
    }

    // ------------------------------------------------------------------ 저장·동기화

    @Override
    protected void saveAdditional(ValueOutput o) {
        super.saveAdditional(o);
        o.putInt("phase", phase);
        o.putInt("parent", parent);
        o.putInt("turn", turn);
        o.putIntArray("dice", dice.clone());
        o.putInt("out", out);
        o.putInt("thrower", thrower);
        o.putLong("seed", seed);
        o.putLong("rollAt", rollAt);
        o.putLong("shakeAt", shakeAt);
        o.putLong("heldAt", heldAt);
        o.putLong("phaseEnd", phaseEnd);
        o.putLong("turnEnd", turnEnd);
        o.putLong("deadline", deadline);
        ValueOutput.ValueOutputList list = o.childrenList("seats");
        for (int i = 0; i < seats.length; i++) {
            Seat s = seats[i];
            if (!s.taken() && !s.playing) continue;
            ValueOutput c = list.addChild();
            c.putInt("i", i);
            if (s.player != null) c.store("p", UUIDUtil.CODEC, s.player);
            c.putString("n", s.name);
            c.putLong("paid", s.paid);
            c.putLong("paidAt", s.paidAt);
            c.putLong("last", s.last);
            c.putInt("f", (s.ready ? 1 : 0) | (s.playing ? 2 : 0));
            c.putLong("held", s.held);
            c.putInt("cover", s.cover);
            if (s.hand != null) {
                c.putInt("hand", s.hand.type());
                c.putInt("eye", s.hand.value());
            }
            c.putIntArray("dice", s.dice.clone());
            c.putInt("throws", s.throwsDone);
            c.putLong("net", s.net);
            c.putInt("mult", s.mult);
            c.putLong("idle", s.idleSince);
        }
    }

    private static void readDice(ValueInput in, int[] to) {
        int[] d = in.getIntArray("dice").orElse(new int[0]);
        for (int i = 0; i < to.length && i < d.length; i++) to[i] = Math.max(1, Math.min(6, d[i]));
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        phase = Math.max(OPEN, Math.min(RESULT, in.getIntOr("phase", OPEN)));
        parent = Math.max(0, Math.min(ChinchiroTable.SNOW, in.getIntOr("parent", ChinchiroTable.SNOW)));
        turn = Math.max(-1, Math.min(ChinchiroTable.SNOW, in.getIntOr("turn", -1)));
        readDice(in, dice);
        out = Math.max(-1, Math.min(ChinchiroRules.DICE - 1, in.getIntOr("out", -1)));
        thrower = Math.max(0, Math.min(ChinchiroTable.SNOW, in.getIntOr("thrower", 0)));
        seed = in.getLongOr("seed", 0);
        rollAt = in.getLongOr("rollAt", NEVER);
        shakeAt = in.getLongOr("shakeAt", NEVER);
        heldAt = in.getLongOr("heldAt", 0);
        phaseEnd = in.getLongOr("phaseEnd", 0);
        turnEnd = in.getLongOr("turnEnd", 0);
        deadline = in.getLongOr("deadline", -1);
        for (Seat s : seats) s.clear();
        for (ValueInput c : in.childrenListOrEmpty("seats")) {
            int i = c.getIntOr("i", -1);
            if (i < 0 || i >= seats.length) continue;
            UUID id = c.read("p", UUIDUtil.CODEC).orElse(null);
            if ((id == null) != (i == ChinchiroTable.SNOW)) continue;
            Seat s = seats[i];
            s.player = id;
            s.name = c.getStringOr("n", "");
            s.paid = Math.max(0, c.getLongOr("paid", 0));
            s.paidAt = c.getLongOr("paidAt", NEVER);
            s.last = Math.max(0, c.getLongOr("last", 0));
            int f = c.getIntOr("f", 0);
            s.ready = (f & 1) != 0;
            s.playing = (f & 2) != 0;
            s.held = Math.max(0, c.getLongOr("held", 0));
            s.cover = c.getIntOr("cover", 0);
            int hand = c.getIntOr("hand", -1);
            s.hand = hand < 0 || hand > ChinchiroRules.OUT ? null : new Hand(hand, c.getIntOr("eye", 0));
            readDice(c, s.dice);
            s.throwsDone = c.getIntOr("throws", 0);
            s.net = c.getLongOr("net", 0);
            s.mult = c.getIntOr("mult", 0);
            s.idleSince = c.getLongOr("idle", 0);
        }
        if (parent != ChinchiroTable.SNOW && !seats[parent].taken()) parent = ChinchiroTable.SNOW;
        if (phase != OPEN && (turn < 0 || !seats[parent].playing)) phase = OPEN;
    }
}
