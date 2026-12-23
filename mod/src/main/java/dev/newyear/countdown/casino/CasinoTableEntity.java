package dev.newyear.countdown.casino;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 카지노 테이블(TableKind) 블록 엔티티의 공통 부분: 좌표 변환, 소리, 사람 찾기, 정산 알림, 동기화.
 * 판의 규칙과 진행은 각 게임이 갖는다. 자리 없이 같은 칸에 거는 게임은 ZoneTableEntity 를 이어받는다.
 */
public abstract class CasinoTableEntity extends BlockEntity implements ChipHolder {
    /** "아직 일어나지 않음" 을 뜻하는 시각. */
    public static final long NEVER = Long.MIN_VALUE / 4;
    /** 누르고 있는 마우스가 같은 곳을 되풀이해 누르지 않게: 사람마다 마지막에 누른 {시각, 곳}. */
    private final Map<UUID, long[]> held = new HashMap<>();

    protected CasinoTableEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** 우클릭 (서버). chip 은 들고 있는 칩이거나 빈 것. */
    public abstract void use(ServerPlayer p, ItemStack chip, Vec3 hit);

    /** 정산 전에 건 칩을 모두 주인에게 돌려준다 (테이블 철거·제거). */
    public abstract void refundAll();

    protected abstract void tick(ServerLevel sl, long now);

    /** 꾹 누르는 동작을 하는 중인지 (팔을 휘두르지 않게). */
    public boolean holding() {
        return false;
    }

    public Direction facing() {
        BlockState s = getBlockState();
        return s.hasProperty(CasinoTableBlock.FACING) ? s.getValue(CasinoTableBlock.FACING) : Direction.NORTH;
    }

    public Vec3 local(Vec3 world) {
        double[] l = RouletteLayout.toLocal(worldPosition, facing(), world);
        return new Vec3(l[0], l[1], l[2]);
    }

    public Vec3 world(double x, double y, double z) {
        return RouletteLayout.toWorld(worldPosition, facing(), x, y, z);
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        refundAll();
        super.preRemoveSideEffects(pos, state);
    }

    // ------------------------------------------------------------------ 도우미 (서버)

    /** 마우스를 누르고 있으면 4틱마다 다시 들어온다: 바로 앞과 같은 곳을 이어서 누른 것인지. */
    protected boolean repeated(ServerPlayer p, long now, long key) {
        if (held.size() > 64) held.clear();
        long[] last = held.put(p.getUUID(), new long[]{now, key});
        return last != null && now - last[0] <= 5 && last[1] == key;
    }

    protected ServerPlayer player(UUID id) {
        MinecraftServer server = level == null ? null : level.getServer();
        return server == null || id == null ? null : server.getPlayerList().getPlayer(id);
    }

    /** 접속해 있고 테이블 곁(16칸)에 있는지. */
    protected boolean present(UUID id) {
        ServerPlayer p = player(id);
        return p != null && p.level() == level && p.position().distanceToSqr(Vec3.atCenterOf(worldPosition)) <= 16 * 16;
    }

    protected List<ServerPlayer> nearby(double r) {
        List<ServerPlayer> out = new ArrayList<>();
        if (!(level instanceof ServerLevel sl)) return out;
        Vec3 c = Vec3.atCenterOf(worldPosition);
        for (ServerPlayer p : sl.players()) if (p.position().distanceToSqr(c) <= r * r) out.add(p);
        return out;
    }

    protected void playAt(Vec3 at, SoundEvent sound, float volume, float pitch) {
        if (level != null) level.playSound(null, at.x, at.y, at.z, sound, SoundSource.BLOCKS, volume, pitch);
    }

    /** 규칙 설명 n 줄을 채팅으로 (casino.newyearcountdown.<key>.rules.*). */
    protected static void rules(ServerPlayer p, String key, int n, Object... args) {
        String k = "casino.newyearcountdown." + key + ".rules.";
        p.sendSystemMessage(Component.translatable(k + "title").withStyle(ChatFormatting.GOLD));
        for (int i = 1; i <= n; i++) p.sendSystemMessage(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY)
                .append(Component.translatable(k + i, args).withStyle(ChatFormatting.WHITE)));
    }

    /** 그 사람에게만 들리는 소리. */
    protected static void notify(ServerPlayer p, SoundEvent sound, float volume, float pitch) {
        p.connection.send(new ClientboundSoundPacket(BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound), SoundSource.MASTER,
                p.getX(), p.getY(), p.getZ(), volume, pitch, p.getRandom().nextLong()));
    }

    /** 한 사람의 정산: 칩을 주고, 기록하고, 결과 한 줄과 소리, 크게 땄으면 둘레에 알린다. text = 결과 줄의 앞부분, back = 돌려받는 칩 (건 것 포함). */
    protected void settle(UUID id, String name, long staked, long back, Component text) {
        settle(id, name, staked, back, 0, text);
    }

    /** keep = 돌려받는 칩 가운데 손에 주지 않고 테이블에 그대로 남겨 두는 만큼. */
    protected void settle(UUID id, String name, long staked, long back, long keep, Component text) {
        MinecraftServer server = level == null ? null : level.getServer();
        if (server == null) return;
        CasinoBank.credit(server, id, name, back - keep);
        CasinoBank.record(server, id, name, staked, back);
        long net = back - staked;
        ServerPlayer p = player(id);
        if (p != null) {
            MutableComponent line = Component.translatable(net > 0 ? "casino.newyearcountdown.result.win" : back > 0 ? "casino.newyearcountdown.result.push" : "casino.newyearcountdown.result.lose",
                    text, CasinoChips.format(staked), CasinoChips.format(back), CasinoChips.format(Math.abs(net)));
            p.sendSystemMessage(line.withStyle(net > 0 ? ChatFormatting.GOLD : back > 0 ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
            if (net > 0) notify(p, Casino.WIN, 0.9f, 1.0f);
        }
        if (net >= CasinoBank.BIG_WIN) {
            Component msg = Component.translatable("casino.newyearcountdown.result.big", name, getBlockState().getBlock().getName(), CasinoChips.format(net)).withStyle(ChatFormatting.AQUA);
            for (ServerPlayer q : nearby(32)) if (q != p) q.sendSystemMessage(msg);   // 딴 사람은 위의 결과 줄로 이미 안다
        }
    }

    public void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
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
