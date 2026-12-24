package dev.newyear.countdown.client.cigar;

import com.mojang.renderpearl.api.commands.CommandEncoder;
import dev.newyear.countdown.cigar.Act;
import dev.newyear.countdown.cigar.AshtrayEntity;
import dev.newyear.countdown.cigar.CigarBlock;
import dev.newyear.countdown.cigar.CigarData;
import dev.newyear.countdown.cigar.CigarPackets;
import dev.newyear.countdown.cigar.CigarRackEntity;
import dev.newyear.countdown.cigar.Vitola;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 눈에 보이는 시가와 관련된 모든 것: 피우는 사람들, 재떨이와 상자, 떨어지는 재, 그리고 거기서 나오는 연기·빛·소리. */
final class CigarScene implements CigarSmoke.Scene {
    static final float MM = CigarView.MM;
    private static final double RANGE = 40;

    final Map<Integer, Actor> actors = new HashMap<>();
    /** 재떨이·상자 (불러온 것 모두). */
    final Set<BlockEntity> blocks;
    /** 영상 속 장면이면 그 순간의 사람들과 시각(틱). 게임 화면이면 null. */
    java.util.List<Player> cast;
    double ticks;
    private final boolean replay;

    CigarScene() {
        blocks = new HashSet<>();
        replay = false;
    }

    CigarScene(Set<BlockEntity> blocks) {
        this.blocks = blocks;
        replay = true;
        sounds.mute = true;
        cast = java.util.List.of();
        level = Minecraft.getInstance().level;
    }

    void close() {
        level = null;
        wipe();
        for (CigarView v : fresh) v.close();
        fresh.clear();
        bones.close();
        if (!replay) blocks.clear();
    }

    private void wipe() {
        actors.clear();
        eyes.clear();
        debris.clear();
        sparks.clear();
        last.clear();
        sounds.clear();
        for (CigarView v : views.values()) v.close();
        views.clear();
        used.clear();
        for (CigarView v : copies) v.close();
        copies.clear();
        dust.clear();
    }

    /** 다른 세계로 왔으면 앞 세계의 것을 버린다. 서버의 소식이 첫 화면보다 먼저 올 수 있어 소식을 받을 때도 살핀다. */
    private void world(ClientLevel now) {
        if (now == level) return;
        level = now;
        wipe();
        if (!replay) blocks.removeIf(b -> b.getLevel() != level);     // 새 세계의 것은 첫 화면보다 먼저 실려 온다
    }

    private Player who(int id) {
        if (!replay) return level.getEntity(id) instanceof Player p ? p : null;
        for (Player p : cast) if (p.getId() == id) return p;
        return null;
    }
    private final Map<Long, CigarView> views = new HashMap<>();
    private final Map<Long, Float> used = new HashMap<>();
    final Debris debris = new Debris();
    private final CigarSounds2 sounds = new CigarSounds2();
    private Hand hand;
    private final Gpu.Ubo bones = new Gpu.Ubo();
    private float clock;
    private ClientLevel level;

    /** 이번 프레임에 셈한 것. */
    private final List<Ember> embers = new ArrayList<>();
    private final List<Flame> flames = new ArrayList<>();
    private final List<Jet> jets = new ArrayList<>();
    private final List<SmokeSim.Capsule> caps = new ArrayList<>();
    private final List<ObjRender.Cap> shadow = new ArrayList<>();
    private final Map<Long, double[]> last = new HashMap<>();
    private Vec3 focus;

    /** 타는 끝: 자리, 축, 반지름, 속도, 연기, 밝기. */
    private record Ember(long key, Vec3 p, Vec3 v, Vector3f u, Vector3f w, float r, float smoke, float glow, double d) {}

    private record Flame(Vec3 p, float size, boolean torch, float flick) {}

    /** 입김: 자리, 방향, 속도, 세기. */
    private record Jet(long key, Vec3 p, Vec3 dir, Vec3 body, float amount, double d) {}

    /** 사람마다의 눈 좌표계. */
    static final class Eye {
        double x, y, z;
        final Quaternionf q = new Quaternionf();
        /** 화각에 맞춰 화면 가장자리 쪽으로 옮기는 만큼. */
        final Vector3f shift = new Vector3f();

        Vec3 world(Vector3f p) {
            Vector3f v = new Vector3f(p).add(shift).rotate(q);
            return new Vec3(x + v.x, y + v.y, z + v.z);
        }
    }

    private final Map<Integer, Eye> eyes = new HashMap<>();

    /** 개발용: 내 동작을 이 자리에 멈춘다. */
    Act freezeAct;
    float freezeT;

    // ------------------------------------------------------------------ 서버에서 온 상태

