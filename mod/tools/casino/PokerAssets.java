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
 * 포커 테이블 에셋 생성기 (BlackjackAssets 처럼 모드 클래스를 클래스패스에 두고 실행):
 *   textures/entity/casino/poker_felt.png      타원 펠트 (1px = 1/64 블록, 타원 밖은 투명): 난간 안 금 테 줄, 베팅 줄(자리 앞 호),
 *                                               공용 카드 다섯 자리, 딜러 카드 두 자리(카지노 홀덤), 팟 동그라미, 옅은 눈꽃
 *   textures/item/poker_table(_felt).png      아이템 모델용 팔레트와 펠트
 *   models/item/poker_table.json, items/poker_table.json, models/block/poker_table.json, blockstates/poker_table(_part).json
 * 펠트 글(게임 이름·블라인드)은 테이블 규칙에 따라 바뀌므로 렌더러가 쓴다.
 */
public class PokerAssets {
    static final Path ASSETS = Path.of("src/main/resources/assets/newyearcountdown");
    static final int FELT = 0x17505A, FELT_DARK = 0x12434C, FELT_LIGHT = 0x226672, GOLD = 0xE8C46A, GOLD_DIM = 0xB8913A;

    public static void main(String[] args) throws Exception {
        BufferedImage felt = felt();
        write(felt, "textures/entity/casino/poker_felt.png");
        write(scale(felt, 96, 50), "textures/item/poker_table_felt.png");
        text("models/item/poker_table.json", itemModel());
        text("items/poker_table.json", "{\n \"model\": {\n  \"type\": \"minecraft:model\",\n  \"model\": \"newyearcountdown:item/poker_table\"\n }\n}\n");
        text("models/block/poker_table.json", "{ \"textures\": { \"particle\": \"minecraft:block/dark_oak_planks\" } }\n");
        String state = "{ \"variants\": { \"\": { \"model\": \"newyearcountdown:block/poker_table\" } } }\n";
        text("blockstates/poker_table.json", state);
        text("blockstates/poker_table_part.json", state);
        System.out.println("felt " + felt.getWidth() + "x" + felt.getHeight() + ", " + PokerTable.partCells().size() + " part cells, "
                + PokerTable.PARTS.size() + " parts + " + PokerTable.HEAD.size() + " head parts");
    }

    // ------------------------------------------------------------------ 펠트

    static double ellipse(double x, double z, double a, double b) {
        double u = x / a, v = z / b;
        return Math.sqrt(u * u + v * v);
    }

    /** 타원 (a, b) 까지의 거리 근삿값 (블록, 안이 음수): 선 굵기가 어디서나 같게. */
    static double edist(double x, double z, double a, double b) {
        double e = ellipse(x, z, a, b);
        if (e < 1e-9) return -Math.min(a, b);
        double gx = x / (a * a * e), gz = z / (b * b * e);
        return (e - 1) / Math.sqrt(gx * gx + gz * gz);
    }

    /** 카드 크기 사각 테 (가로 hw, 세로 hh) 위에 있으면 true. */
    static boolean onRect(double x, double z, double cx, double cz, double hw, double hh, double t) {
        double dx = Math.abs(x - cx), dz = Math.abs(z - cz);
        return (Math.abs(dx - hw) < t && dz <= hh + t) || (Math.abs(dz - hh) < t && dx <= hw + t);
    }

    static boolean inRect(double x, double z, double cx, double cz, double hw, double hh) {
        return Math.abs(x - cx) < hw && Math.abs(z - cz) < hh;
    }

