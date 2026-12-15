package dev.newyear.countdown.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.PokerBlockEntity;
import dev.newyear.countdown.casino.PokerPackets;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * 포커 금액 창: 바이인 · 칩 더 올리기 · 레이즈(베팅) · 카지노 홀덤 앤티. 서버가 AskS2C 로 열고, 고른 금액을 AmountC2S 로 보낸다 (서버가 다시 확인).
 * 화면 아래쪽 작은 판이라 테이블이 그대로 보인다 (배경을 흐리게 하지 않고 게임도 멈추지 않는다).
 * 줄: 제목과 안내 · 금액 슬라이더 (마우스 휠·− + 로 한 칸씩) · 빠른 금액 버튼 · 확인 / 취소 (Enter / Esc).
 * 내 차례가 지나거나 자리가 찼으면 저절로 닫힌다.
 */
public final class PokerAmountScreen extends Screen {
    private static final int W = 236, H = 104;
    private static final int EDGE = 0xFF1C2532, LIGHT = 0xFFF6FAFD, PANEL = 0xFFC9D3DE, SHADE = 0xFF6F7E92, INK = 0xFF2E3B4F;
    private static final int FELT = 0xFF17505A, FELT_DARK = 0xFF0F3A42, GOLD = 0xFFE8C46A, TEXT = 0xFFEFF5EC;

    private final BlockPos pos;
    private final int mode, seat;
    private final long[] v;
    private final long min, max, step;
    private long amount;
    private Slider slider;
    private Button confirm;
    private int left, top;

    public PokerAmountScreen(BlockPos pos, int mode, int seat, long[] values) {
        super(Component.translatable("casino.newyearcountdown.poker.ask." + mode));
        this.pos = pos.immutable();
        this.mode = mode;
        this.seat = seat;
        this.v = values.length >= 3 ? values : new long[]{1, 1, 1};
        this.min = Math.max(1, v[0]);
        this.max = Math.max(min, v[1]);
        this.step = niceStep(max - min, mode == PokerBlockEntity.ASK_RAISE && v.length > 8 ? v[8] : 1);
        this.amount = clamp(v[2]);
    }

    /** 슬라이더 한 칸: 범위의 약 1/40 을 1·2·5 × 10ⁿ 로 (레이즈는 큰 블라인드 단위 이상). */
    private static long niceStep(long range, long unit) {
        double raw = Math.max(1, range / 40.0);
        double p = Math.pow(10, Math.floor(Math.log10(raw)));
        long s = (long) (raw / p <= 1 ? p : raw / p <= 2 ? 2 * p : raw / p <= 5 ? 5 * p : 10 * p);
        s = Math.max(1, s);
        if (unit > 1 && s < unit) s = unit;
        return s;
    }

    private long clamp(long a) {
        return Math.max(min, Math.min(max, a));
    }

