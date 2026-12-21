import dev.newyear.countdown.casino.LotteryBooth;
import dev.newyear.countdown.casino.LotteryRules;
import dev.newyear.countdown.casino.RouletteTable;
import java.awt.AlphaComposite;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * 복권 에셋 생성기. mod 폴더에서 실행 (클래스패스에 build/classes/java/main 과 마인크래프트):
 *
 *   textures/gui/lottery/{snow,sheep,bell}.png        긁는 화면의 복권 바탕 그림 (복권 단위당 ART 픽셀, 제목·값만 있고 칸 내용·은박 없음)
 *   textures/gui/lottery/icons.png                    작은 그림 여덟 (64 x 64): 양 · 금종 · 눈꽃 · 빙고 도장 · 동전 · 별 · 하트 · 네잎
 *   textures/entity/casino/lottery_{id}_face.png      판매대 진열장에 놓인 복권 앞면 (은박 칸까지)
 *   textures/item/lottery_{id}(_scratched).png        복권 아이템 그림, 긁힌 복권
 *   models/item/lottery_*.json, items/lottery_*.json   복권 아이템 (CUSTOM_MODEL_DATA 깃발 0 = 긁힌 복권)
 *   textures/item/lottery_booth.png, models/item/lottery_booth.json, items/lottery_booth.json, models/block/lottery_booth.json,
 *   blockstates/lottery_booth(_part).json             판매대 아이템 모델(게임 코드의 LotteryBooth.PARTS 를 그대로 읽는다)·블록 상태
 *
 * 복권 칸 자리는 게임 코드의 LotteryRules.cell / bingoCell 을 그대로 쓴다.
 */
public class LotteryAssets {
    static final Path ASSETS = Path.of("src/main/resources/assets/newyearcountdown");
    /** 바탕 그림의 복권 단위당 픽셀 (긁는 화면이 W*ART x H*ART 로 읽는다). */
    static final int ART = 6;
    static final Color GOLD = new Color(0xE8C46A), GOLD_DARK = new Color(0xB8913A), GOLD_LIGHT = new Color(0xFFF1B8);
    static final Color IVORY = new Color(0xF6F0E2), IVORY_SHADE = new Color(0xE3D8C0), INK = new Color(0x22201C);
    static final Color SILVER = new Color(0xB9C0CA), SILVER_DARK = new Color(0x8E96A3), SILVER_LIGHT = new Color(0xE2E7EE);
    static final String[] TITLE = {"눈꽃 맞추기", "붉은 양", "제야의 종 빙고"};

    public static void main(String[] args) throws Exception {
        for (int t = 0; t < LotteryRules.TYPES; t++) {
            BufferedImage art = art(t);
            write(art, "textures/gui/lottery/" + LotteryRules.IDS[t] + ".png");
            write(face(t, art), "textures/entity/casino/lottery_" + LotteryRules.IDS[t] + "_face.png");
            write(itemIcon(t, false), "textures/item/lottery_" + LotteryRules.IDS[t] + ".png");
            write(itemIcon(t, true), "textures/item/lottery_" + LotteryRules.IDS[t] + "_scratched.png");
            String id = "lottery_" + LotteryRules.IDS[t];
            text("models/item/" + id + ".json", "{\n \"parent\": \"minecraft:item/generated\",\n \"textures\": { \"layer0\": \"newyearcountdown:item/" + id + "\" }\n}\n");
            text("models/item/" + id + "_scratched.json", "{\n \"parent\": \"minecraft:item/generated\",\n \"textures\": { \"layer0\": \"newyearcountdown:item/" + id + "_scratched\" }\n}\n");
            text("items/" + id + ".json", "{\n \"model\": {\n  \"type\": \"minecraft:condition\",\n  \"property\": \"minecraft:custom_model_data\",\n  \"index\": 0,\n"
                    + "  \"on_true\": { \"type\": \"minecraft:model\", \"model\": \"newyearcountdown:item/" + id + "_scratched\" },\n"
                    + "  \"on_false\": { \"type\": \"minecraft:model\", \"model\": \"newyearcountdown:item/" + id + "\" }\n }\n}\n");
        }
        write(icons(), "textures/gui/lottery/icons.png");
        text("models/item/lottery_booth.json", boothModel());
        text("items/lottery_booth.json", "{\n \"model\": {\n  \"type\": \"minecraft:model\",\n  \"model\": \"newyearcountdown:item/lottery_booth\"\n }\n}\n");
        text("models/block/lottery_booth.json", "{ \"textures\": { \"particle\": \"minecraft:block/dark_oak_planks\" } }\n");
        String state = "{ \"variants\": { \"\": { \"model\": \"newyearcountdown:block/lottery_booth\" } } }\n";
        text("blockstates/lottery_booth.json", state);
        text("blockstates/lottery_booth_part.json", state);
        for (int t = 0; t < LotteryRules.TYPES; t++)
            System.out.printf(Locale.ROOT, "%s: rtp %.4f, %d/%d winners%n", LotteryRules.IDS[t], LotteryRules.rtp(t), LotteryRules.winners(t), LotteryRules.SERIES[t]);
    }

    // ------------------------------------------------------------------ 복권 바탕 그림

