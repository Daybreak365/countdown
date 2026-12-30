package dev.newyear.countdown.client;

import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.ChipPouch;
import dev.newyear.countdown.mixin.HandledScreenAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

/**
 * 칩 보관함 (casino.ChipPouch): 가방 창 바로 아래에 붙는 펠트 띠. 칩 종류마다 한 칸, 오른쪽에 든 칩의 합과 '모두 넣기'.
 * 칸은 바닐라처럼 누른다: 왼쪽 한 묶음, 오른쪽 절반, 웅크리고 왼쪽은 가방으로. 칩을 집은 채 누르면 넣는다.
 */
public final class ChipPouchWidget extends AbstractWidget {
    private static final int W = 176, H = 28, GAP = 2, CELL = 19, X0 = 6, Y0 = 5, INFO_X = 124, INFO_W = 46;
    private static final int EDGE = 0xFF0B1C2A, FELT = 0xFF1D4F73, FELT_DARK = 0xFF123650, FELT_DEEP = 0xFF0B2436, FELT_LIGHT = 0xFF2A6A94,
            TRIM = 0xFFC9A55A, GOLD = 0xFFE8C46A, HOVER = 0x50FFFFFF;
    private static final String KEY = "casino.newyearcountdown.pouch.";

    private static long[] counts = new long[CasinoChips.TIERS];

    private final InventoryScreen screen;
    /** 띠에서 누른 버튼을 아직 떼지 않았다: 그 사이 커서에 칩이 생기므로, 떼는 것을 바닐라가 '창 밖에 버리기' 로 보지 않게 한다. */
    private boolean pressed;

