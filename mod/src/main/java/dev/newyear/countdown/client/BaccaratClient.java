package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.BaccaratBlockEntity;
import dev.newyear.countdown.casino.BaccaratRules;
import dev.newyear.countdown.casino.Casino;
import java.util.List;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * 바카라 클라이언트: 렌더러 등록, 화면 표시.
 * 오른쪽 위: 이번 판에 건 칩, 진행, 가진 칩, 칸마다 내가 건 칩. 조준점 아래: 조작 안내 한 줄.
 */
public final class BaccaratClient {
    private static final String K = "casino.newyearcountdown.baccarat.";

    private BaccaratClient() {}

    public static void init() {
        BlockEntityRenderers.register(Casino.BACCARAT.type, BaccaratRenderer::new);
        HudElementRegistry.addLast(ModReg.id("baccarat_table"), BaccaratClient::renderHud);
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> ZoneTableClient.hover(Casino.BACCARAT) == null);
    }

    /** 결과가 난 판에서 딴 칸인지. */
    static boolean won(BaccaratBlockEntity be, int zone) {
        return BaccaratRules.returned(zone, 2, be.cards[0], be.cards[1]) > 2;
    }

    /** 손 위에 뜨는 "플레이어 7" (아직 펼친 카드가 없으면 null). */
    static Component total(BaccaratBlockEntity be, int side, double time) {
        List<Integer> shown = be.shown(side, time);
        if (shown.isEmpty()) return null;
        return Component.translatable(shown.size() == 2 && BaccaratRules.natural(shown) ? K + "label.natural" : K + "label.total", BaccaratBlockEntity.name(side), BaccaratRules.total(shown));
    }

    /** 진행 한 줄 (눈사람 위 글과 화면 오른쪽 위가 같이 쓴다). */
    static Component status(BaccaratBlockEntity be, long now) {
        return switch (be.phase) {
            case BaccaratBlockEntity.OPEN -> {
                int n = be.bettors().size();
                if (n == 0 || be.deadline < 0) yield Component.translatable(ZoneTableClient.K + "status.idle");
                long secs = FarkleClient.secs(be.deadline - now);
                yield n == 1 ? Component.translatable(K + "status.betting", secs) : Component.translatable(K + "status.betting_n", secs, be.voted(), n);
            }
            case BaccaratBlockEntity.SHUFFLE -> Component.translatable(K + "status.shuffle");
            case BaccaratBlockEntity.DEAL -> Component.translatable(ZoneTableClient.K + "no_more");
            case BaccaratBlockEntity.REVEAL -> Component.translatable(K + "status.open", BaccaratBlockEntity.name(be.turn));
            default -> Component.translatable(K + "result." + BaccaratRules.ZONE_IDS[BaccaratRules.winner(be.cards[0], be.cards[1])], BaccaratRules.total(be.cards[0]), BaccaratRules.total(be.cards[1]));
        };
    }

    /** 눈사람 위의 짧은 글: 끗수는 카드 위에 이미 있으니 이긴 쪽만. */
    static Component shortStatus(BaccaratBlockEntity be, long now) {
        if (be.phase == BaccaratBlockEntity.RESULT) return Component.translatable(K + "win." + BaccaratRules.ZONE_IDS[BaccaratRules.winner(be.cards[0], be.cards[1])]);
        return status(be, now);
    }

    private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        BlockPos pos = CasinoHud.target();
        if (pos == null || !(mc.level.getBlockEntity(pos) instanceof BaccaratBlockEntity be)) return;
        ZoneTableClient.corner(ctx, be, Component.translatable(K + "hud.game"), status(be, mc.level.getGameTime()), false, z -> BaccaratRenderer.SIDE_COLOR[z]);
        ZoneTableClient.Hover h = ZoneTableClient.hover(Casino.BACCARAT);
        Component hint = h == null ? null : hint(be, h);
        if (hint != null) ctx.centeredText(mc.font, hint, ctx.guiWidth() / 2, ctx.guiHeight() / 2 + 12, ZoneTableClient.HINT);
    }

    private static Component hint(BaccaratBlockEntity be, ZoneTableClient.Hover h) {
        return switch (h.zone()) {
            case BaccaratBlockEntity.ZONE -> ZoneTableClient.zoneHint(be, h.a());
            case BaccaratBlockEntity.BUTTON -> h.a() == BaccaratBlockEntity.BTN_AGAIN ? ZoneTableClient.againHint(be) : ZoneTableClient.voteHint(be, K + "tip.deal");
            case BaccaratBlockEntity.SHOE -> be.open() && ZoneTableClient.stake(be) > 0 && !ZoneTableClient.voted(be) ? Component.translatable(K + "tip.deal") : null;
            case BaccaratBlockEntity.RACK -> Component.translatable("casino.newyearcountdown.hud.tray");
            case BaccaratBlockEntity.SNOWMAN, BaccaratBlockEntity.BOARD -> Component.translatable("casino.newyearcountdown.farkle.hud.snowman");
            default -> null;
        };
    }
}
