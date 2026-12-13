package dev.newyear.countdown.gacha;

import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 윷판 상태. 말 8개(빨강 0~3, 파랑 4~7)의 위치, 차례, 남은 이동(던진 결과), 마지막으로 던진 윷가락 4개.
 * 규칙과 "누르면 무엇을 하나" 판정은 YutRules (클라이언트 안내와 같은 판정). 여기서는 그 결과를 실행하고 소리·말·동기화를 맡는다.
 * 할 일이 정해진 이동(고를 말이 하나, 갈 칸도 하나)은 결과가 나온 뒤 잠깐 있다가 저절로 옮긴다.
 * 던지기 연출은 클라이언트(YutBoardRenderer)가 animStart 부터 시간으로 그린다.
 */
public class YutBoardBlockEntity extends BlockEntity {
    public static final int THROW_TICKS = 20;
    /** 결과가 나온 뒤 윷가락을 보여 주는 동안은 판을 누를 수 없다. */
    public static final int SETTLE_TICKS = 10;
    /** 할 일이 정해진 이동을 저절로 하기까지 (결과가 나온 뒤 틱). */
    private static final int AUTO_DELAY = 16;

    public final int[] pieces = {YutRules.HOME, YutRules.HOME, YutRules.HOME, YutRules.HOME,
            YutRules.HOME, YutRules.HOME, YutRules.HOME, YutRules.HOME};   // 점 번호, HOME 대기, DONE 골인
    public int sticks;                // 비트 i = 1 이면 i번째 가락의 평평한 면이 위
    public int lastResult = -1;       // 1 도, 2 개, 3 걸, 4 윷, 5 모
    public int turn;                  // 0 빨강, 1 파랑
    public boolean canThrow = true;   // 지금 던질 수 있는지 (아니면 남은 이동을 써야 함)
    public final List<Integer> pending = new ArrayList<>();   // 남은 이동(칸 수)
    public int selected = YutRules.SEL_NONE;
    public int winner = -1;
    public long animStart = Long.MIN_VALUE / 2;

    private long announceAt = -1;
    private long resetArmedUntil;
    private long autoAt = -1;
    private int autoSel, autoSteps;
    private UUID thrower;

    public YutBoardBlockEntity(BlockPos pos, BlockState state) {
        super(Souvenirs.YUT_BE, pos, state);
    }

    // ------------------------------------------------------------------ 읽기 (서버·클라이언트 공용)

    /** 윷가락이 날거나 막 내려앉은 동안. */
    public boolean busy(long now) {
        return now < animStart + THROW_TICKS + SETTLE_TICKS;
    }

    /** 판 기준 (lx, lz) 를 지금 누르면 일어날 일. */
    public YutRules.Pick pick(double lx, double lz, boolean shift, long now) {
        return YutRules.pick(pieces, pending, selected, turn, canThrow, winner, busy(now), shift, lx, lz);
    }

    public int selectionPos(int sel) {
        return YutRules.selectionPos(pieces, sel);
    }

    public int count(int team, int where) {
        return YutRules.count(pieces, team, where);
    }

    // ------------------------------------------------------------------ 저장 / 동기화

    @Override
    protected void saveAdditional(ValueOutput nbt) {
        super.saveAdditional(nbt);
        nbt.putIntArray("pieces", pieces);
        nbt.putInt("sticks", sticks);
        nbt.putInt("result", lastResult);
        nbt.putInt("turn", turn);
        nbt.putBoolean("canThrow", canThrow);
        nbt.putIntArray("pending", pending.stream().mapToInt(Integer::intValue).toArray());
        nbt.putInt("selected", selected);
        nbt.putInt("winner", winner);
    }

    @Override
    protected void loadAdditional(ValueInput nbt) {
        super.loadAdditional(nbt);
        int[] p = nbt.getIntArray("pieces").orElse(new int[0]);
        for (int i = 0; i < pieces.length; i++) pieces[i] = i < p.length ? p[i] : YutRules.HOME;
        sticks = nbt.getIntOr("sticks", 0);
        lastResult = nbt.getIntOr("result", -1);
        turn = nbt.getIntOr("turn", 0);
        canThrow = nbt.getBooleanOr("canThrow", true);
        pending.clear();
        for (int v : nbt.getIntArray("pending").orElse(new int[0])) pending.add(v);
        selected = nbt.getIntOr("selected", YutRules.SEL_NONE);
        winner = nbt.getIntOr("winner", -1);
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider lookup) {
        return saveWithoutMetadata(lookup);
    }

