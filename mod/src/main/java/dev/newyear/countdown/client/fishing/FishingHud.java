package dev.newyear.countdown.client.fishing;

import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.fishing.Catch;
import dev.newyear.countdown.fishing.FishFight;
import dev.newyear.countdown.fishing.FishItem;
import dev.newyear.countdown.fishing.FishPackets.CaughtS2C;
import dev.newyear.countdown.fishing.FishPackets.SoldS2C;
import dev.newyear.countdown.fishing.FishMarketLayout;
import dev.newyear.countdown.fishing.FishRules;
import dev.newyear.countdown.fishing.FishRules.Kind;
import dev.newyear.countdown.fishing.FloatEntity;
import dev.newyear.countdown.fishing.WinterRodItem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 낚시 화면 표시. 던질 때: 조준점 아래 힘 막대(조준한 물까지 필요한 힘에 눈금). 줄다리기: 줄 팽팽함 막대, 남은 거리, 고개를 돌릴 쪽 화살표.
 * 낚으면 잠깐 뜨는 카드. 놓치면 까닭 한 줄.
 */
final class FishingHud {
    private static final String K = "fishing.newyearcountdown.";
    private static final int CARD = 62, LINE = 44, HINTS = 3;

    private static @Nullable CaughtS2C card;
    private static int cardTicks;
    private static @Nullable Component line;
    private static int lineTicks, lineColor;

    private FishingHud() {}

    static void tick() {
        if (card != null && ++cardTicks > CARD) card = null;
        if (line != null && ++lineTicks > LINE) line = null;
    }

    static void lost(String reason) {
        say(Component.translatable(K + "lost." + reason), 0xFFFFC9B8);
    }

    static void perfect() {
        say(Component.translatable(K + "perfect"), 0xFFFFE08A);
    }

    static void sold(SoldS2C s) {
        say(Component.translatable(K + "sold", s.count(), CasinoChips.format(s.value())), 0xFFFFE9A8);
        lineTicks = -20;
    }

    private static void say(Component text, int color) {
        line = text;
        lineTicks = 0;
        lineColor = color;
    }

    static void caught(CaughtS2C c) {
        // 물고기가 뛰어오르는 모습을 가리지 않게 조금 늦게 띄운다
        card = c;
        cardTicks = -12;
        line = null;
    }

    // ------------------------------------------------------------------ 그리기

    static void render(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        float pt = tick.getGameTimeDeltaPartialTick(true);
        int cx = ctx.guiWidth() / 2, cy = ctx.guiHeight() / 2;
        Font font = mc.font;
        FishFight f = FishingClient.fight;
        if (f != null && f.result() == FishFight.Result.GOING) fight(ctx, font, f, cx, cy, pt);
        else if (p.isUsingItem() && p.getUseItem().getItem() instanceof WinterRodItem rod) charge(ctx, p, rod, cx, cy, pt);
        else if (FishingClient.bite != null) bite(ctx, cx, cy, pt);
        else if (line == null) market(ctx, mc, p, cx, cy);
        if (card != null && cardTicks >= 0) card(ctx, font, card, cx, pt);
        if (line != null) {
            float t = lineTicks + pt, a = Mth.clamp(Math.min((LINE - t) / 8, 1), 0.05f, 1);
            tag(ctx, font, line, cx, f != null ? cy - 36 : cy + 20, lineColor, a);
        }
    }

    /** 눈밭이나 하늘 앞에서도 읽히도록 어두운 바탕을 깐 글 한 줄. */
    private static void tag(GuiGraphicsExtractor ctx, Font font, Component text, int cx, int y, int color, float alpha) {
        int w = font.width(text), x = cx - w / 2, back = (int) (alpha * 0.62f * 255) << 24 | 0x101820;
        ctx.fill(x - 5, y - 3, x + w + 5, y + 11, back);
        ctx.fill(x - 6, y - 2, x - 5, y + 10, back);
        ctx.fill(x + w + 5, y - 2, x + w + 6, y + 10, back);
        ctx.text(font, text, x, y, (int) (alpha * 255) << 24 | color & 0xFFFFFF, true);
    }

