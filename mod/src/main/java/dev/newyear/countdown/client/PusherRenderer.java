package dev.newyear.countdown.client;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.CasinoStyle;
import dev.newyear.countdown.casino.PusherBlockEntity;
import dev.newyear.countdown.casino.PusherSim;
import dev.newyear.countdown.casino.PusherTable;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** 칩 밀어내기 렌더러: 캐비닛, 환한 유리 속의 오가는 판과 칩 더미, 조준을 따라 움직이는 투입구, 떨어져 나오는 칩, 전광판과 간판. */
public class PusherRenderer extends CasinoTableRenderer<PusherBlockEntity> {
    private static final Supplier<GeoBuffers.Mesh> STATIC = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(p -> parts(p, PusherTable.PARTS)));
    private static final Supplier<GeoBuffers.Mesh> INSIDE = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(p -> parts(p, PusherTable.INSIDE)));
    private static final GeoBuffers.Part PLATE = new GeoBuffers.Part(p -> parts(p, PusherTable.PLATE));
    private static final GeoBuffers.Part[] CHIP = new GeoBuffers.Part[PusherBlockEntity.TIER.length];
    private static final int LIT = 0xE000E0, GOLD = 0xFFE8C46A, BULB_ON = 0xFFFFE6A0, BULB_OFF = 0xFF8A7A5A;

    static {
        for (int k = 0; k < CHIP.length; k++) {
            int tier = PusherBlockEntity.TIER[k];
            CHIP[k] = new GeoBuffers.Part(p -> {
                p.use(WHITE, 0xFFFFFFFF);
                RouletteRenderer.chip(p.buffer(), p.m, 0, 0, 0, tier, true, false, p.light, 255);
            });
        }
    }

    public PusherRenderer(BlockEntityRendererProvider.Context ctx) {
        super(ctx);
    }

    public static void drawGhost(GeoBuffers buffers, PoseStack m, int argb) {
        parts(new BellModel.Painter(buffers, m, FULL_BRIGHT, argb), PusherTable.PARTS);
    }

    private static void chip(Frame f, int kind, double x, double y, double z, double yaw, double tip) {
        PoseStack m = f.m();
        m.pushPose();
        m.translate(x, y, z);
        if (yaw != 0) m.rotate(Axis.YP.rotation((float) yaw));
        if (tip != 0) m.rotate(Axis.XP.rotation((float) tip));
        float s = PusherSim.R / RouletteRenderer.CR * 0.965f;
        m.scale(s, PusherSim.T / RouletteRenderer.CT, s);
        CHIP[kind].draw(f.buffers(), m, LIT);
        m.popPose();
    }

    @Override
    void draw(PusherBlockEntity be, Frame f) {
        f.buffers().mesh(STATIC.get(), f.m(), f.light());
        f.buffers().mesh(INSIDE.get(), f.m(), LIT);
        long now = (long) Math.floor(f.time());
        double partial = f.time() - now, plate = PusherSim.face(f.time() - 1);
        PoseStack m = f.m();
        m.pushPose();
        m.translate(0, 0, plate);
        PLATE.draw(f.buffers(), m, LIT);
        m.popPose();
        if (f.dist() < 40) {
            be.run(now);
            drawChips(be, f, partial, plate);
        }
        if (f.dist() < 24) drawSpout(be, f);
        if (f.dist() < 32) drawSign(be, f);
        glass(f);
    }

    private static void drawChips(PusherBlockEntity be, Frame f, double partial, double plate) {
        PusherSim s = be.sim;
        for (int i = 0; i < s.n; i++) {
            double base = s.on[i] == PusherSim.SHELF ? PusherTable.SHELF_Y : PusherTable.FLOOR_Y;
            chip(f, s.kind[i], s.drawX(i, partial), base + 0.001 + s.y[i], s.drawZ(i, partial, plate), s.spin[i] * Math.PI / 8, 0);
        }
        for (int i = 0; i < s.queued; i++) {
            double u = 1 - (s.dropAt[i] + 1 - f.time()) / PusherSim.DROP_TICKS;
            if (u < 0) continue;
            chip(f, s.dropKind[i], s.dropX[i], Mth.lerp(Math.min(1, u * u), PusherTable.SPOUT_Y, PusherTable.SHELF_Y + 0.03), PusherSim.CHUTE, 0, (1 - Math.min(1, u)) * 1.4);
        }
        for (PusherBlockEntity.Fall o : be.falls) {
            double e = f.time() - o.tick();
            if (e < 0) continue;
            double y = PusherTable.FLOOR_Y + o.y() - 0.007 * e * e;
            if (y > 0.945) {
                if (o.won()) chip(f, o.kind(), o.x(), y, o.z() + 0.010 * e, 0, e * 0.22);
                else chip(f, o.kind(), o.x() + Math.signum(o.x()) * 0.006 * e, y, o.z(), 0, 0);
            } else if (o.won() && e > 5) {
                // 아래 받침으로 굴러 나온다
                double u = Math.min(1, (e - 5) / 5);
                chip(f, o.kind(), Mth.clamp(o.x(), -PusherTable.TRAY + 0.05, PusherTable.TRAY - 0.05), Mth.lerp(u * u, PusherTable.TRAY_Y1 - 0.06, PusherTable.TRAY_Y0), PusherTable.FRONT + 0.028, 0, (1 - u) * 1.2);
            }
        }
    }

    /** 투입구: 내가 넣을 차례면 조준한 곳으로, 아니면 마지막에 떨어진 곳으로 미끄러진다. */
    private static void drawSpout(PusherBlockEntity be, Frame f) {
        Minecraft mc = Minecraft.getInstance();
        TableHover<PusherBlockEntity> h = TableHover.of(Casino.PUSHER);
        boolean aiming = h != null && h.be() == be && PusherTable.zone(h.at().x, h.at().y, h.at().z) == PusherTable.INSERT && mc.player != null && !be.busy(mc.player.getUUID(), (long) f.time());
        double want = be.spoutX;
        if (aiming) {
            Vec3 eye = be.local(mc.player.getEyePosition());
            want = PusherTable.aim(eye.x, eye.z, h.at().x, h.at().z);
        } else if (be.sim.queued > 0) want = be.sim.dropX[be.sim.queued - 1];
        be.spoutX += (want - be.spoutX) * (1 - Math.exp(-Mth.clamp(f.time() - be.spoutAt, 0, 10) * 0.7));
        be.spoutAt = f.time();
        double x = be.spoutX, y = PusherTable.SPOUT_Y, z = PusherSim.CHUTE;
        VertexConsumer vc = f.solid();
        PoseStack m = f.m();
        BlackjackRenderer.box(vc, m, x - 0.03, y + 0.05, z - 0.03, x + 0.03, y + 0.235, z + 0.03, CasinoStyle.LEATHER_HI, LIT);
        BlackjackRenderer.box(vc, m, x - 0.062, y + 0.018, z - 0.016, x + 0.062, y + 0.07, z + 0.016, CasinoStyle.GOLD, LIT);
        BlackjackRenderer.box(vc, m, x - 0.05, y + 0.012, z - 0.01, x + 0.05, y + 0.018, z + 0.01, 0xFF241A12, LIT);
        if (aiming) {
            int a = (int) (70 + 25 * Math.sin(f.time() / 4));
            BlackjackRenderer.box(f.buffers().getBuffer(RenderTypes.entityTranslucentEmissive(WHITE)), m, x - 0.003, PusherTable.SHELF_Y + 0.05, z - 0.003, x + 0.003, y + 0.01, z + 0.003, a << 24 | 0xFFE9A8, FULL_BRIGHT);
        }
    }

    private void drawSign(PusherBlockEntity be, Frame f) {
        double z = PusherTable.FRONT - 0.058;
        upright(f, Component.translatable("casino.newyearcountdown.name.pusher").withStyle(ChatFormatting.BOLD), 0, 2.55, z, 0.0135f, GOLD, 0, 0.74);
        VertexConsumer vc = f.solid();
        boolean win = !be.falls.isEmpty();
        for (int i = 0; i < 9; i++) {
            boolean on = win ? (int) (f.time() / 2) % 2 == i % 2 : Math.floorMod(i - (int) (f.time() / 6), 3) == 0;
            double x = -0.38 + i * 0.095;
            for (double y : new double[]{2.352, 2.632}) BlackjackRenderer.box(vc, f.m(), x - 0.012, y - 0.012, z - 0.004, x + 0.012, y + 0.012, z + 0.008, on ? BULB_ON : BULB_OFF, on ? FULL_BRIGHT : f.light());
        }
        double lz = PusherTable.FRONT, y0 = PusherTable.LED_Y0, y1 = PusherTable.LED_Y1;
        if (be.user == null || f.time() - be.lastAt > PusherBlockEntity.LEAVE_TICKS) {
            upright(f, Component.translatable("casino.newyearcountdown.pusher.led.idle", CasinoChips.format(PusherBlockEntity.COST)), 0, (y0 + y1) / 2 + 0.036, lz, 0.009f, GOLD, 0, 0.74);
            return;
        }
        for (int k = 0; k < 2; k++) {
            double x = k == 0 ? -0.2 : 0.2;
            upright(f, Component.translatable("casino.newyearcountdown.pusher.led." + (k == 0 ? "in" : "won")), x, y1 - 0.012, lz, 0.0062f, 0xFF9FB0C2, 0, 0.36);
            upright(f, Component.literal(CasinoChips.format(k == 0 ? be.in : be.won)), x, y1 - 0.078, lz, 0.0105f, k == 0 ? 0xFFFFFFFF : be.won > be.in ? 0xFFFFD54F : 0xFFFFE9A8, 0, 0.36);
        }
    }

    /** 유리 세 면: 거의 투명하고 앞면에 비스듬한 빛 자국 둘. */
    private static void glass(Frame f) {
        VertexConsumer vc = f.buffers().getBuffer(RenderTypes.entityTranslucentEmissive(WHITE));
        PoseStack.Pose e = f.m().last();
        float w = (float) PusherTable.HW - 0.005f, y0 = (float) PusherTable.GLASS_Y0, y1 = (float) PusherTable.GLASS_Y1, z = (float) PusherTable.GLASS_Z - 0.004f, b = (float) PusherTable.BACK + 0.06f;
        quad(vc, e, -w, y0, z, w, y0, z, w, y1, z, -w, y1, z, 0x0CD6ECFF);
        for (int k = 0; k < 2; k++) {
            float x = -0.30f + k * 0.13f, t = k == 0 ? 0.07f : 0.025f;
            quad(vc, e, x, y0, z + 0.001f, x + t, y0, z + 0.001f, x + t + 0.26f, y1, z + 0.001f, x + 0.26f, y1, z + 0.001f, 0x14FFFFFF);
        }
        for (int s = -1; s <= 1; s += 2) quad(vc, e, s * w, 1.155f, b, s * w, 1.155f, z, s * w, y1, z, s * w, y1, b, 0x14D6ECFF);
    }

    static void quad(VertexConsumer vc, PoseStack.Pose e, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3, int argb) {
        float[] v = {x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3};
        for (int i = 0; i < 12; i += 3) vc.addVertex(e, v[i], v[i + 1], v[i + 2]).setColor(argb).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(e, 0, 1, 0);
    }
}
