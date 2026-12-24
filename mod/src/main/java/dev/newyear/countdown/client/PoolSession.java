package dev.newyear.countdown.client;

import dev.newyear.countdown.casino.MatchTableEntity;
import dev.newyear.countdown.casino.PoolBlockEntity;
import dev.newyear.countdown.casino.PoolPackets;
import dev.newyear.countdown.casino.PoolSim;
import dev.newyear.countdown.casino.PoolTable;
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
 * 큐를 잡고 있는 동안의 조작과 카메라 (클라이언트).
 *
 * 내 차례: 마우스로 겨누고, 왼쪽 버튼을 누른 채 마우스를 몸 쪽으로 당겼다 놓으면 친다. WASD 당점, 휠 미세 조준, SPACE 위에서 보기.
 * 큐볼을 옮길 수 있으면 위에서 보며 놓을 자리를 고른다. 공이 구르거나 상대 차례면 비스듬히 위에서 지켜본다. SHIFT 로 일어난다.
 * 몸은 겨눈 방향에 맞는 자리까지 당구대를 돌아 걸어간다 (자세는 PoolPose).
 */
public final class PoolSession {
    enum Mode { AIM, TOP, PLACE, WATCH }

    static final int FOV = 62;
    private static final double SWITCH = 0.42, STEP = 0.23, STRAY = 0.10;

    private static boolean active;
    private static BlockPos pos;
    private static Mode mode = Mode.WATCH;
    /** 겨눈 방향 (도, 로컬: 0 = +z), 카메라 높이 0 ~ 1, 지켜보는 방향. */
    private static double heading, lift = 0.35, orbit;
    /** 위에서 볼 때의 손끝 (경기면 좌표)과 화면 위쪽 방향. */
    private static double curX, curZ, topYaw;
    private static double pull, side, top;
    /** 당기는 동안 마우스가 옆으로 새어 큐가 돌아간 각도 (도, 오른쪽 +). */
    private static double slip;
    private static boolean pulling, cancelled, sent;
    private static long turnKey = MatchTableEntity.NEVER, sentAt, dodged;
    private static int ticks, overTicks;
    private static PoolPackets.AimC2S told;
    /** 마지막에 그린 카메라 {x, y, z, yaw, pitch} 와 화면이 바뀌기 시작한 때. */
    private static double[] shown, from;
    private static long since;
    private static boolean leaving;
    private static double fovFrom, fovShown;

    private PoolSession() {}

    // ------------------------------------------------------------------ 묻는 것

    public static boolean isActive() {
        return active;
    }

    /** 카메라를 덮어쓰는 중인지 (일어선 뒤 제자리로 돌아오는 동안까지). */
    public static boolean viewing() {
        return active || leaving;
    }

    static Mode mode() {
        return mode;
    }

    static boolean at(PoolBlockEntity be) {
        return active && be.getBlockPos().equals(pos);
    }

    /** 내가 이 테이블에서 겨누고 있는지 (조준선과 큐를 바로 보여 준다). */
    static boolean aiming(PoolBlockEntity be) {
        return at(be) && (mode == Mode.AIM || mode == Mode.TOP) && be.phase == PoolBlockEntity.AIM;
    }

    static boolean placing(PoolBlockEntity be) {
        return at(be) && mode == Mode.PLACE;
    }

    /** 1인칭 자리에 가까운 화면: 내 몸은 왼팔만 보인다. */
    static boolean armOnly() {
        return active && mode == Mode.AIM;
    }

    static double pull() {
        return pull;
    }

    static double slip() {
        return slip;
    }

    static double side() {
        return side;
    }

    static double top() {
        return top;
    }

    static boolean pulling() {
        return pulling;
    }

    static PoolBlockEntity table() {
        Minecraft mc = Minecraft.getInstance();
        return active && mc.level != null && mc.level.getBlockEntity(pos) instanceof PoolBlockEntity be ? be : null;
    }

    // ------------------------------------------------------------------ 시작과 끝

