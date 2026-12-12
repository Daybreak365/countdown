package dev.newyear.countdown.client.fireworks;

import dev.newyear.countdown.ModSounds;
import dev.newyear.countdown.fireworks.FwSink;
import dev.newyear.countdown.sparkler.Sparkler;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * 스파클러의 불티·빛 꼬리·빛·연기·소리.
 *
 * <p>타는 끝의 위치는 아이템을 실제로 그린 변환에서 잰다({@link SparklerTip}). 그려지지 않은 프레임(화면 밖, F1)에는
 * 든 사람의 몸 방향으로 어림한다. 불티는 실제 스파클러처럼 작은 쇳물 방울이 튀다가 공중에서 다시 여러 갈래로 터진다.
 * 타는 끝이 지나간 자리는 1.6초 동안 빛 꼬리로 남아, 휘두르면 허공에 글씨를 쓸 수 있다(사진의 장노출처럼).</p>
 */
public final class Sparklers {
    private Sparklers() {}

    static final int PHASE_NONE = 0, PHASE_WORLD = 1, PHASE_HAND = 2;
    /** 지금 무엇을 그리는 중인지 (믹스인이 정한다). 월드·1인칭 손일 때만 끝 위치를 받는다(인벤토리 그림은 무시). */
    public static int phase = PHASE_NONE;

    /** 빛 꼬리가 남는 시간(초). */
    static final double TRAIL_SEC = 1.6;
    private static final int MAX_SPARKS = 900;
    private static final int MAX_TRAIL = 256;
    private static final int MAX_PUFFS = 28;

    /** 아이템을 그린 자리에서 잰 끝 위치. 월드면 세계 좌표, 1인칭이면 손 카메라 기준 좌표. */
    private static final class Cap {
        double x, y, z;
        boolean hand;
        long frame;
        long lit;
    }

    /**
     * 스파클러 상태 한 벌. 게임 화면용과 영상용을 따로 둔다: 영상은 게임 화면을 다 그린 뒤 같은 프레임에
     * 장면 시계로 한 번 더 그리므로, 한 벌을 같이 쓰면 불티·꼬리가 두 시간 사이를 오가며 엉킨다.
     */
    private static final class World {
        final Map<Integer, Cap> caps = new HashMap<>();
        final Map<Integer, Fx> fx = new HashMap<>();
        long frame;
        long lastNs;
        double lastReplaySec = Double.NaN;
        /** 영상: 스파클러를 든 꼭두각시들 (게임 화면은 월드의 플레이어를 본다). */
        List<? extends LivingEntity> holders;
    }

    private static final World LIVE = new World(), REPLAY = new World();
    private static final SplittableRandom RNG = new SplittableRandom();

    private static World w() {
        return FwClock.replaying() ? REPLAY : LIVE;
    }

    /** 영상에서 스파클러를 든 꼭두각시들. */
    public static void setReplayHolders(List<? extends LivingEntity> holders) {
        REPLAY.holders = holders;
    }

    private static final org.joml.Quaternionf INV = new org.joml.Quaternionf();

    static void capture(int id, long lit, float x, float y, float z) {
        World w = w();
        Cap c = w.caps.computeIfAbsent(id, k -> new Cap());
        c.lit = lit;
        c.frame = w.frame;
        if (phase == PHASE_HAND) {
            c.hand = true;
            c.x = x;
            c.y = y;
            c.z = z;
        } else {
            Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
            c.hand = false;
            c.x = cam.x + x;
            c.y = cam.y + y;
            c.z = cam.z + z;
        }
    }

    public static boolean active() {
        return !LIVE.fx.isEmpty();
    }

    /** 모든 불티·꼬리를 지운다 (월드를 나갈 때). */
    public static void clear() {
        clear(LIVE);
        clear(REPLAY);
    }

    /** 영상용 불티·꼬리만 지운다 (영상 만들기 앞뒤). */
    public static void clearReplay() {
        clear(REPLAY);
        REPLAY.holders = null;
    }

