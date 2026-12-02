package dev.newyear.countdown.client;

import dev.newyear.countdown.jjan.JjanLayout;
import dev.newyear.countdown.jjan.JjanRules;
import dev.newyear.countdown.jjan.JjanTableEntity;
import dev.newyear.countdown.jjan.JjanTables;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * 짠 시점: 웹 원작(game.js baseCameraGoal)처럼 앉은 자리 뒤 위에서 탁자 가운데를 내려다본다. 탁자의 잔이 한눈에 보이고 내 잔이 화면 아래쪽에 온다.
 * 원작의 cm 좌표에 탁자 크기 비율을 곱해 같은 구도를 만들고, 화각도 원작처럼 45도로 좁힌다. 카메라는 원작처럼 목표 자리로 부드럽게 따라간다(초당 3).
 * 둘러보기: 앉은 의자 눈높이로 내려와 고개만 돌린다 (원작 applyLook). 끌어서 돌리고 휠로 당겨 본다.
 * 취하면 화면이 흔들리고 기울고 화각이 일렁인다 (원작 drunkCamera).
 * 카메라만 옮기고 1인칭 모드는 그대로 둔다: 1인칭 손은 숨기고, 앉은 내 몸은 카메라가 눈에서 떨어져 있을 때만 그린다(잔을 가리면 반투명, JjanSelf).
 * 벽이나 천장에 막히면 막힌 곳 바로 앞까지만 물러난다.
 */
public final class JjanCamera {
    /** 짠 시점의 화각 (원작 45도, 세로). */
    public static final float FOV = 45f;
    /** 짠 시점에서 내 잔 자리가 올 수 있는 가장 낮은 화면 높이 (0 = 위 끝, 1 = 아래 끝). 그 아래는 버튼 줄이 덮는다. */
    static final double GLASS_MAX_Y = 0.85;
    private static final double IN_RATE = 3, OUT_SECONDS = 0.6;

    private static boolean active, leaving;
    private static long lastNanos;
    private static long leaveNanos;
    private static double blend;
    /** 지금 카메라 (월드 좌표): 위치, 보는 점. */
    private static Vec3 pos, look;
    private static Vec3 leaveFrom;
    private static float leaveYaw, leavePitch;
    /** 이번 프레임에 쓴 카메라: 위치, yaw·pitch(도), 기울기(라디안), 화각. 커서 광선을 만들 때 쓴다. */
    private static Vec3 camPos = Vec3.ZERO;
    private static float camYaw, camPitch, camRoll, camFov = FOV;

    // 둘러보기 (원작 lookYaw·lookPitch·lookZoom·lookBlend). 둘러보지 않을 때 오른쪽 버튼으로 끌어 돌린 것은 놓으면 돌아온다
    private static boolean lookMode, peeking;
    private static double lookYaw, lookPitch, lookYawGoal, lookPitchGoal, lookZoom = 1, lookBlend, fovBase = FOV;

    private JjanCamera() {}

    public static boolean active() {
        return active || leaving;
    }

    /** HUD(핫바·체력 …)를 숨길지: 짠 시점으로 다 옮겨 갔을 때. */
    public static boolean hidesHud() {
        return active && blend > 0.5;
    }

    public static boolean lookMode() {
        return lookMode;
    }

    public static void setLook(boolean on) {
        lookMode = on;
        if (!on) {
            lookYaw = Mth.wrapDegrees(Math.toDegrees(lookYaw)) * Mth.DEG_TO_RAD;
            lookYawGoal = lookPitchGoal = 0;
            lookZoom = 1;
        }
    }

    /** 끌어서 고개 돌리기 (화면 픽셀). 원작: 화면을 잡아 끄는 느낌, 오른쪽으로 끌면 왼쪽을 본다. */
    public static void drag(double dx, double dy, boolean peek) {
        peeking = peek && !lookMode;
        double k = camFov / 45.0 * 0.0048;
        lookYawGoal += dx * k;
        lookPitchGoal = Mth.clamp(lookPitchGoal + dy * k, -1.0, 0.85);
    }

    /** 오른쪽 버튼을 놓았다: 둘러보기가 아니면 고개가 제자리로 돌아온다. */
    public static void endPeek() {
        if (!peeking) return;
        peeking = false;
        if (!lookMode) lookYawGoal = lookPitchGoal = 0;
    }