    /** 어판장을 조준하면 조작 안내 한 줄. */
    private static void market(GuiGraphicsExtractor ctx, Minecraft mc, LocalPlayer p, int cx, int cy) {
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK || FishMarketLayout.marketAt(mc.level, hit.getBlockPos()) == null) return;
        Catch held = FishItem.catchOf(p.getMainHandItem());
        Component hint = held != null && !p.isShiftKeyDown() ? Component.translatable(K + "market.hint.sell", CasinoChips.format(held.value())) : Component.translatable(K + "market.hint");
        tag(ctx, mc.font, hint, cx, cy + 14, 0xFFFFFFFF, 1);
    }

    /** 힘 막대. 조준한 물에 닿는 힘에 금 눈금을 그려서, 거기까지 모았다 놓으면 그 자리에 떨어진다는 것을 알게 한다. */
    private static void charge(GuiGraphicsExtractor ctx, LocalPlayer p, WinterRodItem rod, int cx, int cy, float pt) {
        float power = Math.min(1, (p.getTicksUsingItem() + pt) / WinterRodItem.FULL);
        int w = 80, x = cx - w / 2, y = cy + 14;
        ctx.fill(x - 1, y - 1, x + w + 1, y + 5, 0xC0101216);
        ctx.fillGradient(x, y, x + Math.round(w * power), y + 4, 0xFFBFE6FF, 0xFF6EB8F0);
        Vec3 aim = FloatEntity.aimed(p, rod.rod.cast + 6);
        if (aim == null) return;
        double d = aim.subtract(p.getEyePosition()).horizontalDistance(), low = FloatEntity.range(rod.rod, 0), high = FloatEntity.range(rod.rod, 1);
        if (d > high) return;
        int tx = x + (int) Math.round(w * Mth.clamp((d - low) / (high - low), 0, 1));
        boolean enough = FloatEntity.range(rod.rod, power) >= d;
        ctx.fill(tx - 1, y - 3, tx + 1, y + 7, enough ? 0xFFFFE08A : 0xFFFFFFFF);
    }

    /** 물었다: 조준점 둘레에 조여드는 네 귀퉁이. */
    private static void bite(GuiGraphicsExtractor ctx, int cx, int cy, float pt) {
        float u = Mth.clamp((FishingClient.biteTicks + pt) / FishingClient.bite.window(), 0, 1);
        int r = Math.round(26 - 14 * u), c = FishingClient.biteTicks <= FishRules.PERFECT ? 0xFFFFE08A : 0xFFFF9A7A, n = 6;
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                int x = cx + sx * r, y = cy + sy * r;
                ctx.fill(Math.min(x, x - sx * n), y - 1, Math.max(x, x - sx * n), y + 1, c);
                ctx.fill(x - 1, Math.min(y, y - sy * n), x + 1, Math.max(y, y - sy * n), c);
            }
        }
        ctx.fill(cx - 1, cy - 16, cx + 1, cy - 9, c);
        ctx.fill(cx - 1, cy - 7, cx + 1, cy - 5, c);
    }

    /** 막대의 오른쪽 끝에 해당하는 팽팽함. */
    private static final float SCALE = 1.25f;

    private static void fight(GuiGraphicsExtractor ctx, Font font, FishFight f, int cx, int cy, float pt) {
        int w = 116, x = cx - w / 2, y = cy + 26;
        // 줄 팽팽함: 왼쪽 파랑(느슨), 초록, 주황, 오른쪽 빨강(끊어짐)
        int slack = x + Math.round(w * 0.12f / SCALE), warm = x + Math.round(w * 0.78f / SCALE), red = x + Math.round(w / SCALE);
        ctx.fill(x - 2, y - 2, x + w + 2, y + 8, 0xC0101216);
        ctx.fill(x, y, slack, y + 6, 0xFF4A7FB8);
        ctx.fill(slack, y, warm, y + 6, 0xFF4FA864);
        ctx.fill(warm, y, red, y + 6, 0xFFE0A03A);
        ctx.fill(red, y, x + w, y + 6, 0xFFD64545);
        float t = Mth.clamp(f.tension() / SCALE, 0, 1);
        int mx = x + Math.round(w * t);
        ctx.fill(mx - 2, y - 4, mx + 2, y + 10, 0xFF101216);
        ctx.fill(mx - 1, y - 3, mx + 1, y + 9, 0xFFFFFFFF);
        // 끊어지기까지, 바늘이 빠지기까지 남은 여유
        float danger = Math.max(f.strain(), f.looseness());
        if (danger > 0.02f) {
            int c = f.strain() > f.looseness() ? 0xFFFF5A5A : 0xFF7FC4FF;
            ctx.fill(x, y + 10, x + Math.round(w * Math.min(1, danger)), y + 12, c);
        }
        // 남은 거리: 왼쪽 끝이 나, 물고기가 왼쪽에 닿으면 낚는다
        int dy = y - 9;
        ctx.fill(x, dy, x + w, dy + 1, 0x90FFFFFF);
        ctx.fill(x - 1, dy - 2, x + 1, dy + 3, 0xFFFFE08A);
        int fx = x + Math.round((w - 9) * Mth.clamp(f.dist() / FishFight.SPOOL, 0, 1));
        fish(ctx, fx, dy - 3, f.running() ? 0xFFFFB08A : 0xFFEAF4FF);
        // 고개를 돌릴 쪽: 물고기가 달아나는 쪽의 반대
        if (f.running() && f.dir() != 0) {
            int want = -f.dir(), lean = FishingClient.lean();
            int c = lean == want ? 0xFF7CF08A : lean == f.dir() ? 0xFFFF7A6A : 0xFFFFFFFF;
            int shift = (int) (System.currentTimeMillis() / 90 % 4);
            for (int i = 0; i < 3; i++) chevron(ctx, cx + want * (30 + i * 9 + shift), cy, want, c);
        }
        if (FishingClient.fights <= HINTS) {
            Component how = Component.translatable(f.running() ? f.dir() != 0 ? K + "how.lean" : K + "how.wait" : K + "how.reel");
            tag(ctx, font, how, cx, y + 18, 0xFFFFFFFF, 1);
        }
    }

    /** dir 쪽을 가리키는 꺾쇠 (5 × 11). */
    private static void chevron(GuiGraphicsExtractor ctx, int x, int y, int dir, int color) {
        for (int r = -5; r <= 5; r++) {
            int o = x + dir * (5 - Math.abs(r));
            ctx.fill(o - 1, y + r, o + 1, y + r + 1, color);
        }
    }

    /** 왼쪽을 보는 작은 물고기 (9 × 7). */
    private static void fish(GuiGraphicsExtractor ctx, int x, int y, int color) {
        ctx.fill(x + 1, y + 2, x + 6, y + 5, color);
        ctx.fill(x, y + 3, x + 1, y + 4, color);
        ctx.fill(x + 2, y + 1, x + 5, y + 6, color);
        ctx.fill(x + 6, y + 3, x + 7, y + 4, color);
        ctx.fill(x + 7, y + 1, x + 9, y + 6, color);
        ctx.fill(x + 2, y + 2, x + 3, y + 3, 0xFF101216);
    }

    // ------------------------------------------------------------------ 낚은 카드

    private static void card(GuiGraphicsExtractor ctx, Font font, CaughtS2C c, int cx, float pt) {
        Catch fish = c.fish();
        Kind k = fish.kind();
        if (k == null) return;
        float t = cardTicks + pt, in = Mth.clamp(t / 5, 0, 1), out = Mth.clamp((CARD - t) / 6, 0, 1);
        in = 1 - (1 - in) * (1 - in);
        List<Component> text = new ArrayList<>();
        Component name = fish.name();
        if (k == Kind.BOTTLE) {
            text.add(Component.translatable(K + "letter." + Mth.clamp(fish.mm() - k.length, 0, FishRules.LETTERS - 1)));
        } else if (!k.junk()) {
            text.add(Component.translatable(K + "card.size", Component.translatable(K + "tier." + k.tier.id).withColor(k.tier.color & 0xFFFFFF), fish.length()));
        }
        text.add(Component.translatable(K + "card.value", CasinoChips.format(fish.value())).withColor(0xFFE9A8));
        Component badge = null;
        int badgeColor = 0xFFFFE08A;
        if ((c.flags() & CaughtS2C.SERVER) != 0) badge = Component.translatable(K + "card.server");
        else if ((c.flags() & CaughtS2C.FIRST) != 0) {
            badge = Component.translatable(K + "card.first", c.total(), FishRules.FISH);
            badgeColor = 0xFF9BE8A8;
        } else if (fish.trophy()) badge = Component.translatable(K + "card.trophy");
        else if ((c.flags() & CaughtS2C.MINE) != 0) {
            badge = Component.translatable(K + "card.mine");
            badgeColor = 0xFFBFE0FF;
        }
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (Component l : text) lines.addAll(font.split(l, 170));
        int tw = Math.round(font.width(name) * 1.25f);
        for (FormattedCharSequence l : lines) tw = Math.max(tw, font.width(l));
        if (badge != null) tw = Math.max(tw, font.width(badge));
        int pic = 46, w = pic + tw + 20, h = 24 + lines.size() * 11 + (badge != null ? 12 : 0);
        h = Math.max(h, 48);
        int x = cx - w / 2, y = Math.round(ctx.guiHeight() * 0.16f - (1 - in) * 14);
        int a = Math.round(255 * Math.min(in, out));
        if (a < 12) return;
        int back = Math.round(a * 0.82f) << 24, accent = a << 24 | k.tier.color & 0xFFFFFF;
        ctx.fill(x, y, x + w, y + h, back | 0x101820);
        ctx.fill(x, y, x + w, y + 2, accent);
        ctx.fill(x, y + 2, x + 1, y + h, back | 0x3A4A58);
        ctx.fill(x + w - 1, y + 2, x + w, y + h, back | 0x3A4A58);
        ctx.fill(x, y + h - 1, x + w, y + h, back | 0x3A4A58);
        if (out > 0.4f) {
            float s = 2.6f * (1 + 0.25f * (1 - in));
            ctx.pose().pushMatrix();
            ctx.pose().translate(x + 4 + pic / 2f, y + 1 + h / 2f);
            ctx.pose().scale(s, s);
            ctx.item(FishItem.of(fish), -8, -8);
            ctx.pose().popMatrix();
        }
        int tx = x + pic + 10, ty = y + 8;
        ctx.pose().pushMatrix();
        ctx.pose().translate(tx, ty);
        ctx.pose().scale(1.25f, 1.25f);
        ctx.text(font, name, 0, 0, accent, true);
        ctx.pose().popMatrix();
        ty += 14;
        for (FormattedCharSequence l : lines) {
            ctx.text(font, l, tx, ty, a << 24 | 0xF2F6FA, true);
            ty += 11;
        }
        if (badge != null) ctx.text(font, badge, tx, ty + 1, a << 24 | badgeColor & 0xFFFFFF, true);
    }
}
