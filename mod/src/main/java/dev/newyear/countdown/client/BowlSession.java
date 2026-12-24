package dev.newyear.countdown.client;

import dev.newyear.countdown.casino.BowlBlockEntity;
import dev.newyear.countdown.casino.BowlPackets;
import dev.newyear.countdown.casino.BowlRules;
import dev.newyear.countdown.casino.BowlSim;
import dev.newyear.countdown.casino.BowlTable;
import dev.newyear.countdown.casino.MatchTableEntity;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 볼링을 치는 동안의 조작과 카메라 (클라이언트).
 *
 * 내 차례: 마우스로 겨누고 A·D 로 자리를 옮기고 휠로 회전을 준다. 왼쪽 버튼을 누르고 있으면 걸어 나가며 팔을 흔들고, 공이 발 옆을 지날 때 놓으면 겨눈 대로 굴러간다.
 * 공을 놓으면 카메라가 공을 따라 핀 앞까지 갔다가 돌아온다. SHIFT 로 나오고, 레인을 누르면 다시 잡는다.
 */
public final class BowlSession {
    enum Mode { AIM, FOLLOW, WATCH }

    private static final double SWITCH = 0.45, STEP = 0.22;
    /** 핀이 멈춘 뒤 카메라가 핀 앞에 머무는 틱. */
    static final int STAY = 34;

    private static boolean active, leaving;
    private static BlockPos pos;
    private static Mode mode = Mode.WATCH;
    private static long turnKey = MatchTableEntity.NEVER, since, moved;
    /** 걸어 나가는 중인지와 시작한 때(ns), 그만두고 돌아가는 중이면 그때의 틱. */
    private static boolean running;
    private static long runNanos, backNanos;
    private static double backFrom;
    /** 놓은 때(ns)와 그때의 어긋남. 다음 차례까지 이어진다. */
    private static boolean released;
    private static long releaseNanos, sentAt;
    private static float off;
    /** 내가 첫 공에 쓰던 자리·기울기·회전: 다음 프레임에 그대로 돌려준다. */
    private static double keepX, keepSlope, keepSpin;
    private static boolean first;
    private static int ticks, overTicks, stuck;
    private static BowlPackets.AimC2S told;
    private static double[] shown, from;
    private static double fovFrom, fovShown;

    private BowlSession() {}

    // ------------------------------------------------------------------ 묻는 것

    static boolean isActive() {
        return active;
    }

    static boolean viewing() {
        return active || leaving;
    }

    static Mode mode() {
        return mode;
    }

    static boolean at(BowlBlockEntity be) {
        return active && be.getBlockPos().equals(pos);
    }

    static boolean aiming(BowlBlockEntity be) {
        return at(be) && mode == Mode.AIM && be.phase == BowlBlockEntity.AIM && !released && mine(be);
    }

    static boolean running() {
        return running;
    }

    static float off() {
        return off;
    }

    static BowlBlockEntity table() {
        Minecraft mc = Minecraft.getInstance();
        return active && mc.level != null && mc.level.getBlockEntity(pos) instanceof BowlBlockEntity be ? be : null;
    }

    private static boolean mine(BowlBlockEntity be) {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && be.myTurn(p.getUUID());
    }

    private static double ticksSince(long nanos) {
        return (System.nanoTime() - nanos) / 5e7;
    }

    /** 걸어 나간 틱 (서 있으면 0). 서버의 시각이 튀어도 흔들리지 않게 이 컴퓨터의 시계로 잰다. */
    static double elapsed() {
        if (running) return ticksSince(runNanos);
        double t = ticksSince(backNanos) / 9;
        return t < 1 ? backFrom * (1 - MatchTables.smooth(t)) : 0;
    }

    /** 내가 이 레인에서 놓은 공이 굴러온 틱 (내 공이 아니면 -1). */
    static double rolled(BowlBlockEntity be) {
        return released && at(be) ? ticksSince(releaseNanos) : -1;
    }

    static long releaseKey() {
        return releaseNanos;
    }

    // ------------------------------------------------------------------ 시작과 끝

    static void start(BowlBlockEntity be) {
        Minecraft mc = Minecraft.getInstance();
        if (MatchSession.isActive() || mc.player == null || BellSession.isActive() || JjanCamera.active() || PhotoBoothSession.isViewing()) return;
        clicks(mc.options.keyShift);
        active = true;
        leaving = running = released = false;
        pos = be.getBlockPos().immutable();
        turnKey = MatchTableEntity.NEVER;
        told = null;
        overTicks = stuck = 0;
        shown = null;
        fovShown = 0;
        backFrom = 0;
        enter(Mode.WATCH);
    }

