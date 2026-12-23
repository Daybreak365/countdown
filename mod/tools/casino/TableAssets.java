import dev.newyear.countdown.casino.BaccaratRules;
import dev.newyear.countdown.casino.BaccaratTable;
import dev.newyear.countdown.casino.BlackjackTable;
import dev.newyear.countdown.casino.CasinoStyle;
import dev.newyear.countdown.casino.ChinchiroTable;
import dev.newyear.countdown.casino.CrapsRules;
import dev.newyear.countdown.casino.CrapsTable;
import dev.newyear.countdown.casino.CrashTable;
import dev.newyear.countdown.casino.FarkleTable;
import dev.newyear.countdown.casino.DartsRules;
import dev.newyear.countdown.casino.DartsTable;
import dev.newyear.countdown.casino.PinballSim;
import dev.newyear.countdown.casino.PinballTable;
import dev.newyear.countdown.casino.PokerTable;
import dev.newyear.countdown.casino.PoolTable;
import dev.newyear.countdown.casino.RouletteTable;
import dev.newyear.countdown.casino.SicboRules;
import dev.newyear.countdown.casino.SeotdaRules;
import dev.newyear.countdown.casino.SeotdaTable;
import dev.newyear.countdown.casino.SicboTable;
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
 * TableKind 테이블(바카라·다이사이·크랩스·친치로) 에셋 생성기 (모드 클래스와 마인크래프트를 클래스패스에 두고 실행):
 *   textures/entity/casino/baccarat_felt.png     반달 펠트 (1px = 1/64 블록): 다 함께 거는 칸 다섯(파랑·빨강·초록)과 두 손의 카드 자리
 *   textures/entity/casino/baccarat_road.png     전적판의 표시 셋: 동그라미 · 빗금 · 점 (흰색, 렌더러가 물들인다)
 *   textures/entity/casino/chinchiro_felt.png    둥근 다다미: 반 장짜리 돗자리를 엇갈려 깔고, 사발 밑에 붉은 방석, 자리마다 칩·주사위 자리
 *   textures/entity/casino/sicbo_felt.png, craps_felt.png   칸이 가득한 펠트 (1px = 1/128 블록): 숫자·배수·주사위 눈까지 그린다 (말은 렌더러가 쓴다)
 *   textures/entity/casino/pinball_field.png     핀볼 놀이판의 그림: 밤하늘과 불꽃, 눈 덮인 산과 항구, 길의 화살표
 *   포켓볼·다트·볼링은 아이템 모델만 (공과 다트판 그림은 pool_darts.py)
 *   textures/item/<id>(_top, _board).png, models/item, items, models/block, blockstates(+ _part)
 * 주사위 그림은 FarkleAssets, 카드 그림은 cards.py 가 만든다.
 */
public class TableAssets {
    static final Path ASSETS = Path.of("src/main/resources/assets/newyearcountdown");
    static final int GOLD = 0xE8C46A, GOLD_DIM = 0xB8913A;

    public static void main(String[] args) throws Exception {
        BufferedImage baccarat = baccaratFelt(), chinchiro = chinchiroFelt();
        write(baccarat, "textures/entity/casino/baccarat_felt.png");
        write(scale(baccarat, 96, 40), "textures/item/baccarat_table_top.png");
        write(road(), "textures/entity/casino/baccarat_road.png");
        write(scale(board(), 96, 48), "textures/item/baccarat_table_board.png");   // 밉맵 단계를 깎지 않게 16 의 배수로
        write(chinchiro, "textures/entity/casino/chinchiro_felt.png");
        write(scale(chinchiro, 64, 64), "textures/item/chinchiro_table_top.png");
        write(ImageIO.read(ASSETS.resolve("textures/entity/casino/dice.png").toFile()), "textures/item/chinchiro_table_dice.png");
        model("baccarat_table", baccaratBoxes(), "top", "board");
        model("chinchiro_table", chinchiroBoxes(), "top", "dice");
        BufferedImage sicbo = sicboFelt(), craps = crapsFelt();
        write(sicbo, "textures/entity/casino/sicbo_felt.png");
        write(scale(scale(sicbo, 192, 80), 96, 40), "textures/item/sicbo_table_top.png");
        write(scale(diceBoard(3, 0), 96, 48), "textures/item/sicbo_table_board.png");
        write(craps, "textures/entity/casino/craps_felt.png");
        write(scale(scale(craps, 192, 80), 96, 40), "textures/item/craps_table_top.png");
        write(scale(diceBoard(2, 1), 96, 48), "textures/item/craps_table_board.png");
        write(ImageIO.read(ASSETS.resolve("textures/entity/casino/dice.png").toFile()), "textures/item/craps_table_dice.png");
        model("sicbo_table", sicboBoxes(), "top", "board");
        model("craps_table", crapsBoxes(), "top", "board", "dice");
        model("crash_dome", crashBoxes());
        write(pinballField(), "textures/entity/casino/pinball_field.png");
        write(scale(pinballField(), 64, 128), "textures/item/pinball_machine_field.png");
        model("pinball_machine", pinballBoxes(), "field");
        BufferedImage seotda = seotdaFelt();
        write(seotda, "textures/entity/casino/seotda_felt.png");
        write(scale(seotda, 64, 64), "textures/item/seotda_table_top.png");
        model("seotda_table", seotdaBoxes(), "top", "cards");   // 화투 그림은 hwatu.py 가 만든다
        model("pool_table", poolBoxes());
        write(scale(ImageIO.read(ASSETS.resolve("textures/entity/casino/dart_board.png").toFile()), 128, 128), "textures/item/dart_machine_dartboard.png");   // 다트판 그림은 pool_darts.py 가 만든다
        model("dart_machine", dartsBoxes(), "dartboard");
        model("bowling_lane", bowlBoxes());
        System.out.println("felt " + baccarat.getWidth() + "x" + baccarat.getHeight() + " / " + chinchiro.getWidth() + "x" + chinchiro.getHeight()
                + ", parts " + BaccaratTable.PARTS.size() + " / " + ChinchiroTable.PARTS.size()
                + ", cells " + BaccaratTable.SHAPE.partCells().size() + " / " + ChinchiroTable.SHAPE.partCells().size());
    }

    // ------------------------------------------------------------------ 바카라 펠트

