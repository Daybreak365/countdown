import dev.newyear.countdown.casino.RouletteTable;
import dev.newyear.countdown.fishing.FishStall;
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
 * 어판장 아이템 모델·블록 상태 생성기. mod 폴더에서 실행 (클래스패스에 build/classes/java/main 과 마인크래프트):
 *
 *   textures/item/fish_market.png, models/item/fish_market.json, items/fish_market.json, models/block/fish_market.json, blockstates/fish_market(_part).json
 *
 * 게임 코드의 FishStall.PARTS 를 그대로 읽어 작은 모형을 만든다.
 */
public class FishAssets {
    static final Path ASSETS = Path.of("src/main/resources/assets/newyearcountdown");

    record Box(double[] b, int color) {}

    public static void main(String[] args) throws Exception {
        List<Box> boxes = new ArrayList<>();
        List<RouletteTable.Part> all = new ArrayList<>(FishStall.PARTS);
        all.addAll(FishStall.HEAD);
        for (RouletteTable.Part p : all) {
            double x = p.x1() - p.x0(), y = p.y1() - p.y0(), z = p.z1() - p.z0();
            if (x * y * z < 0.00025 && Math.min(x, Math.min(y, z)) < 0.035) continue;
            boxes.add(new Box(new double[] {p.x0(), p.y0(), p.z0(), p.x1(), p.y1(), p.z1()}, p.color() & 0xFFFFFF));
        }
        // 얼음 위의 물고기 (납작한 상자 셋씩)와 저울 접시
        int[] fish = {0x8FB6CC, 0xE08A5A, 0xB9C4CE, 0x6F8FA8, 0xE8C46A, 0x9AA8B4};
        for (int i = 0; i < FishStall.SPOTS; i++) {
            double[] s = FishStall.spot(i);
            double y = FishStall.iceY(s[1]);
            boxes.add(new Box(new double[] {s[0] - 0.13, y - 0.02, s[1] - 0.055, s[0] + 0.08, y + 0.05, s[1] + 0.055}, fish[i]));
            boxes.add(new Box(new double[] {s[0] + 0.10, y - 0.01, s[1] - 0.06, s[0] + 0.17, y + 0.035, s[1] + 0.06}, fish[i]));
        }
        boxes.add(new Box(new double[] {FishStall.SCALE_X - 0.155, FishStall.PAN_Y, FishStall.SCALE_Z - 0.125, FishStall.SCALE_X + 0.155, FishStall.PAN_Y + 0.03,
                FishStall.SCALE_Z + 0.125}, 0xE8C46A));
        double minX = 1e9, maxX = -1e9, minZ = 1e9, maxZ = -1e9, maxY = 0;
        for (Box b : boxes) {
            minX = Math.min(minX, b.b[0]);
            maxX = Math.max(maxX, b.b[3]);
            minZ = Math.min(minZ, b.b[2]);
            maxZ = Math.max(maxZ, b.b[5]);
            maxY = Math.max(maxY, b.b[4]);
        }
        double k = 16 / Math.max(Math.max(maxX - minX, maxZ - minZ), maxY), ox = (minX + maxX) / 2, oz = (minZ + maxZ) / 2;
        Map<Integer, Integer> slots = new LinkedHashMap<>();
        StringBuilder el = new StringBuilder();
        for (Box b : boxes) {
            int slot = slots.computeIfAbsent(b.color & 0xFCFCFC, c -> slots.size());
            if (slot >= 256) throw new IllegalStateException("색이 256 가지를 넘는다");
            double[] f = {8 + (b.b[0] - ox) * k, b.b[1] * k, 8 + (b.b[2] - oz) * k, 8 + (b.b[3] - ox) * k, b.b[4] * k, 8 + (b.b[5] - oz) * k};
            for (int a = 0; a < 3; a++) if (f[a + 3] - f[a] < 0.12) f[a + 3] = f[a] + 0.12;
            if (!el.isEmpty()) el.append(",\n");
            el.append(String.format(Locale.ROOT, "  {\"from\":[%.3f,%.3f,%.3f],\"to\":[%.3f,%.3f,%.3f],\"faces\":{", f[0], f[1], f[2], f[3], f[4], f[5]));
            String uv = String.format(Locale.ROOT, "[%.2f,%.2f,%.2f,%.2f]", slot % 16 + 0.25, slot / 16 + 0.25, slot % 16 + 0.75, slot / 16 + 0.75);
            String[] faces = {"north", "east", "south", "west", "up", "down"};
            for (int a = 0; a < 6; a++) el.append(a > 0 ? "," : "").append('"').append(faces[a]).append("\":{\"texture\":\"#t\",\"uv\":").append(uv).append("}");
            el.append("}}");
        }
        BufferedImage img = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int i = 0; i < 256; i++) img.setRGB(i % 16, i / 16, 0xFF000000);
        for (Map.Entry<Integer, Integer> e : slots.entrySet()) img.setRGB(e.getValue() % 16, e.getValue() / 16, 0xFF000000 | e.getKey());
        ImageIO.write(img, "png", ASSETS.resolve("textures/item/fish_market.png").toFile());
        text("models/item/fish_market.json", "{\n \"parent\": \"minecraft:block/block\",\n \"textures\": {\n  \"t\": \"newyearcountdown:item/fish_market\",\n"
                + "  \"particle\": \"minecraft:block/dark_oak_planks\"\n },\n \"elements\": [\n" + el + "\n ]\n}\n");
        text("items/fish_market.json", "{\n \"model\": {\n  \"type\": \"minecraft:model\",\n  \"model\": \"newyearcountdown:item/fish_market\"\n }\n}\n");
        text("models/block/fish_market.json", "{ \"textures\": { \"particle\": \"minecraft:block/dark_oak_planks\" } }\n");
        String state = "{ \"variants\": { \"\": { \"model\": \"newyearcountdown:block/fish_market\" } } }\n";
        text("blockstates/fish_market.json", state);
        text("blockstates/fish_market_part.json", state);
        System.out.println("fish market item model: " + boxes.size() + " elements, " + slots.size() + " colors");
    }

    static void text(String rel, String s) throws Exception {
        Files.writeString(ASSETS.resolve(rel), s, StandardCharsets.UTF_8);
    }
}
