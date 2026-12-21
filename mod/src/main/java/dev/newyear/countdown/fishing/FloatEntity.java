package dev.newyear.countdown.fishing;

import dev.newyear.countdown.fishing.FishPackets.BiteS2C;
import dev.newyear.countdown.fishing.FishPackets.InputC2S;
import dev.newyear.countdown.fishing.FishPackets.LostS2C;
import dev.newyear.countdown.fishing.FishRules.Kind;
import dev.newyear.countdown.fishing.FishRules.Rod;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 던진 찌 하나와 그 물속 일 (서버 권위). 낚시꾼마다 하나뿐이고 저장하지 않는다.
 *
 * <p>FLY 날아감 → WAIT 기다림 → APPROACH 그림자가 다가와 건드림 → BITE 물었다 → FIGHT 줄다리기 → LAND 물 밖으로 뛰어오름, 또는 LOST 놓침.
 * 줄다리기는 낚시꾼의 화면이 먼저 계산하고 보내 온 입력을 서버가 똑같이 다시 계산한다(FishFight). 서버는 실제로 흐른 시간보다 앞선 입력을 받지 않는다.
 */
public class FloatEntity extends Entity {
    public static final byte FLY = 0, WAIT = 1, APPROACH = 2, BITE = 3, FIGHT = 4, LAND = 5, LOST = 6;
    private static final EntityDataAccessor<Integer> OWNER = SynchedEntityData.defineId(FloatEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> PHASE = SynchedEntityData.defineId(FloatEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(FloatEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LENGTH = SynchedEntityData.defineId(FloatEntity.class, EntityDataSerializers.INT);
    /** 툭툭 건드린 횟수 (바뀔 때마다 찌가 까딱인다). */
    private static final EntityDataAccessor<Integer> NIBBLES = SynchedEntityData.defineId(FloatEntity.class, EntityDataSerializers.INT);
    /** 줄 팽팽함 (남에게 보일 때 쓴다). */
    private static final EntityDataAccessor<Float> TENSION = SynchedEntityData.defineId(FloatEntity.class, EntityDataSerializers.FLOAT);

    private static final double GRAVITY = 0.055;
    /** 지연이 있는 사람을 위해 입질을 더 열어 두는 틱. */
    private static final int LATE = 16;
    /** 물고기가 물 밖으로 뛰어 손에 닿기까지. */
    public static final int LAND_TICKS = 26;
    private static final int LOST_TICKS = 8;

    /** 서버: 낚시꾼마다 지금 찌. */
    private static final Map<UUID, FloatEntity> ACTIVE = new HashMap<>();
    /** 클라이언트: 주인 엔티티 번호마다 찌. */
    private static final Map<Integer, FloatEntity> SHOWN = new ConcurrentHashMap<>();

    private @Nullable ServerPlayer owner;
    private Rod rod = Rod.WINTER;
    /** 이 상태가 된 뒤 흐른 틱 (서버·클라이언트가 저마다 센다). */
    public int phaseTicks;
    private int biteAt, approachAt;
    private int[] nibbleAt = {};
    private @Nullable Kind kind;
    private int mm;
    private long seed;
    private final SplittableRandom rng = new SplittableRandom();

    private @Nullable FishFight fight;
    private @Nullable Path path;
    private final ArrayDeque<Byte> inputs = new ArrayDeque<>();
    private int starved;

    /** 클라이언트: 마지막으로 까딱인 뒤 흐른 틱. */
    public int nibbleTicks = 1000;

    public FloatEntity(EntityType<? extends FloatEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
        noPhysics = true;
    }

    // ------------------------------------------------------------------ 찾기·값

    /** 이 사람이 물에 담가 둔 찌. 없거나 이미 낚아 올리는(놓친) 중이면 null: 그때는 다시 던질 수 있다. */
    public static @Nullable FloatEntity of(Player p) {
        FloatEntity f = p.level().isClientSide() ? SHOWN.get(p.getId()) : ACTIVE.get(p.getUUID());
        return f != null && !f.isRemoved() && f.level() == p.level() && f.phase() < LAND ? f : null;
    }

    public byte phase() {
        return entityData.get(PHASE);
    }

    public int ownerId() {
        return entityData.get(OWNER);
    }

    public @Nullable Kind kind() {
        int k = entityData.get(KIND);
        return k < 0 || k >= FishRules.KINDS.length ? null : FishRules.KINDS[k];
    }

    public int length() {
        return entityData.get(LENGTH);
    }

    public float tension() {
        return entityData.get(TENSION);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(OWNER, -1);
        b.define(PHASE, FLY);
        b.define(KIND, -1);
        b.define(LENGTH, 0);
        b.define(NIBBLES, 0);
        b.define(TENSION, 0f);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (!level().isClientSide()) return;
        if (PHASE.equals(key)) {
            phaseTicks = 0;
            if (phase() >= LAND) SHOWN.remove(ownerId(), this);
        }
        if (NIBBLES.equals(key)) nibbleTicks = 0;
        if (OWNER.equals(key) && ownerId() >= 0) SHOWN.put(ownerId(), this);
    }

    private void phase(byte p) {
        entityData.set(PHASE, p);
        phaseTicks = 0;
        if (p >= LAND && owner != null) ACTIVE.remove(owner.getUUID(), this);
    }

    // ------------------------------------------------------------------ 던지기

    /** 힘 0 ~ 1 로 던질 수 있는 가장 먼 거리(칸). */
    public static double range(Rod rod, float power) {
        return 3.5 + (rod.cast - 3.5) * power;
    }

    /** 던진다. 조준점이 닿는 물(힘으로 정해지는 거리 안)로 정확히 날아가고, 더 먼 곳을 보면 그 방향으로 갈 수 있는 만큼 날아간다. */
    static void launch(ServerPlayer p, Rod rod, float power) {
        ServerLevel level = p.level();
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        Vec3 flat = flat(p);
        Vec3 to = target(p, range(rod, power));
        Vec3 from = eye.add(look.scale(0.5)).add(-flat.z * 0.3, 0.1, flat.x * 0.3);
        FloatEntity f = new FloatEntity(Fishing.FLOAT, level);
        f.owner = p;
        f.rod = rod;
        f.setPos(from);
        double dx = to.x - from.x, dy = to.y - from.y, dz = to.z - from.z;
        int n = (int) Math.max(7, 6 + Math.sqrt(dx * dx + dz * dz) * 0.72);
        f.setDeltaMovement(dx / n, (dy + GRAVITY * n * (n - 1) / 2) / n, dz / n);
        f.entityData.set(OWNER, p.getId());
        ACTIVE.put(p.getUUID(), f);
        level.addFreshEntity(f);
        level.playSound(null, p.getX(), p.getEyeY(), p.getZ(), Fishing.CAST, SoundSource.PLAYERS, 0.8f, 0.95f + (float) f.rng.nextDouble() * 0.1f);
    }

    private static Vec3 flat(Player p) {
        Vec3 look = p.getLookAngle(), flat = new Vec3(look.x, 0, look.z);
        return flat.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, p.getYRot()) : flat.normalize();
    }

    /** 조준점에 닿는 물이나 땅 (reach 칸 안). 없으면 null. */
    public static @Nullable Vec3 aimed(Player p, double reach) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        BlockHitResult hit = p.level().clip(new ClipContext(eye, eye.add(look.scale(reach)), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
        return hit.getType() == HitResult.Type.MISS ? null : hit.getLocation();
    }

    /** 찌가 떨어질 자리: 조준점의 물이나 땅, 멀면 range 만큼 앞의 수면. */
    private static Vec3 target(Player p, double range) {
        Vec3 eye = p.getEyePosition(), aim = aimed(p, range + 6);
        if (aim != null && aim.subtract(eye).horizontalDistance() <= range) return aim.add(0, -0.02, 0);
        Vec3 far = eye.add(flat(p).scale(range));
        BlockHitResult down = p.level().clip(new ClipContext(far.add(0, 1, 0), far.add(0, -30, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, p));
        return down.getType() == HitResult.Type.MISS ? far.add(0, -3, 0) : down.getLocation().add(0, -0.02, 0);
    }

    // ------------------------------------------------------------------ 물 살피기

    static boolean isWater(BlockGetter level, BlockPos p) {
        return level.getFluidState(p).is(FluidTags.WATER);
    }

    /** 이 칸을 지나는 물기둥의 수면 높이. */
    private static double surface(Level level, BlockPos p) {
        BlockPos.MutableBlockPos q = p.mutable();
        while (isWater(level, q.above()) && q.getY() < p.getY() + 16) q.move(0, 1, 0);
        FluidState s = level.getFluidState(q);
        return q.getY() + s.getHeight(level, q);
    }

    private FishRules.Water survey() {
        Level level = level();
        BlockPos at = BlockPos.containing(getX(), getY() - 0.1, getZ());
        int open = 0, ice = 0, depth = 0;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                BlockPos q = at.offset(dx, 0, dz);
                if (level.getBlockState(q).is(BlockTags.ICE)) {
                    ice++;
                    open++;
                } else if (isWater(level, q)) open++;
            }
        }
        while (depth < 12 && isWater(level, at.below(depth))) depth++;
        var biome = level.getBiome(at);
        FishRules.Place place = ice >= 8 ? FishRules.Place.ICE
                : biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_BEACH) ? FishRules.Place.SEA : FishRules.Place.FRESH;
        return new FishRules.Water(place, night(level), depth, open, SchoolEntity.near(this));
    }

    public static boolean night(Level level) {
        long t = Math.floorMod(level.getOverworldClockTime(), 24000L);
        return t >= 13000 && t < 23000;
    }

    // ------------------------------------------------------------------ 진행

    @Override
    public void tick() {
        super.tick();
        phaseTicks++;
        nibbleTicks++;
        if (!(level() instanceof ServerLevel level)) {
            if (ownerId() >= 0 && phase() < LAND && SHOWN.get(ownerId()) != this) SHOWN.put(ownerId(), this);
            return;
        }
        ServerPlayer p = owner;
        double far = rod.cast + 14;
        if (p == null || p.isRemoved() || !p.isAlive() || p.level() != level || p.isSpectator()
                || phase() < LAND && WinterRodItem.hand(p) == null || distanceToSqr(p) > far * far) {
            discard();
            return;
        }
        switch (phase()) {
            case FLY -> fly(level);
            case WAIT -> {
                if (phaseTicks >= approachAt) approach();
            }
            case APPROACH -> {
                for (int t : nibbleAt) {
                    if (t != phaseTicks) continue;
                    entityData.set(NIBBLES, entityData.get(NIBBLES) + 1);
                    sound(Fishing.NIBBLE, 0.7f, 0.9f + (float) rng.nextDouble() * 0.2f);
                    level.sendParticles(ParticleTypes.FISHING, getX(), getY() + 0.02, getZ(), 4, 0.1, 0, 0.1, 0.01);
                }
                if (phaseTicks >= biteAt) bite(p);
            }
            case BITE -> {
                if (phaseTicks > window() + LATE) schedule(0.7);
            }
            case FIGHT -> struggle(level, p);
            case LAND -> {
                if (phaseTicks >= LAND_TICKS) discard();
            }
            default -> {
                if (phaseTicks >= LOST_TICKS) discard();
            }
        }
    }

    private void sound(SoundEvent s, float volume, float pitch) {
        level().playSound(null, getX(), getY(), getZ(), s, SoundSource.PLAYERS, volume, pitch);
    }

    private void fly(ServerLevel level) {
        Vec3 pos = position(), v = getDeltaMovement(), next = pos.add(v);
        BlockHitResult hit = level.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this));
        boolean miss = hit.getType() == HitResult.Type.MISS;
        BlockPos cell = miss ? BlockPos.containing(next) : hit.getBlockPos();
        if (miss && !isWater(level, cell)) {
            setPos(next);
            setDeltaMovement(v.x, v.y - GRAVITY, v.z);
            if (phaseTicks > 120) discard();
            return;
        }
        Vec3 at = miss ? next : hit.getLocation();
        setDeltaMovement(Vec3.ZERO);
        if (isWater(level, cell)) {
            setPos(at.x, surface(level, cell), at.z);
            sound(Fishing.PLOP, 0.9f, 0.95f + (float) rng.nextDouble() * 0.1f);
            level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.05, getZ(), 14, 0.12, 0.02, 0.12, 0.1);
            schedule(1);
        } else {
            setPos(at);
            lost("dry");
        }
    }

    /** 다음 물고기를 기다린다. hurry 가 작을수록 빨리 온다. */
    private void schedule(double hurry) {
        FishRules.Water water = survey();
        phase(WAIT);
        entityData.set(KIND, -1);
        approachAt = Math.max(8, (int) (FishRules.pickWait(water, rng) * hurry) - FishRules.APPROACH);
    }

    private void approach() {
        kind = FishRules.pickKind(survey(), rng);
        mm = FishRules.pickLength(kind, rng);
        entityData.set(KIND, kind.ordinal());
        entityData.set(LENGTH, mm);
        // 그림자가 다가온 뒤 0 ~ 3번 건드리다 문다
        double x = rng.nextDouble();
        int n = x < 0.25 ? 0 : x < 0.6 ? 1 : x < 0.87 ? 2 : 3, t = 25;
        nibbleAt = new int[n];
        for (int i = 0; i < n; i++) {
            nibbleAt[i] = t;
            t += 9 + rng.nextInt(9);
        }
        biteAt = t + rng.nextInt(4);
        phase(APPROACH);
    }

    private int window() {
        return FishRules.BITE + rod.bite;
    }

    /** 물고기의 힘: 같은 종류라도 큰 놈이 조금 더 세다. */
    private float power() {
        return kind == null ? 0.3f : Math.min(0.98f, kind.power * (0.94f + 0.06f * mm / kind.length));
    }

    private void bite(ServerPlayer p) {
        phase(BITE);
        seed = rng.nextLong();
        sound(Fishing.BITE, 1f, 0.95f + (float) rng.nextDouble() * 0.1f);
        ((ServerLevel) level()).sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.05, getZ(), 10, 0.15, 0.02, 0.15, 0.1);
        ServerPlayNetworking.send(p, new BiteS2C(getId(), seed, power(), window()));
    }

    /** 챘다. reaction 은 입질을 보고 걸린 틱, 입질이 아니었으면 -1. */
    void strike(int reaction) {
        if (owner == null) return;
        switch (phase()) {
            case WAIT -> discard();
            case APPROACH -> {
                sound(Fishing.HOOK, 0.6f, 1.1f);
                tell("early");
                schedule(0.8);
            }
            case BITE -> {
                sound(Fishing.HOOK, 0.9f, 1f);
                if (reaction < 0 || reaction > window()) {
                    if (reaction < 0) tell("early");
                    schedule(0.7);
                    return;
                }
                fight = new FishFight(seed, power(), rod, reaction <= FishRules.PERFECT);
                path = new Path(level(), position(), owner.position());
                inputs.clear();
                starved = 0;
                phase(FIGHT);
            }
            default -> {
            }
        }
    }

    void input(byte[] in) {
        if (phase() == FIGHT && inputs.size() < 400) for (byte b : in) inputs.add(b);
    }

    private void struggle(ServerLevel level, ServerPlayer p) {
        if (fight == null || path == null || kind == null) {
            discard();
            return;
        }
        // 흐른 시간보다 0.6초 넘게 앞서지 못한다
        int limit = phaseTicks + 12, before = fight.ticks();
        while (!inputs.isEmpty() && fight.ticks() < limit && fight.result() == FishFight.Result.GOING) {
            byte b = inputs.poll();
            fight.tick(InputC2S.reel(b), InputC2S.lean(b));
        }
        starved = fight.ticks() == before ? starved + 1 : 0;
        setPos(path.at(level, fight.dist(), fight.side()));
        float t = Math.round(fight.tension() * 20) / 20f;
        if (t != entityData.get(TENSION)) entityData.set(TENSION, t);
        if (fight.running() && phaseTicks % 3 == 0) level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.05, getZ(), 5, 0.2, 0.02, 0.2, 0.1);
        switch (fight.result()) {
            case LANDED -> land(level, p);
            case SNAPPED -> {
                sound(Fishing.SNAP, 1f, 1f);
                lost("snapped");
            }
            case UNHOOKED -> lost("unhooked");
            case SPOOLED -> {
                sound(Fishing.SNAP, 0.8f, 0.85f);
                lost("spooled");
            }
            default -> {
                if (starved > 100) lost("unhooked");
            }
        }
    }

    private void tell(String reason) {
        if (owner != null) ServerPlayNetworking.send(owner, new LostS2C(reason));
    }

    private void lost(String reason) {
        tell(reason);
        phase(LOST);
    }

    private void land(ServerLevel level, ServerPlayer p) {
        phase(LAND);
        sound(Fishing.SPLASH, 1f, 1.15f - Math.min(0.4f, mm / 3000f));
        level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.1, getZ(), 24 + mm / 20, 0.25, 0.1, 0.25, 0.25);
        Angling.caught(level, p, this, Catch.of(kind, mm));
    }

    // ------------------------------------------------------------------ 줄다리기 자리

    /** 물고기가 끌고 다니는 길: 챈 자리에서 낚시꾼 쪽 물가까지. 서버와 화면이 같은 셈을 한다. */
    public static final class Path {
        private final Vec3 hook, from;
        private final double near, length;

        public Path(Level level, Vec3 hook, Vec3 angler) {
            this.hook = hook;
            this.from = new Vec3(angler.x, hook.y, angler.z);
            this.length = Math.max(0.5, hook.subtract(from).horizontalDistance());
            double n = 1;
            for (double t = 0.95; t * length > 0.8; t -= 0.05) {
                if (!wet(level, from.lerp(hook, t))) break;
                n = t;
            }
            near = n;
        }

        private static boolean wet(Level level, Vec3 p) {
            return isWater(level, BlockPos.containing(p.x, p.y - 0.1, p.z));
        }

        public Vec3 at(Level level, float dist, float side) {
            double t = near + (1 - near) * dist;
            Vec3 dir = hook.subtract(from).scale(1 / length);
            Vec3 right = new Vec3(-dir.z, 0, dir.x);
            double off = side * Math.min(3, length * 0.4) * (0.3 + 0.7 * Math.min(1, dist));
            for (int i = 0; i < 6; i++) {
                Vec3 p = from.lerp(hook, t).add(right.scale(off));
                if (wet(level, p)) return p;
                off *= 0.5;
                if (i >= 3) {
                    off = 0;
                    t = Mth.lerp(0.5, t, 1);
                }
            }
            return hook;
        }
    }

    // ------------------------------------------------------------------ 엔티티 기본

    @Override
    public void remove(RemovalReason reason) {
        super.remove(reason);
        if (level().isClientSide()) SHOWN.remove(ownerId(), this);
        else if (owner != null) ACTIVE.remove(owner.getUUID(), this);
    }

    @Override
    protected InterpolationHandler createInterpolationHandler() {
        return LinearInterpolationHandler.create(this);
    }

    @Override
    public boolean shouldRenderAtSqrDistance(double d) {
        return d < 80 * 80;
    }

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

    @Override
    public boolean isPushable() {
        return false;
    }
}
