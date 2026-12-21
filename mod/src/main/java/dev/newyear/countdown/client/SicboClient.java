package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.SicboBlockEntity;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** 다이사이 클라이언트: 렌더러 등록, 화면 표시(오른쪽 위 진행과 건 칩, 조준점 아래 조작 안내 한 줄). */
public final class SicboClient {
    private static final String K = "casino.newyearcountdown.sicbo.";

    private SicboClient() {}

    public static void init() {
        BlockEntityRenderers.register(Casino.SICBO.type, SicboRenderer::new);
        HudElementRegistry.addLast(ModReg.id("sicbo_table"), SicboClient::renderHud);
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> ZoneTableClient.hover(Casino.SICBO) == null);
    }

    /** 진행 한 줄 (눈사람 위, 전광판, 화면 오른쪽 위가 같이 쓴다). */
    static Component status(SicboBlockEntity be, long now) {
        return switch (be.phase) {
            case SicboBlockEntity.OPEN -> {
                int n = be.bettors().size();
                if (n == 0 || be.deadline < 0) yield Component.translatable(ZoneTableClient.K + "status.idle");
                long secs = FarkleClient.secs(be.deadline - now);
                yield n == 1 ? Component.translatable(K + "status.betting", secs) : Component.translatable(K + "status.betting_n", secs, be.voted(), n);
            }
            case SicboBlockEntity.SHAKE -> Component.translatable(K + "status.shake");
            case SicboBlockEntity.LIFT -> Component.translatable(K + "status.lift");
            default -> be.resultText();
        };
    }

    private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        BlockPos pos = CasinoHud.target();
        if (pos == null || !(mc.level.getBlockEntity(pos) instanceof SicboBlockEntity be)) return;
        ZoneTableClient.corner(ctx, be, Component.translatable("block.newyearcountdown.sicbo_table.short"), status(be, mc.level.getGameTime()), false, SicboRenderer::ink);
        ZoneTableClient.Hover h = ZoneTableClient.hover(Casino.SICBO);
        Component hint = h == null ? null : hint(be, h);
        if (hint != null) ctx.centeredText(mc.font, hint, ctx.guiWidth() / 2, ctx.guiHeight() / 2 + 12, ZoneTableClient.HINT);
    }

    private static Component hint(SicboBlockEntity be, ZoneTableClient.Hover h) {
        return switch (h.zone()) {
            case SicboBlockEntity.ZONE -> ZoneTableClient.zoneHint(be, h.a());
            case SicboBlockEntity.BUTTON -> h.a() == SicboBlockEntity.BTN_AGAIN ? ZoneTableClient.againHint(be) : ZoneTableClient.voteHint(be, K + "tip.shake");
            case SicboBlockEntity.CUP -> be.open() ? ZoneTableClient.voteHint(be, K + "tip.shake") : null;
            case SicboBlockEntity.RACK -> Component.translatable("casino.newyearcountdown.hud.tray");
            case SicboBlockEntity.SNOWMAN, SicboBlockEntity.BOARD -> Component.translatable("casino.newyearcountdown.farkle.hud.snowman");
            default -> null;
        };
    }
}
