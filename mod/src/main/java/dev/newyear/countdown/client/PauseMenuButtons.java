package dev.newyear.countdown.client;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.network.chat.Component;

/**
 * ESC 메뉴: 설정 줄과 연결 끊기 사이에 [하이라이트 영상] [카운트다운 설정] 한 줄,
 * 그 아래 [표시 이름 설정] 한 줄을 끼운다 (이 모드가 없는 서버에서는 표시 이름 줄을 뺀다). 관리자에게는 그 줄을 반으로 나눠 [관리자 도구] 를 함께 둔다.
 * 바닐라 메뉴는 두 칸 격자(반 칸 98, 한 줄 204, 줄 간격 24)를 화면 위아래 여백의 1:3 자리에 둔다.
 * 그 배치를 그대로 따르도록, 늘어난 높이의 1/4 만큼 위 줄들을 올리고 나머지만큼 연결 끊기부터 아래를 내린다.
 */
final class PauseMenuButtons {
    private static final int FULL = 204, HALF = 98, ROW = 24, COLUMN = 106;

    private PauseMenuButtons() {
    }

    static void register(KeyMapping replayKey, KeyMapping settingsKey) {
        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof PauseScreen pause && pause.showsPauseMenu() && client.player != null) add(client, pause, replayKey, settingsKey);
        });
    }

    private static void add(Minecraft mc, PauseScreen screen, KeyMapping replayKey, KeyMapping settingsKey) {
        List<AbstractWidget> widgets = Screens.getWidgets(screen);
        Button bottom = null;
        for (AbstractWidget w : widgets) {
            if (w instanceof Button b && b.getWidth() == FULL && (bottom == null || b.getY() > bottom.getY())) bottom = b;
        }
        if (bottom == null) return;
        boolean nameEditor = canEditDisplayName(mc), admin = AdminToolsScreen.allowed(mc);
        int extra = (nameEditor || admin ? 2 : 1) * ROW;
        int up = Math.round(extra * 0.25f);
        int x = bottom.getX(), y = bottom.getY() - up;
        for (AbstractWidget w : widgets) {
            if (w instanceof StringWidget) continue;   // 제목('게임 메뉴')은 바닐라도 제자리
            w.setY(w.getY() < bottom.getY() ? w.getY() - up : w.getY() + extra - up);
        }

        List<AbstractWidget> added = new ArrayList<>();
        added.add(Button.builder(Component.translatable("menu.newyearcountdown.replay"),
                        b -> mc.gui.setScreen(new dev.newyear.countdown.client.replay.ReplayScreen()))
                .tooltip(Tooltip.create(withKey("menu.newyearcountdown.replay.tip", replayKey)))
                .bounds(x, y, HALF, 20).build());
        added.add(Button.builder(Component.translatable("menu.newyearcountdown.settings"),
                        b -> mc.gui.setScreen(new SettingsScreen(screen)))
                .tooltip(Tooltip.create(withKey("menu.newyearcountdown.settings.tip", settingsKey)))
                .bounds(x + COLUMN, y, HALF, 20).build());
        if (nameEditor) {
            // 서버가 /displayname 으로 편집기를 열어 준다 (권한·대상 확인은 서버가 한다)
            added.add(Button.builder(Component.translatable("menu.newyearcountdown.display_name"), b -> {
                        b.active = false;
                        mc.getConnection().sendCommand("displayname");
                    })
                    .tooltip(Tooltip.create(Component.translatable("menu.newyearcountdown.display_name.tip")))
                    .bounds(x, y + ROW, admin ? HALF : FULL, 20).build());
        }
        if (admin) {
            added.add(Button.builder(Component.translatable("menu.newyearcountdown.admin_tools"), b -> mc.gui.setScreen(new AdminToolsScreen(screen)))
                    .tooltip(Tooltip.create(Component.translatable("menu.newyearcountdown.admin_tools.tip")))
                    .bounds(nameEditor ? x + COLUMN : x, y + ROW, nameEditor ? HALF : FULL, 20).build());
        }
        widgets.addAll(added);
    }

    /** 서버는 쓸 수 있는 명령만 보내 주므로, 받은 명령 목록에 /displayname 이 있으면 자기 이름을 바꿀 수 있다 (이 모드가 있는 서버면 누구나). */
    private static boolean canEditDisplayName(Minecraft mc) {
        var connection = mc.getConnection();
        return connection != null && connection.getCommands().getRoot().getChild("displayname") != null;
    }

    /** 설명 + 단축키가 정해져 있으면 "(단축키: F9)". */
    private static Component withKey(String key, KeyMapping mapping) {
        Component tip = Component.translatable(key);
        if (mapping.isUnbound()) return tip;
        return Component.empty().append(tip).append("\n")
                .append(Component.translatable("menu.newyearcountdown.shortcut", mapping.getTranslatedKeyMessage()).withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
