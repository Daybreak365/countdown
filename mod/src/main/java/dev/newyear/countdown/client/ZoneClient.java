package dev.newyear.countdown.client;

import dev.newyear.countdown.protect.Zone;
import dev.newyear.countdown.protect.ZonePackets;
import dev.newyear.countdown.protect.ZoneTool;
import dev.newyear.countdown.protect.Zones;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.NewYearCountdown;
import java.util.Optional;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** 보호 구역의 클라이언트 쪽: 좌클릭 거르기, 도구를 들었거나 편집 모드일 때 경계 보여 주기 (그리기는 ZoneView). */
public final class ZoneClient {
    private ZoneClient() {}

    /** 구역을 만들고 고칠 수 있는지 (서버가 알려 준다). */
    static boolean manage;

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(ZonePackets.SyncS2C.ID, (p, ctx) -> {
            Zones.receive(p.zones(), p.editing());
            manage = p.manage();
            if (ctx.client().gui.screen() instanceof ZoneScreen s) s.synced();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> mc.execute(() -> {
            Zones.forgetClient();
            manage = false;
        }));
        ZoneTool.openScreen = () -> Minecraft.getInstance().execute(() -> {
            if (manage) Minecraft.getInstance().gui.setScreen(new ZoneScreen(null));
        });
        // 부술 수 없는 자리의 좌클릭은 처음부터 없던 일로: 손짓도 금도 조각도 생기지 않는다.
        // 이 모드의 블록은 놀이가 좌클릭을 쓰므로 넘긴다 (부수기는 서버와 AttackBlockCallback 이 막는다)
        ClientPreAttackCallback.EVENT.register((mc, player, clicks) -> {
            if (!(mc.hitResult instanceof BlockHitResult h) || h.getType() != HitResult.Type.BLOCK || mc.level == null || player.getMainHandItem().getItem() instanceof ZoneTool) return false;
            boolean ours = BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(h.getBlockPos()).getBlock()).getNamespace().equals(NewYearCountdown.MOD_ID);
            return !ours && Zones.blocksPunch(player, mc.level, h.getBlockPos());
        });
        ClientTickEvents.END_CLIENT_TICK.register(ZoneClient::outline);
        HudElementRegistry.addLast(ModReg.id("zone_tool"), ZoneView::hud);
    }

    /** 도구에 적힌 두 모서리. */
    static Optional<Zone> selection(Minecraft mc) {
        if (mc.player == null) return Optional.empty();
        for (ItemStack s : new ItemStack[]{mc.player.getMainHandItem(), mc.player.getOffhandItem()}) {
            if (!(s.getItem() instanceof ZoneTool)) continue;
            BlockPos a = ZoneTool.corner(s, "A"), b = ZoneTool.corner(s, "B");
            if (a != null || b != null) return Optional.of(Zone.of("", "", a == null ? b : a, b == null ? a : b));
        }
        return Optional.empty();
    }

    static Component t(String key, Object... args) {
        return Component.translatable("zone.newyearcountdown." + key, args);
    }

    static boolean holdsTool(Minecraft mc) {
        return mc.player != null && (mc.player.getMainHandItem().getItem() instanceof ZoneTool || mc.player.getOffhandItem().getItem() instanceof ZoneTool);
    }

    /** 들고 있는 도구에 적힌 모서리 하나. */
    static BlockPos corner(Minecraft mc, String key) {
        ItemStack s = mc.player.getMainHandItem().getItem() instanceof ZoneTool ? mc.player.getMainHandItem() : mc.player.getOffhandItem();
        return s.getItem() instanceof ZoneTool ? ZoneTool.corner(s, key) : null;
    }

    private static void outline(Minecraft mc) {
        if (mc.player == null || mc.level == null || !manage) return;
        boolean tool = holdsTool(mc);
        if (tool || Zones.editing(mc.player)) ZoneView.draw(mc, tool);
    }
}
