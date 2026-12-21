import dev.newyear.countdown.casino.FarkleRules;
import dev.newyear.countdown.casino.FarkleTable;
import dev.newyear.countdown.casino.PokerTable;
import dev.newyear.countdown.casino.RouletteTable;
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
 * 파클 테이블 에셋 생성기 (PokerAssets 처럼 모드 클래스를 클래스패스에 두고 실행):
 *   textures/entity/casino/farkle_felt.png    둥근 펠트 (1px = 1/64 블록, 원 밖은 투명): 난간 안 금 테 줄, 짙은 주사위 판과 눈꽃,
 *                                              자리마다 골라 둔 주사위 여섯 칸, 컵과 판돈 동그라미
 *   textures/entity/casino/dice.png           주사위 여섯 면 × 두 색(상아 · 눈사람의 얼음), 한 칸 16px
 *   textures/item/farkle_table(_felt, _dice).png, models/item, items, models/block, blockstates
 */
public class FarkleAssets {
    static final Path ASSETS = Path.of("src/main/resources/assets/newyearcountdown");
    static final int FELT = FarkleTable.FELT & 0xFFFFFF, FELT_DARK = shade(FELT, 0.74), FELT_LIGHT = shade(FELT, 1.4), GOLD = 0xE8C46A, GOLD_DIM = 0xB8913A;
    static final int IVORY = 0xFFF4ECD8;

    public static void main(String[] args) throws Exception {
        BufferedImage felt = felt(), dice = dice();
        write(felt, "textures/entity/casino/farkle_felt.png");
        write(scale(felt, 64, 64), "textures/item/farkle_table_felt.png");
        write(dice, "textures/entity/casino/dice.png");
        write(dice, "textures/item/farkle_table_dice.png");
        text("models/item/farkle_table.json", itemModel());
        text("items/farkle_table.json", "{\n \"model\": {\n  \"type\": \"minecraft:model\",\n  \"model\": \"newyearcountdown:item/farkle_table\"\n }\n}\n");
        text("models/block/farkle_table.json", "{ \"textures\": { \"particle\": \"minecraft:block/dark_oak_planks\" } }\n");
        String state = "{ \"variants\": { \"\": { \"model\": \"newyearcountdown:block/farkle_table\" } } }\n";
        text("blockstates/farkle_table.json", state);
        text("blockstates/farkle_table_part.json", state);
        System.out.println("felt " + felt.getWidth() + "x" + felt.getHeight() + ", dice " + dice.getWidth() + "x" + dice.getHeight());
    }

    // ------------------------------------------------------------------ 주사위

    /** 눈의 자리 (16px 칸 안에서 3 × 3 격자의 왼쪽 위). */
    static final int[] GRID = {3, 7, 11};
    static final String[] PIPS = {"4", "26", "246", "0268", "02468", "035268"};

