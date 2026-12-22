package dev.newyear.countdown.client;

import dev.newyear.countdown.ai.WishEngine;
import dev.newyear.countdown.jjan.JjanHappyHour;
import dev.newyear.countdown.omikuji.OmikujiAdmin;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 관리자 도구 (ESC 메뉴, 관리자에게만 보인다): 해피아워를 열고 끝내고, 모두가 뽑은 오미쿠지 기록을 본다.
 * 해피아워는 /jjan happy 를 쓸 수 있는 사람, 오미쿠지 기록은 첫눈 관리를 열 수 있는 계정만. 둘 다 서버가 다시 확인한다. 상태는 서버가 알려 준 것(JjanClient)을 보여 준다.
 */
final class AdminToolsScreen extends Screen {
    private static final int W = 204, HALF = 98, COLUMN = 106;
    private static final int[] LENGTHS = {3, 5, 10, 15, 30, 60};
    private static final int PANEL = 0xA0101216, LINE = 0x40FFFFFF, GOLD = 0xFFF4CB3C, TEXT = 0xFFE4E8EE, DIM = 0xFFA9B2BD;

    private final Screen parent;
    private int minutes = JjanHappyHour.MINUTES;
    private int left, top;
    private Button length, toggle;
    private boolean canHappy, canOmikuji;

    AdminToolsScreen(Screen parent) {
        super(Component.translatable("screen.newyearcountdown.admin_tools"));
        this.parent = parent;
    }

    /** 관리자 도구에서 쓸 수 있는 것이 하나라도 있는지. */
    static boolean allowed(Minecraft mc) {
        return happyAllowed(mc) || omikujiAllowed(mc) || ZoneClient.manage;
    }

    /** 서버는 쓸 수 있는 명령만 보내 주므로, 받은 명령 목록에 /jjan happy 가 있으면 관리자다. */
    private static boolean happyAllowed(Minecraft mc) {
        var connection = mc.getConnection();
        if (connection == null) return false;
        var jjan = connection.getCommands().getRoot().getChild("jjan");
        return jjan != null && jjan.getChild("happy") != null;
    }

    /** 첫눈 관리를 열 수 있는 계정인지. */
    private static boolean omikujiAllowed(Minecraft mc) {
        return mc.player != null && WishEngine.OWNERS.contains(mc.player.getUUID()) && ClientPlayNetworking.canSend(OmikujiAdmin.RequestC2S.ID);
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
        canHappy = happyAllowed(minecraft);
        canOmikuji = omikujiAllowed(minecraft);
        left = (width - W) / 2;
        top = Math.max(26, height / 2 - (canOmikuji ? 88 : 62) - (ZoneClient.manage ? 24 : 0));
        int y = top + 50;
        length = addRenderableWidget(Button.builder(Component.empty(), b -> {
            int i = 0;
            while (i < LENGTHS.length && LENGTHS[i] <= minutes) i++;
            minutes = LENGTHS[i % LENGTHS.length];
            refresh();
        }).bounds(left, y, HALF, 20).build());
        toggle = addRenderableWidget(Button.builder(Component.empty(), b -> happy(JjanClient.happy() ? "stop" : "start " + minutes))
                .bounds(left + COLUMN, y, HALF, 20).build());
        if (canOmikuji) {
            addRenderableWidget(Button.builder(t("omikuji_open"), b -> ClientPlayNetworking.send(new OmikujiAdmin.RequestC2S())).bounds(left, y + 58, W, 20).build());
            y += 56;
        }
        if (ZoneClient.manage) {
            addRenderableWidget(Button.builder(Component.translatable("zone.newyearcountdown.title"), b -> minecraft.gui.setScreen(new ZoneScreen(this))).bounds(left, y + 32, W, 20).build());
            y += 24;
            addRenderableWidget(Button.builder(Component.translatable("lights.newyearcountdown.title"), b -> minecraft.gui.setScreen(new dev.newyear.countdown.client.decor.LightGroupScreen(this))).bounds(left, y + 32, W, 20).build());
            y += 24;
        }
        addRenderableWidget(Button.builder(Component.translatable("screen.newyearcountdown.done"), b -> onClose())
                .bounds(left, y + 32, W, 20).build());
        refresh();
    }

    private void refresh() {
        boolean open = JjanClient.happy();
        length.setMessage(t("happy_length", minutes));
        length.active = canHappy && !open;
        toggle.active = canHappy;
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
        if (canOmikuji) {
            ctx.fill(left - 8, top + 84, left + W + 8, top + 134, PANEL);
            ctx.outline(left - 8, top + 84, W + 16, 50, LINE);
            ctx.text(font, t("omikuji"), left, top + 92, GOLD);
        }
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