    private void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override
    public boolean triggerEvent(int type, int data) {
        if (type == 1 && level != null) {
            animStart = level.getGameTime();
            return true;
        }
        return super.triggerEvent(type, data);
    }

    // ------------------------------------------------------------------ 상호작용 (서버)

    /** lx, lz: 판 기준 클릭 지점(0~1, 앞쪽이 +z). */
    public void interact(ServerPlayer p, double lx, double lz) {
        if (!(level instanceof ServerLevel sw)) return;
        YutRules.Pick k = pick(lx, lz, p.isShiftKeyDown(), sw.getGameTime());
        switch (k.kind()) {
            case YutRules.THROW -> throwSticks(sw, p);
            case YutRules.NEW_GAME -> resetGame(sw);
            case YutRules.RESET -> requestReset(sw, p);
            case YutRules.PIECE -> choose(sw, p, k.value());
            case YutRules.HOME_PICK -> choose(sw, p, YutRules.SEL_HOME);
            case YutRules.MOVE -> move(sw, selected, k.steps());
            case YutRules.CANCEL -> clearSelection(p);
            case YutRules.OTHER_SIDE -> say(p, Component.translatable("yut.newyearcountdown.not_turn", teamName(turn)), ChatFormatting.GRAY);
            case YutRules.BUSY -> say(p, Component.translatable("yut.newyearcountdown.busy"), ChatFormatting.GRAY);
            case YutRules.MOVE_FIRST -> say(p, Component.translatable("yut.newyearcountdown.move_first", teamName(turn)), ChatFormatting.GRAY);
            case YutRules.OVER -> say(p, Component.translatable("yut.newyearcountdown.over"), ChatFormatting.GRAY);
            default -> say(p, Component.translatable(pending.isEmpty() ? "yut.newyearcountdown.hint" : "yut.newyearcountdown.pick_piece", teamName(turn)),
                    ChatFormatting.GRAY);
        }
    }

    private static void say(ServerPlayer p, Component msg, ChatFormatting color) {
        p.sendOverlayMessage(msg.copy().withStyle(color));
    }

    private void clearSelection(ServerPlayer p) {
        if (selected != YutRules.SEL_NONE) {
            selected = YutRules.SEL_NONE;
            sync();
        }
        say(p, Component.translatable("yut.newyearcountdown.hint"), ChatFormatting.GRAY);
    }

    /** 말(또는 새 말)을 고른다. 갈 수 있는 칸이 하나뿐이면 바로 옮긴다. */
    private void choose(ServerLevel sw, ServerPlayer p, int sel) {
        if (pending.isEmpty()) {
            say(p, Component.translatable("yut.newyearcountdown.throw_first", teamName(turn)), ChatFormatting.GRAY);
            return;
        }
        List<int[]> targets = YutRules.targets(selectionPos(sel), pending);
        if (targets.size() == 1) {
            move(sw, sel, targets.get(0)[1]);
            return;
        }
        selected = sel;
        sw.playSound(null, worldPosition, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.7f, 1.6f);
        sync();
        say(p, Component.translatable("yut.newyearcountdown.choose_dest"), ChatFormatting.YELLOW);
    }