    static void stop() {
        if (!active) return;
        BowlBlockEntity be = table();
        active = running = released = false;
        if (be != null && be.phase == BowlBlockEntity.AIM && mine(be)) {
            be.stance = false;
            be.runAt = MatchTableEntity.NEVER;
            send(be, true);
        }
        leaving = shown != null;
        from = shown;
        fovFrom = fovShown;
        since = System.nanoTime();
    }

    static void clear() {
        active = leaving = running = released = false;
        keepX = keepSlope = keepSpin = 0;
        shown = from = null;
    }

    private static void enter(Mode m) {
        mode = m;
        from = shown;
        fovFrom = fovShown;
        since = System.nanoTime();
    }

    // ------------------------------------------------------------------ 입력

    static void look(double dx) {
        BowlBlockEntity be = table();
        // 걸어 나가는 동안 조준은 고정: 버튼에 집중할 수 있게
        if (be != null && aiming(be) && !running) be.aimSlope = Mth.clamp(be.aimSlope + dx * 0.0024, -BowlRules.SLOPE, BowlRules.SLOPE);
    }

    /** 휠을 올리면 오른쪽, 내리면 왼쪽으로 휜다. */
    static boolean scroll(double amount) {
        BowlBlockEntity be = table();
        if (be != null && aiming(be) && !running) {
            double v = be.aimSpin + Math.signum(amount) * 0.1;
            be.aimSpin = Math.abs(v) < 0.05 ? 0 : Mth.clamp(v, -1, 1);
        }
        return true;
    }

    private static boolean clicks(KeyMapping k) {
        boolean hit = false;
        while (k.consumeClick()) hit = true;
        return hit;
    }

    /** 틱을 시작할 때: 키를 받는다. 게임이 쓰지 못하게 쌓인 클릭은 모두 비운다. */
    static void tick(Minecraft mc) {
        if (!active) return;
        LocalPlayer p = mc.player;
        BowlBlockEntity be = table();
        if (p == null || be == null || !p.isAlive() || be.seat(p.getUUID()) == null || p.distanceToSqr(be.world(0, 0, -1)) > 100) {
            stop();
            return;
        }
        ticks++;
        Options o = mc.options;
        boolean left = clicks(o.keyAttack), right = clicks(o.keyUse);
        for (KeyMapping k : new KeyMapping[]{o.keyJump, o.keyDrop, o.keySwapOffhand, o.keyPickItem, o.keySprint, o.keyTogglePerspective}) clicks(k);
        for (KeyMapping k : o.keyHotbarSlots) clicks(k);
        boolean busy = mc.gui.screen() != null;
        // 누른 순간만 본다: '웅크리기: 전환' 설정이면 눌린 채로 남아 있다
        if (clicks(o.keyShift) && !busy) {
            stop();
            return;
        }
        if (be.phase == MatchTableEntity.OVER) {
            if (mode != Mode.WATCH) enter(Mode.WATCH);
            if (++overTicks > 90) stop();
            return;
        }
        if (!be.playing()) {
            stop();
            return;
        }
        if (be.phase != BowlBlockEntity.AIM) {
            running = false;
            Mode m = be.phase == BowlBlockEntity.ROLL || mc.level.getGameTime() - be.clearAt < STAY ? Mode.FOLLOW : Mode.WATCH;
            if (mode != m) enter(m);
            return;
        }
        if (!mine(be)) {
            released = running = false;
            if (mode != Mode.WATCH) enter(Mode.WATCH);
            return;
        }
        if (be.until != turnKey) {
            // 새 공
            turnKey = be.until;
            running = released = false;
            backFrom = 0;
            told = null;
            first = be.pins == BowlRules.ALL;
            be.aimX = first ? keepX : 0;
            be.aimSlope = first ? keepSlope : 0;
            be.aimSpin = first ? keepSpin : 0;
            enter(Mode.AIM);
        }
        if (released) {
            // 서버가 받지 못했으면 다시 던질 수 있게
            if (mc.level.getGameTime() - sentAt > 40) {
                released = false;
                be.runAt = MatchTableEntity.NEVER;
                enter(Mode.AIM);
            }
            return;
        }
        be.stance = true;
        if (running && (right || busy)) back(be, elapsed());
        else if (left && !running && !busy) {
            running = true;
            runNanos = System.nanoTime();
            be.runAt = mc.level.getGameTime();
            send(be, true);
        }
        send(be, false);
    }

