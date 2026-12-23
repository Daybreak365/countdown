package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.CrashBlockEntity;
import dev.newyear.countdown.casino.CrashRules;
import dev.newyear.countdown.casino.CrashTable;
import dev.newyear.countdown.casino.ZoneTableEntity;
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
            default -> Component.translatable(K + (be.lastCents >= CrashRules.MAX * 100 ? "status.top" : "status.burst"), CrashRules.format(be.lastCents));
        };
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
            int cents = CrashRules.cents(be.flown(time));
            Component line = Component.translatable(K + (h == null ? "hint.aim" : "hint.cash"), CrashRules.format(cents), CasinoChips.format(CrashRules.returned(ZoneTableClient.stake(be), cents)));
            ctx.centeredText(mc.font, line, cx, cy, ZoneTableClient.ACT);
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
            return stake == 0 ? Component.translatable(K + "hint.bet", v) : stake >= ZoneTableEntity.MAX_STAKE ? Component.translatable("casino.newyearcountdown.limit", CasinoChips.format(ZoneTableEntity.MAX_STAKE))
                    : Component.translatable(K + "hint.more", v);
        }
        if (stake > 0) return ZoneTableClient.voteHint(be, K + "hint.launch");
        long again = ZoneTableClient.again(be);
        return again > 0 ? Component.translatable(K + "hint.again", CasinoChips.format(again)) : Component.translatable("casino.newyearcountdown.zone.need_chip");
    }
}
