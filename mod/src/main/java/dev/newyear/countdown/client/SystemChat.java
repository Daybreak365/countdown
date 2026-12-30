package dev.newyear.countdown.client;

import dev.newyear.countdown.discord.DiscordChat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.ObjectContents;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.chat.contents.objects.AtlasSprite;
import org.jspecify.annotations.Nullable;

/**
 * 채팅창에서 시스템 메시지를 유저·디스코드 채팅과 다르게 보이게 한다 (ChatComponentMixin 이 채팅 한 줄을 만들 때 부른다).
 *
 * <p>바닐라는 유저 채팅·디스코드·시스템 메시지에 모두 같은 회색 막대를 붙인다. 여기서는 막대를 시스템 메시지만의 표시로 쓴다:
 * 종류({@link Kind})마다 막대 색과 앞에 붙는 아이콘이 다르고, 유저 채팅과 디스코드에는 막대가 없다. 접속·명령 결과·도전 과제 같은 기본 알림은
 * 글자도 옅게 한다. 서버 입장·퇴장은 그 알림과 같은 모양에 아이콘만 따로 쓰고, 사망 메시지는 해골과 붉은 막대를 쓴다. 빈칸으로 들여 쓴 줄은 윗줄에 딸린 설명(복권 등수 등)이라 아이콘 없이 막대만 잇는다.
 */
public final class SystemChat {
    /** 메시지 종류: 막대 색, 아이콘 글리프(tools/casino/key_glyphs.py), 막대에 마우스를 올리면 보일 이름, 글자를 옅게 할지. */
    public enum Kind {
        CASINO(0xF4CB3C, "\ue9a3", "casino", false),
        PLAY(0x5FC46A, "\ue9a7", "play", false),
        EVENT(0xFF6F7D, "\ue9a8", "event", false),
        NOTICE(0x8C96A3, "\ue9a9", "notice", true),
        /** 서버 입장·퇴장: 기본 알림처럼 회색 막대·옅은 글자, 아이콘만 따로 (사람 + 초록 더하기 / 빨강 빼기). */
        JOIN(0x8C96A3, "\ue9ac", "join", true),
        LEAVE(0x8C96A3, "\ue9ad", "leave", true),
        /** 사망 메시지 (플레이어, 이름 붙인 동물): 해골. */
        DEATH(0x9A4A55, "\ue9b3", "death", true);

        final String icon;
        final GuiMessageTag tag;
        final boolean dim;

        Kind(int color, String icon, String name, boolean dim) {
            this.icon = icon;
            this.dim = dim;
            this.tag = new GuiMessageTag(color, null, Component.translatable("gui.newyearcountdown.chat." + name), "System");
        }
    }

    /** 기본 알림의 옅은 글자색. */
    private static final TextColor DIM = TextColor.fromRgb(0xA9B2BD);

    private static boolean discord;

    private SystemChat() {}

    /** add 가 채팅에 넣는 줄은 디스코드 채팅이다 (시스템 메시지로 넣지만 시스템 메시지가 아니다). */
    public static void addDiscord(Runnable add) {
        discord = true;
        try {
            add.run();
        } finally {
            discord = false;
        }
    }

    /** 채팅창에 들어갈 한 줄을 꾸민다. */
    public static GuiMessage restyle(GuiMessage m) {
        if (m.source() == GuiMessageSource.PLAYER) {
            return m.tag() == GuiMessageTag.chatNotSecure() ? with(m, m.content(), null) : m;
        }
        // 디스코드 줄의 글(content)은 DiscordMediaClient 가 같은 객체인지로 다시 찾으므로 건드리지 않는다
        if (discord || fromDiscord(m.content())) return with(m, m.content(), null);
        Kind kind = kind(m.content());
        Component text = kind.dim ? dim(m.content()) : m.content();
        if (!m.content().getString().startsWith(" ")) text = Component.empty().append(Component.literal(kind.icon + " ").withStyle(ChatFormatting.WHITE)).append(text);
        return with(m, text, kind.tag);
    }

    private static GuiMessage with(GuiMessage m, Component content, @Nullable GuiMessageTag tag) {
        return new GuiMessage(m.addedTime(), content, m.signature(), m.source(), tag);
    }

    /** 이 모드의 번역 키(앞머리)나 정해진 머리말로 종류를 가린다. 겉이 빈 묶음이면 안쪽 첫 글을 본다. */
    static Kind kind(Component c) {
        if (c.getContents() instanceof TranslatableContents t) {
            String key = t.getKey();
            if (key.startsWith("multiplayer.player.joined")) return Kind.JOIN;   // .renamed (이름을 바꾸고 들어옴) 포함
            if (key.equals("multiplayer.player.left")) return Kind.LEAVE;
            if (key.startsWith("death.")) return Kind.DEATH;
            int dot = key.indexOf('.');
            if (dot < 0 || !key.startsWith("newyearcountdown.", dot + 1)) return Kind.NOTICE;
            return switch (key.substring(0, dot)) {
                case "casino" -> Kind.CASINO;
                case "yut", "gacha", "item", "farm", "fishing" -> Kind.PLAY;
                case "bell", "omikuji", "sebae", "jjan", "photobooth", "wish" -> Kind.EVENT;
                default -> Kind.NOTICE;
            };
        }
        if (c.getContents() instanceof PlainTextContents p && !p.text().isBlank()) {
            return p.text().startsWith("[불꽃]") || p.text().startsWith("❄ ") ? Kind.EVENT : Kind.NOTICE;
        }
        return c.getSiblings().isEmpty() ? Kind.NOTICE : kind(c.getSiblings().getFirst());
    }

    /** 바닐라 알림(접속·도전 과제·명령 결과)의 기본색과 노란색을 옅은 회색으로. 빨간 오류와 직접 쓴 글(공지)은 그대로 둔다. */
    private static Component dim(Component c) {
        if (!(c.getContents() instanceof TranslatableContents)) return c;
        TextColor color = c.getStyle().getColor();
        if (color != null && !color.equals(TextColor.fromLegacyFormat(ChatFormatting.YELLOW))) return c;
        return c.copy().withStyle(s -> s.withColor(DIM));
    }

    /** 첫 글자가 디스코드 아이콘인 줄 (미리보기를 끈 서버가 그냥 글로 보낸 디스코드 채팅). */
    static boolean fromDiscord(Component c) {
        while (!c.getSiblings().isEmpty() && c.getContents() instanceof PlainTextContents p && p.text().isEmpty()) c = c.getSiblings().getFirst();
        return c.getContents() instanceof ObjectContents o && o.contents() instanceof AtlasSprite s && DiscordChat.DISCORD_ICON.equals(s.atlas());
    }
}
