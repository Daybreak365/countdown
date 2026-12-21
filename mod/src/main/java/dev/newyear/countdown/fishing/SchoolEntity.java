package dev.newyear.countdown.fishing;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * 물고기 떼: 낚시하는 사람 가까운 물에 3 ~ 5분마다 나타나 LIFE 틱 동안 머문다. 그 위에 찌를 던지면 빨리 물고 귀한 물고기가 더 문다.
 * 저장하지 않는다. 그림자와 튀는 물고기는 클라이언트가 그린다.
 */
public class SchoolEntity extends Entity {
    public static final int LIFE = 20 * 75;
    /** 떼 가운데에서 이 거리 안이면 떼 위다. */
    public static final double RADIUS = 2.6;
    private static final Map<UUID, Long> NEXT = new HashMap<>();

    public int life;

    public SchoolEntity(EntityType<? extends SchoolEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
        noPhysics = true;
    }

    static boolean near(Entity e) {
        for (SchoolEntity s : e.level().getEntitiesOfClass(SchoolEntity.class, e.getBoundingBox().inflate(RADIUS + 1))) {
            double dx = s.getX() - e.getX(), dz = s.getZ() - e.getZ();
            if (dx * dx + dz * dz < RADIUS * RADIUS) return true;
        }
        return false;
    }

    /** 1초에 한 번, 찌를 담가 둔 사람마다 때가 됐으면 떼를 부른다. */
    static void spawnNearAnglers(MinecraftServer server) {
        if (server.getTickCount() % 20 != 0) return;
        if (NEXT.size() > 256) NEXT.clear();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            FloatEntity f = FloatEntity.of(p);
            if (f == null || f.phase() == FloatEntity.FLY) continue;
            ServerLevel level = p.level();
            long now = level.getGameTime();
            RandomSource r = level.getRandom();
            Long at = NEXT.get(p.getUUID());
            if (at == null || at > now + 20 * 400) {
                NEXT.put(p.getUUID(), now + 20 * (50 + r.nextInt(50)));
            } else if (now >= at) {
                if (!level.getEntitiesOfClass(SchoolEntity.class, f.getBoundingBox().inflate(40)).isEmpty()) NEXT.put(p.getUUID(), now + 20 * 60);
                else if (spawn(level, p, f, r)) NEXT.put(p.getUUID(), now + 20 * (180 + r.nextInt(120)));
            }
        }
    }

    private static boolean spawn(ServerLevel level, ServerPlayer p, FloatEntity f, RandomSource r) {
        for (int i = 0; i < 16; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 4 + r.nextDouble() * 8;
            Vec3 at = new Vec3(f.getX() + Math.cos(a) * d, f.getY(), f.getZ() + Math.sin(a) * d);
            double away = Math.sqrt(p.distanceToSqr(at));
            if (away < 4 || away > 16) continue;
            BlockPos cell = BlockPos.containing(at.x, at.y - 0.1, at.z);
            int wet = 0;
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos q = cell.offset(dx, 0, dz);
                    if (FloatEntity.isWater(level, q) && level.getBlockState(q.above()).isAir()) wet++;
                }
            }
            if (wet < 22 || !FloatEntity.isWater(level, cell.below())) continue;
            SchoolEntity s = new SchoolEntity(Fishing.SCHOOL, level);
            s.setPos(at);
            level.addFreshEntity(s);
            return true;
        }
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        life++;
        if (level() instanceof ServerLevel level) {
            if (life > LIFE || !FloatEntity.isWater(level, BlockPos.containing(getX(), getY() - 0.1, getZ()))) discard();
            return;
        }
        // 물거품과 잔물결
        for (int i = 0; i < 2; i++) {
            double a = random.nextDouble() * Math.PI * 2, d = Math.sqrt(random.nextDouble()) * (RADIUS - 0.4);
            double x = getX() + Math.cos(a) * d, z = getZ() + Math.sin(a) * d;
            if (random.nextInt(3) != 0) level().addParticle(ParticleTypes.FISHING, x, getY() + 0.02, z, 0, 0.01, 0);
            else level().addParticle(ParticleTypes.BUBBLE, x, getY() - 0.3, z, 0, 0.05, 0);
        }
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 80 * 80;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {}

    @Override
    protected void readAdditionalSaveData(ValueInput in) {}

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {}

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    public boolean isPickable() {
        return false;
    }
}
