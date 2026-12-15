package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.SlotBlockEntity;
import dev.newyear.countdown.casino.SlotCabinet;
import dev.newyear.countdown.casino.SlotLayout;
import dev.newyear.countdown.casino.SlotRules;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 슬롯머신 클라이언트: 렌더러 등록, 조준점이 가리키는 곳(레버·버튼·릴 창·칩 받침), 화면 표시.
 * 오른쪽 위: 진행(누가 돌리는 중인지)과 줄 베팅·판돈, 내 칩. 조준점 아래: 조작 안내 한 줄 (아이콘 글리프).
 */
public final class SlotClient {
    public static final int NONE = 0, LEVER = 1, REELS = 2, TRAY = 3, BODY = 4, BUTTON0 = 10;

    public record Hover(BlockPos pos, int zone) {}

    private SlotClient() {}

    public static void init() {
        BlockEntityRenderers.register(Casino.SLOT_BE, SlotRenderer::new);
        HudElementRegistry.addLast(ModReg.id("slot_machine"), SlotClient::renderHud);
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> hover() == null);
    }

    public static Hover hover() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return null;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        SlotBlockEntity be = SlotLayout.machineAt(mc.level, hit.getBlockPos());
        if (be == null) return null;
        Vec3 l = be.local(hit.getLocation());
        if (SlotCabinet.onLever(l.x, l.y, l.z)) return new Hover(be.getBlockPos(), LEVER);
        int btn = SlotCabinet.buttonAt(l.x, l.y, l.z);
        if (btn >= 0) return new Hover(be.getBlockPos(), BUTTON0 + btn);
        if (SlotCabinet.onReels(l.x, l.y, l.z)) return new Hover(be.getBlockPos(), REELS);
        if (SlotCabinet.onTray(l.x, l.y, l.z)) return new Hover(be.getBlockPos(), TRAY);
        return new Hover(be.getBlockPos(), BODY);
    }

    private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        BlockPos pos = CasinoHud.target();
        if (pos == null || !(mc.level.getBlockEntity(pos) instanceof SlotBlockEntity be)) return;
        Font font = mc.font;
        int w = ctx.guiWidth(), hgt = ctx.guiHeight();
        boolean busy = be.phase == SlotBlockEntity.SPINNING;
        boolean mineSpin = busy && be.player != null && be.player.equals(mc.player.getUUID());

        // 오른쪽 위: 진행, 줄 베팅·판돈과 내 칩
        int lb = busy ? be.lineBet : be.lineBetNow();
        Component phase = !busy ? Component.translatable("casino.newyearcountdown.slot.hud.idle")
                : mineSpin ? Component.translatable("casino.newyearcountdown.slot.hud.spinning")
                : Component.translatable("casino.newyearcountdown.slot.hud.other", be.playerName);
        int y = 22;
        ctx.text(font, phase, w - 8 - font.width(phase), y, 0xFFFFFFFF, true);
        y += 11;
        Component money = Component.translatable("casino.newyearcountdown.slot.hud.money", CasinoChips.format(lb), CasinoChips.format(SlotRules.totalBet(lb)),
                CasinoChips.format(CasinoBank.chipValue(mc.player)));
        ctx.text(font, money, w - 8 - font.width(money), y, 0xFFFFE9A8, true);

        // 조준점 아래: 조작 안내 한 줄
        Hover h = hover();
        if (h == null || !h.pos().equals(be.getBlockPos())) return;
        Component hint = null;
        int color = HINT;
        long total = SlotRules.totalBet(be.lineBetNow());
        boolean poor = CasinoBank.chipValue(mc.player) < total;
        switch (h.zone()) {
            case LEVER, REELS -> {
                if (busy) {
                    hint = Component.translatable("casino.newyearcountdown.slot.busy");
                    color = MUTED;
                } else if (poor) {
                    hint = Component.translatable("casino.newyearcountdown.slot.hud.poor", CasinoChips.format(total));
                    color = MUTED;
                } else hint = Component.translatable(h.zone() == LEVER ? "casino.newyearcountdown.slot.hud.lever" : "casino.newyearcountdown.slot.hud.spin",
                        CasinoChips.format(total));
            }
            case TRAY -> hint = Component.translatable("casino.newyearcountdown.hud.tray");
            case BODY -> hint = Component.translatable("casino.newyearcountdown.slot.hint.where");
            default -> {
                int btn = h.zone() - BUTTON0;
                if (busy) {
                    hint = Component.translatable("casino.newyearcountdown.slot.busy");
                    color = MUTED;
                } else if (btn == SlotCabinet.SPIN) {
                    if (poor) {
                        hint = Component.translatable("casino.newyearcountdown.slot.hud.poor", CasinoChips.format(total));
                        color = MUTED;
                    } else hint = Component.translatable("casino.newyearcountdown.slot.hud.spin", CasinoChips.format(total));
                } else {
                    boolean edge = btn == SlotCabinet.MINUS ? be.betLevel == 0 : be.betLevel == SlotRules.LINE_BETS.length - 1;
                    hint = Component.translatable(btn == SlotCabinet.MINUS ? "casino.newyearcountdown.slot.hud.minus" : "casino.newyearcountdown.slot.hud.plus");
                    if (edge) color = MUTED;
                }
            }
        }
        if (hint != null) ctx.centeredText(font, hint, w / 2, hgt / 2 + 12, color);
    }

    /** 안내 글자색: 아이콘 글리프가 제 색으로 보이도록 흰색, 할 수 없는 동작은 옅게. */
    private static final int HINT = 0xFFFFFFFF, MUTED = 0xB0D0D6DE;
}
