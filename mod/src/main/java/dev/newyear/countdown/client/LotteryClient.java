package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.LotteryBlockEntity;
import dev.newyear.countdown.casino.LotteryBooth;
import dev.newyear.countdown.casino.LotteryLayout;
import dev.newyear.countdown.casino.LotteryRules;
import dev.newyear.countdown.casino.LotteryTicketItem;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 복권 판매대 클라이언트: 렌더러 등록, 손의 복권으로 긁는 화면 열기, 조준점이 가리키는 곳(진열장 칸·종·칩 받침·전광판), 화면 표시.
 * 오른쪽 위: 내 칩과 가방의 복권 (안 긁은 · 당첨). 조준점 아래: 조작 안내 한 줄 (아이콘 글리프),
 * 진열장의 복권을 조준하면 그 복권 이름을 크게 쓴 안내판.
 */
public final class LotteryClient {
    public static final int NONE = 0, BELL = 1, TRAY = 3, SNOWMAN = 4, BOARD = 5, BODY = 6, SLOT0 = 10;
    private static final String K = "casino.newyearcountdown.lottery.";

    public record Hover(BlockPos pos, int zone) {}

    /** 가방의 복권 집계. */
    public record Bag(int unscratched, int wins, long prize, int losers) {}

    private LotteryClient() {}

    public static void init() {
        BlockEntityRenderers.register(Casino.LOTTERY_BE, LotteryRenderer::new);
        HudElementRegistry.addLast(ModReg.id("lottery_booth"), LotteryClient::renderHud);
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> hover() == null);
        LotteryTicketItem.OPENER = (player, hand) -> ScratchScreen.open(hand);
    }

    public static Hover hover() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return null;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        LotteryBlockEntity be = LotteryLayout.boothAt(mc.level, hit.getBlockPos());
        if (be == null) return null;
        Vec3 l = be.local(hit.getLocation());
        int slot = LotteryBooth.slotAt(l.x, l.y, l.z);
        if (slot >= 0) return new Hover(be.getBlockPos(), SLOT0 + slot);
        if (LotteryBooth.onBell(l.x, l.y, l.z)) return new Hover(be.getBlockPos(), BELL);
        if (LotteryBooth.onTray(l.x, l.y, l.z)) return new Hover(be.getBlockPos(), TRAY);
        if (LotteryBooth.onSnowman(l.x, l.y, l.z)) return new Hover(be.getBlockPos(), SNOWMAN);
        if (LotteryBooth.onBoard(l.x, l.y, l.z)) return new Hover(be.getBlockPos(), BOARD);
        return new Hover(be.getBlockPos(), BODY);
    }

    public static Bag bag(Inventory inv) {
        int un = 0, wins = 0, lose = 0;
        long prize = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            LotteryTicketItem.Data d = LotteryTicketItem.read(inv.getItem(i));
            if (d == null) continue;
            if (!d.done()) un++;
            else if (d.tier() < LotteryRules.TIERS) {
                wins++;
                prize += d.prize();
            } else lose++;
        }
        return new Bag(un, wins, prize, lose);
    }

    private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        BlockPos pos = CasinoHud.target();
        if (pos == null || !(mc.level.getBlockEntity(pos) instanceof LotteryBlockEntity be)) return;
        Font font = mc.font;
        int w = ctx.guiWidth(), hgt = ctx.guiHeight();
        Bag bag = bag(mc.player.getInventory());
        long chips = CasinoBank.chipValue(mc.player);

        // 오른쪽 위: 내 칩, 가방의 복권
        int y = 22;
        Component money = Component.translatable(K + "hud.money", CasinoChips.format(chips));
        ctx.text(font, money, w - 8 - font.width(money), y, 0xFFFFE9A8, true);
        y += 11;
        if (bag.unscratched() + bag.wins() > 0) {
            Component tickets = Component.translatable(K + "hud.bag", bag.unscratched(), bag.wins());
            ctx.text(font, tickets, w - 8 - font.width(tickets), y, 0xFFFFFFFF, true);
        }

        // 조준점 아래: 조작 안내 한 줄
        Hover h = hover();
        if (h == null || !h.pos().equals(be.getBlockPos())) return;
        Component hint;
        int color = HINT;
        switch (h.zone()) {
            case BELL, SNOWMAN -> {
                if (bag.wins() > 0) {
                    hint = Component.translatable(K + "hud.settle.win", CasinoChips.format(bag.prize()));
                } else if (bag.losers() > 0) {
                    hint = Component.translatable(K + "hud.settle.clear", bag.losers());
                } else {
                    hint = Component.translatable(bag.unscratched() > 0 ? K + "hud.settle.scratch" : K + "hud.settle.none");
                    color = MUTED;
                }
            }
            case TRAY -> hint = Component.translatable("casino.newyearcountdown.hud.tray");
            case BOARD -> hint = Component.translatable(K + "hud.board");
            case BODY -> hint = Component.translatable(K + "hint.where");
            default -> {
                ticketPanel(ctx, font, h.zone() - SLOT0, chips, w / 2, hgt / 2 + PANEL_DY);
                return;
            }
        }
        ctx.centeredText(font, hint, w / 2, hgt / 2 + 12, color);
    }

    /** 조준한 복권 안내판: 복권 색 줄, 크게 쓴 복권 이름, 그 밑에 사는 방법과 값 (칩이 모자라면 흐리게). (cx, y) 는 위 가운데. */
    private static void ticketPanel(GuiGraphicsExtractor ctx, Font font, int type, long chips, int cx, int y) {
        long price = LotteryRules.PRICE[type];
        boolean poor = chips < price;
        Component name = Component.translatable(K + "type." + LotteryRules.IDS[type]);
        Component how = poor ? Component.translatable(K + "hud.poor", CasinoChips.format(price))
                : Component.translatable(K + "hud.buy", CasinoChips.format(price), CasinoChips.format(price * 5));
        int half = (int) Math.ceil(Math.max(font.width(name) * NAME_SCALE, font.width(how)) / 2) + 8;
        int accent = LotteryRenderer.ROW_COLOR[type];
        ctx.fill(cx - half, y, cx + half, y + 36, 0xC8101216);
        ctx.fill(cx - half, y, cx + half, y + 2, accent);
        ctx.pose().pushMatrix();
        ctx.pose().translate(cx, y + 6);
        ctx.pose().scale(NAME_SCALE, NAME_SCALE);
        ctx.centeredText(font, name, 0, 0, accent);
        ctx.pose().popMatrix();
        ctx.centeredText(font, how, cx, y + 24, poor ? MUTED : HINT);
    }

    /** 복권 안내판: 이름 글자 배율, 조준점에서 내려온 거리 (떠오른 복권 그림을 가리지 않게). */
    private static final float NAME_SCALE = 1.6f;
    private static final int PANEL_DY = 34;

    /** 안내 글자색: 아이콘 글리프가 제 색으로 보이도록 흰색, 할 수 없는 동작은 옅게. */
    private static final int HINT = 0xFFFFFFFF, MUTED = 0xB0D0D6DE;
}
