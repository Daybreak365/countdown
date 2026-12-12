import dev.newyear.countdown.casino.BlackjackTable;
import dev.newyear.countdown.casino.CasinoChips;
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
 * 블랙잭 테이블 에셋 생성기 (WheelAssets 처럼 모드 클래스를 클래스패스에 두고 실행):
 *   textures/entity/casino/blackjack_felt.png      펠트 (1px = 1/64 블록, 반달 밖은 투명): 금 테 줄, 베팅 동그라미 다섯, 옅은 눈꽃
 *   textures/item/blackjack_table(_felt).png      아이템 모델용 팔레트와 펠트
 *   models/item/blackjack_table.json, items/blackjack_table.json, models/block/blackjack_table.json, blockstates/blackjack_table(_part).json
 * 펠트에 쓰는 규칙 글은 테이블 규칙에 따라 바뀌므로 그림이 아니라 렌더러가 쓴다. 카드 그림은 tools/casino/cards.py.
 */
public class BlackjackAssets {
    static final Path ASSETS = Path.of("src/main/resources/assets/newyearcountdown");
    static final int FELT = 0x1E5A3F, FELT_DARK = 0x184B34, FELT_LIGHT = 0x2B7051, GOLD = 0xE8C46A, GOLD_DIM = 0xB8913A;

    public static void main(String[] args) throws Exception {
        BufferedImage felt = felt();
        write(felt, "textures/entity/casino/blackjack_felt.png");
        write(scale(felt, 96, 40), "textures/item/blackjack_table_felt.png");
        text("models/item/blackjack_table.json", itemModel());
        text("items/blackjack_table.json", "{\n \"model\": {\n  \"type\": \"minecraft:model\",\n  \"model\": \"newyearcountdown:item/blackjack_table\"\n }\n}\n");
        text("models/block/blackjack_table.json", "{ \"textures\": { \"particle\": \"minecraft:block/dark_oak_planks\" } }\n");
        String state = "{ \"variants\": { \"\": { \"model\": \"newyearcountdown:block/blackjack_table\" } } }\n";
        text("blockstates/blackjack_table.json", state);
        text("blockstates/blackjack_table_part.json", state);
        System.out.println("felt " + felt.getWidth() + "x" + felt.getHeight() + ", " + BlackjackTable.partCells().size() + " part cells, "
                + BlackjackTable.PARTS.size() + " parts + " + BlackjackTable.HEAD.size() + " head parts");
    }

    // ------------------------------------------------------------------ 펠트

    static BufferedImage felt() {
        int w = BlackjackTable.FELT_W, h = BlackjackTable.FELT_H, ppb = BlackjackTable.FELT_PPB;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Random rng = new Random(2027);
        double margin = 2.0 / ppb;
        for (int j = 0; j < h; j++) {
            for (int i = 0; i < w; i++) {
                double x = BlackjackTable.FX0 + (i + 0.5) / ppb, z = BlackjackTable.FZ0 + (j + 0.5) / ppb;
                if (!BlackjackTable.inD(x, z, BlackjackTable.A_IN + margin, BlackjackTable.B_IN + margin)) continue;
                int c = shade(FELT, 1 + (rng.nextDouble() - 0.5) * 0.06);
                // 펠트 가장자리 안쪽 금 테 줄 (난간 조금 안)
                double e = ellipse(x, z, BlackjackTable.A_IN - 0.07, BlackjackTable.B_IN - 0.07);
                if (Math.abs(e - 1) < 0.85 / ppb / 1.9) c = GOLD_DIM;
                // 베팅 동그라미: 금 테두리 두 줄, 안은 조금 짙게
                for (int s = 0; s < BlackjackTable.SEATS; s++) {
                    double[] p = BlackjackTable.seat(s);
                    double d = Math.hypot(x - p[0], z - p[1]);
                    double r = BlackjackTable.CIRCLE_R;
                    if (d < r - 0.012) c = shade(FELT_DARK, 1 + (rng.nextDouble() - 0.5) * 0.05);
                    if (Math.abs(d - r) < 1.3 / ppb) c = GOLD;
                    if (Math.abs(d - (r - 0.024)) < 0.6 / ppb) c = GOLD_DIM;
                }
                // 딜러 카드 자리: 얇은 금 사각 테
                double dx = Math.abs(x - 0.06), dz = Math.abs(z - BlackjackTable.DEALER_Z);
                double rw = 0.25, rh = BlackjackTable.CARD_H / 2 + 0.025;
                if ((Math.abs(dx - rw) < 0.6 / ppb && dz <= rh) || (Math.abs(dz - rh) < 0.6 / ppb && dx <= rw)) c = GOLD_DIM;
                img.setRGB(i, j, 0xFF000000 | c);
            }
        }
        // 자리 사이와 가운데의 옅은 눈꽃 (펠트보다 조금 밝게)
        String[] flake = {"...#...", ".#.#.#.", "..###..", "#######", "..###..", ".#.#.#.", "...#..."};
        double[][] spots = new double[BlackjackTable.SEATS - 1][];
        for (int s = 0; s < BlackjackTable.SEATS - 1; s++) {
            double a = Math.toRadians((BlackjackTable.SEAT_DEG[s] + BlackjackTable.SEAT_DEG[s + 1]) / 2);
            spots[s] = new double[]{BlackjackTable.SEAT_A * 1.05 * Math.sin(a), BlackjackTable.ZB + BlackjackTable.SEAT_B * 1.05 * Math.cos(a)};
        }
        for (double[] sp : spots) {
            int ci = (int) Math.round((sp[0] - BlackjackTable.FX0) * ppb), cj = (int) Math.round((sp[1] - BlackjackTable.FZ0) * ppb);
            for (int r = 0; r < 7; r++) for (int k = 0; k < 7; k++) {
                if (flake[r].charAt(k) != '#') continue;
                for (int sy = 0; sy < 2; sy++) for (int sx = 0; sx < 2; sx++) {
                    int x = ci - 7 + k * 2 + sx, y = cj - 7 + r * 2 + sy;
                    if (x >= 0 && y >= 0 && x < w && y < h && (img.getRGB(x, y) >>> 24) != 0) img.setRGB(x, y, 0xFF000000 | FELT_LIGHT);
                }
            }
        }
        return img;
    }

