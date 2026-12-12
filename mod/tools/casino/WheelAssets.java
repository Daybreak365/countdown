import dev.newyear.countdown.casino.LuckRules;
import dev.newyear.countdown.casino.WheelGame;
import dev.newyear.countdown.casino.WheelRules;
import dev.newyear.countdown.casino.WheelSpin;
import dev.newyear.countdown.casino.WheelStand;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GraphicsEnvironment;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.imageio.ImageIO;

/**
 * 돌림판 에셋 생성기 (복주머니·복불복). 칸 순서·색·배수와 휠 크기는 게임 코드(WheelRules·LuckRules·WheelStand)를 그대로 읽어 그리므로,
 * 휠 그림의 칸과 서버가 정하는 결과 칸이 늘 맞는다. 칸이나 크기를 바꾸면 다시 돌린다 (mod 폴더에서, 먼저 컴파일):
 *
 *     java -cp "build/classes/java/main;<minecraft-merged.jar>" tools/casino/WheelAssets.java
 *
 * 룰렛 에셋(Assets.java)은 건드리지 않는다. 만드는 것:
 *   textures/entity/casino/fortune_wheel.png   일반 돌림판 휠 앞면 (512 x 512, 칸 색·배수 글자·가운데 자정 불꽃 원판, 바깥은 투명)
 *   textures/entity/casino/luck_wheel_{low,mid,high}.png  복불복 휠 앞면 (1024 x 1024, 20칸·배수 글자·가운데 눈꽃 브로치 원판)
 *   textures/item/{fortune,luck}_wheel*.png     아이템 모델용 팔레트·휠 앞면 (16 배수 크기)
 *   models/item, items, blockstates, models/block 의 fortune_wheel·luck_wheel_{low,mid,high} (부속 블록 fortune_wheel_part 는 넷이 같이 쓴다)
 */
public class WheelAssets {
    static final Path ASSETS = Path.of("src/main/resources/assets/newyearcountdown");
    static final int GOLD = 0xE8C46A, GOLD_DARK = 0xB8913A, HUB = 0x1B2340, INK_DARK = 0x8E1B26;

    public static void main(String[] args) throws Exception {
        if (args.length >= 2 && args[0].equals("preview")) {
            preview(Path.of(args[1]));
            return;
        }
        for (WheelGame g : WheelGame.values()) {
            hubStyle = g.luck() ? LUCK_HUB_STYLE : FORTUNE_HUB;
            BufferedImage img = g.luck() ? luckFace(1024, g.ring) : face(512);
            write(img, "textures/entity/casino/" + g.id + ".png");
            write(scale(img, 64, 64), "textures/item/" + g.id + "_face.png");
        }
        for (WheelGame g : WheelGame.values()) {
            String name = g.id;
            String particle = switch (g) {
                case FORTUNE -> "minecraft:block/red_terracotta";
                case LUCK_LOW -> "minecraft:block/blue_terracotta";
                case LUCK_MID -> "minecraft:block/green_terracotta";
                case LUCK_HIGH -> "minecraft:block/black_terracotta";
            };
            text("models/item/" + name + ".json", itemModel(g, name, particle));
            text("items/" + name + ".json", "{\n \"model\": {\n  \"type\": \"minecraft:model\",\n  \"model\": \"newyearcountdown:item/" + name + "\"\n }\n}\n");
            text("models/block/" + name + ".json", "{ \"textures\": { \"particle\": \"" + particle + "\" } }\n");
            text("blockstates/" + name + ".json", "{ \"variants\": { \"\": { \"model\": \"newyearcountdown:block/" + name + "\" } } }\n");
            System.out.println(name + ": " + g.segments + " segments, " + WheelStand.parts(g).size() + " parts");
        }
        text("blockstates/fortune_wheel_part.json", "{ \"variants\": { \"\": { \"model\": \"newyearcountdown:block/fortune_wheel\" } } }\n");
        System.out.println(WheelStand.partCells(WheelGame.FORTUNE).size() + "/" + WheelStand.partCells(WheelGame.LUCK_LOW).size() + " part cells, korean font " + koreanFont());
    }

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

