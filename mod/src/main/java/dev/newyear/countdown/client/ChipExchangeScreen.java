package dev.newyear.countdown.client;

import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.ChipExchangeMenu;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 칩 교환소 화면. 눈 쌓인 얼음빛 창 안에 룰렛 펠트색 교환대가 있고, 단계마다
 * [재료 칸] - 교환 비율 - [받을 칩 미리보기]가 세로로 놓인다. 아래에 무료 칩·교환 버튼, 그 밑은 가방.
 * 그림은 모두 사각형 채우기로 그려 텍스처 파일이 없다 (재료 칸의 흐린 그림만 GUI 스프라이트).
 */
public final class ChipExchangeScreen extends AbstractContainerScreen<ChipExchangeMenu> {
    // 창: 얼음빛 회청색, 바닐라처럼 위·왼쪽은 밝고 아래·오른쪽은 어두운 테두리
    private static final int EDGE = 0xFF1C2532, LIGHT = 0xFFF6FAFD, PANEL = 0xFFC9D3DE, SHADE = 0xFF6F7E92, INK = 0xFF2E3B4F;
    private static final int SNOW = 0xFFFFFFFF, SNOW_SHADE = 0xFFDCE6F0;
    // 칸: 바닐라 칸 모양을 얼음빛으로
    private static final int SLOT_DARK = 0xFF2A3A4E, SLOT_LIGHT = 0xFFF3F7FC, SLOT_IN = 0xFF9DB2C7;
    // 교환대: 룰렛 베팅판 펠트 (RouletteTable.FELT) 와 금빛 테두리
    private static final int FELT = 0xFF1D4F73, FELT_DARK = 0xFF123650, FELT_DEEP = 0xFF0B2436, FELT_LIGHT = 0xFF2A6A94,
            TRIM = 0xFFC9A55A, GOLD = 0xFFE8C46A, RATE = 0xFFDCE7F2;
    private static final int FELT_X0 = 7, FELT_Y0 = 17, FELT_X1 = 169, FELT_Y1 = 75, RATE_Y = 42, CHIP_Y = 53, BUTTON_Y = 79;

    private Button starterButton, exchangeButton;
    private Boolean shownStarter;
    private long shownValue = -1;

    public ChipExchangeScreen(ChipExchangeMenu menu, Inventory inv, Component title) {
        super(menu, inv, title, ChipExchangeMenu.WIDTH, ChipExchangeMenu.HEIGHT);
    }

    @Override
    protected void init() {
        super.init();
        starterButton = addRenderableWidget(Button.builder(Component.empty(), b -> press(ChipExchangeMenu.BUTTON_STARTER))
                .bounds(leftPos + 7, topPos + BUTTON_Y, 80, 20).build());
        exchangeButton = addRenderableWidget(Button.builder(Component.empty(), b -> press(ChipExchangeMenu.BUTTON_EXCHANGE))
                .bounds(leftPos + 89, topPos + BUTTON_Y, 80, 20).build());
        shownStarter = null;
        shownValue = -1;
        refresh();
    }

    private void press(int id) {
        if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        refresh();
    }

    /** 무료 칩을 받을 수 있는지와 교환 금액이 바뀌었을 때만 버튼 글·안내를 바꾼다. */
    private void refresh() {
        boolean free = menu.starterAvailable();
        if (shownStarter == null || shownStarter != free) {
            shownStarter = free;
            starterButton.active = free;
            String f = CasinoChips.format(CasinoBank.STARTER);
            starterButton.setMessage(free ? Component.translatable("casino.newyearcountdown.exchange.starter", f)
                    : Component.translatable("casino.newyearcountdown.exchange.starter.done"));
            starterButton.setTooltip(Tooltip.create(free ? Component.translatable("casino.newyearcountdown.exchange.starter.tip", f)
                    : Component.translatable("casino.newyearcountdown.claim.used")));
        }
        long v = menu.exchangeValue();
        if (v != shownValue) {
            shownValue = v;
            exchangeButton.active = v > 0;
            exchangeButton.setMessage(v > 0 ? Component.translatable("casino.newyearcountdown.exchange.go.value", CasinoChips.format(v))
                    : Component.translatable("casino.newyearcountdown.exchange.go"));
            exchangeButton.setTooltip(Tooltip.create(Component.translatable("casino.newyearcountdown.exchange.go.tip")));
        }
    }