    static BufferedImage dice() {
        BufferedImage img = new BufferedImage(96, 32, BufferedImage.TYPE_INT_ARGB);
        int[][] pal = {{0xF7F0DE, 0xE3D8BE, 0xFFFBF0, 0x2B2430, 0xC23A34}, {0xCFE8F7, 0xA6CBE3, 0xEEF9FF, 0x1F4468, 0xC23A34}};
        for (int row = 0; row < 2; row++) for (int f = 0; f < 6; f++) {
            int[] c = pal[row];
            int ox = f * 16, oy = row * 16;
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                int col = x == 0 || y == 0 || x == 15 || y == 15 ? c[1] : (x == 1 || y == 1) && x < 14 && y < 14 ? c[2] : c[0];
                if ((x == 0 || x == 15) && (y == 0 || y == 15)) col = shade(c[1], 0.88);
                img.setRGB(ox + x, oy + y, 0xFF000000 | col);
            }
            // 하나짜리 눈은 크고 붉게, 나머지는 2 ~ 3px
            if (f == 0) {
                for (int y = 5; y < 11; y++) for (int x = 5; x < 11; x++)
                    if (!((x == 5 || x == 10) && (y == 5 || y == 10))) img.setRGB(ox + x, oy + y, 0xFF000000 | (y == 5 ? shade(c[4], 0.8) : c[4]));
                continue;
            }
            for (char ch : PIPS[f].toCharArray()) {
                int k = ch - '0', px = GRID[k % 3] - 1, py = GRID[k / 3] - 1;
                for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++) img.setRGB(ox + px + x, oy + py + y, 0xFF000000 | (y == 0 ? shade(c[3], 0.75) : c[3]));
            }
        }
        return img;
    }

    // ------------------------------------------------------------------ 펠트

    static BufferedImage felt() {
        int w = FarkleTable.FELT_PX, ppb = FarkleTable.FELT_PPB;
        BufferedImage img = new BufferedImage(w, w, BufferedImage.TYPE_INT_ARGB);
        Random rng = new Random(2030);
        double px = 1.0 / ppb, cell = FarkleTable.DIE / 2 + 0.006;
        for (int j = 0; j < w; j++) {
            for (int i = 0; i < w; i++) {
                double x = FarkleTable.F0 + (i + 0.5) / ppb, z = FarkleTable.F0 + (j + 0.5) / ppb, r = Math.hypot(x, z);
                if (r > FarkleTable.R_IN + 2 * px) continue;
                boolean tray = r < FarkleTable.TRAY_R + 0.02;
                int c = shade(tray ? FELT_DARK : FELT, 1 + (rng.nextDouble() - 0.5) * 0.07);
                if (Math.abs(r - FarkleTable.R_IN + 0.045) < 0.8 * px) c = GOLD_DIM;
                if (Math.abs(r - FarkleTable.TRAY_R + 0.05) < 0.6 * px) c = shade(GOLD_DIM, 0.8);
                for (int s = 0; s < FarkleTable.ALL; s++) {
                    double[] p = FarkleTable.toSeat(s, x, z);
                    // 골라 둔 주사위 여섯 칸
                    for (int k = 0; k < FarkleRules.DICE; k++) {
                        double dx = Math.abs(p[0] - (k - 2.5) * FarkleTable.KEPT_STEP), dz = Math.abs(p[1]);
                        if (dx < cell && dz < cell) c = shade(FELT_DARK, 1 + (rng.nextDouble() - 0.5) * 0.06);
                    }
                    double hw = 2.5 * FarkleTable.KEPT_STEP + cell + 0.012, hh = cell + 0.012, dx = Math.abs(p[0]), dz = Math.abs(p[1]);
                    if (Math.abs(dx - hw) < 0.6 * px && dz <= hh || Math.abs(dz - hh) < 0.6 * px && dx <= hw) c = GOLD;
                    // 컵 받침과 판돈 자리
                    if (Math.abs(Math.hypot(p[0] - FarkleTable.CUP_ALONG, p[1] - FarkleTable.CUP_OUT) - FarkleTable.CUP_R - 0.012) < 0.6 * px) c = GOLD_DIM;
                    if (Math.abs(Math.hypot(p[0] - FarkleTable.STAKE_ALONG, p[1] - FarkleTable.STAKE_OUT) - 0.078) < 0.6 * px) c = GOLD_DIM;
                }
                img.setRGB(i, j, 0xFF000000 | c);
            }
        }
        // 주사위 판 가운데의 큰 눈꽃 (판보다 조금만 밝게: 주사위가 잘 보이게)
        String[] flake = {".....#.....", "...#.#.#...", "....###....", ".#...#...#.", "..#..#..#..", "###########", "..#..#..#..", ".#...#...#.", "....###....", "...#.#.#...", ".....#....."};
        int size = 5, n = flake.length, o = w / 2 - n * size / 2;
        for (int y = 0; y < n * size; y++) for (int x = 0; x < n * size; x++)
            if (flake[y / size].charAt(x / size) == '#') img.setRGB(o + x, o + y, 0xFF000000 | shade(FELT_DARK, 1.22 + (rng.nextDouble() - 0.5) * 0.05));
        return img;
    }

    static int shade(int rgb, double k) {
        int r = (int) Math.max(0, Math.min(255, (rgb >> 16 & 255) * k));
        int g = (int) Math.max(0, Math.min(255, (rgb >> 8 & 255) * k));
        int b = (int) Math.max(0, Math.min(255, (rgb & 255) * k));
        return r << 16 | g << 8 | b;
    }

    // ------------------------------------------------------------------ 아이템 모델 (굵게 줄인 모양)

    record Box(double[] b, int color, String upTex) {}

    static double volume(RouletteTable.Part p) {
        return (p.x1() - p.x0()) * (p.y1() - p.y0()) * (p.z1() - p.z0());
    }

    static Box box(RouletteTable.Part p) {
        return new Box(new double[]{p.x0(), p.y0(), p.z0(), p.x1(), p.y1(), p.z1()}, p.color(), null);
    }

    static String itemModel() throws Exception {
        List<Box> boxes = new ArrayList<>();
        double s = 1.0 / 8;
        for (double[] r : PokerTable.eRows(FarkleTable.R_OUT - 0.07, FarkleTable.R_OUT - 0.07, 0, 0, s))
            boxes.add(new Box(new double[]{r[0], FarkleTable.APRON_Y, r[1], r[2], FarkleTable.TOP - 0.06, r[3]}, FarkleTable.WALNUT_DARK, null));
        for (double[] r : PokerTable.eRows(FarkleTable.R_OUT, FarkleTable.R_OUT, FarkleTable.R_IN, FarkleTable.R_IN, s))
            boxes.add(new Box(new double[]{r[0], FarkleTable.TOP - 0.06, r[1], r[2], FarkleTable.RAIL_TOP, r[3]}, FarkleTable.LEATHER, null));
        boxes.add(new Box(new double[]{FarkleTable.F0, FarkleTable.TOP - 0.06, FarkleTable.F0, FarkleTable.F1, FarkleTable.TOP, FarkleTable.F1}, FarkleTable.FELT, "felt"));
        for (int k = 0; k < 4; k++) {
            double[] g = FarkleTable.LEGS[k];
            double l = FarkleTable.LEG;
            boxes.add(new Box(new double[]{g[0] - l, 0, g[1] - l, g[0] + l, FarkleTable.APRON_Y, g[1] + l}, FarkleTable.WALNUT, null));
        }
        for (RouletteTable.Part p : FarkleTable.PARTS) {
            boolean back = p.z1() < -FarkleTable.R_OUT + 0.05;   // 눈사람과 점수판
            if (back && volume(p) > 0.0002) boxes.add(box(p));
        }
        for (RouletteTable.Part p : FarkleTable.HEAD) if (volume(p) > 0.00005) boxes.add(box(p));
        // 알아보기 쉽게 크게 키운 주사위 셋
        double[][] dice = {{-0.3, 0.2, 0.34}, {0.28, 0.34, 0.34}, {0.1, -0.28, 0.34}};
        for (double[] d : dice)
            boxes.add(new Box(new double[]{d[0] - d[2] / 2, FarkleTable.TOP, d[1] - d[2] / 2, d[0] + d[2] / 2, FarkleTable.TOP + d[2], d[1] + d[2] / 2}, IVORY, "dice"));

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
                if ("dice".equals(b.upTex)) {
                    int face = new int[]{5, 3, 2, 4, 1, 6}[a];
                    el.append("\"texture\":\"#dice\",\"uv\":").append(String.format(Locale.ROOT, "[%.3f,0,%.3f,8]}", (face - 1) * 16 / 6.0, face * 16 / 6.0));
                } else if (a == 4 && b.upTex != null) el.append("\"texture\":\"#").append(b.upTex).append("\",\"uv\":[0,0,16,16]}");
                else el.append("\"texture\":\"#t\",\"uv\":").append(uv).append("}");
            }
            el.append("}}");
        }
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 256; i++) img.setRGB(i % 16, i / 16, 0xFF000000);
        for (Map.Entry<Integer, Integer> e : slots.entrySet()) img.setRGB(e.getValue() % 16, e.getValue() / 16, 0xFF000000 | e.getKey());
        write(img, "textures/item/farkle_table.png");
        System.out.println("item model: " + boxes.size() + " elements, " + slots.size() + " colors");
        return "{\n \"parent\": \"minecraft:block/block\",\n \"textures\": {\n  \"t\": \"newyearcountdown:item/farkle_table\",\n"
                + "  \"felt\": \"newyearcountdown:item/farkle_table_felt\",\n  \"dice\": \"newyearcountdown:item/farkle_table_dice\",\n  \"particle\": \"minecraft:block/dark_oak_planks\"\n },\n"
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

    static BufferedImage scale(BufferedImage src, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = out.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }
}