    private static void clear(World w) {
        for (Fx f : w.fx.values()) f.stopSound();
        w.fx.clear();
        w.caps.clear();
        w.lastReplaySec = Double.NaN;
        w.lastNs = 0;
    }

    // ------------------------------------------------------------------ 프레임

    /** 이번 프레임의 스파클러를 정하고 한 걸음 움직인다. 그릴 것이 있으면 true. */
    static boolean update(Minecraft mc, CameraRenderState cam, float detail) {
        World w = w();
        long frame = ++w.frame;
        double now = FwClock.nowSec();
        long nowMs = FwClock.nowMs();
        double dt;
        if (FwClock.replaying()) {
            dt = Double.isNaN(w.lastReplaySec) ? 0 : now - w.lastReplaySec;
            w.lastReplaySec = now;
        } else {
            long ns = System.nanoTime();
            dt = w.lastNs == 0 ? 0 : (ns - w.lastNs) / 1e9;
            w.lastNs = ns;
            w.lastReplaySec = Double.NaN;
        }
        dt = Math.max(0, Math.min(0.1, dt));
        if (mc.level == null) {
            clear(w);
            return false;
        }

        // 1) 손에 든 것
        Iterable<? extends LivingEntity> holders = w == REPLAY ? (w.holders != null ? w.holders : List.of()) : mc.level.players();
        for (LivingEntity e : holders) {
            hold(w, e, e.getMainHandItem(), true, nowMs);
            hold(w, e, e.getOffhandItem(), false, nowMs);
        }
        // 2) 손 말고 다른 곳에 그려진 것 (땅에 떨어진 것, 액자)
        for (Map.Entry<Integer, Cap> en : w.caps.entrySet()) {
            Cap c = en.getValue();
            if (frame - c.frame > 2 || nowMs - c.lit >= Sparkler.BURN_MS) continue;
            Fx f = w.fx.computeIfAbsent(en.getKey(), Fx::new);
            f.lit = c.lit;
            f.seen = frame;
        }
        w.caps.values().removeIf(c -> frame - c.frame > 40);

        // 3) 끝 위치를 정하고 움직인다
        Vector3f tmp = new Vector3f();
        double[] tip = new double[3];
        boolean replay = FwClock.replaying();
        for (Iterator<Fx> it = w.fx.values().iterator(); it.hasNext(); ) {
            Fx f = it.next();
            float burnt = (nowMs - f.lit) / (float) Sparkler.BURN_MS;
            boolean held = f.seen >= frame - 1 && burnt < 1f && burnt >= 0f;
            boolean hasTip = false;
            if (held) {
                Cap c = w.caps.get(f.id);
                if (c != null && frame - c.frame <= 2) {
                    if (c.hand) {
                        // 손은 화면 시야각(hudFov)으로 그리므로, 같은 화면 자리에 오도록 월드 시야각으로 옮긴다.
                        // 26.3 의 손 행렬은 이미 월드 방향(카메라 자리 기준)이라, 시야각 보정은 카메라 축으로 돌려서 한다
                        float m11 = cam.projectionMatrix == null ? 1.4f : Math.abs(cam.projectionMatrix.m11());
                        double k = (1.0 / Math.max(0.05f, m11)) / Math.tan(Math.toRadians(cam.hudFov) * 0.5);
                        tmp.set((float) c.x, (float) c.y, (float) c.z);
                        INV.set(cam.orientation).conjugate().transform(tmp);
                        tmp.x *= (float) k;
                        tmp.y *= (float) k;
                        cam.orientation.transform(tmp);
                        tip[0] = cam.pos.x + tmp.x;
                        tip[1] = cam.pos.y + tmp.y;
                        tip[2] = cam.pos.z + tmp.z;
                    } else {
                        tip[0] = c.x;
                        tip[1] = c.y;
                        tip[2] = c.z;
                    }
                    hasTip = true;
                } else if (f.holder != null) {
                    estimate(mc, cam, f.holder, f.mainHand, tip);
                    hasTip = true;
                }
            }
            f.step(dt, now, burnt, held && hasTip, tip, detail);
            if (held && hasTip && !replay) f.ensureSound(mc);
            else f.stopSound();
            if (!held && f.idle(now)) it.remove();
            f.holder = null;
        }
        return !w.fx.isEmpty();
    }

