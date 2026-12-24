package dev.newyear.countdown.cigar;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** 시가 상자·휴미더·거치대: 시가가 한 개비씩 제 자리에 놓인다. 뚜껑이 있으면 먼저 연다. */
public final class CigarRackEntity extends BlockEntity {
    /** 자리마다 시가 (vitola < 0 이면 빈 자리). */
    public static final CigarData NONE = new CigarData(-1, 0, 0, 0, false, false);
    public final CigarData[] slots;
    public boolean open;
    /** 뚜껑을 여닫은 게임 시각. */
    public long moved = -1000;

    public CigarRackEntity(BlockPos pos, BlockState state) {
        super(Cigars.RACK_BE, pos, state);
        slots = new CigarData[kind().slots];
        java.util.Arrays.fill(slots, NONE);
    }

    public CigarBlock.Kind kind() {
        return ((CigarBlock) getBlockState().getBlock()).kind;
    }

    /** 자리의 가로 위치 (mm, 모델의 앵커와 같은 간격). */
    double slotX(int i) {
        return kind().at(i)[0];
    }

    void toggle() {
        open = !open;
        moved = level.getGameTime();
        level.playSound(null, worldPosition, CigarSounds.get(open ? "box_open" : "box_close"), SoundSource.BLOCKS, 0.7f, 1);
        sync();
    }

    void use(ServerPlayer p, ItemStack held, Vec3 hit) {
        boolean lid = kind().lid;
        if (lid && !open || lid && p.isShiftKeyDown()) {
            toggle();
            return;
        }
        double[] off = CigarBlock.shift(level, worldPosition);
        double x = CigarBlock.local(getBlockState(), worldPosition, hit.subtract(off[0], 0, off[1]))[0];
        boolean put = !held.isEmpty();
        int best = -1;
        double d = 1e9;
        for (int i = 0; i < slots.length; i++) if (slots[i].vitola() < 0 == put && Math.abs(x - slotX(i)) < d) {
            d = Math.abs(x - slotX(i));
            best = i;
        }
        if (best < 0) {
            if (lid) toggle();
            return;
        }
        if (put) {
            CigarData c = CigarItem.data(held);
            if (c.spent() || Cigars.lit(p)) return;
            if (c.v().length > kind().longest()) {
                p.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("message.newyearcountdown.cigar.too_long"));
                return;
            }
            slots[best] = c.seed() == 0 ? c.seed(level.getRandom().nextLong() | 1) : c;
            // 크리에이티브에서는 손에 그대로 남으므로 상자 쪽에 새 번호를 준다
            if (p.hasInfiniteMaterials()) slots[best] = c.seed(level.getRandom().nextLong() | 1);
            held.consume(1, p);
        } else {
            p.setItemInHand(InteractionHand.MAIN_HAND, Cigars.stack(slots[best]));
            slots[best] = NONE;
        }
        level.playSound(null, worldPosition, CigarSounds.get(put ? "put_down" : "cigar_take"), SoundSource.BLOCKS, 0.7f, 1);
        sync();
    }

    void fill(List<CigarData> l) {
        for (int i = 0; i < slots.length; i++) slots[i] = i < l.size() ? l.get(i) : NONE;
    }

    /** 아무도 없으면 뚜껑이 닫힌다. */
    void tick() {
        if (open && level.getGameTime() % 40 == 0 && level.getGameTime() - moved > 400
                && level.getNearestPlayer(worldPosition.getX() + 0.5, worldPosition.getY(), worldPosition.getZ() + 0.5, 4, false) == null) toggle();
    }

    private void sync() {
        setChanged();
        if (level instanceof ServerLevel sl) sl.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.store("cigars", CigarData.LIST, List.of(slots));
        out.putBoolean("open", open);
        out.putLong("moved", moved);
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        fill(in.read("cigars", CigarData.LIST).orElse(List.of()));
        open = in.getBooleanOr("open", false);
        moved = in.getLongOr("moved", -1000);
    }

    @Override
    protected void applyImplicitComponents(DataComponentGetter c) {
        super.applyImplicitComponents(c);
        List<CigarData> l = c.get(Cigars.HELD);
        if (l != null) {
            fill(l);
            // 크리에이티브 탭의 상자는 모두 같은 번호로 차 있다: 놓을 때 아직 태우지 않은 시가에 새 번호를 준다
            var r = java.util.concurrent.ThreadLocalRandom.current();
            for (int i = 0; i < slots.length; i++) if (slots[i].vitola() >= 0 && slots[i].burnt() == 0) slots[i] = slots[i].seed(r.nextLong() | 1);
        }
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder b) {
        super.collectImplicitComponents(b);
        List<CigarData> l = new ArrayList<>(List.of(slots));
        b.set(Cigars.HELD, l);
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
