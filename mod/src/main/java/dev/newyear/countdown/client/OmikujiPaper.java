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
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;

/**
 * 오미쿠지 종이를 GUI 나 메모리 안의 그림판에 그린다. 호출하는 쪽이 행렬(이동/크기/회전)을 맞춰 두면, 종이 중심이 (0,0) 이다.
 * 신사에서 뽑는 종이의 형식 그대로다: 물결 테두리 안에 글을 오른쪽 줄부터 세로로 쓴다. 글은 한국어.
 * 앞면은 위에서부터 시 / 총운 / 운세 등급 / 풀이 일곱 가지 / 풀이 여섯 가지, 뒷면은 신의 가르침.
 * extraNo == 0 이면 "첫 뽑기(메인)": 따뜻한 흰 종이에 붉은 '복' 도장. 1 이상이면 "추가 뽑기": 푸른 기가 도는 종이에 청회색 '추' 도장.
 * 테두리와 칸은 그림(tools/omikuji/textures.py)이고, 아래 자리 상수는 그 그림과 같은 값이다.
 */
public final class OmikujiPaper {
    public static final int W = 200, H = 490;

    private static final Identifier FRONT = ModReg.id("textures/gui/omikuji/front.png"), BACK = ModReg.id("textures/gui/omikuji/back.png");
    static final int INK = 0xFF2C282A;
    private static final int FAINT = 0xFF8A7F74;
    /** 글자 하나의 세로 간격, 줄 간격. */
    private static final int STEP = 9, PITCH = 12;
    private static final int RIGHT = 178;                       // 오른쪽 첫 줄의 가운데
    private static final int POEM_Y = 40, POEM_DROP = 4, GENERAL_Y = 128, FORTUNE_Y = 236, UPPER_Y = 262, LOWER_Y = 373;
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

    /** 종이를 그리는 데 쓰는 것들: 게임 화면이거나, 메모리 안의 그림판({@link OmikujiCanvas}). */
    interface Pen {
        Matrix3x2fStack pose();

        void fill(int x0, int y0, int x1, int y1, int argb);

        void outline(int x, int y, int w, int h, int argb);

        /** 그림 전체를 (0, 0) 부터 w×h 로. */
        void image(Identifier id, int w, int h, int tint);

        void text(String s, int x, int y, int argb);

        int width(String s);
    }

    private record GuiPen(GuiGraphicsExtractor ctx, Font tr) implements Pen {
        @Override
        public Matrix3x2fStack pose() {
            return ctx.pose();
        }

        @Override
        public void fill(int x0, int y0, int x1, int y1, int argb) {
            ctx.fill(x0, y0, x1, y1, argb);
        }

        @Override
        public void outline(int x, int y, int w, int h, int argb) {
            ctx.outline(x, y, w, h, argb);
        }

        @Override
        public void image(Identifier id, int w, int h, int tint) {
            ctx.blit(RenderPipelines.GUI_TEXTURED, id, 0, 0, 0, 0, w, h, w, h, w, h, tint);
        }

        @Override
        public void text(String s, int x, int y, int argb) {
            ctx.text(tr, s, x, y, argb, false);
        }

        @Override
        public int width(String s) {
            return tr.width(s);
        }
    }

    public static void draw(GuiGraphicsExtractor ctx, Font tr, OmikujiBook.Entry e, float alpha, int extraNo) {
        draw(new GuiPen(ctx, tr), e, alpha, extraNo);
    }

    public static void drawBack(GuiGraphicsExtractor ctx, Font tr, OmikujiBook.Entry e, float alpha, int extraNo) {
        drawBack(new GuiPen(ctx, tr), e, alpha, extraNo);
    }

    /** 아무것도 적지 않은 앞면. */
    static void drawBlank(Pen ctx, int extraNo) {
        begin(ctx, FRONT, 1f, extraNo);
        ctx.pose().popMatrix();
    }

    /** 앞면. */
    static void draw(Pen ctx, OmikujiBook.Entry e, float alpha, int extraNo) {
        begin(ctx, FRONT, alpha, extraNo);
        OmikujiTexts.Text text = e.text();
        int ink = a(INK, alpha);

        // 머리: 도장, 제목, 번호
        big(ctx, extraNo == 0 ? "새해 운세" : "추가 운세", W / 2f, 9, 2, ink);
        String number = "제 " + e.number + "번";
        ctx.text(number, W - 12 - ctx.width(number), 17, ink);
        seal(ctx, extraNo == 0, alpha);

        // 시: 세 층으로 어긋나게 쓴 짧은 줄들
        String[] poem = text.poem();
        int gap = 26, x = W / 2 + gap * (poem.length - 1) / 2;
        for (int i = 0; i < poem.length; i++) column(ctx, poem[i], x - gap * i, POEM_Y + (i % 3) * POEM_DROP, ink);

        // 총운
        List<String> general = OmikujiTexts.columns(text.general(), GENERAL_ROWS);
        int first = RIGHT - Math.max(0, GENERAL_COLUMNS - general.size()) * PITCH / 2;      // 글이 짧으면 가운데로
        for (int i = 0; i < general.size(); i++) column(ctx, general.get(i), first - i * PITCH, GENERAL_Y, ink);

        // 운세 칸: 오른쪽 "운세", 왼쪽 등급
        big(ctx, "운 세", 144, FORTUNE_Y, 2, ink);
        big(ctx, spaced(gradeName(e.result)), 56, FORTUNE_Y, 2, a(fortuneColor(e.result), alpha));

        items(ctx, text.upper(), UPPER_Y, ink);
        items(ctx, text.lower(), LOWER_Y, ink);

        // 테두리 밖 아래: 날짜와 몇 번째 뽑기인지
        int faint = a(FAINT, alpha);
        ctx.text(new SimpleDateFormat("yyyy.MM.dd").format(new Date(e.time)), 12, H - 11, faint);
        String nth = extraNo == 0 ? "첫 뽑기" : "추가 뽑기 " + extraNo + "회차";
        ctx.text(nth, W - 12 - ctx.width(nth), H - 11, faint);
        ctx.pose().popMatrix();
    }

