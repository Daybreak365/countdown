package dev.newyear.countdown.ai.image;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;

/**
 * 소원에 붙이는 사진. 클라이언트가 줄여서 보내고, 서버가 다시 확인해 JPEG 로 만들어 AI 에 detail "low" 로 넘긴다.
 * <p>토큰을 아끼는 방법: 긴 변 512px — detail "low" 가 512×512 안으로 줄여서 보므로 이보다 크게 보내도 보는 것은 같고
 * 바이트만 늘어난다. 32px 패치 × 1.2 기준 정사각형 최대 약 308 토큰, 16:9 화면 약 173 토큰. 사진은 붙인 그 턴에만 보내고
 * 대화 기록에는 {@link #MARK} 만 남겨 다음 턴에 다시 보내지 않는다. 서버에 사진을 저장하지도 않는다.
 */
public final class WishPhoto {
    private WishPhoto() {}

    public static final int MAX_SIDE = 512;
    /** 클라이언트→서버 사용자 정의 패킷 한도(32767바이트) 안에 들어가는 조각 크기. */
    public static final int CHUNK_BYTES = 24_000;
    public static final int MAX_CHUNKS = 12;
    /** 서버가 디코드하는 원본의 가로·세로 한도 (작은 파일로 큰 그림을 만드는 압축 폭탄 방지). */
    public static final int MAX_SOURCE_SIDE = 2048;
    public static final float JPEG_QUALITY = 0.85f;
    /** 대화 기록에 남는 표시. 사진 자체는 다음 턴에 다시 보내지 않는다. */
    public static final String MARK = "[사진]";

    private static final Set<String> FORMATS = Set.of("jpeg", "jpg", "png");

    public static int chunks(int bytes) {
        return (bytes + CHUNK_BYTES - 1) / CHUNK_BYTES;
    }

    /** 32px 패치 × 1.2 로 세는 모델에서 이 크기 사진이 쓰는 입력 토큰 (OpenAI 이미지 입력 안내의 계산법). */
    public static int estimatedTokens(int width, int height) {
        return (int) Math.ceil(Math.ceil(width / 32.0) * Math.ceil(height / 32.0) * 1.2);
    }

    /** 긴 변이 maxSide 를 넘지 않게 줄인 불투명 RGB (투명한 곳은 흰색). 반씩 여러 번 줄여 글씨가 덜 뭉개진다. */
    public static BufferedImage fit(BufferedImage src, int maxSide) {
        int w = src.getWidth(), h = src.getHeight();
        double s = Math.min(1.0, maxSide / (double) Math.max(w, h));
        int tw = Math.max(1, (int) Math.round(w * s)), th = Math.max(1, (int) Math.round(h * s));
        BufferedImage cur = src;
        while (cur.getWidth() / 2 >= tw && cur.getHeight() / 2 >= th) cur = resize(cur, cur.getWidth() / 2, cur.getHeight() / 2);
        if (cur.getWidth() != tw || cur.getHeight() != th || cur.getType() != BufferedImage.TYPE_INT_RGB) cur = resize(cur, tw, th);
        return cur;
    }

    private static BufferedImage resize(BufferedImage src, int w, int h) {
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, w, h);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(src, 0, 0, w, h, null);
        } finally {
            g.dispose();
        }
        return out;
    }

    public static byte[] jpeg(BufferedImage rgb, float quality) {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (MemoryCacheImageOutputStream out = new MemoryCacheImageOutputStream(bytes)) {
            writer.setOutput(out);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(quality);
            writer.write(null, new IIOImage(rgb, null, null), param);
        } catch (IOException e) {
            throw new IllegalStateException("JPEG encoding failed", e);
        } finally {
            writer.dispose();
        }
        return bytes.toByteArray();
    }

    public static byte[] png(BufferedImage img) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try {
            if (!ImageIO.write(img, "png", bytes)) throw new IllegalStateException("no PNG writer");
        } catch (IOException e) {
            throw new IllegalStateException("PNG encoding failed", e);
        }
        return bytes.toByteArray();
    }

    /** JPEG·PNG 만, 가로·세로가 maxSide 이하일 때만 디코드한다. 아니면 null. */
    public static BufferedImage decode(byte[] bytes, int maxSide) {
        if (bytes == null || bytes.length == 0) return null;
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (in == null) return null;
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) return null;
            ImageReader reader = readers.next();
            try {
                if (!FORMATS.contains(reader.getFormatName().toLowerCase(Locale.ROOT))) return null;
                reader.setInput(in, true, true);
                int w = reader.getWidth(0), h = reader.getHeight(0);
                if (w <= 0 || h <= 0 || w > maxSide || h > maxSide) return null;
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
