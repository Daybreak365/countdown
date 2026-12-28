package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.omikuji.Fortunes;
import dev.newyear.countdown.omikuji.OmikujiTexts;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * 오미쿠지 종이를 GUI 에 그린다. 호출하는 쪽이 행렬(이동/크기/회전)을 맞춰 두면, 종이 중심이 (0,0) 이다.
 * 신사에서 뽑는 종이의 형식 그대로다: 물결 테두리 안에 글을 오른쪽 줄부터 세로로 쓴다. 글은 한국어.
 * 앞면은 위에서부터 시 / 총운 / 운세 등급 / 풀이 일곱 가지 / 풀이 여섯 가지, 뒷면은 신의 가르침.
 * extraNo == 0 이면 "첫 뽑기(메인)": 따뜻한 흰 종이에 붉은 '복' 도장. 1 이상이면 "추가 뽑기": 푸른 기가 도는 종이에 청회색 '추' 도장.
 * 테두리와 칸은 그림(tools/omikuji/textures.py)이고, 아래 자리 상수는 그 그림과 같은 값이다.
 */
public final class OmikujiPaper {
    public static final int W = 200, H = 490;

    private static final Identifier FRONT = ModReg.id("textures/gui/omikuji/front.png"), BACK = ModReg.id("textures/gui/omikuji/back.png");
    private static final int INK = 0xFF2C282A, FAINT = 0xFF8A7F74;
    /** 글자 하나의 세로 간격, 줄 간격. */
    private static final int STEP = 9, PITCH = 12;
    private static final int RIGHT = 178;                       // 오른쪽 첫 줄의 가운데
    private static final int POEM_Y = 43, GENERAL_Y = 128, FORTUNE_Y = 236, UPPER_Y = 262, LOWER_Y = 373;
    static final int GENERAL_ROWS = 11, GENERAL_COLUMNS = 14, ITEM_ROWS = 8, ITEM_COLUMNS = 2;
    static final int POEM_COLUMNS = 6, POEM_ROWS = 8;
    static final int BACK_ROWS = 18, BACK_COLUMNS = 7;

    private OmikujiPaper() {}

    public static int fortuneColor(int result) {
        return Fortunes.get(result).paper();
    }

    private static int a(int argb, float alpha) {
        int out = Math.round((argb >>> 24) * Math.max(0f, Math.min(1f, alpha)));
        return (out << 24) | (argb & 0xFFFFFF);
    }

    /** 앞면. */
    public static void draw(GuiGraphicsExtractor ctx, Font tr, OmikujiBook.Entry e, float alpha, int extraNo) {
        begin(ctx, FRONT, alpha, extraNo);
        OmikujiTexts.Text text = e.text();
        int ink = a(INK, alpha);

        // 머리: 도장, 제목, 번호
        big(ctx, tr, extraNo == 0 ? "새해 운세" : "추가 운세", W / 2f, 9, 2, ink);
        String number = "제 " + e.number + "번";
        ctx.text(tr, number, W - 12 - tr.width(number), 17, ink, false);
        seal(ctx, tr, extraNo == 0, alpha);

        // 시: 세 층으로 어긋나게 쓴 짧은 줄들
        String[] poem = text.poem();
        int gap = 26, x = W / 2 + gap * (poem.length - 1) / 2;
        for (int i = 0; i < poem.length; i++) column(ctx, tr, poem[i], x - gap * i, POEM_Y + (i % 3) * STEP, ink);

        // 총운
        List<String> general = OmikujiTexts.columns(text.general(), GENERAL_ROWS);
        int first = RIGHT - Math.max(0, GENERAL_COLUMNS - general.size()) * PITCH / 2;      // 글이 짧으면 가운데로
        for (int i = 0; i < general.size(); i++) column(ctx, tr, general.get(i), first - i * PITCH, GENERAL_Y, ink);

        // 운세 칸: 오른쪽 "운세", 왼쪽 등급
        big(ctx, tr, "운 세", 144, FORTUNE_Y, 2, ink);
        big(ctx, tr, spaced(gradeName(e.result)), 56, FORTUNE_Y, 2, a(fortuneColor(e.result), alpha));

        items(ctx, tr, OmikujiTexts.UPPER, text.upper(), UPPER_Y, ink);
        items(ctx, tr, OmikujiTexts.LOWER, text.lower(), LOWER_Y, ink);

        // 테두리 밖 아래: 날짜와 몇 번째 뽑기인지
        int faint = a(FAINT, alpha);
        ctx.text(tr, new SimpleDateFormat("yyyy.MM.dd").format(new Date(e.time)), 12, H - 11, faint, false);
        String nth = extraNo == 0 ? "첫 뽑기" : "추가 뽑기 " + extraNo + "회차";
        ctx.text(tr, nth, W - 12 - tr.width(nth), H - 11, faint, false);
        ctx.pose().popMatrix();
    }