    private static void hold(World w, LivingEntity e, ItemStack stack, boolean main, long nowMs) {
        long lit = Sparkler.litAt(stack);
        if (lit == 0 || nowMs - lit >= Sparkler.BURN_MS || nowMs < lit - 2000) return;
        int id = Sparkler.id(stack);
        Fx f = w.fx.computeIfAbsent(id, Fx::new);
        f.lit = lit;
        f.seen = w.frame;
        f.holder = e;
        f.mainHand = main;
    }

    /** 그려지지 않은 프레임의 끝 위치 어림: 1인칭이면 화면 오른쪽 아래, 아니면 몸 옆으로 내민 손 앞. */
    private static void estimate(Minecraft mc, CameraRenderState cam, LivingEntity e, boolean main, double[] out) {
        boolean right = (e instanceof Player p ? p.getMainArm() : HumanoidArm.RIGHT) == HumanoidArm.RIGHT;
        if (!main) right = !right;
        float side = right ? 1f : -1f;
        if (e == mc.getCameraEntity() && cam.isFirstPerson && !FwClock.replaying()) {
            Vector3f v = cam.orientation.transform(new Vector3f(0.30f * side, -0.22f, -0.62f));
            out[0] = cam.pos.x + v.x;
            out[1] = cam.pos.y + v.y;
            out[2] = cam.pos.z + v.z;
            return;
        }
        float pt = cam.cameraEntityPartialTicks;
        float yaw = Mth.rotLerp(pt, e.yBodyRotO, e.yBodyRot) * Mth.DEG_TO_RAD;
        Vec3 p = e.getPosition(pt);
        double fx = -Mth.sin(yaw), fz = Mth.cos(yaw);
        double rx = -Mth.cos(yaw), rz = -Mth.sin(yaw);
        double up = (e.isCrouching() ? 0.85 : 1.05) * e.getScale();
        out[0] = p.x + rx * 0.36 * side + fx * 0.62;
        out[1] = p.y + up;
        out[2] = p.z + rz * 0.36 * side + fz * 0.62;
    }

    static void lights(FwSink s) {
        for (Fx f : w().fx.values()) f.light(s);
    }

    static void draw(FwSink s, double now) {
        for (Fx f : w().fx.values()) f.draw(s, now);
    }

    static void smoke(FwSink s, double now) {
        for (Fx f : w().fx.values()) f.smoke(s, now);
    }

    // ------------------------------------------------------------------ 한 자루

    private static final class Fx {
        final int id;
        long lit;
        long seen = -10;
        LivingEntity holder;
        boolean mainHand;

        boolean emitting;
        double tx, ty, tz;
        boolean hasPrev;
        double ptx, pty, ptz;
        float head;
        float flick = 1f;
        double emitAcc, smokeAcc;
        double lastActive = Double.NaN;

        // 불티
        int n;
        final double[] px = new double[MAX_SPARKS], py = new double[MAX_SPARKS], pz = new double[MAX_SPARKS];
        final float[] vx = new float[MAX_SPARKS], vy = new float[MAX_SPARKS], vz = new float[MAX_SPARKS];
        final float[] age = new float[MAX_SPARKS], life = new float[MAX_SPARKS], split = new float[MAX_SPARKS];
        final byte[] gen = new byte[MAX_SPARKS];

        // 빛 꼬리 (고리 버퍼, 오래된 것부터)
        int tn, t0;
        final double[] trx = new double[MAX_TRAIL], tryy = new double[MAX_TRAIL], trz = new double[MAX_TRAIL], trt = new double[MAX_TRAIL];

