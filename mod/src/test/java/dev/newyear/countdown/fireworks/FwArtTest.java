package dev.newyear.countdown.fireworks;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FwArtTest {
    private static final Site SITE = new Site(0, 64, 0, 0f);

    @Test
    void dotsRoundTrip() {
        FwDots d = new FwDots(3, new byte[]{-5, 0, 7}, new byte[]{2, -3, 0}, new int[]{0xFF0000, 0x00FF80, 0x123456});
        FwDots back = FwDots.decode(d.encode());
        assertEquals(3, back.n);
        assertArrayEquals(d.x, back.x);
        assertArrayEquals(d.y, back.y);
        assertArrayEquals(d.rgb, back.rgb);
        FwDots mono = FwDots.decode(new FwDots(2, new byte[]{1, 2}, new byte[]{3, 4}, null).encode());
        assertNull(mono.rgb);
        assertThrows(IllegalArgumentException.class, () -> FwDots.decode("AQAF"));
    }

    @Test
    void koreanTextIsBakedIntoDots() throws Exception {
        String json = "{\"cues\":[{\"t\":3,\"type\":\"shape\",\"text\":\"새해 복\",\"color\":\"gold\"},{\"t\":4,\"type\":\"shape\",\"text\":\"2027\"}]}";
        List<String> notes = new ArrayList<>();
        String baked = FwArt.bake(json, null, null, notes);
        if (FwArt.text("새해 복") == null) return;   // 한글 글꼴이 없는 환경
        assertTrue(notes.isEmpty(), notes.toString());
        ShowScript s = ShowScript.parse(baked);
        Cue ko = s.cues.get(0), en = s.cues.get(1);
        assertNotNull(ko.dots);
        assertNull(ko.text, "old clients must not see Korean text");
        assertTrue(ko.dots.n > 40 && ko.dots.n <= FwDots.MAX, "dots " + ko.dots.n);
        // 점 글꼴로 그릴 수 있는 글자는 그대로 둔다
        assertNull(en.dots);
        assertEquals("2027", en.text);
        Shell sh = Shell.build(ko, SITE, 7, 1, 0);
        assertTrue(Double.isFinite(sh.boundR) && sh.boundR > 0);
    }

    @Test
    void pictureKeepsColoursAndDropsPlainBackground() {
        BufferedImage img = new BufferedImage(200, 120, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, 200, 120);
        g.setColor(new Color(220, 30, 30));
        g.fillOval(20, 20, 70, 70);
        g.setColor(new Color(30, 90, 230));
        g.fillRect(120, 30, 50, 60);
        g.dispose();
        FwDots d = FwArt.image(img, 40);
        assertNotNull(d);
        assertNotNull(d.rgb);
        int red = 0, blue = 0;
        for (int c : d.rgb) {
            int r = (c >> 16) & 255, b = c & 255;
            assertFalse(r > 200 && b > 200 && ((c >> 8) & 255) > 200, "white background must be removed");
            if (r > 150 && b < 100) red++;
            if (b > 150 && r < 100) blue++;
        }
        assertTrue(red > 50 && blue > 50, red + " red, " + blue + " blue");
        assertTrue(d.n <= FwDots.MAX);
    }

    @Test
    void darkLineArtUsesTheCueColour() {
        BufferedImage img = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.BLACK);
        g.fillRect(10, 10, 44, 6);
        g.fillRect(10, 30, 44, 6);
        g.dispose();
        FwDots d = FwArt.image(img, 32);
        assertNotNull(d);
        assertNull(d.rgb, "black strokes would be invisible at night");
    }

    @Test
    void picturesAreResolvedAndShowParses() throws Exception {
        int[] argb = new int[16 * 16];
        for (int i = 0; i < argb.length; i++) if ((i % 16) > 3 && (i % 16) < 12) argb[i] = 0xFFFFCC00;
        FwDots sprite = FwArt.pixels(16, 16, argb);
        String json = "{\"cues\":[{\"t\":3,\"picture\":\"star_sprite\"},{\"t\":5,\"picture\":\"missing\"}]}";
        List<String> notes = new ArrayList<>();
        String baked = FwArt.bake(json, n -> n.equals("star_sprite") ? sprite : null, null, notes);
        assertEquals(1, notes.size());
        ShowScript s = ShowScript.parse(baked);
        assertEquals(ShellType.SHAPE, s.cues.get(0).type);
        assertEquals(sprite.n, s.cues.get(0).dots.n);
        // 큰 그림은 크기를 주지 않으면 칸 수에 맞춰 커진다
        assertTrue(s.cues.get(0).radius() >= ShellType.SHAPE.size);
        Shell sh = Shell.build(s.cues.get(0), SITE, 3, 0, 0);
        assertTrue(sh.boundR > 0);
    }
}
