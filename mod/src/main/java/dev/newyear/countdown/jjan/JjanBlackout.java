package dev.newyear.countdown.jjan;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.decor.DecorSeat;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 블랙아웃: 만취한 채로 술을 더 마시면 확률로({@link JjanRules#blackoutChance}) 필름이 끊겨 쓰러졌다가 3초 뒤 눈을 깜빡이며 일어나고, 일어나면 술이 깬다.
 * 만취해도 더 마시지 않으면 쓰러지지 않으므로, 취한 채로 돌아다니며 놀 수 있다.
 * 서버가 때와 넘어지는 방향을 정해 둘레 모두에게 알리고, 자세(BlackoutPose)는 각자의 화면이 같은 시간표로 그린다.
 */
public final class JjanBlackout {
    /** 시간표(틱): 비틀거리다 바닥에 닿음 → 그대로 3초 → 깜빡이며 일어남. */
    public static final int LAND = 14, WAKE = LAND + 60, TOTAL = WAKE + 42;

    /** 서버 → 클라이언트: 이 사람이 쓰러진 지 age 틱 (−1 이면 끝). back = 뒤로 넘어짐, yaw = 넘어질 때 몸이 보는 쪽. */
    public record StateS2C(UUID player, int age, boolean back, float yaw) implements CustomPacketPayload {
        public static final Type<StateS2C> ID = new Type<>(ModReg.id("jjan_blackout"));
        public static final StreamCodec<RegistryFriendlyByteBuf, StateS2C> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, StateS2C::player, ByteBufCodecs.VAR_INT, StateS2C::age,
                ByteBufCodecs.BOOL, StateS2C::back, ByteBufCodecs.FLOAT, StateS2C::yaw, StateS2C::new);
        @Override public Type<? extends CustomPacketPayload> type() { return ID; }
    }

    private record Out(long start, ServerLevel level, boolean back, float yaw) {}

    private static final Map<UUID, Out> OUT = new HashMap<>();
    /** 삼키고 나서 쓰러지기까지 (틱). */
    private static final int SWALLOW = 30;
    /** 필름이 끊기기로 정해진 사람 → 쓰러질 수 있는 가장 이른 때. 마시는 동작이 끝나고 쓰러질 수 있는 곳(물속·공중·탈것이 아닌)에 오면 쓰러진다. */
    private static final Map<UUID, Long> DUE = new HashMap<>();

    private JjanBlackout() {}

    public static boolean isOut(Player p) {
        return OUT.containsKey(p.getUUID());
    }

    /** 방금 마신 술로 필름이 끊긴다. */
    static void due(ServerPlayer p) {
        DUE.putIfAbsent(p.getUUID(), p.level().getGameTime() + SWALLOW);
    }

    static void init() {
        PayloadTypeRegistry.clientboundPlay().register(StateS2C.ID, StateS2C.CODEC);
        EntityTrackingEvents.START_TRACKING.register((entity, watcher) -> {
            Out o = OUT.get(entity.getUUID());
            if (o != null) ServerPlayNetworking.send(watcher, new StateS2C(entity.getUUID(), age(o), o.back, o.yaw));
        });
        // 쓰러져 있는 동안은 아무것도 만지지 못한다
        UseBlockCallback.EVENT.register((p, w, h, hit) -> guard(p));
        UseItemCallback.EVENT.register((p, w, h) -> guard(p));
        UseEntityCallback.EVENT.register((p, w, h, e, hit) -> guard(p));
        AttackBlockCallback.EVENT.register((p, w, h, pos, d) -> guard(p));
        AttackEntityCallback.EVENT.register((p, w, h, e, hit) -> guard(p));
    }

    private static InteractionResult guard(Player p) {
        return p instanceof ServerPlayer && isOut(p) ? InteractionResult.FAIL : InteractionResult.PASS;
    }

    private static int age(Out o) {
        return (int) (o.level.getGameTime() - o.start);
    }

    static void clear() {
        OUT.clear();
        DUE.clear();
    }

    static void forget(UUID id) {
        OUT.remove(id);
        DUE.remove(id);
    }

    static void tick(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            UUID id = p.getUUID();
            if (OUT.containsKey(id)) continue;
            Long due = DUE.get(id);
            if (due == null) continue;
            if (JjanRules.stage(JjanService.displayed(id)) < 4) DUE.remove(id);   // 못 쓰러진 채로 깼다
            else if (p.level().getGameTime() >= due && !JjanService.busy(p) && ready(p)) fall(p);
        }
        for (Iterator<Map.Entry<UUID, Out>> it = OUT.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Out> e = it.next();
            Out o = e.getValue();
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null) {
                it.remove();
                continue;
            }
            int age = age(o);
            if (age == LAND) {
                o.level.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.PLAYER_BIG_FALL, SoundSource.PLAYERS, 0.8f, 0.8f);
                Vec3 at = p.position().add(dir(o.yaw).scale(o.back ? -1 : 1));
                o.level.sendParticles(ParticleTypes.POOF, at.x, at.y + 0.1, at.z, 6, 0.35, 0.02, 0.35, 0.01);
            }
            if (age >= 0 && age < TOTAL && !p.isDeadOrDying() && p.level() == o.level && !p.isSpectator()) continue;
            it.remove();
            send(p, new StateS2C(p.getUUID(), -1, o.back, o.yaw));
            JjanService.soberUp(p);
        }
    }

    /** 지금 쓰러져도 되는지. 짠 의자나 꾸미기 의자에 앉아 있으면 먼저 의자에서 떨어진다. */
    private static boolean ready(ServerPlayer p) {
        if (p.isDeadOrDying() || p.isSpectator() || p.isSleeping() || p.getAbilities().flying || p.isFallFlying() || p.isInWater() || p.isInLava()) return false;
        if (p.isPassenger()) {
            if (p.getVehicle() instanceof JjanSeatEntity || p.getVehicle() instanceof DecorSeat) p.stopRiding();
            return false;
        }
        return p.onGround();
    }

    private static void fall(ServerPlayer p) {
        DUE.remove(p.getUUID());
        if (p.containerMenu != p.inventoryMenu) p.closeContainer();
        ServerLevel level = p.level();
        // 누울 자리가 넓은 쪽으로: 지금 보는 방향의 앞뒤를 먼저, 막혔으면 돌아서 넘어진다
        boolean backFirst = p.getRandom().nextBoolean(), back = backFirst;
        float yaw = p.getYRot();
        double best = -1;
        for (int turn : new int[]{0, 45, -45, 90, -90}) {
            for (int k = 0; k < 2; k++) {
                boolean b = (k == 0) == backFirst;
                double s = room(level, p, dir(p.getYRot() + turn).scale(b ? -1 : 1)) - Math.abs(turn) * 0.001;
                if (s > best) {
                    best = s;
                    back = b;
                    yaw = p.getYRot() + turn;
                }
            }
        }
        yaw = Mth.wrapDegrees(yaw);
        OUT.put(p.getUUID(), new Out(level.getGameTime(), level, back, yaw));
        send(p, new StateS2C(p.getUUID(), 0, back, yaw));
    }

    private static Vec3 dir(float yaw) {
        return Vec3.directionFromRotation(0, yaw);
    }

    /** 이쪽으로 누우면 몸이 놓일 네 곳 가운데 비어 있고 바닥이 있는 곳의 수. 막히면 그 너머는 세지 않는다. */
    private static double room(ServerLevel level, ServerPlayer p, Vec3 d) {
        double n = 0;
        for (int i = 1; i <= 4; i++) {
            Vec3 c = p.position().add(d.scale(i * 0.48));
            if (!level.noCollision(p, AABB.ofSize(c.add(0, 0.35, 0), 0.45, 0.5, 0.45))) break;
            n += level.noCollision(p, AABB.ofSize(c.add(0, -0.15, 0), 0.4, 0.2, 0.4)) ? 0.4 : 1;
        }
        return n;
    }

    private static void send(ServerPlayer p, StateS2C msg) {
        ServerPlayNetworking.send(p, msg);
        for (ServerPlayer o : PlayerLookup.tracking(p)) if (o != p) ServerPlayNetworking.send(o, msg);
    }
}
