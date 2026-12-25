package dev.newyear.countdown.decor;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 의자·소파·벤치의 앉는 자리: 보이지 않는 탈것. 게임 좌석(짠·포커)과는 따로 움직이고, 앉아도 게임에 참가하지 않는다.
 * 일어나거나 의자가 없어지면 스스로 사라진다.
 */
public class DecorSeat extends Entity {
    private BlockPos chair = BlockPos.ZERO;
    private int index;

    public DecorSeat(EntityType<? extends DecorSeat> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
        setInvisible(true);
    }

    private static Vec3 spot(BlockPos pos, BlockState state, double[] seat) {
        double[] r = DecorDef.turn(new double[]{seat[0], seat[1], seat[2], seat[0], seat[1], seat[2]}, DecorBlock.turns(DecorBlock.facing(state)));
        return new Vec3(pos.getX() + r[0] / 16, pos.getY() + r[1] / 16, pos.getZ() + r[2] / 16);
    }

    /** 누른 곳에서 가장 가까운 빈 자리에 앉힌다. */
    static boolean sit(ServerPlayer p, BlockPos pos, BlockState state, DecorDef def, Vec3 hit) {
        if (p.isPassenger() || p.isSpectator() || !p.level().mayInteract(p, pos)) return false;
        ServerLevel world = p.level();
        int best = -1;
        double bd = 1e9;
        for (int i = 0; i < def.seats.size(); i++) {
            double[] s = def.seats.get(i);
            if (s.length > 3 && !DecorBlock.get(state, "part").equals(String.valueOf((int) s[3]))) continue;   // 여러 칸 가구: 이 칸의 자리만
            Vec3 at = spot(pos, state, s);
            int n = i;
            boolean taken = !world.getEntitiesOfClass(DecorSeat.class, new AABB(pos).inflate(0.5), e -> e.chair.equals(pos) && e.index == n && !e.getPassengers().isEmpty()).isEmpty();
            double d = at.distanceToSqr(hit);
            if (!taken && d < bd) {
                bd = d;
                best = i;
            }
        }
        if (best < 0) return false;
        Vec3 at = spot(pos, state, def.seats.get(best));
        DecorSeat e = new DecorSeat(Decor.SEAT, world);
        e.chair = pos.immutable();
        e.index = best;
        e.snapTo(at.x, at.y, at.z, DecorBlock.facing(state).toYRot(), 0);
        if (!world.addFreshEntity(e) || !p.startRiding(e, true, true)) {
            e.discard();
            return false;
        }
        if (def.id.equals("newspaper_seat")) world.playSound(null, pos, net.minecraft.sounds.SoundEvents.BOOK_PAGE_TURN, net.minecraft.sounds.SoundSource.BLOCKS, 0.9f, 0.75f);   // 바스락
        return true;
    }

    private boolean valid() {
        return level().getBlockState(chair).getBlock() instanceof DecorBlock b && index < b.def.seats.size();
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) return;
        if (getPassengers().isEmpty() || !valid()) {
            ejectPassengers();
            discard();
        }
    }

    /** 의자 앞 → 옆 → 뒤 → 위 순서로 설 수 있는 곳에 내린다. */
    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        Direction f = DecorBlock.facing(level().getBlockState(chair));
        if (f.getAxis().isVertical()) f = Direction.NORTH;
        for (Direction d : new Direction[]{f, f.getClockWise(), f.getCounterClockWise(), f.getOpposite()}) {
            for (int dy : new int[]{0, -1, 1}) {
                BlockPos p = chair.relative(d).above(dy);
                Vec3 at = Vec3.atBottomCenterOf(p).add(0, floor(p), 0);
                if (floor(p) >= 0 && level().noCollision(passenger, passenger.getDimensions(passenger.getPose()).makeBoundingBox(at))) return at;
            }
        }
        return Vec3.atBottomCenterOf(chair.above());
    }

    /** 이 칸에 섰을 때 바닥 높이 (0~1). 발 디딜 곳이 없으면 -1. */
    private double floor(BlockPos p) {
        var here = level().getBlockState(p).getCollisionShape(level(), p);
        if (!here.isEmpty()) return here.max(Direction.Axis.Y) < 1 ? here.max(Direction.Axis.Y) : -1;
        var below = level().getBlockState(p.below()).getCollisionShape(level(), p.below());
        return !below.isEmpty() && below.max(Direction.Axis.Y) >= 0.99 ? Math.max(0, below.max(Direction.Axis.Y) - 1) : -1;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return getPassengers().isEmpty() && passenger instanceof Player;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void readAdditionalSaveData(ValueInput in) {
        chair = BlockPos.of(in.getLongOr("chair", 0L));
        index = in.getIntOr("seat", 0);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput out) {
        out.putLong("chair", chair.asLong());
        out.putInt("seat", index);
    }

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
