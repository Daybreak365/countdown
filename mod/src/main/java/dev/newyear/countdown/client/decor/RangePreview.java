package dev.newyear.countdown.client.decor;

import dev.newyear.countdown.decor.DecorBlock;
import dev.newyear.countdown.decor.DecorEntity;
import dev.newyear.countdown.decor.DecorExtent;
import dev.newyear.countdown.decor.DecorFill;
import dev.newyear.countdown.decor.DecorItem;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 큰 장식의 실제 범위를 놓기 전에(손에 들고 있을 때)와 설정하는 동안 상자로 보여 준다.
 * 노란 상자 = 그려지는 범위, 파란 상자 = 몸이 부딪히는 칸, 빨간 칸 = 이미 다른 블록이 있어 겹치는 자리.
 */
final class RangePreview {
    private RangePreview() {}

    static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(RangePreview::tick);
    }

    private static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        if (mc.gui.screen() instanceof DecorScreen s) {
            s.preview();
            return;
        }
        if (mc.gui.screen() != null || mc.gui.hud.isHidden()) return;
        ItemStack stack = mc.player.getMainHandItem();
        if (!(stack.getItem() instanceof DecorItem item) || !(item.getBlock() instanceof DecorBlock b) || !(mc.hitResult instanceof BlockHitResult h) || h.getType() != HitResult.Type.BLOCK) return;
        BlockPlaceContext ctx = new BlockPlaceContext(mc.player, InteractionHand.MAIN_HAND, stack, h);
        if (!ctx.canPlace()) return;
        BlockState s = b.getStateForPlacement(ctx);
        if (s == null) return;
        s = stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY).apply(s);
        show(mc, ctx.getClickedPos(), s, DecorEntity.clean(b.def, DecorItem.data(stack)));
    }

    static void show(Minecraft mc, BlockPos pos, BlockState s, CompoundTag data) {
        if (!(s.getBlock() instanceof DecorBlock b)) return;
        AABB local = DecorExtent.of(s, data), box = local.move(pos);
        boolean big = local.getXsize() > 1.3 || local.getYsize() > 1.3 || local.getZsize() > 1.3;
        if (!big) return;
        Vec3 eye = mc.player.getEyePosition();
        List<BlockPos> fill = DecorFill.cells(b.def, s, data);
        AABB body = new AABB(pos);
        for (BlockPos p : fill) body = body.minmax(new AABB(pos.offset(p)));
        if (!fill.isEmpty()) Gizmos.cuboid(body, GizmoStyle.stroke(0xC05AB4FF, 2));
        List<BlockPos> hit = clashes(mc, pos, b, box, fill, data);
        for (BlockPos p : hit) Gizmos.cuboid(new AABB(p).inflate(0.003), GizmoStyle.strokeAndFill(0xE0FF5A4A, 1.5f, 0x38FF5A4A));
        Gizmos.cuboid(box, GizmoStyle.strokeAndFill(0xFFF4CB3C, 2.5f, box.contains(eye) ? 0 : 0x10F4CB3C));
        // 치수는 상자에서 보는 사람과 가까운 쪽에
        Vec3 at = new Vec3(Math.clamp(eye.x, box.minX, box.maxX), Math.clamp(eye.y, box.minY + 0.3, box.maxY), Math.clamp(eye.z, box.minZ, box.maxZ));
        if (at.distanceTo(eye) < 2.5) at = eye.add(mc.player.getLookAngle().scale(3)).add(0, 0.7, 0);
        // 올려다보거나 내려다봐도 줄이 겹치지 않게 화면의 위쪽으로 벌린다
        Vec3 up = mc.player.getUpVector(1);
        boolean x = DecorBlock.facing(s).getAxis() == net.minecraft.core.Direction.Axis.X;
        text(Component.translatable("decor.newyearcountdown.preview.size", one(x ? local.getZsize() : local.getXsize()), one(local.getYsize()), one(x ? local.getXsize() : local.getZsize())), at, 0xFFF0A818);
        text(Component.translatable("decor.newyearcountdown.preview.bottom", one(box.minY), one(box.maxY)), at.add(up.scale(-0.22)), 0xFF4FB4F0);
        if (!hit.isEmpty()) text(Component.translatable("decor.newyearcountdown.preview.clash", hit.size()), at.add(up.scale(-0.44)), 0xFFFF5A4A);
        if (b.def.id.equals("searchlight")) sweep(pos, s, data);
    }

    private static String one(double v) {
        return Math.abs(v - Math.round(v)) < 0.05 ? String.valueOf(Math.round(v)) : String.format(java.util.Locale.ROOT, "%.1f", v);
    }

    private static void text(Component c, Vec3 at, int color) {
        Gizmos.billboardText(c.getString(), at, TextGizmo.Style.forColorAndCentered(color).withScale(0.4f)).setAlwaysOnTop();
    }

    /** 범위와 겹치는 다른 블록들 (많으면 80칸까지). 벽에 끼워 쓰는 창과 문은 비어 있어야 할 자리만 본다. */
    private static List<BlockPos> clashes(Minecraft mc, BlockPos pos, DecorBlock b, AABB box, List<BlockPos> fill, CompoundTag data) {
        List<BlockPos> out = new ArrayList<>();
        Iterable<BlockPos> look;
        if (b.def.id.equals("arched_window")) {
            List<BlockPos> l = new ArrayList<>();
            for (BlockPos p : fill) l.add(pos.offset(p));
            look = l;
        } else if (b.def.id.equals("luminous_skylight")) return out;
        else {
            double in = 0.06;
            AABB i = box.deflate(Math.min(in, box.getXsize() / 3), Math.min(in, box.getYsize() / 3), Math.min(in, box.getZsize() / 3));
            if (b.def.id.equals("arched_doorway")) i = i.deflate(Math.min(1.4, i.getXsize() / 3), 0.9, Math.min(1.4, i.getZsize() / 3));
            look = BlockPos.betweenClosed(BlockPos.containing(i.minX, i.minY, i.minZ), BlockPos.containing(i.maxX, i.maxY, i.maxZ));
        }
        int seen = 0;
        for (BlockPos p : look) {
            if (++seen > 20000 || out.size() >= 80) break;
            if (p.equals(pos)) continue;
            BlockState n = mc.level.getBlockState(p);
            if (n.isAir() || n.is(b) || n.canBeReplaced() || n.getCollisionShape(mc.level, p).isEmpty()) continue;
            out.add(p.immutable());
        }
        return out;
    }

    /** 서치라이트가 훑는 두 끝. */
    private static void sweep(BlockPos pos, BlockState s, CompoundTag d) {
        double yaw = Math.toRadians(DecorBlock.turns(DecorBlock.facing(s)) * 90 + d.getIntOr("Yaw", 0)), tilt = Math.toRadians(d.getIntOr("Tilt", 60)), half = Math.toRadians(d.getIntOr("Range", 50)) / 2;
        String motion = d.getStringOr("Motion", "fixed");
        double[] at = motion.equals("fixed") ? new double[]{0} : motion.equals("rotate") ? new double[]{0, Math.PI / 2, Math.PI, Math.PI * 1.5} : new double[]{-half, half};
        Vec3 from = Vec3.atLowerCornerOf(pos).add(0.5, 0.95, 0.5);
        for (double a : at) Gizmos.line(from, from.add(new Vec3(Math.sin(yaw + a) * Math.cos(tilt), Math.sin(tilt), -Math.cos(yaw + a) * Math.cos(tilt)).scale(d.getIntOr("Length", 40))), 0xB0FFF1C0, 2);
    }
}
