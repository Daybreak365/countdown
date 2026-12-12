package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.LuckRules;
import dev.newyear.countdown.casino.WheelBlockEntity;
import dev.newyear.countdown.casino.WheelGame;
import dev.newyear.countdown.casino.WheelLayout;
import dev.newyear.countdown.casino.WheelRules;
import dev.newyear.countdown.casino.WheelSpin;
import dev.newyear.countdown.casino.WheelStand;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 돌림판 클라이언트 (네 돌림판 공용): 렌더러 등록, 조준점이 가리키는 자리(휠 칸·테이블·레버·칩 받침, 테두리 대신 렌더러가 강조),
 * 화면 표시, 바늘 딸깍 소리. 오른쪽 위: 가까운 돌림판의 진행(베팅·스핀·결과), 내 칩, 최근 결과.
 * 조준점 아래: 조작 안내 한 줄만 (마우스·SHIFT 키는 글자 대신 아이콘 글리프, KeyGlyphs).
 */
public final class WheelClient {
    public static final int NONE = 0, FACE = 1, LEVER = 2, BASE = 3, FRAME = 4, TABLE = 5, RACK = 6;

    /**
     * 조준점이 가리키는 돌림판과 그 위의 자리. FACE 면 seg 는 휠 칸 번호(일반 돌림판 가운데 원판이면 -2),
     * TABLE 이면 일반 돌림판의 배수 칸(칸 밖이면 -1, 복불복은 늘 -1). BASE·RACK 은 칩 교환소.
     */
    public record Hover(BlockPos pos, int zone, int seg) {}

    private static BlockPos nearPos;
    private static double nearDist;
    private static long nearNanos;

    /** 돌림판마다 마지막으로 소리를 낸 못 번호·스핀 시작 시각·시각 (바늘 딸깍). */
    private static final class Ticker {
        long spinStart = Long.MIN_VALUE;
        long pegs;
        long lastNanos;
    }

    private static final Map<BlockPos, Ticker> TICKERS = new HashMap<>();

    private WheelClient() {}

