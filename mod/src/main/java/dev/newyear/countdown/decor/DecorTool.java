package dev.newyear.countdown.decor;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 꾸미기 도구: 우클릭 = 설정 창, SHIFT+우클릭 = 설정 복사, 좌클릭 = 붙여넣기.
 * 다른 종류의 블록에 붙여넣으면 이름이 같은 설정(색·크기·방식…)만 옮겨진다.
 */
public class DecorTool extends Item {
    /** 도구로 바꿀 수 없는 속성 (구조물의 칸 번호). */
    public static final java.util.Set<String> FIXED = java.util.Set.of("part", "x", "z");

    /** 놓은 자리에 묶인 속성: 다른 블록에 옮기거나 기본값으로 되돌리지 않는다. */
    public static final java.util.Set<String> PLACE = java.util.Set.of("facing", "mount", "piece", "slope", "turn");

    public DecorTool(Properties settings) {
        super(settings);
    }

    /** 꾸미기 블록을 바꿀 수 있는 사람: 크리에이티브이고 그곳에 지을 수 있어야 한다. */
    static boolean allowed(Player p, Level world, BlockPos pos) {
        return p.getAbilities().instabuild && p.mayBuild() && world.mayInteract(p, pos);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level world = ctx.getLevel();
        BlockPos pos = ctx.getClickedPos();
        if (!(world.getBlockState(pos).getBlock() instanceof DecorBlock) || ctx.getPlayer() == null) return InteractionResult.PASS;
        if (!(ctx.getPlayer() instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        if (!allowed(p, world, pos)) return InteractionResult.FAIL;
        if (p.isSecondaryUseActive()) copy(p, ctx.getItemInHand(), world, pos);
        else open(p, pos);
        return InteractionResult.SUCCESS;
    }

    /** 줄이 하나도 나가지 않는 고리를 눌렀으면 그리로 줄을 보낸 끝을 대신 연다. */
    private static BlockPos resolve(ServerPlayer p, BlockPos pos) {
        if (p.level().getBlockEntity(pos) instanceof DecorLinkEntity e && e.links().isEmpty()) {
            for (DecorLinkEntity o : DecorLinks.owners(p.level(), pos)) if (o.linkedTo(pos)) return o.getBlockPos();
        }
        return DecorFill.main(p.level(), pos, p.level().getBlockState(pos));
    }

    /** 블록 엔티티의 설정, 또는 블록 엔티티가 없는 조명의 그룹. */
    private static CompoundTag data(ServerPlayer p, BlockPos at) {
        if (p.level().getBlockEntity(at) instanceof DecorEntity e) return e.data().copy();
        CompoundTag t = new CompoundTag();
        if (p.level().getBlockState(at).getBlock() instanceof DecorBlock b && b.def.isLight() && b.def.field("Group") == null) {
            DecorLights.Member m = DecorLights.get(p.level().getServer()).at(p.level(), at);
            t.putString("Group", m == null ? "" : m.group());
            t.putInt("Order", m == null ? 0 : m.order());
        }
        return t;
    }

    static void open(ServerPlayer p, BlockPos pos) {
        BlockPos at = resolve(p, pos);
        CompoundTag data = data(p, at);
        ServerPlayNetworking.send(p, new DecorPackets.OpenS2C(at, data));
    }

    private static void copy(ServerPlayer p, ItemStack tool, Level world, BlockPos pos) {
        BlockState s = world.getBlockState(pos);
        CompoundTag state = new CompoundTag(), tag = new CompoundTag();
        for (String k : ((DecorBlock) s.getBlock()).def.props.keySet()) if (!FIXED.contains(k) && !PLACE.contains(k)) state.putString(k, DecorBlock.get(s, k));
        tag.put("State", state);
        BlockPos at = resolve(p, pos);
        tag.put("Data", data(p, at));
        CustomData.set(DataComponents.CUSTOM_DATA, tool, tag);
        say(p, "copied", s, ChatFormatting.AQUA);
        world.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.25f, 1.5f);
    }

    /** 좌클릭 (AttackBlockCallback, 서버). */
    static boolean paste(ServerPlayer p, ItemStack tool, BlockPos pos) {
        Level world = p.level();
        BlockState s = world.getBlockState(pos);
        if (!(s.getBlock() instanceof DecorBlock) || !allowed(p, world, pos)) return false;
        CompoundTag tag = tool.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (tag.isEmpty()) {
            say(p, "empty", s, ChatFormatting.YELLOW);
            return true;
        }
        BlockPos at = resolve(p, pos);
        CompoundTag data = data(p, at);
        data.merge(tag.getCompoundOrEmpty("Data"));
        set(p, at, tag.getCompoundOrEmpty("State"), data);
        say(p, "pasted", s, ChatFormatting.GREEN);
        world.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.25f, 1.9f);
        return true;
    }