    /** 칸에 맞추되 최소·최대는 늘 고를 수 있게. */
    private long snap(long a) {
        if (a >= max) return max;
        if (a <= min) return min;
        long s = Math.round((double) a / step) * step;
        return clamp(s);
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = Math.max(4, height - H - 64);
        slider = new Slider(left + 30, top + 26, W - 60, 16);
        addRenderableWidget(slider);
        addRenderableWidget(Button.builder(Component.literal("−"), b -> nudge(-1)).bounds(left + 8, top + 26, 20, 16).build());
        addRenderableWidget(Button.builder(Component.literal("+"), b -> nudge(1)).bounds(left + W - 28, top + 26, 20, 16).build());
        long[][] presets = presets();
        String[] names = presetNames();
        int n = presets.length, bw = (W - 16 - (n - 1) * 4) / n;
        for (int i = 0; i < n; i++) {
            long target = presets[i][0];
            addRenderableWidget(Button.builder(Component.translatable("casino.newyearcountdown.poker.preset." + names[i]), b -> set(target))
                    .bounds(left + 8 + i * (bw + 4), top + 46, bw, 16).build());
        }
        confirm = addRenderableWidget(Button.builder(confirmText(), b -> send()).bounds(left + 8, top + H - 24, W / 2 - 12, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"), b -> onClose()).bounds(left + W / 2 + 4, top + H - 24, W / 2 - 12, 18).build());
        setInitialFocus(confirm);
    }

    private long[][] presets() {
        return switch (mode) {
            case PokerBlockEntity.ASK_RAISE -> new long[][]{{min}, {v.length > 3 ? v[3] : min}, {v.length > 4 ? v[4] : max}, {max}};
            case PokerBlockEntity.ASK_ANTE -> new long[][]{{min}, {clamp(min * 2)}, {clamp(min * 5)}, {max}};
            case PokerBlockEntity.ASK_TOPUP -> new long[][]{{clamp(Math.max(1, max / 4))}, {clamp(Math.max(1, max / 2))}, {max}};
            default -> new long[][]{{min}, {snap((min + max) / 2)}, {max}};
        };
    }

    private String[] presetNames() {
        return switch (mode) {
            case PokerBlockEntity.ASK_RAISE -> new String[]{"min", "half_pot", "pot", "allin"};
            case PokerBlockEntity.ASK_ANTE -> new String[]{"min", "x2", "x5", "max"};
            case PokerBlockEntity.ASK_TOPUP -> new String[]{"quarter", "half", "max"};
            default -> new String[]{"min", "half", "max"};
        };
    }

    private Component confirmText() {
        String k = "casino.newyearcountdown.poker.confirm.";
        String f = CasinoChips.format(amount);
        return switch (mode) {
            case PokerBlockEntity.ASK_RAISE -> amount >= max ? Component.translatable(k + "allin", f)
                    : Component.translatable(v.length > 5 && v[5] == 0 ? k + "bet" : k + "raise", f);
            case PokerBlockEntity.ASK_ANTE -> Component.translatable(k + "ante", f);
            case PokerBlockEntity.ASK_TOPUP -> Component.translatable(k + "topup", f);
            default -> Component.translatable(k + "buyin", f);
        };
    }

    private void nudge(int dir) {
        set(snap(amount + dir * step));
    }

    private void set(long a) {
        amount = clamp(a);
        if (slider != null) slider.sync();
        if (confirm != null) confirm.setMessage(confirmText());
    }

    private void send() {
        ClientPlayNetworking.send(new PokerPackets.AmountC2S(pos, mode, seat, amount));
        onClose();
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (dy != 0) {
            nudge(dy > 0 ? 1 : -1);
            return true;
        }
        return super.mouseScrolled(x, y, dx, dy);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) {
            send();
            return true;
        }
        if (event.key() == InputConstants.KEY_UP || event.key() == InputConstants.KEY_RIGHT) {
            nudge(1);
            return true;
        }
        if (event.key() == InputConstants.KEY_DOWN || event.key() == InputConstants.KEY_LEFT) {
            nudge(-1);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        super.tick();
        if (minecraft == null || minecraft.level == null || !(minecraft.level.getBlockEntity(pos) instanceof PokerBlockEntity be)) {
            onClose();
            return;
        }
        boolean ok = switch (mode) {
            case PokerBlockEntity.ASK_RAISE -> be.phase == PokerBlockEntity.BETTING && be.activeSeat() == seat;
            case PokerBlockEntity.ASK_BUYIN -> !be.seats[seat].taken();
            case PokerBlockEntity.ASK_ANTE -> be.phase == PokerBlockEntity.OPEN && be.seatedCount() == 1;
            default -> PokerClient.isMine(be.seats[seat]) && !(be.seats[seat].inHand && be.inHand());
        };
        if (!ok) onClose();
    }

    /** 배경을 흐리게 하지 않는다: 테이블이 그대로 보이게. */
    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        int x = left, y = top, r = x + W, b = y + H;
        ctx.fill(x + 2, y, r - 2, b, EDGE);
        ctx.fill(x, y + 2, r, b - 2, EDGE);
        ctx.fill(x + 1, y + 1, r - 1, b - 1, SHADE);
        ctx.fill(x + 1, y + 1, r - 3, b - 3, LIGHT);
        ctx.fill(x + 3, y + 3, r - 3, b - 3, PANEL);
        ctx.fill(x + 5, y + 5, r - 5, y + 23, FELT);
        ctx.fill(x + 6, y + 21, r - 6, y + 22, GOLD);
        ctx.text(font, title, x + 9, y + 9, GOLD, false);
        Component info = info();
        ctx.text(font, info, r - 9 - font.width(info), y + 9, TEXT, false);
        ctx.fill(x + 5, y + 24, r - 5, y + 64, FELT_DARK & 0x30FFFFFF | 0x30000000);
        super.extractRenderState(ctx, mouseX, mouseY, delta);
        Component tip = Component.translatable("casino.newyearcountdown.poker.ask.keys");
        ctx.text(font, tip, x + 9, y + 67, INK, false);
    }

    private Component info() {
        String k = "casino.newyearcountdown.poker.ask.info.";
        return switch (mode) {
            case PokerBlockEntity.ASK_RAISE -> Component.translatable(k + "raise", CasinoChips.format(v.length > 6 ? Math.max(0, v[5] - v[6]) : 0),
                    CasinoChips.format(v.length > 7 ? v[7] : 0));
            case PokerBlockEntity.ASK_ANTE -> Component.translatable(k + "ante", CasinoChips.format(amount * 2), CasinoChips.format(v.length > 3 ? v[3] : 0));
            case PokerBlockEntity.ASK_TOPUP -> Component.translatable(k + "topup", CasinoChips.format(v.length > 3 ? v[3] : 0));
            default -> Component.translatable(k + "buyin", CasinoChips.format(v.length > 3 ? v[3] : 0));
        };
    }

    /** 금액 슬라이더: 0..1 ↔ 최소..최대 (칸에 맞춘다). */
    private final class Slider extends AbstractSliderButton {
        Slider(int x, int y, int w, int h) {
            super(x, y, w, h, Component.empty(), 0);
            sync();
        }

        void sync() {
            value = max > min ? (amount - min) / (double) (max - min) : 1;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(CasinoChips.format(amount)));
        }

        @Override
        protected void applyValue() {
            long a = snap(min + Math.round(value * (max - min)));
            amount = a;
            if (confirm != null) confirm.setMessage(confirmText());
        }
    }
}