    /** 매 프레임: 버튼을 놓은 때는 틱보다 잘게 재야 한다. */
    private static void frame(BowlBlockEntity be) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - moved) / 1e9);
        moved = now;
        if (!aiming(be) || mc.gui.screen() != null) return;
        if (!running) {
            Options o = mc.options;
            be.aimX = Mth.clamp(be.aimX + ((o.keyRight.isDown() ? 1 : 0) - (o.keyLeft.isDown() ? 1 : 0)) * dt * 0.42, -BowlRules.SIDE, BowlRules.SIDE);
            return;
        }
        double e = elapsed();
        if (e < BowlRules.LAST && mc.options.keyAttack.isDown()) return;
        if (e < BowlRules.SHORT) back(be, e);
        else release(be, Math.min(e, BowlRules.LAST));
    }

    /** 던지지 않고 제자리로 돌아간다. */
    private static void back(BowlBlockEntity be, double e) {
        running = false;
        backFrom = e;
        backNanos = System.nanoTime();
        be.runAt = MatchTableEntity.NEVER;
        send(be, true);
    }

    private static void release(BowlBlockEntity be, double e) {
        off = (float) (e - BowlRules.RELEASE);
        released = true;
        running = false;
        backFrom = 0;
        releaseNanos = System.nanoTime();
        sentAt = Minecraft.getInstance().level.getGameTime();
        if (first) {
            keepX = be.aimX;
            keepSlope = be.aimSlope;
            keepSpin = be.aimSpin;
        }
        ClientPlayNetworking.send(new BowlPackets.RollC2S(pos, be.aimX, be.aimSlope, be.aimSpin, off));
        enter(Mode.FOLLOW);
    }

    private static void send(BowlBlockEntity be, boolean now) {
        if (!now && ticks % 2 != 0) return;
        BowlPackets.AimC2S a = new BowlPackets.AimC2S(be.getBlockPos(), be.aimX, be.aimSlope, be.aimSpin, be.stance, running);
        if (a.equals(told)) return;
        told = a;
        ClientPlayNetworking.send(a);
    }

    // ------------------------------------------------------------------ 몸

    /** 틱 끝: 공을 집고, 서는 자리로 가고, 걸어 나간다. 차례가 아니면 옆에서 기다린다. */
    static void follow(Minecraft mc) {
        BowlBlockEntity be = table();
        LocalPlayer p = mc.player;
        if (be == null || p == null || p.isPassenger()) return;
        int me = -1;
        for (int i = 0; i < be.seats.size(); i++) if (be.seats.get(i).id.equals(p.getUUID())) me = i;
        if (me < 0) return;
        Vec3 l = be.local(p.position());
        double[] to;
        double yaw = Double.NaN;
        boolean snap = false;
        if (be.phase == BowlBlockEntity.AIM && me == be.turn) {
            double e = elapsed();
            snap = released || e > 0;
            to = released ? new double[]{l.x, l.z} : new double[]{be.aimX - BowlTable.ASIDE, BowlTable.stepZ(e / BowlRules.RELEASE)};
        } else if (be.phase == BowlBlockEntity.ROLL && me == be.turn || be.phase == MatchTableEntity.OVER) {
            to = new double[]{l.x, l.z};
            snap = true;
        } else if (be.phase == BowlBlockEntity.CLEAR && me == be.turn && mc.level.getGameTime() - be.clearAt < 20) {
            // 던진 자리에 서서 핀을 바라본다 (기뻐하거나 아쉬워하는 동안)
            to = new double[]{l.x, l.z};
            snap = true;
        } else if (be.phase == BowlBlockEntity.CLEAR && me == be.next()) {
            to = BowlTable.pick(me);
            yaw = MatchTables.yaw(be, 1, 0);
        } else to = BowlTable.wait(me);
        // 단추 판 앞에서 시작했으면 가운데로 돌아 들어온다
        if (l.z > 0.05 && to[1] < l.z && l.x < -0.28) to = new double[]{-0.15, Math.max(l.z, 0.80)};
        double dx = to[0] - l.x, dz = to[1] - l.z, d = Math.hypot(dx, dz), k = snap ? 1 : Math.min(1, STEP / Math.max(1e-9, d));
        double nx = l.x + dx * k, nz = l.z + dz * k;
        boolean on = Math.abs(nx) < BowlTable.HW + 0.3 && nz < BowlTable.FRONT + 0.3 && nz > BowlTable.FOUL - 0.3;
        double base = be.world(0, 0, 0).y + (on ? BowlTable.LANE_Y : 0), y = on || p.getY() < base + 0.3 && p.getY() > base ? base : p.getY();
        if (d > 1e-4 || Math.abs(y - p.getY()) > 1e-4) {
            Vec3 w = be.world(nx, 0, nz);
            var box = p.getDimensions(p.getPose()).makeBoundingBox(w.x, y, w.z).deflate(0.04, 0, 0.04).move(0, 0.02, 0);
            if (mc.level.noCollision(p, box)) {
                p.setPos(w.x, y, w.z);
                stuck = 0;
            } else if (++stuck > 20) {
                // 무엇에 걸렸다: 갈 자리로 바로 옮긴다
                stuck = 0;
                Vec3 t = be.world(to[0], 0, to[1]);
                double ty = be.world(0, 0, 0).y + BowlTable.LANE_Y;
                if (mc.level.noCollision(p, p.getDimensions(p.getPose()).makeBoundingBox(t.x, ty, t.z).deflate(0.04, 0, 0.04).move(0, 0.02, 0))) p.setPos(t.x, ty, t.z);
            }
        }
        p.setDeltaMovement(0, Math.min(0, p.getDeltaMovement().y), 0);
        if (!snap && d > 0.5) yaw = MatchTables.yaw(be, dx, dz);
        else if (Double.isNaN(yaw)) yaw = MatchTables.yaw(be, me == be.turn ? 0 : 0.25, -1);
        float body = Mth.rotLerp(snap ? 0.7f : 0.45f, p.yBodyRotO, (float) yaw);
        p.setYRot(body);
        p.setXRot(8);
        p.setYHeadRot(body);
        p.setYBodyRot(body);
    }

    // ------------------------------------------------------------------ 카메라

    private static double[] target(BowlBlockEntity be) {
        Vec3 eye, look, anchor = new Vec3(0.2, 2.0, -0.6);
        double y = BowlTable.LANE_Y;
        switch (mode) {
            case AIM -> {
                double go = BowlTable.stepZ(elapsed() / BowlRules.RELEASE) - BowlTable.STANCE_Z;
                eye = new Vec3(be.aimX * 0.7 + 0.86, y + 2.15, 2.05 + go * 0.70);
                look = new Vec3(be.aimX * 0.3 + be.aimSlope * 2.5 - 0.10, y + 0.30, -6.6);
            }
            case FOLLOW -> {
                double[] b = BowlPose.rolling(be);
                double z = Math.max(BowlTable.FOUL + BowlSim.HEAD, b[2]), near = MatchTables.smooth((-z - 3.5) / 5.5);
                eye = new Vec3(b[0] * 0.35 + 0.86 * (1 - near), y + 1.95 - 1.10 * near, Math.max(-8.75, z + 3.6 - 1.6 * near));
                look = new Vec3(b[0] * 0.25 * (1 - near), y + 0.30 - 0.02 * near, z - 3.2 + 2.6 * near);
                anchor = new Vec3(eye.x * 0.5, y + 1.0, eye.z);
            }
            default -> {
                eye = new Vec3(0.86, y + 2.2, 2.2);
                look = new Vec3(0, y + 0.45, -5.6);
            }
        }
        Vec3 e = clip(be.world(anchor.x, anchor.y, anchor.z), be.world(eye.x, eye.y, eye.z)), t = be.world(look.x, look.y, look.z), v = t.subtract(e);
        return new double[]{e.x, e.y, e.z, Math.toDegrees(Math.atan2(-v.x, v.z)), -Math.toDegrees(Math.atan2(v.y, Math.hypot(v.x, v.z)))};
    }

    /** 벽이나 천장 속으로 들어가지 않게 당긴다. */
    private static Vec3 clip(Vec3 a, Vec3 b) {
        Minecraft mc = Minecraft.getInstance();
        BlockHitResult hit = mc.level.clip(new ClipContext(a, b, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() == HitResult.Type.MISS) return b;
        double d = a.distanceTo(hit.getLocation()), l = a.distanceTo(b);
        return a.lerp(b, Math.max(0.05, d - 0.12) / l);
    }

    private static double span() {
        return !leaving && mode != Mode.FOLLOW ? SWITCH * 1.7 : SWITCH;
    }

    static double[] camera(Vec3 eye, float yaw, float pitch) {
        double t = (System.nanoTime() - since) / 1e9 / span();
        double[] to;
        if (leaving) {
            if (t >= 1) {
                leaving = false;
                shown = null;
                return null;
            }
            to = new double[]{eye.x, eye.y, eye.z, yaw, pitch};
        } else {
            BowlBlockEntity be = table();
            if (be == null) return null;
            frame(be);
            to = target(be);
        }
        if (from == null) from = new double[]{eye.x, eye.y, eye.z, yaw, pitch};
        double k = MatchTables.smooth((System.nanoTime() - since) / 1e9 / span());
        double[] out = new double[5];
        for (int i = 0; i < 5; i++) out[i] = i == 3 ? from[3] + Mth.wrapDegrees(to[3] - from[3]) * k : from[i] + (to[i] - from[i]) * k;
        shown = out;
        return out.clone();
    }

    static float fov(float vanilla) {
        double k = MatchTables.smooth((System.nanoTime() - since) / 1e9 / span());
        if (fovFrom <= 0) fovFrom = vanilla;
        fovShown = fovFrom + ((leaving ? vanilla : mode == Mode.FOLLOW ? 52 : 44) - fovFrom) * k;
        return (float) fovShown;
    }
}
