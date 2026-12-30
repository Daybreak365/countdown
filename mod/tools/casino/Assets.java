import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.RouletteRules;
import dev.newyear.countdown.casino.RouletteSpin;
import dev.newyear.countdown.casino.RouletteTable;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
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
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * 카지노(룰렛) 에셋 생성기. 베팅판·휠 배치는 게임 코드(RouletteRules·RouletteTable)를 그대로 읽어 그리므로,
 * 펠트에 인쇄된 칸과 실제로 누르는 칸이 늘 맞는다. 배치를 바꾸면 다시 돌린다 (mod 폴더에서, 먼저 컴파일):
 *
 *     java -cp "build/classes/java/main;<Minecraft 클래스>" tools/casino/Assets.java
 *
 * 만드는 것:
 *   textures/entity/casino/roulette_felt.png   베팅판 펠트 (206 x 72, 1px = 1/32 블록. 아틀라스 밖이라 크기 제약 없음)
 *   textures/entity/casino/roulette_rotor.png  휠 회전판 윗면 (256 x 256, 칸 색과 숫자, 바깥은 투명)
 *   textures/item/chip_*.png                    칩 5종과 자정의 회중시계 아이템 그림 (16 x 16 픽셀아트)
 *   textures/item/roulette_table*.png           테이블 아이템 모델용 팔레트·펠트·휠 (16 배수 크기)
 *   textures/gui/sprites/container/slot/log.png 칩 교환소의 빈 원목 칸 그림 (바닐라 빈 칸 그림과 같은 회색 선)
 *   models/item/roulette_table.json, items/*.json, blockstates/roulette_table(_part).json, models/block/roulette_table.json
 */
public class Assets {
    static final Path ASSETS = Path.of("src/main/resources/assets/newyearcountdown");

    // 베팅판 색 (겨울 밤 펠트, 금 선 — 겨울 카지노 공통 CasinoStyle, 성탄 빨강, 깊은 검정, 전나무 초록, 금빛 테두리)
    static final int FELT = 0x1D4F73, FELT_DARK = 0x184563, FELT_LIGHT = 0x2A6A94, LINE = 0xD9B860, RED = 0xC62F3A, BLACK = 0x1B1E28,
            GREEN = 0x2E8B57, GOLD = 0xE8C46A, TEXT = 0xF3F7FC;

    /** 인자 chips 를 주면 칩 아이템 그림·모델만 만든다 (Minecraft 클래스가 필요 없다). */
    public static void main(String[] args) throws Exception {
        chips();
        if (args.length > 0 && args[0].equals("chips")) return;
        BufferedImage felt = felt();
        write(felt, "textures/entity/casino/roulette_felt.png");
        BufferedImage rotor = rotor(256);
        write(rotor, "textures/entity/casino/roulette_rotor.png");
        write(scale(felt, 224, 80), "textures/item/roulette_table_felt.png");
        write(scale(rotor, 64, 64), "textures/item/roulette_table_rotor.png");
        write(slotLog(), "textures/gui/sprites/container/slot/log.png");
        text("models/item/roulette_table.json", tableModel());
        text("items/roulette_table.json", "{\n \"model\": {\n  \"type\": \"minecraft:model\",\n  \"model\": \"newyearcountdown:item/roulette_table\"\n }\n}\n");
        text("models/block/roulette_table.json", "{ \"textures\": { \"particle\": \"minecraft:block/spruce_planks\" } }\n");
        String state = "{ \"variants\": { \"\": { \"model\": \"newyearcountdown:block/roulette_table\" } } }\n";
        text("blockstates/roulette_table.json", state);
        text("blockstates/roulette_table_part.json", state);
        System.out.println("roulette: " + RouletteRules.SPOTS.size() + " bet spots, " + RouletteTable.PARTS.size() + " parts, "
                + RouletteTable.partCells().size() + " part cells");
    }

