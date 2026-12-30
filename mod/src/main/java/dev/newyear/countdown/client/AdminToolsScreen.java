package dev.newyear.countdown.client;

import dev.newyear.countdown.ai.AiConfig;
import dev.newyear.countdown.ai.WishChips;
import dev.newyear.countdown.ai.WishEngine;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.client.ai.AiClientState;
import dev.newyear.countdown.jjan.JjanHappyHour;
import dev.newyear.countdown.omikuji.OmikujiAdmin;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 관리자 도구 (ESC 메뉴, 관리자에게만 보인다): 해피아워를 열고 끝내고, 소원 값 배수를 바꾸고, 모두가 뽑은 오미쿠지 기록을 본다.
 * 해피아워는 /jjan happy, 소원 값은 /wishai multiplier 를 쓸 수 있는 사람, 오미쿠지 기록은 첫눈 관리를 열 수 있는 계정만. 모두 서버가 다시 확인한다. 상태는 서버가 알려 준 것(JjanClient)을 보여 준다.
 */
final class AdminToolsScreen extends Screen {
    private static final int W = 204, HALF = 98, COLUMN = 106;
    /** 해피아워 판, 소원 값 판의 높이와 판 사이 틈. */
    private static final int HAPPY_H = 78, WISH_H = 64, GAP = 6;
    private static final int[] LENGTHS = {3, 5, 10, 15, 30, 60};
    private static final int PANEL = 0xA0101216, LINE = 0x40FFFFFF, GOLD = 0xFFF4CB3C, TEXT = 0xFFE4E8EE, DIM = 0xFFA9B2BD;

    private final Screen parent;
    private int minutes = JjanHappyHour.MINUTES;
    private int left, top;
    private Button length, toggle, apply;
    private EditBox multiplier;
    /** 배수 칸에 적던 글 (창 크기가 바뀌어도 남긴다). 손대지 않았으면 null. */
    private String draft;
    private boolean canHappy, canWish;

    AdminToolsScreen(Screen parent) {
        super(Component.translatable("screen.newyearcountdown.admin_tools"));
        this.parent = parent;
    }

    /** 관리자 도구에서 쓸 수 있는 것이 하나라도 있는지. */
    static boolean allowed(Minecraft mc) {
        return happyAllowed(mc) || wishAllowed(mc) || omikujiAllowed(mc) || ZoneClient.manage;
    }

    private static boolean happyAllowed(Minecraft mc) {
        return command(mc, "jjan", "happy");
    }

    private static boolean wishAllowed(Minecraft mc) {
        return command(mc, "wishai", "multiplier");
    }

    /** 서버는 쓸 수 있는 명령만 보내 주므로, 받은 명령 목록에 있으면 쓸 수 있다. */
    private static boolean command(Minecraft mc, String root, String child) {
        var connection = mc.getConnection();
        if (connection == null) return false;
        var node = connection.getCommands().getRoot().getChild(root);
        return node != null && node.getChild(child) != null;
    }

    /** 첫눈 관리를 열 수 있는 계정인지. */
    private static boolean omikujiAllowed(Minecraft mc) {
        return mc.player != null && WishEngine.OWNERS.contains(mc.player.getUUID()) && ClientPlayNetworking.canSend(OmikujiAdmin.RequestC2S.ID);
    }

    private static Component t(String key, Object... args) {
        return Component.translatable("screen.newyearcountdown.admin_tools." + key, args);
    }

