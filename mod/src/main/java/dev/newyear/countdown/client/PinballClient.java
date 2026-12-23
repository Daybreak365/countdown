package dev.newyear.countdown.client;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoBank;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.PinballBlockEntity;
import dev.newyear.countdown.casino.PinballPackets;
import dev.newyear.countdown.casino.PinballSim;
import dev.newyear.countdown.casino.PinballTable;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** 핀볼 클라이언트: 렌더러 등록, 손잡이를 놓는 때를 서버에 알리기, 공이 맞히는 소리, 화면 표시. */
public final class PinballClient {
    private static final String K = "casino.newyearcountdown.pinball.";
    /** 내가 마지막으로 누른 기계, 이미 놓았다고 알린 당김. */
    private static BlockPos held;
    private static long told;

    private PinballClient() {}

    public static void init() {
        BlockEntityRenderers.register(Casino.PINBALL.type, PinballRenderer::new);
        HudElementRegistry.addLast(ModReg.id("pinball"), PinballClient::renderHud);
        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((context, outline) -> TableHover.of(Casino.PINBALL) == null);
        ClientTickEvents.END_CLIENT_TICK.register(PinballClient::tick);
    }

    /** 내가 당기는 중인 기계에서 마우스를 놓으면 그 순간의 세기를 보낸다. */
    private static void tick(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            held = null;
            return;
        }
        boolean down = mc.options.keyUse.isDown();
        if (down) {
            TableHover<PinballBlockEntity> h = TableHover.of(Casino.PINBALL);
            if (h != null) held = h.be().getBlockPos();
        }
        if (held == null || down || !(mc.level.getBlockEntity(held) instanceof PinballBlockEntity be)) return;
        if (be.phase == PinballBlockEntity.CHARGE && mc.player.getUUID().equals(be.user) && be.chargeAt != told) {
            told = be.chargeAt;
            ClientPlayNetworking.send(new PinballPackets.LaunchC2S(held, PinballBlockEntity.power(mc.level.getGameTime() - be.chargeAt)));
        }
    }

    /** 공이 맞힌 것의 소리 (그리는 쪽에서 부른다). at = 지금 자리 번호. */
    static void sounds(PinballBlockEntity be, double at) {
        Minecraft mc = Minecraft.getInstance();
        List<PinballSim.Hit> hits = be.run().hits();
        if (be.heardSeed != be.seed) {
            be.heardSeed = be.seed;
            be.heard = 0;
            if (at < 6 * PinballSim.SAMPLES) play(mc, be, 0.35, 0.16, Casino.PINBALL_LAUNCH, 0.7f, 0.85f + 0.4f * be.power);
        }
        for (; be.heard < hits.size() && hits.get(be.heard).at() <= at; be.heard++) {
            PinballSim.Hit h = hits.get(be.heard);
            if (at - h.at() > 5 * PinballSim.SAMPLES) continue;   // 안 보이는 동안 지나간 것
            double x = be.run().px(h.at()), v = be.run().pv(h.at());
            switch (h.kind()) {
                case PinballSim.BUMPER -> play(mc, be, x, v, Casino.PINBALL_BUMPER, 0.55f, (float) Math.pow(2, h.id() * 4 / 12.0 - 0.15));
                case PinballSim.SLING -> play(mc, be, x, v, Casino.PINBALL_FLIP, 0.35f, 1.5f);
                case PinballSim.TARGET -> play(mc, be, x, v, Casino.PINBALL_LANE, 0.4f, 0.8f);
                case PinballSim.LANE_HIT -> play(mc, be, x, v, Casino.PINBALL_LANE, 0.45f, (float) Math.pow(2, h.id() * 2 / 12.0));
                case PinballSim.SKILL -> play(mc, be, x, v, Casino.PINBALL_BONUS, 0.45f, 1.35f);
                case PinballSim.FLIP, PinballSim.MISS -> play(mc, be, x, v, Casino.PINBALL_FLIP, 0.55f, 1f);
                case PinballSim.ALL_LANES, PinballSim.ALL_TARGETS -> play(mc, be, x, v, Casino.PINBALL_BONUS, 0.65f, 1f);
                case PinballSim.JACKPOT -> play(mc, be, x, v, Casino.PINBALL_BONUS, 0.9f, 0.75f);
                default -> play(mc, be, x, v, Casino.PINBALL_DRAIN, 0.6f, 1f);
            }
        }
    }

    private static void play(Minecraft mc, PinballBlockEntity be, double x, double v, SoundEvent s, float volume, float pitch) {
        Vec3 p = be.world(x, 1.05, PinballTable.FZ - v);
        mc.level.playLocalSound(p.x, p.y, p.z, s, SoundSource.BLOCKS, volume, pitch, false);
    }

    private static void renderHud(GuiGraphicsExtractor ctx, DeltaTracker tick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.hud.isHidden() || mc.gui.screen() != null) return;
        BlockPos pos = CasinoHud.target();
        if (pos == null || !(mc.level.getBlockEntity(pos) instanceof PinballBlockEntity be)) return;
        long chips = CasinoBank.chipValue(mc.player);
        CasinoHud.corner(ctx, "pinball", chips);
        TableHover<PinballBlockEntity> h = TableHover.of(Casino.PINBALL);
        if (h == null || h.be() != be) return;
        boolean mine = mc.player.getUUID().equals(be.user);
        Component hint = switch (PinballTable.zone(h.at().x, h.at().y, h.at().z)) {
            case PinballTable.TRAYS -> Component.translatable("casino.newyearcountdown.hud.tray");
            case PinballTable.SIGN -> Component.translatable("casino.newyearcountdown.farkle.hud.snowman");
            case PinballTable.MINUS -> be.phase == PinballBlockEntity.IDLE ? Component.translatable(K + "hint.minus") : null;
            case PinballTable.PLUS -> be.phase == PinballBlockEntity.IDLE ? Component.translatable(K + "hint.plus") : null;
            default -> be.phase == PinballBlockEntity.IDLE ? chips < be.bet() ? Component.translatable("casino.newyearcountdown.zone.cant_afford", CasinoChips.format(be.bet()))
                    : Component.translatable(K + "hint.pull", CasinoChips.format(be.bet()))
                    : !mine ? Component.translatable(K + "busy", be.userName) : be.phase == PinballBlockEntity.CHARGE ? Component.translatable(K + "hint.release") : null;
        };
        if (hint != null) lowHint(ctx, mc.font, hint);
    }

    /** 핫바 위의 안내 한 줄. 금색 칩이나 조명 위에 겹쳐도 읽히게 어두운 바탕을 깐다. */
    static void lowHint(GuiGraphicsExtractor ctx, net.minecraft.client.gui.Font font, Component hint) {
        int w = font.width(hint) / 2 + 5, x = ctx.guiWidth() / 2, y = ctx.guiHeight() - 82;
        ctx.fill(x - w, y - 4, x + w, y + 12, 0xA0101418);
        ctx.centeredText(font, hint, x, y, ZoneTableClient.HINT);
    }
}
