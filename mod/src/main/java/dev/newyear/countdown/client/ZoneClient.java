package dev.newyear.countdown.client;

import dev.newyear.countdown.protect.Zone;
import dev.newyear.countdown.protect.ZonePackets;
import dev.newyear.countdown.protect.ZoneTool;
import dev.newyear.countdown.protect.Zones;
import dev.newyear.countdown.NewYearCountdown;
import java.util.Optional;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.client.player.ClientPreAttackCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 보호 구역의 클라이언트 쪽: 좌클릭 거르기, 도구를 들었을 때 테두리 보여 주기. */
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

    private static void outline(Minecraft mc) {
        if (mc.player == null || mc.level == null || !manage) return;
        boolean tool = mc.player.getMainHandItem().getItem() instanceof ZoneTool || mc.player.getOffhandItem().getItem() instanceof ZoneTool;
        if (!tool) return;
        Vec3 eye = mc.player.getEyePosition();
        for (Zone z : Zones.clientZones(Zones.dim(mc.level))) {
            AABB box = box(z);
            if (box.distanceToSqr(eye) > 256 * 256) continue;
            Gizmos.cuboid(box, GizmoStyle.strokeAndFill(0xFF4FD08A, 2.5f, box.contains(eye) ? 0 : 0x144FD08A)).setAlwaysOnTop();
            Vec3 at = box.contains(eye) ? eye.add(mc.player.getLookAngle().scale(4)).add(0, 1.2, 0) : new Vec3(Math.clamp(eye.x, box.minX, box.maxX), Math.clamp(eye.y + 1, box.minY, box.maxY), Math.clamp(eye.z, box.minZ, box.maxZ));
            Gizmos.billboardText(z.name(), at, TextGizmo.Style.forColorAndCentered(0xFF9AF0BE).withScale(0.6f)).setAlwaysOnTop();
        }
        selection(mc).ifPresent(z -> {
            AABB box = box(z);
            Gizmos.cuboid(box, GizmoStyle.strokeAndFill(0xFFF4CB3C, 3, box.contains(eye) ? 0 : 0x20F4CB3C)).setAlwaysOnTop();
        });
    }

    private static AABB box(Zone z) {
        return new AABB(z.min().getX(), z.min().getY(), z.min().getZ(), z.max().getX() + 1, z.max().getY() + 1, z.max().getZ() + 1).inflate(0.01);
    }
}
