package dev.newyear.countdown.client;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** 포켓볼과 볼링을 하는 동안의 화면에 함께 쓰는 글 상자. */
final class MatchHud {
    private MatchHud() {}

    /** 가운데 맞춘 안내 한 줄. 좁은 화면이면 두 줄로 나눈다. */
    static void hint(GuiGraphicsExtractor ctx, Font font, int y, Component... parts) {
        List<MutableComponent> lines = new ArrayList<>();
        int room = ctx.guiWidth() - 24;
        for (Component p : parts) {
            if (p == null) continue;
            MutableComponent last = lines.isEmpty() ? null : lines.get(lines.size() - 1), joined = last == null ? null : last.copy().append("§8  ·  §r").append(p);
            if (joined == null || font.width(joined) > room) lines.add(p.copy());
            else lines.set(lines.size() - 1, joined);
        }
        y -= (lines.size() - 1) * 6;
        for (Component l : lines) {
            int hw = font.width(l) / 2 + 6, x = ctx.guiWidth() / 2;
            ctx.fill(x - hw, y - 3, x + hw, y + 11, 0xA0101418);
            ctx.centeredText(font, l, x, y, 0xFFE6ECF2);
            y += 14;
        }
    }

    static void banner(GuiGraphicsExtractor ctx, Font font, Component t, int x, int y, int color) {
        int hw = font.width(t) / 2 + 10;
        ctx.fill(x - hw, y - 6, x + hw, y + 14, 0xB0101418);
        ctx.fill(x - hw, y + 13, x + hw, y + 14, color);
        ctx.centeredText(font, t, x, y, color);
    }
}
