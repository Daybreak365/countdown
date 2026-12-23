package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.ChipGuide;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

/**
 * 첫 칩 안내 카드 (화면 위 가운데): 칩 그림으로 쪼개기와 합치기를 보여 준다. 해 보면 그 줄에 ✔ 가 켜지고 조금 뒤 사라진다.
 * 창(칩 교환소 등)이 열려 있는 동안에는 숨고 시간도 가지 않는다.
 */
final class ChipGuideHud {
    /** 안 해 봐도 사라지는 때, 쪼갠 뒤 합치기도 볼 수 있게 남겨 두는 때, 둘 다 한 뒤 (틱). */
    private static final int STAY = 500, AFTER_SPLIT = 140, AFTER_BOTH = 40, FADE = 8;
    private static final int GOLD = 0xFFE8C26A, GREEN = 0xFF7BE07B, ROW = 22;

    private static int left, age, tier;
    private static boolean split, merged;

    private ChipGuideHud() {}

    static void init() {
        ClientPlayNetworking.registerGlobalReceiver(ChipGuide.StepS2C.ID, (p, ctx) -> receive(p.step(), p.tier()));
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> left = 0);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (left <= 0 || !visible(mc)) return;
            if (age++ == 0) mc.player.playSound(SoundEvents.UI_TOAST_IN, 0.8f, 1f);
            left--;
        });
        HudElementRegistry.addLast(ModReg.id("chip_guide"), ChipGuideHud::render);
    }

    private static void receive(int step, int t) {
        if (step == ChipGuide.SHOW) {
            left = STAY;
            age = 0;
            tier = Math.clamp(t, 1, CasinoChips.TIERS - 1);
            split = merged = false;
        } else if (left > 0) {
            boolean first = step == ChipGuide.SPLIT ? !split : !merged;
            split |= step == ChipGuide.SPLIT;
            merged |= step == ChipGuide.MERGED;
            if (first) left = split && merged ? AFTER_BOTH : AFTER_SPLIT;
        }
    }

    private static boolean visible(Minecraft mc) {
        return mc.player != null && mc.gui.screen() == null;
    }

    private static Component t(String key, Object... args) {
        return Component.translatable("casino.newyearcountdown.chip.guide." + key, args);
    }

    private static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (left <= 0 || !visible(mc)) return;
        Font f = mc.font;
        int n = CasinoChips.splitInto(tier);
        Component title = t("title"), cut = t("split"), join = t("merge");
        // 칩 → 칩 ×n, 그 오른쪽에 조작, 맨 끝에 ✔ 자리
        int art = 16 + 14 + 18 + 8, w = Math.max(f.width(title), art + Math.max(f.width(cut), f.width(join)) + 12) + 16, h = 21 + ROW * 2 + 3;
        float in = Math.min(1, (age + delta.getGameTimeDeltaPartialTick(false)) / FADE), out = Math.min(1, left / (float) FADE), k = Math.min(in, out);
        int x = (g.guiWidth() - w) / 2, y = Math.round(-h + (h + Math.max(8, g.guiHeight() / 7)) * (1 - (1 - k) * (1 - k)));
        g.fill(x, y, x + w, y + h, 0xD8141014);
        g.outline(x, y, w, h, 0xFF8A6A2C);
        g.text(f, title, x + (w - f.width(title)) / 2, y + 6, GOLD, true);
        g.fill(x + 8, y + 17, x + w - 8, y + 18, 0x50E8C26A);
        ItemStack big = new ItemStack(Casino.chip(tier)), small = new ItemStack(Casino.chip(tier - 1), n);
        row(g, f, x + 8, y + 20, w - 16, big, small, cut, split);
        row(g, f, x + 8, y + 20 + ROW, w - 16, small, big, join, merged);
    }

    private static void row(GuiGraphicsExtractor g, Font f, int x, int y, int w, ItemStack from, ItemStack to, Component how, boolean done) {
        chip(g, f, from, x, y + 2);
        g.text(f, "→", x + 20, y + 7, 0xFFA9A29A, false);
        chip(g, f, to, x + 30, y + 2);
        g.text(f, how, x + 56, y + 7, done ? GREEN : 0xFFFFFFFF, true);
        if (done) g.text(f, "✔", x + w - f.width("✔"), y + 7, GREEN, true);
    }

    private static void chip(GuiGraphicsExtractor g, Font f, ItemStack s, int x, int y) {
        g.item(s, x, y);
        g.itemDecorations(f, s, x, y);
    }
}
