package dev.newyear.countdown.client;

import java.util.Map;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** 웹 원작 icons.js 의 16×16 픽셀 아이콘 (글자 하나가 한 칸, '.' 은 비움). 색표도 원작 그대로. */
final class JjanIcons {
    private static final Map<Character, Integer> PAL = Map.ofEntries(
            Map.entry('k', 0x3b2a1f), Map.entry('g', 0x4f8f5a), Map.entry('G', 0x3a6e44), Map.entry('r', 0xc0392b),
            Map.entry('p', 0xf4e7d0), Map.entry('P', 0xdcc39b), Map.entry('a', 0xe9a54c), Map.entry('A', 0xc47a30),
            Map.entry('w', 0xfff6e2), Map.entry('y', 0xffe7a0), Map.entry('b', 0xb5651d), Map.entry('o', 0xe39a45),
            Map.entry('s', 0xbfe3ea));

    static final String[] EYE = {
            "................", "................", "................", ".....kkkkkk.....",
            "...kkppppppkk...", "..kppppkkpppPk..", ".kppppkaakppppk.", "kpppppkakkpppppk",
            ".kppppkkkkppppk.", "..kPpppkkppppk..", "...kkPPppPPkk...", ".....kkkkkk.....",
            "................", "................", "................", "................"};
    static final String[] BOTTLE = {
            "................", ".......kk.......", "......krrk......", "......kggk......",
            "......kgGk......", ".....kggGgk.....", "....kgggggGk....", "....kggggsGk....",
            "....kppppppk....", "....kpaaaapk....", "....kppppppk....", "....kgggggGk....",
            "....kggggsGk....", "....kgggggGk....", "....kkkkkkkk....", "................"};
    static final String[] ANJU = {
            "................", "..........kk....", ".........kwwk...", ".........kwwk...",
            "........kwkk....", ".......kwk......", "....kkkbk.......", "...kbobbbk......",
            "..kbooobbbk.....", "..kbbobbbbk.....", ".kkkbbbbbkkkkk..", "kppkkkkkkkpPppk.",
            ".kppppppppppPk..", "..kkPPPPPPPPk...", "....kkkkkkkk....", "................"};
    static final String[] SIP = {
            "................", "...y......y.....", ".....y.y........", "..kkkkkkkkk.....",
            ".kwwwwwwwwwk....", ".kwwwwwwwwwkkk..", ".kaaayaaaaAk.kk.", ".kaaaaaayaAk..k.",
            ".kayaaaaaaAk..k.", ".kaaaaayaaAk..k.", ".kaaaaaaaaAk.kk.", ".kaayaaaaaAkkk..",
            ".kaaaaaaaaAk....", ".kAAAAAAAAAk....", "..kkkkkkkkk.....", "................"};
    static final String[] REFILL = {
            ".kk.............", "krrk............", ".kgGk...........", "..kgGkk.........",
            "..kggGgk........", "...kggGgk.......", "....kggGgk......", ".....kggGk......",
            "......kkkk......", ".........a......", ".........a......", "......ks.a..k...",
            "......kswwwwk...", "......ksaaaak...", "......ksaaAAk...", ".......kkkkk...."};

    private JjanIcons() {}

    static void draw(GuiGraphicsExtractor ctx, String[] icon, float x, float y, float scale) {
        draw(ctx, icon, x, y, scale, 1f);
    }

    /** (x, y) 왼쪽 위에 한 칸 = scale 픽셀로 그린다. alpha < 1 이면 흐리게(쓸 수 없는 버튼). */
    static void draw(GuiGraphicsExtractor ctx, String[] icon, float x, float y, float scale, float alpha) {
        if (icon == null) return;
        int a = Math.round(255 * alpha) << 24;
        ctx.pose().pushMatrix();
        ctx.pose().translate(x, y);
        ctx.pose().scale(scale, scale);
        for (int r = 0; r < icon.length; r++) {
            String row = icon[r];
            int c = 0;
            while (c < row.length()) {
                char ch = row.charAt(c);
                if (ch == '.') { c++; continue; }
                int end = c + 1;
                while (end < row.length() && row.charAt(end) == ch) end++;
                Integer rgb = PAL.get(ch);
                if (rgb != null) ctx.fill(c, r, end, r + 1, a | rgb);
                c = end;
            }
        }
        ctx.pose().popMatrix();
    }
}
