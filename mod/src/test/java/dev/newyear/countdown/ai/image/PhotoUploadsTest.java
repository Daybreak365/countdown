package dev.newyear.countdown.ai.image;

import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Arrays;
import java.util.Base64;
import java.util.Random;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class PhotoUploadsTest {
    private static final UUID PLAYER = UUID.randomUUID();

    private static BufferedImage noisy(int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Random r = new Random(7);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) img.setRGB(x, y, 0xFF000000 | r.nextInt(0xFFFFFF));
        return img;
    }

    private static void send(PhotoUploads up, int id, byte[] data) {
        int total = WishPhoto.chunks(data.length);
        for (int i = 0; i < total; i++) {
            int from = i * WishPhoto.CHUNK_BYTES;
            up.chunk(PLAYER, id, i, total, Arrays.copyOfRange(data, from, Math.min(data.length, from + WishPhoto.CHUNK_BYTES)), 1000);
        }
    }

    @Test void screenshotsShrinkToTheLowDetailSizeAndCostFewTokens() {
        BufferedImage fitted = WishPhoto.fit(noisy(1920, 1080), WishPhoto.MAX_SIDE);
        assertEquals(512, fitted.getWidth());
        assertEquals(288, fitted.getHeight());
        assertEquals(BufferedImage.TYPE_INT_RGB, fitted.getType());
        assertEquals(173, WishPhoto.estimatedTokens(512, 288));
        assertEquals(308, WishPhoto.estimatedTokens(512, 512));
        BufferedImage small = WishPhoto.fit(noisy(100, 40), WishPhoto.MAX_SIDE);
        assertEquals(100, small.getWidth(), "small pictures are not enlarged");
    }

    @Test void chunksAreReassembledReencodedAndUsedOnce() throws Exception {
        byte[] jpeg = WishPhoto.jpeg(WishPhoto.fit(noisy(700, 500), WishPhoto.MAX_SIDE), WishPhoto.JPEG_QUALITY);
        assertTrue(WishPhoto.chunks(jpeg.length) > 1, "the test picture needs several chunks");
        PhotoUploads up = new PhotoUploads();
        send(up, 1, jpeg);
        PhotoUploads.Ready r = up.take(PLAYER, 2000);
        assertNotNull(r);
        assertEquals(512, r.width());
        assertTrue(r.dataUrl().startsWith("data:image/jpeg;base64,"));
        BufferedImage back = ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(r.dataUrl().substring(23))));
        assertEquals(r.height(), back.getHeight());
        assertNull(up.take(PLAYER, 2000), "a photo belongs to one message only");
    }

    @Test void staleHalfOversizedAndBogusUploadsAreDropped() {
        PhotoUploads up = new PhotoUploads();
        send(up, 1, WishPhoto.png(noisy(64, 64)));
        assertNull(up.take(PLAYER, 1000 + PhotoUploads.READY_FOR_MS + 1), "too old for the next message");

        assertFalse(up.chunk(PLAYER, 2, 0, 2, new byte[10], 0));
        assertNull(up.take(PLAYER, 0), "half an upload is nothing");

        assertFalse(up.chunk(PLAYER, 3, 0, 1, "not an image".getBytes(), 0));
        assertFalse(up.chunk(PLAYER, 4, 0, WishPhoto.MAX_CHUNKS + 1, new byte[10], 0));
        assertFalse(up.chunk(PLAYER, 5, 0, 1, new byte[WishPhoto.CHUNK_BYTES + 1], 0));

        send(up, 6, WishPhoto.png(new BufferedImage(WishPhoto.MAX_SOURCE_SIDE + 1, 8, BufferedImage.TYPE_INT_RGB)));
        assertNull(up.take(PLAYER, 1000), "pictures above the decode limit are refused before decoding");
    }
}