    static BufferedImage felt() {
        int w = PokerTable.FELT_W, h = PokerTable.FELT_H, ppb = PokerTable.FELT_PPB;
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Random rng = new Random(2028);
        double margin = 2.0 / ppb, px = 1.0 / ppb;
        double cardHw = PokerTable.CARD_W / 2 + 0.006, cardHh = PokerTable.CARD_H / 2 + 0.006;
        // 베팅 줄: 자리 타원보다 조금 안쪽, 자리가 있는 쪽 (딜러 쪽은 비운다)
        double betA = PokerTable.SEAT_A - 0.2, betB = PokerTable.SEAT_B - 0.2, betSpan = Math.toRadians(PokerTable.SEAT_SPAN + 12);
        for (int j = 0; j < h; j++) {
            for (int i = 0; i < w; i++) {
                double x = PokerTable.FX0 + (i + 0.5) / ppb, z = PokerTable.FZ0 + (j + 0.5) / ppb;
                if (!PokerTable.inE(x, z, PokerTable.A_IN + margin, PokerTable.B_IN + margin)) continue;
                int c = shade(FELT, 1 + (rng.nextDouble() - 0.5) * 0.06);
                // 난간 안쪽 금 테 줄
                if (Math.abs(edist(x, z, PokerTable.A_IN - 0.07, PokerTable.B_IN - 0.07)) < 0.75 * px) c = GOLD_DIM;
                // 베팅 줄 (호)
                double th = Math.atan2(x, z);
                if (Math.abs(th) < betSpan && Math.abs(edist(x, z, betA, betB)) < 0.75 * px) c = GOLD;
                // 공용 카드 다섯 자리: 안은 조금 짙게, 금 테
                for (int k = 0; k < 5; k++) {
                    double[] p = PokerTable.boardPos(k);
                    if (inRect(x, z, p[0], p[1], cardHw, cardHh)) c = shade(FELT_DARK, 1 + (rng.nextDouble() - 0.5) * 0.05);
                    if (onRect(x, z, p[0], p[1], cardHw, cardHh, 0.6 * px)) c = k < 3 ? GOLD : GOLD_DIM;
                }
                // 딜러 카드 두 자리 (카지노 홀덤): 옅은 테 하나로 둘러
                double[] d0 = PokerTable.dealerCard(0), d1 = PokerTable.dealerCard(1);
                double dcx = (d0[0] + d1[0]) / 2, dhw = Math.abs(d1[0] - d0[0]) / 2 + cardHw;
                if (onRect(x, z, dcx, d0[1], dhw, cardHh, 0.5 * px)) c = GOLD_DIM;
                // 팟 자리: 옅은 동그라미
                double dp = Math.hypot(x - PokerTable.POT_X, z - PokerTable.POT_Z - 0.03);
                if (Math.abs(dp - 0.17) < 0.5 * px) c = GOLD_DIM;
                img.setRGB(i, j, 0xFF000000 | c);
            }
        }
        // 자리 사이의 옅은 눈꽃 (펠트보다 조금 밝게), 가운데 양옆에도 하나씩
        String[] flake = {"...#...", ".#.#.#.", "..###..", "#######", "..###..", ".#.#.#.", "...#..."};
        List<double[]> spots = new ArrayList<>();
        for (int s = 0; s + 1 < PokerTable.SEATS; s++) {
            double[] a = PokerTable.seat(s), b = PokerTable.seat(s + 1);
            double mx = (a[0] + b[0]) / 2, mz = (a[1] + b[1]) / 2;
            double k = 1.08 / Math.max(0.01, ellipse(mx, mz, PokerTable.SEAT_A, PokerTable.SEAT_B));
            spots.add(new double[]{mx * k, mz * k});
        }
        spots.add(new double[]{-0.72, PokerTable.BOARD_Z});
        spots.add(new double[]{0.72, PokerTable.BOARD_Z});
        for (double[] sp : spots) {
            int ci = (int) Math.round((sp[0] - PokerTable.FX0) * ppb), cj = (int) Math.round((sp[1] - PokerTable.FZ0) * ppb);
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
        for (double[] r : PokerTable.eRows(PokerTable.A_OUT - 0.07, PokerTable.B_OUT - 0.07, 0, 0, s))
            boxes.add(new Box(new double[]{r[0], PokerTable.APRON_Y, r[1], r[2], PokerTable.TOP - 0.06, r[3]}, PokerTable.WALNUT_DARK, null));
        for (double[] r : PokerTable.eRows(PokerTable.A_OUT, PokerTable.B_OUT, PokerTable.A_IN, PokerTable.B_IN, s))
            boxes.add(new Box(new double[]{r[0], PokerTable.TOP - 0.06, r[1], r[2], PokerTable.RAIL_TOP, r[3]}, PokerTable.LEATHER, null));
        boxes.add(new Box(new double[]{PokerTable.FX0, PokerTable.TOP - 0.06, PokerTable.FZ0, PokerTable.FX1, PokerTable.TOP, PokerTable.FZ1},
                PokerTable.FELT, "felt"));
        for (int k = 0; k < 4; k++) {
            double[] g = PokerTable.LEGS[k];
            double l = PokerTable.LEG;
            boxes.add(new Box(new double[]{g[0] - l, 0, g[1] - l, g[0] + l, PokerTable.APRON_Y, g[1] + l}, PokerTable.WALNUT, null));
        }
        for (RouletteTable.Part p : PokerTable.PARTS) {
            boolean snow = p.x0() > -0.5 && p.x1() < 0.5 && p.z1() < -PokerTable.B_OUT + 0.05 && p.y1() > PokerTable.TOP;
            boolean sign = p.x1() <= PokerTable.SIGN_X1 + 0.01 && p.z0() >= PokerTable.SIGN_Z - 0.2 && p.y0() >= PokerTable.SIGN_Y0 - 0.05;
            double vol = (p.x1() - p.x0()) * (p.y1() - p.y0()) * (p.z1() - p.z0());
            if ((snow || sign) && vol > 0.0002) boxes.add(new Box(new double[]{p.x0(), p.y0(), p.z0(), p.x1(), p.y1(), p.z1()}, p.color(), null));
        }
        for (RouletteTable.Part p : PokerTable.HEAD) {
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
        write(img, "textures/item/poker_table.png");
        System.out.println("item model: " + boxes.size() + " elements, " + slots.size() + " colors");
        return "{\n \"parent\": \"minecraft:block/block\",\n \"textures\": {\n  \"t\": \"newyearcountdown:item/poker_table\",\n"
                + "  \"felt\": \"newyearcountdown:item/poker_table_felt\",\n  \"particle\": \"minecraft:block/dark_oak_planks\"\n },\n"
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