    static BufferedImage baccaratFelt() {
        int w = BlackjackTable.FELT_W, h = BlackjackTable.FELT_H, ppb = BlackjackTable.FELT_PPB;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Random rng = new Random(2031);
        double px = 1.0 / ppb, margin = 2 * px;
        int felt = BaccaratTable.FELT & 0xFFFFFF;
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) {
            double x = BlackjackTable.FX0 + (i + 0.5) / ppb, z = BlackjackTable.FZ0 + (j + 0.5) / ppb;
            if (!BlackjackTable.inD(x, z, BlackjackTable.A_IN + margin, BlackjackTable.B_IN + margin)) continue;
            int zone = BaccaratTable.zoneAt(x, z);
            int c = shade(zone < 0 ? felt : BaccaratTable.ZONE_COLOR[zone] & 0xFFFFFF, 1 + (rng.nextDouble() - 0.5) * 0.06);
            if (zone >= 0) {
                boolean edge = false, inner = false;
                for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    edge |= BaccaratTable.zoneAt(x + d[0] * px, z + d[1] * px) != zone;
                    inner |= BaccaratTable.zoneAt(x + d[0] * 4 * px, z + d[1] * 4 * px) != zone && BaccaratTable.zoneAt(x + d[0] * 3 * px, z + d[1] * 3 * px) == zone;
                }
                if (edge) c = GOLD;
                else if (inner && zone < BaccaratRules.TIE) c = shade(BaccaratTable.ZONE_COLOR[zone] & 0xFFFFFF, 1.5);
            } else {
                double u = x / (BlackjackTable.A_IN - 0.05), v = (z - BaccaratTable.ZB) / (BlackjackTable.B_IN - 0.05), e = Math.sqrt(u * u + v * v);
                if (Math.abs(e - 1) < 0.85 * px / 1.9) c = GOLD_DIM;
            }
            // 두 손의 카드 자리: 손마다 색 있는 테 하나와 카드 세 장의 옅은 자리
            for (int s = 0; s < 2; s++) {
                double cx = (s == 0 ? -1 : 1) * (BaccaratTable.HAND_X0 + BaccaratTable.HAND_X1) / 2, dx = Math.abs(x - cx), dz = Math.abs(z - BaccaratTable.CARD_Z);
                double hw = (BaccaratTable.HAND_X1 - BaccaratTable.HAND_X0) / 2, hh = (BaccaratTable.HAND_Z1 - BaccaratTable.HAND_Z0) / 2;
                if (dx < hw && dz < hh) c = shade(felt, 0.78 + (rng.nextDouble() - 0.5) * 0.05);
                for (int k = 0; k < 3; k++) {
                    double[] p = BaccaratTable.cardPos(s, k);
                    double a = (k == 2 ? BaccaratTable.CARD_H : BaccaratTable.CARD_W) / 2 + 0.004, b = (k == 2 ? BaccaratTable.CARD_W : BaccaratTable.CARD_H) / 2 + 0.004;
                    double ex = Math.abs(x - p[0]), ez = Math.abs(z - p[1]);
                    if (Math.abs(ex - a) < 0.55 * px && ez <= b || Math.abs(ez - b) < 0.55 * px && ex <= a) c = shade(felt, k == 2 ? 1.25 : 1.6);
                }
                if (Math.abs(dx - hw) < 0.8 * px && dz <= hh + 0.6 * px || Math.abs(dz - hh) < 0.8 * px && dx <= hw + 0.6 * px) c = shade(BaccaratTable.ZONE_COLOR[s] & 0xFFFFFF, 1.7);
            }
            img.setRGB(i, j, 0xFF000000 | c);
        }
        return img;
    }

    // ------------------------------------------------------------------ 다이사이·크랩스 펠트

    /** 5×7 숫자 (0 ~ 9), 곱하기, 점, 물결. */
    static final String[][] DIGIT = {
            {"01110", "10001", "10001", "10001", "10001", "10001", "01110"}, {"00100", "01100", "00100", "00100", "00100", "00100", "01110"},
            {"01110", "10001", "00001", "00110", "01000", "10000", "11111"}, {"01110", "10001", "00001", "00110", "00001", "10001", "01110"},
            {"00010", "00110", "01010", "10010", "11111", "00010", "00010"}, {"11111", "10000", "11110", "00001", "00001", "10001", "01110"},
            {"01110", "10000", "10000", "11110", "10001", "10001", "01110"}, {"11111", "00001", "00010", "00100", "00100", "01000", "01000"},
            {"01110", "10001", "10001", "01110", "10001", "10001", "01110"}, {"01110", "10001", "10001", "01111", "00001", "00001", "01110"},
            {"00000", "10001", "01010", "00100", "01010", "10001", "00000"}, {"0", "0", "0", "0", "0", "0", "1"}, {"00000", "00000", "01001", "10110", "00000", "00000", "00000"}};

    static String[] glyph(char c) {
        return DIGIT[c == '×' ? 10 : c == '.' ? 11 : c == '~' ? 12 : c - '0'];
    }

    /** 한 칸(1/ppb)짜리 점으로 그리는 펠트: 바탕 잡음, 칸, 숫자, 주사위 눈. */
    static final class Felt {
        final BufferedImage img;
        final double x0, z0;
        final int ppb;
        final Random rng;

        Felt(int w, int h, double x0, double z0, int ppb, int seed) {
            img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            this.x0 = x0;
            this.z0 = z0;
            this.ppb = ppb;
            rng = new Random(seed);
        }

        double x(int i) {
            return x0 + (i + 0.5) / ppb;
        }

        double z(int j) {
            return z0 + (j + 0.5) / ppb;
        }

        void set(int i, int j, int rgb) {
            if (i >= 0 && j >= 0 && i < img.getWidth() && j < img.getHeight()) img.setRGB(i, j, 0xFF000000 | rgb & 0xFFFFFF);
        }

        /** 천의 결: 블랙잭 펠트(1/64)와 같은 굵기로 두 점씩. */
        int grain(int rgb, int i, int j) {
            long h = (i / 2) * 73856093L ^ (j / 2) * 19349663L;
            h ^= h >>> 13;
            h *= 0x5bd1e995L;
            return shade(rgb, 1 + ((h >>> 8 & 255) / 255.0 - 0.5) * 0.07);
        }

        /** 가운데 (x, z), 점 하나가 k 칸인 글. */
        void text(String s, double x, double z, int k, int rgb) {
            int w = -1;
            for (char c : s.toCharArray()) w += glyph(c)[0].length() + 1;
            int i = (int) Math.round((x - x0) * ppb - w * k / 2.0), j = (int) Math.round((z - z0) * ppb - 7 * k / 2.0);
            for (char c : s.toCharArray()) {
                String[] g = glyph(c);
                for (int b = 0; b < 7; b++) for (int a = 0; a < g[b].length(); a++) if (g[b].charAt(a) == '1')
                    for (int q = 0; q < k * k; q++) set(i + a * k + q % k, j + b * k + q / k, rgb);
                i += (g[0].length() + 1) * k;
            }
        }

        /** 가운데 (x, z) 의 주사위 한 면: 7×7 점, 점 하나가 k 칸. */
        void die(double x, double z, int face, int k) {
            String[] pips = {"", "4", "26", "246", "0268", "02468", "023568"};
            int i = (int) Math.round((x - x0) * ppb - 3.5 * k), j = (int) Math.round((z - z0) * ppb - 3.5 * k);
            for (int b = 0; b < 7 * k; b++) for (int a = 0; a < 7 * k; a++) {
                boolean corner = (a == 0 || a == 7 * k - 1) && (b == 0 || b == 7 * k - 1);
                if (!corner) set(i + a, j + b, b == 7 * k - 1 ? 0xC9BFA8 : 0xF4ECD8);
            }
            for (char c : pips[face].toCharArray()) {
                int p = c - '0', a = 1 + p % 3 * 2, b = 1 + p / 3 * 2;
                for (int q = 0; q < k * k; q++) set(i + a * k + q % k, j + b * k + q / k, face == 1 ? 0xC0303A : 0x241A22);
            }
        }
    }

    interface Zones {
        int at(double x, double z);
    }

    /** 칸을 칠하고 금 테를 두른다 (안쪽에 옅은 테 하나 더). */
    static void zones(Felt f, int felt, Zones at, java.util.function.IntUnaryOperator color, java.util.function.BiPredicate<Double, Double> inside) {
        double px = 1.0 / f.ppb;
        for (int j = 0; j < f.img.getHeight(); j++) for (int i = 0; i < f.img.getWidth(); i++) {
            double x = f.x(i), z = f.z(j);
            if (!inside.test(x, z)) continue;
            int zone = at.at(x, z), c = f.grain(zone < 0 ? felt : color.applyAsInt(zone), i, j);
            if (zone >= 0) {
                double near = 9;
                for (int d = 1; d <= 6 && near == 9; d++) for (int[] v : new int[][]{{d, 0}, {-d, 0}, {0, d}, {0, -d}, {d, d}, {-d, d}, {d, -d}, {-d, -d}})
                    if (at.at(x + v[0] * px, z + v[1] * px) != zone) near = Math.min(near, d);
                if (near <= 1.5) c = GOLD;
                else if (near == 5) c = f.grain(shade(color.applyAsInt(zone), 1.35), i, j);
            }
            f.set(i, j, c);
        }
    }

    static final int CREAM = 0xF4EFE3;

    static BufferedImage sicboFelt() {
        Felt f = new Felt(SicboTable.FELT_W, SicboTable.FELT_H, BlackjackTable.FX0, BlackjackTable.FZ0, SicboTable.FELT_PPB, 2033);
        double px = 1.0 / f.ppb, margin = 4 * px;
        zones(f, SicboTable.FELT, SicboTable::zoneAt, SicboTable::color, (x, z) -> BlackjackTable.inD(x, z, BlackjackTable.A_IN + margin, BlackjackTable.B_IN + margin));
        for (int j = 0; j < f.img.getHeight(); j++) for (int i = 0; i < f.img.getWidth(); i++) {
            double x = f.x(i), z = f.z(j), u = x / (BlackjackTable.A_IN - 0.05), v = (z - SicboTable.ZB) / (BlackjackTable.B_IN - 0.05);
            if (z > SicboTable.ZB && Math.abs(Math.sqrt(u * u + v * v) - 1) < 0.9 * px / 1.9) f.set(i, j, GOLD_DIM);
            // 주사위 통의 자리
            double d = Math.hypot(x - SicboTable.CUP_X, z - SicboTable.CUP_Z);
            if (SicboTable.zoneAt(x, z) < 0 && Math.abs(d - SicboTable.CUP_R - 0.02) < 1.2 * px) f.set(i, j, GOLD);
        }
        for (int s = -1; s <= 1; s += 2) {
            f.text(s < 0 ? "4~10" : "11~17", s * 1.42 - 0.13, -0.045, 1, CREAM);
            f.text("×2", s * 1.42 + 0.16, -0.045, 1, GOLD);
        }
        for (int i = 0; i < 6; i++) {
            double[] r = SicboTable.rect(SicboRules.TRIPLE + i);
            double x = (r[0] + r[2]) / 2;
            for (int k = -1; k <= 1; k++) f.die(x + k * 0.0665, -0.25, i + 1, 1);
            f.text(SicboRules.mult(SicboRules.tenths(SicboRules.TRIPLE)), x, -0.18, 1, GOLD);
            r = SicboTable.rect(SicboRules.SINGLE + i);
            f.die(r[0] + 0.08, 0.755, i + 1, 2);
            f.text("×2~4", r[0] + 0.115, 0.855, 1, GOLD);
        }
        for (int i = 0; i < 14; i++) {
            double[] r = SicboTable.rect(SicboRules.TOTAL + i);
            double x = (r[0] + r[2]) / 2;
            f.text(Integer.toString(i + 4), x, 0.345, 2, CREAM);
            f.text(SicboRules.mult(SicboRules.tenths(SicboRules.TOTAL + i)), x, 0.45, 1, GOLD);
        }
        return f.img;
    }

    static BufferedImage crapsFelt() {
        Felt f = new Felt(CrapsTable.FELT_W, CrapsTable.FELT_H, CrapsTable.FX0, CrapsTable.FZ0, CrapsTable.FELT_PPB, 2034);
        double px = 1.0 / f.ppb;
        zones(f, CrapsTable.FELT, CrapsTable::zoneAt, CrapsTable::color, (x, z) -> true);
        // 던지는 곳: 짙은 매트에 점선 테
        for (int j = 0; j < f.img.getHeight(); j++) for (int i = 0; i < f.img.getWidth(); i++) {
            double x = f.x(i), z = f.z(j);
            if (x < CrapsTable.MAT_X0 || x > CrapsTable.MAT_X1 || z < CrapsTable.MAT_Z0 || z > CrapsTable.MAT_Z1) continue;
            double e = Math.min(Math.min(x - CrapsTable.MAT_X0, CrapsTable.MAT_X1 - x), Math.min(z - CrapsTable.MAT_Z0, CrapsTable.MAT_Z1 - z));
            boolean dash = e > 3 * px && e < 5 * px && (i + j) / 6 % 2 == 0;
            f.set(i, j, dash ? 0x9FB6DA : f.grain(CrapsTable.MAT, i, j));
        }
        for (int i = 0; i < 6; i++) {
            double[] r = CrapsTable.rect(CrapsRules.NUMBER + i);
            double x = (r[0] + r[2]) / 2;
            f.text(Integer.toString(CrapsRules.NUMBERS[i]), x + 0.075, -0.69, 3, GOLD);
            f.text(CrapsRules.mult(CrapsRules.NUMBER + i), x, -0.53, 2, CREAM);
        }
        int[] field = {2, 3, 4, 9, 10, 11, 12};
        for (int i = 0; i < field.length; i++) {
            double x = -0.80 + i * 0.35;
            boolean more = CrapsRules.field(field[i]) > 2;
            f.text(Integer.toString(field[i]), x, -0.068, 2, more ? GOLD : CREAM);
            f.text("×" + CrapsRules.field(field[i]), x, 0.026, 1, more ? GOLD : 0xB9D8C6);
        }
        return f.img;
    }

    /** 아이템 모델에 붙이는 전광판 그림: 글 대신 줄 하나와 주사위 줄. */
    static BufferedImage diceBoard(int dice, int row) throws Exception {
        BufferedImage img = new BufferedImage(192, 96, BufferedImage.TYPE_INT_ARGB), src = ImageIO.read(ASSETS.resolve("textures/entity/casino/dice.png").toFile());
        java.awt.Graphics2D g = img.createGraphics();
        g.setColor(new java.awt.Color(CasinoStyle.SCREEN & 0xFFFFFF));
        g.fillRect(0, 0, 192, 96);
        g.setColor(new java.awt.Color(GOLD));
        g.fillRect(8, 7, 66, 6);
        g.setColor(new java.awt.Color(0x27704E));
        g.fillRect(8, 80, 176, 11);
        int[][] v = {{1, 2, 4}, {3, 5, 6}, {2, 2, 2}, {6, 4, 3}, {1, 1, 5}, {5, 5, 4}, {2, 3, 4}, {6, 5, 1}};
        for (int i = 0; i < 8; i++) for (int k = 0; k < dice; k++) {
            int f = v[i][k] - 1, x = 10 + i * 22, y = (dice == 3 ? 19 : 29) + k * 20;
            g.drawImage(src, x, y, x + 18, y + 18, f * 16, row * 16, f * 16 + 16, row * 16 + 16, null);
        }
        g.dispose();
        return img;
    }

    /** 흰 표시 셋: 두께 있는 동그라미, 빗금, 점. */
    static BufferedImage road() {
        BufferedImage img = new BufferedImage(48, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
            double d = Math.hypot(x - 7.5, y - 7.5);
            if (d < 7.3 && d > 4.5) img.setRGB(x, y, 0xFFFFFFFF);
            if (Math.abs(x + y - 15) <= 1 && d < 9.5) img.setRGB(16 + x, y, 0xFFFFFFFF);
            if (d < 7.3) img.setRGB(32 + x, y, 0xFFFFFFFF);
        }
        return img;
    }

    /** 아이템 모델에 붙이는 전적판 그림: 글 대신 줄 하나와 큰길. */
    static BufferedImage board() {
        int cols = 14, rows = 6, cell = 6;
        BufferedImage img = new BufferedImage(cols * cell + 4, rows * cell + 10, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < img.getHeight(); y++) for (int x = 0; x < img.getWidth(); x++) img.setRGB(x, y, CasinoStyle.SCREEN);
        for (int x = 3; x < 30; x++) for (int y = 2; y < 5; y++) img.setRGB(x, y, 0xFF000000 | GOLD);
        int[] runs = {2, 1, 4, 1, 1, 3, 2, 6, 1, 2, 1, 3, 2};
        for (int c = 0; c < runs.length; c++) for (int r = 0; r < runs[c]; r++) for (int y = 0; y < 5; y++) for (int x = 0; x < 5; x++) {
            boolean rim = x == 0 || y == 0 || x == 4 || y == 4, corner = (x == 0 || x == 4) && (y == 0 || y == 4);
            if (rim && !corner) img.setRGB(3 + c * cell + x, 8 + r * cell + y, c % 2 == 0 ? 0xFFF0626C : 0xFF5B9BF0);
        }
        return img;
    }

    // ------------------------------------------------------------------ 친치로 다다미

    static BufferedImage chinchiroFelt() {
        int w = ChinchiroTable.FELT_PX, ppb = ChinchiroTable.FELT_PPB;
        BufferedImage img = new BufferedImage(w, w, BufferedImage.TYPE_INT_ARGB);
        Random rng = new Random(2032);
        double px = 1.0 / ppb, mat = 0.94;
        int straw = ChinchiroTable.FELT & 0xFFFFFF, border = ChinchiroTable.BORDER & 0xFFFFFF, cushion = 0x7E2432;
        double[] rows = new double[w];
        for (int i = 0; i < w; i++) rows[i] = (rng.nextDouble() - 0.5) * 0.10;
        for (int j = 0; j < w; j++) for (int i = 0; i < w; i++) {
            double x = ChinchiroTable.F0 + (i + 0.5) / ppb, z = ChinchiroTable.F0 + (j + 0.5) / ppb, r = Math.hypot(x, z);
            if (r > ChinchiroTable.R_IN + 2 * px) continue;
            // 반 장짜리 돗자리: 이웃끼리 결이 엇갈린다. 결은 두 줄마다 어두운 골, 여덟 줄마다 날실
            int mx = (int) Math.floor(x / mat + 0.5), mz = (int) Math.floor(z / mat + 0.5);
            boolean turned = (mx + mz & 1) != 0;
            int along = turned ? j : i, across = turned ? i : j;
            double k = 1 + rows[across] + (across % 2 == 0 ? 0.05 : -0.05) + (along % 8 == 0 ? -0.05 : 0) + (rng.nextDouble() - 0.5) * 0.05 + (turned ? 0.07 : -0.03);
            int c = shade(straw, k);
            double fx = Math.abs(x - mx * mat), fz = Math.abs(z - mz * mat), seam = mat / 2 - Math.max(fx, fz), heri = mat / 2 - (turned ? fx : fz);
            if (heri < 0.026) c = shade(border, 1 + (rng.nextDouble() - 0.5) * 0.1 + ((i + j) % 4 == 0 ? 0.3 : 0));
            else if (seam < 0.8 * px) c = shade(straw, 0.6);
            // 사발 밑 방석
            double q = ChinchiroTable.BOWL_R + 0.075;
            if (r < q) c = shade(cushion, 1 + (rng.nextDouble() - 0.5) * 0.06);
            if (Math.abs(r - q) < 0.9 * px || Math.abs(r - q + 0.03) < 0.55 * px) c = r > q - 0.015 ? GOLD : GOLD_DIM;
            if (Math.abs(r - ChinchiroTable.R_IN + 0.04) < 0.8 * px) c = GOLD_DIM;
            for (int s = 0; s < ChinchiroTable.ALL; s++) {
                double[] p = ChinchiroTable.toSeat(s, x, z);
                // 나온 눈을 놓는 옻칠 쟁반과 칩 자리
                double dx = Math.abs(p[0] - ChinchiroTable.SHOW_ALONG), dz = Math.abs(p[1] - ChinchiroTable.SHOW_OUT), hw = 1.5 * ChinchiroTable.SHOW_STEP + 0.012, hh = ChinchiroTable.SHOW_DIE / 2 + 0.018;
                if (dx < hw && dz < hh) c = shade(0x241A22, 1 + (rng.nextDouble() - 0.5) * 0.08);
                if (Math.abs(dx - hw) < 0.7 * px && dz <= hh + 0.5 * px || Math.abs(dz - hh) < 0.7 * px && dx <= hw + 0.5 * px) c = GOLD;
                double d = Math.hypot(p[0] - ChinchiroTable.STAKE_ALONG, p[1] - ChinchiroTable.STAKE_OUT);
                if (d < 0.088) c = shade(0x3A4130, 1 + (rng.nextDouble() - 0.5) * 0.06);
                if (Math.abs(d - 0.088) < 0.8 * px) c = GOLD;
            }
            img.setRGB(i, j, 0xFF000000 | c);
        }
        return img;
    }

    static int shade(int rgb, double k) {
        int r = (int) Math.max(0, Math.min(255, (rgb >> 16 & 255) * k));
        int g = (int) Math.max(0, Math.min(255, (rgb >> 8 & 255) * k));
        int b = (int) Math.max(0, Math.min(255, (rgb & 255) * k));
        return r << 16 | g << 8 | b;
    }

    // ------------------------------------------------------------------ 아이템 모델 (굵게 줄인 모양)

    /** tex = 그림을 붙이는 면이 있으면 그 그림 (top 은 윗면, board 는 앞면, dice 는 여섯 면, dice_ice 는 얼음 주사위). */
    record Box(double[] b, int color, String tex) {}

    static double volume(RouletteTable.Part p) {
        return (p.x1() - p.x0()) * (p.y1() - p.y0()) * (p.z1() - p.z0());
    }

    static Box box(RouletteTable.Part p) {
        return new Box(new double[]{p.x0(), p.y0(), p.z0(), p.x1(), p.y1(), p.z1()}, p.color(), null);
    }

    static List<Box> baccaratBoxes() {
        List<Box> l = new ArrayList<>();
        double s = 1.0 / 8, top = BaccaratTable.TOP;
        for (double[] r : BlackjackTable.dRows(BlackjackTable.A_OUT - 0.07, BlackjackTable.B_OUT - 0.07, 0, 0, s, true))
            l.add(new Box(new double[]{r[0], BlackjackTable.APRON_Y, r[1], r[2], top - 0.06, r[3]}, BlackjackTable.WALNUT_DARK, null));
        for (double[] r : BlackjackTable.dRows(BlackjackTable.A_OUT, BlackjackTable.B_OUT, BlackjackTable.A_IN, BlackjackTable.B_IN, s, false))
            l.add(new Box(new double[]{r[0], top - 0.06, r[1], r[2], BlackjackTable.RAIL_TOP, r[3]}, BlackjackTable.LEATHER, null));
        l.add(new Box(new double[]{BlackjackTable.FX0, top - 0.06, BlackjackTable.FZ0, BlackjackTable.FX1, top, BlackjackTable.FZ1}, BaccaratTable.FELT, "top"));
        for (int k = 0; k < 4; k++) {
            double[] g = BlackjackTable.LEGS[k];
            double d = BlackjackTable.LEG;
            l.add(new Box(new double[]{g[0] - d, 0, g[1] - d, g[0] + d, BlackjackTable.APRON_Y, g[1] + d}, BlackjackTable.WALNUT, null));
        }
        for (RouletteTable.Part p : BaccaratTable.PARTS) {
            boolean snow = p.x0() > -0.5 && p.x1() < 0.5 && p.z1() < BlackjackTable.BACK + 0.01 && p.y1() > top;
            boolean shoe = p.x0() >= BlackjackTable.SHOE_X0 - 0.01 && p.z1() <= BlackjackTable.SHOE_Z1 + 0.01 && p.y0() >= top - 0.01;
            if ((snow || shoe) && volume(p) > 0.0002) l.add(box(p));
        }
        double x0 = BaccaratTable.BOARD_X0, x1 = BaccaratTable.BOARD_X1, z = BaccaratTable.BOARD_Z;
        l.add(new Box(new double[]{x0, BaccaratTable.BOARD_Y0, z - 0.06, x1, BaccaratTable.BOARD_Y1, z - 0.01}, CasinoStyle.GOLD, null));
        l.add(new Box(new double[]{x0 + 0.03, BaccaratTable.BOARD_Y0 + 0.03, z - 0.02, x1 - 0.03, BaccaratTable.BOARD_Y1 - 0.03, z + 0.012}, CasinoStyle.SCREEN, "board"));
        for (double lx : new double[]{x0 + 0.16, x1 - 0.16}) l.add(new Box(new double[]{lx - 0.035, 0, z - 0.09, lx + 0.035, BaccaratTable.BOARD_Y0, z - 0.03}, CasinoStyle.WALNUT, null));
        for (RouletteTable.Part p : BaccaratTable.HEAD) if (volume(p) > 0.00005) l.add(box(p));
        return l;
    }

    static List<Box> sicboBoxes() {
        List<Box> l = new ArrayList<>();
        double top = SicboTable.TOP;
        for (Box b : baccaratBoxes()) {
            boolean shoe = b.b[0] >= BlackjackTable.SHOE_X0 - 0.01 && b.b[3] <= BlackjackTable.SHOE_X1 + 0.01 && b.b[1] >= top - 0.01 && b.b[2] >= SicboTable.ZB - 0.01;
            if (!shoe) l.add("top".equals(b.tex) ? new Box(b.b, SicboTable.FELT, "top") : b);
        }
        // 알아보기 쉽게 크게 키운 주사위 통
        double[] r = {0.40, 0.36, 0.36, 0.33, 0.25, 0.13}, h = {0.07, 0.05, 0.14, 0.11, 0.09, 0.06};
        int[] c = {CasinoStyle.WALNUT, CasinoStyle.GOLD, 0xFF8E1F2B, 0xFF8E1F2B, 0xFFA52B36, 0xFFA52B36};
        double y = top;
        for (int i = 0; i < r.length; i++) {
            for (double[] q : PokerTable.eRows(r[i], r[i], 0, 0, 1.0 / 14)) l.add(new Box(new double[]{q[0] + SicboTable.CUP_X, y, q[1] + SicboTable.CUP_Z + 0.05, q[2] + SicboTable.CUP_X, y + h[i], q[3] + SicboTable.CUP_Z + 0.05}, c[i], null));
            y += h[i];
        }
        l.add(new Box(new double[]{-0.05, y, SicboTable.CUP_Z, 0.05, y + 0.09, SicboTable.CUP_Z + 0.1}, CasinoStyle.GOLD, null));
        return l;
    }

    static List<Box> crapsBoxes() {
        List<Box> l = new ArrayList<>();
        double s = 1.0 / 8, top = CrapsTable.TOP;
        for (double[] r : CrapsTable.bodyRows(s)) l.add(new Box(new double[]{r[0], CrapsTable.APRON_Y, r[1], r[2], top - 0.06, r[3]}, CasinoStyle.WALNUT_DARK, null));
        for (double[] r : CrapsTable.railRows(s)) l.add(new Box(new double[]{r[0], top - 0.06, r[1], r[2], CrapsTable.RAIL_TOP, r[3]}, CasinoStyle.LEATHER, null));
        l.add(new Box(new double[]{CrapsTable.FX0, top - 0.06, CrapsTable.FZ0, CrapsTable.FX1, top, CrapsTable.FZ1}, CrapsTable.FELT, "top"));
        for (int k = 0; k < 4; k++) {
            double[] g = CrapsTable.LEGS[k];
            double d = CrapsTable.LEG;
            l.add(new Box(new double[]{g[0] - d, 0, g[1] - d, g[0] + d, CrapsTable.APRON_Y, g[1] + d}, CasinoStyle.WALNUT, null));
        }
        for (RouletteTable.Part p : CrapsTable.PARTS) if (p.x0() > CrapsTable.SNOW_X - 0.5 && p.x1() < CrapsTable.SNOW_X + 0.5 && p.z1() < -1.1 && volume(p) > 0.0002) l.add(box(p));
        for (RouletteTable.Part p : CrapsTable.HEAD) if (volume(p) > 0.00005) l.add(box(p));
        double x0 = CrapsTable.BOARD_X0, x1 = CrapsTable.BOARD_X1, z = CrapsTable.BOARD_Z;
        l.add(new Box(new double[]{x0, CrapsTable.BOARD_Y0, z - 0.06, x1, CrapsTable.BOARD_Y1, z - 0.01}, CasinoStyle.GOLD, null));
        l.add(new Box(new double[]{x0 + 0.03, CrapsTable.BOARD_Y0 + 0.03, z - 0.02, x1 - 0.03, CrapsTable.BOARD_Y1 - 0.03, z + 0.012}, CasinoStyle.SCREEN, "board"));
        for (double lx : new double[]{x0 + 0.16, x1 - 0.16}) l.add(new Box(new double[]{lx - 0.035, 0, z - 0.09, lx + 0.035, CrapsTable.BOARD_Y0, z - 0.03}, CasinoStyle.WALNUT, null));
        // 크게 키운 얼음 주사위 둘
        for (double[] d : new double[][]{{0.55, 0.35}, {1.05, 0.0}}) l.add(new Box(new double[]{d[0] - 0.17, top, d[1] - 0.17, d[0] + 0.17, top + 0.34, d[1] + 0.17}, 0xFFBFE6FF, "dice_ice"));
        return l;
    }

    /** 둥근 테이블의 받침, 가죽 난간, 상판(펠트 그림). */
    static void round(List<Box> l, int felt) {
        double s = 1.0 / 8, top = ChinchiroTable.TOP;
        for (double[] r : PokerTable.eRows(ChinchiroTable.R_OUT - 0.07, ChinchiroTable.R_OUT - 0.07, 0, 0, s))
            l.add(new Box(new double[]{r[0], ChinchiroTable.APRON_Y, r[1], r[2], top - 0.06, r[3]}, FarkleTable.WALNUT_DARK, null));
        for (double[] r : PokerTable.eRows(ChinchiroTable.R_OUT, ChinchiroTable.R_OUT, ChinchiroTable.R_IN, ChinchiroTable.R_IN, s))
            l.add(new Box(new double[]{r[0], top - 0.06, r[1], r[2], ChinchiroTable.RAIL_TOP, r[3]}, FarkleTable.LEATHER, null));
        l.add(new Box(new double[]{ChinchiroTable.F0, top - 0.06, ChinchiroTable.F0, ChinchiroTable.F1, top, ChinchiroTable.F1}, felt, "top"));
    }

    static List<Box> chinchiroBoxes() {
        List<Box> l = new ArrayList<>();
        double top = ChinchiroTable.TOP;
        round(l, ChinchiroTable.FELT);
        for (int k = 0; k < 4; k++) {
            double[] g = FarkleTable.LEGS[k];
            double d = FarkleTable.LEG;
            l.add(new Box(new double[]{g[0] - d, 0, g[1] - d, g[0] + d, FarkleTable.APRON_Y, g[1] + d}, FarkleTable.WALNUT, null));
        }
        for (RouletteTable.Part p : ChinchiroTable.PARTS) if (p.z1() < -ChinchiroTable.R_OUT + 0.05 && volume(p) > 0.0002) l.add(box(p));   // 눈사람과 순서판
        for (RouletteTable.Part p : ChinchiroTable.HEAD) if (volume(p) > 0.00005) l.add(box(p));
        // 알아보기 쉽게 크게 키운 사발과 주사위 셋
        double t = 1.0 / 14, big = 1.45, h = 0.34;
        int[] glaze = {0xFFE2EBF2, 0xFF4A6DB8, 0xFFF1F6FA, 0xFF2C4C94};
        for (int i = 0; i < 4; i++) {
            double out = ChinchiroTable.BOWL_R * big * (0.62 + 0.38 * Math.sqrt((i + 1) / 4.0)), in = out - 0.11;
            for (double[] r : PokerTable.eRows(out, out, i == 0 ? 0 : in, i == 0 ? 0 : in, t)) l.add(new Box(new double[]{r[0], top + i * h / 4, r[1], r[2], top + (i + 1) * h / 4, r[3]}, glaze[i], null));
        }
        for (double[] d : new double[][]{{-0.17, 0.12}, {0.18, 0.1}, {0.0, -0.2}})
            l.add(new Box(new double[]{d[0] - 0.13, top + h / 4, d[1] - 0.13, d[0] + 0.13, top + h / 4 + 0.26, d[1] + 0.13}, 0xFFF4ECD8, "dice"));
        return l;
    }

    /** 불꽃 크래시: 유리는 빼고 금 살만 세우고, 속에 크게 터진 불꽃 하나. */
    static List<Box> crashBoxes() {
        List<Box> l = new ArrayList<>();
        double s = 1.0 / 6, top = CrashTable.TOP;
        disc(l, CrashTable.R_BODY + 0.05, 0, 0.12, s, CasinoStyle.WALNUT_DARK);
        disc(l, CrashTable.R_BODY, 0.12, 0.79, s, CasinoStyle.WALNUT);
        disc(l, CrashTable.R_BODY + 0.06, 0.79, 0.84, s, CasinoStyle.GOLD);
        disc(l, CrashTable.R_OUT, 0.84, top, s, CasinoStyle.LEATHER);
        disc(l, CrashTable.GLASS_R + 0.05, top, top + 0.04, s, CasinoStyle.GOLD);
        disc(l, CrashTable.GLASS_R - 0.05, top + 0.04, top + 0.07, s, CasinoStyle.SNOW);
        l.add(new Box(new double[]{-CrashTable.PANEL, CrashTable.PANEL_Y0, 1.2, CrashTable.PANEL, CrashTable.PANEL_Y1, CrashTable.PANEL_Z + 0.03}, CasinoStyle.SCREEN, null));
        double[][] house = {{-0.55, -0.1, 0xE9DCC3, 0x8C3B34}, {-0.2, -0.5, 0xB9C7CF, 0x3F5570}, {0.45, -0.25, 0xC7A98A, 0x8C3B34}, {-0.35, 0.4, 0xE9DCC3, 0x3F5570}, {0.4, 0.45, 0xB9C7CF, 0x8C3B34}};
        for (double[] h : house) {
            l.add(new Box(new double[]{h[0] - 0.14, top + 0.07, h[1] - 0.12, h[0] + 0.14, top + 0.25, h[1] + 0.12}, (int) h[2], null));
            l.add(new Box(new double[]{h[0] - 0.17, top + 0.25, h[1] - 0.15, h[0] + 0.17, top + 0.32, h[1] + 0.15}, (int) h[3], null));
        }
        double r = CrashTable.GLASS_R, w = 0.022;
        for (int k = 0; k < 8; k++) {
            double sx = Math.sin(k * Math.PI / 4), cz = Math.cos(k * Math.PI / 4), y = CrashTable.WALL_Y;
            l.add(new Box(new double[]{sx * r - w, top, cz * r - w, sx * r + w, y, cz * r + w}, CasinoStyle.GOLD, null));
            int n = 7;
            for (int i = 0; i < n; i++) {
                double a = i * Math.PI / 2 / n, b = (i + 1) * Math.PI / 2 / n, r0 = r * Math.cos(a), r1 = Math.max(0.2, r * Math.cos(b)), y0 = y + CrashTable.CAP_H * Math.sin(a), y1 = y + CrashTable.CAP_H * Math.sin(b);
                l.add(new Box(new double[]{Math.min(sx * r0, sx * r1) - w, y0, Math.min(cz * r0, cz * r1) - w, Math.max(sx * r0, sx * r1) + w, y1, Math.max(cz * r0, cz * r1) + w}, CasinoStyle.GOLD, null));
            }
        }
        // 터진 불꽃: 고른 방향으로 뻗은 빛살 (가운데 희고, 금빛, 끝이 붉다)
        double cy = 2.12;
        l.add(new Box(new double[]{-0.1, cy - 0.1, -0.1, 0.1, cy + 0.1, 0.1}, 0xFFF6D8, null));
        int rays = 30;
        for (int i = 0; i < rays; i++) {
            double y = 1 - (i + 0.5) * 2 / rays, q = Math.sqrt(1 - y * y), a = i * 2.399963;
            for (int k = 0; k < 3; k++) {
                double d = 0.32 + k * 0.17, h = 0.05 - k * 0.006;
                double px = Math.cos(a) * q * d, py = cy + y * d, pz = Math.sin(a) * q * d;
                l.add(new Box(new double[]{px - h, py - h, pz - h, px + h, py + h, pz + h}, new int[]{0xFFD98A, 0xFF9A3C, 0xF0453A}[k], null));
            }
        }
        disc(l, 0.3, CrashTable.RING_Y, CrashTable.SIGN_Y0, 1.0 / 10, CasinoStyle.GOLD);
        double g = CrashTable.SIGN;
        l.add(new Box(new double[]{-g, CrashTable.SIGN_Y0, -g, g, CrashTable.SIGN_Y1, g}, CasinoStyle.GOLD, null));
        l.add(new Box(new double[]{-g + 0.05, CrashTable.SIGN_Y0 + 0.06, -g - 0.01, g - 0.05, CrashTable.SIGN_Y1 - 0.06, g + 0.01}, CasinoStyle.SCREEN, null));
        l.add(new Box(new double[]{-g - 0.01, CrashTable.SIGN_Y0 + 0.06, -g + 0.05, g + 0.01, CrashTable.SIGN_Y1 - 0.06, g - 0.05}, CasinoStyle.SCREEN, null));
        l.add(new Box(new double[]{-g + 0.05, CrashTable.SIGN_Y1, -g + 0.05, g - 0.05, CrashTable.SIGN_Y1 + 0.08, g - 0.05}, CasinoStyle.SNOW, null));
        return l;
    }

    // ------------------------------------------------------------------ 섯다

    /** 둥근 테이블을 덮은 국방색 담요: 성근 짜임, 가장자리의 흰 줄 둘, 가운데 칩 자리, 자리마다 패 두 장의 자리. */
    static BufferedImage seotdaFelt() {
        int w = ChinchiroTable.FELT_PX, ppb = ChinchiroTable.FELT_PPB;
        BufferedImage img = new BufferedImage(w, w, BufferedImage.TYPE_INT_ARGB);
        Random rng = new Random(2034);
        double px = 1.0 / ppb;
        int wool = 0x44573A;
        for (int j = 0; j < w; j++) for (int i = 0; i < w; i++) {
            double x = ChinchiroTable.F0 + (i + 0.5) / ppb, z = ChinchiroTable.F0 + (j + 0.5) / ppb, r = Math.hypot(x, z);
            if (r > ChinchiroTable.R_IN + 2 * px) continue;
            int c = shade(wool, 1 + ((i + j) % 4 < 2 ? 0.05 : -0.05) + (rng.nextDouble() - 0.5) * 0.12);
            if (Math.abs(r - ChinchiroTable.R_IN + 0.075) < 1.6 * px) c = shade(0xC9C6B4, 1 + (rng.nextDouble() - 0.5) * 0.12);
            if (Math.abs(r - ChinchiroTable.R_IN + 0.115) < 0.8 * px) c = shade(0xC9C6B4, 0.9);
            if (Math.abs(r - 0.30) < 0.9 * px) c = GOLD;
            else if (r < 0.30) c = shade(c, 0.84);
            // 가운데 둘레의 매화 다섯 송이
            for (int k = 0; k < 5; k++) {
                double a = k * Math.PI * 2 / 5 + 0.3, fx = x - Math.sin(a) * 0.40, fz = z - Math.cos(a) * 0.40, d = Math.hypot(fx, fz);
                if (d < 0.045 && d < 0.030 + 0.013 * Math.cos(5 * Math.atan2(fx, fz))) c = d < 0.010 ? GOLD : 0x9C3440;
            }
            for (int s = 0; s < SeotdaTable.ALL; s++) for (int k = 0; k < SeotdaRules.HAND; k++) {
                double[] p = SeotdaTable.card(s, k, 0), q = ChinchiroTable.toSeat(s, x, z), o = ChinchiroTable.toSeat(s, p[0], p[1]);
                double dx = Math.abs(q[0] - o[0]), dz = Math.abs(q[1] - o[1]), hw = SeotdaTable.CARD_W / 2, hh = SeotdaTable.CARD_H / 2;
                if (dx < hw && dz < hh) c = shade(c, 0.86);
                else if (dx < hw + 1.1 * px && dz < hh + 1.1 * px) c = GOLD_DIM;
            }
            img.setRGB(i, j, 0xFF000000 | c);
        }
        return img;
    }

    /** 섯다 테이블: 친치로와 같은 바탕에, 크게 키운 삼광과 팔광. */
    static List<Box> seotdaBoxes() {
        List<Box> l = new ArrayList<>();
        double top = FarkleTable.TOP;
        for (int k = 0; k < 4; k++) {
            double[] g = FarkleTable.LEGS[k];
            double d = FarkleTable.LEG;
            l.add(new Box(new double[]{g[0] - d, 0, g[1] - d, g[0] + d, FarkleTable.APRON_Y, g[1] + d}, FarkleTable.WALNUT, null));
        }
        round(l, 0xFF44573A);
        for (RouletteTable.Part p : SeotdaTable.PARTS) if (p.z1() < -ChinchiroTable.R_OUT + 0.05 && volume(p) > 0.0002) l.add(box(p));
        for (RouletteTable.Part p : SeotdaTable.HEAD) if (volume(p) > 0.00005) l.add(box(p));
        l.add(new Box(new double[]{-0.62, top + 0.004, -0.36, 0.62, top + 0.05, 0.57}, 0xFFFFFF, "cards"));
        return l;
    }

    // ------------------------------------------------------------------ 핀볼

    /** 놀이판 (x -0.40 .. 0.40, v -0.02 .. 1.50): 위는 불꽃이 터지는 밤하늘, 가운데는 산, 아래는 등불 켜진 항구와 바다. */
    static BufferedImage pinballField() {
        int w = 128, h = 256;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Random r = new Random(2027);
        double[] star = new double[w * h];
        for (int i = 0; i < 90; i++) star[r.nextInt((int) (h * 0.62)) * w + r.nextInt(w)] = 0.35 + 0.65 * r.nextDouble();
        for (int j = 0; j < h; j++) for (int i = 0; i < w; i++) {
            double x = -0.40 + (i + 0.5) * 0.80 / w, v = 1.50 - (j + 0.5) * 1.52 / h;
            int c = blend(0x1C3564, 0x0B1530, Math.min(1, Math.max(0, (v - 0.45) / 0.8)));
            c = blend(c, 0xF2F6FF, star[j * w + i]);
            double far = 0.60 + 0.07 * Math.sin(x * 9 + 1) + 0.045 * Math.sin(x * 21 + 2), near = 0.50 + 0.05 * Math.sin(x * 12 + 4) + 0.025 * Math.sin(x * 31);
            if (v < far) c = v > far - 0.035 - 0.012 * Math.sin(x * 70) ? 0xDDE7F1 : 0x31507C;
            if (v < near) c = v > near - 0.022 ? 0xF4F8FC : 0x213B60;
            if (v < 0.36) {
                // 바다: 등불이 비친 물결
                c = blend(0x12304F, 0x0C2038, Math.max(0, Math.min(1, (0.36 - v) / 0.3)));
                if (Math.sin(v * 260 + 3 * Math.sin(x * 14)) > 0.86) c = blend(c, 0x4F7FA8, 0.5);
                double lamp = Math.abs((x + 0.40) * 12.5 % 1 - 0.5);
                if (lamp < 0.07 && Math.sin(v * 210) > -0.2) c = blend(c, 0xFFD27A, 0.55 * Math.max(0, 1 - (0.36 - v) / 0.22));
            } else if (v < 0.42) {
                // 항구의 집들
                double u = (x + 0.40) * 12.5, k = Math.floor(u), top = 0.385 + 0.030 * ((k * 0.618) % 1);
                if (v < top && u - k > 0.08) c = (int) k % 3 == 0 ? 0x8C3B34 : (int) k % 3 == 1 ? 0xC7A98A : 0x3F5570;
                if (v < top - 0.010 && Math.abs(u - k - 0.5) < 0.12 && v > 0.366) c = 0xFFDD8C;
            }
            img.setRGB(i, j, 0xFF000000 | c);
        }
        // 범퍼를 감싸고 터지는 불꽃
        for (int b = 0; b < 3; b++) {
            PinballSim.Post q = PinballSim.POSTS.get(b);
            int color = PinballTable.BUMPER[b] & 0xFFFFFF;
            for (int k = 0; k < 26; k++) for (int d = 0; d < 9; d++) {
                double a = k * Math.PI * 2 / 26, rad = 0.066 + d * 0.0062 + (k % 2) * 0.004;
                dot(img, q.x() + Math.cos(a) * rad, q.v() + Math.sin(a) * rad, blend(color, d > 6 ? 0xFFFFFF : 0x0B1530, d > 6 ? 0.55 : 0.55 - d * 0.06));
            }
        }
        // 네 길에서 내려오는 화살표, 쏘는 길의 눈금
        for (int k = 0; k < 4; k++) for (int n = 0; n < 3; n++) for (double t = -1; t <= 1; t += 0.1)
            dot(img, PinballSim.CX + (k - 1.5) * PinballSim.LANE_W + t * 0.022, 1.065 - n * 0.022 + Math.abs(t) * 0.018, blend(0xE8C46A, 0x0B1530, n * 0.28));
        for (double v = 0.2; v < 1.15; v += 0.05) for (double x = 0.325; x < 0.378; x += 0.004) dot(img, x, v + Math.abs(x - 0.35) * -0.6, 0x6C5A34);
        return img;
    }

    static int blend(int a, int b, double t) {
        int out = 0;
        for (int s = 0; s < 24; s += 8) out |= (int) Math.round((a >> s & 255) + ((b >> s & 255) - (a >> s & 255)) * t) << s;
        return out;
    }

    static void dot(BufferedImage img, double x, double v, int c) {
        int i = (int) Math.floor((x + 0.40) / 0.80 * img.getWidth()), j = (int) Math.floor((1.50 - v) / 1.52 * img.getHeight());
        if (i >= 0 && j >= 0 && i < img.getWidth() && j < img.getHeight()) img.setRGB(i, j, 0xFF000000 | c);
    }

    /** 핀볼: 몸통과 뒤 상자, 계단으로 눕힌 놀이판 위에 범퍼 셋과 공. */
    static List<Box> pinballBoxes() {
        List<Box> l = new ArrayList<>();
        for (RouletteTable.Part p : PinballTable.PARTS) if (volume(p) > 0.00006) l.add(box(p));
        int n = 8;
        for (int i = 0; i < n; i++) {
            double v0 = PinballSim.TOP * i / n, v1 = PinballSim.TOP * (i + 1) / n, y = PinballTable.FY + (v0 + v1) / 2 * Math.sin(PinballTable.SLOPE);
            double z0 = PinballTable.FZ - v1, z1 = PinballTable.FZ - v0;
            l.add(new Box(new double[]{-0.40, 0.8, z0, 0.40, y, z1}, i % 2 == 0 ? 0x1C3564 : 0x182E58, null));
            for (int s = -1; s <= 1; s += 2) {
                l.add(new Box(new double[]{Math.min(s * 0.40, s * 0.47), 0.8, z0, Math.max(s * 0.40, s * 0.47), y + 0.09, z1}, CasinoStyle.WALNUT, null));
                l.add(new Box(new double[]{Math.min(s * 0.40, s * 0.475), y + 0.09, z0, Math.max(s * 0.40, s * 0.475), y + 0.11, z1}, CasinoStyle.GOLD, null));
            }
        }
        l.add(new Box(new double[]{-0.47, 0.8, 0.28, 0.47, 1.0, 0.39}, CasinoStyle.WALNUT_EDGE, null));
        for (int b = 0; b < 3; b++) {
            PinballSim.Post q = PinballSim.POSTS.get(b);
            double y = PinballTable.FY + q.v() * Math.sin(PinballTable.SLOPE), z = PinballTable.FZ - q.v();
            l.add(new Box(new double[]{q.x() - 0.075, y, z - 0.075, q.x() + 0.075, y + 0.07, z + 0.075}, 0xF4F8FC, null));
            l.add(new Box(new double[]{q.x() - 0.055, y + 0.07, z - 0.055, q.x() + 0.055, y + 0.12, z + 0.055}, PinballTable.BUMPER[b], null));
        }
        for (int s = -1; s <= 1; s += 2) l.add(new Box(new double[]{PinballSim.CX + s * 0.09 - 0.06, 0.94, 0.05, PinballSim.CX + s * 0.09 + 0.06, 0.99, 0.09}, 0xD7263A, null));
        l.add(new Box(new double[]{0.0, 0.97, -0.13, 0.09, 1.06, -0.04}, 0xDCE3EA, null));
        // 뒤 상자의 화면: 놀이판 그림의 밤하늘
        l.add(new Box(new double[]{-0.38, PinballTable.SCREEN_Y0 + 0.02, PinballTable.BOX_Z + 0.013, 0.38, PinballTable.SCREEN_Y1 - 0.02, PinballTable.BOX_Z + 0.03}, 0xFFFFFF, "field"));
        return l;
    }

    /** 포켓볼: 당구대 위에 세모로 모은 공과 큐볼, 비스듬히 놓은 큐. 공은 작아도 보이게 크게. */
    static List<Box> poolBoxes() {
        List<Box> l = new ArrayList<>();
        for (RouletteTable.Part p : PoolTable.PARTS) if (volume(p) > 0.00025) l.add(box(p));
        int[] c = {0xF2B820, 0x1E54B2, 0xD2262E, 0x62308C, 0x16181C, 0xEE761E, 0x167A48, 0x861C28, 0xF2B820, 0x1E54B2};
        double y = PoolTable.TOP, r = 0.058;
        for (int i = 0, n = 0; i < 4; i++) for (int j = 0; j <= i; j++, n++) knob(l, 0.38 + i * 0.105, y, PoolTable.CZ + (j - i / 2.0) * 0.12, r, c[n]);
        knob(l, -0.62, y, PoolTable.CZ, r, 0xF4F1E8);
        l.add(new Box(new double[]{-1.42, y + 0.05, PoolTable.CZ - 0.015, -0.74, y + 0.08, PoolTable.CZ + 0.015}, 0xE9CE9C, null));
        l.add(new Box(new double[]{-2.0, y + 0.045, PoolTable.CZ - 0.022, -1.42, y + 0.089, PoolTable.CZ + 0.022}, 0x6E1F2A, null));
        return l;
    }

    static void knob(List<Box> l, double x, double y, double z, double r, int color) {
        double h = r * 0.62;
        l.add(new Box(new double[]{x - r, y + r - h, z - h, x + r, y + r + h, z + h}, color, null));
        l.add(new Box(new double[]{x - h, y, z - h, x + h, y + 2 * r, z + h}, color, null));
        l.add(new Box(new double[]{x - h, y + r - h, z - r, x + h, y + r + h, z + r}, color, null));
    }

    /** 다트: 캐비닛, 다트판 그림, 꽂힌 다트 셋. */
    static List<Box> dartsBoxes() {
        List<Box> l = new ArrayList<>();
        for (RouletteTable.Part p : DartsTable.PARTS) if (volume(p) > 0.00004) l.add(box(p));
        double f = DartsRules.FACE;
        l.add(new Box(new double[]{-f, DartsTable.BOARD_Y - f, DartsTable.BOARD_Z - 0.02, f, DartsTable.BOARD_Y + f, DartsTable.BOARD_Z}, 0x12141C, "dartboard"));
        int[] color = {0xD7263A, 0x2F7FD0, 0xF2B820};
        double[][] at = {{0.02, 0.24}, {-0.16, -0.06}, {0.13, -0.17}};
        for (int i = 0; i < 3; i++) {
            double x = at[i][0], y = DartsTable.BOARD_Y + at[i][1], z = DartsTable.BOARD_Z;
            l.add(new Box(new double[]{x - 0.018, y - 0.018, z, x + 0.018, y + 0.018, z + 0.16}, 0xE8C46A, null));
            l.add(new Box(new double[]{x - 0.055, y - 0.012, z + 0.16, x + 0.055, y + 0.012, z + 0.26}, color[i], null));
            l.add(new Box(new double[]{x - 0.012, y - 0.055, z + 0.16, x + 0.012, y + 0.055, z + 0.26}, color[i], null));
        }
        for (int b = 1; b < DartsTable.BUTTON.length; b++) {
            double[] q = DartsTable.BUTTON[b], r = DartsTable.ROW[(int) q[0]];
            int c = switch (b) { case DartsTable.MODE -> 0x7A4FB0; case DartsTable.JOIN -> 0x2F7FB0; case DartsTable.START -> 0x3B9A57; case DartsTable.TRAY, DartsTable.RULES -> 0x46586C; default -> 0xE8C46A; };
            l.add(new Box(new double[]{q[1], r[0], DartsTable.PANEL_Z - 0.01, q[2], r[1], DartsTable.PANEL_Z + 0.02}, c, null));
        }
        return l;
    }

    /** 볼링: 13칸 레인을 그대로 줄이면 실처럼 가늘어서, 짧게 줄인 레인에 큰 핀 여섯과 공을 세운다. */
    static List<Box> bowlBoxes() {
        List<Box> l = new ArrayList<>();
        double y = 0.24;
        l.add(new Box(new double[]{-1.0, 0, -1.3, 1.0, y - 0.05, 1.3}, CasinoStyle.WALNUT_DARK, null));
        l.add(new Box(new double[]{-1.02, y - 0.09, 1.28, 1.02, y - 0.02, 1.33}, CasinoStyle.GOLD, null));
        int[] pine = {0xE6C084, 0xDDB26F, 0xEAC98F, 0xE0B878};
        for (int i = 0; i < 8; i++) l.add(new Box(new double[]{-0.64 + i * 0.16, y - 0.05, -1.25, -0.48 + i * 0.16, y, 1.3}, pine[i * 3 % 4], null));
        for (int s = -1; s <= 1; s += 2) {
            l.add(new Box(new double[]{Math.min(s * 0.64, s * 0.82), y - 0.05, -1.25, Math.max(s * 0.64, s * 0.82), y - 0.03, 1.3}, 0x343C47, null));
            l.add(new Box(new double[]{Math.min(s * 0.82, s), y - 0.05, -1.3, Math.max(s * 0.82, s), y + 0.05, 1.3}, CasinoStyle.WALNUT, null));
            l.add(new Box(new double[]{Math.min(s * 0.84, s * 0.89), y + 0.05, -1.0, Math.max(s * 0.84, s * 0.89), y + 0.075, 1.3}, 0x7FD6FF, null));
            l.add(new Box(new double[]{Math.min(s * 0.82, s), y, -1.3, Math.max(s * 0.82, s), 1.15, -0.95}, CasinoStyle.WALNUT_DARK, null));
        }
        // 핀을 가리는 기계와 화면
        l.add(new Box(new double[]{-1.0, 1.15, -1.3, 1.0, 2.0, -0.95}, CasinoStyle.WALNUT, null));
        l.add(new Box(new double[]{-1.02, 1.12, -1.3, 1.02, 1.17, -0.93}, CasinoStyle.GOLD, null));
        l.add(new Box(new double[]{-0.86, 1.27, -0.95, 0.86, 1.88, -0.93}, CasinoStyle.SCREEN, null));
        l.add(new Box(new double[]{-1.04, 2.0, -1.3, 1.04, 2.05, -0.90}, CasinoStyle.GOLD, null));
        l.add(new Box(new double[]{-0.98, 2.05, -1.28, 0.98, 2.12, -0.92}, 0xF4F8FC, null));
        // 화면의 X 셋
        for (int k = -1; k <= 1; k++) for (int d = -2; d <= 2; d++) for (int s = -1; s <= 1; s += 2) {
            double cx = k * 0.52 + d * 0.075, cy = 1.575 + s * d * 0.085;
            l.add(new Box(new double[]{cx - 0.042, cy - 0.048, -0.93, cx + 0.042, cy + 0.048, -0.92}, CasinoStyle.GOLD, null));
        }
        for (int r = 0; r < 3; r++) for (int k = 0; k <= r; k++) {
            double x = (k - r / 2.0) * 0.46, z = 0.10 - r * 0.40;
            knobs(l, x, z, y, 0.10, 0.02, 0xF9F6EE);
            knobs(l, x, z, y + 0.06, 0.155, 0.28, 0xF9F6EE);
            knobs(l, x, z, y + 0.34, 0.105, 0.12, 0xF9F6EE);
            knobs(l, x, z, y + 0.46, 0.070, 0.05, 0xD32F3C);
            knobs(l, x, z, y + 0.51, 0.062, 0.06, 0xF9F6EE);
            knobs(l, x, z, y + 0.57, 0.090, 0.13, 0xF9F6EE);
        }
        knob(l, 0.30, y, 0.86, 0.27, 0x2566C4);
        l.add(new Box(new double[]{0.24, y + 0.535, 0.84, 0.28, y + 0.545, 0.88}, 0x12141A, null));
        l.add(new Box(new double[]{0.33, y + 0.535, 0.84, 0.37, y + 0.545, 0.88}, 0x12141A, null));
        return l;
    }

    /** 여덟모 기둥처럼 보이는 상자 둘. */
    static void knobs(List<Box> l, double x, double z, double y, double r, double h, int color) {
        double q = r * 0.6;
        l.add(new Box(new double[]{x - r, y, z - q, x + r, y + h, z + q}, color, null));
        l.add(new Box(new double[]{x - q, y, z - r, x + q, y + h, z + r}, color, null));
    }

    static void disc(List<Box> l, double r, double y0, double y1, double step, int color) {
        for (double[] q : PokerTable.eRows(r, r, 0, 0, step)) l.add(new Box(new double[]{q[0], y0, q[1], q[2], y1, q[3]}, color, null));
    }

    static void model(String id, List<Box> boxes, String... textures) throws Exception {
        double minX = 1e9, maxX = -1e9, minZ = 1e9, maxZ = -1e9, maxY = 0;
        for (Box b : boxes) {
            minX = Math.min(minX, b.b[0]); maxX = Math.max(maxX, b.b[3]);
            minZ = Math.min(minZ, b.b[2]); maxZ = Math.max(maxZ, b.b[5]);
            maxY = Math.max(maxY, b.b[4]);
        }
        double k = 16 / Math.max(Math.max(maxX - minX, maxZ - minZ), maxY), ox = (minX + maxX) / 2, oz = (minZ + maxZ) / 2;
        Map<Integer, Integer> slots = new LinkedHashMap<>();
        StringBuilder el = new StringBuilder();
        String[] faces = {"north", "east", "south", "west", "up", "down"};
        for (Box b : boxes) {
            int slot = slots.computeIfAbsent(b.color & 0xFCFCFC, cc -> slots.size());
            if (slot >= 256) throw new IllegalStateException("색이 256 가지를 넘는다");
            double[] f = {8 + (b.b[0] - ox) * k, b.b[1] * k, 8 + (b.b[2] - oz) * k, 8 + (b.b[3] - ox) * k, b.b[4] * k, 8 + (b.b[5] - oz) * k};
            for (int a = 0; a < 3; a++) if (f[a + 3] - f[a] < 0.12) f[a + 3] = f[a] + 0.12;
            if (el.length() > 0) el.append(",\n");
            el.append(String.format(Locale.ROOT, "  {\"from\":[%.3f,%.3f,%.3f],\"to\":[%.3f,%.3f,%.3f],\"faces\":{", f[0], f[1], f[2], f[3], f[4], f[5]));
            String uv = String.format(Locale.ROOT, "[%.2f,%.2f,%.2f,%.2f]", slot % 16 + 0.25, slot / 16 + 0.25, slot % 16 + 0.75, slot / 16 + 0.75);
            for (int a = 0; a < 6; a++) {
                el.append(a > 0 ? "," : "").append('"').append(faces[a]).append("\":{");
                if (b.tex != null && b.tex.startsWith("dice")) {
                    int face = new int[]{5, 3, 2, 4, 1, 6}[a];
                    el.append("\"texture\":\"#dice\",\"uv\":").append(String.format(Locale.ROOT, "[%.3f,%d,%.3f,%d]}", (face - 1) * 16 / 6.0, b.tex.equals("dice_ice") ? 8 : 0, face * 16 / 6.0, b.tex.equals("dice_ice") ? 16 : 8));
                } else if ("top".equals(b.tex) && a == 4 || ("board".equals(b.tex) || "dartboard".equals(b.tex)) && a == 2) el.append("\"texture\":\"#").append(b.tex).append("\",\"uv\":[0,0,16,16]}");
                else if ("cards".equals(b.tex) && a == 4 || "field".equals(b.tex) && a == 2) el.append("\"texture\":\"#").append(b.tex).append("\",\"uv\":[0,0,16,").append(a == 4 ? 12 : 7).append("]}");
                else el.append("\"texture\":\"#t\",\"uv\":").append(uv).append("}");
            }
            el.append("}}");
        }
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 256; i++) img.setRGB(i % 16, i / 16, 0xFF000000);
        for (Map.Entry<Integer, Integer> e : slots.entrySet()) img.setRGB(e.getValue() % 16, e.getValue() / 16, 0xFF000000 | e.getKey());
        write(img, "textures/item/" + id + ".png");
        StringBuilder tex = new StringBuilder("  \"t\": \"newyearcountdown:item/" + id + "\",\n");
        for (String t : textures) tex.append("  \"").append(t).append("\": \"newyearcountdown:item/").append(id).append('_').append(t).append("\",\n");
        text("models/item/" + id + ".json", "{\n \"parent\": \"minecraft:block/block\",\n"
                // 인벤토리에서는 손님 쪽에서 본 모습으로, 칸을 채우게 크게
                + " \"display\": {\"gui\": {\"rotation\": [35, 20, 0], \"translation\": [0, 2.5, 0], \"scale\": [0.86, 0.86, 0.86]}},\n \"textures\": {\n" + tex + "  \"particle\": \"minecraft:block/dark_oak_planks\"\n },\n \"elements\": [\n" + el + "\n ]\n}\n");
        text("items/" + id + ".json", "{\n \"model\": {\n  \"type\": \"minecraft:model\",\n  \"model\": \"newyearcountdown:item/" + id + "\"\n }\n}\n");
        text("models/block/" + id + ".json", "{ \"textures\": { \"particle\": \"minecraft:block/dark_oak_planks\" } }\n");
        String state = "{ \"variants\": { \"\": { \"model\": \"newyearcountdown:block/" + id + "\" } } }\n";
        text("blockstates/" + id + ".json", state);
        text("blockstates/" + id + "_part.json", state);
        System.out.println(id + ": " + boxes.size() + " elements, " + slots.size() + " colors");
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

    static BufferedImage scale(BufferedImage src, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = out.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }
}
