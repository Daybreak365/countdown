package dev.newyear.countdown.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.Lottery;
import dev.newyear.countdown.casino.LotteryRules;
import dev.newyear.countdown.casino.LotteryTicketItem;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.sdl.SDLMouse;

/**
 * 복권 긁는 화면. 손에 든 복권을 크게 펼쳐 두고, 왼쪽 단추를 꾹 누른 채 끌면 동전이 은박을 벗긴다.
 *
 * 은박은 칸마다 따로 그린 동적 텍스처 (복권 단위당 COAT 픽셀). 칸의 AUTO 만큼이 벗겨지면 나머지는 저절로 떨어지고,
 * 그 칸이 드러났다고 서버에 알린다 (서버는 아이템에 적고, 다 긁으면 장부에 적는다). 반쯤 긁다 닫은 은박은 이 게임을 켜 둔 동안 기억한다.
 * SHIFT 를 누른 채 누르면 남은 칸을 차례로 한꺼번에 벗긴다.
 *
 * 두근거림: 눈꽃은 같은 금액 둘, 붉은 양은 마지막 한 칸, 빙고는 한 칸 모자란 줄이 생길 때 심장 소리가 난다.
 */
public class ScratchScreen extends Screen {
    private static final String K = "casino.newyearcountdown.lottery.";
    /** 은박 픽셀 / 복권 단위. */
    private static final int COAT = 3;
    /** 동전 반지름 (복권 단위). */
    private static final float BRUSH = 4.4f;
    /** 칸의 이만큼이 벗겨지면 나머지는 저절로 떨어진다. */
    private static final float AUTO = 0.6f;
    /** SHIFT 로 한꺼번에 벗길 때 칸 사이 간격 (ms). */
    private static final long AUTO_STEP = 140;
    private static final Identifier ICONS = ModReg.id("textures/gui/lottery/icons.png");
    /** 작은 그림 한 칸의 픽셀 (icons.png 는 여덟 칸 가로줄). */
    private static final int ICON = 64;
    private static final int ICON_SHEEP = 0, ICON_BELL = 1, ICON_FLAKE = 2, ICON_STAMP = 3, ICON_COIN = 4, ICON_STAR = 5;
    private static final int GOLD = 0xFFE8C46A, GOLD_LIGHT = 0xFFFFF1B8, INK = 0xFF22201C, RED = 0xFFC0303A, MUTED = 0xFFB8B0A0;
    private static final int[] SNOW_COLOR = {0xFF4A6FA5, 0xFF2E8B7A, 0xFF3D8C40, 0xFF7B3FA0, 0xFFC0303A};