    static BufferedImage scale(BufferedImage src, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    static int shade(int rgb, double k) {
        int r = (int) Math.max(0, Math.min(255, (rgb >> 16 & 255) * k));
        int g = (int) Math.max(0, Math.min(255, (rgb >> 8 & 255) * k));
        int b = (int) Math.max(0, Math.min(255, (rgb & 255) * k));
        return (r << 16) | (g << 8) | b;
    }

    /** 한글이 나오는 글꼴 이름 (맑은 고딕이 있으면 그것). */
    static String koreanFont() {
        for (String name : new String[]{"Malgun Gothic", "맑은 고딕", "NanumGothic", "Gulim", "Dotum"}) {
            for (String f : GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()) if (f.equalsIgnoreCase(name)) return f;
        }
        return Font.DIALOG;
    }

    // ------------------------------------------------------------------ 휠 앞면

    /**
     * 휠 앞면. 칸 i 는 위(12시)에서 시계 방향 i·SEG 를 중심으로 하고(WheelSpin 과 같은 규칙), 바깥 금테 → 칸(색·배수) → 금 고리 → 가운데 원판(hub).
     * 글자는 칸마다 위쪽이 바깥을 향하게 반지름 방향으로 세로로 쌓는다 (휠 꼭대기 바늘 아래에서 똑바로 읽힌다).
     */
    static BufferedImage face(int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        double c = size / 2.0, ppb = c / WheelStand.R_FACE;   // 블록당 픽셀
        double rHub = 0.38, rHubRing = 0.40, rRim = WheelStand.R_FACE - 0.018;
        int n = WheelRules.SEGMENTS;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double dx = x + 0.5 - c, dy = y + 0.5 - c;
                double rp = Math.hypot(dx, dy), rb = rp / ppb;
                if (rp > c) continue;
                double a = Math.atan2(dx, -dy);
                if (a < 0) a += Math.PI * 2;
                double u = a / WheelGame.FORTUNE.seg + 0.5;
                int seg = (int) Math.floor(u) % n;
                double off = Math.abs((u - Math.floor(u)) - 0.5) * 2;   // 칸 가운데 0 ~ 경계 1
                int kind = WheelRules.WHEEL[seg];
                int col;
                if (rb > rRim) col = shade(GOLD, 0.9 + 0.2 * (rb - rRim) / 0.018);
                else if (rb >= rHubRing) {
                    if (off > 0.955 - 0.02 * (1 - rb)) col = GOLD;                    // 칸 경계 금선
                    else if (kind == WheelRules.JACKPOT) {
                        int band = (int) Math.floor((rb - rHubRing) / 0.055);
                        col = WheelRules.SAEKDONG[Math.floorMod(band, WheelRules.SAEKDONG.length)];
                    } else col = WheelRules.COLOR[kind];
                    col = shade(col, 0.9 + 0.16 * (rb - rHubRing) / (rRim - rHubRing) - 0.05 * off * off);
                } else if (rb >= rHub) col = GOLD;
                else {
                    // 가운데 원판: 한 픽셀을 4x4 로 나눠 찍어 평균 (곡선 경계를 매끄럽게)
                    int rr = 0, gg = 0, bb = 0;
                    for (int sy = 0; sy < 4; sy++) for (int sx = 0; sx < 4; sx++) {
                        int h = hub((x + (sx + 0.5) / 4 - c) / ppb, (y + (sy + 0.5) / 4 - c) / ppb, 1);
                        rr += h >> 16 & 255; gg += h >> 8 & 255; bb += h & 255;
                    }
                    col = (rr / 16 << 16) | (gg / 16 << 8) | bb / 16;
                }
                img.setRGB(x, y, 0xFF000000 | col);
            }
        }
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        hubOverlay(g, c, ppb, 1);
        String kr = koreanFont();
        Font digit = new Font("Arial", Font.BOLD, (int) Math.round(size * 0.058));
        Font unit = new Font(kr, Font.BOLD, (int) Math.round(size * 0.034));
        for (int i = 0; i < n; i++) {
            int kind = WheelRules.WHEEL[i];
            String num = Integer.toString(WheelRules.MULT[kind]);
            int ink = WheelRules.INK[kind];
            boolean jack = kind == WheelRules.JACKPOT;
            if (jack) ink = 0xFFE08A;
            double[] radii = num.length() == 1 ? new double[]{0.86} : new double[]{0.885, 0.755};
            for (int k = 0; k < num.length(); k++) glyph(g, digit, String.valueOf(num.charAt(k)), c, ppb, i, radii[k], ink, jack);
            double ru = num.length() == 1 ? 0.70 : 0.625;
            glyph(g, unit, jack ? "복" : "배", c, ppb, i, ru, ink, jack);
        }
        g.dispose();
        return img;
    }

    /** 복주머니 휠 칸 i 의 반지름 r(블록) 자리에 글자 하나를, 위쪽이 바깥을 향하게. outline 이면 짙은 테두리를 두른다. */
    static void glyph(Graphics2D g, Font font, String s, double c, double ppb, int seg, double r, int rgb, boolean outline) {
        glyphAt(g, font, s, c, ppb, seg * WheelGame.FORTUNE.seg, r, rgb, outline ? INK_DARK : -1);
    }

    /** 휠 중심에서 시계 방향 각도 a, 반지름 r(블록) 자리에 글자를, 위쪽이 바깥을 향하게. outline 이 0 이상이면 그 색 테두리. */
    static void glyphAt(Graphics2D g, Font font, String s, double c, double ppb, double a, double r, int rgb, int outline) {
        AffineTransform keep = g.getTransform();
        g.translate(c + Math.sin(a) * r * ppb, c - Math.cos(a) * r * ppb);
        g.rotate(a);
        g.setFont(font);
        FontMetrics fm = g.getFontMetrics();
        float x = -fm.stringWidth(s) / 2f, y = (fm.getAscent() - fm.getDescent()) / 2f;
        if (outline >= 0) {
            g.setColor(new Color(outline));
            for (int ox = -2; ox <= 2; ox++) for (int oy = -2; oy <= 2; oy++) if (ox * ox + oy * oy <= 5) g.drawString(s, x + ox, y + oy);
        }
        g.setColor(new Color(rgb));
        g.drawString(s, x, y);
        g.setTransform(keep);
    }

    static final double TAEGEUK = 0.255, PETAL_R = 0.322;
    static final int[] TAEGEUK_COLORS = {0xC8323C, 0x2C5DA8, 0xF0C23A};

    /**
     * 가운데 원판의 한 점 색. x, y 는 휠 중심에서 블록 단위(y 는 아래가 +).
     * 남색 바탕 → 금 연꽃잎 12장과 사이사이 금 구슬 → 가는 금 테 → 삼태극(빨강·파랑·노랑).
     * 삼태극의 세 경계는 휠 중심과 테두리를 잇는 지름 TAEGEUK 짜리 원호라, 점을 그 원호만큼 되돌려 세 부채꼴 중 하나로 가른다.
     */
    static int taegeuk(double x, double y) {
        double r = Math.hypot(x, y), tau = Math.PI * 2;
        double phi = Math.atan2(x, -y);   // 위에서 시계 방향
        if (r < TAEGEUK) {
            double psi = phi + Math.acos(Math.min(1, r / TAEGEUK));
            double f = ((psi / tau * 3) % 3 + 3) % 3;
            int k = (int) Math.floor(f) % 3;
            double q = r / TAEGEUK;
            return shade(TAEGEUK_COLORS[k], 1.04 - 0.16 * q * q);
        }
        if (r < TAEGEUK + 0.014) return GOLD;
        // 연꽃잎: 가장 가까운 잎 중심(12시부터 30도마다)의 축을 따라 끝이 뾰족한 잎
        double step = tau / 12;
        double a = phi - Math.round(phi / step) * step;
        double u = r * Math.cos(a) - PETAL_R, v = Math.abs(r * Math.sin(a));
        double len = 0.046, half = 0.026 * (1 - (u / len) * (u / len)) * (1 - 0.35 * u / len);
        if (Math.abs(u) < len && v < half) {
            boolean inner = Math.abs(u + 0.006) < len * 0.62 && v < half * 0.5;
            return inner ? GOLD : GOLD_DARK;
        }
        // 잎 사이의 작은 금 구슬
        double b = phi - (Math.floor(phi / step) + 0.5) * step;
        if (Math.hypot(r * Math.cos(b) - PETAL_R - 0.012, r * Math.sin(b)) < 0.011) return GOLD_DARK;
        return shade(HUB, 0.92 + 0.12 * (r - TAEGEUK) / (0.38 - TAEGEUK));
    }

    // ------------------------------------------------------------------ 가운데 원판 시안 (겨울·연말 카지노)

    /**
     * 가운데 원판 무늬: 복주머니 휠은 자정 불꽃(금 햇살), 복불복 휠은 눈꽃 브로치(은 눈 결정). 둘을 다르게 해 휠이 한눈에 구별된다.
     * 다른 시안(삼태극·금빛 리스·자정 시계)도 남겨 두었다. 나란히 보려면 preview 로 (에셋 파일은 건드리지 않음):
     *     java -cp ... tools/casino/WheelAssets.java preview <out.png>
     */
    static final String FORTUNE_HUB = "burst", LUCK_HUB_STYLE = "snow";
    static String hubStyle = FORTUNE_HUB;
    static final String[] HUB_STYLES = {"taegeuk", "snow", "burst", "wreath", "clock"};
    static final String[] HUB_NAMES = {"삼태극 (예전)", "눈꽃 브로치", "자정 불꽃", "금빛 리스", "자정 시계"};
    static final double TAU = Math.PI * 2, HUB_R = 0.38;

    /** 가운데 원판의 한 점 색. x, y 는 휠 중심에서 블록 단위(y 는 아래가 +), scale 은 원판 크기 배율(복주머니 1). */
    static int hub(double x, double y, double scale) {
        x /= scale;
        y /= scale;
        double X = x / HUB_R, Y = y / HUB_R;   // 원판 반지름 = 1
        return switch (hubStyle) {
            case "snow" -> snow(X, Y);
            case "burst" -> burst(X, Y);
            case "wreath" -> wreath(X, Y);
            case "clock" -> clock(X, Y);
            default -> taegeuk(x, y);
        };
    }

    static double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    static int mix(int a, int b, double t) {
        t = clamp(t, 0, 1);
        int r = (int) Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = (int) Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int bl = (int) Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    static int ramp(double k, double[] at, int[] col) {
        k = clamp(k, 0, 1);
        for (int i = 1; i < at.length; i++) if (k <= at[i]) return mix(col[i - 1], col[i], (k - at[i - 1]) / (at[i] - at[i - 1]));
        return col[col.length - 1];
    }

    /** 금속 밝기 k (0 그늘 ~ 1 반짝임). */
    static int gold(double k) {
        return ramp(k, new double[]{0, 0.45, 0.75, 1}, new int[]{0x4A330E, 0xB08A36, 0xE8C46A, 0xFFF4CC});
    }

    static int silver(double k) {
        return ramp(k, new double[]{0, 0.4, 0.75, 1}, new int[]{0x2E3746, 0x8593A8, 0xD2DDEA, 0xFFFFFF});
    }

    /** 한밤 남색 바탕 (가운데 조금 밝게). */
    static int midnight(double q) {
        return mix(0x1C2752, 0x090D20, q);
    }

    static double phiOf(double X, double Y) {
        double p = Math.atan2(X, -Y);
        return p < 0 ? p + TAU : p;
    }

    /** 가장 가까운 n 등분 방향과의 각도 차 (-step/2 ~ step/2). */
    static double near(double phi, int n, double offset) {
        double step = TAU / n;
        return phi - offset - Math.round((phi - offset) / step) * step;
    }

    /** 바깥 테: 가는 금선 + 금 구슬 40개. 해당 없으면 -1. */
    static int bezel(double q, double phi, int beads) {
        if (q > 0.885 && q < 0.902) return gold(0.72);
        if (q >= 0.902) {
            double a = near(phi, beads, 0);
            double d = Math.hypot(q - 0.95, q * a) / 0.024;
            return d < 1 ? gold(1.0 - 0.65 * d * d) : midnight(1);
        }
        return -1;
    }

    /** 점에서 선분 (ax, ay)-(bx, by) 까지: {선분 위 위치 t, 부호 있는 거리(왼쪽 +)}. */
    static double[] seg(double X, double Y, double ax, double ay, double bx, double by) {
        double dx = bx - ax, dy = by - ay, l2 = dx * dx + dy * dy;
        double t = ((X - ax) * dx + (Y - ay) * dy) / l2, tc = clamp(t, 0, 1);
        double d = Math.hypot(X - (ax + tc * dx), Y - (ay + tc * dy));
        return new double[]{t, (dx * (Y - ay) - dy * (X - ax)) >= 0 ? d : -d};
    }

    /** 반지름 1 금 돔: 가운데가 밝고 가장자리가 어둡게, 반짝이는 고리 하나. */
    static int dome(double t) {
        return gold(0.97 - 0.6 * t * t + 0.18 * Math.exp(-Math.pow((t - 0.42) / 0.14, 2)));
    }

    // 흩날리는 눈 (원판 위 고정 자리)
    static final double[][] FLAKES = new double[34][];
    static {
        java.util.Random rnd = new java.util.Random(20261231L);
        for (int i = 0; i < FLAKES.length; i++) {
            FLAKES[i] = new double[]{0.22 + rnd.nextDouble() * 0.64, rnd.nextDouble() * TAU, 0.007 + rnd.nextDouble() * 0.009, 0.55 + rnd.nextDouble() * 0.45};
        }
    }

    static int flakes(double X, double Y, int under) {
        for (double[] f : FLAKES) {
            double fx = Math.sin(f[1]) * f[0], fy = -Math.cos(f[1]) * f[0];
            double d = Math.hypot(X - fx, Y - fy) / f[2];
            if (d < 1) return mix(under, 0xF4FAFF, f[3] * (1 - d * d));
        }
        return under;
    }

    /** 눈꽃 브로치: 은빛 여섯 갈래 눈 결정(가지마다 결, 끝에 얼음빛 보석), 사이사이 금 가시, 가운데 다이아몬드. */
    static int snow(double X, double Y) {
        double q = Math.hypot(X, Y), phi = phiOf(X, Y);
        int b = bezel(q, phi, 40);
        if (b >= 0) return b;
        if (q < 0.135) {
            if (q < 0.062) return mix(0xFFFFFF, 0xD8ECFF, q / 0.062);
            int k = (int) Math.floorMod((long) Math.floor(phi / (TAU / 12)), 12L);
            int[] facet = {0xEAF6FF, 0x9EC6EA, 0xD0E7FA, 0x7EAFD9, 0xC2DFF6, 0x93BEE6};
            return facet[k % 6];
        }
        if (q < 0.16) return gold(0.9 - 8 * (q - 0.135));
        for (int k = 0; k < 6; k++) {
            double th = k * TAU / 6, ux = Math.sin(th), uy = -Math.cos(th);
            // 팔 끝 보석
            double gx = ux * 0.835, gy = uy * 0.835, gd = Math.hypot(X - gx, Y - gy) / 0.042;
            if (gd < 1) return gd < 0.35 ? 0xF4FBFF : mix(0x8EC8F0, 0x3A78B8, gd);
            double[] m = seg(X, Y, ux * 0.15, uy * 0.15, ux * 0.8, uy * 0.8);
            double w = 0.038 - 0.016 * clamp(m[0], 0, 1);
            if (m[0] >= 0 && m[0] <= 1 && Math.abs(m[1]) < w) return silver(m[1] > 0 ? 0.95 - 0.2 * m[1] / w : 0.55 + 0.15 * m[1] / w);
            // 가지 둘씩 두 쌍
            double[][] br = {{0.40, 0.19}, {0.60, 0.13}};
            for (double[] bb : br) {
                double bx = ux * bb[0], by = uy * bb[0];
                for (int sgn = -1; sgn <= 1; sgn += 2) {
                    double a = th + sgn * Math.toRadians(58);
                    double ex = bx + Math.sin(a) * bb[1], ey = by - Math.cos(a) * bb[1];
                    double[] s2 = seg(X, Y, bx, by, ex, ey);
                    double w2 = 0.024 - 0.012 * clamp(s2[0], 0, 1);
                    if (s2[0] >= -0.05 && s2[0] <= 1 && Math.abs(s2[1]) < w2) return silver(s2[1] > 0 ? 0.9 - 0.2 * s2[1] / w2 : 0.5 + 0.15 * s2[1] / w2);
                }
            }
            // 팔 사이 금 가시
            double th2 = th + TAU / 12, vx = Math.sin(th2), vy = -Math.cos(th2);
            double[] sp = seg(X, Y, vx * 0.17, vy * 0.17, vx * 0.42, vy * 0.42);
            double w3 = 0.022 * (1 - clamp(sp[0], 0, 1));
            if (sp[0] >= 0 && sp[0] <= 1 && Math.abs(sp[1]) < w3) return gold(sp[1] > 0 ? 0.92 : 0.6);
        }
        int bg = midnight(q);
        bg = shade(bg, 0.94 + 0.08 * Math.cos(phi * 60));   // 기요셰 결
        return flakes(X, Y, bg);
    }

    /** 자정 불꽃: 아르데코 금빛 햇살(긴 금 살·짧은 샴페인 은 살, 살마다 모서리 빛), 사이사이 불티, 가운데 금 돔과 구슬 고리. */
    static int burst(double X, double Y) {
        double q = Math.hypot(X, Y), phi = phiOf(X, Y);
        int b = bezel(q, phi, 40);
        if (b >= 0) return b;
        if (q < 0.15) return dome(q / 0.15);
        if (q < 0.165) return gold(0.22);
        if (q < 0.215) {
            double a = near(phi, 20, 0);
            double d = Math.hypot(q - 0.19, q * a) / 0.021;
            return d < 1 ? gold(1.0 - 0.6 * d * d) : midnight(0.2);
        }
        int n = 36;
        double step = TAU / n, a = near(phi, n, 0);
        int k = (int) Math.floorMod(Math.round(phi / step), (long) n);
        boolean longRay = k % 2 == 0;
        double end = longRay ? 0.86 : 0.68, t = (q - 0.235) / (end - 0.235);
        if (t >= 0 && t <= 1) {
            double hw = step * 0.5 * (longRay ? 0.6 : 0.5) * (t < 0.85 ? 0.3 + 0.7 * t / 0.85 : (1 - t) / 0.15);
            if (Math.abs(a) < hw) {
                double side = a / hw;
                double kk = side < 0 ? 0.95 + 0.1 * side : 0.52 + 0.12 * side;
                return longRay ? gold(kk) : mix(silver(kk), gold(kk), 0.35);
            }
        }
        // 짧은 살 끝 너머 불티
        if (!longRay) {
            double[][] embers = {{0.745, 0.014, 0.95}, {0.805, 0.011, 0.8}, {0.85, 0.008, 0.6}};
            for (double[] e : embers) {
                double d = Math.hypot(q - e[0], q * a) / e[1];
                if (d < 1) return gold(e[2] * (1 - 0.4 * d * d));
            }
        }
        return mix(0x2E3B78, 0x090D20, clamp((q - 0.2) / 0.7, 0, 1));
    }

    /** 금빛 리스: 금 월계 잎 고리와 석류석 열매, 가운데 여덟 갈래 금 별. */
    static int wreath(double X, double Y) {
        double q = Math.hypot(X, Y), phi = phiOf(X, Y);
        int b = bezel(q, phi, 40);
        if (b >= 0) return b;
        // 가운데 별: 긴 꼭지 넷(위·아래·좌·우)과 짧은 꼭지 넷, 꼭지마다 반은 밝고 반은 그늘
        if (q < 0.34) {
            if (q < 0.045) return mix(0xFFFFFF, 0xFFF0C0, q / 0.045);
            int pts = 8;
            double step = TAU / pts;
            int k = (int) Math.floorMod(Math.round(phi / step), (long) pts);
            double tipA = k * step, tipL = k % 2 == 0 ? 0.33 : 0.21, valL = 0.09;
            double rel = phi - tipA;
            if (rel > Math.PI) rel -= TAU;
            if (rel < -Math.PI) rel += TAU;
            double valA = tipA + Math.signum(rel == 0 ? 1 : rel) * step / 2;
            double tx = Math.sin(tipA) * tipL, ty = -Math.cos(tipA) * tipL, vx = Math.sin(valA) * valL, vy = -Math.cos(valA) * valL;
            // 원점·꼭지·골 삼각형 안인지
            double c1 = (tx) * (Y) - (ty) * (X), c2 = (vx - tx) * (Y - ty) - (vy - ty) * (X - tx), c3 = (-vx) * (Y - vy) - (-vy) * (X - vx);
            boolean inside = (c1 >= 0 && c2 >= 0 && c3 >= 0) || (c1 <= 0 && c2 <= 0 && c3 <= 0);
            if (inside) return gold(rel < 0 ? 0.97 - 0.5 * q : 0.5 - 0.25 * q);
        }
        double R = 0.63;
        // 열매: 13 송이, 송이마다 셋
        for (int j = 0; j < 13; j++) {
            double ca = (j + 0.5) * TAU / 13;
            double[][] off = {{0, 0.0}, {0.03, 0.028}, {-0.03, 0.028}};
            for (double[] o : off) {
                double rr = R + o[1] - 0.012, aa = ca + o[0] / R;
                double bx = Math.sin(aa) * rr, by = -Math.cos(aa) * rr;
                double d = Math.hypot(X - bx, Y - by) / 0.024;
                if (d < 1) {
                    double hx = (X - bx) / 0.024 + 0.35, hy = (Y - by) / 0.024 + 0.35;
                    if (hx * hx + hy * hy < 0.08) return 0xFFD6DE;
                    return mix(0xD42A44, 0x5A0614, d * d);
                }
            }
        }
        // 잎: 26 장, 번갈아 바깥·안쪽으로 비스듬히
        int leaves = 26;
        for (int j = 0; j < leaves; j++) {
            double la = j * TAU / leaves, out = j % 2 == 0 ? 1 : -1;
            double cr = R + out * 0.05;
            double cx = Math.sin(la) * cr, cy = -Math.cos(la) * cr;
            double tilt = la + Math.PI / 2 + out * 0.55;   // 접선에서 바깥/안쪽으로
            double ux = Math.sin(tilt), uy = -Math.cos(tilt);
            double u = (X - cx) * ux + (Y - cy) * uy, v = -(X - cx) * uy + (Y - cy) * ux;
            double e = (u / 0.09) * (u / 0.09) + (v / 0.036) * (v / 0.036);
            if (e < 1) {
                if (Math.abs(v) < 0.0045 && Math.abs(u) < 0.075) return gold(0.3);
                return gold(v > 0 ? 0.95 - 0.35 * e : 0.58 - 0.2 * e);
            }
        }
        if (Math.abs(q - R) < 0.006) return gold(0.55);   // 덩굴
        return flakes(X, Y, midnight(q));
    }

    /** 자정 시계: 검은 옻칠 문자판(기요셰 결), 금 분 눈금, 로마 숫자(글자는 hubOverlay), 12 를 가리키는 금 바늘 둘. */
    static int clock(double X, double Y) {
        double q = Math.hypot(X, Y), phi = phiOf(X, Y);
        int b = bezel(q, phi, 40);
        if (b >= 0) return b;
        if (q < 0.055) return dome(q / 0.055);
        if (q < 0.07) return gold(0.3);
        // 바늘: 분침(길고 가늘게, 끝 앞에 마름모), 시침(넓은 잎 모양) — 둘 다 12 시
        if (Math.abs(X) < 0.06 && Y < 0.16 && Y > -0.78) {
            double up = -Y;   // 위로 얼마나
            double mw = up < 0.6 ? 0.018 - 0.006 * up / 0.6 : up < 0.66 ? 0.012 + 0.03 * (up - 0.6) / 0.06 : up < 0.72 ? 0.042 * (0.72 - up) / 0.06 : 0.004 * Math.max(0, (0.77 - up) / 0.05);
            if (up > -0.14 && Math.abs(X) < mw) return gold(X < 0 ? 0.95 : 0.55);
            double hw = up < 0 ? 0.022 : up < 0.3 ? 0.022 + 0.03 * up / 0.3 : up < 0.46 ? 0.052 * (0.46 - up) / 0.16 : 0;
            if (up > -0.1 && Math.abs(X) < hw) return gold(X < 0 ? 0.85 : 0.45);
        }
        // 분 눈금 60개
        double a = near(phi, 60, 0);
        int k = (int) Math.floorMod(Math.round(phi / (TAU / 60)), 60L);
        boolean five = k % 5 == 0;
        double t0 = five ? 0.755 : 0.8;
        if (q > t0 && q < 0.86 && Math.abs(q * a) < (five ? 0.013 : 0.005)) return gold(five ? 0.85 : 0.65);
        if (q > 0.865 && q < 0.875) return gold(0.5);
        int bg = mix(0x22252F, 0x08090D, q);
        if (q < 0.56) bg = shade(bg, 0.93 + 0.1 * Math.cos(phi * 72));
        else bg = shade(bg, 0.97 + 0.05 * Math.cos(q * 140));
        return bg;
    }

    /** 원판 위 글자(로마 숫자 등). 앞면을 다 칠한 뒤 Graphics2D 로. scale 은 hub 와 같은 배율. */
    static void hubOverlay(Graphics2D g, double c, double ppb, double scale) {
        if (!hubStyle.equals("clock")) return;
        String[] num = {"XII", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI"};
        double unit = HUB_R * scale * ppb;   // 원판 반지름 픽셀
        Font f = new Font("Bodoni MT", Font.BOLD, (int) Math.max(6, Math.round(unit * 0.15)));
        for (int h = 0; h < 12; h++) {
            double a = h * TAU / 12;
            AffineTransform keep = g.getTransform();
            g.translate(c + Math.sin(a) * unit * 0.64, c - Math.cos(a) * unit * 0.64);
            g.rotate(a);
            g.setFont(h == 0 ? f.deriveFont(f.getSize2D() * 1.15f) : f);
            FontMetrics fm = g.getFontMetrics();
            float x = -fm.stringWidth(num[h]) / 2f, y = (fm.getAscent() - fm.getDescent()) / 2f;
            g.setColor(new Color(0x4A330E));
            g.drawString(num[h], x + 0.6f, y + 0.6f);
            g.setColor(new Color(h == 0 ? 0xFFE7A0 : 0xE8C46A));
            g.drawString(num[h], x, y);
            g.setTransform(keep);
        }
    }

    /** 시안 비교: 열마다 무늬 하나(원판 확대 / 복불복 휠 / 복주머니 휠). 에셋 파일은 건드리지 않는다. */
    static void preview(Path out) throws Exception {
        int cw = 300, n = HUB_STYLES.length;
        BufferedImage sheet = new BufferedImage(cw * n, 40 + cw * 3, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = sheet.createGraphics();
        g.setColor(new Color(0x3A3C44));
        g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setFont(new Font(koreanFont(), Font.BOLD, 20));
        String keep = hubStyle;
        for (int i = 0; i < n; i++) {
            hubStyle = HUB_STYLES[i];
            BufferedImage luck = luckFace(1024, LuckRules.HIGH), fortune = face(512);
            double hubPx = WheelStand.LUCK_HUB / WheelStand.R_FACE * 512 * 1.12;
            int h0 = (int) Math.round(512 - hubPx), h1 = (int) Math.round(512 + hubPx);
            g.drawImage(luck.getSubimage(h0, h0, h1 - h0, h1 - h0), i * cw, 40, cw, cw, null);
            g.drawImage(luck, i * cw, 40 + cw, cw, cw, null);
            g.drawImage(fortune, i * cw, 40 + cw * 2, cw, cw, null);
            g.setColor(Color.WHITE);
            g.drawString(HUB_NAMES[i], i * cw + 12, 28);
        }
        hubStyle = keep;
        g.dispose();
        ImageIO.write(sheet, "png", out.toFile());
        System.out.println("preview " + out);
    }

    // ------------------------------------------------------------------ 복불복 휠 앞면

    /**
     * 복불복 휠(위험 ring) 앞면: 칸 i 는 12시에서 시계 방향 i·SEG 를 중심으로 하고, 칸마다 그 휠의 배수를 크게 쓴다.
     * 칸 색은 LuckRules.cellColor (꽝 먹색, ×1 미만 옅게, 이기면 휠 색), ×12 는 색동 줄무늬. 가운데는 눈꽃 브로치 원판(LUCK_HUB).
     * 칩은 원판 가까이(WheelStand.chipRadii)에 붙으므로 글자는 바깥쪽에 쓴다. 바깥 끝은 바늘이 덮으므로 숫자는 그보다 안쪽.
     */
    static BufferedImage luckFace(int size, int ring) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        double c = size / 2.0, ppb = c / WheelStand.R_FACE;
        double rRim = WheelStand.R_FACE - 0.018, hub = WheelStand.LUCK_HUB, r0 = WheelStand.LUCK_IN, hubScale = hub / 0.38;
        double seg = WheelGame.LUCK_LOW.seg;
        int n = LuckRules.SEGMENTS;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double dx = x + 0.5 - c, dy = y + 0.5 - c;
                double rp = Math.hypot(dx, dy), rb = rp / ppb;
                if (rp > c) continue;
                double a = Math.atan2(dx, -dy);
                if (a < 0) a += Math.PI * 2;
                double u = a / seg + 0.5;
                int sIdx = (int) Math.floor(u) % n;
                double off = Math.abs((u - Math.floor(u)) - 0.5) * 2;
                int col;
                if (rb > rRim) col = shade(GOLD, 0.9 + 0.2 * (rb - rRim) / 0.018);
                else if (rb >= r0) {
                    double line = 1 - 0.006 / Math.max(rb, 0.1) / (seg / 2);   // 칸 경계 금선 (굵기 일정)
                    if (off > line) col = GOLD;
                    else {
                        int f = LuckRules.tenths(ring, sIdx);
                        if (f == LuckRules.TOP) {
                            int band = (int) Math.floor((rb - r0) / 0.06);
                            col = WheelRules.SAEKDONG[Math.floorMod(band, WheelRules.SAEKDONG.length)];
                        } else col = LuckRules.cellColor(ring, f);
                        double q = (rb - r0) / (rRim - r0);
                        col = shade(col, 0.88 + 0.16 * q - 0.05 * off * off);
                    }
                } else if (rb >= hub) col = GOLD;
                else {
                    int rr = 0, gg = 0, bb = 0;
                    for (int sy = 0; sy < 3; sy++) for (int sx = 0; sx < 3; sx++) {
                        int h = hub((x + (sx + 0.5) / 3 - c) / ppb, (y + (sy + 0.5) / 3 - c) / ppb, hubScale);
                        rr += h >> 16 & 255; gg += h >> 8 & 255; bb += h & 255;
                    }
                    col = (rr / 9 << 16) | (gg / 9 << 8) | bb / 9;
                }
                img.setRGB(x, y, 0xFF000000 | col);
            }
        }
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        hubOverlay(g, c, ppb, hubScale);
        String kr = koreanFont();
        double k = size / 1024.0;
        for (int i = 0; i < n; i++) {
            double a = i * seg;
            int f = LuckRules.tenths(ring, i);
            int ink = LuckRules.cellInk(ring, f);
            int outline = f == LuckRules.TOP ? INK_DARK : -1;
            if (f == 0) {
                glyphAt(g, new Font(kr, Font.BOLD, (int) Math.round(78 * k)), "꽝", c, ppb, a, 0.80, ink, -1);
                continue;
            }
            String num = LuckRules.number(f);
            int px = num.length() >= 3 ? 62 : 84;
            glyphAt(g, new Font("Arial", Font.BOLD, (int) Math.round(px * k)), num, c, ppb, a, 0.855, ink, outline);
            glyphAt(g, new Font(kr, Font.BOLD, (int) Math.round(42 * k)), "배", c, ppb, a, 0.705, ink, outline);
        }
        g.dispose();
        return img;
    }

    // ------------------------------------------------------------------ 아이템 모델 (간단한 상자 몇십 개)

    record Box(double[] b, int color, String southTex) {}

    static void add(List<Box> l, double x0, double y0, double z0, double x1, double y1, double z1, int color) {
        l.add(new Box(new double[]{Math.min(x0, x1), Math.min(y0, y1), Math.min(z0, z1), Math.max(x0, x1), Math.max(y0, y1), Math.max(z0, z1)}, color & 0xFFFFFF, null));
    }

    static String itemModel(WheelGame game, String name, String particle) throws Exception {
        List<Box> boxes = new ArrayList<>();
        int lacquer = WheelStand.lacquer(game), dark = WheelStand.lacquerDark(game), black = WheelStand.LACQUER_BLACK, gold = WheelStand.GOLD;
        // 받침대·기둥·축
        add(boxes, -WheelStand.PLINTH_X, 0, WheelStand.PLINTH_Z0, WheelStand.PLINTH_X, WheelStand.PLINTH_Y - 0.03, WheelStand.PLINTH_Z1, black);
        add(boxes, -WheelStand.PLINTH_X, WheelStand.PLINTH_Y - 0.03, WheelStand.PLINTH_Z0, WheelStand.PLINTH_X, WheelStand.PLINTH_Y, WheelStand.PLINTH_Z1, gold);
        add(boxes, -0.34, WheelStand.PLINTH_Y, -0.32, 0.34, 0.55, 0.12, lacquer);
        for (double s : new double[]{-1, 1}) add(boxes, s * 0.74, WheelStand.PLINTH_Y, -0.17, s * 0.88, 0.95, 0.01, lacquer);
        add(boxes, -0.09, 0.55, WheelStand.AXLE_Z0, 0.09, WheelStand.WY, WheelStand.AXLE_Z1, dark);
        // 틀: 굵은 가로 띠 몇 개로 고리를 흉내 낸다
        int rows = 14;
        double ro = WheelStand.R_FRAME_OUT, ri = WheelStand.R_FRAME_IN, h = 2 * ro / rows;
        for (int k = 0; k < rows; k++) {
            double y0 = WheelStand.WY - ro + k * h, y1 = y0 + h, yc = (y0 + y1) / 2 - WheelStand.WY;
            double xo = Math.sqrt(Math.max(0, ro * ro - yc * yc));
            double xi = Math.abs(yc) < ri ? Math.sqrt(ri * ri - yc * yc) : 0;
            if (xi <= 0) add(boxes, -xo, y0, WheelStand.FRAME_Z0, xo, y1, WheelStand.FRAME_Z1, lacquer);
            else {
                add(boxes, -xo, y0, WheelStand.FRAME_Z0, -xi, y1, WheelStand.FRAME_Z1, lacquer);
                add(boxes, xi, y0, WheelStand.FRAME_Z0, xo, y1, WheelStand.FRAME_Z1, lacquer);
            }
        }
        // 휠 앞면 (앞쪽 면에 휠 그림)
        double r = WheelStand.R_FACE;
        boxes.add(new Box(new double[]{-r, WheelStand.WY - r, WheelStand.BACK_Z, r, WheelStand.WY + r, WheelStand.FACE_Z}, 0x3A2418, "face"));
        // 바늘
        add(boxes, -0.03, WheelStand.PIVOT_Y - WheelStand.POINTER_LEN, WheelStand.POINTER_Z0, 0.03, WheelStand.PIVOT_Y, WheelStand.POINTER_Z1 + 0.02, 0xB02A34);
        add(boxes, -0.07, WheelStand.PIVOT_Y - 0.02, WheelStand.FRAME_Z0, 0.07, WheelStand.WY + WheelStand.R_FRAME_IN + 0.04, WheelStand.POINTER_Z1 + 0.03, gold);
        // 레버: 받침 상자, 금 팔, 붉은 손잡이 (쉬는 자세: 거의 곧게 섬)
        add(boxes, WheelStand.BRACKET_X0, WheelStand.BRACKET_Y0, -0.14, WheelStand.BRACKET_X1, WheelStand.BRACKET_Y1, 0.02, lacquer);
        double lx = WheelStand.LEVER_X, ly = WheelStand.LEVER_Y, lz = WheelStand.LEVER_Z, len = WheelStand.LEVER_LEN, kn = WheelStand.LEVER_KNOB;
        add(boxes, lx - 0.02, ly, lz - 0.02, lx + 0.02, ly + len - kn * 0.6, lz + 0.02, gold);
        add(boxes, lx - kn, ly + len - kn, lz - kn, lx + kn, ly + len + kn, lz + kn, 0xC8323C);
        // 받침대 앞쪽: 칩 받침과 최근 결과 판
        add(boxes, WheelStand.TRAY_X0, WheelStand.PLINTH_Y, WheelStand.TRAY_Z0, WheelStand.TRAY_X1, WheelStand.PLINTH_Y + 0.02, WheelStand.TRAY_Z1, 0x2A6E4A);
        add(boxes, WheelStand.HIST_X0, WheelStand.PLINTH_Y, WheelStand.HIST_Z0, WheelStand.HIST_X1, WheelStand.PLINTH_Y + 0.01, WheelStand.HIST_Z1, WheelStand.LACQUER_BLACK);
        // 복불복: 앞의 작은 베팅 테이블 (발판, 기둥, 검은 상판, 휠 색 펠트, 칩 받침)
        if (game.luck()) {
            double cz = (WheelStand.TABLE_Z0 + WheelStand.TABLE_Z1) / 2, tx = WheelStand.TABLE_X, ty = WheelStand.TABLE_Y;
            add(boxes, -0.24, 0, cz - 0.24, 0.24, 0.05, cz + 0.24, dark);
            add(boxes, -0.06, 0.05, cz - 0.06, 0.06, 0.78, cz + 0.06, lacquer);
            add(boxes, -tx, 0.78, WheelStand.TABLE_Z0, tx, ty + 0.016, WheelStand.TABLE_Z1, black);
            add(boxes, -tx + 0.03, ty + 0.016, WheelStand.TABLE_Z0 + 0.03, tx - 0.03, ty + 0.02, WheelStand.TABLE_Z1 - 0.03, lacquer);
            add(boxes, WheelStand.RACK_X0, ty + 0.02, WheelStand.RACK_Z0, WheelStand.RACK_X1, ty + 0.05, WheelStand.RACK_Z1, gold);
        }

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
        write(img, "textures/item/" + name + ".png");
        System.out.println(name + " item model: " + boxes.size() + " elements, " + slots.size() + " colors");
        return "{\n \"parent\": \"minecraft:block/block\",\n \"textures\": {\n  \"t\": \"newyearcountdown:item/" + name + "\",\n"
                + "  \"face\": \"newyearcountdown:item/" + name + "_face\",\n"
                + "  \"particle\": \"" + particle + "\"\n },\n"
                + " \"display\": {\n  \"gui\": {\"rotation\": [18, -28, 0], \"translation\": [0, 0, 0], \"scale\": [0.62, 0.62, 0.62]}\n },\n"
                + " \"elements\": [\n" + el + "\n ]\n}\n";
    }
}