    /** 뒷면: 신의 가르침. */
    public static void drawBack(GuiGraphicsExtractor ctx, Font tr, OmikujiBook.Entry e, float alpha, int extraNo) {
        begin(ctx, BACK, alpha, extraNo);
        int ink = a(INK, alpha);
        big(ctx, tr, "신의 가르침", W / 2f, 46, 2, ink);
        List<String> lines = OmikujiTexts.columns(e.text().teaching(), BACK_ROWS);
        ctx.pose().pushMatrix();
        ctx.pose().translate(W / 2f, 84);
        ctx.pose().scale(2, 2);
        for (int i = 0; i < lines.size(); i++) column(ctx, tr, lines.get(i), (lines.size() - 1) * PITCH / 2 - i * PITCH, 0, 10, ink);
        ctx.pose().popMatrix();
        ctx.pose().popMatrix();
    }

    private static void begin(GuiGraphicsExtractor ctx, Identifier tex, float alpha, int extraNo) {
        ctx.pose().pushMatrix();
        ctx.pose().translate(-W / 2f, -H / 2f);
        ctx.fill(4, 5, W + 4, H + 5, a(0x55000000, alpha));
        ctx.blit(RenderPipelines.GUI_TEXTURED, tex, 0, 0, 0, 0, W, H, W * 2, H * 2, W * 2, H * 2, a(extraNo == 0 ? 0xFFFFF8EA : 0xFFE6EFF2, alpha));
    }

    /** 풀이 한 단: 오른쪽부터 분야 이름, 그 아래 두 줄까지의 풀이. */
    private static void items(GuiGraphicsExtractor ctx, Font tr, String[] cats, String[] texts, int y, int ink) {
        float cell = (float) (GENERAL_COLUMNS * PITCH) / cats.length;
        for (int i = 0; i < cats.length; i++) {
            int cx = Math.round(W / 2f + GENERAL_COLUMNS * PITCH / 2f - cell * (i + 0.5f));
            String label = OmikujiTexts.data().items.get(cats[i]).label;
            column(ctx, tr, label, cx, y, 10, ink);
            column(ctx, tr, label, cx + 1, y, 10, ink);          // 이름은 굵게
            List<String> lines = OmikujiTexts.phrase(texts[i], ITEM_ROWS);
            for (int k = 0; k < lines.size(); k++) {
                column(ctx, tr, lines.get(k), cx + (lines.size() - 1) * PITCH / 2 - k * PITCH, y + 25, ink);
            }
        }
    }

    private static void column(GuiGraphicsExtractor ctx, Font tr, String s, int cx, int y, int color) {
        column(ctx, tr, s, cx, y, STEP, color);
    }

    /** 세로 한 줄. cx 는 줄의 가운데. 마침표·쉼표는 앞 글자의 오른쪽 아래에 붙인다. */
    private static void column(GuiGraphicsExtractor ctx, Font tr, String s, int cx, int y, int step, int color) {
        float at = y;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (OmikujiTexts.hangs(c)) ctx.text(tr, String.valueOf(c), cx + 2, Math.round(at) - 5, color, false);
            else if (c != ' ') {
                String g = String.valueOf(c);
                ctx.text(tr, g, cx - tr.width(g) / 2, Math.round(at), color, false);
            }
            at += step * OmikujiTexts.advance(c);
        }
    }

    private static void big(GuiGraphicsExtractor ctx, Font tr, String s, float cx, int y, int k, int color) {
        ctx.pose().pushMatrix();
        ctx.pose().translate(cx, y);
        ctx.pose().scale(k, k);
        ctx.text(tr, s, -tr.width(s) / 2, 0, color, false);
        ctx.pose().popMatrix();
    }

    /** 종이의 등급 이름은 종이의 다른 글처럼 늘 한국어. */
    private static String gradeName(int result) {
        return switch (Fortunes.get(result).key()) {
            case "daekil" -> "대길";
            case "jungil" -> "중길";
            case "sokil" -> "소길";
            case "malgil" -> "말길";
            case "sohyung" -> "소흉";
            case "junghyung" -> "중흉";
            case "eom" -> "흉";
            case "jwejwe" -> "대흉";
            default -> "평";
        };
    }

    private static String spaced(String s) {
        return String.join(" ", s.split(""));
    }

    private static void seal(GuiGraphicsExtractor ctx, Font tr, boolean main, float alpha) {
        ctx.pose().pushMatrix();
        ctx.pose().translate(23, 18);
        ctx.pose().rotate((float) Math.toRadians(-8f));
        ctx.fill(-10, -10, 10, 10, a(main ? 0xFFB33030 : 0xFF4F6F7C, alpha));
        ctx.outline(-8, -8, 16, 16, a(main ? 0xFFF3D98A : 0xFFDDE8EC, alpha));
        Component c = Component.literal(main ? "복" : "추");
        ctx.text(tr, c, -tr.width(c) / 2, -4, a(main ? 0xFFF8E8C0 : 0xFFEAF2F4, alpha), false);
        ctx.pose().popMatrix();
    }
}
