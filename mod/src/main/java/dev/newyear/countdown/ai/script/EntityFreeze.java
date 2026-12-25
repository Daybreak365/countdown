package dev.newyear.countdown.ai.script;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * 몹을 잠깐 제자리에 멈춘다 (시간정지 같은 소원). 몹의 AI 를 끄는 값은 월드에 저장되므로 꼬리표를 함께 달아 두고,
 * 멈춘 채로 청크가 내려가거나 서버가 꺼졌던 몹은 다시 불러올 때 풀어 준다.
 */
public final class EntityFreeze {
    private EntityFreeze() {}

    public static final String TAG = "newyear_frozen";
    public static final int MAX_TICKS = 60 * 20;

    private static final Map<UUID, Long> until = new HashMap<>();
    private static final Map<UUID, Entity> held = new HashMap<>();

    /** 멈췄으면 true. 원래 움직이지 않는 몹(AI 꺼짐)과 엔더 드래곤은 건드리지 않는다. */
    public static boolean freeze(Mob m, int ticks, long now) {
        boolean ours = m.entityTags().contains(TAG);
        if (!ours && m.isNoAi() || m instanceof EnderDragon) return false;
        long end = now + Math.max(1, Math.min(MAX_TICKS, ticks));
        until.merge(m.getUUID(), end, Math::max);
        held.put(m.getUUID(), m);
        m.addTag(TAG);
        m.setNoAi(true);
        m.setDeltaMovement(Vec3.ZERO);
        if (m instanceof Creeper c) c.setSwellDir(-1);   // 부풀던 크리퍼가 멈춘 채 터지지 않게
        return true;
    }

    public static void tick(long now) {
        if (until.isEmpty()) return;
        for (Iterator<Map.Entry<UUID, Long>> it = until.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Long> e = it.next();
            if (now < e.getValue()) continue;
            it.remove();
            Entity m = held.remove(e.getKey());
            if (m != null && !m.isRemoved()) thaw(m);
        }
    }

    /** 불러온 몹: 아직 멈출 시간이 남았으면 이어서, 아니면 풀어 준다. */
    public static void loaded(Entity e) {
        if (!(e instanceof Mob) || !e.entityTags().contains(TAG)) return;
        if (until.containsKey(e.getUUID())) held.put(e.getUUID(), e);
        else thaw(e);
    }

    private static void thaw(Entity e) {
        e.removeTag(TAG);
        if (e instanceof Mob m) m.setNoAi(false);
    }

    /** 서버가 멈출 때: 저장되기 전에 모두 풀어 준다. */
    public static void clear() {
        for (Entity e : held.values()) if (!e.isRemoved()) thaw(e);
        held.clear();
        until.clear();
    }
}
