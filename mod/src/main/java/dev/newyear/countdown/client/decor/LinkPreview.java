package dev.newyear.countdown.client.decor;

import dev.newyear.countdown.decor.DecorLinkItem;
import dev.newyear.countdown.decor.DecorLinks;
import dev.newyear.countdown.decor.LinkCurve;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** 줄을 들고 첫 곳을 골랐으면, 보고 있는 곳까지 줄이 어떻게 늘어질지 점선으로 보여 준다 (너무 멀면 빨강). */
final class LinkPreview {
    private LinkPreview() {}

    static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(LinkPreview::tick);
    }

    private static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null || mc.level.getGameTime() % 3 != 0) return;
        ItemStack s = mc.player.getMainHandItem();
        if (!(s.getItem() instanceof DecorLinkItem item)) return;
        BlockPos from = DecorLinkItem.first(s);
        if (from == null || !DecorLinks.isAnchor(mc.level.getBlockState(from))) return;
        Vec3 to;
        HitResult h = mc.hitResult;
        if (h instanceof BlockHitResult b && h.getType() == HitResult.Type.BLOCK) {
            to = DecorLinks.isAnchor(mc.level.getBlockState(b.getBlockPos())) ? Vec3.atLowerCornerOf(b.getBlockPos()).add(DecorLinks.hook(mc.level.getBlockState(b.getBlockPos()))) : h.getLocation();
        } else {
            to = mc.player.getEyePosition().add(mc.player.getLookAngle().scale(5));
        }
        Vec3 a = Vec3.atLowerCornerOf(from).add(DecorLinks.hook(mc.level.getBlockState(from)));
        LinkCurve c = new LinkCurve(a.x, a.y, a.z, to.x, to.y, to.z, item.settings(s).getIntOr("Sag", 6));
        boolean ok = DecorLinks.inRange(from, BlockPos.containing(to));
        DustParticleOptions dust = new DustParticleOptions(ok ? 0xFFD98A : 0xFF4040, 0.45f);
        int n = Math.min(60, Math.max(4, (int) (c.length * 2.5)));
        for (int i = 0; i <= n; i++) {
            double[] p = c.at((double) i / n);
            mc.level.addParticle(dust, true, false, p[0], p[1], p[2], 0, 0, 0);
        }
    }
}
