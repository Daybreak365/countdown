package dev.newyear.countdown.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.newyear.countdown.client.SystemChat;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** 시스템 메시지에 종류별 색 막대와 아이콘을 붙이고, 유저·디스코드 채팅에서는 막대를 뗀다 (SystemChat). */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
    @ModifyExpressionValue(method = "addMessage", at = @At(value = "NEW", target = "net/minecraft/client/multiplayer/chat/GuiMessage"))
    private GuiMessage newyearcountdown$restyle(GuiMessage message) {
        return SystemChat.restyle(message);
    }
}
