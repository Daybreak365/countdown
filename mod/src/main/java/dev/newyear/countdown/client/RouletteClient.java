package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.RouletteBlockEntity;
import dev.newyear.countdown.casino.RouletteLayout;
import dev.newyear.countdown.casino.RouletteRules;
import dev.newyear.countdown.casino.RouletteTable;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 룰렛 클라이언트: 테이블 렌더러 등록, 조준점이 가리키는 베팅 자리(테두리 대신 렌더러가 강조), 화면 표시.
 * 오른쪽 위: 가까운 테이블의 진행(남은 초·스핀·결과), 내 칩, 이번 판 베팅, 최근 결과.
 * 조준점 아래: 가리키는 자리의 이름·배당·걸린 칩과 조작 안내.
 */
public final class RouletteClient {
    public static final int TABLE = 0, SPOT = 1, WHEEL = 2, TRAY = 3;

    /** 조준점이 가리키는 테이블과 그 위의 자리 (zone 이 SPOT 이면 spot 은 베팅 자리 번호). */
    public record Hover(BlockPos pos, int zone, int spot) {}

    private static BlockPos nearPos;
    private static double nearDist;
    private static long nearNanos;

    private RouletteClient() {}

    public static void init() {
        BlockEntityRenderers.register(Casino.ROULETTE_BE, RouletteRenderer::new);
        MenuScreens.register(Casino.EXCHANGE_MENU, ChipExchangeScreen::new);
        HudElementRegistry.addLast(ModReg.id("roulette"), RouletteClient::renderHud);
        // 테이블 위에서는 바닐라 선택 테두리 대신 렌더러가 베팅 자리를 강조한다
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> hover() == null);
    }

    public static Hover hover() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return null;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        RouletteBlockEntity be = RouletteLayout.tableAt(mc.level, hit.getBlockPos());
        if (be == null) return null;
        Vec3 l = be.local(hit.getLocation());
        if (RouletteTable.onTray(l.x, l.z)) return new Hover(be.getBlockPos(), TRAY, -1);
        if (RouletteTable.onWheel(l.x, l.z)) return new Hover(be.getBlockPos(), WHEEL, -1);
        int spot = RouletteTable.spotAtLocal(l.x, l.y, l.z);
        return new Hover(be.getBlockPos(), spot >= 0 ? SPOT : TABLE, spot);
    }

    /** 손에 든 칩의 단계 (주 손 먼저). 없으면 -1. */
    public static int heldTier() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return -1;
        for (InteractionHand h : InteractionHand.values()) {
            int t = Casino.tierOf(mc.player.getItemInHand(h));
            if (t >= 0) return t;
        }
        return -1;
    }

    /** 렌더러가 매 프레임 알려 주는 가까운 테이블. */
    static void seen(BlockPos pos, double dist) {
        long now = System.nanoTime();
        if (nearPos == null || now - nearNanos > 150_000_000L || dist < nearDist || pos.equals(nearPos)) {
            nearPos = pos;
            nearDist = dist;
            nearNanos = now;
        }
    }

    private static long chipValue(Inventory inv) {
        long v = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            int t = Casino.tierOf(s);
            if (t >= 0) v += (long) CasinoChips.VALUES[t] * s.getCount();
        }
        return v;
    }

    private static int numberColor(int n) {
        return switch (RouletteRules.color(n)) {
            case RouletteRules.RED_COLOR -> 0xFFFF5A5F;
            case RouletteRules.BLACK_COLOR -> 0xFFB8C2D0;
            default -> 0xFF5DD39E;
        };
    }

    private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        Hover h = hover();
        BlockPos pos = h != null ? h.pos() : (nearPos != null && System.nanoTime() - nearNanos < 300_000_000L && nearDist < 9 ? nearPos : null);
        if (pos == null || !(mc.level.getBlockEntity(pos) instanceof RouletteBlockEntity be)) return;
        Font font = mc.font;
        int w = ctx.guiWidth(), hgt = ctx.guiHeight();
        double time = mc.level.getGameTime();

        // 오른쪽 위: 진행·내 칩·최근 결과
        Component phase = switch (be.phase) {
            case RouletteBlockEntity.SPINNING -> Component.translatable("casino.newyearcountdown.hud.spinning");
            case RouletteBlockEntity.RESULT -> Component.translatable("casino.newyearcountdown.hud.result", RouletteBlockEntity.numberText(be.result));
            default -> be.deadline < 0 ? Component.translatable("casino.newyearcountdown.hud.idle")
                    : Component.translatable("casino.newyearcountdown.hud.betting", (int) Math.ceil(Math.max(0, be.deadline - time) / 20.0));
        };
        int y = 22;
        ctx.text(font, phase, w - 8 - font.width(phase), y, 0xFFFFFFFF, true);
        y += 11;
        long mine = be.stakeOf(mc.player.getUUID());
        Component money = Component.translatable("casino.newyearcountdown.hud.money", CasinoChips.format(chipValue(mc.player.getInventory())), CasinoChips.format(mine));
        ctx.text(font, money, w - 8 - font.width(money), y, 0xFFFFE9A8, true);
        y += 11;
        if (!be.history.isEmpty()) {
            int x = w - 8;
            int shown = Math.min(8, be.history.size());
            for (int i = shown - 1; i >= 0; i--) {
                String t = Integer.toString(be.history.get(i));
                x -= font.width(t);
                ctx.text(font, t, x, y, i == 0 ? numberColor(be.history.get(i)) : (numberColor(be.history.get(i)) & 0x00FFFFFF) | 0xB0000000, true);
                x -= 4;
            }
            Component last = Component.translatable("casino.newyearcountdown.hud.history");
            ctx.text(font, last, x - font.width(last), y, 0xFF9AA7B8, true);
        }

        // 조준점 아래: 가리키는 자리
        if (h == null) return;
        int cy = hgt / 2 + 12;
        int tier = heldTier();
        if (h.zone() == SPOT) {
            RouletteRules.Spot s = RouletteRules.spot(h.spot());
            Component name = Component.translatable("casino.newyearcountdown.hud.spot", RouletteBlockEntity.spotName(s), s.kind().payout);
            ctx.centeredText(font, name, w / 2, cy, 0xFFFFFFFF);
            cy += 11;
            long my = 0, all = 0;
            for (RouletteBlockEntity.Bet b : be.bets) {
                if (b.spot != h.spot()) continue;
                all += b.value();
                if (b.player.equals(mc.player.getUUID())) my += b.value();
            }
            if (all > 0) {
                ctx.centeredText(font, Component.translatable("casino.newyearcountdown.hud.on_spot", CasinoChips.format(my), CasinoChips.format(all)), w / 2, cy, 0xFFFFE9A8);
                cy += 11;
            }
            Component hint = be.phase != RouletteBlockEntity.OPEN ? Component.translatable("casino.newyearcountdown.hud.locked")
                    : tier >= 0 ? Component.translatable("casino.newyearcountdown.hud.bet_hint", Casino.chipName(tier), CasinoChips.format(CasinoChips.VALUES[tier]))
                    : Component.translatable("casino.newyearcountdown.hud.need_chip");
            ctx.centeredText(font, hint, w / 2, cy, 0xFFFFFFFF);   // 흰색: 마우스·SHIFT 아이콘 글리프가 제 색으로 보이게
        } else if (h.zone() == WHEEL) {
            ctx.centeredText(font, Component.translatable("casino.newyearcountdown.hud.wheel", be.votes.size(), be.bettors().size()), w / 2, cy, 0xFFFFFFFF);
        } else if (h.zone() == TRAY) {
            ctx.centeredText(font, Component.translatable("casino.newyearcountdown.hud.tray"), w / 2, cy, 0xFFFFFFFF);
        }
    }
}
