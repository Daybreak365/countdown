package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.gacha.YutBoardBlock;
import dev.newyear.countdown.gacha.YutBoardBlockEntity;
import dev.newyear.countdown.gacha.YutRules;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * 윷판 클라이언트: 조준점이 가리키는 곳을 지금 누르면 무슨 일이 일어나는지(서버와 같은 YutRules.pick) 조준점 아래 한 줄로 알려 준다.
 * 판 위에서는 블록 테두리 대신 렌더러가 그 자리(말·갈 칸·대기 자리)를 강조한다.
 */
public final class YutClient {
    /** 조준점이 가리키는 판(가운데 블록)과 그곳을 누르면 일어날 일. */
    public record Hover(BlockPos pos, YutRules.Pick pick) {}

    /** 안내 글자색: 아이콘 글리프가 제 색으로 보이도록 흰색, 지금 할 수 없는 동작은 옅게. */
    private static final int HINT = 0xFFFFFFFF, MUTED = 0xB0D0D6DE;

    private YutClient() {}

    public static void init() {
        HudElementRegistry.addLast(ModReg.id("yut_board"), YutClient::renderHud);
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> hover() == null);
    }

    public static Hover hover() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return null;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK || hit.getDirection() != Direction.UP) return null;
        BlockState state = mc.level.getBlockState(hit.getBlockPos());
        if (!(state.getBlock() instanceof YutBoardBlock)) return null;
        BlockPos center = YutBoardBlock.centerOf(hit.getBlockPos(), state);
        if (!(mc.level.getBlockEntity(center) instanceof YutBoardBlockEntity be)) return null;
        double[] l = YutBoardBlock.toBoard(center, state.getValue(YutBoardBlock.FACING), hit.getLocation());
        return new Hover(center, be.pick(l[0], l[1], mc.player.isShiftKeyDown(), mc.level.getGameTime()));
    }

    private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        Hover h = hover();
        if (h == null || !(mc.level.getBlockEntity(h.pos()) instanceof YutBoardBlockEntity be)) return;
        YutRules.Pick k = h.pick();
        int w = ctx.guiWidth(), cy = ctx.guiHeight() / 2 + 12;
        Component name = Component.translatable(YutRules.nameKey(k.steps()));
        Component hint = null;
        boolean muted = false;
        switch (k.kind()) {
            case YutRules.THROW -> hint = Component.translatable(be.pending.isEmpty() ? "yut.newyearcountdown.hud.throw" : "yut.newyearcountdown.hud.throw_again");
            case YutRules.NEW_GAME -> hint = Component.translatable("yut.newyearcountdown.hud.new_game");
            case YutRules.RESET -> hint = Component.translatable("yut.newyearcountdown.hud.reset");
            case YutRules.PIECE -> {
                int n = be.count(be.turn, be.pieces[k.value()]);
                if (k.steps() > 0) hint = n > 1 ? Component.translatable("yut.newyearcountdown.hud.stack_go", n, name)
                        : Component.translatable("yut.newyearcountdown.hud.piece_go", name);
                else hint = n > 1 ? Component.translatable("yut.newyearcountdown.hud.stack", n) : Component.translatable("yut.newyearcountdown.hud.piece");
            }
            case YutRules.HOME_PICK -> hint = k.steps() > 0 ? Component.translatable("yut.newyearcountdown.hud.home_go", name)
                    : Component.translatable("yut.newyearcountdown.hud.home");
            case YutRules.MOVE -> {
                String key = k.value() == YutRules.FIN ? "finish"
                        : be.count(1 - be.turn, k.value()) > 0 ? "capture"
                        : be.count(be.turn, k.value()) > 0 ? "join"
                        : !YutRules.branches(be.selectionPos(be.selected)) ? "move"
                        : k.way() == YutRules.WAY_LONG ? "move_long" : "move_short";
                hint = Component.translatable("yut.newyearcountdown.hud." + key, name);
            }
            case YutRules.CANCEL -> hint = Component.translatable(mc.player.isShiftKeyDown() ? "yut.newyearcountdown.hud.cancel" : "yut.newyearcountdown.hud.cancel_click");
            case YutRules.OTHER_SIDE -> {
                hint = Component.translatable("yut.newyearcountdown.not_turn", team(be.turn));
                muted = true;
            }
            case YutRules.BUSY -> {
                hint = Component.translatable("yut.newyearcountdown.busy");
                muted = true;
            }
            case YutRules.MOVE_FIRST -> {
                hint = Component.translatable("yut.newyearcountdown.move_first", team(be.turn));
                muted = true;
            }
            case YutRules.OVER -> {
                hint = Component.translatable("yut.newyearcountdown.over");
                muted = true;
            }
            default -> {
                if (be.selected != YutRules.SEL_NONE) hint = Component.translatable("yut.newyearcountdown.hud.choose");
                else if (!be.pending.isEmpty()) {
                    hint = Component.translatable("yut.newyearcountdown.pick_piece", team(be.turn));
                    muted = true;
                }
            }
        }
        if (hint != null) ctx.centeredText(mc.font, hint, w / 2, cy, muted ? MUTED : HINT);
        // 고른 말이 있으면 둘째 줄에 취소 방법
        boolean choosing = k.kind() == YutRules.MOVE || k.kind() == YutRules.PIECE || k.kind() == YutRules.HOME_PICK || k.kind() == YutRules.NONE;
        if (be.selected != YutRules.SEL_NONE && choosing) {
            ctx.centeredText(mc.font, Component.translatable("yut.newyearcountdown.hud.cancel"), w / 2, cy + 11, MUTED);
        }
    }

    static Component team(int t) {
        return Component.translatable(t == 0 ? "yut.newyearcountdown.team.red" : "yut.newyearcountdown.team.blue")
                .withStyle(t == 0 ? ChatFormatting.RED : ChatFormatting.AQUA);
    }
}