    static Graphics2D smooth(BufferedImage img) {
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        return g;
    }

    static BufferedImage art(int type) {
        int w = LotteryRules.W[type], h = LotteryRules.H[type];
        BufferedImage img = new BufferedImage(w * ART, h * ART, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = smooth(img);
        g.scale(ART, ART);
        switch (type) {
            case LotteryRules.SNOW -> snowArt(g, w, h);
            case LotteryRules.SHEEP -> sheepArt(g, w, h);
            default -> bellArt(g, w, h);
        }
        titleAndPrice(g, type, w);
        g.dispose();
        return img;
    }

    /** 둥근 귀퉁이 복권 바탕: 바깥 금 테 두 줄과 바탕 칠, 왼쪽 끝 절취선. */
    static void ticketBody(Graphics2D g, int w, int h, Color top, Color bottom) {
        RoundRectangle2D body = new RoundRectangle2D.Double(0.5, 0.5, w - 1, h - 1, 8, 8);
        g.setPaint(new GradientPaint(0, 0, top, 0, h, bottom));
        g.fill(body);
        g.setClip(body);
    }

    static void ticketFrame(Graphics2D g, int w, int h) {
        g.setClip(null);
        g.setStroke(new BasicStroke(1.6f));
        g.setColor(GOLD_DARK);
        g.draw(new RoundRectangle2D.Double(0.8, 0.8, w - 1.6, h - 1.6, 8, 8));
        g.setStroke(new BasicStroke(0.6f));
        g.setColor(GOLD);
        g.draw(new RoundRectangle2D.Double(3, 3, w - 6, h - 6, 5, 5));
        // 위아래 가장자리의 톱니 (뜯은 자리)
        g.setColor(new Color(0, 0, 0, 60));
        for (double x = 6; x < w - 4; x += 4) {
            g.fill(new Ellipse2D.Double(x, -0.6, 1.4, 1.4));
            g.fill(new Ellipse2D.Double(x, h - 0.8, 1.4, 1.4));
        }
    }

    /** 긁는 칸 자리: 상아색 종이 판과 금 테 (은박은 화면이 덮는다). */
    static void cellPanel(Graphics2D g, double x, double y, double cw, double ch, boolean prizeStrip) {
        g.setColor(new Color(0, 0, 0, 70));
        g.fill(new RoundRectangle2D.Double(x + 0.6, y + 0.8, cw, ch, 2.5, 2.5));
        g.setPaint(new GradientPaint(0, (float) y, IVORY, 0, (float) (y + ch), IVORY_SHADE));
        g.fill(new RoundRectangle2D.Double(x, y, cw, ch, 2.5, 2.5));
        if (prizeStrip) {
            g.setColor(new Color(0xEADDC2));
            g.fill(new Rectangle2D.Double(x + 1, y + ch - 10, cw - 2, 9));
            g.setColor(new Color(0xC9B48A));
            g.setStroke(new BasicStroke(0.3f));
            g.draw(new Line2D.Double(x + 2, y + ch - 10, x + cw - 2, y + ch - 10));
        }
        g.setStroke(new BasicStroke(0.5f));
        g.setColor(GOLD_DARK);
        g.draw(new RoundRectangle2D.Double(x, y, cw, ch, 2.5, 2.5));
    }

    static void snowArt(Graphics2D g, int w, int h) {
        ticketBody(g, w, h, new Color(0x1B2D5C), new Color(0x0F1A38));
        Random r = new Random(17);
        // 오로라 띠와 흩날리는 눈송이
        g.setPaint(new GradientPaint(0, 30, new Color(80, 200, 190, 0), 0, 60, new Color(80, 200, 190, 40)));
        Path2D aur = new Path2D.Double();
        aur.moveTo(0, 50);
        aur.curveTo(50, 30, 110, 70, w, 40);
        aur.lineTo(w, 60);
        aur.curveTo(110, 90, 50, 50, 0, 70);
        aur.closePath();
        g.fill(aur);
        for (int i = 0; i < 70; i++) {
            float a = 0.15f + r.nextFloat() * 0.45f;
            g.setColor(new Color(1f, 1f, 1f, a));
            double s = 0.4 + r.nextDouble() * 1.1;
            g.fill(new Ellipse2D.Double(r.nextDouble() * w, r.nextDouble() * h, s, s));
        }
        snowflake(g, w - 22, h - 26, 26, 1.2f, new Color(255, 255, 255, 28));
        snowflake(g, 16, h - 12, 12, 0.8f, new Color(255, 255, 255, 30));
        // 머리 띠: 짙은 남색, 금 밑줄, 오른쪽 값 동전 자리
        g.setColor(new Color(0x0C1530));
        g.fill(new Rectangle2D.Double(0, 0, w, 25));
        g.setColor(GOLD);
        g.fill(new Rectangle2D.Double(0, 25, w, 0.8));
        g.setColor(GOLD_DARK);
        g.fill(new Rectangle2D.Double(0, 26.4, w, 0.4));
        priceCoin(g, w - 16, 12.5, 9.5);
        snowflake(g, 12, 12.5, 7, 0.9f, GOLD);
        for (int i = 0; i < LotteryRules.CELLS[LotteryRules.SNOW]; i++) {
            int[] c = LotteryRules.cell(LotteryRules.SNOW, i);
            cellPanel(g, c[0], c[1], c[2], c[3], false);
        }
        holly(g, w - 10, h - 8, 0.9);
        ticketFrame(g, w, h);
    }

    static void sheepArt(Graphics2D g, int w, int h) {
        ticketBody(g, w, h, new Color(0xC22A36), new Color(0x8A1620));
        // 상서로운 구름 무늬 (금, 옅게)
        g.setStroke(new BasicStroke(0.7f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(232, 196, 106, 45));
        Random r = new Random(5);
        for (int i = 0; i < 9; i++) cloud(g, 10 + r.nextDouble() * (w - 20), 50 + r.nextDouble() * (h - 50), 5 + r.nextDouble() * 4);
        // 머리 띠
        g.setColor(new Color(0x6E0F18));
        g.fill(new Rectangle2D.Double(0, 0, w, 20));
        g.setColor(GOLD);
        g.fill(new Rectangle2D.Double(0, 20, 124, 0.8));
        // 양 한 마리 (제목 옆)와 값 동전
        sheep(g, 96, 3, 26);
        priceCoin(g, 84, 10.5, 7.5);
        // 행운 번호 판
        g.setColor(new Color(0, 0, 0, 60));
        g.fill(new RoundRectangle2D.Double(127, 4.8, 68, 42, 4, 4));
        g.setPaint(new GradientPaint(0, 4, new Color(0xFFF3C4), 0, 46, new Color(0xF0D58A)));
        g.fill(new RoundRectangle2D.Double(126, 4, 68, 42, 4, 4));
        g.setStroke(new BasicStroke(0.8f));
        g.setColor(GOLD_DARK);
        g.draw(new RoundRectangle2D.Double(126, 4, 68, 42, 4, 4));
        g.setStroke(new BasicStroke(0.4f));
        g.draw(new RoundRectangle2D.Double(128, 6, 64, 38, 3, 3));
        for (int i = 0; i < LotteryRules.CELLS[LotteryRules.SHEEP]; i++) {
            int[] c = LotteryRules.cell(LotteryRules.SHEEP, i);
            cellPanel(g, c[0], c[1], c[2], c[3], i >= 2);
        }
        // 내 번호 판 머리 금줄
        g.setColor(GOLD);
        g.fill(new Rectangle2D.Double(6, 49.2, 188, 0.6));
        ticketFrame(g, w, h);
    }

    static void bellArt(Graphics2D g, int w, int h) {
        ticketBody(g, w, h, new Color(0x18213A), new Color(0x0A0E1A));
        Random r = new Random(33);
        for (int i = 0; i < 90; i++) {
            float a = 0.2f + r.nextFloat() * 0.6f;
            g.setColor(new Color(1f, 0.92f, 0.7f, a * 0.6f));
            double s = 0.3 + r.nextDouble() * 0.8;
            g.fill(new Ellipse2D.Double(r.nextDouble() * w, r.nextDouble() * h, s, s));
        }
        // 오른쪽 아래 커다란 종 그림자
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, 0.08f));
        bell(g, w - 46, 70, 70);
        g.setComposite(AlphaComposite.SrcOver);
        // 머리 띠
        g.setColor(new Color(0x070A14));
        g.fill(new Rectangle2D.Double(0, 0, w, 20));
        g.setColor(GOLD);
        g.fill(new Rectangle2D.Double(0, 20, w, 0.8));
        bell(g, 5, 2.5, 15);
        priceCoin(g, w - 14, 10, 8);
        // 빙고판: 금 테 두른 판, B I N G O 머리, 칸 25 (가운데 = 무료 종 칸)
        int[] c0 = LotteryRules.bingoCell(0), c24 = LotteryRules.bingoCell(24);
        double bx0 = c0[0] - 3, by0 = 23, bx1 = c24[0] + c24[2] + 3, by1 = c24[1] + c24[3] + 3;
        g.setColor(new Color(0x2A0F14));
        g.fill(new RoundRectangle2D.Double(bx0, by0, bx1 - bx0, by1 - by0, 4, 4));
        g.setStroke(new BasicStroke(0.8f));
        g.setColor(GOLD);
        g.draw(new RoundRectangle2D.Double(bx0, by0, bx1 - bx0, by1 - by0, 4, 4));
        Font f = new Font("Serif", Font.BOLD, 9);
        g.setFont(f);
        FontMetrics fm = g.getFontMetrics();
        String bingo = "BINGO";
        for (int col = 0; col < 5; col++) {
            int[] c = LotteryRules.bingoCell(col);
            String ch = bingo.substring(col, col + 1);
            g.setColor(new Color(0xC0303A));
            g.fill(new RoundRectangle2D.Double(c[0], 25, c[2], 9.5, 2, 2));
            g.setColor(GOLD_LIGHT);
            g.drawString(ch, (float) (c[0] + (c[2] - fm.stringWidth(ch)) / 2.0), 33.2f);
        }
        for (int i = 0; i < LotteryRules.CARD; i++) {
            int[] c = LotteryRules.bingoCell(i);
            if (i == LotteryRules.FREE) {
                g.setPaint(new GradientPaint(0, c[1], new Color(0xC0303A), 0, c[1] + c[3], new Color(0x8E1520)));
                g.fill(new RoundRectangle2D.Double(c[0], c[1], c[2], c[3], 2, 2));
                bell(g, c[0] + 3, c[1] + 1.5, 12);
            } else {
                g.setPaint(new GradientPaint(0, c[1], IVORY, 0, c[1] + c[3], IVORY_SHADE));
                g.fill(new RoundRectangle2D.Double(c[0], c[1], c[2], c[3], 2, 2));
            }
            g.setStroke(new BasicStroke(0.35f));
            g.setColor(GOLD_DARK);
            g.draw(new RoundRectangle2D.Double(c[0], c[1], c[2], c[3], 2, 2));
        }
        // 종소리 번호 판
        int[] k0 = LotteryRules.cell(LotteryRules.BELL, 0), k19 = LotteryRules.cell(LotteryRules.BELL, 19);
        double kx0 = k0[0] - 3, ky0 = 23, kx1 = k19[0] + k19[2] + 3, ky1 = k19[1] + k19[3] + 3;
        g.setColor(new Color(255, 255, 255, 18));
        g.fill(new RoundRectangle2D.Double(kx0, ky0, kx1 - kx0, ky1 - ky0, 4, 4));
        g.setColor(GOLD);
        g.draw(new RoundRectangle2D.Double(kx0, ky0, kx1 - kx0, ky1 - ky0, 4, 4));
        for (int i = 0; i < LotteryRules.CELLS[LotteryRules.BELL]; i++) {
            int[] c = LotteryRules.cell(LotteryRules.BELL, i);
            cellPanel(g, c[0], c[1], c[2], c[3], false);
        }
        // 아래 상금표 띠
        g.setColor(new Color(0x070A14));
        g.fill(new Rectangle2D.Double(0, 127, w, h - 127));
        g.setColor(GOLD);
        g.fill(new Rectangle2D.Double(0, 127, w, 0.6));
        holly(g, 12, h - 8, 0.8);
        ticketFrame(g, w, h);
    }

