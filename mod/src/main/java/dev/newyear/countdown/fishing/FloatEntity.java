package dev.newyear.countdown.fishing;

import dev.newyear.countdown.fishing.FishPackets.BiteS2C;
import dev.newyear.countdown.fishing.FishPackets.InputC2S;
import dev.newyear.countdown.fishing.FishPackets.LostS2C;
import dev.newyear.countdown.fishing.FishRules.Kind;
import java.util.ArrayDeque;
import java.util.List;
import java.util.SplittableRandom;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 바닐라 낚싯대로 던진 찌와 그 물속 일 (서버 권위). 날아가는 동안과 몹·아이템에 걸렸을 때는 바닐라 그대로이고(FishingHook), 물에 떨어지면 여기서 맡는다.
 *
 * <p>FLY 날아감(바닐라) → WAIT 기다림 → APPROACH 그림자가 다가와 건드림 → BITE 물었다 → FIGHT 줄다리기 → LAND 물 밖으로 뛰어오름, 또는 LOST 놓침.
 * 줄다리기는 낚시꾼의 화면이 먼저 계산하고 보내 온 입력을 서버가 똑같이 다시 계산한다(FishFight). 서버는 실제로 흐른 시간보다 앞선 입력을 받지 않는다.
 */
public class FloatEntity extends FishingHook {
    public static final byte FLY = 0, WAIT = 1, APPROACH = 2, BITE = 3, FIGHT = 4, LAND = 5, LOST = 6;
    private static final EntityDataAccessor<Byte> PHASE = SynchedEntityData.defineId(FloatEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(FloatEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> LENGTH = SynchedEntityData.defineId(FloatEntity.class, EntityDataSerializers.INT);
    /** 툭툭 건드린 횟수 (바뀔 때마다 찌가 까딱인다). */
    private static final EntityDataAccessor<Integer> NIBBLES = SynchedEntityData.defineId(FloatEntity.class, EntityDataSerializers.INT);
    /** 줄 팽팽함, 당긴 횟수, 물고기의 움직임 (남에게 보일 때 쓴다). */
    private static final EntityDataAccessor<Float> TENSION = SynchedEntityData.defineId(FloatEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> HEAVES = SynchedEntityData.defineId(FloatEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Byte> MOVE = SynchedEntityData.defineId(FloatEntity.class, EntityDataSerializers.BYTE);

    /** 지연이 있는 사람을 위해 입질을 더 열어 두는 틱. */
    private static final int LATE = 16;
    /** 물고기가 물 밖으로 뛰어 손에 닿기까지. */
    public static final int LAND_TICKS = 26;
    private static final int LOST_TICKS = 8;

    /** 낚싯대에 걸린 바다의 행운과 미끼 단계. */
    private int charm, lure;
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

    /** 클라이언트: 마지막으로 까딱인 뒤, 당긴 뒤, 움직임이 바뀐 뒤 흐른 틱. */
    public int nibbleTicks = 1000, heaveTicks = 1000, moveTicks = 1000;

    public FloatEntity(EntityType<? extends FloatEntity> type, Level level) {
        super(type, level);
    }

    /** 바닐라와 똑같은 빠르기로 던진 찌 (FishingRodItemMixin 이 바닐라 찌 대신 넣는다). */
    public static FloatEntity cast(Player p, Level level, int luck, int lureSpeed) {
        FloatEntity f = new FloatEntity(Fishing.FLOAT, level);
        f.charm = luck;
        f.lure = lureSpeed / 100;
        f.setOwner(p);
        float yaw = p.getYRot(), pitch = p.getXRot();
        double cos = Math.cos(Math.toRadians(-yaw) - Math.PI), sin = Math.sin(Math.toRadians(-yaw) - Math.PI);
        f.snapTo(p.getX() - sin * 0.3, p.getEyeY(), p.getZ() - cos * 0.3, yaw, pitch);
        Vec3 v = new Vec3(-sin, Mth.clamp(-Math.tan(Math.toRadians(pitch)), -5, 5), -cos);
        double k = 0.6 / v.length() + f.rng.nextDouble(0.49, 0.51);
        f.setDeltaMovement(v.scale(k));
        return f;
    }

    // ------------------------------------------------------------------ 찾기·값

    /** 이 사람이 던져 둔 찌. 없거나 이미 낚아 올리는(놓친) 중이면 null: 그때는 다시 던질 수 있다. */
    public static @Nullable FloatEntity of(Player p) {
        return p.fishing instanceof FloatEntity f && !f.isRemoved() && f.phase() < LAND ? f : null;
    }

    private @Nullable ServerPlayer angler() {
        return getPlayerOwner() instanceof ServerPlayer p ? p : null;
    }

    public byte phase() {
        return entityData.get(PHASE);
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

    public FishFight.Move move() {
        return FishFight.Move.values()[entityData.get(MOVE) & 7];
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(PHASE, FLY);
        b.define(KIND, -1);
        b.define(LENGTH, 0);
        b.define(NIBBLES, 0);
        b.define(TENSION, 0f);
        b.define(HEAVES, 0);
        b.define(MOVE, (byte) 0);
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (!level().isClientSide()) return;
        if (PHASE.equals(key)) {
            phaseTicks = 0;
            if (phase() >= LAND) release();
        }
        if (NIBBLES.equals(key)) nibbleTicks = 0;
        if (HEAVES.equals(key)) heaveTicks = 0;
        if (MOVE.equals(key)) moveTicks = 0;
    }

    private void phase(byte p) {
        entityData.set(PHASE, p);
        phaseTicks = 0;
        if (p >= LAND) release();
    }

    /** 물고기가 날아오는 동안에도 낚싯대는 비어서 다시 던질 수 있다. */
    private void release() {
        Player p = getPlayerOwner();
        if (p != null && p.fishing == this) p.fishing = null;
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
        phaseTicks++;
        nibbleTicks++;
        heaveTicks++;
        moveTicks++;
        if (phase() == FLY) {
            super.tick();
            if (!isRemoved() && level() instanceof ServerLevel level && getHookedIn() == null && isWater(level, blockPosition())) settle(level);
            return;
        }
        baseTick();
        if (!(level() instanceof ServerLevel level)) return;
        ServerPlayer p = angler();
        if (p == null || p.isRemoved() || !p.isAlive() || p.level() != level || p.isSpectator() || phase() < LAND && Angling.hand(p) == null || distanceToSqr(p) > 34 * 34) {
            discard();
            return;
        }
        if (phase() < FIGHT && !isWater(level, BlockPos.containing(getX(), getY() - 0.1, getZ()))) {
            // 물이 없어졌다: 바닐라 찌처럼 떨어진다
            entityData.set(KIND, -1);
            phase(FLY);
            return;
        }
        switch (phase()) {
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

    /** 물에 떨어졌다. */
    private void settle(ServerLevel level) {
        setDeltaMovement(Vec3.ZERO);
        setPos(getX(), surface(level, blockPosition()), getZ());
        sound(Fishing.PLOP, 0.9f, 0.95f + (float) rng.nextDouble() * 0.1f);
        level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.05, getZ(), 14, 0.12, 0.02, 0.12, 0.1);
        schedule(1);
    }

    /** 다음 물고기를 기다린다. hurry 가 작을수록 빨리 온다. */
    private void schedule(double hurry) {
        FishRules.Water water = survey();
        phase(WAIT);
        entityData.set(KIND, -1);
        approachAt = Math.max(8, (int) (FishRules.pickWait(water, lure, rng) * hurry) - FishRules.APPROACH);
    }

    private void approach() {
        ServerPlayer p = angler();
        kind = FishRules.pickKind(survey(), charm, p == null ? List.of() : Angling.recent(p), rng);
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
        return FishRules.window(power());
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
        ServerPlayer owner = angler();
        if (owner == null) return;
        switch (phase()) {
            case WAIT -> {
                sound(SoundEvents.FISHING_BOBBER_RETRIEVE, 1f, 0.4f / ((float) rng.nextDouble() * 0.4f + 0.8f));
                discard();
            }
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
                fight = new FishFight(seed, power(), reaction <= FishRules.PERFECT);
                path = new Path(level(), position(), owner.position());
                inputs.clear();
                starved = 0;
                phase(FIGHT);
            }
            default -> {
            }
        }
    }

    /** 바닐라 낚싯대가 거둔다: 날아가는 중이거나 몹·땅에 걸렸으면 바닐라대로 한다. */
    @Override
    public int retrieve(ItemStack rod) {
        if (phase() == FLY) return super.retrieve(rod);
        strike(-1);
        return 0;
    }

    void input(byte[] in) {
        if (phase() == FIGHT && inputs.size() < 1200 && in.length % InputC2S.BYTES == 0) for (byte b : in) inputs.add(b);
    }

    private void struggle(ServerLevel level, ServerPlayer p) {
        if (fight == null || path == null || kind == null) {
            discard();
            return;
        }
        // 흐른 시간보다 0.6초 넘게 앞서지 못한다
        int limit = phaseTicks + 12, before = fight.ticks();
        while (inputs.size() >= InputC2S.BYTES && fight.ticks() < limit && fight.result() == FishFight.Result.GOING) {
            fight.tick(inputs.poll() != 0, inputs.poll(), inputs.poll());
            if (fight.heave() != FishFight.Heave.NONE) {
                entityData.set(HEAVES, entityData.get(HEAVES) + 1);
                level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.05, getZ(), 6, 0.15, 0.02, 0.15, 0.15);
            }
            if (fight.leap() == 0) {
                sound(Fishing.SPLASH, 0.7f, 1.25f);
                level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.1, getZ(), 24, 0.25, 0.05, 0.25, 0.2);
            }
            if (fight.ripe() && fight.move() == FishFight.Move.CALM && entityData.get(MOVE) == FishFight.Move.JUMP.ordinal()) {
                sound(Fishing.SPLASH, 0.8f, 1.05f);
                level.sendParticles(ParticleTypes.SPLASH, getX(), getY() + 0.1, getZ(), 30, 0.3, 0.05, 0.3, 0.2);
            }
            byte move = (byte) (fight.warning() ? 0 : fight.move().ordinal());
            if (move != entityData.get(MOVE)) entityData.set(MOVE, move);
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
        ServerPlayer owner = angler();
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
        Angling.caught(level, p, this, Catch.of(kind, mm), charm);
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

        public double length() {
            return length;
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

    /** 이 찌가 사라질 때 그사이 새로 던진 찌까지 잊지 않게 한다. */
    @Override
    public void remove(RemovalReason reason) {
        Player p = getPlayerOwner();
        FishingHook now = p == null ? null : p.fishing;
        super.remove(reason);
        if (now != this && p != null) p.fishing = now;
    }

    @Override
    public void onClientRemoval() {
        Player p = getPlayerOwner();
        FishingHook now = p == null ? null : p.fishing;
        super.onClientRemoval();
        if (now != this && p != null) p.fishing = now;
    }

    /** 물에 떨어지는 소리와 물보라는 settle 이 낸다. */
    @Override
    protected void doWaterSplashEffect() {}

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }
}
