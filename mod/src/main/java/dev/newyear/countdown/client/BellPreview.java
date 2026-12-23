package dev.newyear.countdown.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.newyear.countdown.bell.BellLayout;
import dev.newyear.countdown.bell.ModBlocks;
import dev.newyear.countdown.gacha.GachaBlocks;
import dev.newyear.countdown.gacha.GachaMachineItem;
import dev.newyear.countdown.omikuji.OmikujiBlocks;
import dev.newyear.countdown.omikuji.OmikujiLayout;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 보신각 아이템을 들고 있을 때 설치될 모습을 홀로그램으로 보여준다. 겹치는 블록이 있으면 빨간색. */
public final class BellPreview {
    private static final int OK = 0x80_55E6FF;    // 청록
    private static final int BAD = 0x80_FF3A3A;   // 빨강

    // 유효성 캐시 (매 프레임 수십 칸 검사 방지)
    private static BlockPos cachePos;
    private static Direction cacheFacing;
    private static long cacheTick = -1;
    private static boolean cacheValid;
    private static int cacheKind;
    private static dev.newyear.countdown.casino.TableKind<?> held;

    private static final int BLACKJACK = 99, POKER = 98, SLOT = 97, LOTTERY = 96, FARKLE = 95, FISH_MARKET = 94, TABLE = 93;

    private BellPreview() {}

    /** 들고 있는 설치 아이템: 0 없음, 1 보신각, 2 오미쿠지 뽑기대, 3 가챠 머신, 4 포토부스, 5 룰렛 테이블, 6~9 돌림판(WheelGame 순서), 10~ 짠 테이블, BLACKJACK 블랙잭 테이블, POKER 포커 테이블, SLOT 슬롯머신, LOTTERY 복권 판매대, FARKLE 파클 테이블, FISH_MARKET 어판장, TABLE 바카라·친치로 테이블(TableKind, held 에 종류). */
    private static int holding(Minecraft mc) {
        for (InteractionHand h : InteractionHand.values()) {
            ItemStack s = mc.player.getItemInHand(h);
            if (s.getItem() instanceof dev.newyear.countdown.casino.CasinoTableItem t) {
                if (held != t.kind) cachePos = null;
                held = t.kind;
                return TABLE;
            }
            if (s.is(ModBlocks.BOSINGAK_BELL_ITEM)) return 1;
            if (s.is(OmikujiBlocks.OMIKUJI_ITEM)) return 2;
            if (s.is(GachaBlocks.GACHA_ITEM)) return 3;
            if (s.is(dev.newyear.countdown.photo.PhotoBooth.BOOTH_ITEM)) return 4;
            if (s.getItem() instanceof dev.newyear.countdown.jjan.JjanTableItem t) return 10 + t.def.index;   // 짠 테이블 6종
            if (s.is(dev.newyear.countdown.casino.Casino.ROULETTE_ITEM)) return 5;   // 룰렛 테이블
            if (s.is(dev.newyear.countdown.casino.Casino.BLACKJACK_ITEM)) return BLACKJACK;   // 블랙잭 테이블
            if (s.is(dev.newyear.countdown.casino.Casino.POKER_ITEM)) return POKER;   // 포커 테이블
            if (s.is(dev.newyear.countdown.casino.Casino.FARKLE_ITEM)) return FARKLE;   // 파클 테이블
            if (s.is(dev.newyear.countdown.casino.Casino.SLOT_ITEM)) return SLOT;   // 슬롯머신
            if (s.is(dev.newyear.countdown.casino.Casino.LOTTERY_ITEM)) return LOTTERY;   // 복권 판매대
            if (s.is(dev.newyear.countdown.fishing.Fishing.MARKET_ITEM)) return FISH_MARKET;   // 어판장
            if (s.getItem() instanceof dev.newyear.countdown.casino.WheelItem w) return 6 + w.game().ordinal();   // 돌림판 넷
        }
        return 0;
    }

    public static void render(LevelRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || BellSession.isActive() || PhotoBoothSession.isViewing() || MatchSession.viewing()) return;
        int kind = holding(mc);
        if (kind == 0) return;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;

        BlockPos target = hit.getBlockPos();
        BlockPos place = mc.level.getBlockState(target).canBeReplaced() ? target : target.relative(hit.getDirection());
        Direction facing = mc.player.getDirection().getOpposite();