    static void chips() throws Exception {
        for (int t = 0; t < CasinoChips.TIERS; t++) {
            write(chip(t), "textures/item/chip_" + CasinoChips.IDS[t] + ".png");
            text("items/chip_" + CasinoChips.IDS[t] + ".json",
                    "{\n \"model\": {\n  \"type\": \"minecraft:model\",\n  \"model\": \"newyearcountdown:item/chip_" + CasinoChips.IDS[t] + "\"\n }\n}\n");
            text("models/item/chip_" + CasinoChips.IDS[t] + ".json",
                    "{\n \"parent\": \"minecraft:item/generated\",\n \"textures\": {\n  \"layer0\": \"newyearcountdown:item/chip_" + CasinoChips.IDS[t] + "\"\n }\n}\n");
        }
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

    // ------------------------------------------------------------------ 3x5 픽셀 글꼴

    static final Map<Character, String[]> GLYPHS = new LinkedHashMap<>();

    static {
        GLYPHS.put('0', new String[]{"###", "#.#", "#.#", "#.#", "###"});
        GLYPHS.put('1', new String[]{".#", "##", ".#", ".#", ".#"});
        GLYPHS.put('2', new String[]{"###", "..#", "###", "#..", "###"});
        GLYPHS.put('3', new String[]{"###", "..#", "###", "..#", "###"});
        GLYPHS.put('4', new String[]{"#.#", "#.#", "###", "..#", "..#"});
        GLYPHS.put('5', new String[]{"###", "#..", "###", "..#", "###"});
        GLYPHS.put('6', new String[]{"###", "#..", "###", "#.#", "###"});
        GLYPHS.put('7', new String[]{"###", "..#", "..#", "..#", "..#"});
        GLYPHS.put('8', new String[]{"###", "#.#", "###", "#.#", "###"});
        GLYPHS.put('9', new String[]{"###", "#.#", "###", "..#", "###"});
        GLYPHS.put('-', new String[]{"..", "..", "##", "..", ".."});
        GLYPHS.put(':', new String[]{".", "#", ".", "#", "."});
        GLYPHS.put('E', new String[]{"###", "#..", "##.", "#..", "###"});
        GLYPHS.put('V', new String[]{"#.#", "#.#", "#.#", "#.#", ".#."});
        GLYPHS.put('N', new String[]{"#..#", "##.#", "#.##", "#..#", "#..#"});
        GLYPHS.put('O', new String[]{"###", "#.#", "#.#", "#.#", "###"});
        GLYPHS.put('D', new String[]{"##.", "#.#", "#.#", "#.#", "##."});
    }

    static int textWidth(String s) {
        int w = 0;
        for (char c : s.toCharArray()) w += GLYPHS.get(c)[0].length() + 1;
        return Math.max(0, w - 1);
    }

    /** 글자를 (cx, cy) 가운데에 찍는다. */
    static void pixelText(BufferedImage img, String s, double cx, double cy, int rgb) {
        int x = (int) Math.round(cx - textWidth(s) / 2.0), y = (int) Math.round(cy - 2.5);
        for (char c : s.toCharArray()) {
            String[] g = GLYPHS.get(c);
            for (int r = 0; r < 5; r++)
                for (int k = 0; k < g[r].length(); k++)
                    if (g[r].charAt(k) == '#') set(img, x + k, y + r, rgb);
            x += g[0].length() + 1;
        }
    }

    static void set(BufferedImage img, int x, int y, int rgb) {
        if (x >= 0 && y >= 0 && x < img.getWidth() && y < img.getHeight()) img.setRGB(x, y, 0xFF000000 | rgb);
    }

    static void fill(BufferedImage img, int x0, int y0, int x1, int y1, int rgb) {
        for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) set(img, x, y, rgb);
    }

