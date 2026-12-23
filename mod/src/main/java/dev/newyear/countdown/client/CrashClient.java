package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.CrashBlockEntity;
import dev.newyear.countdown.casino.CrashFlight;
import dev.newyear.countdown.casino.CrashRules;
import dev.newyear.countdown.casino.CrashTable;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** 불꽃 크래시 클라이언트: 렌더러 등록, 화면 표시(오른쪽 위 이름과 칩, 조준점 아래 조작 안내 한 줄). */
public final class CrashClient {
    private static final String K = "casino.newyearcountdown.crash.";

    private CrashClient() {}

    public static void init() {
        BlockEntityRenderers.register(Casino.CRASH.type, CrashRenderer::new);
        HudElementRegistry.addLast(ModReg.id("crash_dome"), CrashClient::renderHud);
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> ZoneTableClient.hover(Casino.CRASH) == null);
    }

    /** 진행 한 줄 (몸통의 결과판). */
    static Component status(CrashBlockEntity be, long now) {
        int n = be.bettors().size();
        return switch (be.phase) {
            case CrashBlockEntity.OPEN -> {
                if (n == 0 || be.deadline < 0) yield Component.translatable(K + "status.idle");
                long secs = FarkleClient.secs(be.deadline - now);
                yield n == 1 ? Component.translatable(K + "status.betting", secs) : Component.translatable(K + "status.betting_n", secs, be.voted(), n);
            }
            case CrashBlockEntity.FLY -> Component.translatable(K + (n == be.outs.size() ? "status.rush" : "status.fly"), n - be.outs.size(), n);
            default -> {
                int peak = CrashFlight.peak(be.turns, Math.max(0, be.end));
                yield !be.top && peak > be.lastCents * 1.1 ? Component.translatable(K + "status.burst_peak", CrashRules.format(be.lastCents), CrashRules.format(peak))
                        : Component.translatable(K + (be.top ? "status.top" : "status.burst"), CrashRules.format(be.lastCents));
            }
        };
    }

    /** 막 꺾였는지: 떨어졌으면 -1, 솟구쳤으면 1, 아니면 0. */
    static int fresh(CrashBlockEntity be, double time) {
        double t = be.flown(time);
        int n = CrashFlight.known(be.turns, t);
        return n == 0 || t - CrashFlight.at(be.turns[n - 1]) > 24 ? 0 : CrashFlight.factor(be.turns[n - 1]) < 1 ? -1 : 1;
    }

    private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        BlockPos pos = CasinoHud.target();
        if (pos == null || !(mc.level.getBlockEntity(pos) instanceof CrashBlockEntity be)) return;
        CasinoHud.corner(ctx, "crash", CasinoBank.chipValue(mc.player));
        ZoneTableClient.Hover h = ZoneTableClient.hover(Casino.CRASH);
        int cx = ctx.guiWidth() / 2, cy = ctx.guiHeight() / 2 + 12;
        double time = mc.level.getGameTime() + tick.getGameTimeDeltaPartialTick(false);
        if (be.riding(ZoneTableClient.me()) && time >= be.flyAt) {
            // 타고 있는 동안: 지금 우클릭하면 받을 칩이 계속 자란다
            int cents = be.cents(be.flown(time)), turn = fresh(be, time);
            long stake = ZoneTableClient.stake(be), back = CrashRules.returned(stake, cents);
            Component line = Component.translatable(K + (h == null ? "hint.aim" : "hint.cash"), CrashRules.format(cents), CasinoChips.format(back));
            // 돔 속의 불꽃을 가리지 않도록 화면 아래쪽에
            int low = ctx.guiHeight() - 100;
            ctx.centeredText(mc.font, line, cx, low, ZoneTableClient.ACT);
            // 지금 받을 칩을 크게: 본전 아래면 붉게, 막 꺾였으면 화살표와 함께 번쩍인다
            int color = turn != 0 && (int) time / 3 % 2 == 0 ? 0xFFFFFFFF : back < stake ? 0xFFFF6B5E : 0xFF7FE3A0;
            ctx.pose().pushMatrix();
            ctx.pose().translate(cx, low + 12);
            ctx.pose().scale(2, 2);
            ctx.centeredText(mc.font, Component.literal(turn < 0 ? "▼ " : turn > 0 ? "▲ " : "").append(CasinoChips.format(back)), 0, 0, color);
            ctx.pose().popMatrix();
            return;
        }
        Component hint = h == null ? null : hint(be, h, mc);
        if (hint != null) ctx.centeredText(mc.font, hint, cx, cy, ZoneTableClient.HINT);
    }

    private static Component hint(CrashBlockEntity be, ZoneTableClient.Hover h, Minecraft mc) {
        if (h.zone() == CrashTable.PANELS) return be.phase == CrashBlockEntity.FLY ? null : Component.translatable("casino.newyearcountdown.farkle.hud.snowman");
        if (!be.open()) return null;
        long stake = ZoneTableClient.stake(be);
        boolean chip = Casino.tierOf(mc.player.getMainHandItem()) >= 0;
        if (chip && (h.zone() == CrashTable.RAIL || stake == 0)) {
            String v = CasinoChips.format(CasinoChips.VALUES[Casino.tierOf(mc.player.getMainHandItem())]);
            return stake == 0 ? Component.translatable(K + "hint.bet", v) : stake >= be.maxStake() ? Component.translatable("casino.newyearcountdown.limit", CasinoChips.format(be.maxStake()))
                    : Component.translatable(K + "hint.more", v);
        }
        if (stake > 0) return ZoneTableClient.voteHint(be, K + "hint.launch");
        long again = ZoneTableClient.again(be);
        return again > 0 ? Component.translatable(K + "hint.again", CasinoChips.format(again)) : Component.translatable("casino.newyearcountdown.zone.need_chip");
    }
}
