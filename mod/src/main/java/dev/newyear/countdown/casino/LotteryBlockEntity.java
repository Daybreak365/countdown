package dev.newyear.countdown.casino;

import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * 복권 판매대 한 대. 회차와 장부는 서버 전체 것(LotteryData)이라, 이 블록 엔티티는 전광판에 보일 숫자를 1초마다 옮겨 적어
 * 주변 클라이언트에 보내고, 점원 눈사람과 종의 움직임 시각을 갖는다. 사고·정산하는 일은 {@link Lottery} 가 한다.
 */
public class LotteryBlockEntity extends BlockEntity {
    /** 회차 번호, 남은 장수, 아직 아무도 긁지 않은 등수별 장수 (종류 × 등수). */
    public final int[] seriesNo = new int[LotteryRules.TYPES], left = new int[LotteryRules.TYPES];
    public final int[] hidden = new int[LotteryRules.TYPES * LotteryRules.TIERS];
    /** 이 판매대의 1등 당첨 횟수 (명당). */
    public int wins;
    /** 움직임 시각 (게임 틱): 복권을 건넨 때와 종류, 종을 누른 때, 큰 당첨이 나온 때. */
    public long saleAt = Long.MIN_VALUE / 4, bellAt = Long.MIN_VALUE / 4, cheerAt = Long.MIN_VALUE / 4;
    public int saleType;

    public LotteryBlockEntity(BlockPos pos, BlockState state) {
        super(Casino.LOTTERY_BE, pos, state);
    }

    public Direction facing() {
        BlockState s = getBlockState();
        return s.hasProperty(LotteryBlock.FACING) ? s.getValue(LotteryBlock.FACING) : Direction.NORTH;
    }

    public Vec3 local(Vec3 world) {
        double[] l = RouletteLayout.toLocal(worldPosition, facing(), world);
        return new Vec3(l[0], l[1], l[2]);
    }

    public Vec3 world(double x, double y, double z) {
        return RouletteLayout.toWorld(worldPosition, facing(), x, y, z);
    }

    public int hidden(int type, int tier) {
        return hidden[type * LotteryRules.TIERS + tier];
    }

    // ------------------------------------------------------------------ 누르기

    /** 우클릭 (무엇을 들었든). sneak = 웅크린 채 눌렀는지 (복권 다섯 장 묶음). */
    public void use(ServerPlayer p, Vec3 hit, boolean sneak) {
        Vec3 l = local(hit);
        int slot = LotteryBooth.slotAt(l.x, l.y, l.z);
        if (slot >= 0) {
            Lottery.buy(p, this, slot, sneak ? 5 : 1);
            return;
        }
        if (LotteryBooth.onBell(l.x, l.y, l.z) || LotteryBooth.onSnowman(l.x, l.y, l.z)) {
            Lottery.settle(p, this);
            return;
        }
        if (LotteryBooth.onTray(l.x, l.y, l.z)) {
            ChipExchangeMenu.open(p, getBlockPos());
            return;
        }
        if (LotteryBooth.onBoard(l.x, l.y, l.z)) {
            Lottery.info(p);
            return;
        }
        p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.lottery.hint.where"));
    }

    public void use(ServerPlayer p, Vec3 hit) {
        use(p, hit, p.isSecondaryUseActive());
    }

    // ------------------------------------------------------------------ 진행

    public static void serverTick(Level world, BlockPos pos, BlockState state, LotteryBlockEntity be) {
        if (world instanceof ServerLevel sl && sl.getGameTime() % 20 == Math.floorMod(pos.asLong(), 20)) be.refresh(sl);
    }

    /** 장부의 숫자를 옮겨 적고, 바뀌었으면 보낸다. */
    public void refresh(ServerLevel sl) {
        LotteryData d = LotteryData.get(sl.getServer());
        boolean changed = false;
        for (int t = 0; t < LotteryRules.TYPES; t++) {
            LotteryData.Series s = d.series[t];
            int no = Math.max(1, s.no), lf = s.pool.length == 0 ? LotteryRules.SERIES[t] : s.left();
            if (seriesNo[t] != no || left[t] != lf) {
                seriesNo[t] = no;
                left[t] = lf;
                changed = true;
            }
            for (int k = 0; k < LotteryRules.TIERS; k++) {
                int h = s.pool.length == 0 ? LotteryRules.COUNT[t][k] : s.hidden[k];
                if (hidden[t * LotteryRules.TIERS + k] != h) {
                    hidden[t * LotteryRules.TIERS + k] = h;
                    changed = true;
                }
            }
        }
        int w = d.boothWins.getOrDefault(worldPosition.asLong(), 0);
        if (w != wins) {
            wins = w;
            changed = true;
        }
        if (changed) sync();
    }

    public void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    // ------------------------------------------------------------------ 저장·동기화

    @Override
    protected void saveAdditional(ValueOutput out) {
        super.saveAdditional(out);
        out.putIntArray("no", seriesNo.clone());
        out.putIntArray("left", left.clone());
        out.putIntArray("hidden", hidden.clone());
        out.putInt("wins", wins);
        out.putLong("sale", saleAt);
        out.putInt("saleType", saleType);
        out.putLong("bell", bellAt);
        out.putLong("cheer", cheerAt);
    }

    @Override
    protected void loadAdditional(ValueInput in) {
        super.loadAdditional(in);
        copy(in.getIntArray("no").orElse(new int[0]), seriesNo);
        copy(in.getIntArray("left").orElse(new int[0]), left);
        copy(in.getIntArray("hidden").orElse(new int[0]), hidden);
        wins = in.getIntOr("wins", 0);
        saleAt = in.getLongOr("sale", Long.MIN_VALUE / 4);
        saleType = Math.floorMod(in.getIntOr("saleType", 0), LotteryRules.TYPES);
        bellAt = in.getLongOr("bell", Long.MIN_VALUE / 4);
        cheerAt = in.getLongOr("cheer", Long.MIN_VALUE / 4);
    }

    private static void copy(int[] from, int[] to) {
        Arrays.fill(to, 0);
        System.arraycopy(from, 0, to, 0, Math.min(from.length, to.length));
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