    private void move(ServerLevel sw, int sel, int steps) {
        if (sel == YutRules.SEL_NONE || !pending.contains(steps)) return;
        YutRules.Moved mv = YutRules.applyMove(pieces, turn, sel, steps);
        pending.remove(Integer.valueOf(steps));
        selected = YutRules.SEL_NONE;
        autoAt = -1;
        double[] at = mv.to() == YutRules.FIN ? worldXZ(YutRules.sideX(turn), YutRules.FIN_Z) : worldXZ(YutRules.POINTS[mv.to()][0], YutRules.POINTS[mv.to()][1]);
        sw.playSound(null, worldPosition, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 0.8f, 1.2f);
        sw.sendParticles(ParticleTypes.CRIT, at[0], worldPosition.getY() + 0.25, at[1], 5, 0.05, 0.03, 0.05, 0.02);
        Component name = Component.translatable(YutRules.nameKey(steps));
        if (mv.captured()) {
            canThrow = true;                     // 잡으면 한 번 더
            sw.playSound(null, worldPosition, SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.BLOCKS, 0.8f, 1.3f);
            broadcast(sw, Component.translatable("yut.newyearcountdown.captured", teamName(turn)).withStyle(ChatFormatting.GOLD));
        } else if (mv.to() == YutRules.FIN) {
            sw.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.9f, 1.4f);
            nearby(sw, Component.translatable("yut.newyearcountdown.finished", teamName(turn), mv.count()).withStyle(ChatFormatting.GREEN));
        } else {
            nearby(sw, Component.translatable("yut.newyearcountdown.moved", teamName(turn), name, mv.count()).withStyle(ChatFormatting.GREEN));
        }
        if (count(turn, YutRules.DONE) == 4) {
            winner = turn;
            pending.clear();
            canThrow = false;
            broadcast(sw, Component.translatable("yut.newyearcountdown.win", teamName(turn)).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            sw.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, worldPosition.getX() + 0.5, worldPosition.getY() + 0.6, worldPosition.getZ() + 0.5, 60, 0.8, 0.4, 0.8, 0.3);
            sw.playSound(null, worldPosition, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.BLOCKS, 1.0f, 1.0f);
        } else {
            endTurnIfDone(sw);
            planAuto(sw);
        }
        sync();
    }

    /** 남은 이동도 없고 더 던질 수도 없으면 상대 차례. */
    private void endTurnIfDone(ServerLevel sw) {
        if (pending.isEmpty() && !canThrow) {
            turn = 1 - turn;
            canThrow = true;
            broadcast(sw, Component.translatable("yut.newyearcountdown.turn", teamName(turn)).withStyle(turn == 0 ? ChatFormatting.RED : ChatFormatting.BLUE));
        }
    }

    /**
     * 고를 것이 하나뿐이면: 갈 칸도 하나면 잠깐 뒤 저절로 옮기고, 여럿이면 그 말을 미리 골라 갈 칸을 보여 준다.
     * 처음 던져 대기 말만 있을 때, 남은 말이 하나일 때 같은 뻔한 수를 매번 누르지 않아도 된다.
     */
    private void planAuto(ServerLevel sw) {
        int[] f = YutRules.forced(pieces, pending, turn, canThrow, winner);
        if (f == null) return;
        if (f[1] > 0) {
            autoAt = sw.getGameTime() + AUTO_DELAY;
            autoSel = f[0];
            autoSteps = f[1];
        } else if (selected == YutRules.SEL_NONE) {
            selected = f[0];
        }
    }

    private double[] worldXZ(double lx, double lz) {
        float yaw = getBlockState().getValue(YutBoardBlock.FACING).toYRot() * Mth.DEG_TO_RAD;
        double x = (lx - 0.5) * 3, z = (lz - 0.5) * 3;
        double c = Math.cos(yaw), s = Math.sin(yaw);
        return new double[]{worldPosition.getX() + 0.5 + x * c - z * s, worldPosition.getZ() + 0.5 + x * s + z * c};
    }

    private List<ServerPlayer> around(ServerLevel sw, double r) {
        return sw.getPlayers(pl -> pl.distanceToSqr(worldPosition.getX() + 0.5, worldPosition.getY(), worldPosition.getZ() + 0.5) <= r * r);
    }

    private void broadcast(ServerLevel sw, Component msg) {
        for (ServerPlayer o : around(sw, 24)) o.sendSystemMessage(msg);
    }

    /** 판 둘레 사람들의 화면 아래 한 줄 (누가 무엇을 했는지 다 같이 본다). */
    private void nearby(ServerLevel sw, Component msg) {
        for (ServerPlayer o : around(sw, 12)) o.sendOverlayMessage(msg);
    }

    private static Component teamName(int team) {
        return Component.translatable(team == 0 ? "yut.newyearcountdown.team.red" : "yut.newyearcountdown.team.blue")
                .withStyle(team == 0 ? ChatFormatting.RED : ChatFormatting.BLUE);
    }

    /** 웅크리고 던지는 자리를 두 번(3초 안에) 누르면 새 판. */
    private void requestReset(ServerLevel sw, ServerPlayer p) {
        if (sw.getGameTime() > resetArmedUntil) {
            resetArmedUntil = sw.getGameTime() + 60;
            say(p, Component.translatable("yut.newyearcountdown.reset_confirm"), ChatFormatting.YELLOW);
            return;
        }
        resetGame(sw);
    }

    private void resetGame(ServerLevel sw) {
        resetArmedUntil = 0;
        autoAt = -1;
        Arrays.fill(pieces, YutRules.HOME);
        pending.clear();
        turn = 0;
        canThrow = true;
        selected = YutRules.SEL_NONE;
        winner = -1;
        lastResult = -1;
        sw.playSound(null, worldPosition, SoundEvents.WOOD_BREAK, SoundSource.BLOCKS, 0.8f, 1.2f);
        broadcast(sw, Component.translatable("yut.newyearcountdown.reset").withStyle(ChatFormatting.YELLOW));
        sync();
    }

    private void throwSticks(ServerLevel sw, ServerPlayer p) {
        if (busy(sw.getGameTime()) || !canThrow || winner >= 0) return;
        int mask = 0;
        for (int i = 0; i < 4; i++) if (sw.getRandom().nextBoolean()) mask |= 1 << i;
        int flat = Integer.bitCount(mask);
        sticks = mask;
        lastResult = flat == 0 ? 5 : flat;    // 평평한 면이 1개 도 / 2개 개 / 3개 걸 / 4개 윷 / 0개 모
        canThrow = false;                     // 결과가 나오면(윷·모) 다시 열린다
        selected = YutRules.SEL_NONE;
        autoAt = -1;
        thrower = p.getUUID();
        animStart = sw.getGameTime();
        announceAt = sw.getGameTime() + THROW_TICKS;
        sw.blockEvent(worldPosition, getBlockState().getBlock(), 1, 0);
        sw.playSound(null, worldPosition, SoundEvents.ITEM_PICKUP, SoundSource.BLOCKS, 0.8f, 0.7f);
        sw.playSound(null, worldPosition, SoundEvents.BAMBOO_WOOD_PLACE, SoundSource.BLOCKS, 0.9f, 1.3f);
        sync();
    }

    public static void tick(Level world, BlockPos pos, BlockState state, YutBoardBlockEntity be) {
        if (!(world instanceof ServerLevel sw)) return;
        long now = sw.getGameTime();
        if (be.announceAt >= 0) {
            if (now == be.announceAt - 12) sw.playSound(null, pos, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.9f, 0.9f);
            if (now == be.announceAt - 6) sw.playSound(null, pos, SoundEvents.WOOD_HIT, SoundSource.BLOCKS, 0.7f, 1.2f);
            if (now >= be.announceAt) {
                be.announceAt = -1;
                be.announce(sw);
            }
        }
        if (be.autoAt >= 0 && now >= be.autoAt) {
            be.autoAt = -1;
            // 그 사이 상태가 바뀌었으면(누가 먼저 옮겼으면) 하지 않는다
            int[] f = YutRules.forced(be.pieces, be.pending, be.turn, be.canThrow, be.winner);
            if (f != null && f[0] == be.autoSel && f[1] == be.autoSteps) be.move(sw, f[0], f[1]);
        }
    }

    private void announce(ServerLevel sw) {
        int r = lastResult;
        boolean again = r >= 4;
        pending.add(r);
        if (again) canThrow = true;
        Component name = Component.translatable(YutRules.nameKey(r));
        ServerPlayer t = thrower == null ? null : sw.getServer().getPlayerList().getPlayer(thrower);
        Component who = t == null ? teamName(turn) : t.getDisplayName();
        broadcast(sw, Component.translatable("yut.newyearcountdown.result", who, name, r)
                .append(again ? Component.translatable("yut.newyearcountdown.again") : Component.empty())
                .withStyle(again ? ChatFormatting.GOLD : ChatFormatting.YELLOW));
        double cx = worldPosition.getX() + 0.5, cy = worldPosition.getY() + 0.25, cz = worldPosition.getZ() + 0.5;
        sw.sendParticles(again ? ParticleTypes.TOTEM_OF_UNDYING : ParticleTypes.HAPPY_VILLAGER, cx, cy + 0.2, cz, again ? 16 : 6, 0.3, 0.1, 0.3, again ? 0.2 : 0.0);
        sw.playSound(null, worldPosition, again ? SoundEvents.PLAYER_LEVELUP : SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.9f, again ? 1.5f : 1.3f);
        planAuto(sw);
        sync();
    }
}
