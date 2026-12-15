package dev.newyear.countdown.client;

import dev.newyear.countdown.discord.DiscordChat;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SystemChatTest {
    @BeforeAll static void bootstrap() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    private static GuiMessage server(int time, Component c) {
        return new GuiMessage(time, c, null, GuiMessageSource.SYSTEM_SERVER, GuiMessageTag.systemSinglePlayer());
    }

    @Test void sortsMessagesByKind() {
        assertEquals(SystemChat.Kind.CASINO, SystemChat.kind(Component.translatable("casino.newyearcountdown.lottery.settle.paid", 2, 60)));
        assertEquals(SystemChat.Kind.PLAY, SystemChat.kind(Component.translatable("yut.newyearcountdown.win")));
        assertEquals(SystemChat.Kind.EVENT, SystemChat.kind(Component.translatableWithFallback("bell.newyearcountdown.midnight", "§6[카운트다운] §f새해")));
        assertEquals(SystemChat.Kind.EVENT, SystemChat.kind(Component.literal("[불꽃] 쇼 1개를 멈췄습니다.")));
        assertEquals(SystemChat.Kind.NOTICE, SystemChat.kind(Component.translatable("multiplayer.player.joined", "친구")));
        assertEquals(SystemChat.Kind.CASINO, SystemChat.kind(Component.empty().append(Component.translatable("casino.newyearcountdown.x"))));
    }

    @Test void systemLineGetsBarAndIcon() {
        GuiMessage out = SystemChat.restyle(server(10, Component.translatable("casino.newyearcountdown.x")), null);
        assertSame(SystemChat.Kind.CASINO.tag, out.tag());
        assertTrue(out.content().getString().startsWith("\ue9a3 "));
    }

    @Test void onlyFirstLineOfABurstHasTheIcon() {
        Component c = Component.translatable("casino.newyearcountdown.x");
        GuiMessage first = SystemChat.restyle(server(10, c), null);
        GuiMessage second = SystemChat.restyle(server(10, c), first);
        assertSame(c, second.content());
        assertSame(first.tag(), second.tag());
        assertTrue(SystemChat.restyle(server(40, c), second).content().getString().startsWith("\ue9a3 "));
    }

    @Test void playerAndDiscordChatHaveNoBarAndKeepTheirText() {
        Component hi = Component.literal("안녕");
        GuiMessage player = SystemChat.restyle(new GuiMessage(1, hi, null, GuiMessageSource.PLAYER, GuiMessageTag.chatNotSecure()), null);
        assertNull(player.tag());
        assertSame(hi, player.content());

        Component plain = Component.empty().append(DiscordChat.discordIcon()).append(" ").append("친구");
        GuiMessage fallback = SystemChat.restyle(server(1, plain), null);
        assertNull(fallback.tag());
        assertSame(plain, fallback.content());

        GuiMessage[] rich = new GuiMessage[1];
        SystemChat.addDiscord(() -> rich[0] = SystemChat.restyle(server(1, hi), null));
        assertNull(rich[0].tag());
        assertSame(hi, rich[0].content());
        assertNotNull(SystemChat.restyle(server(1, hi), null).tag());
    }

    @Test void errorsKeepTheirColour() {
        Component red = Component.translatable("commands.x").withStyle(ChatFormatting.RED);
        assertEquals(red, SystemChat.restyle(server(1, red), null).content().getSiblings().getLast());
        Component join = Component.translatable("multiplayer.player.joined", "친구").withStyle(ChatFormatting.YELLOW);
        assertNotEquals(join, SystemChat.restyle(server(1, join), null).content().getSiblings().getLast());
    }
}