    static void start(PoolBlockEntity be) {
        Minecraft mc = Minecraft.getInstance();
        if (MatchSession.isActive() || mc.player == null || BellSession.isActive() || JjanCamera.active() || PhotoBoothSession.isViewing()) return;
        clicks(mc.options.keyShift);
        active = true;
        leaving = false;
        pos = be.getBlockPos().immutable();
        turnKey = MatchTableEntity.NEVER;
        told = null;
        overTicks = 0;
        Vec3 l = be.local(mc.player.position());
        topYaw = l.z > PoolTable.CZ ? 180 : 0;
        mode = Mode.WATCH;
        shown = null;
        fovShown = 0;
        watch(be);
    }

    static void stop() {
        if (!active) return;
        active = false;
        pulling = false;
        pull = 0;
        PoolBlockEntity be = Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.getBlockEntity(pos) instanceof PoolBlockEntity b ? b : null;
        if (be != null && be.phase == PoolBlockEntity.AIM && be.myTurn(Minecraft.getInstance().player.getUUID())) {
            be.stance = false;
            be.pull = 0;
            send(be, true);
        }
        leaving = shown != null;
        from = shown;
        fovFrom = fovShown;
        since = System.nanoTime();
    }

    static void clear() {
        active = leaving = false;
        shown = from = null;
    }

    private static void enter(Mode m) {
        mode = m;
        from = shown;
        fovFrom = fovShown;
        since = System.nanoTime();
    }

    /** 테이블의 긴 쪽에서 지켜본다. 내 몸이 그쪽에 서 있으면 맞은편에서: 가리지 않고 내가 치는 모습도 보인다. */
    private static void watch(PoolBlockEntity be) {
        LocalPlayer p = Minecraft.getInstance().player;
        double z = p == null ? 0 : be.local(p.position()).z - PoolTable.CZ, home = topYaw == 180 ? 1 : -1;
        orbit = (z * home > 0.45 ? -home : home) > 0 ? 180 : 0;
        enter(Mode.WATCH);
    }

    private static double heading(double dx, double dz) {
        return Math.toDegrees(Math.atan2(-dx, dz));
    }

    private static void point(PoolBlockEntity be) {
        double a = Math.toRadians(heading);
        be.aimX = -Math.sin(a);
        be.aimZ = Math.cos(a);
    }

    // ------------------------------------------------------------------ 입력

    /** 마우스 움직임 (도). 시선 대신 조준을 돌린다. */
    public static void look(double dx, double dy) {
        PoolBlockEntity be = table();
        if (be == null) return;
        if (mode == Mode.WATCH) {
            orbit += dx * 0.6;
            return;
        }
        if (be.phase != PoolBlockEntity.AIM || sent) return;
        if (pulling) {
            // 곧게 당겨야 곧게 나간다: 옆으로 샌 만큼 큐가 돌아가고, 조준선과 화면으로 보인다
            pull = Mth.clamp(pull + dy * 0.016, 0, 1);
            be.pull = (float) pull;
            slip += dx * STRAY;
            heading += dx * STRAY;
            point(be);
            return;
        }
        if (mode == Mode.AIM) {
            heading += dx * 0.42;
            lift = Mth.clamp(lift + dy * 0.012, 0, 1);
            point(be);
            return;
        }
        double a = Math.toRadians(topYaw), k = 0.030, r = dx * k, u = -dy * k;
        curX = Mth.clamp(curX - Math.cos(a) * r - Math.sin(a) * u, -PoolSim.HX, PoolSim.HX);
        curZ = Mth.clamp(curZ - Math.sin(a) * r + Math.cos(a) * u, -PoolSim.HZ, PoolSim.HZ);
        if (mode == Mode.PLACE) place(be);
        else if (Math.hypot(curX - be.x[0], curZ - be.z[0]) > 0.06) {
            heading = heading(curX - be.x[0], curZ - be.z[0]);
            point(be);
        }
    }

    /** 손끝에서 가장 가까운, 놓을 수 있는 자리로 큐볼을 옮긴다. */
    private static void place(PoolBlockEntity be) {
        double limit = be.breaking ? PoolSim.HEAD : PoolSim.HX - PoolSim.R - 0.003;
        curX = Mth.clamp(curX, -PoolSim.HX + PoolSim.R + 0.003, limit);
        curZ = Mth.clamp(curZ, -PoolSim.HZ + PoolSim.R + 0.003, PoolSim.HZ - PoolSim.R - 0.003);
        for (int ring = 0; ring < 12; ring++) for (int k = 0; k < Math.max(1, ring * 6); k++) {
            double a = Math.PI * 2 * k / Math.max(1, ring * 6), x = curX + Math.cos(a) * ring * 0.008, z = curZ + Math.sin(a) * ring * 0.008;
            if (!PoolSim.canPlace(be.x, be.z, be.on, x, z, be.breaking)) continue;
            be.x[0] = x;
            be.z[0] = z;
            return;
        }
    }