    /** 값을 적을 금 동전 (글자는 화면이 쓴다). */
    static void priceCoin(Graphics2D g, double cx, double cy, double r) {
        g.setPaint(new RadialGradientPaint((float) (cx - r * 0.3), (float) (cy - r * 0.3), (float) (r * 1.3), new float[]{0f, 1f},
                new Color[]{GOLD_LIGHT, GOLD_DARK}));
        g.fill(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
        g.setStroke(new BasicStroke(0.6f));
        g.setColor(new Color(0x8A6A22));
        g.draw(new Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
        g.draw(new Ellipse2D.Double(cx - r + 1.4, cy - r + 1.4, 2 * r - 2.8, 2 * r - 2.8));
    }

    static void snowflake(Graphics2D g, double cx, double cy, double r, float stroke, Color c) {
        g.setColor(c);
        g.setStroke(new BasicStroke(stroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (int k = 0; k < 6; k++) {
            double a = Math.toRadians(k * 60 - 90);
            double ex = cx + Math.cos(a) * r, ey = cy + Math.sin(a) * r;
            g.draw(new Line2D.Double(cx, cy, ex, ey));
            for (double t : new double[]{0.45, 0.7}) {
                double bx = cx + Math.cos(a) * r * t, by = cy + Math.sin(a) * r * t, bl = r * (t < 0.5 ? 0.28 : 0.2);
                for (int s = -1; s <= 1; s += 2) {
                    double ba = a + s * Math.toRadians(45);
                    g.draw(new Line2D.Double(bx, by, bx + Math.cos(ba) * bl, by + Math.sin(ba) * bl));
                }
            }
        }
    }

    static void holly(Graphics2D g, double cx, double cy, double k) {
        g.setColor(new Color(0x2F7A3A));
        for (int s = -1; s <= 1; s += 2) {
            AffineTransform old = g.getTransform();
            g.translate(cx, cy);
            g.rotate(Math.toRadians(s * 35));
            g.fill(new Ellipse2D.Double(s > 0 ? 0 : -9 * k, -2 * k, 9 * k, 4 * k));
            g.setTransform(old);
        }
        g.setColor(new Color(0xD7263A));
        g.fill(new Ellipse2D.Double(cx - 2.2 * k, cy - 1.4 * k, 2.6 * k, 2.6 * k));
        g.fill(new Ellipse2D.Double(cx - 0.2 * k, cy - 2.2 * k, 2.6 * k, 2.6 * k));
    }

    /** 구름 무늬 한 송이 (말린 고리 셋). */
    static void cloud(Graphics2D g, double x, double y, double s) {
        Path2D p = new Path2D.Double();
        p.moveTo(x - s * 1.6, y);
        p.curveTo(x - s * 1.6, y - s, x - s * 0.5, y - s * 1.2, x - s * 0.3, y - s * 0.4);
        p.curveTo(x - s * 0.1, y - s * 1.4, x + s * 1.1, y - s * 1.3, x + s * 0.9, y - s * 0.3);
        p.curveTo(x + s * 1.8, y - s * 0.4, x + s * 1.8, y + s * 0.4, x + s, y + s * 0.3);
        g.draw(p);
        g.draw(new Ellipse2D.Double(x - s * 0.5, y - s * 0.7, s * 0.6, s * 0.6));
    }

    /** 복슬복슬한 흰 양 (크기 s, 왼쪽 위 x, y). */
    static void sheep(Graphics2D g, double x, double y, double s) {
        double k = s / 26.0;
        g.setColor(new Color(0x3A2E2A));
        for (double lx : new double[]{6, 10, 16, 20}) g.fill(new RoundRectangle2D.Double(x + lx * k, y + 17 * k, 2 * k, 7 * k, k, k));
        Color wool = new Color(0xFBF7EE), woolShade = new Color(0xE2DACB);
        double[][] puffs = {{4, 9, 7}, {9, 6, 8}, {15, 6, 8}, {19, 9, 7}, {6, 13, 7}, {12, 13, 8}, {18, 13, 7}};
        g.setColor(woolShade);
        for (double[] p : puffs) g.fill(new Ellipse2D.Double(x + (p[0] - p[2] / 2 + 0.6) * k, y + (p[1] - p[2] / 2 + 0.8) * k, p[2] * k, p[2] * k));
        g.setColor(wool);
        for (double[] p : puffs) g.fill(new Ellipse2D.Double(x + (p[0] - p[2] / 2) * k, y + (p[1] - p[2] / 2) * k, p[2] * k, p[2] * k));
        // 얼굴: 짙은 얼굴, 귀, 눈, 머리 위 털
        g.setColor(new Color(0x3A2E2A));
        g.fill(new Ellipse2D.Double(x + 19 * k, y + 5 * k, 7 * k, 9 * k));
        g.fill(new Ellipse2D.Double(x + 17.5 * k, y + 6 * k, 3.5 * k, 2 * k));
        g.fill(new Ellipse2D.Double(x + 24.5 * k, y + 6 * k, 3.5 * k, 2 * k));
        g.setColor(Color.WHITE);
        g.fill(new Ellipse2D.Double(x + 20.6 * k, y + 8.5 * k, 1.6 * k, 1.6 * k));
        g.fill(new Ellipse2D.Double(x + 23.2 * k, y + 8.5 * k, 1.6 * k, 1.6 * k));
        g.setColor(wool);
        g.fill(new Ellipse2D.Double(x + 19.5 * k, y + 3 * k, 6 * k, 4 * k));
        // 볼의 붉은 리본 (붉은 양)
        g.setColor(new Color(0xD7263A));
        g.fill(new Ellipse2D.Double(x + 16 * k, y + 12 * k, 3 * k, 3 * k));
    }

    /** 금종 (왼쪽 위 x, y, 높이 s). */
    static void bell(Graphics2D g, double x, double y, double s) {
        double k = s / 16.0;
        GeneralPath b = new GeneralPath();
        b.moveTo(x + 8 * k, y + 1.5 * k);
        b.curveTo(x + 3.5 * k, y + 1.5 * k, x + 3.5 * k, y + 7 * k, x + 3 * k, y + 10 * k);
        b.curveTo(x + 2.6 * k, y + 12 * k, x + 1 * k, y + 12.5 * k, x + 1 * k, y + 13.5 * k);
        b.lineTo(x + 15 * k, y + 13.5 * k);
        b.curveTo(x + 15 * k, y + 12.5 * k, x + 13.4 * k, y + 12 * k, x + 13 * k, y + 10 * k);
        b.curveTo(x + 12.5 * k, y + 7 * k, x + 12.5 * k, y + 1.5 * k, x + 8 * k, y + 1.5 * k);
        b.closePath();
        g.setPaint(new GradientPaint((float) (x + 3 * k), 0, GOLD_LIGHT, (float) (x + 14 * k), 0, GOLD_DARK));
        g.fill(b);
        g.setColor(new Color(0x8A6A22));
        g.setStroke(new BasicStroke((float) (0.4 * k)));
        g.draw(b);
        g.setColor(GOLD_DARK);
        g.fill(new Ellipse2D.Double(x + 6.5 * k, y, 3 * k, 2.4 * k));
        g.fill(new Ellipse2D.Double(x + 6.6 * k, y + 13 * k, 2.8 * k, 2.8 * k));
        g.setColor(new Color(255, 255, 255, 120));
        g.fill(new Ellipse2D.Double(x + 5 * k, y + 4 * k, 1.5 * k, 4.5 * k));
    }

    /** 제목과 값 동전 숫자 (복권 단위 좌표). */
    static void titleAndPrice(Graphics2D g, int type, int w) {
        Font title = korean(Font.BOLD, type == LotteryRules.BELL ? 12f : 13f);
        g.setFont(title);
        int tx = type == LotteryRules.SNOW ? 24 : type == LotteryRules.SHEEP ? 8 : 24;
        int ty = type == LotteryRules.SNOW ? 17 : 15;
        g.setColor(new Color(0, 0, 0, 120));
        g.drawString(TITLE[type], tx + 0.6f, ty + 0.8f);
        g.setColor(GOLD_LIGHT);
        g.drawString(TITLE[type], tx, ty);
        String price = String.valueOf(LotteryRules.PRICE[type]);
        // 세 자리 값은 동전 테두리에 닿지 않게 줄인다 (붉은 양의 동전이 가장 작다)
        g.setFont(korean(Font.BOLD, price.length() < 3 ? 8f : type == LotteryRules.SHEEP ? 6f : 6.8f));
        double pcx = type == LotteryRules.SNOW ? w - 16 : type == LotteryRules.SHEEP ? 84 : w - 14, pcy = type == LotteryRules.SNOW ? 12.5 : type == LotteryRules.SHEEP ? 10.5 : 10;
        g.setColor(new Color(0x4A3410));
        g.drawString(price, (float) (pcx - g.getFontMetrics().stringWidth(price) / 2.0), (float) pcy + 3f);
    }

    // ------------------------------------------------------------------ 진열장 앞면 (은박 칸까지)

    static Font korean(int style, float size) {
        for (String name : new String[]{"Malgun Gothic", "맑은 고딕", "NanumGothic", "SansSerif"}) {
            Font f = new Font(name, style, 10);
            if (!f.getFamily().equals("Dialog") || name.equals("SansSerif")) return f.deriveFont(size);
        }
        return new Font("SansSerif", style, 10).deriveFont(size);
    }

    static BufferedImage face(int type, BufferedImage art) {
        int w = LotteryRules.W[type], h = LotteryRules.H[type], k = 2;
        BufferedImage img = new BufferedImage(w * k, h * k, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = smooth(img);
        g.drawImage(art, 0, 0, w * k, h * k, null);
        g.scale(k, k);
        for (int i = 0; i < LotteryRules.CELLS[type]; i++) {
            int[] c = LotteryRules.cell(type, i);
            g.setPaint(new GradientPaint(c[0], c[1], SILVER_LIGHT, c[0] + c[2], c[1] + c[3], SILVER_DARK));
            g.fill(new RoundRectangle2D.Double(c[0], c[1], c[2], c[3], 2.5, 2.5));
            g.setColor(new Color(255, 255, 255, 90));
            g.fill(new Rectangle2D.Double(c[0] + 1, c[1] + 1, c[2] - 2, 1));
        }
        if (type == LotteryRules.BELL) {
            int[] layout = LotteryRules.generate(LotteryRules.BELL, LotteryRules.LOSE, new Random(4));
            g.setFont(korean(Font.BOLD, 7f));
            for (int i = 0; i < LotteryRules.CARD; i++) {
                if (i == LotteryRules.FREE) continue;
                int[] c = LotteryRules.bingoCell(i);
                String n = String.valueOf(layout[i]);
                g.setColor(INK);
                g.drawString(n, (float) (c[0] + (c[2] - g.getFontMetrics().stringWidth(n)) / 2.0), c[1] + 12f);
            }
        }
        g.dispose();
        return img;
    }

    // ------------------------------------------------------------------ 작은 그림 묶음

    static BufferedImage icons() {
        int c = 64, n = 8, big = 4;
        BufferedImage img = new BufferedImage(c * n, c, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < n; i++) {
            BufferedImage one = new BufferedImage(c * big, c * big, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = smooth(one);
            g.scale(big * c / 32.0, big * c / 32.0);
            switch (i) {
                case 0 -> sheep(g, 2, 4, 28);
                case 1 -> bell(g, 4, 2, 26);
                case 2 -> snowflake(g, 16, 16, 13, 2.2f, GOLD);
                case 3 -> stamp(g);
                case 4 -> coin(g);
                case 5 -> star(g, 16, 16, 14, 6, GOLD_LIGHT);
                case 6 -> heart(g);
                default -> clover(g);
            }
            g.dispose();
            Graphics2D a = smooth(img);
            a.drawImage(one, i * c, 0, c, c, null);
            a.dispose();
        }
        return img;
    }

    /** 빙고 도장: 붉은 인주 고리와 가운데 별 (조금 번진 느낌). */
    static void stamp(Graphics2D g) {
        g.setColor(new Color(200, 30, 45, 190));
        g.setStroke(new BasicStroke(3.2f));
        g.draw(new Ellipse2D.Double(3, 3, 26, 26));
        g.setStroke(new BasicStroke(1.0f));
        g.draw(new Ellipse2D.Double(7, 7, 18, 18));
        star(g, 16, 16, 7, 3, new Color(200, 30, 45, 200));
        Random r = new Random(9);
        g.setComposite(AlphaComposite.getInstance(AlphaComposite.DST_OUT, 0.6f));
        for (int i = 0; i < 40; i++) g.fill(new Ellipse2D.Double(r.nextDouble() * 32, r.nextDouble() * 32, 1.2, 1.2));
        g.setComposite(AlphaComposite.SrcOver);
    }

    /** 긁는 동전 (커서): 두툼한 금 테, 가운데 복(福) 대신 눈꽃. */
    static void coin(Graphics2D g) {
        g.setColor(new Color(0, 0, 0, 80));
        g.fill(new Ellipse2D.Double(3, 4, 26, 26));
        g.setPaint(new RadialGradientPaint(12f, 11f, 18f, new float[]{0f, 1f}, new Color[]{GOLD_LIGHT, GOLD_DARK}));
        g.fill(new Ellipse2D.Double(2, 2, 26, 26));
        g.setStroke(new BasicStroke(1.4f));
        g.setColor(new Color(0x8A6A22));
        g.draw(new Ellipse2D.Double(2, 2, 26, 26));
        g.draw(new Ellipse2D.Double(5.5, 5.5, 19, 19));
        snowflake(g, 15, 15, 6.5, 1.3f, new Color(0x8A6A22));
    }

    static void star(Graphics2D g, double cx, double cy, double r, double ri, Color c) {
        GeneralPath p = new GeneralPath();
        for (int i = 0; i < 10; i++) {
            double a = Math.toRadians(-90 + i * 36), rr = i % 2 == 0 ? r : ri;
            if (i == 0) p.moveTo(cx + Math.cos(a) * rr, cy + Math.sin(a) * rr);
            else p.lineTo(cx + Math.cos(a) * rr, cy + Math.sin(a) * rr);
        }
        p.closePath();
        g.setColor(c);
        g.fill(p);
    }

    static void heart(Graphics2D g) {
        GeneralPath p = new GeneralPath();
        p.moveTo(16, 27);
        p.curveTo(4, 19, 2, 12, 6, 7);
        p.curveTo(10, 3, 15, 5, 16, 10);
        p.curveTo(17, 5, 22, 3, 26, 7);
        p.curveTo(30, 12, 28, 19, 16, 27);
        p.closePath();
        g.setPaint(new GradientPaint(0, 4, new Color(0xFF6B7A), 0, 27, new Color(0xC2202E)));
        g.fill(p);
        g.setColor(new Color(255, 255, 255, 140));
        g.fill(new Ellipse2D.Double(8, 9, 4, 3));
    }

    static void clover(Graphics2D g) {
        g.setColor(new Color(0x3FA34D));
        for (int k = 0; k < 4; k++) {
            AffineTransform old = g.getTransform();
            g.translate(16, 15);
            g.rotate(Math.toRadians(45 + k * 90));
            g.fill(new Ellipse2D.Double(-5, -11, 10, 11));
            g.setTransform(old);
        }
        g.setStroke(new BasicStroke(1.6f));
        g.draw(new Line2D.Double(16, 16, 20, 29));
    }

    // ------------------------------------------------------------------ 아이템 그림 (16 x 16)

    static BufferedImage itemIcon(int type, boolean scratched) {
        int[] body = {0x233A6E, 0xC0303A, 0x18213A}, edge = {0x111C38, 0x7E1620, 0x0A0E1A};
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        // 비스듬한 복권 한 장: 2..13 x 3..13 (살짝 기울인 느낌을 아래 그림자로)
        for (int y = 3; y <= 13; y++) for (int x = 1; x <= 14; x++) {
            boolean border = x == 1 || x == 14 || y == 3 || y == 13;
            int c = border ? 0xFF000000 | edge[type] : 0xFF000000 | body[type];
            if (!border && y == 4) c = 0xFF000000 | 0xE8C46A;
            img.setRGB(x, y, c);
        }
        for (int x = 2; x <= 14; x++) img.setRGB(x, 14, 0x60000000);
        img.setRGB(15, 4, 0x60000000);
        // 은박 칸 (눈꽃 3x2, 양 2x2 + 행운, 빙고 판 + 은박)
        int[][] cells = switch (type) {
            case LotteryRules.SNOW -> new int[][]{{3, 6}, {6, 6}, {9, 6}, {3, 9}, {6, 9}, {9, 9}};
            case LotteryRules.SHEEP -> new int[][]{{3, 7}, {6, 7}, {9, 10}, {3, 10}, {6, 10}, {10, 6}};
            default -> new int[][]{{8, 6}, {11, 6}, {8, 9}, {11, 9}};
        };
        Random r = new Random(type * 7 + 1);
        for (int[] c : cells) for (int dy = 0; dy < 2; dy++) for (int dx = 0; dx < 2; dx++) {
            int x = c[0] + dx, y = c[1] + dy;
            if (x > 13 || y > 12) continue;
            int col = (dx + dy) % 2 == 0 ? 0xFFD6DCE4 : 0xFFA9B1BC;
            if (scratched && r.nextInt(3) > 0) col = r.nextInt(4) == 0 ? 0xFFE8C46A : 0xFFF6F0E2;
            img.setRGB(x, y, col);
        }
        if (type == LotteryRules.BELL) {
            for (int y = 6; y <= 11; y++) for (int x = 3; x <= 6; x++) img.setRGB(x, y, (x + y) % 2 == 0 ? 0xFFF6F0E2 : 0xFFE3D8C0);
            img.setRGB(4, 8, 0xFFC0303A);
            img.setRGB(5, 9, 0xFFC0303A);
        }
        if (type == LotteryRules.SHEEP) {
            img.setRGB(11, 10, 0xFFFBF7EE);
            img.setRGB(12, 10, 0xFFFBF7EE);
            img.setRGB(12, 9, 0xFF3A2E2A);
        }
        if (scratched) {
            // 긁힌 은박 가루 몇 점
            img.setRGB(13, 14, 0xFFB9C0CA);
            img.setRGB(10, 15, 0xFFB9C0CA);
        }
        return img;
    }

    // ------------------------------------------------------------------ 판매대 아이템 모델

    record Box(double[] b, int color) {}

    static String boothModel() throws Exception {
        List<Box> boxes = new ArrayList<>();
        List<RouletteTable.Part> all = new ArrayList<>(LotteryBooth.PARTS);
        all.addAll(LotteryBooth.HEAD);
        for (RouletteTable.Part p : all) {
            double vol = (p.x1() - p.x0()) * (p.y1() - p.y0()) * (p.z1() - p.z0());
            double minSide = Math.min(p.x1() - p.x0(), Math.min(p.y1() - p.y0(), p.z1() - p.z0()));
            if (vol < 0.0002 && minSide < 0.03) continue;
            boxes.add(new Box(new double[]{p.x0(), p.y0(), p.z0(), p.x1(), p.y1(), p.z1()}, p.color() & 0xFFFFFF));
        }
        // 진열장의 복권 셋 (기댄 판 대신 납작한 상자)
        for (int t = 0; t < LotteryRules.TYPES; t++) {
            double[] d = LotteryBooth.displayTicket(t);
            boxes.add(new Box(new double[]{d[0], d[2], d[5], d[1], d[4], d[3]}, LotteryBooth.TICKET_COLOR[t] & 0xFFFFFF));
        }
        // 탁상 종
        boxes.add(new Box(new double[]{LotteryBooth.BELL_X - 0.06, LotteryBooth.TOP + 0.02, LotteryBooth.BELL_Z - 0.06,
                LotteryBooth.BELL_X + 0.06, LotteryBooth.TOP + 0.09, LotteryBooth.BELL_Z + 0.06}, 0xE8C46A));
        double minX = 1e9, maxX = -1e9, minZ = 1e9, maxZ = -1e9, maxY = 0;
        for (Box b : boxes) {
            minX = Math.min(minX, b.b[0]); maxX = Math.max(maxX, b.b[3]);
            minZ = Math.min(minZ, b.b[2]); maxZ = Math.max(maxZ, b.b[5]);
            maxY = Math.max(maxY, b.b[4]);
        }
        double span = Math.max(Math.max(maxX - minX, maxZ - minZ), maxY);
        double k = 16 / span, ox = (minX + maxX) / 2, oz = (minZ + maxZ) / 2;
        Map<Integer, Integer> slots = new LinkedHashMap<>();
        StringBuilder el = new StringBuilder();
        for (Box b : boxes) {
            int slot = slots.computeIfAbsent(b.color & 0xFCFCFC, cc -> slots.size());
            if (slot >= 256) throw new IllegalStateException("색이 256 가지를 넘는다");
            double[] f = {8 + (b.b[0] - ox) * k, b.b[1] * k, 8 + (b.b[2] - oz) * k, 8 + (b.b[3] - ox) * k, b.b[4] * k, 8 + (b.b[5] - oz) * k};
            for (int a = 0; a < 3; a++) if (f[a + 3] - f[a] < 0.12) f[a + 3] = f[a] + 0.12;
            if (el.length() > 0) el.append(",\n");
            el.append(String.format(Locale.ROOT, "  {\"from\":[%.3f,%.3f,%.3f],\"to\":[%.3f,%.3f,%.3f],\"faces\":{", f[0], f[1], f[2], f[3], f[4], f[5]));
            String uv = String.format(Locale.ROOT, "[%.2f,%.2f,%.2f,%.2f]", slot % 16 + 0.25, slot / 16 + 0.25, slot % 16 + 0.75, slot / 16 + 0.75);
            String[] faces = {"north", "east", "south", "west", "up", "down"};
            for (int a = 0; a < 6; a++) el.append(a > 0 ? "," : "").append('"').append(faces[a]).append("\":{\"texture\":\"#t\",\"uv\":").append(uv).append("}");
            el.append("}}");
        }
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 256; i++) img.setRGB(i % 16, i / 16, 0xFF000000);
        for (Map.Entry<Integer, Integer> e : slots.entrySet()) img.setRGB(e.getValue() % 16, e.getValue() / 16, 0xFF000000 | e.getKey());
        write(img, "textures/item/lottery_booth.png");
        System.out.println("booth item model: " + boxes.size() + " elements, " + slots.size() + " colors");
        return "{\n \"parent\": \"minecraft:block/block\",\n \"textures\": {\n  \"t\": \"newyearcountdown:item/lottery_booth\",\n"
                + "  \"particle\": \"minecraft:block/dark_oak_planks\"\n },\n \"elements\": [\n" + el + "\n ]\n}\n";
    }

    // ------------------------------------------------------------------ 파일

    static void write(BufferedImage img, String rel) throws Exception {
        Path p = ASSETS.resolve(rel);
        Files.createDirectories(p.getParent());
        ImageIO.write(img, "png", p.toFile());
    }

    static void text(String rel, String s) throws Exception {
        Path p = ASSETS.resolve(rel);
        Files.createDirectories(p.getParent());
        Files.writeString(p, s, StandardCharsets.UTF_8);
    }
}
