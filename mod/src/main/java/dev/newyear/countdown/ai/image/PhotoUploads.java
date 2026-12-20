package dev.newyear.countdown.ai.image;

import java.awt.image.BufferedImage;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 플레이어가 소원 대화에 붙인 사진 조각을 모은다 (서버 스레드). 조각이 다 모이면 다시 디코드해 크기를 확인하고
 * JPEG 로 새로 만들어(메타데이터 제거) 그 플레이어의 다음 대화 한 번에만 붙인다. 디스크에는 저장하지 않는다.
 */
public final class PhotoUploads {
    /** 대화 메시지보다 먼저 온 사진은 이 시간 안에 온 메시지에만 붙는다. */
    public static final long READY_FOR_MS = 120_000;

    public record Ready(String dataUrl, int width, int height, long at) {}

    private static final class Upload {
        final int id, total;
        final byte[][] parts;
        int received, bytes;

        Upload(int id, int total) {
            this.id = id;
            this.total = total;
            this.parts = new byte[total][];
        }
    }

    private final Map<UUID, Upload> uploads = new HashMap<>();
    private final Map<UUID, Ready> ready = new HashMap<>();

    /** @return 사진이 완성되어 받아들여지면 true. 잘못된 조각은 그 업로드를 버린다. */
    public synchronized boolean chunk(UUID player, int id, int index, int total, byte[] data, long now) {
        if (total < 1 || total > WishPhoto.MAX_CHUNKS || index < 0 || index >= total || data == null
                || data.length == 0 || data.length > WishPhoto.CHUNK_BYTES) {
            uploads.remove(player);
            return false;
        }
        Upload u = uploads.get(player);
        if (u == null || u.id != id || u.total != total) {
            if (index != 0) return false;   // 새 업로드는 첫 조각부터
            u = new Upload(id, total);
            uploads.put(player, u);
            ready.remove(player);
        }
        if (u.parts[index] != null) return false;
        u.parts[index] = data;
        u.received++;
        u.bytes += data.length;
        if (u.received < u.total) return false;
        uploads.remove(player);
        byte[] all = new byte[u.bytes];
        int at = 0;
        for (byte[] p : u.parts) {
            System.arraycopy(p, 0, all, at, p.length);
            at += p.length;
        }
        BufferedImage img = WishPhoto.decode(all, WishPhoto.MAX_SOURCE_SIDE);
        if (img == null) return false;
        BufferedImage fitted = WishPhoto.fit(img, WishPhoto.MAX_SIDE);
        byte[] jpeg = WishPhoto.jpeg(fitted, WishPhoto.JPEG_QUALITY);
        ready.put(player, new Ready("data:image/jpeg;base64," + Base64.getEncoder().encodeToString(jpeg),
                fitted.getWidth(), fitted.getHeight(), now));
        return true;
    }

    /** 이 플레이어의 완성된 사진을 꺼낸다 (한 번만). 오래됐으면 버린다. */
    public synchronized Ready take(UUID player, long now) {
        Ready r = ready.remove(player);
        return r == null || now - r.at() > READY_FOR_MS ? null : r;
    }

    public synchronized void forget(UUID player) {
        uploads.remove(player);
        ready.remove(player);
    }
}