    static int mix(int a, int b, double k) {
        int r = (int) Math.round(((a >> 16) & 255) * (1 - k) + ((b >> 16) & 255) * k);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - k) + ((b >> 8) & 255) * k);
        int bl = (int) Math.round((a & 255) * (1 - k) + (b & 255) * k);
        return (r << 16) | (g << 8) | bl;
    }

    static int shade(int rgb, double k) {
        int r = (int) Math.min(255, Math.round(((rgb >> 16) & 255) * k));
        int g = (int) Math.min(255, Math.round(((rgb >> 8) & 255) * k));
        int b = (int) Math.min(255, Math.round((rgb & 255) * k));
        return (r << 16) | (g << 8) | b;
    }

    // ------------------------------------------------------------------ 펠트

    static final String[] FLAKE = {"...#...", ".#.#.#.", "..###..", "#######", "..###..", ".#.#.#.", "...#..."};

    static BufferedImage felt() {
        int w = RouletteTable.FELT_W, h = RouletteTable.FELT_H;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Random rnd = new Random(2027);
        // 펠트 결: 픽셀마다 밝기가 조금씩 다르고, 드문드문 눈 결정
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                double k = 0.94 + rnd.nextDouble() * 0.1;
                int c = shade(FELT, k);
                if (rnd.nextDouble() < 0.012) c = FELT_LIGHT;
                set(img, x, y, c);
            }
        }
        // 가장자리 안쪽 그늘 (난간 아래)
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int d = Math.min(Math.min(x, w - 1 - x), Math.min(y, h - 1 - y));
                if (d < 2) set(img, x, y, mix(img.getRGB(x, y) & 0xFFFFFF, FELT_DARK, d == 0 ? 0.7 : 0.35));
            }
        }
        // 휠 둘레의 네 귀퉁이 눈송이
        double wx = 31.5, wz = 36;
        for (double[] c : new double[][]{{8, 8}, {8, 64}, {55, 8}, {55, 64}}) flake(img, (int) c[0], (int) c[1], FELT_LIGHT);
        // 베팅판
        int ox = RouletteTable.LAYOUT_PX, oy = RouletteTable.LAYOUT_PZ;
        int gu0 = ox + RouletteRules.GRID_U0, gu1 = ox + RouletteRules.GRID_U1, gv1 = oy + RouletteRules.GRID_V1;
        // 0 칸 (휠 쪽은 뾰족한 머리 모양)
        fill(img, ox + 2, oy, gu0, gv1, GREEN);
        for (int y = oy; y < gv1; y++) {
            int dy = Math.min(y - oy, gv1 - 1 - y);
            if (dy < 6) fill(img, ox + 2 + Math.max(0, 0), y, ox + 2 + (6 - dy), y + 1, FELT);
        }
        pixelText(img, "0", ox + (RouletteRules.ZERO_W + 2) / 2.0, oy + RouletteRules.GRID_V1 / 2.0, TEXT);
        // 숫자 칸
        for (int n = 1; n <= 36; n++) {
            int[] r = RouletteRules.cellRect(n);
            fill(img, ox + r[0], oy + r[1], ox + r[2], oy + r[3], RouletteRules.isRed(n) ? RED : BLACK);
            pixelText(img, Integer.toString(n), ox + (r[0] + r[2]) / 2.0 + 0.5, oy + (r[1] + r[3]) / 2.0, TEXT);
        }
        // 줄 베팅 2:1
        for (int r = 0; r < 3; r++) {
            int v0 = oy + r * RouletteRules.CH;
            pixelText(img, "2:1", gu1 + RouletteRules.COL_W / 2.0 + 0.5, v0 + RouletteRules.CH / 2.0, TEXT);
        }
        // 다즌
        String[] doz = {"1-12", "13-24", "25-36"};
        for (int d = 0; d < 3; d++) {
            int u0 = gu0 + d * 4 * RouletteRules.CW;
            pixelText(img, doz[d], u0 + 2 * RouletteRules.CW + 0.5, gv1 + RouletteRules.DOZ_H / 2.0, TEXT);
        }
        // 짝수배: 1-18, EVEN, 빨강 마름모, 검정 마름모, ODD, 19-36
        int ev0 = oy + RouletteRules.DOZ_V1;
        String[] even = {"1-18", "EVEN", null, null, "ODD", "19-36"};
        for (int k = 0; k < 6; k++) {
            double cx = gu0 + (2 * k + 1) * RouletteRules.CW + 0.5, cy = ev0 + RouletteRules.EVEN_H / 2.0;
            if (even[k] != null) pixelText(img, even[k], cx, cy, TEXT);
            else diamond(img, (int) Math.floor(cx), (int) Math.floor(cy), k == 2 ? RED : BLACK);
        }
        // 칸 선 (눈빛)
        int lw = RouletteRules.LAYOUT_W, lh = RouletteRules.LAYOUT_H;
        for (int i = 0; i <= 12; i++) vline(img, gu0 + i * RouletteRules.CW, oy, gv1 + 1, LINE);
        for (int r = 0; r <= 3; r++) hline(img, gu0, gu1 + RouletteRules.COL_W, oy + r * RouletteRules.CH, LINE);
        vline(img, gu1 + RouletteRules.COL_W, oy, gv1 + 1, LINE);
        for (int d = 0; d <= 3; d++) vline(img, gu0 + d * 4 * RouletteRules.CW, gv1, oy + lh, LINE);
        for (int k = 1; k < 6; k++) vline(img, gu0 + 2 * k * RouletteRules.CW, ev0, oy + lh, LINE);
        hline(img, gu0, gu1 + 1, ev0, LINE);
        hline(img, gu0, gu1 + 1, oy + lh, LINE);
        // 0 칸 테두리 (뾰족한 머리 따라)
        for (int y = oy; y < gv1; y++) {
            int dy = Math.min(y - oy, gv1 - 1 - y);
            set(img, ox + 2 + Math.max(0, 6 - dy), y, LINE);
        }
        hline(img, ox + 8, gu0, oy, LINE);
        hline(img, ox + 8, gu0, gv1, LINE);
        // 바깥 금빛 테두리 한 줄
        hline(img, gu0, gu1 + RouletteRules.COL_W + 2, oy - 1, GOLD);
        vline(img, gu1 + RouletteRules.COL_W + 1, oy - 1, gv1 + 2, GOLD);
        hline(img, gu1 + 1, gu1 + RouletteRules.COL_W + 2, gv1 + 1, GOLD);
        vline(img, gu1 + 1, gv1 + 1, oy + lh + 2, GOLD);
        hline(img, gu0 - 1, gu1 + 2, oy + lh + 1, GOLD);
        vline(img, gu0 - 1, gv1, oy + lh + 2, GOLD);
        // 판 오른쪽 아래 여백의 작은 눈송이 하나
        flake(img, ox + lw - 6, oy + lh - 9, FELT_LIGHT);
        return img;
    }

    static void hline(BufferedImage img, int x0, int x1, int y, int rgb) {
        for (int x = x0; x < x1; x++) set(img, x, y, rgb);
    }

    static void vline(BufferedImage img, int x, int y0, int y1, int rgb) {
        for (int y = y0; y < y1; y++) set(img, x, y, rgb);
    }

    static void flake(BufferedImage img, int cx, int cy, int rgb) {
        for (int r = 0; r < 7; r++)
            for (int c = 0; c < 7; c++)
                if (FLAKE[r].charAt(c) == '#') set(img, cx - 3 + c, cy - 3 + r, r == 3 && c == 3 ? 0xBFE6FF : rgb);
    }

    static void diamond(BufferedImage img, int cx, int cy, int rgb) {
        for (int dy = -3; dy <= 3; dy++) {
            int half = 5 - Math.abs(dy) * 5 / 3;
            for (int dx = -half; dx <= half; dx++) {
                boolean edge = Math.abs(dx) == half || Math.abs(dy) == 3;
                set(img, cx + dx, cy + dy, edge ? TEXT : rgb);
            }
        }
    }

    // ------------------------------------------------------------------ 휠 회전판

    static BufferedImage rotor(int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        double c = size / 2.0, R = size / 2.0;
        double rNum = R * RouletteTable.R_NUM_IN / RouletteTable.R_ROTOR, rPocket = R * RouletteTable.R_POCKET_IN / RouletteTable.R_ROTOR;
        int pockets = RouletteRules.POCKETS;
        double seg = Math.PI * 2 / pockets;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double dx = x + 0.5 - c, dy = c - (y + 0.5);
                double r = Math.hypot(dx, dy);
                if (r > R) continue;
                double a = Math.atan2(dy, dx);
                if (a < 0) a += Math.PI * 2;
                int idx = (int) Math.floor((a + seg / 2) / seg) % pockets;
                int n = RouletteRules.WHEEL[idx];
                int base = n == 0 ? GREEN : RouletteRules.isRed(n) ? RED : BLACK;
                double off = Math.abs(((a + seg / 2) % seg) - seg / 2) / (seg / 2);   // 칸 가운데 0 ~ 경계 1
                int col;
                if (r > R - 2.2) col = GOLD;                                           // 바깥 금테
                else if (r >= rNum) col = off > 0.93 ? GOLD : shade(base, 1.0 + 0.08 * (1 - off));
                else if (r >= rPocket) col = shade(base, 0.62 + 0.25 * (r - rPocket) / (rNum - rPocket));   // 움푹한 칸
                else col = 0x5A3A26;
                img.setRGB(x, y, 0xFF000000 | col);
            }
        }
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setFont(new Font("Arial", Font.BOLD, (int) Math.round(size * 0.058)));
        g.setColor(new Color(TEXT));
        double rText = (rNum + R - 2) / 2;
        for (int i = 0; i < pockets; i++) {
            double a = RouletteSpin.pocketAngle(i);
            String s = Integer.toString(RouletteRules.WHEEL[i]);
            AffineTransform keep = g.getTransform();
            g.translate(c + Math.cos(a) * rText, c - Math.sin(a) * rText);
            g.rotate(Math.PI / 2 - a);   // 글자 위쪽이 바깥을 향하게
            int tw = g.getFontMetrics().stringWidth(s);
            g.drawString(s, -tw / 2f, g.getFontMetrics().getAscent() / 2f - 1);
            g.setTransform(keep);
        }
        g.setStroke(new BasicStroke(1.2f));
        g.setColor(new Color(0xC9D3DD));
        g.dispose();
        return img;
    }

    // ------------------------------------------------------------------ 칩 아이템 (16x16)

    /** 가운데 문양 (5x5): 나무 = 나이테, 철·금 = 주괴, 다이아 = 보석, 네더라이트 = 금테 주괴. o 는 진한 색, + 는 밝은 색. */
    static final String[][] EMBLEM = {
            {".ooo.", "o+++o", "o+o+o", "o+++o", ".ooo."},
            {".....", ".+++.", "+ooo+", "ooooo", "....."},
            {".....", ".+++.", "+ooo+", "ooooo", "....."},
            {"..+..", ".+o+.", "+ooo+", ".+o+.", "..+.."},
            {".....", ".+++.", "+ooo+", "ooooo", "....."},
    };
    static final int[][] EMBLEM_COL = {
            {0x6B4A2B, 0xD8B27A}, {0x8E98A3, 0xFFFFFF}, {0xC9971E, 0xFFF3A8}, {0x1F8E8A, 0xD6FFFC}, {0x2B2528, 0xE8C46A}
    };

    /** 옆으로 누운 통나무 윤곽 (나이테가 보이는 둥근 끝 + 결이 두 줄 난 몸통). 바닐라 빈 칸 그림처럼 #555555 한 색. */
    static BufferedImage slotLog() {
        String[] rows = {
                "................",
                "................",
                "................",
                "................",
                "...###########..",
                "..#....#......#.",
                ".#..##..#.###.#.",
                ".#.#..#.#.....#.",
                ".#.#..#.#.....#.",
                ".#..##..#.###.#.",
                "..#....#......#.",
                "...###########..",
                "................",
                "................",
                "................",
                "................"};
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++)
            for (int x = 0; x < 16; x++)
                if (rows[y].charAt(x) == '#') img.setRGB(x, y, 0xFF555555);
        return img;
    }

    /** 자정의 회중시계: 금 뚜껑 테, 상아 문자판, 열두 시에 겹친 남색 바늘, 위쪽 고리. */
    static final String[] WATCH = {
            "......kkk.......",
            ".....kh.gk......",
            "......kgk.......",
            "....kkkgkkk.....",
            "...khhhgggdk....",
            "..khhsinisgdk...",
            ".khhiiiniiigdk..",
            ".khsiiinniisdk..",
            ".khiiiinniiidk..",
            ".kgtiiinniitdk..",
            ".kgiiiiiiiiidk..",
            ".kgsiiiiiiisdk..",
            ".kggiiiiiiigdk..",
            "..kggsitisgdk...",
            "...kgggddddk....",
            "....kkkkkkk....."};

    static BufferedImage watch() {
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            int c = switch (WATCH[y].charAt(x)) {
                case 'k' -> 0x5C3F14;
                case 'g' -> 0xE8B93C;
                case 'h' -> 0xFFEFA6;
                case 'd' -> 0xB07F1E;
                case 'i' -> CasinoChips.INLAY[CasinoChips.WATCH];
                case 's' -> 0xD9CDB0;
                case 'n' -> CasinoChips.BODY[CasinoChips.WATCH];
                case 't' -> 0xC08A2A;
                default -> -1;
            };
            if (c >= 0) set(img, x, y, c);
        }
        return img;
    }

    static BufferedImage chip(int t) {
        if (t == CasinoChips.WATCH) return watch();
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        int body = CasinoChips.BODY[t], spot = CasinoChips.SPOT[t], inlay = CasinoChips.INLAY[t], dark = CasinoChips.SHADE[t];
        double cx = 7.5, cy = 7.0;
        // 두께: 아래로 한 칸 어두운 옆면
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double r = Math.hypot(x - cx, y - (cy + 1.2));
                if (r <= 7.0) set(img, x, y, shade(dark, 0.75));
            }
        }
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                double dx = x - cx, dy = y - cy, r = Math.hypot(dx, dy);
                if (r > 7.0) continue;
                double a = Math.atan2(dy, dx);
                int col;
                if (r > 6.1) col = shade(dark, 0.85);                                   // 테두리 선
                else if (r > 4.4) {
                    int segIdx = (int) Math.floor((a + Math.PI) / (Math.PI / 4) + 0.5) % 8;   // 테두리 무늬 8칸
                    col = segIdx % 2 == 0 ? spot : body;
                } else if (r > 3.6) col = mix(body, spot, 0.35);                         // 안쪽 고리
                else col = inlay;
                // 왼쪽 위 빛, 오른쪽 아래 그늘
                double light = -(dx + dy) / 14.0;
                col = shade(col, 1.0 + 0.16 * light);
                set(img, x, y, col);
            }
        }
        String[] em = EMBLEM[t];
        for (int r = 0; r < 5; r++) {
            for (int k = 0; k < 5; k++) {
                char ch = em[r].charAt(k);
                if (ch == 'o') set(img, 5 + k, 5 + r - (t == 1 || t == 2 || t == 4 ? 0 : 0), EMBLEM_COL[t][0]);
                else if (ch == '+') set(img, 5 + k, 5 + r, EMBLEM_COL[t][1]);
            }
        }
        // 반짝임 한 점
        set(img, 3, 3, mix(spot, 0xFFFFFF, 0.6));
        return img;
    }

    // ------------------------------------------------------------------ 테이블 아이템 모델

    static String tableModel() throws Exception {
        record Box(double[] b, int color, String upTex) {}
        List<Box> boxes = new ArrayList<>();
        for (RouletteTable.Part p : RouletteTable.PARTS) {
            double vol = (p.x1() - p.x0()) * (p.y1() - p.y0()) * (p.z1() - p.z0());
            double minSide = Math.min(p.x1() - p.x0(), Math.min(p.y1() - p.y0(), p.z1() - p.z0()));
            if (vol < 0.0004 && minSide < 0.03) continue;              // 아이콘에서 안 보이는 잔조각(눈송이 픽셀·고드름 끝)은 뺀다
            if (p.translucent()) continue;
            boxes.add(new Box(new double[]{p.x0(), p.y0(), p.z0(), p.x1(), p.y1(), p.z1()}, p.color() & 0xFFFFFF, null));
        }
        // 펠트 (윗면에 베팅판 그림) 와 휠 회전판 (윗면에 칸 그림)
        boxes.add(new Box(new double[]{RouletteTable.FX0, RouletteTable.TOP - 0.02, RouletteTable.FZ0, RouletteTable.FX1, RouletteTable.TOP, RouletteTable.FZ1}, RouletteTable.FELT & 0xFFFFFF, "felt"));
        double r = RouletteTable.R_ROTOR;
        boxes.add(new Box(new double[]{RouletteTable.WX - r, RouletteTable.Y_ROTOR - 0.01, -r, RouletteTable.WX + r, RouletteTable.Y_ROTOR, r}, 0x5A3A26, "rotor"));
        boxes.add(new Box(new double[]{RouletteTable.WX - 0.12, RouletteTable.Y_ROTOR, -0.12, RouletteTable.WX + 0.12, RouletteTable.Y_ROTOR + 0.1, 0.12}, 0x6A4528, null));
        boxes.add(new Box(new double[]{RouletteTable.WX - 0.025, RouletteTable.Y_ROTOR + 0.1, -0.025, RouletteTable.WX + 0.025, RouletteTable.Y_ROTOR + 0.26, 0.025}, 0xC9A04A, null));
        boxes.add(new Box(new double[]{RouletteTable.WX - 0.15, RouletteTable.Y_ROTOR + 0.2, -0.012, RouletteTable.WX + 0.15, RouletteTable.Y_ROTOR + 0.224, 0.012}, 0xC9A04A, null));
        boxes.add(new Box(new double[]{RouletteTable.WX - 0.012, RouletteTable.Y_ROTOR + 0.2, -0.15, RouletteTable.WX + 0.012, RouletteTable.Y_ROTOR + 0.224, 0.15}, 0xC9A04A, null));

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
                if (a == 4 && b.upTex != null) el.append("\"texture\":\"#").append(b.upTex).append("\",\"uv\":[0,0,16,16]}");
                else el.append("\"texture\":\"#t\",\"uv\":").append(uv).append("}");
            }
            el.append("}}");
        }
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 256; i++) img.setRGB(i % 16, i / 16, 0xFF000000);
        for (Map.Entry<Integer, Integer> e : slots.entrySet()) img.setRGB(e.getValue() % 16, e.getValue() / 16, 0xFF000000 | e.getKey());
        write(img, "textures/item/roulette_table.png");
        System.out.println("item model: " + boxes.size() + " elements, " + slots.size() + " colors");
        return "{\n \"parent\": \"minecraft:block/block\",\n \"textures\": {\n  \"t\": \"newyearcountdown:item/roulette_table\",\n"
                + "  \"felt\": \"newyearcountdown:item/roulette_table_felt\",\n  \"rotor\": \"newyearcountdown:item/roulette_table_rotor\",\n"
                + "  \"particle\": \"minecraft:block/spruce_planks\"\n },\n"
                + " \"elements\": [\n" + el + "\n ]\n}\n";
    }
}