    /** 반쯤 긁은 은박 (발행 번호 → 픽셀). 이 게임을 켜 둔 동안만. */
    private static final Map<Long, byte[]> CACHE = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, byte[]> e) {
            return size() > 24;
        }
    };
    private static int serial;

    private final InteractionHand hand;
    private LotteryTicketItem.Data data;
    private final int type, w, h, cw, ch, cells;
    /** 은박 픽셀: 1 = 덮임. */
    private final byte[] coat;
    /** 픽셀의 칸 번호, -1 = 은박 없는 자리. */
    private final byte[] owner;
    /** 은박 픽셀 색 (ARGB). */
    private final int[] base;
    private final int[] total, left;
    private final int[][] rect;
    private int revealed;
    private final long[] popAt;
    private final long[] stampAt = new long[LotteryRules.CARD];
    private int lines, near;
    private long finishAt;
    private boolean wasDone;

    private NativeImage image;
    private DynamicTexture texture;
    private Identifier textureId;
    private boolean dirty;

    private float scale = 2f;
    private int ox, oy;
    private boolean scratching;
    private double lastX = Double.NaN, lastY;
    private long lastMove, lastSound;
    private float tilt;
    private final List<Integer> autoQueue = new ArrayList<>();
    private long autoNext;
    private final List<Fleck> flecks = new ArrayList<>();
    private final Random rng = new Random();
    private long lastFrame;

    private static final class Fleck {
        float x, y, vx, vy, life, max, size, spin;
        int color;
        boolean confetti;
    }

    public ScratchScreen(InteractionHand hand, LotteryTicketItem.Data data) {
        super(Component.translatable("item.newyearcountdown.lottery_" + LotteryRules.IDS[data.type()]));
        this.hand = hand;
        this.data = data;
        this.type = data.type();
        this.w = LotteryRules.W[type];
        this.h = LotteryRules.H[type];
        this.cw = w * COAT;
        this.ch = h * COAT;
        this.cells = LotteryRules.CELLS[type];
        coat = new byte[cw * ch];
        owner = new byte[cw * ch];
        base = new int[cw * ch];
        total = new int[cells];
        left = new int[cells];
        rect = new int[cells][];
        popAt = new long[cells];
        java.util.Arrays.fill(owner, (byte) -1);
        buildCoat();
        byte[] cached;
        synchronized (CACHE) {
            cached = CACHE.get(data.id());
        }
        if (cached != null && cached.length == coat.length) {
            System.arraycopy(cached, 0, coat, 0, coat.length);
            for (int i = 0; i < coat.length; i++) if (owner[i] >= 0 && coat[i] == 0) left[owner[i]]--;
        }
        int already = data.revealed() & data.full();
        for (int i = 0; i < cells; i++) if ((already >> i & 1) != 0) clearCell(i, false);
        revealed = already;
        if (type == LotteryRules.BELL) {
            int marked = LotteryRules.bingoMarked(data.layout(), revealed);
            lines = LotteryRules.bingoLines(marked);
            near = LotteryRules.nearMisses(marked);
        }
        wasDone = revealed == data.full();
        if (wasDone) finishAt = 1;
    }

    /** 손의 복권으로 화면을 연다 (LotteryTicketItem.OPENER). */
    public static void open(InteractionHand hand) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        LotteryTicketItem.Data d = LotteryTicketItem.read(mc.player.getItemInHand(hand));
        if (d != null) mc.gui.setScreen(new ScratchScreen(hand, d));
    }

    // ------------------------------------------------------------------ 은박 만들기

    private void buildCoat() {
        Random r = new Random(data.id() * 31 + 7);
        for (int c = 0; c < cells; c++) {
            int[] cell = LotteryRules.cell(type, c);
            int x0 = cell[0] * COAT, y0 = cell[1] * COAT, x1 = (cell[0] + cell[2]) * COAT, y1 = (cell[1] + cell[3]) * COAT;
            rect[c] = new int[]{x0, y0, x1, y1};
            for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
                // 둥근 귀퉁이
                int dx = Math.min(x - x0, x1 - 1 - x), dy = Math.min(y - y0, y1 - 1 - y);
                if (dx < 3 && dy < 3 && (3 - dx) * (3 - dx) + (3 - dy) * (3 - dy) > 10) continue;
                int i = y * cw + x;
                owner[i] = (byte) c;
                coat[i] = 1;
                total[c]++;
                base[i] = foil(x - x0, y - y0, x1 - x0, y1 - y0, dx, dy, r);
            }
            left[c] = total[c];
        }
    }

    /** 은박 한 점: 은빛 기울기 + 비스듬한 윤 + 오돌토돌한 마름모 무늬 + 가장자리 그늘. */
    private static int foil(int x, int y, int w, int h, int dx, int dy, Random r) {
        float t = (x + y * 0.6f) / (w + h * 0.6f);
        float v = 0.80f - 0.16f * t;
        float sheen = (float) Math.exp(-Math.pow(((x - y * 1.4f) / (float) w - 0.25f) * 4f, 2));
        v += 0.12f * sheen;
        int px = Math.floorMod(x + y, 10), py = Math.floorMod(x - y, 10);
        if (px == 0 || py == 0) v += 0.05f;
        if (px == 1 || py == 1) v -= 0.04f;
        v += (r.nextFloat() - 0.5f) * 0.06f;
        int edge = Math.min(dx, dy);
        if (edge == 0) v -= 0.22f;
        else if (edge == 1) v -= 0.08f;
        if (y <= 2 && edge > 0) v += 0.08f;
        v = Math.max(0f, Math.min(1f, v));
        int g = (int) (v * 255), b = Math.min(255, g + 12), rr = Math.max(0, g - 4);
        return 0xFF000000 | rr << 16 | g << 8 | b;
    }

    private void ensureTexture() {
        if (texture != null) return;
        image = new NativeImage(cw, ch, false);
        for (int i = 0; i < coat.length; i++) image.setPixel(i % cw, i / cw, coat[i] != 0 ? base[i] : 0);
        textureId = ModReg.id("lottery/coat_" + (serial++));
        texture = new DynamicTexture(() -> "lottery coat", image);
        Minecraft.getInstance().getTextureManager().register(textureId, texture);
        dirty = false;
    }

    private void setCoat(int i, boolean on) {
        coat[i] = (byte) (on ? 1 : 0);
        if (image != null) image.setPixel(i % cw, i / cw, on ? base[i] : 0);
        dirty = true;
    }

    // ------------------------------------------------------------------ 긁기

    /** 복권 단위 (ux, uy) 에 동전을 한 번 누른다. 벗겨진 픽셀 수. */
    private int stamp(float ux, float uy) {
        float rad = BRUSH * COAT, inner = rad * 0.72f;
        int cx = Math.round(ux * COAT), cy = Math.round(uy * COAT), rr = (int) Math.ceil(rad);
        int cleared = 0;
        for (int y = Math.max(0, cy - rr); y <= Math.min(ch - 1, cy + rr); y++) {
            for (int x = Math.max(0, cx - rr); x <= Math.min(cw - 1, cx + rr); x++) {
                int i = y * cw + x;
                if (coat[i] == 0) continue;
                int c = owner[i];
                if (c < 0 || (revealed >> c & 1) != 0) continue;
                float d = (float) Math.hypot(x - cx, y - cy);
                if (d > rad) continue;
                if (d > inner && rng.nextFloat() < 0.55f) continue;
                setCoat(i, false);
                left[c]--;
                cleared++;
                if (rng.nextInt(26) == 0) spawnFleck(x / (float) COAT, y / (float) COAT, base[i], false);
            }
        }
        return cleared;
    }

    private void scratchTo(double mx, double my) {
        float ux = (float) ((mx - ox) / scale), uy = (float) ((my - oy) / scale);
        long now = System.currentTimeMillis();
        int cleared = 0;
        float dist = 0;
        if (Double.isNaN(lastX)) {
            cleared += stamp(ux, uy);
        } else {
            float lx = (float) ((lastX - ox) / scale), ly = (float) ((lastY - oy) / scale);
            dist = (float) Math.hypot(ux - lx, uy - ly);
            int steps = Math.max(1, (int) Math.ceil(dist / (BRUSH * 0.45f)));
            for (int s = 1; s <= steps; s++) cleared += stamp(lx + (ux - lx) * s / steps, ly + (uy - ly) * s / steps);
            tilt += (float) ((mx - lastX) * 0.6);
        }
        float speed = dist / Math.max(1, now - lastMove) * 1000f;
        lastX = mx;
        lastY = my;
        lastMove = now;
        if (cleared > 0 && now - lastSound > 60) {
            lastSound = now;
            float pitch = 0.85f + Math.min(0.5f, speed / 500f) + (rng.nextFloat() - 0.5f) * 0.1f;
            play(Casino.LOTTERY_SCRATCH, pitch, 0.3f + Math.min(0.35f, cleared / 200f));
        }
        if (cleared > 0) checkCells();
    }

    private void checkCells() {
        for (int c = 0; c < cells; c++) {
            if ((revealed >> c & 1) != 0) continue;
            if (total[c] - left[c] >= total[c] * AUTO) reveal(c);
        }
    }

    /** 칸 c 의 남은 은박을 다 떨어뜨린다. */
    private void clearCell(int c, boolean fx) {
        int[] b = rect[c];
        for (int y = b[1]; y < b[3]; y++) for (int x = b[0]; x < b[2]; x++) {
            int i = y * cw + x;
            if (owner[i] != c || coat[i] == 0) continue;
            setCoat(i, false);
            left[c]--;
            if (fx && rng.nextInt(10) == 0) spawnFleck(x / (float) COAT, y / (float) COAT, base[i], false);
        }
    }

    /** 칸 c 가 다 드러났다: 서버에 알리고, 맞춘 것·두근거림·도장을 판정한다. */
    private void reveal(int c) {
        if ((revealed >> c & 1) != 0) return;
        clearCell(c, true);
        revealed |= 1 << c;
        long now = System.currentTimeMillis();
        popAt[c] = now;
        ClientPlayNetworking.send(new Lottery.RevealC2S(data.id(), revealed));
        play(Casino.LOTTERY_REVEAL, 0.9f + rng.nextFloat() * 0.25f, 0.55f);
        int full = data.full();
        boolean last = revealed == full;
        int[] l = data.layout();
        switch (type) {
            case LotteryRules.SNOW -> {
                int n = 0;
                for (int i = 0; i < cells; i++) if ((revealed >> i & 1) != 0 && l[i] == l[c]) n++;
                if (n == 3) play(Casino.LOTTERY_WIN, 1.0f, 0.7f);
                else if (n == 2 && !last) play(Casino.LOTTERY_HEART, 1.0f, 0.9f);
            }
            case LotteryRules.SHEEP -> {
                boolean lucky = (revealed & 3) == 3;
                if (c >= 2 && lucky && LotteryRules.sheepCellWin(l, c - 2) > 0) play(Casino.LOTTERY_WIN, 1.15f, 0.55f);
                if (c < 2 && lucky) {
                    // 행운 번호가 늦게 드러나면 이미 긁은 내 칸의 당첨이 그때 빛난다
                    for (int i = 2; i < cells; i++) {
                        if ((revealed >> i & 1) != 0 && LotteryRules.sheepCellWin(l, i - 2) > 0) {
                            popAt[i] = now;
                            play(Casino.LOTTERY_WIN, 1.15f, 0.55f);
                        }
                    }
                }
                if (lucky && Integer.bitCount(full & ~revealed) == 1) play(Casino.LOTTERY_HEART, 1.0f, 0.9f);
            }
            default -> {
                int num = l[LotteryRules.CARD + c];
                for (int k = 0; k < LotteryRules.CARD; k++) {
                    if (k != LotteryRules.FREE && l[k] == num) {
                        stampAt[k] = now;
                        play(Casino.LOTTERY_STAMP, 0.95f + rng.nextFloat() * 0.1f, 0.8f);
                    }
                }
                int marked = LotteryRules.bingoMarked(l, revealed);
                int nl = LotteryRules.bingoLines(marked), nn = LotteryRules.nearMisses(marked);
                if (nl > lines) play(Casino.LOTTERY_WIN, 0.9f + 0.08f * nl, 0.7f);
                else if (nn > near && !last) play(Casino.LOTTERY_HEART, 1.0f, 0.9f);
                lines = nl;
                near = nn;
            }
        }
        if (last) finish();
    }

    private void finish() {
        if (wasDone) return;
        wasDone = true;
        finishAt = System.currentTimeMillis();
        autoQueue.clear();
        int tier = data.tier();
        if (tier < LotteryRules.TIERS) {
            play(tier <= 1 || data.prize() >= dev.newyear.countdown.casino.CasinoBank.BIG_WIN ? Casino.LOTTERY_BIG : Casino.LOTTERY_WIN, 1.0f, 0.9f);
            int n = tier <= 1 ? 160 : 70;
            for (int i = 0; i < n; i++) spawnFleck(rng.nextFloat() * w, -4 - rng.nextFloat() * 30, 0, true);
        }
    }

    private void spawnFleck(float x, float y, int color, boolean confetti) {
        if (flecks.size() > 400) return;
        Fleck f = new Fleck();
        f.x = x;
        f.y = y;
        f.confetti = confetti;
        if (confetti) {
            int[] pal = {0xFFE8C46A, 0xFFC0303A, 0xFFFFFFFF, 0xFF4BB4DA, 0xFF3FA34D, 0xFFFFF1B8};
            f.color = pal[rng.nextInt(pal.length)];
            f.vx = (rng.nextFloat() - 0.5f) * 30;
            f.vy = 20 + rng.nextFloat() * 40;
            f.max = f.life = 2.5f + rng.nextFloat() * 1.5f;
            f.size = 1.2f + rng.nextFloat() * 1.4f;
            f.spin = (rng.nextFloat() - 0.5f) * 12;
        } else {
            f.color = color;
            f.vx = (rng.nextFloat() - 0.5f) * 40 + tilt * 0.4f;
            f.vy = -10 - rng.nextFloat() * 25;
            f.max = f.life = 0.5f + rng.nextFloat() * 0.5f;
            f.size = 0.5f + rng.nextFloat() * 0.6f;
        }
        flecks.add(f);
    }

    private static void play(SoundEvent s, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume));
    }

    // ------------------------------------------------------------------ 입력

    private boolean overTicket(double mx, double my) {
        return mx >= ox && my >= oy && mx < ox + w * scale && my < oy + h * scale;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        if (event.hasShiftDown()) {
            if (autoQueue.isEmpty()) {
                for (int c = 0; c < cells; c++) if ((revealed >> c & 1) == 0) autoQueue.add(c);
                autoNext = System.currentTimeMillis();
            }
            return true;
        }
        scratching = true;
        lastX = Double.NaN;
        lastMove = System.currentTimeMillis();
        scratchTo(event.x(), event.y());
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (scratching && event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            scratchTo(event.x(), event.y());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            scratching = false;
            lastX = Double.NaN;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.keyInventory.matches(event)) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        float sx = width * 0.86f / w, sy = (height - 64) * 0.92f / h;
        scale = Math.max(0.5f, Math.min(sx, sy));
        // 반 픽셀 단위로 맞춰 글자가 덜 뭉개지게
        scale = Math.max(0.5f, Math.round(scale * 4) / 4f);
        ox = Math.round((width - w * scale) / 2f);
        oy = Math.round((height - h * scale) / 2f) - 6;
        SDLMouse.SDL_HideCursor();
    }

    @Override
    public void removed() {
        Minecraft mc = Minecraft.getInstance();
        SDLMouse.SDL_ShowCursor();
        boolean lost = wasDone && data.tier() >= LotteryRules.TIERS;
        synchronized (CACHE) {
            if (lost) CACHE.remove(data.id());
            else CACHE.put(data.id(), coat.clone());
        }
        // 다 긁은 꽝은 화면을 닫으면 사라진다 (서버가 장부로 다시 확인한다)
        if (lost && mc.getConnection() != null) ClientPlayNetworking.send(new Lottery.DiscardC2S(data.id()));
        if (textureId != null) mc.getTextureManager().release(textureId);
        texture = null;
        image = null;
        super.removed();
    }

    // ------------------------------------------------------------------ 그리기

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        ctx.fillGradient(0, 0, width, height, 0xC0060810, 0xE0101420);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            onClose();
            return;
        }
        // 손의 복권이 바뀌었으면 닫고, 서버가 더 드러낸 칸이 있으면 맞춘다
        ItemStack held = mc.player.getItemInHand(hand);
        LotteryTicketItem.Data now = LotteryTicketItem.read(held);
        if (now == null || now.id() != data.id()) {
            onClose();
            return;
        }
        int extra = now.revealed() & data.full() & ~revealed;
        if (extra != 0) for (int c = 0; c < cells; c++) if ((extra >> c & 1) != 0) reveal(c);

        long ms = System.currentTimeMillis();
        float dt = lastFrame == 0 ? 0f : Math.min(0.1f, (ms - lastFrame) / 1000f);
        lastFrame = ms;
        if (!autoQueue.isEmpty() && ms >= autoNext) {
            int c = autoQueue.remove(0);
            reveal(c);
            autoNext = ms + AUTO_STEP;
        }
        tilt *= (float) Math.pow(0.002, dt);

        ensureTexture();
        if (dirty) {
            texture.upload();
            dirty = false;
        }

        super.extractRenderState(ctx, mouseX, mouseY, delta);
        GpuSampler linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        AbstractTexture art = mc.getTextureManager().getTexture(ModReg.id("textures/gui/lottery/" + LotteryRules.IDS[type] + ".png"));

        // 그림자
        ctx.fill(ox + 4, oy + 6, ox + Math.round(w * scale) + 4, oy + Math.round(h * scale) + 6, 0x70000000);

        ctx.pose().pushMatrix();
        ctx.pose().translate(ox, oy);
        ctx.pose().scale(scale, scale);
        ctx.blit(art.getTextureView(), linear, 0, 0, w, h, 0f, 1f, 0f, 1f);
        switch (type) {
            case LotteryRules.SNOW -> drawSnow(ctx, ms);
            case LotteryRules.SHEEP -> drawSheep(ctx, ms);
            default -> drawBell(ctx, ms, linear);
        }
        ctx.blit(texture.getTextureView(), linear, 0, 0, w, h, 0f, 1f, 0f, 1f);
        drawFlecks(ctx, dt);
        if (wasDone) drawBanner(ctx, ms);
        ctx.pose().popMatrix();

        // 복권 아래: 회차·번호, 그 아래 조작 안내
        int below = oy + Math.round(h * scale) + 6;
        ctx.text(font, Component.translatable(K + "screen.serial", data.series(), String.format("%04d", data.serial())), ox + 2, below, MUTED, false);
        Component hint = Component.translatable(!wasDone ? K + "screen.hint" : data.tier() < LotteryRules.TIERS ? K + "screen.hint.done" : K + "screen.hint.lose");
        ctx.centeredText(font, hint, width / 2, height - 16, 0xFFFFFFFF);

        drawCoin(ctx, mouseX, mouseY, ms);
    }

    /** 복권 단위 좌표에 가운데 맞춰 k 배 글자. */
    private void label(GuiGraphicsExtractor ctx, Component s, float cx, float cy, float k, int color, boolean shadow) {
        ctx.pose().pushMatrix();
        ctx.pose().translate(cx, cy);
        ctx.pose().scale(k, k);
        ctx.text(font, s, -font.width(s) / 2, -4, color, shadow);
        ctx.pose().popMatrix();
    }

    private void label(GuiGraphicsExtractor ctx, String s, float cx, float cy, float k, int color, boolean shadow) {
        label(ctx, Component.literal(s), cx, cy, k, color, shadow);
    }

    /** 왼쪽 맞춤, 너비 maxW (복권 단위) 로 줄바꿈. */
    private void wrapped(GuiGraphicsExtractor ctx, Component s, float x, float y, float maxW, float k, int color) {
        List<FormattedCharSequence> lines = font.split(s, (int) (maxW / k));
        ctx.pose().pushMatrix();
        ctx.pose().translate(x, y);
        ctx.pose().scale(k, k);
        int yy = 0;
        for (FormattedCharSequence line : lines) {
            ctx.text(font, line, 0, yy, color, false);
            yy += 10;
        }
        ctx.pose().popMatrix();
    }

    private void icon(GuiGraphicsExtractor ctx, int index, float x, float y, float size, float alpha) {
        ctx.pose().pushMatrix();
        ctx.pose().translate(x, y);
        ctx.pose().scale(size / ICON, size / ICON);
        int a = Math.max(0, Math.min(255, (int) (alpha * 255)));
        ctx.blit(RenderPipelines.GUI_TEXTURED, ICONS, 0, 0, index * ICON, 0, ICON, ICON, ICON, ICON, ICON * 8, ICON, a << 24 | 0xFFFFFF);
        ctx.pose().popMatrix();
    }

    /** 드러난 칸이 튀어나오는 크기 (0 → 1.25 → 1). */
    private float pop(int c, long ms) {
        if (popAt[c] == 0) return 1f;
        float t = (ms - popAt[c]) / 220f;
        if (t >= 1) return 1f;
        return 1f + 0.25f * (float) Math.sin(t * Math.PI);
    }

    private void glow(GuiGraphicsExtractor ctx, int[] c, long ms, int color) {
        float pulse = 0.55f + 0.45f * (float) Math.sin(ms / 180.0);
        int a = (int) (pulse * 200);
        int col = a << 24 | (color & 0xFFFFFF);
        ctx.fill(c[0] + 1, c[1] + 1, c[0] + c[2] - 1, c[1] + c[3] - 1, (int) (pulse * 70) << 24 | (color & 0xFFFFFF));
        ctx.fill(c[0] - 1, c[1] - 1, c[0] + c[2] + 1, c[1], col);
        ctx.fill(c[0] - 1, c[1] + c[3], c[0] + c[2] + 1, c[1] + c[3] + 1, col);
        ctx.fill(c[0] - 1, c[1], c[0], c[1] + c[3], col);
        ctx.fill(c[0] + c[2], c[1], c[0] + c[2] + 1, c[1] + c[3], col);
    }

    private void drawSnow(GuiGraphicsExtractor ctx, long ms) {
        int[] l = data.layout();
        label(ctx, Component.translatable(K + "rule.snow"), w / 2f, 32.5f, 0.75f, GOLD_LIGHT, false);
        int[] count = new int[LotteryRules.SNOW_AMOUNTS.length];
        for (int i = 0; i < cells; i++) if ((revealed >> i & 1) != 0) count[l[i]]++;
        for (int i = 0; i < cells; i++) {
            int[] c = LotteryRules.cell(type, i);
            boolean shown = (revealed >> i & 1) != 0;
            if (shown && count[l[i]] == 3) glow(ctx, c, ms, GOLD);
            float k = shown ? pop(i, ms) : 1f;
            icon(ctx, ICON_FLAKE, c[0] + 3, c[1] + 4, 12, 1f);
            // 네 자리 금액(1,000)은 눈꽃 그림과 칸 끝 사이에 들어가게 줄인다
            String amount = CasinoChips.format(LotteryRules.SNOW_AMOUNTS[l[i]]);
            float fit = Math.min(1.35f, (c[2] - 18f) / font.width(amount));
            label(ctx, amount, c[0] + c[2] / 2f + 6.5f, c[1] + c[3] / 2f + 1, fit * k, SNOW_COLOR[l[i]], false);
        }
    }

    private void drawSheep(GuiGraphicsExtractor ctx, long ms) {
        int[] l = data.layout();
        boolean lucky = (revealed & 3) == 3;
        label(ctx, Component.translatable(K + "screen.lucky"), 160, 12, 0.7f, 0xFF7A1A22, false);
        wrapped(ctx, Component.translatable(K + "rule.sheep"), 8, 30, 112, 0.65f, GOLD_LIGHT);
        for (int i = 0; i < cells; i++) {
            int[] c = LotteryRules.cell(type, i);
            boolean shown = (revealed >> i & 1) != 0;
            float k = shown ? pop(i, ms) : 1f;
            if (i < 2) {
                label(ctx, String.valueOf(l[i]), c[0] + c[2] / 2f, c[1] + c[3] / 2f + 1, 1.5f * k, RED, false);
                continue;
            }
            int cell = l[i], num = LotteryRules.sheepNumber(cell);
            boolean win = shown && lucky && LotteryRules.sheepCellWin(l, i - 2) > 0;
            if (win) glow(ctx, c, ms, num == 0 ? 0xFFFFFFFF : GOLD);
            float cx = c[0] + c[2] / 2f, top = c[1] + (c[3] - 10) / 2f;
            if (num == 0) {
                icon(ctx, ICON_SHEEP, cx - 13, top - 9, 18 * k, 1f);
                label(ctx, "×2", cx + 9, top + 1, 0.9f * k, RED, false);
            } else {
                label(ctx, String.valueOf(num), cx, top + 1, 1.45f * k, INK, false);
            }
            label(ctx, CasinoChips.format(LotteryRules.sheepAmount(cell)), cx, c[1] + c[3] - 5f, 0.7f, 0xFF6E4A12, false);
        }
    }

    private void drawBell(GuiGraphicsExtractor ctx, long ms, GpuSampler linear) {
        int[] l = data.layout();
        int marked = LotteryRules.bingoMarked(l, revealed);
        // 빙고판 숫자와 도장
        for (int k = 0; k < LotteryRules.CARD; k++) {
            if (k == LotteryRules.FREE) continue;
            int[] c = LotteryRules.bingoCell(k);
            label(ctx, String.valueOf(l[k]), c[0] + c[2] / 2f, c[1] + c[3] / 2f + 1, 0.95f, INK, false);
        }
        for (int k = 0; k < LotteryRules.CARD; k++) {
            if ((marked >> k & 1) == 0 || k == LotteryRules.FREE) continue;
            int[] c = LotteryRules.bingoCell(k);
            float t = stampAt[k] == 0 ? 1f : Math.min(1f, (ms - stampAt[k]) / 160f);
            float size = 17 * (1.7f - 0.7f * t);
            icon(ctx, ICON_STAMP, c[0] + c[2] / 2f - size / 2, c[1] + c[3] / 2f - size / 2, size, 0.35f + 0.6f * t);
        }
        // 완성된 줄: 금빛 띠
        for (int[] line : LotteryRules.BINGO_LINES) {
            boolean all = true;
            for (int c : line) if (((marked | 1 << LotteryRules.FREE) >> c & 1) == 0) { all = false; break; }
            if (!all) continue;
            int[] a = LotteryRules.bingoCell(line[0]), b = LotteryRules.bingoCell(line[4]);
            float ax = a[0] + a[2] / 2f, ay = a[1] + a[3] / 2f, bx = b[0] + b[2] / 2f, by = b[1] + b[3] / 2f;
            float len = (float) Math.hypot(bx - ax, by - ay) + 14, ang = (float) Math.atan2(by - ay, bx - ax);
            float pulse = 0.6f + 0.4f * (float) Math.sin(ms / 200.0);
            ctx.pose().pushMatrix();
            ctx.pose().translate((ax + bx) / 2, (ay + by) / 2);
            ctx.pose().rotate(ang);
            ctx.pose().scale(len / 100f, 1f);
            ctx.fill(-50, -2, 50, 2, (int) (pulse * 150) << 24 | 0xE8C46A);
            ctx.pose().popMatrix();
        }
        label(ctx, Component.translatable(K + "screen.calls"), 173.5f, 30, 0.65f, GOLD_LIGHT, false);
        // 종소리 번호 칸
        String bingo = "BINGO";
        for (int i = 0; i < cells; i++) {
            int[] c = LotteryRules.cell(type, i);
            int num = l[LotteryRules.CARD + i];
            boolean shown = (revealed >> i & 1) != 0;
            boolean hit = false;
            for (int k = 0; k < LotteryRules.CARD; k++) if (k != LotteryRules.FREE && l[k] == num) hit = true;
            if (shown && hit) glow(ctx, c, ms, RED);
            float kk = shown ? pop(i, ms) : 1f;
            int col = (num - 1) / 15;
            label(ctx, bingo.substring(col, col + 1), c[0] + 5, c[1] + 5, 0.55f, RED, false);
            label(ctx, String.valueOf(num), c[0] + c[2] / 2f + 2, c[1] + c[3] / 2f + 2, 1.0f * kk, shown && hit ? RED : INK, false);
        }
        // 아래 상금표
        StringBuilder table = new StringBuilder();
        for (int n = 1; n <= 5; n++) {
            if (table.length() > 0) table.append("  ·  ");
            table.append(Component.translatable(K + "screen.line", n, CasinoChips.format(LotteryRules.PRIZE[type][5 - n])).getString());
        }
        label(ctx, Component.literal(table.toString()), w / 2f + 6, 136, 0.7f, lines > 0 ? GOLD_LIGHT : 0xFFD8CFB8, false);
    }

    private void drawFlecks(GuiGraphicsExtractor ctx, float dt) {
        for (Iterator<Fleck> it = flecks.iterator(); it.hasNext(); ) {
            Fleck f = it.next();
            f.life -= dt;
            if (f.life <= 0 || f.y > h + 20) {
                it.remove();
                continue;
            }
            if (f.confetti) {
                f.vy = Math.min(f.vy + 30 * dt, 45);
                f.vx *= (float) Math.pow(0.6, dt);
                f.x += (f.vx + (float) Math.sin((f.max - f.life) * 4 + f.spin) * 8) * dt;
            } else {
                f.vy += 160 * dt;
                f.x += f.vx * dt;
            }
            f.y += f.vy * dt;
            float a = Math.min(1f, f.life / (f.max * 0.4f));
            int col = (int) (a * 255) << 24 | (f.color & 0xFFFFFF);
            ctx.pose().pushMatrix();
            ctx.pose().translate(f.x, f.y);
            if (f.confetti) ctx.pose().rotate((f.max - f.life) * f.spin);
            ctx.pose().scale(f.size / 4f, (f.confetti ? f.size * 0.6f : f.size) / 4f);
            ctx.fill(-2, -2, 2, 2, col);
            ctx.pose().popMatrix();
        }
    }

    private void drawBanner(GuiGraphicsExtractor ctx, long ms) {
        float t = finishAt <= 1 ? 1f : Math.min(1f, (ms - finishAt) / 350f);
        float ease = 1 - (1 - t) * (1 - t);
        int tier = data.tier();
        boolean win = tier < LotteryRules.TIERS;
        float cy = h / 2f + 4;
        int band = (int) (ease * 150);
        ctx.fill(0, (int) cy - 17, w, (int) cy + 17, band << 24 | 0x05070C);
        ctx.fill(0, (int) cy - 17, w, (int) cy - 16, (int) (ease * 255) << 24 | (win ? 0xE8C46A : 0x8A8A8A));
        ctx.fill(0, (int) cy + 16, w, (int) cy + 17, (int) (ease * 255) << 24 | (win ? 0xE8C46A : 0x8A8A8A));
        float k = 2.0f * (0.6f + 0.4f * ease) * (win ? 1f + 0.04f * (float) Math.sin(ms / 140.0) : 1f);
        Component head = win ? Component.translatable(K + "screen.win", CasinoChips.format(data.prize()))
                : Component.translatable(K + "screen.lose");
        int a = Math.max(8, (int) (ease * 255)) << 24;
        label(ctx, head, w / 2f, cy - 4, k, a | (win ? 0xFFE27A : 0xD0D0D0), true);
        label(ctx, Component.translatable(win ? K + "screen.win.sub" : K + "screen.lose.sub"), w / 2f, cy + 10, 0.7f, a | 0xE8E0D0, false);
        if (win && tier <= 1) {
            for (int s = 0; s < 2; s++) {
                float x = s == 0 ? 16 : w - 16;
                float sz = 14 + 3 * (float) Math.sin(ms / 160.0 + s);
                icon(ctx, ICON_STAR, x - sz / 2, cy - sz / 2, sz, ease);
            }
        }
    }

    private void drawCoin(GuiGraphicsExtractor ctx, int mouseX, int mouseY, long ms) {
        float size = BRUSH * 2.6f * scale;
        ctx.pose().pushMatrix();
        ctx.pose().translate(mouseX, mouseY);
        float rot = Math.max(-0.6f, Math.min(0.6f, tilt * 0.01f));
        ctx.pose().rotate(rot + (scratching ? 0.25f : 0f));
        float press = scratching ? 0.92f : 1f;
        ctx.pose().scale(press, press);
        icon(ctx, ICON_COIN, -size / 2, -size / 2, size, overTicket(mouseX, mouseY) || scratching ? 1f : 0.75f);
        ctx.pose().popMatrix();
    }
}
