import dev.newyear.countdown.casino.BaccaratRules;
import dev.newyear.countdown.casino.BaccaratTable;
import dev.newyear.countdown.casino.BlackjackTable;
import dev.newyear.countdown.casino.CasinoStyle;
import dev.newyear.countdown.casino.ChinchiroTable;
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
 * TableKind 테이블(바카라·친치로) 에셋 생성기 (모드 클래스와 마인크래프트를 클래스패스에 두고 실행):
 *   textures/entity/casino/baccarat_felt.png     반달 펠트 (1px = 1/64 블록): 다 함께 거는 칸 다섯(파랑·빨강·초록)과 두 손의 카드 자리
 *   textures/entity/casino/baccarat_road.png     전적판의 표시 셋: 동그라미 · 빗금 · 점 (흰색, 렌더러가 물들인다)
 *   textures/entity/casino/chinchiro_felt.png    둥근 다다미: 반 장짜리 돗자리를 엇갈려 깔고, 사발 밑에 붉은 방석, 자리마다 칩·주사위 자리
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

    /** tex = 그림을 붙이는 면이 있으면 그 그림 (top 은 윗면, board 는 앞면, dice 는 여섯 면). */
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

    static List<Box> chinchiroBoxes() {
        List<Box> l = new ArrayList<>();
        double s = 1.0 / 8, top = ChinchiroTable.TOP;
        for (double[] r : PokerTable.eRows(ChinchiroTable.R_OUT - 0.07, ChinchiroTable.R_OUT - 0.07, 0, 0, s))
            l.add(new Box(new double[]{r[0], ChinchiroTable.APRON_Y, r[1], r[2], top - 0.06, r[3]}, FarkleTable.WALNUT_DARK, null));
        for (double[] r : PokerTable.eRows(ChinchiroTable.R_OUT, ChinchiroTable.R_OUT, ChinchiroTable.R_IN, ChinchiroTable.R_IN, s))
            l.add(new Box(new double[]{r[0], top - 0.06, r[1], r[2], ChinchiroTable.RAIL_TOP, r[3]}, FarkleTable.LEATHER, null));
        l.add(new Box(new double[]{ChinchiroTable.F0, top - 0.06, ChinchiroTable.F0, ChinchiroTable.F1, top, ChinchiroTable.F1}, ChinchiroTable.FELT, "top"));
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
                if ("dice".equals(b.tex)) {
                    int face = new int[]{5, 3, 2, 4, 1, 6}[a];
                    el.append("\"texture\":\"#dice\",\"uv\":").append(String.format(Locale.ROOT, "[%.3f,0,%.3f,8]}", (face - 1) * 16 / 6.0, face * 16 / 6.0));
                } else if ("top".equals(b.tex) && a == 4 || "board".equals(b.tex) && a == 2) el.append("\"texture\":\"#").append(b.tex).append("\",\"uv\":[0,0,16,16]}");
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
        text("models/item/" + id + ".json", "{\n \"parent\": \"minecraft:block/block\",\n \"textures\": {\n" + tex + "  \"particle\": \"minecraft:block/dark_oak_planks\"\n },\n \"elements\": [\n" + el + "\n ]\n}\n");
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
