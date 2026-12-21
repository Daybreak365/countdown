package dev.newyear.countdown.client.fishing;

import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.fishing.Catch;
import dev.newyear.countdown.fishing.FishFight;
import dev.newyear.countdown.fishing.FishFight.Heave;
import dev.newyear.countdown.fishing.FishFight.Move;
import dev.newyear.countdown.fishing.FishItem;
import dev.newyear.countdown.fishing.FishPackets.CaughtS2C;
import dev.newyear.countdown.fishing.FishPackets.SoldS2C;
import dev.newyear.countdown.fishing.FishMarketLayout;
import dev.newyear.countdown.fishing.FishRules;
import dev.newyear.countdown.fishing.FishRules.Kind;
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
import org.jspecify.annotations.Nullable;

/**
 * 낚시 화면 표시. 줄다리기: 줄 팽팽함 막대(초록에 두면 된다), 남은 거리(m), 버틸 쪽 화살표. 낚으면 잠깐 뜨는 카드. 놓치면 까닭 한 줄.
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
        else if (FishingClient.bite != null) bite(ctx, cx, cy, pt);
        else if (line == null) market(ctx, mc, p, cx, cy);
        if (card != null && cardTicks >= 0) card(ctx, font, card, cx, pt);
        if (line != null) {
            float t = lineTicks + pt, a = Mth.clamp(Math.min((LINE - t) / 8, 1), 0.05f, 1);
            tag(ctx, font, line, cx, f != null ? cy - 40 : cy + 20, lineColor, a);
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

    /** 물었다: 조준점 둘레에 조여드는 네 귀퉁이. */
    private static void bite(GuiGraphicsExtractor ctx, int cx, int cy, float pt) {
        float u = Mth.clamp((FishingClient.biteTicks + pt) / FishingClient.bite.window(), 0, 1);
        int c = FishingClient.biteTicks <= FishRules.PERFECT ? 0xFFFFE08A : 0xFFFF9A7A;
        corners(ctx, cx, cy, Math.round(26 - 14 * u), c);
        ctx.fill(cx - 1, cy - 16, cx + 1, cy - 9, c);
        ctx.fill(cx - 1, cy - 7, cx + 1, cy - 5, c);
    }

    private static void corners(GuiGraphicsExtractor ctx, int cx, int cy, int r, int c) {
        int n = 6;
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                int x = cx + sx * r, y = cy + sy * r;
                ctx.fill(Math.min(x, x - sx * n), y - 1, Math.max(x, x - sx * n), y + 1, c);
                ctx.fill(x - 1, Math.min(y, y - sy * n), x + 1, Math.max(y, y - sy * n), c);
            }
        }
    }

    /** 막대의 오른쪽 끝에 해당하는 팽팽함. */
    private static final float SCALE = 1.2f;
    /** 화면에 보이는 바늘 (팽팽함을 부드럽게 따라간다). */
    private static float needle;
    private static double needleAt;

    private static int at(int x, int w, float tension) {
        return x + Math.round(w * Mth.clamp(tension / SCALE, 0, 1));
    }

    private static void fight(GuiGraphicsExtractor ctx, Font font, FishFight f, int cx, int cy, float pt) {
        int w = 132, x = cx - w / 2, y = cy + 50;   // 찌가 보이는 조준점 둘레는 비워 둔다
        double now = FishingAnim.now(), dt = Mth.clamp(now - needleAt, 0, 20);
        needleAt = now;
        needle += (f.tension() - needle) * (1 - (float) Math.exp(-dt * 0.9));
        float since = FishingClient.heaveTicks + pt;
        Heave h = FishingClient.lastHeave;
        boolean hot = f.tension() > 1, good = f.tension() >= FishFight.LOW && f.tension() <= FishFight.HIGH;
        // 줄 팽팽함: 왼쪽 파랑(느슨: 바늘이 빠진다), 가운데 초록(알맞다), 오른쪽 빨강(끊어진다)
        int slack = at(x, w, FishFight.SLACK), low = at(x, w, FishFight.LOW), high = at(x, w, FishFight.HIGH), red = at(x, w, 1);
        ctx.fill(x - 2, y - 2, x + w + 2, y + 10, 0xD0101216);
        ctx.fill(x, y, slack, y + 8, 0xFF3F6FA8);
        ctx.fill(slack, y, low, y + 8, 0xFF3A4A52);
        ctx.fill(low, y, high, y + 8, good ? 0xFF5FD07A : 0xFF3F8A54);
        ctx.fill(high, y, red, y + 8, 0xFF7A6436);
        ctx.fill(red, y, x + w, y + 8, hot && ((int) (now * 0.7) & 1) == 0 ? 0xFFFF6A5A : 0xFFC03A3A);
        // 제대로 당기면 초록이 번쩍인다
        if ((h == Heave.GOOD || h == Heave.CATCH) && since < 5) ctx.fill(low, y - 2, high, y + 10, Math.round(200 * (1 - since / 5)) << 24 | 0xE8FFE0);
        else if ((h == Heave.HARD || h == Heave.TORN) && since < 5) ctx.fill(x - 2, y - 2, x + w + 2, y + 10, Math.round(130 * (1 - since / 5)) << 24 | 0xFF4030);
        // 이어 당긴 박자: 초록 밑의 점
        for (int i = 0; i < f.combo(); i++) ctx.fill(low + 2 + i * 7, y + 11, low + 7 + i * 7, y + 13, 0xFFBFFFC8);
        int mx = at(x, w, needle);
        ctx.fill(mx - 2, y - 5, mx + 2, y + 13, 0xFF101216);
        ctx.fill(mx - 1, y - 4, mx + 1, y + 12, 0xFFFFFFFF);
        // 끊어지기까지, 바늘이 빠지기까지 남은 여유
        float danger = Math.max(f.strain(), f.looseness());
        if (danger > 0.05f) ctx.fill(x, y + 14, x + Math.round(w * Math.min(1, danger)), y + 16, f.strain() >= f.looseness() ? 0xFFFF5A5A : 0xFF7FC4FF);
        // 남은 거리: 당길 때마다 줄어드는 숫자
        Component far = Component.translatable(K + "meters", String.format(java.util.Locale.ROOT, "%.1f", f.dist() * FishingClient.reach()));
        int fw = font.width(far) + 13, fx = cx - fw / 2, fy = y - 15;
        ctx.fill(fx - 4, fy - 3, fx + fw + 4, fy + 10, 0xB0101216);
        fish(ctx, fx, fy, f.running() || f.airborne() ? 0xFFFFB08A : 0xFFEAF4FF);
        ctx.text(font, far, fx + 13, fy, since < 5 && (h == Heave.GOOD || h == Heave.CATCH) ? 0xFFBFFFC8 : 0xFFFFFFFF, true);

        // 버틸 쪽: 물고기가 끌고 가는 쪽의 반대. 몸을 틀면(예고) 흐리게 먼저 보인다
        Move m = f.move();
        boolean pulls = m == Move.LEFT || m == Move.RIGHT || m == Move.DIVE;
        if (pulls) {
            int c = f.warning() ? 0x90FFFFFF : f.tension() > 0.9f ? 0xFFFFB04A : f.resist() > 0.7f ? 0xFF7CF08A : 0xFFFF7A6A;
            int shift = f.tension() > 0.9f ? 0 : (int) (now * 0.6 % 4);
            for (int i = 0; i < 3; i++) {
                int o = 28 + i * 9 + shift;
                if (m == Move.DIVE) lift(ctx, cx, cy - o + 6, c);
                else chevron(ctx, cx + (m == Move.LEFT ? o : -o), cy, m == Move.LEFT ? 1 : -1, c);
            }
        }
        // 뛰어올랐다 떨어진 직후: 지금 당기면 크게 끌려온다
        if (f.ripe()) corners(ctx, cx, cy, 18, 0xFFFFE08A);
        if (FishingClient.fights <= HINTS) {
            String how = f.ripe() ? "now" : m == Move.JUMP ? "jump" : pulls ? f.tension() > 0.95f ? "give" : "hold" : f.tension() > 1 ? "easy" : "pull";
            tag(ctx, font, Component.translatable(K + "how." + how), cx, y + 21, 0xFFFFFFFF, 1);
        }
    }

    /** 위를 가리키는 꺾쇠 (11 × 5). */
    private static void lift(GuiGraphicsExtractor ctx, int x, int y, int color) {
        for (int r = -5; r <= 5; r++) ctx.fill(x + r, y + Math.abs(r) - 1, x + r + 1, y + Math.abs(r) + 1, color);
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
