package dev.newyear.countdown.fishing;

import dev.newyear.countdown.casino.RouletteLayout;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/** 어판장 한 채: 얼음 위에 놓인 물고기(최근에 판 것), 눈사람 어부의 움직임, 게시판에 적힌 최근의 귀한 물고기. */
public class FishMarketBlockEntity extends BlockEntity {
    /** 얼음 위의 물고기 (최근 것이 앞). */
    public List<Catch> shown = new ArrayList<>();
    /** 게시판: 물고기와 낚은 사람 (없으면 null). */
    public Catch star;
    public String starName = "";
    /** 물고기를 판 때와 저울에 오른 물고기, 고개를 끄덕인 때 (게임 틱). */
    public long soldAt = Long.MIN_VALUE / 4, nodAt = Long.MIN_VALUE / 4;
    public Catch weighed;

    public FishMarketBlockEntity(BlockPos pos, BlockState state) {
        super(Fishing.MARKET_BE, pos, state);
    }

    public Direction facing() {
        BlockState s = getBlockState();
        return s.hasProperty(FishMarketBlock.FACING) ? s.getValue(FishMarketBlock.FACING) : Direction.NORTH;
    }

    public Vec3 local(Vec3 world) {
        double[] l = RouletteLayout.toLocal(worldPosition, facing(), world);
        return new Vec3(l[0], l[1], l[2]);
    }

    /** 우클릭: 물고기를 들고 있으면 그 한 마리를, 웅크렸으면 모두 바로 팔고, 아니면 어판장 화면을 연다. */
    public void use(ServerPlayer p, ItemStack held) {
        if (FishItem.catchOf(held) != null && !p.isSecondaryUseActive()) {
            Set<Integer> keep = new HashSet<>();
            int slot = p.getInventory().getSelectedSlot();
            for (FishMarket.Held h : FishMarket.held(p)) if (h.slot() != slot || h.index() >= 0) keep.add(h.key());
            FishMarket.sell(p, this, keep);
        } else if (p.isSecondaryUseActive()) FishMarket.sell(p, this, Set.of());
        else FishMarket.open(p, worldPosition);
    }

    /** 판 물고기를 얼음 위에 올린다. 비싼 것부터 앞에 놓는다. */
    void sold(List<Catch> fish) {
        List<Catch> l = new ArrayList<>();
        for (Catch c : fish) if (c.kind() != null && !c.kind().junk()) l.add(c);
        l.sort(Comparator.comparingLong(Catch::value).reversed());
        weighed = l.isEmpty() ? fish.getFirst() : l.getFirst();
        l.addAll(shown);
        shown = new ArrayList<>(l.subList(0, Math.min(FishStall.SPOTS, l.size())));
        if (level != null) soldAt = level.getGameTime();
        sync();
    }

    void nod() {
        if (level != null) nodAt = level.getGameTime();
        sync();
    }

    public static void serverTick(Level world, BlockPos pos, BlockState state, FishMarketBlockEntity be) {
        if (!(world instanceof ServerLevel sl) || sl.getGameTime() % 20 != Math.floorMod(pos.asLong(), 20)) return;
        FishingData.Star s = FishingData.get(sl.getServer()).star();
        Catch c = s == null ? null : s.fish();
        String name = s == null ? "" : s.name();
        if (Objects.equals(c, be.star) && name.equals(be.starName)) return;
        be.star = c;
        be.starName = name;
        be.sync();
    }

    private void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    // ------------------------------------------------------------------ 저장·동기화

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.store("shown", Catch.LIST_CODEC, shown);
        out.storeNullable("star", Catch.CODEC, star);
        out.putString("star_name", starName);
        out.storeNullable("weighed", Catch.CODEC, weighed);
        out.putLong("sold", soldAt);
        out.putLong("nod", nodAt);
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        shown = new ArrayList<>(in.read("shown", Catch.LIST_CODEC).orElse(List.of()));
        star = in.read("star", Catch.CODEC).orElse(null);
        starName = in.getStringOr("star_name", "");
        weighed = in.read("weighed", Catch.CODEC).orElse(null);
        soldAt = in.getLongOr("sold", Long.MIN_VALUE / 4);
        nodAt = in.getLongOr("nod", Long.MIN_VALUE / 4);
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
