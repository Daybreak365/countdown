package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.PusherBlockEntity;
import dev.newyear.countdown.casino.PusherTable;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** 칩 밀어내기 클라이언트: 렌더러 등록, 화면 표시. */
public final class PusherClient {
    private static final String K = "casino.newyearcountdown.pusher.";

    private PusherClient() {}

    public static void init() {
        BlockEntityRenderers.register(Casino.PUSHER.type, PusherRenderer::new);
        HudElementRegistry.addLast(ModReg.id("chip_pusher"), PusherClient::renderHud);
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> TableHover.of(Casino.PUSHER) == null);
    }

    private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        BlockPos pos = CasinoHud.target();
        if (pos == null || !(mc.level.getBlockEntity(pos) instanceof PusherBlockEntity be)) return;
        CasinoHud.corner(ctx, "pusher", CasinoBank.chipValue(mc.player));
        TableHover<PusherBlockEntity> h = TableHover.of(Casino.PUSHER);
        if (h == null || h.be() != be) return;
        Component hint = switch (PusherTable.zone(h.at().x, h.at().y, h.at().z)) {
            case PusherTable.TRAYS -> Component.translatable("casino.newyearcountdown.hud.tray");
            case PusherTable.SIGN -> Component.translatable("casino.newyearcountdown.farkle.hud.snowman");
            default -> be.busy(mc.player.getUUID(), mc.level.getGameTime()) ? Component.translatable(K + "busy", be.userName) : Component.translatable(K + "hint", CasinoChips.format(PusherBlockEntity.COST));
        };
        lowHint(ctx, mc.font, hint);
    }

    /** 핫바 위의 안내 한 줄. 금색 칩이나 조명 위에 겹쳐도 읽히게 어두운 바탕을 깐다. */
    static void lowHint(GuiGraphicsExtractor ctx, net.minecraft.client.gui.Font font, Component hint) {
        int w = font.width(hint) / 2 + 5, x = ctx.guiWidth() / 2, y = ctx.guiHeight() - 82;
        ctx.fill(x - w, y - 4, x + w, y + 12, 0xA0101418);
        ctx.centeredText(font, hint, x, y, ZoneTableClient.HINT);
    }
}