        // 연기
        int sn;
        final double[] sx = new double[MAX_PUFFS], sy = new double[MAX_PUFFS], sz = new double[MAX_PUFFS], st = new double[MAX_PUFFS];
        final int[] sseed = new int[MAX_PUFFS];

        Loop sound;

        Fx(int id) {
            this.id = id;
        }

        void step(double dt, double now, float burnt, boolean on, double[] tip, float detail) {
            emitting = on;
            if (on) {
                ptx = hasPrev ? tx : tip[0];
                pty = hasPrev ? ty : tip[1];
                ptz = hasPrev ? tz : tip[2];
                tx = tip[0];
                ty = tip[1];
                tz = tip[2];
                hasPrev = true;
                lastActive = now;
                // 붙은 직후 0.6초 동안 확 살아나고, 마지막 2초는 사그라든다
                double el = burnt * Sparkler.BURN_MS / 1000.0;
                double left = (1 - burnt) * Sparkler.BURN_MS / 1000.0;
                head = (float) (Math.min(1.0, 0.25 + el / 0.6) * Math.min(1.0, 0.25 + left / 2.0));
            } else {
                hasPrev = false;
                head = 0f;
            }
            if (dt <= 0) return;
            flick = (float) (0.78 + 0.22 * RNG.nextDouble());

            // 움직이기 (늙은 불티는 공중에서 여러 갈래로 다시 터진다)
            for (int i = 0; i < n; i++) {
                age[i] += (float) dt;
                if (gen[i] == 0 && split[i] > 0 && age[i] >= split[i]) {
                    int kids = 3 + RNG.nextInt(4);
                    for (int k = 0; k < kids && n < MAX_SPARKS; k++) {
                        double[] d = randomDir();
                        float sp = (float) (0.9 + RNG.nextDouble() * 1.6);
                        add(px[i], py[i], pz[i], vx[i] * 0.3f + (float) d[0] * sp, vy[i] * 0.3f + (float) d[1] * sp, vz[i] * 0.3f + (float) d[2] * sp,
                                (float) (0.05 + RNG.nextDouble() * 0.11), (byte) 1, 0f);
                    }
                    age[i] = life[i];
                }
                if (age[i] >= life[i]) {
                    kill(i);
                    i--;
                    continue;
                }
                float drag = (float) Math.exp(-(gen[i] == 0 ? 2.2 : 3.5) * dt);
                vy[i] -= (float) (3.5 * dt);
                vx[i] *= drag;
                vy[i] *= drag;
                vz[i] *= drag;
                px[i] += vx[i] * dt;
                py[i] += vy[i] * dt;
                pz[i] += vz[i] * dt;
            }
            if (on) {
                // 새 불티: 이번 프레임에 끝이 지나간 선 위 아무 곳에서 (빨리 휘둘러도 뭉치지 않게)
                emitAcc += 320 * head * Math.max(0.25, detail) * dt;
                while (emitAcc >= 1 && n < MAX_SPARKS) {
                    emitAcc -= 1;
                    double u = RNG.nextDouble();
                    double[] d = randomDir();
                    double r = RNG.nextDouble();
                    float sp = (float) (0.7 + 3.4 * r * r);
                    double lr = RNG.nextDouble();
                    float lf = (float) (0.07 + 0.42 * lr * Math.sqrt(lr));
                    float sAt = RNG.nextDouble() < 0.55 ? lf * (float) (0.45 + RNG.nextDouble() * 0.35) : 0f;
                    add(ptx + (tx - ptx) * u, pty + (ty - pty) * u, ptz + (tz - ptz) * u,
                            (float) d[0] * sp, (float) d[1] * sp, (float) d[2] * sp, lf, (byte) 0, sAt);
                }
                emitAcc = Math.min(emitAcc, 4);
                // 빛 꼬리: 조금이라도 움직였거나 50ms 가 지났으면 한 점
                boolean add = tn == 0;
                if (!add) {
                    int last = (t0 + tn - 1) % MAX_TRAIL;
                    double ddx = tx - trx[last], ddy = ty - tryy[last], ddz = tz - trz[last];
                    add = ddx * ddx + ddy * ddy + ddz * ddz > 0.006 * 0.006 || now - trt[last] > 0.05;
                }
                if (add) {
                    int k = (t0 + tn) % MAX_TRAIL;
                    if (tn == MAX_TRAIL) t0 = (t0 + 1) % MAX_TRAIL;
                    else tn++;
                    trx[k] = tx;
                    tryy[k] = ty;
                    trz[k] = tz;
                    trt[k] = now;
                }
                // 연기 한 가닥
                smokeAcc += dt;
                if (smokeAcc > 0.16 && sn < MAX_PUFFS) {
                    smokeAcc = 0;
                    sx[sn] = tx;
                    sy[sn] = ty + 0.03;
                    sz[sn] = tz;
                    st[sn] = now;
                    sseed[sn] = RNG.nextInt(1 << 20);
                    sn++;
                }
            }
            while (tn > 0 && now - trt[t0] > TRAIL_SEC) {
                t0 = (t0 + 1) % MAX_TRAIL;
                tn--;
            }
            for (int i = 0; i < sn; i++) {
                if (now - st[i] > 3.2 || now < st[i]) {
                    sn--;
                    sx[i] = sx[sn];
                    sy[i] = sy[sn];
                    sz[i] = sz[sn];
                    st[i] = st[sn];
                    sseed[i] = sseed[sn];
                    i--;
                }
            }
        }