    // ------------------------------------------------------------------ 그리기

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        super.extractBackground(ctx, mouseX, mouseY, delta);
        int x = leftPos, y = topPos;
        panel(ctx, x, y, imageWidth, imageHeight);
        snowCap(ctx, x, y, imageWidth);
        table(ctx, x + FELT_X0, y + FELT_Y0, x + FELT_X1, y + FELT_Y1);
        for (Slot s : menu.slots) slot(ctx, x + s.x - 1, y + s.y - 1);
        for (int t = 0; t < CasinoChips.MATERIALS; t++) chipPreview(ctx, t, x + ChipExchangeMenu.slotX(t), y + CHIP_Y);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor ctx, int mouseX, int mouseY) {
        ctx.text(font, title, titleLabelX, titleLabelY, INK, false);
        ctx.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, INK, false);
        if (minecraft.player != null) {
            Component held = Component.translatable("casino.newyearcountdown.exchange.balance", CasinoChips.format(CasinoBank.chipValue(minecraft.player)));
            ctx.text(font, held, imageWidth - 8 - font.width(held), titleLabelY, INK, false);
        }
        for (int t = 0; t < CasinoChips.MATERIALS; t++) {
            String rate = CasinoChips.EXCHANGE_COST[t] + " → " + CasinoChips.EXCHANGE_GIVES[t];
            ctx.centeredText(font, rate, ChipExchangeMenu.slotX(t) + 8, RATE_Y, RATE);
        }
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor ctx, int mouseX, int mouseY) {
        super.extractTooltip(ctx, mouseX, mouseY);
        if (!menu.getCarried().isEmpty()) return;
        int tier = -1;
        boolean preview = false;
        if (hoveredSlot != null && hoveredSlot.index < CasinoChips.MATERIALS && !hoveredSlot.hasItem()) {
            tier = hoveredSlot.index;
        } else {
            for (int t = 0; t < CasinoChips.MATERIALS; t++) {
                if (isHovering(ChipExchangeMenu.slotX(t) - 1, CHIP_Y - 1, 18, 18, mouseX, mouseY)) {
                    tier = t;
                    preview = true;
                }
            }
        }
        if (tier < 0) return;
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("casino.newyearcountdown.exchange.slot", ChipExchangeMenu.materialName(tier),
                CasinoChips.EXCHANGE_COST[tier], Casino.chipName(tier), CasinoChips.EXCHANGE_GIVES[tier]));
        lines.add(Component.translatable("casino.newyearcountdown.exchange.value", Casino.chipName(tier),
                CasinoChips.format(CasinoChips.VALUES[tier])).withStyle(ChatFormatting.GRAY));
        int n = menu.chipsIn(tier);
        if (preview && n > 0) {
            lines.add(Component.translatable("casino.newyearcountdown.exchange.preview", Casino.chipName(tier), n).withStyle(ChatFormatting.GOLD));
        }
        ctx.setTooltipForNextFrame(font, lines, Optional.empty(), mouseX, mouseY);
    }

    /** 바닐라 창처럼 모서리를 한 칸 깎은 테두리, 위·왼쪽 밝은 띠, 아래·오른쪽 그늘. */
    public static void panel(GuiGraphicsExtractor ctx, int x, int y, int w, int h) {
        int r = x + w, b = y + h;
        ctx.fill(x + 2, y, r - 2, b, EDGE);
        ctx.fill(x, y + 2, r, b - 2, EDGE);
        ctx.fill(x + 1, y + 1, r - 1, b - 1, SHADE);
        ctx.fill(x + 1, y + 1, r - 3, b - 3, LIGHT);
        ctx.fill(x + 3, y + 3, r - 3, b - 3, PANEL);
        for (int[] c : new int[][] {{x + 1, y + 1}, {r - 2, y + 1}, {x + 1, b - 2}, {r - 2, b - 2}}) ctx.fill(c[0], c[1], c[0] + 1, c[1] + 1, EDGE);
    }

    /**
     * 창 윗변에 쌓인 눈: 4픽셀마다 높이(0~3픽셀)가 다른 눈더미가 테두리 위로 솟고, 테두리 선이 눈더미를 따라 계단처럼 올라간다.
     * 모서리 두 칸은 비워 둔다. 먼저 모든 더미의 윤곽(한 칸 큰 사각형)을 칠하고 그 위에 눈을 칠해 이웃 더미와의 턱만 선으로 남긴다.
     */
    public static void snowCap(GuiGraphicsExtractor ctx, int x, int y, int w) {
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

    /** 교환대: 창에 파묻힌 펠트, 안쪽 금빛 테두리, 단계 사이 점선. */
    private static void table(GuiGraphicsExtractor ctx, int x0, int y0, int x1, int y1) {
        ctx.fill(x0 - 1, y0 - 1, x1 + 1, y1 + 1, SHADE);
        ctx.fill(x0, y1, x1 + 1, y1 + 1, LIGHT);
        ctx.fill(x1, y0, x1 + 1, y1 + 1, LIGHT);
        ctx.fill(x0, y0, x1, y1, FELT);
        ctx.fill(x0 + 2, y0 + 2, x1 - 2, y0 + 3, TRIM);
        ctx.fill(x0 + 2, y1 - 3, x1 - 2, y1 - 2, TRIM);
        ctx.fill(x0 + 2, y0 + 2, x0 + 3, y1 - 2, TRIM);
        ctx.fill(x1 - 3, y0 + 2, x1 - 2, y1 - 2, TRIM);
        for (int t = 1; t < CasinoChips.MATERIALS; t++) {
            int lx = x0 - FELT_X0 + ChipExchangeMenu.slotX(t) - 8;
            for (int ly = y0 + 6; ly < y1 - 6; ly += 4) ctx.fill(lx, ly, lx + 1, ly + 2, FELT_LIGHT);
        }
    }

    /** 바닐라 칸 모양 (18 x 18, 위·왼쪽 그늘, 아래·오른쪽 빛). */
    public static void slot(GuiGraphicsExtractor ctx, int x, int y) {
        ctx.fill(x, y, x + 18, y + 18, SLOT_IN);
        ctx.fill(x, y, x + 17, y + 1, SLOT_DARK);
        ctx.fill(x, y, x + 1, y + 17, SLOT_DARK);
        ctx.fill(x + 1, y + 17, x + 18, y + 18, SLOT_LIGHT);
        ctx.fill(x + 17, y + 1, x + 18, y + 18, SLOT_LIGHT);
    }

    /** 받을 칩 미리보기: 칩 그림, 받을 개수가 있으면 금빛 테두리와 개수. */
    private void chipPreview(GuiGraphicsExtractor ctx, int tier, int x, int y) {
        int n = menu.chipsIn(tier);
        int fx = x - 1, fy = y - 1;
        if (n > 0) {
            ctx.fill(fx - 1, fy - 1, fx + 19, fy + 19, GOLD);
            ctx.fill(fx, fy, fx + 18, fy + 18, FELT_DARK);
        } else {
            ctx.fill(fx, fy, fx + 18, fy + 18, FELT_DARK);
            ctx.fill(fx, fy, fx + 17, fy + 1, FELT_DEEP);
            ctx.fill(fx, fy, fx + 1, fy + 17, FELT_DEEP);
            ctx.fill(fx + 1, fy + 17, fx + 18, fy + 18, FELT_LIGHT);
            ctx.fill(fx + 17, fy + 1, fx + 18, fy + 18, FELT_LIGHT);
        }
        ItemStack chip = new ItemStack(Casino.chip(tier));
        ctx.item(chip, x, y);
        if (n > 0) ctx.itemDecorations(font, chip, x, y, String.valueOf(n));
    }
}
