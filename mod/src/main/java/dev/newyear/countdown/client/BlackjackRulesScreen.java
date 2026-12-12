package dev.newyear.countdown.client;

import dev.newyear.countdown.casino.BlackjackBlockEntity;
import dev.newyear.countdown.casino.BlackjackRules;
import dev.newyear.countdown.casino.BlackjackRulesMenu;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/**
 * 블랙잭 테이블 규칙 화면 (관리자 전용). 규칙마다 한 줄: 이름 · ◀ 값 ▶. 줄에 마우스를 올리면 그 규칙 설명.
 * 아래에 기본 전략 기준 기대 반환 근삿값, 판 도중이면 "다음 판부터" 안내, 기본값·닫기 버튼.
 * 창은 칩 교환소처럼 눈 쌓인 얼음빛 창 안에 블랙잭 펠트색 판 (사각형 채우기로만 그린다).
 */
public final class BlackjackRulesScreen extends AbstractContainerScreen<BlackjackRulesMenu> {
    private static final int W = 248, ROW = 13, TOP = 20, ROWS = BlackjackRules.OPTIONS;
    /** 규칙 줄 아래: 기대 반환 한 줄, 판 도중 안내 한 줄, 버튼. GUI 높이 240 (1080p 자동 배율)에도 다 들어가게. */
    private static final int H = TOP + ROWS * ROW + 58;
    private static final int EDGE = 0xFF1C2532, LIGHT = 0xFFF6FAFD, PANEL = 0xFFC9D3DE, SHADE = 0xFF6F7E92, INK = 0xFF2E3B4F;
    private static final int SNOW = 0xFFFFFFFF, SNOW_SHADE = 0xFFDCE6F0;
    private static final int FELT = 0xFF1E5A3F, FELT_DARK = 0xFF143F2B, FELT_LIGHT = 0xFF2C7452, GOLD = 0xFFE8C46A, TEXT = 0xFFEFF5EC;
    private static final int VALUE_X = 150, VALUE_W = 74;

    public BlackjackRulesScreen(BlackjackRulesMenu menu, Inventory inv, Component title) {
        super(menu, inv, title, W, H);
    }

