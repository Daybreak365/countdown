package dev.newyear.countdown.client.decor;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.client.ShaderPacks;
import dev.newyear.countdown.decor.Decor;
import dev.newyear.countdown.decor.DecorEntity;
import dev.newyear.countdown.decor.DecorPackets;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.fabricmc.fabric.api.client.model.loading.v1.CustomUnbakedBlockStateModel;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.network.chat.Component;

/** 꾸미기 블록의 클라이언트 쪽: 모델 종류 등록, 조명 그리기, 설정 창, 줄 미리보기. */
public final class DecorClient {
    private DecorClient() {}

    public static void init() {
        CustomUnbakedBlockStateModel.register(ModReg.id("connected"), ConnectedModel.Unbaked.CODEC);
        CustomUnbakedBlockStateModel.register(ModReg.id("carpet"), CarpetModel.Unbaked.CODEC);
        CustomUnbakedBlockStateModel.register(ModReg.id("panel"), PanelModel.Unbaked.CODEC);
        CustomUnbakedBlockStateModel.register(ModReg.id("mesh"), MeshModel.Unbaked.CODEC);
        CustomUnbakedBlockStateModel.register(ModReg.id("marquee"), MarqueeModel.Unbaked.CODEC);
        DecorGpu.init();
        dev.newyear.countdown.client.MeshGpu.init();
        dev.newyear.countdown.client.RenderScale.init();
        ShaderPacks.init();
        EntityRenderers.register(Decor.SEAT, NoopRenderer::new);

        dev.newyear.countdown.decor.DecorEffects.particles = () -> ClientLights.effects() > 0;
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(DecorGpu::sparks);
        DecorEntity.onChange = DecorGpu::changed;
        ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register((be, level) -> {
            if (be instanceof DecorEntity d) DecorGpu.add(d);
        });
        ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((be, level) -> {
            if (be instanceof DecorEntity d) DecorGpu.remove(d);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> mc.execute(() -> {
            DecorGpu.clear();
            ClientLights.clear();
            DecorBoards.clear();
            RankBoard.clear();
        }));
        LevelRenderEvents.COLLECT_SUBMITS.register(ctx -> DecorGpu.prepare(ctx.levelState().cameraRenderState));
        LevelRenderEvents.END_MAIN.register(ctx -> {
            if (ShaderPacks.active()) ShaderPacks.remember();
            else DecorGpu.translucent();
        });
        ShaderPacks.late(cam -> DecorGpu.late());

        ClientPlayNetworking.registerGlobalReceiver(DecorPackets.OpenS2C.ID, (p, ctx) -> DecorScreen.open(ctx.client(), p.pos(), p.data()));
        ClientPlayNetworking.registerGlobalReceiver(DecorPackets.JackpotS2C.ID, (p, ctx) -> DecorBoards.onJackpot(p));
        ClientPlayNetworking.registerGlobalReceiver(DecorPackets.RanksS2C.ID, (p, ctx) -> RankBoard.receive(p));
        ClientPlayNetworking.registerGlobalReceiver(DecorPackets.GroupsS2C.ID, (p, ctx) -> {
            ClientLights.groups(p.data());
            if (ctx.client().gui.screen() instanceof LightGroupScreen s) s.synced();
        });
        ClientPlayNetworking.registerGlobalReceiver(DecorPackets.LightsS2C.ID, (p, ctx) -> {
            ClientLights.lights(p.dim(), p.data());
            DecorGpu.lamps();
        });
        LinkPreview.init();
        RangePreview.init();

        net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback.EVENT.register((d, reg) -> d.register(
                net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal("decorstats").executes(c -> {
                    c.getSource().sendFeedback(Component.literal("[꾸미기] 구역 " + DecorGpu.drawnRegions + "개, 사각형 " + DecorGpu.drawnQuads + "개, 다시 만든 횟수 " + DecorGpu.rebuilds));
                    return 1;
                })));
    }
}