    void state(CigarPackets.StateS2C s) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        world(mc.level);
        Actor a = actors.get(s.entity());
        Act act = Act.of(s.act());
        if (act == Act.NONE) {
            if (a != null && !a.gone) {
                a.gone = true;
                // 던졌거나 재떨이에 둔 시가는 이미 손을 떠났다
                if (a.act == Act.THROW || a.act == Act.TO_TRAY || a.act == Act.STUB) a.goneT = 0.6f;     // 재떨이면 빈손을 거둔 뒤에
            }
            return;
        }
        if (a == null || a.gone) {
            a = new Actor(s.entity());
            actors.put(s.entity(), a);
        }
        boolean fresh = a.st == null, mine = !replay && mc.player != null && s.entity() == mc.player.getId();
        if (!fresh && mine && a.guess > 0 && act != a.act && a.guess < 0.6f && s.start() <= a.guessFrom) {
            // 내가 먼저 움직였는데 서버의 옛 소식이 왔다
            a.st = new CigarPackets.StateS2C(s.entity(), s.data(), s.lit(), a.act.ordinal(), s.start(), a.st.held(), s.kit(), s.tray(), s.slot());
            return;
        }
        boolean change = fresh || act != a.act || s.start() != a.st.start() && a.guess <= 0;
        CigarPackets.StateS2C old = a.st;
        a.st = s;
        a.cig = view(s.data(), s.lit(), fresh);
        if (change && !(mine && act == a.act && a.guess > 0)) {
            double now = replay ? ticks : mc.level.getGameTime();
            a.start(act, s.start());
            if (fresh) a.t = Math.clamp((float) (now - s.start()) / 20f, 0, 60);
        }
        if (act == a.act) a.guess = 0;
        if (old != null && old.lit() && !s.lit()) a.cig.burn.glow *= 0.5f;
    }

    void ash(CigarPackets.AshS2C m) {
        Actor a = actors.get(m.entity());
        if (a == null || a.cig == null) return;
        if (m.length() > 0) dropAsh(a, m.length(), m.why());
        if (m.why() == 3) {
            a.cig.burn.douse();
            a.steam = 1;
            Vec3 p = tip(a);
            if (p != null) sounds.play("extinguish_wet", p, 0.8f, 1);
        }
    }

    /** 내 손은 기다리지 않는다: 누르자마자 움직이고, 서버의 답이 오면 맞춘다. */
    void guess(Act act, float held) {
        Minecraft mc = Minecraft.getInstance();
        Actor a = mc.player == null ? null : actors.get(mc.player.getId());
        if (a == null || a.gone || mc.level == null) return;
        a.st = new CigarPackets.StateS2C(a.entity, a.st.data(), a.st.lit(), act.ordinal(), a.st.start(), held, a.st.kit(), a.st.tray(), a.st.slot());
        a.start(act, mc.level.getGameTime());
        a.guess = 0.01f;
        a.guessFrom = mc.level.getGameTime();
    }

    /** 내 빈손이 재떨이에서 돌아오는 중. */
    boolean leaving() {
        Minecraft mc = Minecraft.getInstance();
        Actor a = mc.player == null ? null : actors.get(mc.player.getId());
        return a != null && a.leaving();
    }

    Actor mine() {
        Minecraft mc = Minecraft.getInstance();
        Actor a = mc.player == null ? null : actors.get(mc.player.getId());
        return a == null || a.gone ? null : a;
    }

    // ------------------------------------------------------------------ 시가 모습

    private CigarView view(CigarData d, boolean lit, boolean jump) {
        long key = d.seed() * 8 + d.vitola();
        CigarView v = views.get(key);
        used.put(key, clock);
        if (v == null) {
            v = new CigarView(d.v(), d.seed());
            views.put(key, v);
            jump = true;
        } else jump &= Math.abs(v.burn.front - d.front()) > 7 || lit && !v.burn.burning();     // 재떨이에서 보던 그 시가면 타던 모습 그대로
        if (jump && d.burnt() > 0) v.burn.jump(d.front(), d.front() + d.ash(), lit);
        v.everLit |= d.burnt() > 0.05f || lit;
        // 자르는 동작을 하는 동안은 손이 자를 때 잘린다
        if (d.cut() && v.cut == 0 && (jump || !cutting(d.seed()))) v.cut = d.v().cut();
        if (d.bare() && (jump || v.bandOpen < 1)) v.bandOpen = Math.max(v.bandOpen, 1.01f);
        if (d.burnt() > 0) v.wet = 9;
        return v;
    }

    private boolean cutting(long seed) {
        for (Actor a : actors.values()) if (a.act == Act.CUT && a.st.data().seed() == seed && a.t < Act.CUT_AT) return true;
        return false;
    }

    // ------------------------------------------------------------------ 사람의 눈 좌표계

    private float lagYaw, lagPitch, lastYaw = Float.NaN, lastPitch, mouthK, sway, dipV, dip;

    private void eye(Actor a, Player p, CameraRenderState cam, float partial, float dt) {
        Eye e = eyes.computeIfAbsent(a.entity, k -> new Eye());
        a.first = p == Minecraft.getInstance().getCameraEntity() && cam.isFirstPerson && !CigarClient.outsideView();
        if (a.first) {
            e.x = cam.pos.x;
            e.y = cam.pos.y;
            e.z = cam.pos.z;
            // 고개를 돌리면 손이 조금 늦게 따라온다 (입에 문 시가는 고개와 함께)
            if (Float.isNaN(lastYaw)) {
                lastYaw = cam.yRot;
                lastPitch = cam.xRot;
            }
            float k = (float) Math.exp(-dt * 11);
            lagYaw = Math.clamp((lagYaw + Mth.wrapDegrees(cam.yRot - lastYaw)) * k, -14, 14);
            lagPitch = Math.clamp((lagPitch + cam.xRot - lastPitch) * k, -10, 10);
            lastYaw = cam.yRot;
            lastPitch = cam.xRot;
            boolean mouth = a.act == Act.DRAW && a.t > 0.3f || a.act.mouth() || a.act == Act.TO_MOUTH && a.t > 0.3f || a.act == Act.FROM_MOUTH && a.t < 0.4f || a.act == Act.EXHALE && a.t < 0.1f;
            mouthK += ((mouth ? 1 : 0) - mouthK) * Math.min(1, dt * 9);
            Vec3 v = p.getDeltaMovement();
            float walk = (float) Math.min(1, Math.hypot(v.x, v.z) * 5) * (p.onGround() ? 1 : 0);
            sway += dt * (p.isSprinting() ? 9.4f : 7.2f) * walk;
            // 뛰어오르고 내려설 때 손이 눌렸다 돌아온다
            dipV += ((float) Math.clamp(-v.y * 0.05, -0.03, 0.05) - dip) * 160 * dt - dipV * 14 * dt;
            dip += dipV * dt;
            float free = 1 - mouthK;
            e.q.set(cam.orientation).rotateY((float) Math.toRadians(lagYaw * 0.22f * free)).rotateX((float) Math.toRadians(lagPitch * 0.22f * free));
            float fov = 1 / cam.projectionMatrix.m11() / 0.7002f;
            Pose c = a.act.mouth() ? a.mouth(a.gripS) : a.cigar;
            e.shift.set(c.p.x * (fov - 1) * free + (float) Math.sin(sway) * 0.006f * walk * free, (c.p.y * (fov - 1)) * (0.4f + 0.6f * free) - Math.abs((float) Math.cos(sway)) * 0.007f * walk * free + dip * free, 0);
        } else {
            Vec3 pos = p.getEyePosition(partial);
            e.x = pos.x;
            e.y = pos.y;
            e.z = pos.z;
            e.shift.set(0, 0, 0);
            float yaw = Mth.rotLerp(partial, p.yHeadRotO, p.yHeadRot), pitch = Mth.lerp(partial, p.xRotO, p.getXRot());
            float body = Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot), k = a.act.mouth() || a.act == Act.DRAW || a.act == Act.EXHALE ? 1 : 0.35f;
            a.headK += (k - a.headK) * Math.min(1, dt * 8);
            yaw = body + Mth.wrapDegrees(yaw - body) * a.headK;
            e.q.identity().rotateY((float) Math.toRadians(180 - yaw)).rotateX((float) Math.toRadians(-pitch * a.headK));
            // 네모난 머리는 눈이 아니라 목을 축으로 숙인다: 입이 머리 앞면을 따라가게
            Vector3f up = new Vector3f(0, 0.212f, 0).rotate(e.q);
            e.x += up.x;
            e.y += up.y - 0.212f;
            e.z += up.z;
        }
    }

    // ------------------------------------------------------------------ 한 프레임

    @Override
    public boolean active() {
        Minecraft mc = Minecraft.getInstance();
        world(mc.level);
        if (!actors.isEmpty() || !debris.bits.isEmpty() || !sparks.empty()) return true;
        blocks.removeIf(BlockEntity::isRemoved);
        return inView(RANGE) || lit(RANGE);
    }

    @Override
    public boolean busy() {
        return !actors.isEmpty() || !debris.bits.isEmpty() || lit(RANGE);
    }

    /** 화면에 들어올 만한 소품이 이 거리 안에 있는지. 둘레를 등지고 있으면 그리는 일 자체를 하지 않는다. */
    @Override
    public boolean inView(double range) {
        var cam = Minecraft.getInstance().gameRenderer.mainCamera();
        Vec3 c = cam.position();
        Vector3f f = new Vector3f(0, 0, -1).rotate(cam.rotation());
        for (BlockEntity b : blocks) {
            Vec3 d = Vec3.atCenterOf(b.getBlockPos()).subtract(c);
            double l = d.length();
            if (l < range && (l < 2.5 || replay || (d.x * f.x + d.y * f.y + d.z * f.z) / l > 0.42)) return true;
        }
        return false;
    }

    /** 재떨이에서 타고 있는 시가가 둘레에 있는지. */
    private boolean lit(double range) {
        Vec3 c = Minecraft.getInstance().gameRenderer.mainCamera().position();
        for (BlockEntity b : blocks) if (b instanceof AshtrayEntity t && t.getBlockPos().distToCenterSqr(c) < range * range) for (AshtrayEntity.Rest r : t.rests) if (r.lit()) return true;
        return false;
    }

    @Override
    public void fail() {
        sounds.clear();
    }

    /** 자세를 셈하고, 태우고, 소리를 내고, 연기의 발생원을 모은다. */
    void update(CameraRenderState cam, float dt) {
        Minecraft mc = Minecraft.getInstance();
        clock += dt;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        embers.clear();
        flames.clear();
        jets.clear();
        caps.clear();
        shadow.clear();
        focus = null;
        for (var it = actors.values().iterator(); it.hasNext(); ) {
            Actor a = it.next();
            Player p = who(a.entity);
            if (p == null || a.gone && !a.leaving() && a.goneT > 0.4f) {
                eyes.remove(a.entity);
                it.remove();
                continue;
            }
            if (p.position().distanceToSqr(cam.pos) > RANGE * RANGE * 1.5) continue;
            float t0 = a.t;
            a.t += dt;
            if (freezeAct != null && p == mc.player) {
                a.act = freezeAct;
                a.t = t0 = freezeT;
            }
            if (a.guess > 0) a.guess += dt;
            a.aside += (dev.newyear.countdown.client.JjanClient.glassUp(p) - a.aside) * Math.min(1, dt * 9);
            tray(a, p);
            eye(a, p, cam, partial, dt);
            burn(a, p, dt);
            a.advance(dt);
            events(a, t0);
            emit(a, p, cam, dt);
        }
        for (Player p : replay ? cast : level.players()) body(p, cam, partial, dt);
        for (BlockEntity b : blocks) if (b instanceof AshtrayEntity t && t.getBlockPos().distToCenterSqr(cam.pos) < RANGE * RANGE) tray(t, cam, dt);
        debris.tick(level, dt, this::inTray, this::landed);
        sounds.tick(actors.values(), this);
        if (!copies.isEmpty()) {
            // 사라진 조각의 그림을 놓는다 (부서진 조각들은 그림 하나를 함께 쓴다)
            Set<CigarView> held = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            for (Debris.Bit b : debris.bits) held.add(b.view);
            copies.removeIf(v -> {
                if (held.contains(v)) return false;
                fresh.remove(v);
                v.close();
                return true;
            });
        }
        sparks.tick(level, dt);
        if (views.size() > 60) {
            // 오래 보지 않은 시가는 치운다
            var old = used.entrySet().stream().filter(e -> clock - e.getValue() > 30).map(Map.Entry::getKey).toList();
            for (long k : old) {
                used.remove(k);
                CigarView v = views.remove(k);
                if (v != null && debris.bits.stream().noneMatch(b -> b.view == v)) v.close();
            }
        }
    }

    private final Sparks sparks = new Sparks();

    private Eye eyeOf(Actor a) {
        return eyes.get(a.entity);
    }

    /** 어깨 (눈 좌표). 팔은 여기서 손목까지 제 길이만큼만 뻗는다. */
    private static Vector3f shoulder(boolean left) {
        return new Vector3f(left ? -0.30f : 0.30f, -0.40f, 0.10f);
    }

    private static final float ARM = 0.90f;
    private Vec3 lean = Vec3.ZERO;
    private long leanAt;

    private float nod;

    /** 재떨이로 손을 뻗을 때 팔이 모자란 만큼 내 눈이 앞으로 숙는 거리(세계)와 시선이 따라 내려가는 각도(도). 숙이지 않으면 null. */
    double[] lean(Vec3 eye, float pitch, Quaternionf rot) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - leanAt) / 1e9f);
        leanAt = now;
        Actor a = mc.player == null ? null : actors.get(mc.player.getId());
        Vec3 to = Vec3.ZERO;
        float down = 0, k = a == null || a.st == null || CigarClient.outsideView() ? 0 : a.leaning();
        if (k > 0 && mc.level != null && mc.level.getBlockState(a.st.tray()).getBlock() instanceof CigarBlock cb && cb.kind.tray) {
            Vec3 at = origin(a.st.tray()).add(0, 0.05, 0).subtract(eye), u = Vec3.ZERO;
            double n = 0;
            // 고개를 숙이면 어깨도 함께 돌므로 몇 번 되풀이해 맞춘다
            for (int i = 0; i < 3; i++) {
                Vec3 d = at.subtract(new Vec3(shoulder(a.leftHanded()).rotate(new Quaternionf(rot).rotateX((float) -Math.toRadians(down)))));
                u = new Vec3(d.x, d.y * 0.15, d.z).normalize();
                n = 0;
                while (n < 0.95 && d.subtract(u.scale(n)).length() > ARM - 0.03) n += 0.01;
                Vec3 v = at.subtract(u.scale(n));
                down = Math.clamp((float) Math.toDegrees(Math.atan2(-v.y, Math.hypot(v.x, v.z))) - pitch - 7, 0, 30);
            }
            to = u.scale(n * k);
            var h = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, eye.add(u.scale(n * k + 0.2)), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
            if (h.getType() != net.minecraft.world.phys.HitResult.Type.MISS) to = u.scale(Math.max(0, Math.min(n * k, h.getLocation().distanceTo(eye) - 0.2)));
        }
        float e = 1 - (float) Math.exp(-dt * 20);
        lean = lean.add(to.subtract(lean).scale(e));
        nod += (down * k - nod) * e;
        if (lean.lengthSqr() < 1e-7 && nod < 0.01f) {
            lean = Vec3.ZERO;
            nod = 0;
            return null;
        }
        return new double[]{lean.x, lean.y, lean.z, nod};
    }

    /** 재떨이와 마주하는 동작이면 그 홈과 가운데를 눈 좌표로. */
    private void tray(Actor a, Player p) {
        a.traySlot = null;
        a.trayMid = null;
        if (a.act != Act.TAP_TRAY && a.act != Act.TO_TRAY && a.act != Act.FROM_TRAY && a.act != Act.STUB) return;
        Eye e = eyeOf(a);
        BlockPos q = a.st.tray();
        if (e == null || !(level.getBlockState(q).getBlock() instanceof CigarBlock cb) || !cb.kind.tray) return;
        Matrix4f m = place(q);
        Vec3 o = origin(q);
        Mesh mesh = Mesh.get(cb.kind.id);
        Quaternionf inv = new Quaternionf(e.q).conjugate();
        Vector3f mid = mesh.anchor("bowl").mulPosition(m).add((float) (o.x - e.x), (float) (o.y - e.y), (float) (o.z - e.z)).rotate(inv).sub(e.shift);
        // 숙이는 중이거나 너무 멀면 팔이 닿는 데까지만
        float far = mid.distance(shoulder(a.leftHanded())), short0 = a.first && far > ARM ? (far - ARM) / far : 0;
        a.trayMid = mid;
        Matrix4f r = resting(cb.kind, a.st.slot(), a.cig);
        // 홈에 걸친 시가에서 쥔 자리
        Matrix4f w = new Matrix4f(m).mul(r).translate(a.gripS, 0, 0);
        Vector3f gp = w.getTranslation(new Vector3f()).add((float) (o.x - e.x), (float) (o.y - e.y), (float) (o.z - e.z)).rotate(inv).sub(e.shift);
        Pose s = new Pose();
        s.p.set(gp);
        if (short0 > 0) {
            Vector3f back = shoulder(a.leftHanded()).sub(mid).mul(short0);
            s.p.add(back);
            mid.add(back);
        }
        w.getNormalizedRotation(s.q).premul(inv);
        a.traySlot = s;
    }

    private static final int BURNDT = 20;

    private void burn(Actor a, Player p, float dt) {
        CigarView c = a.cig;
        CigarData d = a.st.data();
        used.put(d.seed() * 8 + d.vitola(), clock);
        float torch = a.torching();
        if (torch > 0.05f) {
            c.everLit = true;
            c.burn.torch(dt, (float) Math.PI * 1.5f - a.spin, a.torchKind() ? 0.7f : 1.0f, torch);
        }
        // 불에서 보는 위쪽: 시가 단면에서 하늘 쪽
        Vector3f up = new Matrix4f(c.at).invert().transformDirection(new Vector3f(0, 1, 0));
        float ang = (float) Math.atan2(up.z, up.y);
        Vec3 v = p.getDeltaMovement();
        float wind = (float) Math.min(1.5, v.length() * 2.5 + (sim0 == null ? 0 : Math.hypot(sim0.wind[0], sim0.wind[2]) * 0.4));
        boolean lit = a.st.lit() || a.act == Act.LIGHT && a.t > Act.FLAME_AT_FOOT + 1.5f;
        c.burn.advance(dt, Math.max(a.drawing, a.blowEmber * 0.7f), ang, ang + 1.57f, wind, d.front(), lit);
        if (!lit && a.act != Act.LIGHT) c.burn.smoke *= (float) Math.exp(-dt * 0.35);
        c.crack = Math.clamp(d.ash() / (24 * c.v.cohesion), 0, 1);
        a.steam = Math.max(0, a.steam - dt * 0.7f);
    }

    /** 시가의 세계 자리를 정하고, 연기·입김·불꽃·그림자 캡슐을 모은다. */
    private void emit(Actor a, Player p, CameraRenderState cam, float dt) {
        Eye e = eyeOf(a);
        CigarView c = a.cig;
        Vec3 at = e.world(a.cigar.p);
        c.x = at.x;
        c.y = at.y;
        c.z = at.z;
        c.at.rotation(new Quaternionf(e.q).mul(a.cigar.q)).rotateX(a.spin).scale(MM).translate(-a.gripS, 0, 0);
        c.bandOpen = Math.max(c.bandOpen, a.bandOpen);
        double dist = at.distanceTo(cam.pos);
        if (a.first) focus = at;
        int gid = a.entity * 8;
        if (a.cigarShown && !a.gone) {
            ember(a.entity, c, p, dist, dt, a.drawing);
            Vec3 h = c3(c, 0), f = c3(c, c.burn.end);
            shadow.add(new ObjRender.Cap(h.x, h.y, h.z, f.x, f.y, f.z, c.v.diameter * 0.5f * MM, gid + 1));
            cap(a.entity * 100L + 50, h, f, c.v.diameter * 0.5f * MM, dt, false);
        }
        if (a.steam > 0) jets.add(new Jet(a.entity * 16L + 9, c3(c, c.burn.end), new Vec3(0, 1, 0), Vec3.ZERO, a.steam * 0.5f, dist));
        if (a.breath > 0) {
            // 시가를 문 채면 입꼬리로 내뿜는다
            boolean m = a.act.mouth();
            Vector3f lips = new Vector3f(m ? -0.035f : 0, a.first ? -0.108f : -0.118f, a.first ? -0.105f : -0.27f), dir = new Vector3f(m ? -0.42f : 0.02f, a.first ? 0.20f : -0.08f, -1).normalize().rotate(e.q);
            jets.add(new Jet(a.entity * 16L, e.world(lips), new Vec3(dir), p.getDeltaMovement().scale(20), a.breath * c.v.smoke, dist));
        }
        if (a.lighterShown && a.act == Act.LIGHT) {
            // 불이 꺼진 심지에서 오르는 한 가닥
            if (a.flame > 0) a.wick = 1;
            else if (a.wick > 0 && !a.torchKind()) {
                a.wick -= dt * 1.1f;
                Vec3 k = e.world(Mesh.get("flip_lighter").anchor("flame").mul(MM).rotate(a.lighter.q).add(a.lighter.p));
                dust.add(new double[]{k.x, k.y, k.z, dt * 0.5, 0.35 * Math.max(0, a.wick)});
            }
        }
        if (a.lighterShown && a.flame > 0) {
            Mesh mesh = Mesh.get(a.torchKind() ? "torch_lighter" : "flip_lighter");
            Vector3f n = mesh.anchor("flame").mul(MM).rotate(a.lighter.q).add(a.lighter.p);
            flames.add(new Flame(e.world(n), a.flame, a.torchKind(), 1 + 0.10f * Pose.noise(clock * 11, a.entity) + 0.06f * Pose.noise(clock * 23, a.entity + 9)));
        }
    }

    static Vec3 c3(CigarView c, float s) {
        Vector3f v = c.point(s, new Vector3f());
        return new Vec3(c.x + v.x, c.y + v.y, c.z + v.z);
    }

    Vec3 tip(Actor a) {
        return a.cig == null ? null : c3(a.cig, a.cig.burn.end);
    }

    Vec3 at(Actor a, Pose p) {
        Eye e = eyeOf(a);
        return e == null ? null : e.world(p.p);
    }

    /** 자세 p 의 제 좌표 방향을 세계로. */
    Vec3 dir(Actor a, Pose p, float x, float y, float z) {
        return new Vec3(new Vector3f(x, y, z).rotate(p.q).rotate(eyeOf(a).q));
    }

    Vec3 lips(Actor a) {
        Eye e = eyeOf(a);
        return e == null ? null : e.world(new Vector3f(0, -0.11f, -0.1f));
    }

    /** 점검용: 지금 연기를 내는 시가들. */
    String embers() {
        StringBuilder b = new StringBuilder("blocks " + blocks.size() + " views " + views.size());
        for (CigarView v : views.values()) b.append(String.format(" | view front %.1f end %.1f smoke %.2f glow %.2f", v.burn.front, v.burn.end, v.burn.smoke, v.burn.glow));
        for (Ember e : embers) b.append(" | ").append(e).append(" slot ").append(emitterOf.get(e.key * 8));
        return b.toString();
    }

    private void ember(long key, CigarView c, Player p, double dist, float dt, float draw) {
        if (c.burn.smoke < 0.15f && c.burn.glow < 0.02f) return;
        // 연기는 재 끝이 아니라 불붙은 둘레에서 새어 나온다
        Vec3 at = c3(c, Math.min(c.burn.front + 2, c.burn.end));
        double[] o = last.get(key + (1L << 40));
        Vec3 v = o == null || dt <= 0 ? Vec3.ZERO : new Vec3((at.x - o[0]) / dt, (at.y - o[1]) / dt, (at.z - o[2]) / dt);
        if (v.length() > 9) v = Vec3.ZERO;
        last.put(key + (1L << 40), new double[]{at.x, at.y, at.z, clock});
        Vector3f u = c.at.transformDirection(new Vector3f(0, 1, 0)).normalize(), w = c.at.transformDirection(new Vector3f(0, 0, 1)).normalize();
        float s = Math.min(3.2f, c.burn.smoke / 8) * c.v.smoke * (1 - 0.82f * draw);
        embers.add(new Ember(key, at, v, u, w, c.v.radius(c.burn.front) * MM * 0.55f, s, c.burn.glow, dist));
    }

    /** 연기를 밀어내는 캡슐. 앞 프레임의 자리에서 속도를 얻는다. */
    private void cap(long key, Vec3 a, Vec3 b, float r, float dt, boolean solid) {
        double mx = (a.x + b.x) / 2, my = (a.y + b.y) / 2, mz = (a.z + b.z) / 2;
        double[] o = last.put(key, new double[]{mx, my, mz, clock});
        SmokeSim.Capsule c = new SmokeSim.Capsule();
        c.ax = a.x;
        c.ay = a.y;
        c.az = a.z;
        c.bx = b.x;
        c.by = b.y;
        c.bz = b.z;
        c.r = r;
        c.solid = solid;
        if (o != null && dt > 0 && clock - o[3] < 0.2f) {
            c.vx = (float) Math.clamp((mx - o[0]) / dt, -8, 8);
            c.vy = (float) Math.clamp((my - o[1]) / dt, -8, 8);
            c.vz = (float) Math.clamp((mz - o[2]) / dt, -8, 8);
        }
        caps.add(c);
    }

    /** 사람의 몸: 지나가면 연기가 갈라지고 뒤로 끌린다. */
    private void body(Player p, CameraRenderState cam, float partial, float dt) {
        if (p.isSpectator() || p.position().distanceToSqr(cam.pos) > 81) return;
        Vec3 f = p.getPosition(partial);
        boolean me = p == Minecraft.getInstance().getCameraEntity() && cam.isFirstPerson;
        double h = p.getBbHeight();
        if (h < 0.7) return;
        cap(p.getId() * 100L + 90, f.add(0, 0.2, 0), f.add(0, me ? h * 0.60 : h * 0.68, 0), 0.17f, dt, false);
        if (!me) cap(p.getId() * 100L + 91, f.add(0, h * 0.86, 0), f.add(0, h * 0.90, 0), 0.19f, dt, false);
        if (!me && !actors.containsKey(p.getId())) {
            // 피우지 않는 사람의 팔: 휘두르면 연기가 밀린다
            float yaw = Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot), sw = p.getSwingAnimation(partial);
            double s = Math.sin(Math.toRadians(yaw)), c = Math.cos(Math.toRadians(yaw)), out = sw > 0 ? 0.55 * Math.sin(Math.sqrt(sw) * Math.PI) : 0.08;
            Vec3 sh = f.add(-c * 0.33, h * 0.72, -s * 0.33), hd = sh.add(-s * out, -0.55 + out * 0.8, c * out);
            cap(p.getId() * 100L + 92, sh, hd, 0.10f, dt, false);
        }
    }

    // ------------------------------------------------------------------ 동작에 맞춘 소리와 조각

    private static boolean at(Actor a, float t0, float when) {
        return t0 < when && a.t >= when;
    }

    private void events(Actor a, float t0) {
        Vec3 c = at(a, a.cigar), l = at(a, a.lighter), k = at(a, a.cutter), b = at(a, a.box);
        if (c == null) return;
        Vec3 tip = tip(a);
        switch (a.act) {
            case EQUIP, STOW -> {
                if (at(a, t0, 0.05f)) sounds.play("cloth_move", c, 0.35f, 1);
            }
            case TAKE -> {
                if (at(a, t0, 0.05f)) sounds.play("cloth_move", b, 0.5f, 1);
                if (at(a, t0, 0.85f)) sounds.play("case_open", b, 0.8f, 1);
                if (at(a, t0, Act.TAKE_OUT)) sounds.play("cigar_take", b, 0.8f, 1);
                if (at(a, t0, 3.6f)) sounds.play("case_close", b, 0.7f, 1);
            }
            case TWIRL -> {
                if (at(a, t0, 0.5f)) sounds.play("cigar_roll", c, 0.7f, 1);
            }
            case INSPECT -> {
                if (at(a, t0, 0.65f) || at(a, t0, 2.0f)) sounds.play("cigar_roll", c, 0.6f, 1);
            }
            case CUT -> {
                if (at(a, t0, 0.15f)) sounds.play("cloth_move", k, 0.4f, 1.1f);
                if (at(a, t0, 0.55f)) sounds.play("cutter_open", k, 0.7f, 1);
                if (at(a, t0, Act.CUT_AT - 0.12f)) sounds.play("cut", k, 0.9f, 1);
                if (at(a, t0, Act.CUT_AT)) cap(a);
            }
            case LIGHT -> {
                boolean torch = a.torchKind();
                if (at(a, t0, 0.1f)) sounds.play("cloth_move", l, 0.4f, 0.95f);
                if (torch) {
                    if (at(a, t0, 1.02f)) sounds.play("torch_ignite", l, 0.8f, 1);
                    if (at(a, t0, Act.FLAME_OFF - 0.08f)) sounds.play("torch_off", l, 0.7f, 1);
                } else {
                    if (at(a, t0, 0.72f)) sounds.play("lighter_open", l, 0.8f, 1);
                    if (at(a, t0, 1.05f)) sounds.play("lighter_strike", l, 0.8f, 1);
                    // 부싯돌: 바퀴가 긁는 동안 두 번 튄다
                    if (at(a, t0, 1.09f) || at(a, t0, Act.FLAME_ON - 0.02f)) {
                        Mesh m = Mesh.get("flip_lighter");
                        Vec3 f = eyeOf(a).world(m.anchor("flame").mul(MM).rotate(a.lighter.q).add(a.lighter.p));
                        sparks.burst(f.add(0, -0.006, 0), dir(a, a.lighter, 0.35f, 1, 0.1f), 13, 1.5f, 0.42f, 1180, 5.5f, 0.0011f);
                    }
                    if (at(a, t0, Act.FLAME_ON)) {
                        sounds.play("lighter_ignite", l, 0.7f, 1);
                    }
                    if (at(a, t0, Act.FLAME_OFF + 0.05f)) sounds.play("lighter_close", l, 0.9f, 1);
                }
            }
            case CHECK -> {
                if (at(a, t0, 0.45f)) sounds.play("exhale_short", lips(a), 0.5f, 1.1f);
            }
            case DRAW -> {
                if (at(a, t0, 0.02f)) sounds.play("cloth_move", c, 0.22f, 1);
                if (at(a, t0, Act.LIPS + 0.05f)) sounds.play("inhale", lips(a), 0.55f, 1);
            }
            case MOUTH_DRAW -> {
                if (at(a, t0, 0.05f)) sounds.play("inhale", lips(a), 0.5f, 1.04f);
            }
            case EXHALE -> {
                if (at(a, t0, 0.02f) && a.st.held() > 0.1f) sounds.play("lip_part", lips(a), 0.45f, 1);
                if (at(a, t0, 0.40f)) sounds.play(a.st.held() > 1 ? "exhale" : "exhale_short", lips(a), 0.6f, 1);
            }
            case MOUTH_EXHALE -> {
                if (at(a, t0, 0.13f)) sounds.play(a.st.held() > 1 ? "exhale" : "exhale_short", lips(a), 0.5f, 1.05f);
            }
            case FROM_MOUTH -> {
                if (at(a, t0, 0.38f)) sounds.play("lip_part", lips(a), 0.45f, 1);
            }
            case TAP -> {
                if (at(a, t0, Act.TAP_HIT) && a.cig.burn.glow > 0.05f) crumbs(a, 3);
                if (at(a, t0, Act.TAP_HIT) || at(a, t0, Act.TAP_HIT + 0.24f)) sounds.play("ash_tap", tip, 0.6f, 1);
            }
            case TAP_TRAY -> {
                if (at(a, t0, Act.TRAY_HIT) || at(a, t0, Act.TRAY_HIT + 0.26f)) sounds.play("ash_tap", tip, 0.7f, 0.95f);
            }
            case BAND -> {
                if (at(a, t0, Act.BAND_OFF - 0.43f)) sounds.play("band_tear", c, 0.8f, 1);
                if (at(a, t0, Act.BAND_OFF + 0.2f)) band(a);
            }
            case TO_TRAY -> {
                if (at(a, t0, Act.SET_DOWN - 0.02f)) sounds.play("put_down", c, 0.7f, 1);
            }
            case FROM_TRAY -> {
                if (at(a, t0, Act.PICK)) sounds.play("cigar_take", c, 0.35f, 1.1f);
            }
            case STUB -> {
                if (a.t > Act.STUB_AT && a.t < 2.2f && a.cig.burn.glow > 0.03f && Math.random() < 0.16) crumbs(a, 2);
                if (at(a, t0, Act.STUB_AT - 0.05f)) sounds.play("stub_out", tip, 0.9f, 1);
            }
            case THROW -> {
                if (at(a, t0, Act.THROW_AT)) thrown(a);
            }
            default -> {}
        }
    }

    /** 불씨에서 떨어지는 타는 부스러기. */
    private void crumbs(Actor a, int n) {
        Vec3 p = c3(a.cig, a.cig.burn.front + 1);
        sparks.burst(p, new Vec3(0, -0.3, 0), n, 0.5f, 0.28f, 900, 1.6f, 0.0016f);
    }

    private Quaternionf worldQ(Actor a, Quaternionf q) {
        return new Quaternionf(eyeOf(a).q).mul(q);
    }

    private void cap(Actor a) {
        CigarView v = a.cig;
        if (v.cut > 0) return;
        CigarView piece = v.copy();
        Quaternionf q = worldQ(a, a.cigar.q).rotateX(a.spin);
        Vec3 at = c3(v, v.v.cut() * 0.5f), x = new Vec3(new Vector3f(-1, 0, 0).rotate(q));
        v.cut = v.v.cut();
        piece(piece);
        debris.add(Debris.CAP, piece, 0, v.v.cut(), at, q, x.scale(0.35).add(0, 0.15, 0));
        sounds.later("cap_drop", at, 0.5f, 0.42f);
    }

    private void band(Actor a) {
        Eye e = eyeOf(a);
        CigarView piece = a.cig.copy();
        piece(piece);
        a.cig.bandOpen = 1.01f;
        debris.add(Debris.BAND, piece, 0, 10, e.world(a.left.at.p).add(new Vec3(new Vector3f(0.02f, 0.03f, -0.12f).rotate(e.q))), worldQ(a, a.cigar.q), new Vec3(0, -0.1, 0));
    }

    private void thrown(Actor a) {
        CigarView v = a.cig, piece = v.copy();
        piece(piece);
        Quaternionf q = worldQ(a, a.cigar.q);
        Vec3 d = new Vec3(new Vector3f(-0.05f, 0.18f, -1).rotate(eyeOf(a).q));
        Debris.Bit b = debris.add(Debris.BUTT, piece, Math.max(0, v.cut), v.burn.end, c3(v, v.burn.end * 0.5f), q, d.scale(4.2));
        b.w.set(4, 9, 3);
    }

    /** 방금 만든 조각: 다음 그리기에서 그림을 올린다. */
    private final List<CigarView> fresh = new ArrayList<>();
    /** 떨어진 조각들의 그림 모두 (다 쓰면 놓아 준다). */
    private final List<CigarView> copies = new ArrayList<>();

    private void piece(CigarView v) {
        fresh.add(v);
        copies.add(v);
    }

    private void dropAsh(Actor a, float mm, int why) {
        CigarView v = a.cig;
        float end = v.burn.end, to = Math.max(v.burn.front, end - mm);
        if (end - to < 0.3f) return;
        if (eyeOf(a) == null) {
            // 멀어서 자세를 셈하지 않는 사람: 조각 없이 짧아지기만 한다
            v.burn.drop(to);
            return;
        }
        CigarView piece = v.copy();
        piece(piece);
        Quaternionf q = worldQ(a, a.cigar.q).rotateX(a.spin);
        Vec3 at = c3(v, (to + end) * 0.5f);
        v.burn.drop(to);
        Vec3 vel = who(a.entity) != null ? who(a.entity).getDeltaMovement().scale(20) : Vec3.ZERO;
        Debris.Bit b = debris.add(Debris.ASH, piece, to, end, at, q, vel.add(0, why == 0 ? 0 : -0.5, 0));
        b.w.mul(why == 0 ? 0.5f : 1);
        sounds.play("ash_break", at, 0.6f, 1);
        if (v.burn.glow > 0.05f && why != 3) crumbs(a, 2);
        // 떨어질 때 고운 재가 조금 흩날린다
        dust.add(new double[]{at.x, at.y, at.z, 0.25, 0.10 + mm * 0.006});
    }

    /** 재 먼지: x, y, z, 남은 시간, 양. */
    private final List<double[]> dust = new ArrayList<>();

    private boolean inTray(Debris.Bit b) {
        for (BlockEntity e : blocks) if (e instanceof AshtrayEntity t && t.getBlockPos().distToCenterSqr(b.x, b.y, b.z) < 0.6) return true;
        return false;
    }

    private void landed(Debris.Bit b, float v) {
        if (v < 0.25f || b.bounces > 3) return;
        Vec3 p = new Vec3(b.x, b.y, b.z);
        if (b.kind == Debris.ASH) {
            if (b.bounces > 1) return;
            sounds.play(inTray(b) ? "ash_land" : "ash_floor", p, Math.min(0.7f, 0.25f + v * 0.12f), 1);
            dust.add(new double[]{b.x, b.y + 0.01, b.z, 0.22, 0.12 + 0.02 * (b.b - b.a)});
        } else if (b.kind == Debris.BUTT) {
            sounds.play("put_down", p, 0.4f, 1.1f);
            // 타던 꽁초가 바닥에 부딪히며 불티를 튀긴다
            if (b.view.burn.glow > 0.05f && b.bounces < 3) sparks.burst(p, new Vec3(0, 1, 0), 14, 1.1f, 0.8f, 950, 2.2f, 0.0018f);
        }
    }

    // ------------------------------------------------------------------ 재떨이와 상자

    static Vec3 origin(BlockPos p) {
        var l = Minecraft.getInstance().level;
        double[] s = CigarBlock.shift(l, p);
        return new Vec3(p.getX() + 0.5 + s[0], p.getY() + CigarBlock.drop(l, p), p.getZ() + 0.5 + s[1]);
    }

    /** 모델 좌표(mm, 앞 = +z) → 세계 방향·배율. */
    static Matrix4f place(BlockPos p) {
        Direction f = Minecraft.getInstance().level.getBlockState(p).getValueOrElse(CigarBlock.FACING, Direction.NORTH);
        return new Matrix4f().rotateY((float) Math.atan2(f.getStepX(), f.getStepZ())).scale(MM);
    }

    /** 홈에 걸친 시가: 홈 좌표(모델 mm)에서 시가 좌표(mm)로. 불 끝이 그릇 안쪽으로 나온다. */
    static Matrix4f resting(CigarBlock.Kind k, int slot, CigarView c) {
        Mesh m = Mesh.get(k.id);
        Mesh.Anchor a = m.anchors.get("rest" + slot);
        if (a == null) a = m.anchors.get("rest0");
        if (a == null) a = m.anchors.get("bowl");
        Vector3f d = new Vector3f(a.dir()).normalize();
        float over = Math.min(30, c.burn.front * 0.4f), s = Math.max(20, c.burn.front - over);
        float r = c.v.radius(s);
        return new Matrix4f().translate(a.pos().x, a.pos().y + r, a.pos().z).rotateY((float) Math.atan2(-d.z, d.x)).rotateZ(-0.05f).translate(-s, 0, 0);
    }

    private static CigarBlock.Kind kind(BlockEntity b) {
        return ((CigarBlock) b.getBlockState().getBlock()).kind;
    }

    private void tray(AshtrayEntity t, CameraRenderState cam, float dt) {
        BlockPos q = t.getBlockPos();
        double dist = Math.sqrt(q.distToCenterSqr(cam.pos));
        for (AshtrayEntity.Rest r : t.rests) {
            CigarView c = view(r.data(), r.lit(), false);
            // 놓은 사람의 손이 아직 옮기는 중이면 그쪽이 그린다
            if (held(r.data().seed())) continue;
            if (c.burn.end - c.burn.front > r.data().ash() + 3) c.burn.drop(c.burn.front + r.data().ash());
            c.burn.advance(dt, 0, 0, 1.57f, 0.1f, r.data().front(), r.lit());
            if (!r.lit()) c.burn.smoke *= (float) Math.exp(-dt * 0.35);
            Vec3 o = origin(q);
            Matrix4f m = place(q).mul(resting(kind(t), r.slot(), c)).rotateX((r.data().seed() & 255) * 0.0246f);
            c.x = o.x;
            c.y = o.y;
            c.z = o.z;
            c.at.set(m);
            ember(q.asLong() * 31 + r.slot(), c, null, dist, dt, 0);
        }
    }

    private boolean held(long seed) {
        for (Actor a : actors.values()) if (!a.gone && a.cigarShown && a.st.data().seed() == seed) return true;
        return false;
    }

    // ------------------------------------------------------------------ 연기

    private SmokeSim sim0;
    private final Map<Long, Integer> emitterOf = new HashMap<>();

    @Override
    public boolean smoking() {
        return !embers.isEmpty() || !jets.isEmpty() || !flames.isEmpty() || !dust.isEmpty();
    }

    @Override
    public SmokeSim.StepInput input(SmokeSim sim, CameraRenderState cam, float dt) {
        sim0 = sim;
        update(cam, dt);
        embers.sort(Comparator.comparingDouble(Ember::d));
        jets.sort(Comparator.comparingDouble(Jet::d));
        wind(sim, dt);
        // 막(리본)을 뿜는 고리를 가까운 순서로 나눠 준다. 입김은 네 겹
        Map<Long, Ember> tips = new java.util.LinkedHashMap<>();
        for (Ember e : embers) if (tips.size() < (jets.isEmpty() ? 10 : 7)) tips.put(e.key * 8, e);
        Set<Long> want = new java.util.LinkedHashSet<>(tips.keySet());
        for (Jet j : jets) for (int i = 1; i <= 4 && want.size() < SmokeSim.EMITTERS; i++) want.add(-(j.key * 8 + i) - 1);
        emitterOf.keySet().retainAll(want);
        for (long k : want) if (!emitterOf.containsKey(k)) for (int i = 0; i < SmokeSim.EMITTERS; i++) if (!emitterOf.containsValue(i)) {
            emitterOf.put(k, i);
            sim.emitters[i].reset = true;
            break;
        }
        for (int i = dust.size() - 1; i >= 0; i--) if ((dust.get(i)[3] -= dt) < 0) dust.remove(i);
        Vec3 look = new Vec3(new Vector3f(0, 0, -1).rotate(cam.orientation));
        Vec3 near = embers.isEmpty() ? focus == null ? cam.pos.add(look.scale(0.6)) : focus : embers.getFirst().p;
        Vec3 mouth = jets.isEmpty() ? cam.pos.add(look.scale(0.9)) : jets.getFirst().p.add(jets.getFirst().dir.scale(0.9));
        Vec3 pcam = camLast == null || camLast.distanceTo(cam.pos) > 3 ? cam.pos : camLast;
        camLast = cam.pos;
        return new SmokeSim.StepInput() {
            @Override
            void at(float f) {
                sources.clear();
                capsules.clear();
                capsules.addAll(caps);
                Vec3 c = pcam.lerp(cam.pos, f);
                roomX = c.x;
                roomY = c.y;
                roomZ = c.z;
                faceX = mouth.x;
                faceY = mouth.y;
                faceZ = mouth.z;
                tipX = near.x;
                tipY = near.y;
                tipZ = near.z;
                for (SmokeSim.Emitter q : sim.emitters) q.on = false;
                double back = (1 - f) * dt;
                for (Ember m : embers) {
                    Vec3 p = m.p.subtract(m.v.scale(back));
                    float rate = 0.0105f * m.smoke * 0.75f;
                    Integer slot = emitterOf.get(m.key * 8);
                    if (slot != null) {
                        SmokeSim.Emitter q = sim.emitters[slot];
                        q.on = m.smoke > 0.03f;
                        q.turbulent = false;
                        q.x = p.x;
                        q.y = p.y;
                        q.z = p.z;
                        q.r = m.r;
                        q.ux = m.u.x;
                        q.uy = m.u.y;
                        q.uz = m.u.z;
                        q.wx = m.w.x;
                        q.wy = m.w.y;
                        q.wz = m.w.z;
                        q.vx = (float) m.v.x * 0.3f;
                        q.vy = (float) m.v.y * 0.3f;
                        q.vz = (float) m.v.z * 0.3f;
                        q.rise = 0.25f;
                        q.rate = rate;
                    }
                    if (sources.size() > 12) continue;
                    SmokeSim.Source s = new SmokeSim.Source();
                    s.ax = s.bx = p.x;
                    s.ay = s.by = p.y;
                    s.az = s.bz = p.z;
                    s.r = 0.018f;
                    s.heat = 260 + 520 * Math.min(1, m.glow * 1.6f);
                    s.side = rate * (slot == null ? 0.6f : 0.006f);
                    sources.add(s);
                }
                for (Flame m : flames) {
                    SmokeSim.Source s = new SmokeSim.Source();
                    s.ax = s.bx = m.p.x;
                    s.ay = m.p.y;
                    s.by = m.p.y + 0.03;
                    s.az = s.bz = m.p.z;
                    s.r = 0.012f;
                    s.heat = m.torch ? 1700 : 1100;
                    if (m.torch) {
                        s.vy = 2;
                        s.grip = 20;
                    }
                    sources.add(s);
                }
                double time = sim.simTime;
                for (Jet j : jets) jet(sim, this, j, time);
                for (double[] d : dust) {
                    if (sources.size() > 14) break;
                    SmokeSim.Source s = new SmokeSim.Source();
                    s.ax = s.bx = d[0];
                    s.ay = s.by = d[1];
                    s.az = s.bz = d[2];
                    s.r = 0.016f;
                    s.side = (float) (d[4] * 0.05);
                    sources.add(s);
                }
            }
        };
    }

    private Vec3 camLast;

    private void jet(SmokeSim sim, SmokeSim.StepInput in, Jet j, double t) {
        if (j.key % 16 == 9) {
            // 물에 꺼지며 오르는 김
            SmokeSim.Source s = new SmokeSim.Source();
            s.ax = s.bx = j.p.x;
            s.ay = s.by = j.p.y;
            s.az = s.bz = j.p.z;
            s.r = 0.02f;
            s.heat = 700;
            s.steam = 0.05f * j.amount;
            in.sources.add(s);
            return;
        }
        Vec3 b = j.dir, u = b.cross(new Vec3(0, 1, 0));
        u = u.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : u.normalize();
        Vec3 w = b.cross(u);
        // 낮은 단계의 성긴 막은 고리 무늬로 보이므로 입김은 격자에만 싣는다
        float sp = 0.9f + 1.9f * j.amount, amt = 0.27f * j.amount, sheet = sim.tier < 2 ? 0 : 0.22f;
        double yaw = 0.14 * Math.sin(t * 27 + j.key) + 0.10 * Math.sin(t * 61 + 1), pit = 0.13 * Math.sin(t * 33 + 2) + 0.09 * Math.sin(t * 71 + j.key);
        Vec3 v = b.add(u.scale(yaw)).add(w.scale(pit)).scale(sp).add(j.body.scale(0.8));
        for (int i = 1; i <= 4; i++) {
            Integer slot = emitterOf.get(-(j.key * 8 + i) - 1);
            if (slot == null || sheet <= 0) continue;
            SmokeSim.Emitter q = sim.emitters[slot];
            q.on = true;
            q.turbulent = true;
            q.x = j.p.x + b.x * 0.05;
            q.y = j.p.y + b.y * 0.05;
            q.z = j.p.z + b.z * 0.05;
            q.r = 0.0085f * i;
            q.ux = (float) u.x;
            q.uy = (float) u.y;
            q.uz = (float) u.z;
            q.wx = (float) w.x;
            q.wy = (float) w.y;
            q.wz = (float) w.z;
            q.vx = (float) v.x;
            q.vy = (float) v.y;
            q.vz = (float) v.z;
            q.rise = 0;
            q.rate = amt * sheet * i / 10;
        }
        SmokeSim.Source s = new SmokeSim.Source();
        s.ax = j.p.x;
        s.ay = j.p.y;
        s.az = j.p.z;
        s.bx = s.ax + b.x * 0.05;
        s.by = s.ay + b.y * 0.05;
        s.bz = s.az + b.z * 0.05;
        s.r = 0.035f;
        s.vx = (float) v.x;
        s.vy = (float) v.y;
        s.vz = (float) v.z;
        s.grip = 60;
        s.heat = 26;
        s.exhaled = amt * (1 - sheet);
        s.pulse = 0.25f;
        in.sources.add(s);
    }

    /** 바깥바람: 느리게 바뀌는 방향과 돌풍. 실내에서는 벽 지도가 막는다. */
    private void wind(SmokeSim sim, float dt) {
        double t = clock;
        float gust = 0.45f + 0.35f * Pose.noise(t * 0.13, 5) + 0.2f * Pose.noise(t * 0.7, 6), storm = level.getRainLevel(1) * 1.3f + level.getThunderLevel(1) * 1.5f;
        double a = 0.9 + 0.9 * Pose.noise(t * 0.02, 7);
        float[] show = dev.newyear.countdown.client.fireworks.FireworksClient.wind();
        float k = 0.55f * gust * (1 + storm);
        sim.wind[0] += ((float) Math.cos(a) * k + show[0] * 0.25f - sim.wind[0]) * Math.min(1, dt * 0.8f);
        sim.wind[1] = 0.05f * Pose.noise(t * 0.5, 8);
        sim.wind[2] += ((float) Math.sin(a) * k + show[1] * 0.25f - sim.wind[2]) * Math.min(1, dt * 0.8f);
    }

    @Override
    public void nearLights(List<SmokeLights.Light> out) {
        for (Flame f : flames) {
            if (f.torch) out.add(new SmokeLights.Light(f.p.x, f.p.y + 0.02, f.p.z, 0.22f, 0.42f, 1.1f, 0.02f, 2));
            else out.add(new SmokeLights.Light(f.p.x, f.p.y + 0.022, f.p.z, 7f * f.size * f.flick, 3.6f * f.size * f.flick, 1.2f * f.size * f.flick, 0.022f, 3));
        }
        for (Ember e : embers) {
            if (out.size() >= 4) break;
            float g = (0.03f + e.glow * (0.4f + 0.6f * e.glow)) * 0.42f;
            out.add(new SmokeLights.Light(e.p.x, e.p.y, e.p.z, g, g * 0.25f, g * 0.035f, 0.016f, 1));
        }
    }

    @Override
    public Vec3 focus(CameraRenderState cam) {
        return focus != null ? focus : cam.pos.add(new Vec3(new Vector3f(0, 0, -0.5f).rotate(cam.orientation)));
    }

    // ------------------------------------------------------------------ 그리기

    @Override
    public void objects(ObjRender o, CommandEncoder enc, CameraRenderState cam, float dt) {
        double cx = cam.pos.x, cy = cam.pos.y, cz = cam.pos.z;
        for (CigarView v : fresh) v.upload(enc);
        fresh.clear();
        Set<CigarView> up = new HashSet<>();
        for (Actor a : actors.values()) {
            Eye e = eyeOf(a);
            if (e == null || a.cig == null) continue;
            double dist = new Vec3(a.cig.x, a.cig.y, a.cig.z).distanceTo(cam.pos);
            int gid = a.entity * 8;
            if (a.cigarShown) {
                if (up.add(a.cig)) a.cig.upload(enc);
                a.cig.draw(o, cx, cy, cz, dist < 1.5 ? 220 : dist < 6 ? 90 : 40, dist < 1.5 ? 80 : dist < 6 ? 40 : 18, gid + 1);
            }
            if (a.lighterShown) lighter(o, a, e, cam, gid + 4);
            if (a.cutterShown) cutter(o, a, e, cam, gid + 5);
            if (a.boxShown || a.topShown) box(o, enc, a, e, cam, gid + 6);
            if (a.first && Minecraft.getInstance().getCameraEntity() instanceof AbstractClientPlayer p) {
                Skins.Look look = Skins.of(p);
                if (a.right.shown) arm(o, enc, e, a.right, false, look, cam, gid + 2, a.entity, dt);
                if (a.left.shown) arm(o, enc, e, a.left, true, look, cam, gid + 3, a.entity, dt);
            }
        }
        for (BlockEntity b : blocks) {
            double d = b.getBlockPos().distToCenterSqr(cam.pos);
            if (d > RANGE * RANGE || b.isRemoved() || !(b.getBlockState().getBlock() instanceof CigarBlock)) continue;
            if (b instanceof AshtrayEntity t) tray(o, enc, t, cam, Math.sqrt(d), up);
            else if (b instanceof CigarRackEntity r) rack(o, enc, r, cam, Math.sqrt(d), up);
        }
        debris.draw(o, cx, cy, cz);
        sparks.draw(o, enc, cam.pos);
        o.feet.sort(Comparator.comparingDouble(f -> f[0] * f[0] + f[1] * f[1] + f[2] * f[2]));
        shadow.sort(Comparator.comparingDouble(c -> sq(c.ax() - cx) + sq(c.ay() - cy) + sq(c.az() - cz)));
        o.caps.addAll(shadow.subList(0, Math.min(64, shadow.size())));
    }

    private static double sq(double v) {
        return v * v;
    }

    private static void model(ObjRender.Item it, Eye e, Pose p, CameraRenderState cam) {
        Vec3 w = e.world(p.p);
        it.model.translation((float) (w.x - cam.pos.x), (float) (w.y - cam.pos.y), (float) (w.z - cam.pos.z)).rotate(e.q).rotate(p.q);
    }

    private ObjRender.Item part(ObjRender o, Mesh m, String part, Eye e, Pose p, CameraRenderState cam, int group) {
        ObjRender.Item it = o.prop(m, part);
        model(it, e, p, cam);
        it.model.scale(MM);
        it.set(8, group, 0, 0, 0);
        return it;
    }

    private static void hinge(ObjRender.Item it, Mesh.Part p, float ang) {
        it.model.translate(p.pivot()).rotate(ang, p.axis().x, p.axis().y, p.axis().z).translate(-p.pivot().x, -p.pivot().y, -p.pivot().z);
    }

    private void lighter(ObjRender o, Actor a, Eye e, CameraRenderState cam, int group) {
        boolean torch = a.torchKind();
        Mesh m = Mesh.get(torch ? "torch_lighter" : "flip_lighter");
        for (var en : m.parts.entrySet()) {
            ObjRender.Item it = part(o, m, en.getKey(), e, a.lighter, cam, group);
            switch (en.getKey()) {
                case "lid" -> hinge(it, en.getValue(), (float) Math.toRadians(118) * a.lid);
                case "cap" -> hinge(it, en.getValue(), (float) Math.toRadians(105) * a.lid);
                case "wheel" -> hinge(it, en.getValue(), a.wheel);
                case "cam" -> hinge(it, en.getValue(), (float) Math.toRadians(70) * a.lid);
                case "trigger" -> it.model.translate(0, -5 * a.lid, 0);
                default -> {
                    if (torch) {
                        a.hot = Math.clamp(a.hot + (a.flame > 0 ? 0.004f : -0.003f), 0, 1);
                        Vector3f n = m.anchor("flame");
                        it.set(0, 20 + 780 * a.hot, n.x, n.y, n.z);
                    }
                }
            }
        }
        if (a.flame <= 0) return;
        Vector3f n = m.anchor("flame");
        ObjRender.Item f = o.flame();
        Vector3f root = new Vector3f(n).mul(MM).rotate(a.lighter.q).add(a.lighter.p);
        Vec3 w = e.world(root);
        // 불꽃은 세계의 위로 오르고(토치는 노즐 쪽), 손이 움직이면 뒤처져 휜다
        double[] was = last.put(a.entity * 100L + 60, new double[]{w.x, w.y, w.z, clock});
        float dt = was == null ? 0 : (float) (clock - was[3]);
        float vx = dt > 0 && dt < 0.2 ? (float) (w.x - was[0]) / dt : 0, vz = dt > 0 && dt < 0.2 ? (float) (w.z - was[2]) / dt : 0;
        a.bendX += (vx - a.bendX) * Math.min(1, dt * 9);
        a.bendZ += (vz - a.bendZ) * Math.min(1, dt * 9);
        f.model.translation((float) (w.x - cam.pos.x), (float) (w.y - cam.pos.y), (float) (w.z - cam.pos.z));
        float size = a.flame, wx = sim0 == null ? 0 : sim0.wind[0] * open(), wz = sim0 == null ? 0 : sim0.wind[2] * open();
        if (torch) {
            f.model.rotate(e.q).rotate(a.lighter.q);
            f.set(0, 0.042 * size, 0.0052, 1, 1).set(1, 0, 0, 0, clock % 1000).set(2, 0.3, 0, 0, 0);
        } else {
            float h = 0.058f * size * (1 + 0.10f * Pose.noise(clock * 7, a.entity) + 0.05f * Pose.noise(clock * 17, a.entity + 1));
            f.set(0, h, 0.0088 * (0.5 + 0.5 * size), 0, 1).set(1, Math.clamp(-a.bendX * 0.05f + wx * 0.03f, -0.03f, 0.03f) + 0.002f * Pose.noise(clock * 4, 3), 0, Math.clamp(-a.bendZ * 0.05f + wz * 0.03f, -0.03f, 0.03f) + 0.002f * Pose.noise(clock * 4.4, 4), clock % 1000)
                    .set(2, (a.entity & 15) * 0.37, 0, 0, 0);
        }
    }

    private float open() {
        return sim0 == null ? 0 : sim0.walls.open;
    }

    private void cutter(ObjRender o, Actor a, Eye e, CameraRenderState cam, int group) {
        boolean v = a.vCut();
        Mesh m = Mesh.get(v ? "cutter_v" : "cutter_guillotine");
        for (var en : m.parts.entrySet()) {
            ObjRender.Item it = part(o, m, en.getKey(), e, a.cutter, cam, group);
            Vector3f d = en.getValue().axis();
            if (!en.getKey().equals("body")) it.model.translate(d.x * a.close * (v ? 22 : 11.9f), d.y * a.close, d.z * a.close);
        }
    }

    private void box(ObjRender o, CommandEncoder enc, Actor a, Eye e, CameraRenderState cam, int group) {
        Mesh m = Mesh.get("leather_case");
        if (a.boxShown) {
            part(o, m, "bottom", e, a.box, cam, group);
            // 아직 케이스에 남은 시가들의 머리
            for (int i = 0; i < a.boxLeft; i++) {
                CigarView c = view(new CigarData(a.st.data().vitola(), 1000 + i, 0, 0, false, false), false, false);
                if (!c.ready()) c.upload(enc);
                Vector3f s = m.anchor("slot" + i).mul(MM).rotate(a.box.q).add(a.box.p);
                Vec3 w = e.world(s);
                c.x = w.x;
                c.y = w.y;
                c.z = w.z;
                c.at.rotation(new Quaternionf(e.q).mul(a.box.q)).rotateZ((float) -Math.PI / 2).scale(MM);
                c.draw(o, cam.pos.x, cam.pos.y, cam.pos.z, 90, 48, group);
            }
        }
        if (a.topShown) part(o, m, "top", e, a.top, cam, group);
    }

    /** 1인칭의 손과 팔뚝. */
    private void arm(ObjRender o, CommandEncoder enc, Eye e, Actor.HandOut h, boolean left, Skins.Look look, CameraRenderState cam, int group, int entity, float dt) {
        if (hand == null) hand = new Hand();
        hand.apply(h.angles);
        hand.write(bones);
        ObjRender.Item it = o.hand(hand.mesh, bones, enc);
        model(it, e, h.at, cam);
        it.model.scale(left ? -Actor.S : Actor.S, Actor.S, Actor.S);
        it.set(0, look.r(), look.g(), look.b(), 0).set(1, Math.min(1, look.r() * 1.22 + 0.03), look.g() * 1.25 + 0.03, look.b() * 1.3 + 0.03, 0).set(8, group, 0, 0, 0);
        int[] n = {entity * 100 + (left ? 25 : 0)};
        hand.capsules((a, b, r) -> {
            a.mulPosition(it.model);
            b.mulPosition(it.model);
            Vec3 p = cam.pos.add(new Vec3(a)), q = cam.pos.add(new Vec3(b));
            shadow.add(new ObjRender.Cap(p.x, p.y, p.z, q.x, q.y, q.z, r * Actor.S, group));
            cap(n[0]++, p, q, r * Actor.S, dt, false);
        });
        // 팔꿈치: 어깨와 손목 사이에서 아래·바깥으로 굽힌다
        float side = left ? -1 : 1;
        Vector3f wr = new Vector3f(h.at.p), sh = shoulder(left), d = new Vector3f(wr).sub(sh);
        float up = 0.40f, lo = 0.44f, len = Math.clamp(d.length(), 0.1f, up + lo - 0.01f);
        Vector3f dir = new Vector3f(d).normalize();
        float x = (len * len + lo * lo - up * up) / (2 * len), y = (float) Math.sqrt(Math.max(0, lo * lo - x * x));
        // 손등에서 뒤로 뻗는 쪽을 되도록 따라 손목이 덜 꺾이게
        Vector3f back = new Vector3f(0, 0, 1).rotate(h.at.q), pole = new Vector3f(0.45f * side, -1, 0.25f).normalize().mul(0.6f).add(back.mul(0.9f));
        pole.fma(-pole.dot(dir), dir).normalize();
        Vector3f elbow = new Vector3f(wr).fma(-x, dir).fma(y, pole);
        Vector3f ax = new Vector3f(wr).sub(elbow).normalize(), hy = new Vector3f(1, 0, 0).rotate(h.at.q);
        hy.fma(-hy.dot(ax), ax).normalize();
        Vector3f z = new Vector3f(ax).cross(hy);
        ObjRender.Item s = o.sleeve(look.skin());
        Vec3 w = e.world(new Vector3f(wr).fma(0.004f, ax));
        s.model.translation((float) (w.x - cam.pos.x), (float) (w.y - cam.pos.y), (float) (w.z - cam.pos.z)).rotate(e.q)
                .mul(new Matrix4f(ax.x, ax.y, ax.z, 0, hy.x, hy.y, hy.z, 0, z.x, z.y, z.z, 0, 0, 0, 0, 1)).scale(MM);
        float u0 = left ? 32 : 40, v0 = left ? 52 : 20;
        // 위팔: 팔꿈치에서 어깨로
        Vector3f up2 = new Vector3f(sh).sub(elbow);
        float reach = Math.clamp(up2.length(), up, up * 1.3f);
        up2.normalize();
        s.set(3, up2.dot(ax), up2.dot(hy), up2.dot(z), reach / MM);
        s.set(0, 27.5, 20.5, 42, elbow.distance(wr) / MM).set(1, u0 / 64, v0 / 64, (u0 + 16) / 64, (v0 + 12) / 64).set(2, 10 + 250 * look.sleeve(), look.r(), look.g(), look.b()).set(8, group, 0, 0, 0);
        Vec3 ew = e.world(elbow);
        shadow.add(new ObjRender.Cap(w.x, w.y, w.z, ew.x, ew.y, ew.z, 0.045f, group));
        cap(n[0] + 1, w, ew, 0.05f, dt, false);
    }

    /** 탁자에 지는 소품의 그늘. */
    private static void foot(ObjRender o, CigarBlock.Kind k, Vec3 w, Matrix4f m, CameraRenderState cam) {
        Vector3f x = m.transformDirection(new Vector3f(1, 0, 0));
        o.feet.add(new float[]{(float) (w.x - cam.pos.x), (float) (w.y - cam.pos.y), (float) (w.z - cam.pos.z), (float) k.w / 32, (float) k.d / 32, (float) k.h / 16, (float) Math.atan2(-x.z, x.x)});
    }

    private void tray(ObjRender o, CommandEncoder enc, AshtrayEntity t, CameraRenderState cam, double dist, Set<CigarView> up) {
        BlockPos q = t.getBlockPos();
        Vec3 w = origin(q);
        Matrix4f m = place(q);
        Mesh mesh = Mesh.get(kind(t).id);
        int group = (int) (q.asLong() * 31 & 0xFFFF) * 8 + 100000;
        ObjRender.Item it = o.prop(mesh, null);
        it.model.translation((float) (w.x - cam.pos.x), (float) (w.y - cam.pos.y), (float) (w.z - cam.pos.z)).mul(m);
        it.set(8, group, 0, 0, 0);
        float a = Math.clamp(t.ash / 9000f, 0, 1);
        foot(o, kind(t), w, m, cam);
        it.set(1, (t.ashColor >> 16 & 255) / 255.0, (t.ashColor >> 8 & 255) / 255.0, (t.ashColor & 255) / 255.0, a);
        if (dist > 14) return;
        for (AshtrayEntity.Rest r : t.rests) {
            if (held(r.data().seed())) continue;
            CigarView c = view(r.data(), r.lit(), false);
            if (up.add(c)) c.upload(enc);
            c.draw(o, cam.pos.x, cam.pos.y, cam.pos.z, dist < 2 ? 200 : 70, dist < 2 ? 72 : 28, group + 1 + r.slot());
            Vec3 h = c3(c, 0), f = c3(c, c.burn.end);
            shadow.add(new ObjRender.Cap(h.x, h.y, h.z, f.x, f.y, f.z, c.v.diameter * 0.5f * MM, group + 1 + r.slot()));
        }
        // 꽁초와 재 덩이: 씨앗에서 정해진 자리에 쌓인다
        Vector3f bowl = mesh.anchor("bowl");
        java.util.SplittableRandom rnd = new java.util.SplittableRandom(q.asLong());
        if (t.ash > 200) {
            CigarView c = view(new CigarData(0, 4242, 60, 50, true, true), false, false);
            if (!c.ready()) {
                c.everLit = true;
                c.upload(enc);
            }
            int n = (int) Math.min(dist < 3 ? 46 : 14, 3 + t.ash / 420);
            for (int i = 0; i < n; i++) {
                double ang = rnd.nextDouble() * 6.283, rr = 30 * Math.sqrt(rnd.nextDouble()) * Math.min(1, 0.45 + i * 0.03), s = 0.18 + 0.5 * rnd.nextDouble() * rnd.nextDouble();
                float a0 = 72 + rnd.nextInt(38), l = 4 + rnd.nextInt(9);
                Vector3f p = new Vector3f(bowl).add((float) (Math.cos(ang) * rr), (float) (2.5 * s + i * 0.10), (float) (Math.sin(ang) * rr)).mulPosition(m);
                Matrix4f k = new Matrix4f(m).rotateY((float) (rnd.nextDouble() * 6.28)).rotateZ((float) (rnd.nextDouble() - 0.5) * 1.2f).scale((float) s);
                c.piece(o, cam.pos.x, cam.pos.y, cam.pos.z, k, w.x + p.x, w.y + p.y, w.z + p.z, a0, a0 + l, 6, 16, group);
            }
        }
        for (int i = 0; i < t.butts.size(); i++) {
            CigarData d = t.butts.get(i);
            CigarView c = view(d, false, false);
            if (!c.ready()) {
                c.crush = 0.9f;
                c.burn.drop(c.burn.front + 1);
                c.upload(enc);
            }
            double ang = rnd.nextDouble() * 6.283, rr = 14 + 12 * rnd.nextDouble();
            float r = c.v.diameter * 0.5f, end = c.burn.end, from = Math.max(c.cut, end - 58);
            Vector3f p = new Vector3f(bowl).add((float) (Math.cos(ang) * rr), r + (i / 4) * r * 1.5f, (float) (Math.sin(ang) * rr)).mulPosition(m);
            Matrix4f k = new Matrix4f(m).rotateY((float) (rnd.nextDouble() * 6.28)).rotateZ(0.12f * (float) (rnd.nextDouble() - 0.3)).rotateX((float) rnd.nextDouble() * 6);
            c.piece(o, cam.pos.x, cam.pos.y, cam.pos.z, k, w.x + p.x, w.y + p.y, w.z + p.z, from, end, dist < 2 ? 60 : 24, dist < 2 ? 48 : 18, group);
        }
    }

    private void rack(ObjRender o, CommandEncoder enc, CigarRackEntity r, CameraRenderState cam, double dist, Set<CigarView> up) {
        BlockPos q = r.getBlockPos();
        CigarBlock.Kind kd = kind(r);
        Vec3 w = origin(q);
        Matrix4f m = place(q);
        Mesh mesh = Mesh.get(kd.id);
        int group = (int) (q.asLong() * 31 & 0xFFFF) * 8 + 700000;
        float since = (float) ((level.getGameTime() - r.moved + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false)) / 20), u = Pose.s(since, 0, r.open ? 0.75f : 0.55f), lid = r.open ? u : 1 - u;
        if (r.open) lid += 0.05f * (float) (Math.exp(-Math.max(0, since - 0.6) * 7) * Math.sin(Math.max(0, since - 0.6) * 22));
        foot(o, kd, w, m, cam);
        for (var en : mesh.parts.entrySet()) {
            ObjRender.Item it = o.prop(mesh, en.getKey());
            it.model.translation((float) (w.x - cam.pos.x), (float) (w.y - cam.pos.y), (float) (w.z - cam.pos.z)).mul(m);
            it.set(8, group, 0, 0, 0);
            it.set(2, kd == CigarBlock.Kind.BOX ? 0 : 1, 0, 0, 0);
            switch (en.getKey()) {
                case "lid" -> hinge(it, en.getValue(), (float) Math.toRadians(kd == CigarBlock.Kind.HUMIDOR ? 88 : 102) * lid);
                case "print" -> {
                    if (kd == CigarBlock.Kind.BOX) hinge(it, en.getValue(), (float) Math.toRadians(102) * lid);
                }
                case "needle" -> {
                    // 습도: 뚜껑을 열어 두면 천천히 떨어지고, 비가 오면 오른다
                    float hum = 69 + 3 * Pose.noise(level.getGameTime() / 900.0, (int) q.asLong()) + (kd == CigarBlock.Kind.HYGROMETER ? -16 + 26 * level.getRainLevel(1) : r.open ? -8 * Math.min(1, since / 20) : 0);
                    hinge(it, en.getValue(), (float) Math.toRadians(-135 + hum * 2.7));
                }
                default -> {}
            }
        }
        if (dist > 12 || kd == CigarBlock.Kind.BOX && lid < 0.02f) return;
        for (int i = 0; i < r.slots.length; i++) {
            CigarData d = r.slots[i];
            if (d.vitola() < 0) continue;
            CigarView c = view(d, false, false);
            if (!c.ready()) {
                up.add(c);
                c.upload(enc);
            }
            Mesh.Anchor a = mesh.anchors.get((kd == CigarBlock.Kind.STAND ? "rest" : "slot") + i);
            if (a == null) continue;
            float fit = kd == CigarBlock.Kind.STAND ? 1 : Math.min(1, (kd == CigarBlock.Kind.BOX ? 166f : 214f) / c.v.length), mid = c.v.length * 0.5f;
            Vector3f dir = new Vector3f(a.dir());
            c.x = w.x;
            c.y = w.y;
            c.z = w.z;
            c.at.set(m).translate(a.pos().x, a.pos().y + c.v.diameter * 0.5f * fit, a.pos().z).rotateY((float) Math.atan2(-dir.z, dir.x)).rotateX((d.seed() & 63) * 0.02f - 0.6f).scale(fit).translate(-mid, 0, 0);
            c.draw(o, cam.pos.x, cam.pos.y, cam.pos.z, dist < 2.5 ? 120 : 40, dist < 2.5 ? 48 : 20, group + 1);
        }
    }
}