        long now = mc.level.getGameTime();
        if (cachePos == null || kind != cacheKind || !cachePos.equals(place) || cacheFacing != facing || now != cacheTick) {
            cacheValid = kind == BLACKJACK ? dev.newyear.countdown.casino.BlackjackLayout.canPlace(mc.level, place, facing)
                    : kind == POKER ? dev.newyear.countdown.casino.PokerLayout.canPlace(mc.level, place, facing)
                    : kind == FARKLE ? dev.newyear.countdown.casino.FarkleLayout.canPlace(mc.level, place, facing)
                    : kind == TABLE ? held.canPlace(mc.level, place, facing)
                    : kind == SLOT ? dev.newyear.countdown.casino.SlotLayout.canPlace(mc.level, place, facing)
                    : kind == LOTTERY ? dev.newyear.countdown.casino.LotteryLayout.canPlace(mc.level, place, facing)
                    : kind == FISH_MARKET ? dev.newyear.countdown.fishing.FishMarketLayout.canPlace(mc.level, place, facing)
                    : kind == 1 ? BellLayout.canPlace(mc.level, place, facing)
                    : kind == 2 ? OmikujiLayout.canPlace(mc.level, place, facing)
                    : kind == 4 ? dev.newyear.countdown.photo.PhotoBoothLayout.canPlace(mc.level, place, facing)
                    : kind == 5 ? dev.newyear.countdown.casino.RouletteLayout.canPlace(mc.level, place, facing)
                    : kind >= 6 && kind <= 9 ? dev.newyear.countdown.casino.WheelLayout.canPlace(mc.level, place, facing)
                    : kind >= 10 ? dev.newyear.countdown.jjan.JjanLayout.canPlace(mc.level, place, facing, dev.newyear.countdown.jjan.JjanTables.ALL.get(kind - 10))
                    : GachaMachineItem.canPlace(mc.level, place);
            cachePos = place.immutable();
            cacheFacing = facing;
            cacheTick = now;
            cacheKind = kind;
        }

        Vec3 cam = ctx.levelState().cameraRenderState.pos;
        PoseStack m = ctx.poseStack();
        GeoBuffers providers = new GeoBuffers();

        m.pushPose();
        m.translate(place.getX() + 0.5 - cam.x, place.getY() - cam.y, place.getZ() + 0.5 - cam.z);
        m.rotate(Axis.YP.rotationDegrees(-facing.toYRot()));
        int argb = cacheValid ? OK : BAD;
        if (kind == 1) BellModel.drawGhost(providers, m, argb);
        else if (kind == 2) OmikujiModel.drawGhost(providers, m, argb);
        else if (kind == 4) PhotoBoothModel.drawGhost(providers, m, argb);
        else if (kind == 5) RouletteRenderer.drawGhost(providers, m, argb);
        else if (kind >= 6 && kind <= 9) WheelRenderer.drawGhost(providers, m, argb, dev.newyear.countdown.casino.WheelGame.values()[kind - 6]);
        else if (kind == BLACKJACK) BlackjackRenderer.drawGhost(providers, m, argb);
        else if (kind == POKER) PokerRenderer.drawGhost(providers, m, argb);
        else if (kind == FARKLE) FarkleRenderer.drawGhost(providers, m, argb);
        else if (kind == TABLE && held == dev.newyear.countdown.casino.Casino.BACCARAT) BaccaratRenderer.drawGhost(providers, m, argb);
        else if (kind == TABLE && held == dev.newyear.countdown.casino.Casino.SICBO) SicboRenderer.drawGhost(providers, m, argb);
        else if (kind == TABLE && held == dev.newyear.countdown.casino.Casino.CRAPS) CrapsRenderer.drawGhost(providers, m, argb);
        else if (kind == TABLE && held == dev.newyear.countdown.casino.Casino.CRASH) CrashRenderer.drawGhost(providers, m, argb);
        else if (kind == TABLE && held == dev.newyear.countdown.casino.Casino.PINBALL) PinballRenderer.drawGhost(providers, m, argb);
        else if (kind == TABLE && held == dev.newyear.countdown.casino.Casino.POOL) PoolRenderer.drawGhost(providers, m, argb);
        else if (kind == TABLE && held == dev.newyear.countdown.casino.Casino.DARTS) DartsRenderer.drawGhost(providers, m, argb);
        else if (kind == TABLE && held == dev.newyear.countdown.casino.Casino.BOWL) BowlRenderer.drawGhost(providers, m, argb);
        else if (kind == TABLE && held == dev.newyear.countdown.casino.Casino.SEOTDA) SeotdaRenderer.drawGhost(providers, m, argb);
        else if (kind == TABLE) ChinchiroRenderer.drawGhost(providers, m, argb);
        else if (kind == SLOT) SlotRenderer.drawGhost(providers, m, argb);
        else if (kind == LOTTERY) LotteryRenderer.drawGhost(providers, m, argb);
        else if (kind == FISH_MARKET) FishMarketRenderer.drawGhost(providers, m, argb);
        else if (kind >= 10) JjanTableRenderer.drawGhost(providers, m, argb, dev.newyear.countdown.jjan.JjanTables.ALL.get(kind - 10));
        else GachaRenderer.drawGhost(providers, m, argb);
        m.popPose();
        providers.flush(ctx.submitNodeCollector());
    }
}
