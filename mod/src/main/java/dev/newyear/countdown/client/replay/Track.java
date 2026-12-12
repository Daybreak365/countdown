package dev.newyear.countdown.client.replay;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * 엔티티 하나의 기록. 틱마다 자리를 재지만 바뀐 때만 적는다 (가만히 있는 장식은 거의 공간을 쓰지 않는다).
 * 멈춰 있다가 움직이면 멈춰 있던 마지막 틱도 함께 적어, 사이를 이을 때 미리 미끄러지지 않게 한다.
 */
final class Track {
    final int id;
    final UUID uuid;
    final EntityType<?> type;
    final GameProfile profile;
    final boolean living;
    final boolean player;
    int firstTick, lastTick;
    int firstAge;
    /** 기록 중 조금이라도 움직였는지 (아니면 영상에서도 살아 있는 엔티티를 그대로 그린다). */
    boolean moved;

    // 열쇠 틀 (바뀐 때만)
    int n;
    int[] tick = new int[16];
    double[] x = new double[16], y = new double[16], z = new double[16];
    float[] yRot = new float[16], xRot = new float[16], body = new float[16], head = new float[16], walkPos = new float[16], walkSpeed = new float[16];
    byte[] pose = new byte[16], flags = new byte[16];
    private int lastEqualTick = -1;

    static final int CROUCH = 1, SPRINT = 2, PASSENGER = 4, INVISIBLE = 8;

    // 손에 든 것·입은 것 (바뀐 때만)
    final List<int[]> eqTicks = new ArrayList<>();
    final List<ItemStack[]> eq = new ArrayList<>();
    // 엔티티 데이터 (2초마다)
    final List<int[]> dataTicks = new ArrayList<>();
    final List<List<SynchedEntityData.DataValue<?>>> data = new ArrayList<>();

    private static final EquipmentSlot[] SLOTS = EquipmentSlot.values();

    Track(Entity e, int tickNow) {
        this.id = e.getId();
        this.uuid = e.getUUID();
        this.type = e.getType();
        this.living = e instanceof LivingEntity;
        this.player = e instanceof Player;
        this.profile = e instanceof Player p ? p.getGameProfile() : null;
        this.firstTick = tickNow;
        this.lastTick = tickNow;
        this.firstAge = e.tickCount;
    }

    /** 영상용 복사본: 만드는 동안에도 기록이 계속 쌓이고 오래된 것이 잘려 나가므로, 그때 모습을 따로 떼어 둔다. */
    private Track(Track o) {
        id = o.id;
        uuid = o.uuid;
        type = o.type;
        profile = o.profile;
        living = o.living;
        player = o.player;
        firstTick = o.firstTick;
        lastTick = o.lastTick;
        firstAge = o.firstAge;
        moved = o.moved;
        n = o.n;
        int m = Math.max(1, o.n);
        tick = Arrays.copyOf(o.tick, m);
        x = Arrays.copyOf(o.x, m);
        y = Arrays.copyOf(o.y, m);
        z = Arrays.copyOf(o.z, m);
        yRot = Arrays.copyOf(o.yRot, m);
        xRot = Arrays.copyOf(o.xRot, m);
        body = Arrays.copyOf(o.body, m);
        head = Arrays.copyOf(o.head, m);
        walkPos = Arrays.copyOf(o.walkPos, m);
        walkSpeed = Arrays.copyOf(o.walkSpeed, m);
        pose = Arrays.copyOf(o.pose, m);
        flags = Arrays.copyOf(o.flags, m);
        lastEqualTick = o.lastEqualTick;
        // 한 번 적은 장비·데이터는 바뀌지 않으므로 목록만 새로 만든다
        eqTicks.addAll(o.eqTicks);
        eq.addAll(o.eq);
        dataTicks.addAll(o.dataTicks);
        data.addAll(o.data);
    }

    Track copy() {
        return new Track(this);
    }

