package dev.newyear.countdown.decor;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 줄조명·벨벳 로프·솔가지 줄: 첫 곳을 우클릭하고 둘째 곳을 우클릭하면 이어진다. 빈 면을 누르면 작은 고리가 함께 놓인다.
 * 허공 우클릭 = 이 줄의 설정 창, SHIFT+우클릭 = 첫 곳 취소. 이어진 두 곳을 다시 이으면 끊어진다.
 */
public class DecorLinkItem extends Item {
    /** 설정 창 꾸러미에서 "손에 든 줄" 을 뜻하는 자리. 좌표의 y 는 12비트로 오가므로 -2048 이 끝이다. */
    public static final BlockPos IN_HAND = new BlockPos(0, -2048, 0);

    private final String anchor, kind;

    /** anchor = 끝에 놓을 블록 이름, kind = 새 줄의 Kind (비우면 기본값). */
    public DecorLinkItem(String anchor, String kind, Properties settings) {
        super(settings);
        this.anchor = anchor;
        this.kind = kind;
    }

    public DecorDef def() {
        return Decor.block(anchor).def;
    }

    /** 아이템에 담긴 줄 설정 (빠진 것은 기본값). */
    public CompoundTag settings(ItemStack stack) {
        CompoundTag raw = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getCompoundOrEmpty("Link");
        if (!kind.isEmpty()) raw.putString("Kind", kind);
        return DecorEntity.clean(def(), raw);
    }

    /** 첫 곳. 아직 고르지 않았으면 null. */
    public static BlockPos first(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getLong("First").map(BlockPos::of).orElse(null);
    }

    private static void first(ItemStack stack, BlockPos pos) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> {
            if (pos == null) t.remove("First");
            else t.putLong("First", pos.asLong());
        });
    }

    static void configure(ServerPlayer p, CompoundTag data) {
        ItemStack s = p.getMainHandItem();
        if (s.getItem() instanceof DecorLinkItem i) CustomData.update(DataComponents.CUSTOM_DATA, s, t -> t.put("Link", DecorEntity.clean(i.def(), data)));
    }

    @Override
    public InteractionResult use(Level world, Player player, InteractionHand hand) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p) {
            ItemStack s = p.getItemInHand(hand);
            if (p.isSecondaryUseActive()) {
                if (first(s) != null) say(p, "cancel", ChatFormatting.GRAY);
                first(s, null);
            } else {
                ServerPlayNetworking.send(p, new DecorPackets.OpenS2C(IN_HAND, settings(s)));
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Level world = ctx.getLevel();
        if (ctx.getPlayer() == null || !DecorTool.allowed(ctx.getPlayer(), world, ctx.getClickedPos())) return InteractionResult.FAIL;
        if (!(ctx.getPlayer() instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
        ItemStack stack = ctx.getItemInHand();
        if (p.isSecondaryUseActive()) {
            if (first(stack) != null) say(p, "cancel", ChatFormatting.GRAY);
            first(stack, null);
            return InteractionResult.SUCCESS;
        }
        BlockPos at = anchorAt(ctx);
        if (at == null) {
            say(p, "no_room", ChatFormatting.RED);
            return InteractionResult.FAIL;
        }
        BlockPos from = first(stack);
        if (from == null || !DecorLinks.isAnchor(world.getBlockState(from)) || from.equals(at)) {
            first(stack, at);
            say(p, "first", ChatFormatting.AQUA);
        } else {
            int r = DecorLinks.toggle(world, from, at, settings(stack));
            if (r < 0) {
                say(p, "too_far", ChatFormatting.RED, DecorLinks.MAX_LENGTH);
                return InteractionResult.FAIL;
            }
            // 이어서 다음 곳을 누르면 계속 이어진다
            first(stack, r > 0 ? at : null);
            say(p, r > 0 ? "linked" : "unlinked", r > 0 ? ChatFormatting.GREEN : ChatFormatting.YELLOW);
        }
        world.playSound(null, at, SoundEvents.TRIPWIRE_ATTACH, SoundSource.BLOCKS, 0.6f, 1.3f);
        return InteractionResult.SUCCESS;
    }

    /** 누른 고리, 아니면 누른 면에 새로 놓은 고리. */
    private BlockPos anchorAt(UseOnContext ctx) {
        Level world = ctx.getLevel();
        Block block = Decor.block(anchor);
        if (world.getBlockState(ctx.getClickedPos()).is(block)) return ctx.getClickedPos();
        BlockPlaceContext place = new BlockPlaceContext(ctx);
        BlockPos pos = place.getClickedPos();
        if (world.getBlockState(pos).is(block)) return pos;
        if (!place.canPlace()) return null;
        BlockState s = block.getStateForPlacement(place);
        if (s == null || !world.setBlock(pos, s, Block.UPDATE_ALL_IMMEDIATE)) return null;
        return pos;
    }

    private static void say(ServerPlayer p, String key, ChatFormatting color, Object... args) {
        p.sendOverlayMessage(Component.translatable("decor.newyearcountdown.link." + key, args).withStyle(color));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(ItemStack stack, TooltipContext ctx, TooltipDisplay display, java.util.function.Consumer<Component> out, TooltipFlag flag) {
        for (int i = 1; i <= 3; i++) out.accept(Component.translatable("decor.newyearcountdown.link.tip." + i, DecorLinks.MAX_LENGTH).withStyle(ChatFormatting.GRAY));
    }
}
