package dev.newyear.countdown.ai.agent;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.newyear.countdown.ai.AiConfig;
import dev.newyear.countdown.ai.openai.TextureImages;
import dev.newyear.countdown.ai.script.Textures;
import dev.newyear.countdown.ai.script.lang.ScriptError;
import dev.newyear.countdown.fireworks.FwArt;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import javax.imageio.ImageIO;

/**
 * save_photo_texture 도구: 이번 대답에 붙은 사진을 작은 픽셀 그림(세계 텍스처)으로 바꿔 둔다.
 * 아이템 모습·디스플레이·HUD 아이콘·그림 불꽃(fireworks picture)에 쓸 수 있고, 사진 자체는 남기지 않는다.
 */
final class PhotoTexture {
    private PhotoTexture() {}

    static JsonElement save(Tools.Ctx ctx, String name, int pixels) {
        String dataUrl = ctx.req.image();
        if (dataUrl == null) throw new Tools.ToolError("This turn has no attached photo");
        if (pixels != 16 && pixels != 32 && pixels != 48 && pixels != 64) throw new Tools.ToolError("pixels must be 16, 32, 48 or 64");
        String id;
        try {
            id = Textures.normalize(name);
        } catch (ScriptError e) {
            throw new Tools.ToolError(e.getMessage());
        }
        Textures.Def old = ctx.eng.state().textures.get(id);
        if (old != null) throw new Tools.ToolError("Texture name '" + id + "' is taken; pick another name");
        if (ctx.eng.state().textures.size() >= AiConfig.get().maxDynamicTextures) throw new Tools.ToolError("Server texture limit reached");
        BufferedImage photo = decode(dataUrl);
        boolean[] removed = new boolean[1];
        BufferedImage sprite = cutOut(photo, removed);
        Textures.Def d;
        try {
            d = TextureImages.pixelate(sprite, id, pixels, false);
        } catch (IOException e) {
            throw new Tools.ToolError("Could not turn the photo into a texture: " + e.getMessage());
        }
        d.owner = ctx.playerUuid();
        d.wishId = ctx.wish == null ? null : ctx.wish.id;
        d.created = System.currentTimeMillis();
        if (!Textures.valid(d)) throw new Tools.ToolError("Photo texture came out invalid");
        ctx.eng.persistTexture(d);
        ctx.eng.state().textures.put(d.id, d);
        ctx.eng.ui().broadcastTexture(d);
        JsonObject out = new JsonObject();
        out.addProperty("texture", d.id);
        out.addProperty("width", d.w);
        out.addProperty("height", d.h);
        out.addProperty("background_removed", removed[0]);
        return out;
    }

    private static BufferedImage decode(String dataUrl) {
        int comma = dataUrl.indexOf(',');
        if (!dataUrl.startsWith("data:image/") || comma < 0) throw new Tools.ToolError("Attached photo is not readable");
        try {
            byte[] bytes = Base64.getDecoder().decode(dataUrl.substring(comma + 1));
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
            if (img == null) throw new Tools.ToolError("Attached photo is not readable");
            return img;
        } catch (IOException | IllegalArgumentException e) {
            throw new Tools.ToolError("Attached photo is not readable");
        }
    }

    /** 단색 배경이면 지우고, 남은 부분을 정사각형 가운데에 둔 투명 그림 (늘어나지 않게). */
    static BufferedImage cutOut(BufferedImage photo, boolean[] removed) {
        BufferedImage img = FwArt.fitArgb(photo, 256);
        int w = img.getWidth(), h = img.getHeight();
        int[] argb = img.getRGB(0, 0, w, h, null, 0, w);
        boolean[] fg = FwArt.foreground(argb, w, h);
        int x0 = w, x1 = -1, y0 = h, y1 = -1, kept = 0;
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int i = y * w + x;
            if (!fg[i]) {
                argb[i] = 0;
                continue;
            }
            kept++;
            x0 = Math.min(x0, x);
            x1 = Math.max(x1, x);
            y0 = Math.min(y0, y);
            y1 = Math.max(y1, y);
        }
        if (x1 < 0) throw new Tools.ToolError("The photo looks empty");
        removed[0] = kept < w * h;
        img.setRGB(0, 0, w, h, argb, 0, w);
        int bw = x1 - x0 + 1, bh = y1 - y0 + 1, side = Math.max(bw, bh);
        // 배경을 지웠으면 가장자리에 한 칸만큼 여백 (아이템 그림처럼)
        int pad = removed[0] ? Math.max(1, side / 16) : 0;
        BufferedImage sq = new BufferedImage(side + pad * 2, side + pad * 2, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = sq.createGraphics();
        g.drawImage(img.getSubimage(x0, y0, bw, bh), pad + (side - bw) / 2, pad + (side - bh) / 2, null);
        g.dispose();
        return sq;
    }
}