    public static void zoom(double amount) {
        if (lookMode) lookZoom = Mth.clamp(lookZoom * Math.exp(-amount * 0.12), 0.45, 1.25);
    }

    static void reset() {
        active = leaving = false;
        blend = 0;
        pos = look = null;
        lookMode = peeking = false;
        lookYaw = lookPitch = lookYawGoal = lookPitchGoal = 0;
        lookZoom = 1;
        lookBlend = 0;
    }

    // ------------------------------------------------------------------ 구도 (탁자 로컬, 블록)

    /** 원작 탁자 크기 대비 이 탁자의 비율 (블록/cm). */
    private static double scale(JjanTables.Def def) {
        return switch (def.id) {
            case "round" -> 1.85 / 68;
            case "biground" -> 2.85 / 88;
            case "square" -> 1.75 / 64;
            case "long" -> 1.75 / 60;
            case "ushape" -> 0.034;
            default -> 0.85 / 36;   // bar: 잔 자리와 스툴 사이 36cm
        };
    }

    /** 원작 baseCameraGoal: 자리마다 카메라 위치와 보는 점 {px, py, pz, lx, ly, lz} (탁자 로컬). 높이는 상판 기준. */
    static double[] goal(JjanTables.Def def, int seat, double aspect) {
        JjanTables.Seat sp = def.seats.get(seat);
        double s = scale(def), top = def.top, a = sp.angle();
        double bx = Math.sin(a), bz = Math.cos(a);
        double px, py, pz, lx, ly, lz, half;
        switch (def.id) {
            case "bar" -> {
                // 바에 나란히: 바 너머 선반을 보며, 내 쪽으로 조금
                lx = sp.homeX() * 0.4; ly = top + 33 * s; lz = sp.homeZ() - 38 * s;
                px = sp.homeX() * 0.5; py = top + 61 * s; pz = sp.homeZ() + 128 * s;
                half = 78 * s;
            }
            case "long" -> {
                // 긴 탁자: 내 앞을 보되 가운데 쪽으로 당겨서 양옆이 다 들어오게
                double cx = sp.homeX() * 0.55, side = Math.signum(sp.homeZ());
                lx = cx; ly = top + 13 * s; lz = -side * 4 * s;
                px = cx; py = top + 71 * s; pz = side * (sp.homeZ() * side + 90 * s);
                half = 84 * s;
            }
            case "ushape" -> {
                // ㄷ자: 내 뒤에서 ㄷ자 안쪽을 내려다본다 (맞은편 팔과 앞 탁자가 다 보이게)
                lx = (sp.homeX() - bx * 70 * s) * 0.6; ly = top + 9 * s; lz = (sp.homeZ() - bz * 70 * s) * 0.6 + 8 * s;
                px = sp.homeX() + bx * 86 * s; py = top + 101 * s; pz = sp.homeZ() + bz * 86 * s;
                half = 96 * s;
            }
            default -> {
                boolean big = def.id.equals("biground");
                double r = def.id.equals("square") ? 98 : big ? 152 : 124;
                // 탁자 가운데에서 내 쪽으로 조금: 내 잔이 아래 버튼 줄 위에 오게
                double toward = Math.hypot(sp.homeX(), sp.homeZ()) * 0.3;
                lx = bx * toward; ly = top + 13 * s; lz = bz * toward;
                px = bx * r * s; py = top + (big ? 91 : 77) * s; pz = bz * r * s;
                half = (big ? 92 : 72) * s;
            }
        }
        // 화면 폭에 맞춰 물러선다 (원작 fitCamera)
        double dx = px - lx, dy = py - ly, dz = pz - lz, base = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double hf = Math.atan(Math.tan(Math.toRadians(FOV / 2)) * aspect);
        double dist = Math.max(base, half / Math.tan(hf));
        double k = dist / base;
        double camX = lx + dx * k, camY = ly + dy * k, camZ = lz + dz * k;
        // 내 잔이 아래 버튼 줄(화면 아래 11% 쯤)에 가리지 않게: 잔 자리가 GLASS_MAX_Y 보다 아래로 가면 그만큼 고개를 숙인다.
        // 보는 점을 같은 높이에서 카메라 쪽으로 당긴다 (ㄷ자 팔 자리는 맞은편 팔이 멀어서 시선이 얕다)
        double hx = lx - camX, hz = lz - camZ, hd = Math.hypot(hx, hz);
        if (hd > 1e-6) {
            double ahead = ((sp.homeX() - camX) * hx + (sp.homeZ() - camZ) * hz) / hd;   // 잔까지 앞쪽 수평 거리
            double need = Math.atan2(camY - top, ahead) - Math.atan((GLASS_MAX_Y * 2 - 1) * Math.tan(Math.toRadians(FOV / 2)));
            if (need > Math.atan2(camY - ly, hd) && need < Math.PI / 2 - 0.05) {
                double reach = (camY - ly) / Math.tan(need) / hd;
                lx = camX + hx * reach;
                lz = camZ + hz * reach;
            }
        }
        return new double[]{camX, camY, camZ, lx, ly, lz};
    }