    private ChipPouchWidget(InventoryScreen screen) {
        super(0, 0, W, H, Component.translatable(KEY + "title"));
        this.screen = screen;
        place();
    }

    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(ChipPouch.StateS2C.ID, (p, ctx) -> {
            long[] c = new long[CasinoChips.TIERS];
            for (int t = 0; t < c.length && t < p.counts().size(); t++) c[t] = p.counts().get(t);
            counts = c;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> counts = new long[CasinoChips.TIERS]);
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (!(screen instanceof InventoryScreen inv) || !ClientPlayNetworking.canSend(ChipPouch.ActC2S.ID)) return;
            ChipPouchWidget pouch = new ChipPouchWidget(inv);
            Screens.getWidgets(screen).add(pouch);
            ScreenMouseEvents.allowMouseRelease(screen).register((s, event) -> {
                boolean mine = pouch.pressed;
                pouch.pressed = false;
                return !mine;
            });
        });
    }

    /** 이 화면의 보관함 띠 위인지 (AbstractRecipeBookScreenMixin: 띠는 창 밖이 아니다). */
    public static boolean over(Screen screen, double x, double y) {
        for (AbstractWidget w : Screens.getWidgets(screen)) if (w instanceof ChipPouchWidget p && p.isMouseOver(x, y)) return true;
        return false;
    }

    /** 가방 창을 따라간다 (레시피 책을 열면 창이 옆으로 밀린다). */
    private void place() {
        HandledScreenAccessor acc = (HandledScreenAccessor) screen;
        setX(acc.newyearcountdown$getX());
        setY(acc.newyearcountdown$getY() + acc.newyearcountdown$getBackgroundHeight() + GAP);
    }

    private static long total() {
        long v = 0;
        for (int t = 0; t < counts.length; t++) v += counts[t] * CasinoChips.VALUES[t];
        return v;
    }

    /** 칸에 적는 개수: 세 자리까지는 그대로, 넘으면 천 단위로 (12k). */
    static String count(long n) {
        return n < 1000 ? Long.toString(n) : n < 10_000 ? n / 1000 + "." + n % 1000 / 100 + "k" : n < 1_000_000 ? n / 1000 + "k" : n / 1_000_000 + "M";
    }

    /** 합계: 자리가 좁으므로 백만부터는 줄여 쓴다. */
    static String sum(long v) {
        return v < 1_000_000 ? CasinoChips.format(v) : CasinoChips.format(v / 1000) + "k";
    }

    private int cellAt(double mx, double my) {
        for (int t = 0; t < CasinoChips.TIERS; t++) {
            int x = getX() + X0 + t * CELL, y = getY() + Y0;
            if (mx >= x && mx < x + 18 && my >= y && my < y + 18) return t;
        }
        return -1;
    }

    private boolean onButton(double mx, double my) {
        int x = getX() + INFO_X, y = getY() + 14;
        return mx >= x && mx < x + INFO_W && my >= y && my < y + 11;
    }

    // ------------------------------------------------------------------ 누르기

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (!isMouseOver(event.x(), event.y())) return false;
        pressed = true;
        boolean left = event.button() == 1, right = event.button() == 3;
        if (!left && !right) return true;
        ItemStack held = screen.getMenu().getCarried();
        int cell = cellAt(event.x(), event.y());
        if (Casino.tierOf(held) >= 0) send(left ? ChipPouch.PUT : ChipPouch.PUT_ONE, 0);   // 어느 칸을 눌러도 제 칸으로 들어간다
        else if (!held.isEmpty()) return true;
        else if (left && onButton(event.x(), event.y())) {
            if (CasinoBank.chipValue(Minecraft.getInstance().player) > 0) {
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
                send(ChipPouch.PUT_ALL, 0);
            }
        } else if (cell >= 0 && counts[cell] > 0) send(right ? ChipPouch.TAKE_HALF : event.hasShiftDown() ? ChipPouch.TAKE_TO_BAG : ChipPouch.TAKE, cell);
        return true;
    }

    private static void send(int action, int tier) {
        if (ClientPlayNetworking.canSend(ChipPouch.ActC2S.ID)) ClientPlayNetworking.send(new ChipPouch.ActC2S(action, tier));
    }

    @Override
    public void playDownSound(SoundManager sounds) {}

    @Override
    public boolean shouldTakeFocusAfterInteraction() {
        return false;
    }

    // ------------------------------------------------------------------ 그리기

    @Override
    protected void extractWidgetRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        place();
        Font font = Minecraft.getInstance().font;
        int x = getX(), y = getY(), r = x + W, b = y + H;
        ctx.fill(x + 1, y, r - 1, b, EDGE);
        ctx.fill(x, y + 1, r, b - 1, EDGE);
        ctx.fill(x + 1, y + 1, r - 1, b - 1, FELT);
        ctx.outline(x + 2, y + 2, W - 4, H - 4, TRIM);
        boolean over = isMouseOver(mouseX, mouseY);
        int hovered = over ? cellAt(mouseX, mouseY) : -1;
        ItemStack held = screen.getMenu().getCarried();
        int heldTier = Casino.tierOf(held);
        for (int t = 0; t < CasinoChips.TIERS; t++) {
            int cx = x + X0 + t * CELL, cy = y + Y0;
            ctx.fill(cx, cy, cx + 18, cy + 18, FELT_DARK);
            ctx.fill(cx, cy, cx + 17, cy + 1, FELT_DEEP);
            ctx.fill(cx, cy, cx + 1, cy + 17, FELT_DEEP);
            ctx.fill(cx + 1, cy + 17, cx + 18, cy + 18, FELT_LIGHT);
            ctx.fill(cx + 17, cy + 1, cx + 18, cy + 18, FELT_LIGHT);
            ItemStack chip = new ItemStack(Casino.chip(t));
            ctx.item(chip, cx + 1, cy + 1);
            if (counts[t] == 0) ctx.fill(cx + 1, cy + 1, cx + 17, cy + 17, 0xB0123650);   // 빈칸: 무엇이 들어가는 자리인지만 흐리게
            else ctx.itemDecorations(font, chip, cx + 1, cy + 1, count(counts[t]));
            if (hovered == t || over && heldTier == t) ctx.fill(cx + 1, cy + 1, cx + 17, cy + 17, HOVER);
        }
        String v = sum(total());
        ctx.text(font, v, x + INFO_X + (INFO_W - font.width(v)) / 2, y + 5, GOLD, true);
        long bag = CasinoBank.chipValue(Minecraft.getInstance().player);
        boolean can = bag > 0 && held.isEmpty(), hot = can && over && onButton(mouseX, mouseY);
        int bx = x + INFO_X, by = y + 14;
        ctx.fill(bx, by, bx + INFO_W, by + 11, hot ? GOLD : FELT_DEEP);
        ctx.outline(bx, by, INFO_W, 11, can ? TRIM : FELT_LIGHT);
        Component put = Component.translatable(KEY + "all");
        ctx.text(font, put, bx + (INFO_W - font.width(put)) / 2, by + 2, hot ? EDGE : can ? 0xFFF3F7FC : 0xFF6F8CA5, false);
        if (over && held.isEmpty()) tooltip(ctx, font, hovered, bag, mouseX, mouseY);
    }

    private void tooltip(GuiGraphicsExtractor ctx, Font font, int tier, long bag, int mouseX, int mouseY) {
        List<Component> lines = new ArrayList<>();
        if (tier >= 0) {
            lines.add(Component.empty().append(Casino.chipName(tier)).append(" × " + CasinoChips.format(counts[tier])));
            lines.add(Component.translatable("casino.newyearcountdown.chip.value", CasinoChips.format(CasinoChips.VALUES[tier])).withStyle(ChatFormatting.GOLD));
            if (counts[tier] > 0) {
                lines.add(Component.translatable("casino.newyearcountdown.chip.stack", CasinoChips.format(counts[tier] * CasinoChips.VALUES[tier])).withStyle(ChatFormatting.GRAY));
                lines.add(Component.translatable(KEY + "take").withStyle(ChatFormatting.GRAY));
            }
        } else if (bag > 0 && onButton(mouseX, mouseY)) {
            lines.add(Component.translatable(KEY + "all.tip", CasinoChips.format(bag)));
        } else {
            lines.add(getMessage());
            lines.add(Component.translatable(KEY + "safe").withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable(KEY + "use").withStyle(ChatFormatting.GRAY));
        }
        ctx.setTooltipForNextFrame(font, lines, Optional.empty(), mouseX, mouseY);
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput builder) {
        defaultButtonNarrationText(builder);
    }
}