    public static void init() {
        BlockEntityRenderers.register(Casino.WHEEL_BE, WheelRenderer::new);
        HudElementRegistry.addLast(ModReg.id("fortune_wheel"), WheelClient::renderHud);
        // 돌림판 위에서는 바닐라 선택 테두리 대신 렌더러가 칸·레버·칩 받침을 강조한다
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> hover() == null);
    }

    public static Hover hover() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return null;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        WheelBlockEntity be = WheelLayout.wheelAt(mc.level, hit.getBlockPos());
        if (be == null) return null;
        Vec3 l = be.local(hit.getLocation());
        if (WheelStand.onLever(l.x, l.y, l.z)) return new Hover(be.getBlockPos(), LEVER, -1);
        if (WheelStand.onTable(l.x, l.y, l.z)) {
            if (WheelStand.onRack(l.x, l.y, l.z)) return new Hover(be.getBlockPos(), RACK, -1);
            return new Hover(be.getBlockPos(), TABLE, be.game().luck() ? -1 : WheelStand.boxAt(l.x, l.y, l.z));
        }
        if (WheelStand.onBase(l.x, l.y, l.z)) return new Hover(be.getBlockPos(), BASE, -1);
        int seg = WheelStand.faceSegment(be.game(), l.x, l.y, l.z, be.angle(mc.level.getGameTime()));
        if (seg >= 0 || seg == -2) return new Hover(be.getBlockPos(), FACE, seg);
        return new Hover(be.getBlockPos(), WheelStand.onWheel(l.x, l.y, l.z) ? FRAME : NONE, -1);
    }

    static boolean isMine(WheelBlockEntity.Bet b) {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && b.player.equals(mc.player.getUUID());
    }

    /** 내 첫 칩 더미 (복불복은 하나뿐). */
    static WheelBlockEntity.Bet myBet(WheelBlockEntity be) {
        for (WheelBlockEntity.Bet b : be.bets) if (isMine(b)) return b;
        return null;
    }

    static WheelBlockEntity.Bet myBetAt(WheelBlockEntity be, int spot) {
        for (WheelBlockEntity.Bet b : be.bets) if (b.spot == spot && isMine(b)) return b;
        return null;
    }

    /** 렌더러가 매 프레임 알려 주는 가까운 돌림판. */
    static void seen(BlockPos pos, double dist) {
        long now = System.nanoTime();
        if (nearPos == null || now - nearNanos > 150_000_000L || dist < nearDist || pos.equals(nearPos)) {
            nearPos = pos;
            nearDist = dist;
            nearNanos = now;
        }
    }

    /**
     * 렌더러가 매 프레임 부른다: 지난 프레임 뒤로 바늘 앞을 못이 지났으면 딸깍. 너무 촘촘하면(빠를 때) 한 번으로 묶고,
     * 빠를수록 작고 높게(드르르), 느려질수록 크고 또렷하게(탁, 탁…).
     */
    static void tick(WheelBlockEntity be, double time, double dist) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (TICKERS.size() > 32) TICKERS.clear();
        Ticker t = TICKERS.computeIfAbsent(be.getBlockPos().immutable(), k -> new Ticker());
        WheelGame game = be.game();
        double angle = be.angle(time);
        long pegs = WheelSpin.pegCount(angle, game.segments);
        boolean sameSpin = t.spinStart == be.spinStart;
        t.spinStart = be.spinStart;
        long passed = pegs - t.pegs;
        t.pegs = pegs;
        if (!sameSpin || passed <= 0 || passed > game.segments || !be.turning(time) || dist > 32) return;
        long now = System.nanoTime();
        if (now - t.lastNanos < 30_000_000L) return;
        t.lastNanos = now;
        double sec = (time - be.spinStart) / 20.0;
        double speed = WheelSpin.speed(be.from, WheelSpin.restAngle(be.result, be.offset, game.segments), sec) / game.seg;   // 초당 못
        float k = (float) Math.min(1, speed / 30.0);
        float volume = 0.95f - 0.5f * k;
        float pitch = 0.92f + 0.3f * k + mc.level.getRandom().nextFloat() * 0.08f;
        Vec3 at = be.world(WheelStand.WX, WheelStand.PIVOT_Y - 0.1, WheelStand.POINTER_Z1);
        mc.level.playLocalSound(at.x, at.y, at.z, Casino.WHEEL_TICK, SoundSource.BLOCKS, volume, pitch, false);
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

    /** 복불복 배수의 화면 글자색. */
    static int luckColor(int ring, int tenths) {
        if (tenths == 0) return 0xFF7A808C;
        if (tenths == LuckRules.TOP) return 0xFFFFD54F;
        if (tenths < LuckRules.UNIT) return 0xFFB8C2D0;
        if (tenths == LuckRules.UNIT) return 0xFFFFFFFF;
        return ring == LuckRules.LOW ? 0xFF6FA0F0 : ring == LuckRules.MID ? 0xFFF0C23A : 0xFFFF5A5F;
    }

    /** 화면 글자색: 배수 칸 색을 어두운 바탕에서 읽히게. */
    static int hudColor(int kind) {
        return switch (kind) {
            case 0 -> 0xFFF3EBDA;
            case 1 -> 0xFF6FA0F0;
            case 2 -> 0xFFF0C23A;
            case 3 -> 0xFFFF5A5F;
            case 4 -> 0xFFB8C2D0;
            default -> 0xFFFFD54F;
        };
    }

    private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        Hover h = hover();
        BlockPos pos = h != null ? h.pos() : (nearPos != null && System.nanoTime() - nearNanos < 300_000_000L && nearDist < 9 ? nearPos : null);
        if (pos == null || !(mc.level.getBlockEntity(pos) instanceof WheelBlockEntity be)) return;
        Font font = mc.font;
        int w = ctx.guiWidth(), hgt = ctx.guiHeight();
        WheelGame game = be.game();

        // 오른쪽 위: 진행·내 칩·최근 결과
        Component phase = switch (be.phase) {
            case WheelBlockEntity.SPINNING -> Component.translatable("casino.newyearcountdown.hud.spinning");
            case WheelBlockEntity.RESULT -> Component.translatable("casino.newyearcountdown.hud.result", game.resultText(be.result));
            default -> be.bets.isEmpty() ? Component.translatable(game.key("hud.idle"))
                    : Component.translatable("casino.newyearcountdown.wheel.hud.ready", be.bettors().size());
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
                int seg = be.history.get(i);
                String t;
                int c;
                if (game.luck()) {
                    int f = LuckRules.tenths(game.ring, seg);
                    t = f == 0 ? Component.translatable("casino.newyearcountdown.luck.zero").getString() : "×" + LuckRules.number(f);
                    c = luckColor(game.ring, f);
                } else {
                    int kind = WheelRules.kindAt(seg);
                    t = "×" + WheelRules.MULT[kind];
                    c = hudColor(kind);
                }
                x -= font.width(t);
                ctx.text(font, t, x, y, i == 0 ? c : (c & 0x00FFFFFF) | 0xB0000000, true);
                x -= 4;
            }
            Component last = Component.translatable("casino.newyearcountdown.hud.history");
            ctx.text(font, last, x - font.width(last), y, 0xFF9AA7B8, true);
        }

        // 조준점 아래: 조작 안내 한 줄
        if (h == null) return;
        int cy = hgt / 2 + 12;
        int tier = RouletteClient.heldTier();
        boolean open = be.phase == WheelBlockEntity.OPEN;
        Component hint = null;
        int color = HINT;
        switch (h.zone()) {
            case FACE, TABLE -> {
                if (h.seg() == -2) hint = Component.translatable("casino.newyearcountdown.wheel.hint.hub");
                else if (!game.luck() && h.zone() == TABLE && h.seg() < 0) {
                    if (open) hint = Component.translatable(game.key("hint.face"));
                }
                else if (!open) {
                    hint = Component.translatable("casino.newyearcountdown.hud.locked");
                    color = MUTED;
                } else if (tier < 0) hint = Component.translatable("casino.newyearcountdown.hud.need_chip");
                else hint = Component.translatable(game.key("hud.bet_hint"), Casino.chipName(tier), CasinoChips.format(CasinoChips.VALUES[tier]));
            }
            case LEVER -> {
                if (!open) {
                    hint = Component.translatable("casino.newyearcountdown.hud.locked");
                    color = MUTED;
                } else if (be.bets.isEmpty() || mine <= 0) {
                    hint = Component.translatable(be.bets.isEmpty() ? "casino.newyearcountdown.wheel.lever.need_bet" : "casino.newyearcountdown.wheel.lever.own_bet");
                    color = MUTED;
                } else hint = Component.translatable("casino.newyearcountdown.wheel.hud.lever");
            }
            case BASE, RACK -> hint = Component.translatable("casino.newyearcountdown.hud.tray");
            case FRAME -> {
                if (open) hint = Component.translatable(game.key("hint.face"));
            }
            default -> {
            }
        }
        if (hint != null) ctx.centeredText(font, hint, w / 2, cy, color);
    }

    /** 안내 글자색: 아이콘 글리프가 제 색으로 보이도록 흰색, 할 수 없는 동작은 옅게. */
    private static final int HINT = 0xFFFFFFFF, MUTED = 0xB0D0D6DE;
}
