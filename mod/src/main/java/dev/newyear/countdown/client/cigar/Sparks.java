package dev.newyear.countdown.client.cigar;

import com.mojang.renderpearl.api.commands.CommandEncoder;
import java.util.ArrayList;
import java.util.List;
import java.util.SplittableRandom;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** 불티: 부싯돌에서 튀는 쇳가루와 불씨에서 떨어지는 타는 부스러기. 날며 식고, 바닥에서 튄다. */
final class Sparks {
    private static final int MAX = 96;

    private static final class S {
        double x, y, z;
        float vx, vy, vz, heat, cool, size, drag;
    }

    private final List<S> all = new ArrayList<>();
    private final SplittableRandom r = new SplittableRandom();
    private final float[] buf = new float[MAX * 8];

    private float g() {
        return (float) (r.nextDouble() + r.nextDouble() + r.nextDouble() - 1.5) * 1.33f;
    }

    /** dir 쪽으로 n 개. speed 블록/초, spread 퍼짐, heat 섭씨, cool 초당 식는 몫, size 블록. */
    void burst(Vec3 at, Vec3 dir, int n, float speed, float spread, float heat, float cool, float size) {
        for (int i = 0; i < n; i++) {
            if (all.size() >= MAX) all.removeFirst();
            S s = new S();
            float v = speed * (0.25f + 0.95f * (float) r.nextDouble());
            s.x = at.x;
            s.y = at.y;
            s.z = at.z;
            s.vx = (float) dir.x * v + g() * spread;
            s.vy = (float) dir.y * v + g() * spread;
            s.vz = (float) dir.z * v + g() * spread;
            s.heat = heat * (0.82f + 0.30f * (float) r.nextDouble());
            s.cool = cool * (0.6f + (float) r.nextDouble());
            s.size = size * (0.5f + 0.9f * (float) r.nextDouble());
            s.drag = 2.2f + 3 * (float) r.nextDouble();
            all.add(s);
        }
    }

    void clear() {
        all.clear();
    }

    boolean empty() {
        return all.isEmpty();
    }

    void tick(ClientLevel level, float dt) {
        for (int i = all.size() - 1; i >= 0; i--) {
            S s = all.get(i);
            s.heat -= (s.heat - 20) * s.cool * dt;
            if (s.heat < 540) {
                all.remove(i);
                continue;
            }
            float k = (float) Math.exp(-s.drag * dt);
            s.vx *= k;
            s.vy = s.vy * k - 15.7f * dt;
            s.vz *= k;
            Vec3 a = new Vec3(s.x, s.y, s.z), b = a.add(s.vx * dt, s.vy * dt, s.vz * dt);
            var h = a.distanceToSqr(b) < 1e-10 ? null : level.clip(new ClipContext(a, b, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
            if (h != null && h.getType() != HitResult.Type.MISS) {
                if (!level.getFluidState(h.getBlockPos()).isEmpty()) {
                    all.remove(i);
                    continue;
                }
                var n = h.getDirection().getUnitVec3();
                double vn = s.vx * n.x + s.vy * n.y + s.vz * n.z;
                s.vx = (float) (s.vx - 1.35 * vn * n.x) * 0.55f;
                s.vy = (float) (s.vy - 1.35 * vn * n.y) * 0.55f;
                s.vz = (float) (s.vz - 1.35 * vn * n.z) * 0.55f;
                b = h.getLocation().add(n.scale(0.003));
                s.heat -= 40;
            }
            s.x = b.x;
            s.y = b.y;
            s.z = b.z;
        }
    }

    void draw(ObjRender o, CommandEncoder enc, Vec3 cam) {
        int n = 0;
        for (S s : all) {
            double dx = s.x - cam.x, dy = s.y - cam.y, dz = s.z - cam.z;
            if (n >= MAX || dx * dx + dy * dy + dz * dz > 200) continue;
            int i = n++ * 8;
            float len = 0.011f;
            buf[i] = (float) dx;
            buf[i + 1] = (float) dy;
            buf[i + 2] = (float) dz;
            buf[i + 3] = s.heat;
            buf[i + 4] = s.vx * len;
            buf[i + 5] = s.vy * len;
            buf[i + 6] = s.vz * len;
            buf[i + 7] = s.size;
        }
        o.sparks(buf, n, enc);
    }
}
