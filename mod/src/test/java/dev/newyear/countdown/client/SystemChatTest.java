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
        assertEquals(SystemChat.Kind.JOIN, SystemChat.kind(Component.translatable("multiplayer.player.joined", "친구")));
        assertEquals(SystemChat.Kind.JOIN, SystemChat.kind(Component.translatable("multiplayer.player.joined.renamed", "친구", "옛이름")));
        assertEquals(SystemChat.Kind.LEAVE, SystemChat.kind(Component.translatable("multiplayer.player.left", "친구")));
        assertEquals(SystemChat.Kind.NOTICE, SystemChat.kind(Component.translatable("chat.type.advancement.task", "친구", "돌 시대")));
        assertEquals(SystemChat.Kind.CASINO, SystemChat.kind(Component.empty().append(Component.translatable("casino.newyearcountdown.x"))));
    }

    @Test void systemLineGetsBarAndIcon() {
        GuiMessage out = SystemChat.restyle(server(10, Component.translatable("casino.newyearcountdown.x")));
        assertSame(SystemChat.Kind.CASINO.tag, out.tag());
        assertTrue(out.content().getString().startsWith("\ue9a3 "));
    }

    /** 내 결과 줄과 같은 틱에 나온 "○○ 님이 … 땄습니다!" 도 아이콘이 있어야 유저 채팅과 헷갈리지 않는다. */
    /** 입장·퇴장은 기본 알림처럼 회색 막대와 옅은 글자, 아이콘만 사람 + 더하기/빼기. */
    @Test void joinAndLeaveGetTheirOwnIcons() {
        GuiMessage joined = SystemChat.restyle(server(10, Component.translatable("multiplayer.player.joined", "친구").withStyle(ChatFormatting.YELLOW)));
        assertSame(SystemChat.Kind.JOIN.tag, joined.tag());
        assertTrue(joined.content().getString().startsWith("\ue9ac "));
        assertEquals(SystemChat.Kind.NOTICE.tag.indicatorColor(), joined.tag().indicatorColor());
        GuiMessage left = SystemChat.restyle(server(10, Component.translatable("multiplayer.player.left", "친구").withStyle(ChatFormatting.YELLOW)));
        assertSame(SystemChat.Kind.LEAVE.tag, left.tag());
        assertTrue(left.content().getString().startsWith("\ue9ad "));
        assertNotEquals(net.minecraft.network.chat.TextColor.fromLegacyFormat(ChatFormatting.YELLOW), left.content().getSiblings().get(1).getStyle().getColor());
    }

    @Test void deathsGetASkull() {
        Component death = Component.translatable("death.attack.mob", "친구", "좀비");
        assertEquals(SystemChat.Kind.DEATH, SystemChat.kind(death));
        assertEquals(SystemChat.Kind.DEATH, SystemChat.kind(Component.translatable("death.fell.accident.generic", "친구")));
        assertEquals(SystemChat.Kind.NOTICE, SystemChat.kind(Component.translatable("deathScreen.title")));
        GuiMessage out = SystemChat.restyle(server(10, death));
        assertSame(SystemChat.Kind.DEATH.tag, out.tag());
        assertTrue(out.content().getString().startsWith("\ue9b3 "));
    }

    @Test void everyMessageHasTheIconExceptIndentedLines() {
        for (String key : new String[]{"casino.newyearcountdown.result.win", "casino.newyearcountdown.result.big"}) {
            assertTrue(SystemChat.restyle(server(10, Component.translatable(key))).content().getString().startsWith("\ue9a3 "));
        }
        Component detail = Component.translatableWithFallback("casino.newyearcountdown.x", "  1등 500칩");
        GuiMessage out = SystemChat.restyle(server(10, detail));
        assertSame(detail, out.content());
        assertSame(SystemChat.Kind.CASINO.tag, out.tag());
    }

    @Test void playerAndDiscordChatHaveNoBarAndKeepTheirText() {
        Component hi = Component.literal("안녕");
        GuiMessage player = SystemChat.restyle(new GuiMessage(1, hi, null, GuiMessageSource.PLAYER, GuiMessageTag.chatNotSecure()));
        assertNull(player.tag());
        assertSame(hi, player.content());

        Component plain = Component.empty().append(DiscordChat.discordIcon()).append(" ").append("친구");
        GuiMessage fallback = SystemChat.restyle(server(1, plain));
        assertNull(fallback.tag());
        assertSame(plain, fallback.content());

        GuiMessage[] rich = new GuiMessage[1];
        SystemChat.addDiscord(() -> rich[0] = SystemChat.restyle(server(1, hi)));
        assertNull(rich[0].tag());
        assertSame(hi, rich[0].content());
        assertNotNull(SystemChat.restyle(server(1, hi)).tag());
    }

    @Test void errorsKeepTheirColour() {
        Component red = Component.translatable("commands.x").withStyle(ChatFormatting.RED);
        assertEquals(red, SystemChat.restyle(server(1, red)).content().getSiblings().getLast());
        Component join = Component.translatable("multiplayer.player.joined", "친구").withStyle(ChatFormatting.YELLOW);
        assertNotEquals(join, SystemChat.restyle(server(1, join)).content().getSiblings().getLast());
    }
}
