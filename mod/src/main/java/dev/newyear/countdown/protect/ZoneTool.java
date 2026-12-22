package dev.newyear.countdown.protect;

import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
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
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/**
 * 구역 도구: 좌클릭 = 첫 모서리, 우클릭 = 둘째 모서리, SHIFT+우클릭(허공도 됨) = 구역 창.
 * 들고 있으면 구역과 고른 범위의 테두리가 보인다. 관리자만 쓸 수 있다.
 */
public class ZoneTool extends Item {
    /** 클라이언트가 채운다: 구역 창 열기. */
    public static Runnable openScreen = () -> {};

    public ZoneTool(Properties settings) {
        super(settings);
    }

    public static BlockPos corner(ItemStack s, String key) {
        CompoundTag t = s.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return t.getLong(key).map(BlockPos::of).orElse(null);
    }

    /** 모서리를 고른다 (서버). */
    static void pick(ServerPlayer p, ItemStack s, BlockPos at, boolean first) {
        if (!Zones.canManage(p)) {
            p.sendOverlayMessage(Component.translatable("zone.newyearcountdown.admin_only").withStyle(ChatFormatting.YELLOW));
            return;
        }
        BlockPos a = first ? at : corner(s, "A"), b = first ? corner(s, "B") : at;
        CustomData.set(DataComponents.CUSTOM_DATA, s, ZonePackets.corners(a, b));
        p.sendOverlayMessage(Component.translatable("zone.newyearcountdown.corner." + (first ? 1 : 2), at.getX(), at.getY(), at.getZ()).withStyle(ChatFormatting.AQUA));
        p.level().playSound(null, at, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.25f, first ? 1.3f : 1.6f);
    }

    @Override
    public InteractionResult useOn(UseOnContext ctx) {
        Player p = ctx.getPlayer();
        if (p == null) return InteractionResult.PASS;
        if (p.isSecondaryUseActive()) return open(ctx.getLevel());
        if (p instanceof ServerPlayer s) pick(s, ctx.getItemInHand(), ctx.getClickedPos(), false);
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(Level level, Player p, InteractionHand hand) {
        return open(level);
    }

    private static InteractionResult open(Level level) {
        if (level.isClientSide()) openScreen.run();
        return InteractionResult.SUCCESS;
    }

    @Override
    @SuppressWarnings("deprecation")
    public void appendHoverText(ItemStack stack, TooltipContext ctx, TooltipDisplay display, Consumer<Component> out, TooltipFlag flag) {
        for (int i = 1; i <= 3; i++) out.accept(Component.translatable("zone.newyearcountdown.tool.tip." + i).withStyle(ChatFormatting.GRAY));
    }
}
