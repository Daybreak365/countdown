package dev.newyear.countdown.client.cigar;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.BiConsumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** 떨어지는 것들: 재 덩이(부딪치면 부서지고, 가벼워서 공기에 밀린다), 잘린 머리, 벗긴 밴드, 던진 꽁초. */
final class Debris {
    static final int ASH = 0, CAP = 1, BAND = 2, BUTT = 3;
    private static final double G = 15.7;    // 1.6배 세계의 중력 (블록/s²)

    static final class Bit {
        int kind, bounces;
        CigarView view;
        float a, b, r, life, size = 1;
        double x, y, z, vx, vy, vz;
        final Quaternionf q = new Quaternionf();
        final Vector3f w = new Vector3f();
        boolean still, tray;
    }

    final List<Bit> bits = new ArrayList<>();
    private final java.util.SplittableRandom rnd = new java.util.SplittableRandom();

    Bit add(int kind, CigarView v, float a, float b, Vec3 at, Quaternionf q, Vec3 vel) {
        Bit p = new Bit();
        p.kind = kind;
        p.view = v;
        p.a = a;
        p.b = b;
        p.r = kind == BAND ? 0.004f : Math.min(v.v.diameter * 0.5f, Math.max(b - a, 4) * 0.5f + 2) * CigarView.MM;
        p.x = at.x;
        p.y = at.y;
        p.z = at.z;
        p.q.set(q);
        p.vx = vel.x;
        p.vy = vel.y;
        p.vz = vel.z;
        p.w.set(rnd(3), rnd(3), rnd(3));
        p.life = kind == ASH ? 40 : 60;
        if (bits.size() > 90) bits.removeFirst();
        bits.add(p);
        return p;
    }

    private float rnd(double s) {
        return (float) ((rnd.nextDouble() * 2 - 1) * s);
    }