    @Override
    protected void init() {
        super.init();
        for (int o = 0; o < ROWS; o++) {
            int y = topPos + TOP + o * ROW + 1;
            int opt = o;
            addRenderableWidget(Button.builder(Component.literal("◀"), b -> press(opt * 2)).bounds(leftPos + VALUE_X - 13, y, 12, 11).build());
            addRenderableWidget(Button.builder(Component.literal("▶"), b -> press(opt * 2 + 1)).bounds(leftPos + VALUE_X + VALUE_W + 1, y, 12, 11).build());
        }
        int by = topPos + H - 25;
        addRenderableWidget(Button.builder(Component.translatable("casino.newyearcountdown.blackjack.rules.reset"), b -> press(BlackjackRulesMenu.RESET))
                .bounds(leftPos + 8, by, 110, 20).tooltip(Tooltip.create(Component.translatable("casino.newyearcountdown.blackjack.rules.reset.tip"))).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose()).bounds(leftPos + W - 118, by, 110, 20).build());
    }

    private void press(int id) {
        if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        super.extractBackground(ctx, mouseX, mouseY, delta);
        int x = leftPos, y = topPos;
        panel(ctx, x, y, W, H);
        snowCap(ctx, x, y, W);
        int fy0 = y + TOP - 4, fy1 = y + TOP + ROWS * ROW + 28;
        ctx.fill(x + 6, fy0 - 1, x + W - 6, fy1 + 1, SHADE);
        ctx.fill(x + 7, fy0, x + W - 7, fy1, FELT);
        ctx.fill(x + 9, fy0 + 2, x + W - 9, fy0 + 3, GOLD);
        ctx.fill(x + 9, fy1 - 3, x + W - 9, fy1 - 2, GOLD);
        for (int o = 0; o < ROWS; o++) {
            int ry = y + TOP + o * ROW;
            if (o % 2 == 1) ctx.fill(x + 10, ry, x + W - 10, ry + ROW, FELT_LIGHT & 0x40FFFFFF | 0x20000000);
            ctx.fill(x + VALUE_X, ry + 1, x + VALUE_X + VALUE_W, ry + 12, FELT_DARK);
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor ctx, int mouseX, int mouseY) {
        ctx.text(font, title, 8, 6, INK, false);
        BlackjackRules.Config c = menu.config();
        for (int o = 0; o < ROWS; o++) {
            int ry = TOP + o * ROW;
            Component name = Component.translatable("casino.newyearcountdown.blackjack.opt." + BlackjackRules.OPT_IDS[o]);
            ctx.text(font, name, 14, ry + 3, TEXT, false);
            Component v = BlackjackBlockEntity.optionValue(o, c.get(o));
            boolean def = c.get(o) == BlackjackRules.DEFAULTS[o];
            ctx.centeredText(font, v, VALUE_X + VALUE_W / 2, ry + 3, def ? 0xFFFFFFFF : 0xFFFFD54F);
        }
        int ry = TOP + ROWS * ROW + 5;
        Component rtp = Component.translatable("casino.newyearcountdown.blackjack.rules.rtp", BlackjackClient.rtpText(c));
        ctx.text(font, rtp, 14, ry, GOLD, false);
        if (menu.pending()) {
            Component p = Component.translatable("casino.newyearcountdown.blackjack.rules.pending");
            ctx.text(font, p, 14, ry + 11, 0xFFFFE08A, false);
        }
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor ctx, int mouseX, int mouseY) {
        super.extractTooltip(ctx, mouseX, mouseY);
        int rx = mouseX - leftPos, ry = mouseY - topPos - TOP;
        if (rx < 10 || rx > VALUE_X - 16 || ry < 0 || ry >= ROWS * ROW) return;
        int o = ry / ROW;
        List<Component> lines = List.of(
                Component.translatable("casino.newyearcountdown.blackjack.opt." + BlackjackRules.OPT_IDS[o]),
                Component.translatable("casino.newyearcountdown.blackjack.opt." + BlackjackRules.OPT_IDS[o] + ".desc").withStyle(net.minecraft.ChatFormatting.GRAY));
        ctx.setTooltipForNextFrame(font, lines, Optional.empty(), mouseX, mouseY);
    }

    private static void panel(GuiGraphicsExtractor ctx, int x, int y, int w, int h) {
        int r = x + w, b = y + h;
        ctx.fill(x + 2, y, r - 2, b, EDGE);
        ctx.fill(x, y + 2, r, b - 2, EDGE);
        ctx.fill(x + 1, y + 1, r - 1, b - 1, SHADE);
        ctx.fill(x + 1, y + 1, r - 3, b - 3, LIGHT);
        ctx.fill(x + 3, y + 3, r - 3, b - 3, PANEL);
        for (int[] c : new int[][] {{x + 1, y + 1}, {r - 2, y + 1}, {x + 1, b - 2}, {r - 2, b - 2}}) ctx.fill(c[0], c[1], c[0] + 1, c[1] + 1, EDGE);
    }

    private static void snowCap(GuiGraphicsExtractor ctx, int x, int y, int w) {
        int n = (w - 6 + 3) / 4;
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < n; i++) {
                int x0 = x + 3 + i * 4, x1 = Math.min(x0 + 4, x + w - 3);
                int h = Math.floorMod(i * 7 + (i * i) % 5, 4);
                if (pass == 0) ctx.fill(x0 - 1, y - h - 1, x1 + 1, y + 1, EDGE);
                else {
                    ctx.fill(x0, y - h, x1, y + 3, SNOW);
                    ctx.fill(x0, y + 3, x1, y + 4, SNOW_SHADE);
                }
            }
        }
    }
}