    private static void send(String command) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection != null) connection.sendCommand(command);
    }

    /** 배수 칸에 적힌 값. 숫자가 아니거나 범위 밖이면 NaN. */
    private double typed() {
        try {
            double v = Math.round(Double.parseDouble(multiplier.getValue().trim()) * 100) / 100.0;
            return v >= AiConfig.MIN_PRICE_MULTIPLIER && v <= AiConfig.MAX_PRICE_MULTIPLIER ? v : Double.NaN;
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    @Override
    protected void init() {
        canHappy = happyAllowed(minecraft);
        canWish = wishAllowed(minecraft);
        List<Button.Builder> tools = new ArrayList<>();
        if (omikujiAllowed(minecraft)) tools.add(Button.builder(t("omikuji_open"), b -> ClientPlayNetworking.send(new OmikujiAdmin.RequestC2S())));
        if (ZoneClient.manage) {
            tools.add(Button.builder(Component.translatable("zone.newyearcountdown.title"), b -> minecraft.gui.setScreen(new ZoneScreen(this))));
            tools.add(Button.builder(Component.translatable("lights.newyearcountdown.title"), b -> minecraft.gui.setScreen(new dev.newyear.countdown.client.decor.LightGroupScreen(this))));
        }
        int panels = HAPPY_H + GAP + (canWish ? WISH_H + GAP : 0), rows = (tools.size() + 1) / 2 + 1;
        left = (width - W) / 2;
        top = Math.max(18, (height - panels - rows * 24 + 4 + 16) / 2);
        int y = top + 50;
        length = addRenderableWidget(Button.builder(Component.empty(), b -> {
            int i = 0;
            while (i < LENGTHS.length && LENGTHS[i] <= minutes) i++;
            minutes = LENGTHS[i % LENGTHS.length];
            refresh();
        }).bounds(left, y, HALF, 20).build());
        toggle = addRenderableWidget(Button.builder(Component.empty(), b -> send("jjan happy " + (JjanClient.happy() ? "stop" : "start " + minutes)))
                .bounds(left + COLUMN, y, HALF, 20).build());
        multiplier = null;
        if (canWish) {
            y = top + HAPPY_H + GAP + 37;
            multiplier = new EditBox(font, left, y, HALF, 20, t("wish"));
            multiplier.setMaxLength(5);
            multiplier.setValue(draft != null ? draft : WishChips.multiplierText(AiClientState.chipMultiplier));
            multiplier.setResponder(s -> draft = s);
            addRenderableWidget(multiplier);
            apply = addRenderableWidget(Button.builder(t("wish_apply"), b -> {
                double v = typed();
                if (!Double.isNaN(v)) send("wishai multiplier " + WishChips.multiplierText(v));
            }).bounds(left + COLUMN, y, HALF, 20).build());
        }
        // 나머지 도구는 한 줄에 둘씩, 홀로 남으면 한 줄을 다 쓴다
        y = top + panels;
        for (int i = 0; i < tools.size(); i++) {
            boolean alone = i % 2 == 0 && i == tools.size() - 1;
            addRenderableWidget(tools.get(i).bounds(left + i % 2 * COLUMN, y + i / 2 * 24, alone ? W : HALF, 20).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("screen.newyearcountdown.done"), b -> onClose())
                .bounds(left, y + (rows - 1) * 24, W, 20).build());
        refresh();
    }

    private void refresh() {
        boolean open = JjanClient.happy();
        length.setMessage(t("happy_length", minutes));
        length.active = canHappy && !open;
        toggle.active = canHappy;
        toggle.setMessage(t(open ? "happy_stop" : "happy_start"));
        if (multiplier != null) {
            double v = typed();
            apply.active = !Double.isNaN(v) && v != AiClientState.chipMultiplier;
        }
    }

    @Override
    public void tick() {
        refresh();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(left - 8, top, left + W + 8, top + HAPPY_H, PANEL);
        ctx.outline(left - 8, top, W + 16, HAPPY_H, LINE);
        if (canWish) wishPanel(ctx, top + HAPPY_H + GAP);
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

    /** 소원 값 배수: 지금 배수와, 적은 배수로 바꾸면 소원 한 번이 칩 몇 개쯤 되는지. */
    private void wishPanel(GuiGraphicsExtractor ctx, int y) {
        ctx.fill(left - 8, y, left + W + 8, y + WISH_H, PANEL);
        ctx.outline(left - 8, y, W + 16, WISH_H, LINE);
        double now = AiClientState.chipMultiplier, next = typed();
        ctx.text(font, t("wish"), left, y + 8, GOLD);
        Component state = t("wish_now", WishChips.multiplierText(now));
        ctx.text(font, state, left + W - font.width(state), y + 8, TEXT);
        String typical = CasinoChips.format(AiClientState.chipTypical);
        Component line;
        if (Double.isNaN(next)) line = t("wish_range", WishChips.multiplierText(AiConfig.MIN_PRICE_MULTIPLIER), WishChips.multiplierText(AiConfig.MAX_PRICE_MULTIPLIER));
        else if (!AiClientState.chipsEnabled) line = t("wish_off");
        else if (next == now) line = t("wish_typical", typical);
        else line = t("wish_preview", typical, CasinoChips.format(Math.round(AiClientState.chipTypical / now * next)));
        ctx.text(font, line, left, y + 22, DIM);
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
