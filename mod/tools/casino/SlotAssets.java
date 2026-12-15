import dev.newyear.countdown.casino.RouletteTable;
import dev.newyear.countdown.casino.SlotCabinet;
import dev.newyear.countdown.casino.SlotRules;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.font.GlyphVector;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.GeneralPath;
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
 * 슬롯머신 에셋 생성기. mod 폴더에서 실행 (클래스패스에 build/classes/java/main 과 마인크래프트):
 *
 *   textures/entity/casino/slot_symbols.png   릴 무늬 여섯 (64 x 64 칸을 세로로, 위에서부터 SlotRules 순서)
 *   textures/item/slot_machine.png, slot_machine_reels.png   아이템 모델 팔레트와 릴 창 그림
 *   models/item/slot_machine.json, items/slot_machine.json, models/block/slot_machine.json, blockstates/slot_machine(_part).json
 *
 * 무늬는 카지노다운 고전 무늬에 겨울·연말 느낌: 호랑가시 열매(체리 자리), 귤, 금종, BAR, 빨간 7, 다이아 박힌 눈꽃(잭팟).
 * 4배 크기로 매끈하게 그린 뒤 줄여 쓴다. 바탕은 상아색 릴 띠.
 */
public class SlotAssets {
    static final Path ASSETS = Path.of("src/main/resources/assets/newyearcountdown");
    static final int CELL = 64, K = 4, BIG = CELL * K;
    static final Color IVORY = new Color(0xF4EFE3), IVORY_SHADE = new Color(0xE6DECB);

    public static void main(String[] args) throws Exception {
        BufferedImage atlas = new BufferedImage(CELL, CELL * SlotRules.SYMBOLS, BufferedImage.TYPE_INT_ARGB);
        Graphics2D a = atlas.createGraphics();
        a.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        a.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        for (int s = 0; s < SlotRules.SYMBOLS; s++) a.drawImage(symbol(s), 0, s * CELL, CELL, CELL, null);
        a.dispose();
        write(atlas, "textures/entity/casino/slot_symbols.png");
        write(reelsIcon(atlas), "textures/item/slot_machine_reels.png");
        text("models/item/slot_machine.json", itemModel());
        text("items/slot_machine.json", "{\n \"model\": {\n  \"type\": \"minecraft:model\",\n  \"model\": \"newyearcountdown:item/slot_machine\"\n }\n}\n");
        text("models/block/slot_machine.json", "{ \"textures\": { \"particle\": \"minecraft:block/dark_oak_planks\" } }\n");
        String state = "{ \"variants\": { \"\": { \"model\": \"newyearcountdown:block/slot_machine\" } } }\n";
        text("blockstates/slot_machine.json", state);
        text("blockstates/slot_machine_part.json", state);
        System.out.println("symbols " + atlas.getWidth() + "x" + atlas.getHeight() + ", " + SlotCabinet.PARTS.size() + " parts, rtp "
                + String.format(Locale.ROOT, "%.4f", SlotRules.rtp()));
    }

    // ------------------------------------------------------------------ 무늬