    /** 한 프레임. hit = 부딪친 자리와 세기 (소리·먼지). */
    void tick(ClientLevel level, float dt, java.util.function.Predicate<Bit> trays, BiConsumer<Bit, Float> hit) {
        List<Bit> born = new ArrayList<>();
        for (Iterator<Bit> it = bits.iterator(); it.hasNext(); ) {
            Bit p = it.next();
            p.life -= dt;
            if (p.life <= 0) {
                it.remove();
                continue;
            }
            if (p.still) continue;
            // 재는 아주 가볍다: 가벼울수록 빨리 끝 속도에 이른다
            double mass = p.kind == ASH ? 0.9 + 0.09 * (p.b - p.a) * p.size : p.kind == BAND ? 0.32 : 6, sp = Math.sqrt(p.vx * p.vx + p.vy * p.vy + p.vz * p.vz), k = Math.min(1 / Math.max(dt, 1e-3), (1.1 + 1.4 * sp) / mass);
            p.vy -= G * dt;
            p.vx -= p.vx * k * dt;
            p.vy -= p.vy * k * dt;
            p.vz -= p.vz * k * dt;
            if (p.kind == BAND) {
                // 종이처럼 좌우로 미끄러지며 내려온다
                p.vx += Math.sin(p.life * 7) * 2.2 * dt;
                p.vz += Math.cos(p.life * 6) * 1.8 * dt;
            }
            Vec3 from = new Vec3(p.x, p.y, p.z), to = from.add(p.vx * dt, p.vy * dt, p.vz * dt);
            Vector3f ax = new Vector3f(p.w);
            float wl = ax.length();
            if (wl > 1e-3) p.q.premul(new Quaternionf().rotateAxis(wl * dt, ax.div(wl)));
            Vec3 dir = to.subtract(from);
            double len = dir.length();
            BlockHitResult h = len < 1e-7 ? null : level.clip(new ClipContext(from, to.add(dir.scale(p.r / len)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
            if (h == null || h.getType() == HitResult.Type.MISS) {
                p.x = to.x;
                p.y = to.y;
                p.z = to.z;
                continue;
            }
            Vec3 n = new Vec3(h.getDirection().getStepX(), h.getDirection().getStepY(), h.getDirection().getStepZ()), c = h.getLocation().add(n.scale(p.r));
            p.x = c.x;
            p.y = c.y;
            p.z = c.z;
            double vn = -(p.vx * n.x + p.vy * n.y + p.vz * n.z);
            if (!level.getFluidState(h.getBlockPos()).isEmpty()) {
                it.remove();
                continue;
            }
            p.bounces++;
            hit.accept(p, (float) vn);
            p.tray = trays.test(p);
            if (p.kind == ASH && vn > 0.9 && (p.b - p.a) * p.size > 2.2) {
                // 부서진다: 큰 토막 몇 개와 부스러기
                it.remove();
                int pieces = 2 + rnd.nextInt(2), crumbs = 3 + rnd.nextInt(5);
                float s = p.a;
                for (int i = 0; i < pieces + crumbs; i++) {
                    boolean big = i < pieces;
                    float l = big ? (p.b - p.a) / pieces * (0.7f + 0.3f * rnd.nextInt(2)) : 1.4f + rnd.nextInt(3) * 0.6f, a = big ? s : p.a + (float) rnd.nextDouble() * Math.max(0.1f, p.b - p.a - l);
                    if (big) s += l;
                    Bit q = new Bit();
                    q.kind = ASH;
                    q.view = p.view;
                    q.a = a;
                    q.b = Math.min(p.b, a + l);
                    if (q.b - q.a < 0.6f) continue;
                    q.size = p.size * (big ? 0.85f : 0.16f + 0.14f * (float) rnd.nextDouble());
                    q.r = big ? p.r * 0.8f : 0.0022f;
                    q.x = p.x + rnd(0.008);
                    q.y = p.y + 0.004;
                    q.z = p.z + rnd(0.008);
                    double out = big ? 0.35 : 1.0;
                    q.vx = p.vx * 0.3 + rnd(out);
                    q.vy = 0.25 + rnd.nextDouble() * out * 0.9;
                    q.vz = p.vz * 0.3 + rnd(out);
                    q.q.set(p.q).rotateXYZ(rnd(0.6), rnd(0.6), rnd(0.6));
                    q.w.set(rnd(9), rnd(9), rnd(9));
                    q.life = p.life * (big ? 1 : 0.7f);
                    q.bounces = 1;
                    born.add(q);
                }
                continue;
            }
            // 튀고 구른다
            double e = p.kind == ASH ? 0.12 : p.kind == BAND ? 0.05 : 0.32;
            Vec3 v = new Vec3(p.vx, p.vy, p.vz).add(n.scale(vn));
            v = v.scale(p.kind == ASH ? 0.45 : 0.68).add(n.scale(vn * e));
            p.vx = v.x;
            p.vy = v.y;
            p.vz = v.z;
            Vector3f roll = new Vector3f((float) n.x, (float) n.y, (float) n.z).cross((float) v.x, (float) v.y, (float) v.z).div(Math.max(0.006f, p.r * 2));
            p.w.lerp(roll, 0.7f);
            if (n.y > 0.5 && v.length() < 0.22 || p.bounces > 14) {
                p.still = true;
                if (p.kind != ASH || p.b - p.a > 5) lay(p);
            }
        }
        bits.addAll(born);
        while (bits.size() > 140) bits.removeFirst();
    }

    /** 멈춘 토막은 옆으로 눕는다. */
    private static void lay(Bit p) {
        Vector3f x = new Vector3f(1, 0, 0).rotate(p.q), flat = new Vector3f(x.x, 0, x.z);
        if (flat.lengthSquared() < 1e-4) flat.set(1, 0, 0);
        flat.normalize();
        p.q.premul(new Quaternionf().rotationTo(x, flat));
        p.y += (p.view.v.diameter * 0.5f * CigarView.MM * p.size - p.r) * 0.9;
    }

    void draw(ObjRender o, double cx, double cy, double cz) {
        for (Bit p : bits) {
            if (!p.view.ready()) continue;
            double d = (p.x - cx) * (p.x - cx) + (p.y - cy) * (p.y - cy) + (p.z - cz) * (p.z - cz);
            if (d > 20 * 20) continue;
            boolean near = d < 4;
            Matrix4f m = new Matrix4f().rotation(p.q).scale(CigarView.MM * p.size * (p.life < 1 ? p.life : 1));
            if (p.kind == BAND) {
                ObjRender.Item b = o.band();
                b.model.translation((float) (p.x - cx), (float) (p.y - cy), (float) (p.z - cz)).mul(m).translate(-p.view.v.bandAt(), 0, 0);
                b.set(0, p.view.v.radius(p.view.v.bandAt()) + 0.1, p.view.v.bandAt(), dev.newyear.countdown.cigar.Vitola.BAND, 0.72).set(1, 1, 0.42, 0.13, 0.4);
                continue;
            }
            p.view.piece(o, cx, cy, cz, m, p.x, p.y, p.z, p.a, p.b, near ? p.size < 0.5 ? 4 : 28 : 6, near ? p.size < 0.5 ? 12 : 40 : 12, 0);
        }
    }

    void clear() {
        bits.clear();
    }
}
