package dev.newyear.countdown.sparkler;

import dev.newyear.countdown.ModSounds;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** 우클릭으로 불을 붙인다. 여러 개를 들고 있으면 하나만 떼어 붙이고 나머지는 가방으로. */
public class SparklerItem extends Item {
    public SparklerItem(Properties props) {
        super(props);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (Sparkler.litAt(stack) != 0) return InteractionResult.PASS;
        if (level instanceof ServerLevel sl) {
            ItemStack rest = stack.getCount() > 1 ? stack.copyWithCount(stack.getCount() - 1) : ItemStack.EMPTY;
            stack.setCount(1);
            Sparkler.light(stack, System.currentTimeMillis(), sl.getRandom().nextInt());
            if (!rest.isEmpty()) player.getInventory().placeItemBackInInventory(rest, net.minecraft.util.Prediction.SERVER_ONLY);
            sl.playSound(null, player.getX(), player.getEyeY() - 0.3, player.getZ(), ModSounds.FW_SPARKLER_LIGHT, SoundSource.PLAYERS,
                    0.9f, 0.95f + sl.getRandom().nextFloat() * 0.1f);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, EquipmentSlot slot) {
        long lit = Sparkler.rawLit(stack);
        if (lit < 0) {
            // 명령어로 '불붙은 채' 받은 스파클러: 지금 붙인다
            Sparkler.light(stack, System.currentTimeMillis(), level.getRandom().nextInt());
            level.playSound(null, owner.getX(), owner.getEyeY() - 0.3, owner.getZ(), ModSounds.FW_SPARKLER_LIGHT, SoundSource.PLAYERS, 0.9f, 1f);
            return;
        }
        if (lit == 0 || System.currentTimeMillis() - lit < Sparkler.BURN_MS) return;
        level.playSound(null, owner.getX(), owner.getEyeY() - 0.3, owner.getZ(), ModSounds.FW_SPARKLER_OUT, SoundSource.PLAYERS, 0.7f, 1f);
        stack.setCount(0);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable(Sparkler.litAt(stack) != 0 ? "item.newyearcountdown.sparkler.lit" : "item.newyearcountdown.sparkler.desc")
                .withStyle(ChatFormatting.GRAY));
    }
}
