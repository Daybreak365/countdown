package dev.newyear.countdown.decor;

import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * 설정을 지닌 꾸미기 블록 엔티티 (newyearcountdown:decor). 설정은 {@link DecorDef#data} 의 키 이름 그대로 최상위 NBT 에 저장한다.
 * 적지 않은 키는 기본값이다. 틱을 돌지 않고, 바뀔 때만 클라이언트로 보낸다.
 */
public class DecorEntity extends BlockEntity {
    /** 클라이언트가 채운다: 자료가 도착하면 모양을 다시 만든다. 서버에서는 null. */
    public static Consumer<DecorEntity> onChange;

    protected CompoundTag data = new CompoundTag();

    public DecorEntity(BlockPos pos, BlockState state) {
        this(Decor.DECOR_BE, pos, state);
    }

    protected DecorEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    public DecorDef def() {
        return ((DecorBlock) getBlockState().getBlock()).def;
    }

    public CompoundTag data() {
        return data;
    }

    public String string(String key) {
        return data.getStringOr(key, "");
    }

    public int number(String key) {
        return data.getIntOr(key, 0);
    }

    public boolean flag(String key) {
        return data.getBooleanOr(key, false);
    }

    /** 조명 그룹 이름과 그룹 안 순번. */
    public String group() {
        return string("Group");
    }

    public int order() {
        return number("Order");
    }

    public int color(String key) {
        return Math.max(0, DecorField.color(string(key)));
    }

    /** 정의에 있는 키만, 허용 범위 안으로. 빠진 키는 기본값으로 채운다. */
    public static CompoundTag clean(DecorDef def, CompoundTag in) {
        CompoundTag out = new CompoundTag();
        for (DecorField f : def.data) {
            Object raw = switch (f.type()) {
                case INT -> in.getInt(f.key()).orElse(null);
                case BOOL -> in.getBoolean(f.key()).orElse(null);
                default -> in.getString(f.key()).orElse(null);
            };
            Object v = raw == null ? f.def() : f.clean(raw);
            switch (f.type()) {
                case INT -> out.putInt(f.key(), (Integer) v);
                case BOOL -> out.putBoolean(f.key(), (Boolean) v);
                default -> out.putString(f.key(), (String) v);
            }
        }
        return out;
    }

    /** 설정을 바꾸고 저장·전송한다 (서버). */
    public void apply(CompoundTag in) {
        CompoundTag was = data;
        data = clean(def(), in);
        if (level instanceof net.minecraft.server.level.ServerLevel w) DecorFill.sync(w, worldPosition, getBlockState(), was, data);
        changed();
    }

    protected void changed() {
        setChanged();
        if (level != null && !level.isClientSide()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        CompoundTag raw = new CompoundTag();
        for (DecorField f : def().data) {
            switch (f.type()) {
                case INT -> in.getInt(f.key()).ifPresent(v -> raw.putInt(f.key(), v));
                case BOOL -> raw.putBoolean(f.key(), in.getBooleanOr(f.key(), (Boolean) f.def()));
                default -> in.getString(f.key()).ifPresent(v -> raw.putString(f.key(), v));
            }
        }
        CompoundTag was = data;
        data = clean(def(), raw);
        // /data merge 처럼 이미 놓인 것의 설정을 바꾸면 채움 칸도 바로 맞춘다 (청크를 부를 때는 아직 level 이 없다)
        if (level instanceof net.minecraft.server.level.ServerLevel w && !isRemoved()) DecorFill.sync(w, worldPosition, getBlockState(), was, data);
        arrived();
    }

    protected void arrived() {
        if (onChange != null && level != null && level.isClientSide()) onChange.accept(this);
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        for (DecorField f : def().data) {
            switch (f.type()) {
                case INT -> out.putInt(f.key(), data.getIntOr(f.key(), (Integer) f.def()));
                case BOOL -> out.putBoolean(f.key(), data.getBooleanOr(f.key(), (Boolean) f.def()));
                default -> out.putString(f.key(), data.getStringOr(f.key(), (String) f.def()));
            }
        }
    }

    @Override
    public void setLevel(net.minecraft.world.level.Level level) {
        super.setLevel(level);
        if (data.isEmpty()) data = clean(def(), data);
        if (!level.isClientSide()) {
            DecorFill.check(this);
            RankBoards.check(this);
        }
    }

    /** 방향·놓인 곳이 바뀌면 클라이언트가 모양을 다시 만든다. */
    @Override
    @SuppressWarnings("deprecation")
    public void setBlockState(BlockState state) {
        super.setBlockState(state);
        arrived();
    }

    /** 본체가 사라진다: 채움 칸도 치운다. */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level instanceof net.minecraft.server.level.ServerLevel w) DecorFill.sync(w, pos, state, data, null);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