    private static void say(ServerPlayer p, String key, BlockState s, ChatFormatting color) {
        p.sendOverlayMessage(Component.translatable("decor.newyearcountdown.tool." + key, s.getBlock().getName()).withStyle(color));
    }

    /** 설정 창에서 온 변경. 멀리서 보냈거나 권한이 없으면 무시한다. */
    static void edit(ServerPlayer p, BlockPos pos, CompoundTag state, CompoundTag data, boolean all) {
        if (!allowed(p, p.level(), pos) || p.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) > 64 * 64 || !p.level().isLoaded(pos)) return;
        if (!all) {
            set(p, pos, state, data);
            return;
        }
        int n = 0;
        for (BlockPos q : joined(p, pos)) if (allowed(p, p.level(), q)) {
            CompoundTag s = state.copy();
            for (String k : PLACE) if (!q.equals(pos)) s.remove(k);
            set(p, q, s, data);
            n++;
        }
        p.sendOverlayMessage(Component.translatable("decor.newyearcountdown.tool.all", n).withStyle(ChatFormatting.GREEN));
    }

    /** 이 칸과 맞닿아 이어진 같은 블록들 (대각선 포함, 최대 4096칸). 띄워 놓는 큰 장식은 24칸 안의 같은 방향·같은 높이 것까지. */
    private static java.util.Collection<BlockPos> joined(ServerPlayer p, BlockPos pos) {
        Level world = p.level();
        BlockState s = world.getBlockState(pos);
        java.util.Set<BlockPos> seen = new java.util.LinkedHashSet<>();
        if (!(s.getBlock() instanceof DecorBlock b)) return seen;
        if (b.def.kind.equals("sign") && b.def.beWhen.isEmpty()) {
            for (BlockPos q : BlockPos.betweenClosed(pos.offset(-24, 0, -24), pos.offset(24, 0, 24))) if (world.isLoaded(q)) {
                BlockState n = world.getBlockState(q);
                if (n.is(b) && DecorBlock.facing(n) == DecorBlock.facing(s)) seen.add(q.immutable());
            }
            return seen;
        }
        java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>(java.util.List.of(pos));
        seen.add(pos);
        while (!todo.isEmpty() && seen.size() < 4096) {
            BlockPos at = todo.poll();
            for (BlockPos q : BlockPos.betweenClosed(at.offset(-1, -1, -1), at.offset(1, 1, 1))) {
                if (seen.size() < 4096 && !seen.contains(q) && world.isLoaded(q) && world.getBlockState(q).is(b)) {
                    BlockPos i = q.immutable();
                    seen.add(i);
                    todo.add(i);
                }
            }
        }
        return seen;
    }

    private static void set(ServerPlayer p, BlockPos pos, CompoundTag state, CompoundTag data) {
        Level world = p.level();
        BlockState s = world.getBlockState(pos);
        if (!(s.getBlock() instanceof DecorBlock b)) return;
        BlockState to = s;
        for (String k : b.def.props.keySet()) {
            String v = state.getStringOr(k, "");
            if (!v.isEmpty() && !FIXED.contains(k)) to = DecorBlock.with(to, k, v);
        }
        if (to != s) b.change(world, pos, s, to);
        if (!data.isEmpty() && world.getBlockEntity(pos) instanceof DecorEntity e) e.apply(data);
        else if (data.contains("Group") && b.def.isLight() && b.def.field("Group") == null) {
            DecorLights.get(p.level().getServer()).assign(world, pos, LightGroup.name(data.getStringOr("Group", "")), data.getIntOr("Order", 0));
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(ItemStack stack, TooltipContext ctx, TooltipDisplay display, java.util.function.Consumer<Component> out, TooltipFlag flag) {
        for (int i = 1; i <= 3; i++) out.accept(Component.translatable("decor.newyearcountdown.tool.tip." + i).withStyle(ChatFormatting.GRAY));
    }
}
