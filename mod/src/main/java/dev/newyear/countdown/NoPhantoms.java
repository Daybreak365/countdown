package dev.newyear.countdown;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Phantom;

/**
 * 팬텀 없음. 새로 생기는 건 PhantomSpawnerMixin 이 막고, 월드에 이미 있거나 알·명령으로 나온 팬텀은 불러오는 대로 치운다.
 * 불러오는 도중에 지우지 않고 그 틱이 끝날 때 지운다.
 */
public final class NoPhantoms {
    private static final List<Entity> PENDING = new ArrayList<>();

    private NoPhantoms() {
    }

    public static void init() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, level) -> {
            if (entity instanceof Phantom) PENDING.add(entity);
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (PENDING.isEmpty()) return;
            for (Entity e : PENDING) if (!e.isRemoved()) e.discard();
            PENDING.clear();
        });
    }
}