    /** 탁자 로컬 점 (x, y, z) 가 화면 세로 어디에 오는지: 0 = 위 끝, 1 = 아래 끝 (cam = goal 결과). */
    static double screenY(double[] cam, double x, double y, double z) {
        double fx = cam[3] - cam[0], fy = cam[4] - cam[1], fz = cam[5] - cam[2];
        double len = Math.sqrt(fx * fx + fy * fy + fz * fz);
        fx /= len; fy /= len; fz /= len;
        // 위 방향: 앞 방향과 수직이고 세로 평면 안 (기울기 없음)
        double hl = Math.max(1e-6, Math.hypot(fx, fz));
        double ux = -fx * fy / hl, uy = hl, uz = -fz * fy / hl;
        double vx = x - cam[0], vy = y - cam[1], vz = z - cam[2];
        double depth = vx * fx + vy * fy + vz * fz, up = vx * ux + vy * uy + vz * uz;
        return 0.5 - 0.5 * up / depth / Math.tan(Math.toRadians(FOV / 2));
    }

    /** 둘러보기 눈높이: 의자에서 탁자 쪽으로 조금, 앉은 눈 높이 (원작 eyeAt). */
    static double[] eye(JjanTables.Def def, int seat) {
        JjanTables.Seat sp = def.seats.get(seat);
        double dx = sp.homeX() - sp.chairX(), dz = sp.homeZ() - sp.chairZ(), len = Math.max(1e-6, Math.hypot(dx, dz));
        return new double[]{sp.chairX() + dx / len * 0.16, sp.seatTop() - JjanTableEntity.SIT_DROP + 1.62, sp.chairZ() + dz / len * 0.16};
    }

    // ------------------------------------------------------------------ 매 프레임

