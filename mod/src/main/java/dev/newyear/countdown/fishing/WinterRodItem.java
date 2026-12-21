package dev.newyear.countdown.fishing;

import dev.newyear.countdown.fishing.FishRules.Rod;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/**
 * 겨울 낚싯대. 누르는 순간의 판단(던질지, 챌지, 거둘지)은 화면이 하고 패킷으로 알린다: 입질을 보고 챈 시간을 지연 없이 재려는 것이다.
 * 서버의 use 는 아무 일도 하지 않는다.
 */
public class WinterRodItem extends Item {
    /** 클라이언트가 채우는 우클릭 처리. true 면 힘 모으기를 시작한다. */
    public interface ClientUse {
        boolean use(Player player, InteractionHand hand);

        void release(Player player, int ticks);
    }

    public static @Nullable ClientUse client;
    /** 힘이 다 모이는 틱. */
    public static final int FULL = 22;

    public final Rod rod;

    public WinterRodItem(Rod rod, Properties props) {
        super(props);
        this.rod = rod;
    }

    /** 이 사람이 든 낚싯대의 손. 없으면 null. */
    public static @Nullable InteractionHand hand(Player p) {
        if (p.getMainHandItem().getItem() instanceof WinterRodItem) return InteractionHand.MAIN_HAND;
        return p.getOffhandItem().getItem() instanceof WinterRodItem ? InteractionHand.OFF_HAND : null;
    }

    public static @Nullable Rod rodOf(Player p) {
        InteractionHand h = hand(p);
        return h == null ? null : ((WinterRodItem) p.getItemInHand(h).getItem()).rod;
    }

    /** 누른 틱으로 모은 힘 0 ~ 1. 톡 눌러도 조금은 날아간다. */
    public static float power(int ticks) {
        return Math.min(1f, ticks / (float) FULL);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide() && client != null && client.use(player, hand)) player.startUsingItem(hand);
        return InteractionResult.CONSUME;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 72000;
    }

    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity entity, int remaining) {
        if (level.isClientSide() && client != null && entity instanceof Player p) client.release(p, getUseDuration(stack, entity) - remaining);
        return false;
    }

    /** 서버: 힘을 모으는 모습을 남에게 보여 준다. */
    static void charge(ServerPlayer p) {
        InteractionHand h = hand(p);
        if (h != null && FloatEntity.of(p) == null && !p.isUsingItem()) p.startUsingItem(h);
    }

    /** 서버: 던진다. */
    static void cast(ServerPlayer p, float power) {
        InteractionHand h = hand(p);
        if (h == null || p.isSpectator() || !p.isAlive()) return;
        p.stopUsingItem();
        if (FloatEntity.of(p) != null) return;
        FloatEntity.launch(p, ((WinterRodItem) p.getItemInHand(h).getItem()).rod, Float.isFinite(power) ? Math.max(0, Math.min(1, power)) : 0);
        p.swing(h, SwingAnimation.DEFAULT, false);   // 던진 사람의 화면은 낚싯대가 스스로 움직인다
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag type) {
        tooltip.accept(Component.translatable("item.newyearcountdown." + rod.id + ".desc").withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("fishing.newyearcountdown.rod.cast", rod.cast).withStyle(ChatFormatting.DARK_GRAY));
        tooltip.accept(Component.translatable("fishing.newyearcountdown.rod.how").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.accept(Component.translatable("fishing.newyearcountdown.rod.book").withStyle(ChatFormatting.DARK_GRAY));
        super.appendHoverText(stack, context, display, tooltip, type);
    }
}