    static BufferedImage symbol(int s) {
        BufferedImage img = new BufferedImage(BIG, BIG, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        // 상아색 릴 띠, 위아래 끝은 아주 조금 어둡게 (칸 사이가 보이게)
        g.setPaint(IVORY);
        g.fillRect(0, 0, BIG, BIG);
        g.setPaint(IVORY_SHADE);
        g.fillRect(0, 0, BIG, 3 * K / 2);
        g.fillRect(0, BIG - 3 * K / 2, BIG, 3 * K / 2);
        Random rnd = new Random(31 + s);
        for (int i = 0; i < 900; i++) {
            g.setColor(new Color(0, 0, 0, 6 + rnd.nextInt(8)));
            g.fillRect(rnd.nextInt(BIG), rnd.nextInt(BIG), K, K);
        }
        switch (s) {
            case SlotRules.BERRY -> berry(g);
            case SlotRules.MANDARIN -> mandarin(g);
            case SlotRules.BELL -> bell(g);
            case SlotRules.BAR -> bar(g);
            case SlotRules.SEVEN -> seven(g);
            default -> flake(g);
        }
        g.dispose();
        return img;
    }

    static void outlined(Graphics2D g, Shape sh, Color fill, Color line, float width) {
        g.setColor(fill);
        g.fill(sh);
        g.setColor(line);
        g.setStroke(new BasicStroke(width, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(sh);
    }

    /** 호랑가시 잎 (뾰족한 가장자리): 중심 (cx, cy), 길이 len, 방향 ang. */
    static Shape hollyLeaf(double cx, double cy, double len, double wid, double ang) {
        GeneralPath p = new GeneralPath();
        int n = 4;
        p.moveTo(-len / 2, 0);
        for (int i = 0; i <= n; i++) {
            double x = -len / 2 + len * (i + 0.5) / (n + 1);
            double y = -wid / 2 * Math.sin(Math.PI * (i + 0.5) / (n + 1)) - wid * 0.18;
            double xm = -len / 2 + len * (i + 1.0) / (n + 1);
            double ym = -wid / 2 * Math.sin(Math.PI * (i + 1.0) / (n + 1)) * 0.62;
            p.lineTo(x, y);
            p.lineTo(xm, ym);
        }
        p.lineTo(len / 2, 0);
        for (int i = n; i >= 0; i--) {
            double x = -len / 2 + len * (i + 0.5) / (n + 1);
            double y = wid / 2 * Math.sin(Math.PI * (i + 0.5) / (n + 1)) + wid * 0.18;
            double xm = -len / 2 + len * (i * 1.0) / (n + 1);
            double ym = wid / 2 * Math.sin(Math.PI * (i * 1.0) / (n + 1)) * 0.62;
            p.lineTo(x, y);
            p.lineTo(xm, ym);
        }
        p.closePath();
        AffineTransform t = new AffineTransform();
        t.translate(cx, cy);
        t.rotate(ang);
        return t.createTransformedShape(p);
    }

    static void berry(Graphics2D g) {
        Color leaf = new Color(0x2F7A3A), leafDark = new Color(0x1B4A23), vein = new Color(0x6FB070);
        Shape l1 = hollyLeaf(96, 92, 132, 58, Math.toRadians(-28));
        Shape l2 = hollyLeaf(162, 90, 132, 58, Math.toRadians(208));
        outlined(g, l1, leaf, leafDark, 6);
        outlined(g, l2, leaf, leafDark, 6);
        g.setColor(vein);
        g.setStroke(new BasicStroke(4, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.drawLine(48, 120, 140, 70);
        g.drawLine(210, 118, 118, 70);
        double[][] b = {{96, 160}, {160, 160}, {128, 120}};
        for (double[] c : b) {
            Shape e = new Ellipse2D.Double(c[0] - 42, c[1] - 42, 84, 84);
            g.setPaint(new GradientPaint((float) c[0] - 30, (float) c[1] - 30, new Color(0xF04050), (float) c[0] + 30, (float) c[1] + 34, new Color(0xA0101E)));
            g.fill(e);
            g.setColor(new Color(0x6E0A14));
            g.setStroke(new BasicStroke(6));
            g.draw(e);
            g.setColor(new Color(255, 255, 255, 200));
            g.fill(new Ellipse2D.Double(c[0] - 24, c[1] - 26, 22, 16));
        }
    }

    static void mandarin(Graphics2D g) {
        Shape body = new Ellipse2D.Double(36, 56, 184, 168);
        g.setPaint(new GradientPaint(60, 70, new Color(0xFFB347), 200, 220, new Color(0xE0620E)));
        g.fill(body);
        g.setColor(new Color(0x9A3D05));
        g.setStroke(new BasicStroke(7));
        g.draw(body);
        // 귤껍질 점과 꼭지 자국
        Random r = new Random(7);
        g.setColor(new Color(0xC9550C));
        for (int i = 0; i < 40; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble()) * 72;
            g.fill(new Ellipse2D.Double(128 + Math.cos(a) * d * 1.1 - 3, 140 + Math.sin(a) * d - 3, 6, 6));
        }
        g.setColor(new Color(255, 245, 220, 170));
        g.fill(new Ellipse2D.Double(70, 88, 52, 30));
        // 잎과 꼭지
        Shape lf = hollyLeaf(160, 52, 92, 40, Math.toRadians(-20));
        g.setColor(new Color(0x3C8A3A));
        Area smooth = new Area(new Ellipse2D.Double(116, 34, 92, 40));
        AffineTransform t = AffineTransform.getRotateInstance(Math.toRadians(-18), 162, 54);
        Shape leaf = t.createTransformedShape(smooth);
        outlined(g, leaf, new Color(0x3C8A3A), new Color(0x1E5122), 5);
        g.setColor(new Color(0x5B3A1E));
        g.fill(new RoundRectangle2D.Double(120, 48, 16, 22, 6, 6));
        if (lf == null) throw new IllegalStateException();
    }

    static void bell(Graphics2D g) {
        GeneralPath p = new GeneralPath();
        p.moveTo(128, 46);
        p.curveTo(80, 46, 70, 96, 68, 140);
        p.curveTo(66, 176, 50, 190, 36, 204);
        p.lineTo(220, 204);
        p.curveTo(206, 190, 190, 176, 188, 140);
        p.curveTo(186, 96, 176, 46, 128, 46);
        p.closePath();
        g.setPaint(new GradientPaint(60, 60, new Color(0xFFE7A0), 200, 200, new Color(0xB8862C)));
        g.fill(p);
        g.setColor(new Color(0x7A5512));
        g.setStroke(new BasicStroke(7, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(p);
        // 입 테두리와 추
        g.setColor(new Color(0xD8A845));
        g.fill(new RoundRectangle2D.Double(32, 198, 192, 18, 12, 12));
        g.setColor(new Color(0x7A5512));
        g.draw(new RoundRectangle2D.Double(32, 198, 192, 18, 12, 12));
        Shape clap = new Ellipse2D.Double(112, 210, 32, 30);
        outlined(g, clap, new Color(0xC99A38), new Color(0x7A5512), 5);
        g.setColor(new Color(255, 255, 240, 160));
        g.fill(new Ellipse2D.Double(88, 74, 22, 70));
        // 붉은 리본
        Color ribbon = new Color(0xC2202E), ribbonDark = new Color(0x7A0E18);
        GeneralPath l = new GeneralPath();
        l.moveTo(128, 46);
        l.curveTo(96, 18, 70, 30, 82, 54);
        l.curveTo(92, 70, 116, 58, 128, 46);
        GeneralPath rr = new GeneralPath();
        rr.moveTo(128, 46);
        rr.curveTo(160, 18, 186, 30, 174, 54);
        rr.curveTo(164, 70, 140, 58, 128, 46);
        outlined(g, l, ribbon, ribbonDark, 5);
        outlined(g, rr, ribbon, ribbonDark, 5);
        outlined(g, new Ellipse2D.Double(116, 36, 24, 22), ribbon, ribbonDark, 5);
    }

    static void bar(Graphics2D g) {
        Shape plate = new RoundRectangle2D.Double(22, 76, 212, 104, 30, 30);
        g.setColor(new Color(0x15171C));
        g.fill(plate);
        g.setColor(new Color(0xE8C46A));
        g.setStroke(new BasicStroke(9));
        g.draw(plate);
        g.setColor(new Color(0xB8913A));
        g.setStroke(new BasicStroke(3));
        g.draw(new RoundRectangle2D.Double(36, 90, 184, 76, 20, 20));
        Font f = new Font("Serif", Font.BOLD, 92);
        GlyphVector gv = f.createGlyphVector(g.getFontRenderContext(), "BAR");
        Shape text = gv.getOutline();
        java.awt.geom.Rectangle2D b = text.getBounds2D();
        AffineTransform t = AffineTransform.getTranslateInstance(128 - b.getCenterX(), 128 - b.getCenterY());
        Shape ts = t.createTransformedShape(text);
        g.setPaint(new GradientPaint(0, 92, new Color(0xFFF0B8), 0, 164, new Color(0xD9A640)));
        g.fill(ts);
        g.setColor(new Color(0x6E4C10));
        g.setStroke(new BasicStroke(3));
        g.draw(ts);
    }

    static void seven(Graphics2D g) {
        Font f = new Font("Serif", Font.BOLD, 250);
        GlyphVector gv = f.createGlyphVector(g.getFontRenderContext(), "7");
        Shape text = gv.getOutline();
        java.awt.geom.Rectangle2D b = text.getBounds2D();
        AffineTransform t = AffineTransform.getTranslateInstance(128 - b.getCenterX(), 134 - b.getCenterY());
        t.concatenate(AffineTransform.getShearInstance(-0.08, 0));
        Shape ts = t.createTransformedShape(text);
        g.setColor(new Color(0xE8C46A));
        g.setStroke(new BasicStroke(22, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(ts);
        g.setColor(new Color(0x7A5512));
        g.setStroke(new BasicStroke(6, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new BasicStroke(22, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND).createStrokedShape(ts));
        g.setPaint(new GradientPaint(0, 40, new Color(0xF2404E), 0, 220, new Color(0x9C0F1E)));
        g.fill(ts);
        g.setColor(new Color(255, 255, 255, 90));
        g.setStroke(new BasicStroke(5));
        g.draw(AffineTransform.getTranslateInstance(-3, -4).createTransformedShape(ts));
        g.setPaint(new GradientPaint(0, 40, new Color(0xF2404E), 0, 220, new Color(0x9C0F1E)));
        g.fill(ts);
    }

    static void flake(Graphics2D g) {
        Color ice = new Color(0xBFE6FF), iceDark = new Color(0x3C78A8), white = new Color(0xF8FCFF);
        Area a = new Area();
        for (int i = 0; i < 6; i++) {
            AffineTransform t = AffineTransform.getRotateInstance(Math.toRadians(60 * i), 128, 128);
            a.add(new Area(t.createTransformedShape(new RoundRectangle2D.Double(120, 22, 16, 106, 10, 10))));
            for (double[] br : new double[][]{{60, 34}, {92, 26}}) {
                for (int s = -1; s <= 1; s += 2) {
                    AffineTransform tb = new AffineTransform(t);
                    tb.translate(128, 128 - br[0]);
                    tb.rotate(Math.toRadians(s * 48));
                    a.add(new Area(tb.createTransformedShape(new RoundRectangle2D.Double(-6, -br[1], 12, br[1], 8, 8))));
                }
            }
        }
        g.setColor(iceDark);
        g.setStroke(new BasicStroke(10, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(a);
        g.setPaint(new GradientPaint(60, 40, white, 200, 220, ice));
        g.fill(a);
        // 가운데 다이아몬드 (육각 면)
        GeneralPath d = new GeneralPath();
        for (int i = 0; i < 6; i++) {
            double ang = Math.toRadians(60 * i + 30);
            double x = 128 + Math.cos(ang) * 34, y = 128 + Math.sin(ang) * 34;
            if (i == 0) d.moveTo(x, y);
            else d.lineTo(x, y);
        }
        d.closePath();
        outlined(g, d, new Color(0x7FD8F0), new Color(0x1F5A80), 6);
        g.setColor(new Color(0xD8F6FF));
        GeneralPath facet = new GeneralPath();
        facet.moveTo(128, 128);
        facet.lineTo(128 + Math.cos(Math.toRadians(210)) * 34, 128 + Math.sin(Math.toRadians(210)) * 34);
        facet.lineTo(128 + Math.cos(Math.toRadians(270)) * 34, 128 + Math.sin(Math.toRadians(270)) * 34);
        facet.closePath();
        g.fill(facet);
        g.setColor(new Color(0x4BB4DA));
        GeneralPath facet2 = new GeneralPath();
        facet2.moveTo(128, 128);
        facet2.lineTo(128 + Math.cos(Math.toRadians(30)) * 34, 128 + Math.sin(Math.toRadians(30)) * 34);
        facet2.lineTo(128 + Math.cos(Math.toRadians(90)) * 34, 128 + Math.sin(Math.toRadians(90)) * 34);
        facet2.closePath();
        g.fill(facet2);
        g.setColor(Color.WHITE);
        g.fill(new Ellipse2D.Double(108, 104, 12, 12));
    }

    /** 아이템 모델의 릴 창: 7 · 7 · 7 가운데 줄에 위아래 무늬 반씩. */
    static BufferedImage reelsIcon(BufferedImage atlas) {
        int w = 96, h = 64;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setColor(new Color(0x0E0B0A));
        g.fillRect(0, 0, w, h);
        int[] mid = {SlotRules.SEVEN, SlotRules.SEVEN, SlotRules.SEVEN}, top = {SlotRules.BELL, SlotRules.BAR, SlotRules.BERRY}, bot = {SlotRules.FLAKE, SlotRules.MANDARIN, SlotRules.BELL};
        for (int r = 0; r < 3; r++) {
            int x = 2 + r * 31;
            g.drawImage(atlas, x, -14, x + 28, 14, 0, top[r] * CELL, CELL, (top[r] + 1) * CELL, null);
            g.drawImage(atlas, x, 18, x + 28, 46, 0, mid[r] * CELL, CELL, (mid[r] + 1) * CELL, null);
            g.drawImage(atlas, x, 50, x + 28, 78, 0, bot[r] * CELL, CELL, (bot[r] + 1) * CELL, null);
        }
        g.setColor(new Color(0xE8C46A));
        g.fillRect(0, 31, w, 2);
        g.dispose();
        return img;
    }

    // ------------------------------------------------------------------ 아이템 모델

    record Box(double[] b, int color, String southTex) {}

    static String itemModel() throws Exception {
        List<Box> boxes = new ArrayList<>();
        for (RouletteTable.Part p : SlotCabinet.PARTS) {
            double vol = (p.x1() - p.x0()) * (p.y1() - p.y0()) * (p.z1() - p.z0());
            double minSide = Math.min(p.x1() - p.x0(), Math.min(p.y1() - p.y0(), p.z1() - p.z0()));
            if (vol < 0.00004 && minSide < 0.02) continue;
            boxes.add(new Box(new double[]{p.x0(), p.y0(), p.z0(), p.x1(), p.y1(), p.z1()}, p.color() & 0xFFFFFF, null));
        }
        // 릴 창 (앞면에 릴 그림)
        boxes.add(new Box(new double[]{-SlotCabinet.WIN_X, SlotCabinet.WIN_Y0, SlotCabinet.FRONT - 0.04, SlotCabinet.WIN_X, SlotCabinet.WIN_Y1, SlotCabinet.FRONT - 0.02},
                0xF4EFE3, "reels"));
        // 쉬고 있는 레버 (금 팔과 붉은 손잡이)
        double lx = SlotCabinet.LEVER_X, ly = SlotCabinet.LEVER_Y, lz = SlotCabinet.LEVER_Z, len = SlotCabinet.LEVER_LEN, kn = SlotCabinet.LEVER_KNOB;
        boxes.add(new Box(new double[]{lx - 0.018, ly, lz - 0.018, lx + 0.018, ly + len - kn * 0.6, lz + 0.018}, 0xE8C46A, null));
        boxes.add(new Box(new double[]{lx - kn, ly + len - kn, lz - kn, lx + kn, ly + len + kn, lz + kn}, 0xC8323C, null));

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
            for (int a = 0; a < 6; a++) {
                el.append(a > 0 ? "," : "").append('"').append(faces[a]).append("\":{");
                if (a == 2 && b.southTex != null) el.append("\"texture\":\"#").append(b.southTex).append("\",\"uv\":[0,0,16,16]}");
                else el.append("\"texture\":\"#t\",\"uv\":").append(uv).append("}");
            }
            el.append("}}");
        }
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 256; i++) img.setRGB(i % 16, i / 16, 0xFF000000);
        for (Map.Entry<Integer, Integer> e : slots.entrySet()) img.setRGB(e.getValue() % 16, e.getValue() / 16, 0xFF000000 | e.getKey());
        write(img, "textures/item/slot_machine.png");
        System.out.println("item model: " + boxes.size() + " elements, " + slots.size() + " colors");
        return "{\n \"parent\": \"minecraft:block/block\",\n \"textures\": {\n  \"t\": \"newyearcountdown:item/slot_machine\",\n"
                + "  \"reels\": \"newyearcountdown:item/slot_machine_reels\",\n  \"particle\": \"minecraft:block/dark_oak_planks\"\n },\n"
                + " \"elements\": [\n" + el + "\n ]\n}\n";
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
