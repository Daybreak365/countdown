package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CrapsBlockEntity;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** 크랩스 클라이언트: 렌더러 등록, 화면 표시(오른쪽 위 진행과 건 칩, 조준점 아래 조작 안내 한 줄). */
public final class CrapsClient {
    private static final String K = "casino.newyearcountdown.craps.";

    private CrapsClient() {}

    public static void init() {
        BlockEntityRenderers.register(Casino.CRAPS.type, CrapsRenderer::new);
        HudElementRegistry.addLast(ModReg.id("craps_table"), CrapsClient::renderHud);
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> ZoneTableClient.hover(Casino.CRAPS) == null);
    }

    static boolean mine(CrapsBlockEntity be) {
        return ZoneTableClient.me().equals(be.shooter);
    }

    /** 진행 한 줄 (눈사람 위, 전광판, 화면 오른쪽 위가 같이 쓴다). */
    static Component status(CrapsBlockEntity be, long now) {
        return switch (be.phase) {
            case CrapsBlockEntity.OPEN -> {
                if (be.bets.isEmpty() || be.deadline < 0) yield Component.translatable(ZoneTableClient.K + "status.idle");
                long secs = FarkleClient.secs(be.deadline - now);
                String who = be.shooter == null ? "snowman" : mine(be) ? "mine" : "other";
                yield be.point > 0 ? Component.translatable(K + "status.point_" + who, be.point, secs, be.shooterName) : Component.translatable(K + "status.first_" + who, secs, be.shooterName);
            }
            case CrapsBlockEntity.SHAKE -> Component.translatable(K + "status.shake", be.shooterName);
            case CrapsBlockEntity.ROLL -> Component.translatable(K + "status.roll");
            default -> be.resultText();
        };
    }

    private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        BlockPos pos = CasinoHud.target();
        if (pos == null || !(mc.level.getBlockEntity(pos) instanceof CrapsBlockEntity be)) return;
        long now = mc.level.getGameTime();
        boolean turn = mine(be) && be.open();
        ZoneTableClient.corner(ctx, be, Component.translatable("block.newyearcountdown.craps_table.short"), status(be, now), turn, CrapsRenderer::ink);
        int cx = ctx.guiWidth() / 2, cy = ctx.guiHeight() / 2 + 12;
        if (mine(be) && be.phase == CrapsBlockEntity.SHAKE) {
            ctx.centeredText(mc.font, Component.translatable("casino.newyearcountdown.chinchiro.hint.release"), cx, cy, ZoneTableClient.ACT);
            return;
        }
        ZoneTableClient.Hover h = ZoneTableClient.hover(Casino.CRAPS);
        Component hint = h == null ? null : hint(be, h, now);
        if (hint != null) ctx.centeredText(mc.font, hint, cx, cy, ZoneTableClient.HINT);
        else if (turn && be.grace(now) <= 0) ctx.centeredText(mc.font, Component.translatable(K + "hint.throw"), cx, cy, ZoneTableClient.ACT);
    }

    private static Component hint(CrapsBlockEntity be, ZoneTableClient.Hover h, long now) {
        return switch (h.zone()) {
            case CrapsBlockEntity.ZONE -> ZoneTableClient.zoneHint(be, h.a());
            case CrapsBlockEntity.AGAIN -> {
                Component again = ZoneTableClient.againHint(be);
                yield again != null ? again : mat(be, now);
            }
            case CrapsBlockEntity.MAT -> mat(be, now);
            case CrapsBlockEntity.RACK -> Component.translatable("casino.newyearcountdown.hud.tray");
            case CrapsBlockEntity.SNOWMAN, CrapsBlockEntity.BOARD -> Component.translatable("casino.newyearcountdown.farkle.hud.snowman");
            default -> null;
        };
    }

    /** 던지는 곳을 가리킬 때. */
    private static Component mat(CrapsBlockEntity be, long now) {
        if (!be.open()) return null;
        if (ZoneTableClient.stake(be) == 0) return Component.translatable(ZoneTableClient.K + "bet_first");
        if (!mine(be)) return be.shooter == null ? null : Component.translatable(K + "not_yours", be.shooterName);
        long wait = be.grace(now);
        return wait > 0 ? Component.translatable(K + "wait", (wait + 19) / 20) : Component.translatable(K + "tip.throw");
    }
}