    void sample(Entity e, int t) {
        lastTick = t;
        double px = e.getX(), py = e.getY(), pz = e.getZ();
        float yr = e.getYRot(), xr = e.getXRot(), br = 0, hr = 0, wp = 0, ws = 0;
        if (e instanceof LivingEntity le) {
            br = le.yBodyRot;
            hr = le.yHeadRot;
            wp = le.walkAnimation.position();
            ws = le.walkAnimation.speed();
        }
        byte po = (byte) e.getPose().ordinal();
        byte fl = (byte) ((e.isCrouching() ? CROUCH : 0) | (e.isSprinting() ? SPRINT : 0) | (e.isPassenger() ? PASSENGER : 0) | (e.isInvisible() ? INVISIBLE : 0));
        if (n > 0) {
            int k = n - 1;
            boolean same = Math.abs(x[k] - px) < 1e-4 && Math.abs(y[k] - py) < 1e-4 && Math.abs(z[k] - pz) < 1e-4
                    && Math.abs(yRot[k] - yr) < 0.01f && Math.abs(xRot[k] - xr) < 0.01f && Math.abs(body[k] - br) < 0.01f
                    && Math.abs(head[k] - hr) < 0.01f && Math.abs(walkSpeed[k] - ws) < 1e-4 && Math.abs(walkPos[k] - wp) < 1e-4
                    && pose[k] == po && flags[k] == fl;
            if (same) {
                lastEqualTick = t;
                return;
            }
            moved = true;
            if (lastEqualTick > tick[k]) append(lastEqualTick, x[k], y[k], z[k], yRot[k], xRot[k], body[k], head[k], walkPos[k], walkSpeed[k], pose[k], flags[k]);
        }
        append(t, px, py, pz, yr, xr, br, hr, wp, ws, po, fl);
        lastEqualTick = -1;
    }

    private void append(int t, double px, double py, double pz, float yr, float xr, float br, float hr, float wp, float ws, byte po, byte fl) {
        if (n == tick.length) {
            int c = n * 2;
            tick = Arrays.copyOf(tick, c);
            x = Arrays.copyOf(x, c);
            y = Arrays.copyOf(y, c);
            z = Arrays.copyOf(z, c);
            yRot = Arrays.copyOf(yRot, c);
            xRot = Arrays.copyOf(xRot, c);
            body = Arrays.copyOf(body, c);
            head = Arrays.copyOf(head, c);
            walkPos = Arrays.copyOf(walkPos, c);
            walkSpeed = Arrays.copyOf(walkSpeed, c);
            pose = Arrays.copyOf(pose, c);
            flags = Arrays.copyOf(flags, c);
        }
        int k = n++;
        tick[k] = t;
        x[k] = px;
        y[k] = py;
        z[k] = pz;
        yRot[k] = yr;
        xRot[k] = xr;
        body[k] = br;
        head[k] = hr;
        walkPos[k] = wp;
        walkSpeed[k] = ws;
        pose[k] = po;
        flags[k] = fl;
    }

    void sampleEquipment(LivingEntity e, int t) {
        ItemStack[] last = eq.isEmpty() ? null : eq.get(eq.size() - 1);
        boolean changed = last == null;
        if (!changed) {
            for (int i = 0; i < SLOTS.length; i++) {
                if (!ItemStack.matches(last[i], e.getItemBySlot(SLOTS[i]))) {
                    changed = true;
                    break;
                }
            }
        }
        if (!changed) return;
        ItemStack[] now = new ItemStack[SLOTS.length];
        for (int i = 0; i < SLOTS.length; i++) now[i] = e.getItemBySlot(SLOTS[i]).copy();
        eqTicks.add(new int[]{t});
        eq.add(now);
    }

    void sampleData(Entity e, int t) {
        List<SynchedEntityData.DataValue<?>> v = e.getEntityData().getNonDefaultValues();
        dataTicks.add(new int[]{t});
        data.add(v == null ? List.of() : List.copyOf(v));
    }