    /** 휠: 아주 조금씩 조준을 돌린다. */
    public static boolean scroll(double amount) {
        PoolBlockEntity be = table();
        if (be == null) return active;
        if (aiming(be) && !pulling && !sent) {
            heading -= amount * 0.12;
            curX = be.x[0] - Math.sin(Math.toRadians(heading)) * 0.8;
            curZ = be.z[0] + Math.cos(Math.toRadians(heading)) * 0.8;
            point(be);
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
        PoolBlockEntity be = table();
        if (p == null || be == null || !p.isAlive() || be.seat(p.getUUID()) == null || p.distanceToSqr(be.world(0, 0, PoolTable.CZ)) > 64) {
            stop();
            return;
        }
        ticks++;
        Options o = mc.options;
        boolean left = clicks(o.keyAttack), right = clicks(o.keyUse), space = clicks(o.keyJump);
        for (KeyMapping k : new KeyMapping[]{o.keyDrop, o.keySwapOffhand, o.keyPickItem, o.keySprint, o.keyTogglePerspective}) clicks(k);
        for (KeyMapping k : o.keyHotbarSlots) clicks(k);
        boolean busy = mc.gui.screen() != null;
        // 누른 순간만 본다: '웅크리기: 전환' 설정이면 눌린 채로 남아 있다
        if (clicks(o.keyShift) && !busy) {
            stop();
            return;
        }
        if (be.phase == MatchTableEntity.OVER) {
            if (mode != Mode.WATCH) watch(be);
            if (++overTicks > 90) stop();
            return;
        }
        if (!be.playing()) {
            stop();
            return;
        }
        boolean mine = be.phase == PoolBlockEntity.AIM && be.myTurn(p.getUUID());
        if (!mine) {
            pulling = false;
            // 치는 순간은 겨누던 자리에서 보고, 큐가 공을 밀어내면 위로 올라간다
            if (mode != Mode.WATCH && !(be.phase == PoolBlockEntity.ROLL && be.myTurn(p.getUUID()) && mc.level.getGameTime() - be.shotAt < 9)) {
                watch(be);
            }
            if (be.phase != PoolBlockEntity.AIM) sent = false;
            else if (be.stance && be.until != dodged) {
                // 상대가 내 눈앞에 와서 숙이면 맞은편으로 옮겨 본다
                dodged = be.until;
                double[] d = PoolPose.dir(be), at = PoolTable.stand(be.x[0], be.z[0], d[0], d[1]);
                double side = Math.cos(Math.toRadians(orbit)) < 0 ? 1 : -1;
                if (at[1] * side > 0.45) {
                    orbit = side > 0 ? 0 : 180;
                    enter(Mode.WATCH);
                }
            }
            return;
        }
        if (be.until != turnKey) {
            // 새 차례
            turnKey = be.until;
            heading = heading(be.aimX, be.aimZ);
            pull = side = top = 0;
            pulling = sent = false;
            told = null;
            curX = be.x[0];
            curZ = be.z[0];
            enter(be.inHand && !be.breaking ? Mode.PLACE : Mode.AIM);
        }
        if (sent) {
            // 서버가 받지 못했으면 다시 겨눌 수 있게
            if (mc.level.getGameTime() - sentAt > 40) sent = false;
            else return;
        }
        be.stance = mode != Mode.PLACE;
        be.side = (float) side;
        be.top = (float) top;
        if (busy) {
            pulling = false;
            be.pull = 0;
            pull = 0;
            return;
        }
        if (mode == Mode.PLACE) {
            if (left || space) {
                nearest(be);
                enter(Mode.AIM);
            }
        } else {
            if (pulling && right) cancel(be);
            else if (right && be.inHand) {
                curX = be.x[0];
                curZ = be.z[0];
                enter(Mode.PLACE);
                return;
            }
            if (space && !pulling) {
                curX = be.x[0] + be.aimX * 0.8;
                curZ = be.z[0] + be.aimZ * 0.8;
                enter(mode == Mode.AIM ? Mode.TOP : Mode.AIM);
            }
            if (left && !pulling && !cancelled) {
                pulling = true;
                pull = slip = 0;
            }
            if (!o.keyAttack.isDown()) {
                cancelled = false;
                if (pulling) release(be);
            }
            double t = 0.07;
            side = tip(side, (o.keyRight.isDown() ? t : 0) - (o.keyLeft.isDown() ? t : 0), top);
            top = tip(top, (o.keyUp.isDown() ? t : 0) - (o.keyDown.isDown() ? t : 0), side);
        }
        send(be, false);
    }

    /** 공을 놓은 뒤에는 칠 만한 가장 가까운 공을 바라본다. */
    private static void nearest(PoolBlockEntity be) {
        int near = -1;
        double best = 9;
        for (int b = 1; b < PoolSim.BALLS; b++) {
            double d = Math.hypot(be.x[b] - be.x[0], be.z[b] - be.z[0]);
            if (!be.on[b] || d >= best || !dev.newyear.countdown.casino.PoolRules.legal(be.on, be.activeGroup(), b)) continue;
            best = d;
            near = b;
        }
        if (near > 0) heading = heading(be.x[near] - be.x[0], be.z[near] - be.z[0]);
        point(be);
    }

    private static double tip(double v, double by, double other) {
        double room = Math.sqrt(Math.max(0, 1 - other * other));
        return Mth.clamp(v + by, -room, room);
    }

    private static void cancel(PoolBlockEntity be) {
        pulling = false;
        cancelled = true;
        pull = 0;
        be.pull = 0;
        straighten(be);
    }

    /** 치지 않았으면 당기기 전의 조준으로 돌아간다. */
    private static void straighten(PoolBlockEntity be) {
        heading -= slip;
        slip = 0;
        point(be);
    }

    private static void release(PoolBlockEntity be) {
        pulling = false;
        if (pull < 0.04) {
            pull = 0;
            be.pull = 0;
            straighten(be);
            return;
        }
        sent = true;
        sentAt = Minecraft.getInstance().level.getGameTime();
        ClientPlayNetworking.send(new PoolPackets.ShootC2S(pos, be.aimX, be.aimZ, be.x[0], be.z[0], (float) pull, (float) side, (float) top));
    }

    private static void send(PoolBlockEntity be, boolean now) {
        if (!now && ticks % 2 != 0) return;
        PoolPackets.AimC2S a = new PoolPackets.AimC2S(be.getBlockPos(), be.aimX, be.aimZ, be.x[0], be.z[0], (float) pull, (float) side, (float) top, be.stance);
        if (a.equals(told)) return;
        told = a;
        ClientPlayNetworking.send(a);
    }

    // ------------------------------------------------------------------ 몸

    /** 틱 끝: 설 자리까지 걸어간다. 자리에 닿으면 겨눈 쪽을 본다. */
    static void follow(Minecraft mc) {
        PoolBlockEntity be = table();
        LocalPlayer p = mc.player;
        if (be == null || p == null || p.isPassenger()) return;
        boolean mine = be.playing() && be.myTurn(p.getUUID());
        double[] d = PoolPose.dir(be), to;
        Vec3 l = be.local(p.position());
        double[] at = {l.x, l.z - PoolTable.CZ};
        if (mine && (be.phase == PoolBlockEntity.ROLL || be.stance)) to = PoolTable.stand(be.x[0], be.z[0], d[0], d[1]);
        else if (mine || be.phase == MatchTableEntity.OVER) to = at;
        else {
            // 상대가 칠 때는 자기 쪽 끝으로 비켜 선다
            double sx = be.solo() ? 1 : p.getUUID().equals(be.seats.get(0).id) ? 1 : -1;
            if (be.phase == PoolBlockEntity.AIM && be.stance && d[0] * sx < 0) sx = -sx;
            to = be.phase == PoolBlockEntity.ROLL ? at : new double[]{sx * (PoolTable.OX + 0.55), PoolTable.OZ + 0.40};
        }
        double[] next = PoolTable.walk(at, to, STEP);
        double moved = Math.hypot(next[0] - at[0], next[1] - at[1]);
        float yaw = MatchTables.yaw(be, d[0], d[1]);
        if (moved > 1e-4) {
            Vec3 w = be.world(next[0], l.y, next[1] + PoolTable.CZ);
            var box = p.getDimensions(p.getPose()).makeBoundingBox(w.x, p.getY(), w.z).deflate(0.04, 0, 0.04).move(0, 0.02, 0);
            if (mc.level.noCollision(p, box)) p.setPos(w.x, p.getY(), w.z);
            if (moved > 0.04) yaw = MatchTables.yaw(be, next[0] - at[0], next[1] - at[1]);
        } else if (!mine) yaw = MatchTables.yaw(be, -at[0], -at[1]);
        p.setDeltaMovement(0, Math.min(0, p.getDeltaMovement().y), 0);
        face(p, yaw);
    }

    private static void face(LocalPlayer p, float yaw) {
        float body = Mth.rotLerp(0.4f, p.yBodyRotO, yaw);
        p.setYRot(body);
        p.setXRot(12);
        p.setYHeadRot(body);
        p.setYBodyRot(body);
    }

    // ------------------------------------------------------------------ 카메라

    private static double[] target(PoolBlockEntity be) {
        double cx = be.x[0], cz = be.z[0] + PoolTable.CZ, y = PoolTable.TOP;
        Vec3 eye, look, anchor;
        switch (mode) {
            case AIM -> {
                double a = Math.toRadians(heading), dx = -Math.sin(a), dz = Math.cos(a), back = 0.98 - 0.30 * lift, up = 0.24 + 0.85 * lift;
                eye = new Vec3(cx - dx * back, y + up, cz - dz * back);
                look = new Vec3(cx + dx * (0.55 - 0.3 * lift), y + 0.02, cz + dz * (0.55 - 0.3 * lift));
                anchor = new Vec3(cx, y + 0.3, cz);
            }
            case WATCH -> {
                double a = Math.toRadians(orbit), dx = -Math.sin(a), dz = Math.cos(a);
                // 짧은 쪽에서는 멀리, 긴 쪽에서는 가까이: 테이블이 화면에 고르게 찬다
                double r = 1.62 + 0.55 * Math.abs(dx);
                eye = new Vec3(-dx * r, y + 1.62, PoolTable.CZ - dz * r);
                look = new Vec3(0, y - 0.12, PoolTable.CZ);
                anchor = new Vec3(0, y + 1.0, PoolTable.CZ);
            }
            default -> {
                double a = Math.toRadians(topYaw);
                Vec3 at = be.world(Math.sin(a) * 0.02, y + 1.78, PoolTable.CZ - Math.cos(a) * 0.02), base = be.world(0, y + 0.4, PoolTable.CZ);
                Vec3 c = clip(base, at);
                return new double[]{c.x, c.y, c.z, topYaw + be.facing().toYRot(), 89.5};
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

    /** 화면이 바뀌는 데 걸리는 초: 테이블을 가로질러 지켜보는 자리로는 천천히. */
    private static double span() {
        return !leaving && mode == Mode.WATCH ? SWITCH * 1.9 : SWITCH;
    }

    /** 이번 프레임의 카메라 {x, y, z, yaw, pitch} (바닐라 그대로면 null). */
    public static double[] camera(Vec3 eye, float yaw, float pitch) {
        if (!viewing()) return null;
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
            PoolBlockEntity be = table();
            if (be == null) return null;
            to = target(be);
        }
        if (from == null) from = new double[]{eye.x, eye.y, eye.z, yaw, pitch};
        double k = MatchTables.smooth(t);
        double[] out = new double[5];
        for (int i = 0; i < 5; i++) out[i] = i == 3 ? from[3] + Mth.wrapDegrees(to[3] - from[3]) * k : from[i] + (to[i] - from[i]) * k;
        shown = out;
        return out.clone();
    }

    /** 바닐라 시야각과 우리 시야각 사이를 카메라와 함께 옮겨 간다. */
    public static float fov(float vanilla) {
        double k = MatchTables.smooth((System.nanoTime() - since) / 1e9 / span());
        if (fovFrom <= 0) fovFrom = vanilla;
        fovShown = fovFrom + ((leaving ? vanilla : FOV) - fovFrom) * k;
        return (float) fovShown;
    }
}