        private static double[] randomDir() {
            double z = RNG.nextDouble() * 2 - 1, a = RNG.nextDouble() * Math.PI * 2, r = Math.sqrt(1 - z * z);
            return new double[]{r * Math.cos(a), z, r * Math.sin(a)};
        }

        private void add(double x, double y, double z, float ux, float uy, float uz, float lf, byte g, float sAt) {
            int i = n++;
            px[i] = x;
            py[i] = y;
            pz[i] = z;
            vx[i] = ux;
            vy[i] = uy;
            vz[i] = uz;
            age[i] = 0f;
            life[i] = lf;
            gen[i] = g;
            split[i] = sAt;
        }

        private void kill(int i) {
            int j = --n;
            px[i] = px[j];
            py[i] = py[j];
            pz[i] = pz[j];
            vx[i] = vx[j];
            vy[i] = vy[j];
            vz[i] = vz[j];
            age[i] = age[j];
            life[i] = life[j];
            gen[i] = gen[j];
            split[i] = split[j];
        }

        boolean idle(double now) {
            return n == 0 && tn == 0 && sn == 0 && (Double.isNaN(lastActive) || now - lastActive > 0.3 || now < lastActive - 1);
        }

        void light(FwSink s) {
            if (!emitting || head <= 0.02f) return;
            s.light(tx, ty, tz, 1f, 0.68f, 0.38f, 0.85f * head * flick, 4.5f);
        }