    /** 오래된 기록 버리기: cut 보다 앞선 것은 cut 바로 앞 한 개만 남긴다. */
    void trim(int cut) {
        int drop = 0;
        while (drop + 1 < n && tick[drop + 1] <= cut) drop++;
        if (drop > 0) {
            int m = n - drop;
            System.arraycopy(tick, drop, tick, 0, m);
            System.arraycopy(x, drop, x, 0, m);
            System.arraycopy(y, drop, y, 0, m);
            System.arraycopy(z, drop, z, 0, m);
            System.arraycopy(yRot, drop, yRot, 0, m);
            System.arraycopy(xRot, drop, xRot, 0, m);
            System.arraycopy(body, drop, body, 0, m);
            System.arraycopy(head, drop, head, 0, m);
            System.arraycopy(walkPos, drop, walkPos, 0, m);
            System.arraycopy(walkSpeed, drop, walkSpeed, 0, m);
            System.arraycopy(pose, drop, pose, 0, m);
            System.arraycopy(flags, drop, flags, 0, m);
            n = m;
        }
        while (eqTicks.size() > 1 && eqTicks.get(1)[0] <= cut) {
            eqTicks.remove(0);
            eq.remove(0);
        }
        while (dataTicks.size() > 1 && dataTicks.get(1)[0] <= cut) {
            dataTicks.remove(0);
            data.remove(0);
        }
    }

    boolean alive(double tick) {
        return tick >= firstTick - 0.5 && tick <= lastTick + 0.5;
    }

    /** 시각(틱, 소수)의 자리·방향. out: x y z yRot xRot body head walkPos walkSpeed */
    void at(double t, double[] out) {
        int k = find(t);
        if (k < 0) k = 0;
        int j = Math.min(k + 1, n - 1);
        double a = j == k || tick[j] == tick[k] ? 0 : Math.max(0, Math.min(1, (t - tick[k]) / (tick[j] - tick[k])));
        out[0] = x[k] + (x[j] - x[k]) * a;
        out[1] = y[k] + (y[j] - y[k]) * a;
        out[2] = z[k] + (z[j] - z[k]) * a;
        out[3] = Mth.rotLerp((float) a, yRot[k], yRot[j]);
        out[4] = xRot[k] + (xRot[j] - xRot[k]) * a;
        out[5] = Mth.rotLerp((float) a, body[k], body[j]);
        out[6] = Mth.rotLerp((float) a, head[k], head[j]);
        out[7] = walkPos[k] + (walkPos[j] - walkPos[k]) * a;
        out[8] = walkSpeed[k] + (walkSpeed[j] - walkSpeed[k]) * a;
    }

    Pose poseAt(double t) {
        int k = Math.max(0, find(t));
        return Pose.values()[Math.max(0, Math.min(Pose.values().length - 1, pose[k]))];
    }

    int flagsAt(double t) {
        return flags[Math.max(0, find(t))];
    }

    ItemStack[] equipmentAt(double t) {
        ItemStack[] best = null;
        for (int i = 0; i < eq.size(); i++) {
            if (eqTicks.get(i)[0] <= t + 0.5 || best == null) best = eq.get(i);
            else break;
        }
        return best;
    }

    List<SynchedEntityData.DataValue<?>> dataAt(double t) {
        List<SynchedEntityData.DataValue<?>> best = null;
        for (int i = 0; i < data.size(); i++) {
            if (dataTicks.get(i)[0] <= t + 0.5 || best == null) best = data.get(i);
            else break;
        }
        return best;
    }

    /** t 이하인 마지막 열쇠 틀 (없으면 -1). */
    private int find(double t) {
        int lo = 0, hi = n - 1, ans = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (tick[mid] <= t) {
                ans = mid;
                lo = mid + 1;
            } else hi = mid - 1;
        }
        return ans;
    }

    static EquipmentSlot[] slots() {
        return SLOTS;
    }
}