    static double ellipse(double x, double z, double a, double b) {
        double u = x / a, v = (z - BlackjackTable.ZB) / b;
        return Math.sqrt(u * u + v * v);
    }

    static int shade(int rgb, double k) {
        int r = (int) Math.max(0, Math.min(255, (rgb >> 16 & 255) * k));
        int g = (int) Math.max(0, Math.min(255, (rgb >> 8 & 255) * k));
        int b = (int) Math.max(0, Math.min(255, (rgb & 255) * k));
        return r << 16 | g << 8 | b;
    }

    // ------------------------------------------------------------------ 아이템 모델 (굵게 줄인 모양)

    record Box(double[] b, int color, String upTex) {}

    static String itemModel() throws Exception {
        List<Box> boxes = new ArrayList<>();
        double s = 1.0 / 8;
        for (double[] r : BlackjackTable.dRows(BlackjackTable.A_OUT - 0.07, BlackjackTable.B_OUT - 0.07, 0, 0, s, true))
            boxes.add(new Box(new double[]{r[0], BlackjackTable.APRON_Y, r[1], r[2], BlackjackTable.TOP - 0.06, r[3]}, BlackjackTable.WALNUT_DARK, null));
        for (double[] r : BlackjackTable.dRows(BlackjackTable.A_OUT, BlackjackTable.B_OUT, BlackjackTable.A_IN, BlackjackTable.B_IN, s, false))
            boxes.add(new Box(new double[]{r[0], BlackjackTable.TOP - 0.06, r[1], r[2], BlackjackTable.RAIL_TOP, r[3]}, BlackjackTable.LEATHER, null));
        boxes.add(new Box(new double[]{BlackjackTable.FX0, BlackjackTable.TOP - 0.06, BlackjackTable.FZ0, BlackjackTable.FX1, BlackjackTable.TOP, BlackjackTable.FZ1},
                BlackjackTable.FELT, "felt"));
        for (int k = 0; k < 4; k++) {
            double[] g = BlackjackTable.LEGS[k];
            double l = BlackjackTable.LEG;
            boxes.add(new Box(new double[]{g[0] - l, 0, g[1] - l, g[0] + l, BlackjackTable.APRON_Y, g[1] + l}, BlackjackTable.WALNUT, null));
        }
        for (RouletteTable.Part p : BlackjackTable.PARTS) {
            boolean snow = p.x0() > -0.5 && p.x1() < 0.5 && p.z1() < BlackjackTable.BACK + 0.01 && p.y1() > BlackjackTable.TOP;
            boolean shoe = p.x0() >= BlackjackTable.SHOE_X0 - 0.01 && p.z1() <= BlackjackTable.SHOE_Z1 + 0.01 && p.y0() >= BlackjackTable.TOP - 0.01;
            double vol = (p.x1() - p.x0()) * (p.y1() - p.y0()) * (p.z1() - p.z0());
            if ((snow || shoe) && vol > 0.0002) boxes.add(new Box(new double[]{p.x0(), p.y0(), p.z0(), p.x1(), p.y1(), p.z1()}, p.color(), null));
        }
        for (RouletteTable.Part p : BlackjackTable.HEAD) {
            double vol = (p.x1() - p.x0()) * (p.y1() - p.y0()) * (p.z1() - p.z0());
            if (vol > 0.00005) boxes.add(new Box(new double[]{p.x0(), p.y0(), p.z0(), p.x1(), p.y1(), p.z1()}, p.color(), null));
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
        write(img, "textures/item/blackjack_table.png");
        System.out.println("item model: " + boxes.size() + " elements, " + slots.size() + " colors");
        return "{\n \"parent\": \"minecraft:block/block\",\n \"textures\": {\n  \"t\": \"newyearcountdown:item/blackjack_table\",\n"
                + "  \"felt\": \"newyearcountdown:item/blackjack_table_felt\",\n  \"particle\": \"minecraft:block/dark_oak_planks\"\n },\n"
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