    /**
     * Camera.alignWithEntity 끝에서 부른다. 덮어쓸 {x, y, z, yaw, pitch, roll(라디안)} 또는 건드리지 않을 땐 null.
     * orig* 는 바닐라가 정한 1인칭 카메라 (들어갈 때 시작점, 나올 때 끝점).
     */
    public static double[] compute(Vec3 origPos, float origYaw, float origPitch) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        double dt = lastNanos == 0 ? 0 : Math.min(0.1, (now - lastNanos) / 1e9);
        lastNanos = now;
        JjanClient.Seated me = JjanClient.mine();
        JjanTableEntity be = me != null && mc.level != null && mc.level.getBlockEntity(me.pos()) instanceof JjanTableEntity t ? t : null;
        if (be != null && me.snap().seat() >= 0 && me.snap().seat() < be.def().seats.size()) {
            if (!active) {
                active = true;
                leaving = false;
                blend = 0;
                // 1인칭 눈에서 출발한다
                pos = origPos;
                Vec3 f = Vec3.directionFromRotation(origPitch, origYaw);
                look = origPos.add(f.scale(3));
                lookMode = peeking = false;
                lookYaw = lookPitch = lookYawGoal = lookPitchGoal = 0;
                lookZoom = 1;
                lookBlend = 0;
                fovBase = mc.options.fov().get();
                JjanSelf.reset();
            }
            double[] cam = seated(mc, be, me.snap().seat(), dt);
            JjanSelf.update(origPos, camPos, be, me.snap());
            return cam;
        }
        if (active) {
            active = false;
            leaving = pos != null;
            leaveNanos = now;
            leaveFrom = camPos;
            leaveYaw = camYaw;
            leavePitch = camPitch;
        }
        if (!leaving) return null;
        // 일어나면 내 눈으로 부드럽게 돌아온다
        double u = (now - leaveNanos) / 1e9 / OUT_SECONDS;
        if (u >= 1 || mc.player == null) {
            leaving = false;
            blend = 0;
            return null;
        }
        double e = smooth(u);
        blend = 1 - e;
        Vec3 at = leaveFrom.lerp(origPos, e);
        camPos = at;
        camYaw = (float) (leaveYaw + Mth.wrapDegrees(origYaw - leaveYaw) * e);
        camPitch = (float) Mth.lerp(e, leavePitch, origPitch);
        camRoll = (float) (camRoll * (1 - e));
        JjanSelf.update(origPos, at, null, null);   // 일어선 내 몸: 카메라가 눈으로 돌아오며 흐려진다
        return new double[]{at.x, at.y, at.z, camYaw, camPitch, camRoll};
    }

    private static double[] seated(Minecraft mc, JjanTableEntity be, int seat, double dt) {
        JjanTables.Def def = be.def();
        double aspect = Math.max(0.5, mc.getWindow().getWidth() / (double) Math.max(1, mc.getWindow().getHeight()));
        double[] g = goal(def, seat, aspect);
        Vec3 goalPos = JjanLayout.toWorld(be.getBlockPos(), be.facing(), g[0], g[1], g[2]);
        Vec3 goalLook = JjanLayout.toWorld(be.getBlockPos(), be.facing(), g[3], g[4], g[5]);
        // 벽·천장에 막히면 막힌 곳 앞까지만. 탁자 가운데(늘 상판 위, 빈 곳)에서 재야 한다:
        // 둘러보며 아래를 보면 보는 점이 바닥 밑에 있어서, 거기서 재면 카메라가 바닥 속으로 끌려 들어간다
        goalPos = unblocked(mc, goalLook, goalPos);

        // 둘러보기: 각도는 손을 바로 따라가되 살짝 부드럽게, 의자 눈높이로 옮겨 간다
        double kl = 1 - Math.exp(-dt * (lookMode || peeking ? 14 : 4));
        lookYaw += (lookYawGoal - lookYaw) * kl;
        lookPitch += (lookPitchGoal - lookPitch) * kl;
        lookBlend = Mth.clamp(lookBlend + (lookMode ? dt : -dt) * 1.6, 0, 1);
        boolean looking = false;
        double w = smooth(lookBlend);
        if (lookMode || w > 1e-3 || Math.abs(lookYaw) > 1e-3 || Math.abs(lookPitch) > 1e-3) {
            double dx = goalLook.x - goalPos.x, dy = goalLook.y - goalPos.y, dz = goalLook.z - goalPos.z;
            double flat = Math.hypot(dx, dz), dist = Math.max(1e-3, Math.hypot(flat, dy));
            double yaw = Math.atan2(dx, dz) + lookYaw;
            double pitch = Mth.clamp(Math.atan2(dy, flat) * (1 - w * 0.55) + lookPitch, -1.3, 1.0);
            if (w > 0) {
                double[] ey = eye(def, seat);
                goalPos = goalPos.lerp(JjanLayout.toWorld(be.getBlockPos(), be.facing(), ey[0], ey[1], ey[2]), w);
            }
            goalLook = new Vec3(goalPos.x + Math.sin(yaw) * Math.cos(pitch) * dist, goalPos.y + Math.sin(pitch) * dist,
                    goalPos.z + Math.cos(yaw) * Math.cos(pitch) * dist);
            looking = true;
        }
        double k = 1 - Math.exp(-dt * IN_RATE);
        pos = pos.lerp(goalPos, k);
        // 고개를 돌리는 동안엔 보는 점을 바로 옮긴다 (점을 천천히 옮기면 크게 돌 때 코앞을 지나간다)
        look = looking ? goalLook : look.lerp(goalLook, k);
        blend = Math.min(1, blend + dt * 2.5);
        double fovGoal = FOV * (lookMode ? lookZoom : 1);
        fovBase += (fovGoal - fovBase) * (1 - Math.exp(-dt * 8));

        // 취하면 흔들린다 (원작 drunkCamera, cm → 탁자 비율)
        Vec3 p = pos, l = look;
        float roll = 0, fov = (float) fovBase;
        float drunk = mc.player == null ? 0 : JjanClient.intox(mc.player.getUUID());
        double sw = JjanRules.swayWeight(drunk, JjanClient.reduced);
        if (sw > 0.01) {
            double t = (System.nanoTime() % 3_600_000_000_000L) / 1e9, s = scale(def);
            Vec3 right = JjanLayout.dirToWorld(be.facing(), 1, 0, 0);
            Vec3 fwd = JjanLayout.dirToWorld(be.facing(), 0, 0, 1);
            p = p.add(right.scale(Math.sin(t * 0.43) * 4 * sw * s)).add(0, Math.sin(t * 0.9 + 1) * 1.6 * sw * s, 0);
            l = l.add(right.scale(Math.sin(t * 0.71) * 6 * sw * s)).add(0, Math.sin(t * 0.53 + 2) * 2.5 * sw * s, 0)
                    .add(fwd.scale(Math.cos(t * 0.61) * 3 * sw * s));
            roll = (float) (Math.sin(t * 0.37) * 0.08 * sw);
            fov += (float) (Math.sin(t * 0.8) * 2.2 * sw);
        }
        Vec3 d = l.subtract(p).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
        float pitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(d.y, -1, 1)));
        camPos = p;
        camYaw = yaw;
        camPitch = pitch;
        camRoll = roll;
        camFov = fov;
        return new double[]{p.x, p.y, p.z, yaw, pitch, roll};
    }

    private static Vec3 unblocked(Minecraft mc, Vec3 from, Vec3 to) {
        if (mc.level == null || mc.player == null) return to;
        BlockHitResult hit = mc.level.clip(new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
        if (hit.getType() != HitResult.Type.BLOCK) return to;
        Vec3 dir = to.subtract(from);
        double len = dir.length();
        if (len < 1e-6) return to;
        double reach = Math.max(0.3, hit.getLocation().distanceTo(from) - 0.25);
        return from.add(dir.scale(reach / len));
    }

    /** 화각: 짠 시점으로 옮겨 간 만큼 원작 화각(45도, 취하면 일렁임)으로. */
    public static float fov(float vanilla) {
        if (!active() || blend <= 0) return lastFov = vanilla;
        return lastFov = Mth.lerp((float) smooth(blend), vanilla, camFov);
    }

    /** 마지막으로 그린 화각 (커서 광선용). */
    private static float lastFov = 70f;

    // ------------------------------------------------------------------ 커서 광선

    /**
     * 화면의 한 점(GUI 좌표)을 지나는 광선: {원점 x, y, z, 방향 x, y, z} (월드). 짠 시점이 아니면 null.
     * 바닐라 원근 투영(세로 화각)과 같은 식으로 카메라 회전(기울기 포함)을 적용한다.
     */
    public static double[] ray(double guiX, double guiY) {
        if (!active || pos == null) return null;
        Minecraft mc = Minecraft.getInstance();
        double w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        if (w <= 0 || h <= 0) return null;
        double nx = guiX / w * 2 - 1, ny = 1 - guiY / h * 2;
        double aspect = mc.getWindow().getWidth() / (double) Math.max(1, mc.getWindow().getHeight());
        double t = Math.tan(Math.toRadians(lastFov / 2));
        Quaternionf q = new Quaternionf().rotationYXZ(Mth.PI - camYaw * Mth.DEG_TO_RAD, -camPitch * Mth.DEG_TO_RAD, camRoll);
        Vector3f f = new Vector3f(0, 0, -1).rotate(q), up = new Vector3f(0, 1, 0).rotate(q), left = new Vector3f(-1, 0, 0).rotate(q);
        double dx = f.x - left.x * nx * t * aspect + up.x * ny * t;
        double dy = f.y - left.y * nx * t * aspect + up.y * ny * t;
        double dz = f.z - left.z * nx * t * aspect + up.z * ny * t;
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return new double[]{camPos.x, camPos.y, camPos.z, dx / len, dy / len, dz / len};
    }

    static float yaw() {
        return camYaw;
    }

    static float pitch() {
        return camPitch;
    }

    private static double smooth(double t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
