package dev.newyear.countdown.cigar;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** 재떨이: 걸쳐 둔 시가(타던 것은 계속 탄다), 쌓인 재, 비벼 끈 꽁초. */
public final class AshtrayEntity extends BlockEntity {
    /** 걸쳐 둔 시가. slot = 홈 번호, idle = 빨지 않은 틱. */
    public record Rest(CigarData data, boolean lit, int slot, int idle) {
        static final Codec<Rest> CODEC = RecordCodecBuilder.create(i -> i.group(CigarData.CODEC.fieldOf("cigar").forGetter(Rest::data), Codec.BOOL.optionalFieldOf("lit", false).forGetter(Rest::lit),
                Codec.INT.optionalFieldOf("slot", 0).forGetter(Rest::slot), Codec.INT.optionalFieldOf("idle", 0).forGetter(Rest::idle)).apply(i, Rest::new));
    }

    public static final int MAX_BUTTS = 14;
    public final List<Rest> rests = new ArrayList<>();
    public final List<CigarData> butts = new ArrayList<>();
    /** 쌓인 재 (mm³). */
    public float ash;
    public int ashColor = 0xD0CEC8;

    public AshtrayEntity(BlockPos pos, BlockState state) {
        super(Cigars.ASHTRAY_BE, pos, state);
    }

    public CigarBlock.Kind kind() {
        return ((CigarBlock) getBlockState().getBlock()).kind;
    }

    public Rest at(int slot) {
        for (Rest r : rests) if (r.slot == slot) return r;
        return null;
    }

    /** 겨눈 자리에서 가장 가까운 홈: 시가가 있는(full) 또는 빈 홈. 없으면 -1. */
    int nearest(double[] l, boolean full) {
        int n = kind().slots, best = -1;
        double d = 1e9;
        for (int i = 0; i < n; i++) if ((at(i) != null) == full) {
            double[] a = kind().at(i);
            double dx = l[0] - a[0], dz = l[1] - a[1], q = dx * dx + dz * dz;
            if (q < d) {
                d = q;
                best = i;
            }
        }
        return best;
    }

    boolean put(Rest r) {
        if (r.slot < 0 || at(r.slot) != null) return false;
        rests.add(r);
        sync();
        return true;
    }

    Rest take(int slot) {
        Rest r = at(slot);
        if (r != null) {
            rests.remove(r);
            sync();
        }
        return r;
    }

    void addAsh(float mm, Vitola v) {
        if (mm <= 0) return;
        ash = Math.min(90000, ash + mm * v.diameter * v.diameter * 0.785f);
        ashColor = v.ash;
        sync();
    }

    void addButt(CigarData d) {
        if (butts.size() >= MAX_BUTTS) butts.removeFirst();
        butts.add(d);
        sync();
    }

    boolean empty() {
        if (ash == 0 && butts.isEmpty()) return false;
        ash = 0;
        butts.clear();
        sync();
        return true;
    }

    void tick() {
        if (rests.isEmpty() || !(level instanceof ServerLevel sl) || sl.getGameTime() % 10 != 0) return;
        boolean ch = false;
        for (int i = 0; i < rests.size(); i++) {
            Rest r = rests.get(i);
            if (!r.lit) continue;
            float b = CigarSession.rate(r.data.v(), false) * 0.5f, a = r.data.ash() + b * 0.94f;
            boolean out = r.data.spent() || r.idle > CigarConfig.TRAY_OUT * 20 || sl.isRainingAt(worldPosition) && sl.getRandom().nextInt(40) == 0;
            CigarData d = r.data.burn(r.data.burnt() + b, a);
            // 재떨이 위의 재는 가만히 두면 오래 버틴다
            if (sl.getRandom().nextFloat() < Math.pow(a / (34 * d.v().cohesion), 6) * 0.05) {
                ash = Math.min(90000, ash + a * d.v().diameter * d.v().diameter * 0.785f);
                ashColor = d.v().ash;
                d = d.burn(d.burnt(), 0);
                ch = true;
            }
            rests.set(i, new Rest(d, !out, r.slot, r.idle + 10));
            ch |= out;
        }
        if (ch || sl.getGameTime() % 100 == 0) sync();
    }

    private void sync() {
        setChanged();
        if (level instanceof ServerLevel sl) sl.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        if (level instanceof ServerLevel sl) for (Rest r : rests) Block.popResource(sl, pos, Cigars.stack(r.data));
        rests.clear();
        super.preRemoveSideEffects(pos, state);
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.store("rests", Rest.CODEC.listOf(), rests);
        out.store("butts", CigarData.LIST, butts);
        out.putFloat("ash", ash);
        out.putInt("ash_color", ashColor);
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        rests.clear();
        butts.clear();
        in.read("rests", Rest.CODEC.listOf()).ifPresent(rests::addAll);
        in.read("butts", CigarData.LIST).ifPresent(butts::addAll);
        ash = in.getFloatOr("ash", 0);
        ashColor = in.getIntOr("ash_color", 0xD0CEC8);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        return saveWithoutMetadata(lookup);
    }
}