        void draw(FwSink s, double now) {
            if (emitting && head > 0.02f) {
                s.glow(tx, ty, tz, 1f, 0.92f, 0.74f, 3.2f * head, 0.022f);
                s.glow(tx, ty, tz, 1f, 0.64f, 0.3f, 1.1f * head * flick, 0.09f);
                s.glow(tx, ty, tz, 1f, 0.5f, 0.18f, 0.28f * head * flick, 0.38f);
            }
            // 빛 꼬리: 오래된 점일수록 어둡고 붉다
            for (int k = 1; k < tn; k++) {
                int a = (t0 + k - 1) % MAX_TRAIL, b = (t0 + k) % MAX_TRAIL;
                float fa = (float) Math.max(0, 1 - (now - trt[a]) / TRAIL_SEC), fb = (float) Math.max(0, 1 - (now - trt[b]) / TRAIL_SEC);
                if (fb <= 0.003f) continue;
                float g = 0.42f + 0.32f * fb;
                s.streak(trx[a], tryy[a], trz[a], trx[b], tryy[b], trz[b], 1f, g, 0.12f + 0.3f * fb, 1.3f * fa * fa, 1.3f * fb * fb, 0.011f);
            }
            if (emitting && tn > 0) {
                int last = (t0 + tn - 1) % MAX_TRAIL;
                s.streak(trx[last], tryy[last], trz[last], tx, ty, tz, 1f, 0.74f, 0.42f, 1.3f, 1.3f, 0.011f);
            }
            // 불티: 셔터 1/50초 동안 지나간 줄기로 그린다
            for (int i = 0; i < n; i++) {
                float a = age[i] / life[i];
                float hot = 1f - a;
                float r = 1f, g = 0.6f + 0.33f * hot, b = 0.22f + 0.55f * hot * hot;
                float in = (gen[i] == 0 ? 2.1f : 2.6f) * (float) Math.pow(hot, 0.8);
                double k = 0.02;
                double ex = px[i] - vx[i] * k, ey = py[i] - vy[i] * k, ez = pz[i] - vz[i] * k;
                s.streak(px[i], py[i], pz[i], ex, ey, ez, r, g, b, in, in * 0.25f, gen[i] == 0 ? 0.0075f : 0.0055f);
            }
        }

        void smoke(FwSink s, double now) {
            for (int i = 0; i < sn; i++) {
                double age = now - st[i];
                if (age < 0) continue;
                double rise = 0.32 * age - 0.02 * age * age;
                double drift = 0.05 * age;
                float r = (float) (0.05 + 0.16 * Math.sqrt(age) + 0.04 * age);
                float a = (float) (0.16 * Math.min(1, age / 0.25) * Math.pow(Math.max(0, 1 - age / 3.2), 1.3));
                float shade = (float) (0.7 * Math.exp(-age / 0.5));
                if (a > 0.003f) s.smoke(sx[i] + drift, sy[i] + rise, sz[i] + drift * 0.6, r, a, shade, sseed[i]);
            }
        }

        void ensureSound(Minecraft mc) {
            if (sound != null && !sound.isStopped()) return;
            sound = new Loop(this);
            mc.getSoundManager().play(sound);
        }

        void stopSound() {
            if (sound != null) {
                sound.end();
                sound = null;
            }
        }
    }

    /** 타는 동안 끝을 따라다니는 지글지글 소리 (되풀이). */
    private static final class Loop extends AbstractTickableSoundInstance {
        private final Fx fx;
        private boolean ending;

        Loop(Fx fx) {
            super(ModSounds.FW_SPARKLER_LOOP, SoundSource.PLAYERS, RandomSource.create(fx.id));
            this.fx = fx;
            this.looping = true;
            this.delay = 0;
            this.volume = 0.05f;
            this.pitch = 0.95f + (fx.id & 15) / 150f;
            this.attenuation = SoundInstance.Attenuation.LINEAR;
            this.x = fx.tx;
            this.y = fx.ty;
            this.z = fx.tz;
        }

        void end() {
            ending = true;
        }

        @Override
        public void tick() {
            x = fx.tx;
            y = fx.ty;
            z = fx.tz;
            float want = ending ? 0f : 0.75f * Math.max(0.2f, fx.head);
            volume += (want - volume) * 0.3f;
            if (ending && volume < 0.02f) stop();
        }
    }

    /** 다른 클래스에서 쓰는 홀더 목록 만들기 도우미. */
    public static List<LivingEntity> holdersOf(Iterable<? extends LivingEntity> es) {
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : es) if (Sparkler.litAt(e.getMainHandItem()) != 0 || Sparkler.litAt(e.getOffhandItem()) != 0) out.add(e);
        return out;
    }
}