    /** 뒷면: 신의 가르침. */
    private static void drawBack(Pen ctx, OmikujiBook.Entry e, float alpha, int extraNo) {
        begin(ctx, BACK, alpha, extraNo);
        int ink = a(INK, alpha);
        big(ctx, "신의 가르침", W / 2f, 46, 2, ink);
        List<String> lines = OmikujiTexts.columns(e.text().teaching(), BACK_ROWS);
        ctx.pose().pushMatrix();
        ctx.pose().translate(W / 2f, 84);
        ctx.pose().scale(2, 2);
        for (int i = 0; i < lines.size(); i++) column(ctx, lines.get(i), (lines.size() - 1) * PITCH / 2 - i * PITCH, 0, 10, ink);
        ctx.pose().popMatrix();
        ctx.pose().popMatrix();
    }

    private static void begin(Pen ctx, Identifier tex, float alpha, int extraNo) {
        ctx.pose().pushMatrix();
        ctx.pose().translate(-W / 2f, -H / 2f);
        ctx.fill(4, 5, W + 4, H + 5, a(0x55000000, alpha));
        ctx.image(tex, W, H, a(extraNo == 0 ? 0xFFFFF8EA : 0xFFE6EFF2, alpha));
    }

    /** 풀이 한 단: 오른쪽부터 분야 이름, 그 아래 두 줄까지의 풀이. */
    private static void items(Pen ctx, List<OmikujiTexts.Line> items, int y, int ink) {
        float cell = (float) (GENERAL_COLUMNS * PITCH) / items.size();
        for (int i = 0; i < items.size(); i++) {
            int cx = Math.round(W / 2f + GENERAL_COLUMNS * PITCH / 2f - cell * (i + 0.5f));
            String label = items.get(i).label();
            column(ctx, label, cx, y, 10, ink);
            column(ctx, label, cx + 1, y, 10, ink);          // 이름은 굵게
            List<String> lines = OmikujiTexts.phrase(items.get(i).text(), ITEM_ROWS);
            for (int k = 0; k < lines.size(); k++) {
                column(ctx, lines.get(k), cx + (lines.size() - 1) * PITCH / 2 - k * PITCH, y + 25, ink);
            }
        }
    }

    static void column(Pen ctx, String s, int cx, int y, int color) {
        column(ctx, s, cx, y, STEP, color);
    }

    /** 세로 한 줄. cx 는 줄의 가운데. 마침표·쉼표는 앞 글자의 오른쪽 아래에 붙인다. */
    private static void column(Pen ctx, String s, int cx, int y, int step, int color) {
        float at = y;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (OmikujiTexts.hangs(c)) ctx.text(String.valueOf(c), cx + 2, Math.round(at) - 5, color);
            else if (c != ' ') {
                String g = String.valueOf(c);
                ctx.text(g, cx - ctx.width(g) / 2, Math.round(at), color);
            }
            at += step * OmikujiTexts.advance(c);
        }
    }

    static void big(Pen ctx, String s, float cx, int y, int k, int color) {
        ctx.pose().pushMatrix();
        ctx.pose().translate(cx, y);
        ctx.pose().scale(k, k);
        ctx.text(s, -ctx.width(s) / 2, 0, color);
        ctx.pose().popMatrix();
    }

    /** 종이의 등급 이름은 종이의 다른 글처럼 늘 한국어. */
    static String gradeName(int result) {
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

    static String spaced(String s) {
        return String.join(" ", s.split(""));
    }

    static void seal(Pen ctx, boolean main, float alpha) {
        ctx.pose().pushMatrix();
        ctx.pose().translate(23, 18);
        ctx.pose().rotate((float) Math.toRadians(-8f));
        ctx.fill(-10, -10, 10, 10, a(main ? 0xFFB33030 : 0xFF4F6F7C, alpha));
        ctx.outline(-8, -8, 16, 16, a(main ? 0xFFF3D98A : 0xFFDDE8EC, alpha));
        String c = main ? "복" : "추";
        ctx.text(c, -ctx.width(c) / 2, -4, a(main ? 0xFFF8E8C0 : 0xFFEAF2F4, alpha));
        ctx.pose().popMatrix();
    }
}
