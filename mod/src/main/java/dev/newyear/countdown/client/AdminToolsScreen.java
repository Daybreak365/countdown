package dev.newyear.countdown.client;

import dev.newyear.countdown.jjan.JjanHappyHour;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 관리자 도구 (ESC 메뉴, 관리자에게만 보인다): 해피아워를 열고 끝낸다.
 * 버튼은 /jjan happy 명령을 보낼 뿐이라 권한은 서버가 다시 확인한다. 상태는 서버가 알려 준 것(JjanClient)을 보여 준다.
 */
final class AdminToolsScreen extends Screen {
    private static final int W = 204, HALF = 98, COLUMN = 106;
    private static final int[] LENGTHS = {3, 5, 10, 15, 30, 60};
    private static final int PANEL = 0xA0101216, LINE = 0x40FFFFFF, GOLD = 0xFFF4CB3C, TEXT = 0xFFE4E8EE, DIM = 0xFFA9B2BD;

    private final Screen parent;
    private int minutes = JjanHappyHour.MINUTES;
    private int left, top;
    private Button length, toggle;

    AdminToolsScreen(Screen parent) {
        super(Component.translatable("screen.newyearcountdown.admin_tools"));
        this.parent = parent;
    }

    /** 서버는 쓸 수 있는 명령만 보내 주므로, 받은 명령 목록에 /jjan happy 가 있으면 관리자다. */
    static boolean allowed(Minecraft mc) {
        var connection = mc.getConnection();
        if (connection == null) return false;
        var jjan = connection.getCommands().getRoot().getChild("jjan");
        return jjan != null && jjan.getChild("happy") != null;
    }

    private static Component t(String key, Object... args) {
        return Component.translatable("screen.newyearcountdown.admin_tools." + key, args);
    }

    private static void happy(String args) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection != null) connection.sendCommand("jjan happy " + args);
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = Math.max(34, height / 2 - 62);
        int y = top + 50;
        length = addRenderableWidget(Button.builder(Component.empty(), b -> {
            int i = 0;
            while (i < LENGTHS.length && LENGTHS[i] <= minutes) i++;
            minutes = LENGTHS[i % LENGTHS.length];
            refresh();
        }).bounds(left, y, HALF, 20).build());
        toggle = addRenderableWidget(Button.builder(Component.empty(), b -> happy(JjanClient.happy() ? "stop" : "start " + minutes))
                .bounds(left + COLUMN, y, HALF, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.newyearcountdown.done"), b -> onClose())
                .bounds(left, y + 32, W, 20).build());
        refresh();
    }

    private void refresh() {
        boolean open = JjanClient.happy();
        length.setMessage(t("happy_length", minutes));
        length.active = !open;
        toggle.setMessage(t(open ? "happy_stop" : "happy_start"));
    }

    @Override
    public void tick() {
        refresh();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(left - 8, top, left + W + 8, top + 78, PANEL);
        ctx.outline(left - 8, top, W + 16, 78, LINE);
        super.extractRenderState(ctx, mouseX, mouseY, delta);
        ctx.centeredText(font, title, width / 2, top - 16, 0xFFFFFFFF);
        boolean open = JjanClient.happy();
        ctx.text(font, t("happy"), left, top + 8, GOLD);
        Component state = open ? t("happy_open", JjanClient.happyClock()) : t("happy_closed");
        ctx.text(font, state, left + W - font.width(state), top + 8, open ? TEXT : DIM);
        int y = top + 22;
        for (var line : font.split(t("happy_desc", JjanHappyHour.WISH_OFF), W)) {
            ctx.text(font, line, left, y, DIM);
            y += 11;
        }
    }

    /** 혼자 하는 월드에서도 버튼이 바로 듣도록 게임을 멈추지 않는다. */
    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().gui.setScreen(parent);
    }
}
