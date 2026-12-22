package dev.newyear.countdown.client;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.RouletteTable;
import dev.newyear.countdown.casino.SlotBlockEntity;
import dev.newyear.countdown.casino.SlotCabinet;
import dev.newyear.countdown.casino.SlotRules;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 슬롯머신 렌더러: 캐비닛(SlotCabinet.PARTS), 릴 셋(무늬 그림을 원통 면에 붙여 서버가 보낸 출발·멈춤 칸 사이를 돌린다),
 * 당첨 줄 빛, 받침대 버튼 글자와 조준 빛, 전광판(판돈·당첨), 잭팟 간판(잭팟 금액·전구), 레버.
 */
public class SlotRenderer implements BlockEntityRenderer<SlotBlockEntity, BeState<SlotBlockEntity>> {
    static final Identifier WHITE = JjanTableRenderer.WHITE;
    static final Identifier SYMBOLS = ModReg.id("textures/entity/casino/slot_symbols.png");
    private static final int FULL_BRIGHT = 0xF000F0;
    private static final int BULB_ON = 0xFFFFE6A0, BULB_OFF = 0xFF8A7A5A, GOLD_TEXT = 0xFFE8C46A, LED_DIM = 0xFF8D7A52;
    private static final int KNOB = 0xFFC8323C, KNOB_HI = 0xFFF07A80, ARM = 0xFFE8C46A, ARM_DARK = 0xFFB8913A;
    /** 당첨 줄 빛 색 (줄 번호 순서): 가운데 금, 위 하늘, 아래 초록, 대각선 분홍·주황. */
    private static final int[] LINE_COLOR = {0xFFE8C46A, 0xFF8FD3FF, 0xFF8BE39A, 0xFFFF9EC7, 0xFFFFB067};
    /** 정산 뒤 당첨 줄을 보여 주는 시간 (틱). */
    private static final int SHOW_TICKS = 200;

    /** 움직이지 않는 부분 (처음 그릴 때 한 번 만든다). */
    private static final Supplier<GeoBuffers.Mesh> STATIC = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(SlotRenderer::drawStatic));

    private final Font font;

    public SlotRenderer(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.font();
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 64;
    }

    @Override
    public BeState<SlotBlockEntity> createRenderState() {
        return new BeState<>();
    }

    @Override
    public void extractRenderState(SlotBlockEntity be, BeState<SlotBlockEntity> state, float partialTicks, Vec3 camera,
                                   ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(be, state, partialTicks, camera, breakProgress);
        state.be = be;
        state.partialTicks = partialTicks;
    }

    @Override
    public void submit(BeState<SlotBlockEntity> state, PoseStack m, SubmitNodeCollector collector, CameraRenderState camera) {
        SlotBlockEntity be = state.be;
        Level world = be == null ? null : be.getLevel();
        if (world == null) return;
        GeoBuffers buffers = new GeoBuffers();
        double time = world.getGameTime() + state.partialTicks;
        int light = LightCoordsUtil.getLightCoords(world, be.getBlockPos().above());
        float yaw = be.facing().toYRot();
        double dist = camera.pos.distanceTo(Vec3.atCenterOf(be.getBlockPos()));
        CasinoHud.seen(be.getBlockPos(), dist);
        dist = GeoBuffers.lod(dist);
        if (!GeoBuffers.inView(camera, be.getBlockPos())) return;

        m.pushPose();
        m.translate(0.5, 0, 0.5);
        m.rotate(Axis.YP.rotationDegrees(-yaw));
        buffers.mesh(STATIC.get(), m, light);
        m.pushPose();
        m.translate(SlotCabinet.LEVER_X, SlotCabinet.LEVER_Y, SlotCabinet.LEVER_Z);
        m.rotate(Axis.XP.rotation((float) leverAngle(be, time)));
        LEVER.draw(buffers, m, light);
        m.popPose();
        drawReels(buffers, m, be, time);
        drawBulbs(buffers, m, be, time, light);
        if (dist < 40) {
            drawLines(buffers, m, be, time);
            drawButtons(buffers, m, be, time);
        }
        if (dist < 28) {
            drawLed(buffers, m, be, time);
            drawSign(buffers, m, be, time);
        }
        m.popPose();
        buffers.flush(collector);
    }

    // ------------------------------------------------------------------ 움직이지 않는 부분

    static void drawStatic(BellModel.Painter p) {
        for (RouletteTable.Part part : SlotCabinet.PARTS) {
            p.setTranslucent(part.translucent());
            p.use(RouletteRenderer.tex(part.texture()), part.color());
            p.box(part.x0(), part.y0(), part.z0(), part.x1(), part.y1(), part.z1());
        }
        p.setTranslucent(false);
    }

    /** 설치 홀로그램: 캐비닛 조각 전부와 쉬고 있는 레버. */
    public static void drawGhost(GeoBuffers buffers, PoseStack m, int argb) {
        drawStatic(new BellModel.Painter(buffers, m, FULL_BRIGHT, argb));
        drawLever(buffers.getBuffer(RenderTypes.entityTranslucent(WHITE)), m, FULL_BRIGHT, SlotCabinet.LEVER_REST, argb);
    }

    private static void box(VertexConsumer vc, PoseStack m, double x0, double y0, double z0, double x1, double y1, double z1, int argb, int light) {
        JjanGlassMesh.box(vc, m.last(), (float) x0, (float) y0, (float) z0, (float) x1, (float) y1, (float) z1, argb, light);
    }

    // ------------------------------------------------------------------ 릴

    /**
     * 릴 셋: 릴마다 지금 자리(칸 단위 소수)를 중심으로 위아래 두 칸씩, 원통 둘레의 면 다섯 장에 무늬를 붙인다.
     * 면은 앞에서 멀어질수록 조금 어둡게 칠해 둥글게 보이고, 위아래 끝은 창틀이 가린다.
     * 법선은 모두 위로 둔다: 면 방향대로 두면 위에서 오는 기본 조명 때문에 아랫줄만 껌껌해진다 (세 줄이 다 당첨 줄이라 똑같이 잘 보여야 한다).
     */
    private static void drawReels(GeoBuffers buffers, PoseStack m, SlotBlockEntity be, double time) {
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(SYMBOLS));
        PoseStack.Pose e = m.last();
        double r = SlotCabinet.R_REEL, step = SlotCabinet.STEP;
        float vCell = 1f / SlotRules.SYMBOLS;
        for (int reel = 0; reel < SlotRules.REELS; reel++) {
            double pos = be.reelPos(reel, time);
            double base = Math.floor(pos), frac = pos - base;
            int n = SlotRules.stops(reel);
            float x0 = (float) (SlotCabinet.REEL_X[reel] - SlotCabinet.REEL_HW), x1 = (float) (SlotCabinet.REEL_X[reel] + SlotCabinet.REEL_HW);
            for (int j = -2; j <= 2; j++) {
                double theta = (j - frac) * step;
                if (Math.abs(theta) > Math.toRadians(100)) continue;
                int sym = SlotRules.STRIP[reel][Math.floorMod((int) base + j, n)];
                double a0 = theta - step / 2, a1 = theta + step / 2;
                float yb = (float) (SlotCabinet.AXIS_Y + r * Math.sin(a0)), zb = (float) (SlotCabinet.AXIS_Z + r * Math.cos(a0));
                float yt = (float) (SlotCabinet.AXIS_Y + r * Math.sin(a1)), zt = (float) (SlotCabinet.AXIS_Z + r * Math.cos(a1));
                double shade = 0.72 + 0.28 * Math.pow(Math.max(0, Math.cos(theta)), 1.4);
                int c = (int) (255 * shade);
                int argb = 0xFF000000 | c << 16 | c << 8 | c;
                float v0 = sym * vCell, v1 = v0 + vCell;
                vc.addVertex(e, x0, yb, zb).setColor(argb).setUv(0, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(e, 0, 1, 0);
                vc.addVertex(e, x1, yb, zb).setColor(argb).setUv(1, v1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(e, 0, 1, 0);
                vc.addVertex(e, x1, yt, zt).setColor(argb).setUv(1, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(e, 0, 1, 0);
                vc.addVertex(e, x0, yt, zt).setColor(argb).setUv(0, v0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(e, 0, 1, 0);
            }
        }
    }

    /** 줄 row(0 위, 1 가운데, 2 아래)의 무늬 가운데 높이. */
    static double rowY(int row) {
        return SlotCabinet.AXIS_Y + SlotCabinet.R_REEL * Math.sin((1 - row) * SlotCabinet.STEP);
    }

    /** 무늬가 보이는 앞면 깊이 (줄 높이에서 원통 앞). */
    static double rowZ(int row) {
        return SlotCabinet.AXIS_Z + SlotCabinet.R_REEL * Math.cos((1 - row) * SlotCabinet.STEP);
    }

    /** 정산 뒤 당첨 줄: 줄마다 색 띠가 무늬 가운데를 잇고, 당첨 칸에 금 테가 깜빡인다. 잭팟 줄은 더 밝게. */
    private static void drawLines(GeoBuffers buffers, PoseStack m, SlotBlockEntity be, double time) {
        if (be.phase != SlotBlockEntity.IDLE || be.lastWin <= 0 || time - be.settledAt > SHOW_TICKS || time < be.settledAt) return;
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        double since = time - be.settledAt;
        float pulse = (float) (0.55 + 0.45 * Math.sin(since * 0.35));
        double z = SlotCabinet.FRONT - 0.008;
        for (int k = 0; k < SlotRules.LINES.length; k++) {
            if (be.lineMult[k] <= 0) continue;
            int[] line = SlotRules.LINES[k];
            boolean jack = k == be.jackpotLine;
            int color = jack ? 0xFFFFF2B0 : LINE_COLOR[k];
            int a = (int) ((jack ? 200 : 150) * pulse) + 40;
            int argb = (a << 24) | (color & 0xFFFFFF);
            // 몇 칸이 맞았는지: 셋 다 같으면 3, 열매 둘이면 2
            int a0 = SlotRules.symbol(0, be.stops[0], line[0]), b0 = SlotRules.symbol(1, be.stops[1], line[1]);
            int cells = be.lineMult[k] == SlotRules.BERRY2 && a0 == SlotRules.BERRY && b0 == SlotRules.BERRY
                    && SlotRules.symbol(2, be.stops[2], line[2]) != SlotRules.BERRY ? 2 : 3;
            double[] xs = {-SlotCabinet.WIN_X, SlotCabinet.REEL_X[0], SlotCabinet.REEL_X[1], SlotCabinet.REEL_X[2], SlotCabinet.WIN_X};
            double[] ys = {rowY(line[0]), rowY(line[0]), rowY(line[1]), rowY(line[2]), rowY(line[2])};
            for (int i = 0; i < 4; i++) segment(vc, m, xs[i], ys[i], xs[i + 1], ys[i + 1], z, 0.009, argb);
            for (int r = 0; r < cells; r++) {
                double cx = SlotCabinet.REEL_X[r], cy = rowY(line[r]), hw = SlotCabinet.REEL_HW - 0.004, hh = SlotCabinet.CELL_H / 2 - 0.006;
                int frame = ((int) (a * 1.1) << 24) | 0xFFD54F;
                segment(vc, m, cx - hw, cy - hh, cx + hw, cy - hh, z, 0.006, frame);
                segment(vc, m, cx - hw, cy + hh, cx + hw, cy + hh, z, 0.006, frame);
                segment(vc, m, cx - hw, cy - hh, cx - hw, cy + hh, z, 0.006, frame);
                segment(vc, m, cx + hw, cy - hh, cx + hw, cy + hh, z, 0.006, frame);
            }
        }
    }

    /** 앞을 보는 굵기 w 의 선 하나 (평면 z). */
    private static void segment(VertexConsumer vc, PoseStack m, double xa, double ya, double xb, double yb, double z, double w, int argb) {
        double dx = xb - xa, dy = yb - ya, len = Math.sqrt(dx * dx + dy * dy);
        if (len < 1e-6) return;
        double nx = -dy / len * w / 2, ny = dx / len * w / 2;
        PoseStack.Pose e = m.last();
        float zz = (float) z;
        vc.addVertex(e, (float) (xa - nx), (float) (ya - ny), zz).setColor(argb).setUv(0, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(e, 0, 0, 1);
        vc.addVertex(e, (float) (xb - nx), (float) (yb - ny), zz).setColor(argb).setUv(1, 0).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(e, 0, 0, 1);
        vc.addVertex(e, (float) (xb + nx), (float) (yb + ny), zz).setColor(argb).setUv(1, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(e, 0, 0, 1);
        vc.addVertex(e, (float) (xa + nx), (float) (ya + ny), zz).setColor(argb).setUv(0, 1).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(e, 0, 0, 1);
    }

    // ------------------------------------------------------------------ 버튼·전광판·간판

    /** 버튼 윗면 글자 (−, +, SPIN) 와 조준한 버튼의 빛. 돌고 있으면 SPIN 은 어둡게. */
    private void drawButtons(GeoBuffers buffers, PoseStack m, SlotBlockEntity be, double time) {
        SlotClient.Hover h = SlotClient.hover();
        boolean mine = h != null && h.pos().equals(be.getBlockPos());
        VertexConsumer glow = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        float pulse = (float) (0.5 + 0.5 * Math.sin(time / 3.0));
        boolean busy = be.phase == SlotBlockEntity.SPINNING;
        String[] labels = {"−", "+", "SPIN"};
        for (int k = 0; k < SlotCabinet.BTN.length; k++) {
            double x0 = SlotCabinet.BTN[k][0], x1 = SlotCabinet.BTN[k][1];
            double y = SlotCabinet.DECK_Y + SlotCabinet.BTN_H;
            boolean hot = mine && h.zone() == SlotClient.BUTTON0 + k;
            boolean dim = busy || (k == SlotCabinet.MINUS && be.betLevel == 0) || (k == SlotCabinet.PLUS && be.betLevel == SlotRules.LINE_BETS.length - 1);
            if (hot && !dim) {
                int a = (int) (80 + 90 * pulse);
                box(glow, m, x0 - 0.008, y + 0.0004, SlotCabinet.BTN_Z0 - 0.008, x1 + 0.008, y + 0.002, SlotCabinet.BTN_Z1 + 0.008, (a << 24) | 0xFFE9A8, FULL_BRIGHT);
            }
            Component t = Component.literal(labels[k]);
            float scale = k == SlotCabinet.SPIN ? 0.0072f : 0.0095f;
            m.pushPose();
            m.translate((x0 + x1) / 2, y + 0.0015, (SlotCabinet.BTN_Z0 + SlotCabinet.BTN_Z1) / 2 - 4 * scale);
            m.rotate(Axis.XP.rotationDegrees(90));
            m.scale(scale, scale, scale);
            buffers.text(m, t, -GeoBuffers.width(font, t) / 2f, 0, dim ? 0xFF9AA0A8 : 0xFFFFF4D6, false, 0, FULL_BRIGHT);
            m.popPose();
        }
    }

    /** 전광판: 위 줄은 줄 베팅·판돈, 아래 줄은 도는 중이면 점 셋, 끝났으면 당첨 금액 (없으면 다음 판 안내). */
    private void drawLed(GeoBuffers buffers, PoseStack m, SlotBlockEntity be, double time) {
        double z = SlotCabinet.FRONT + 0.0115;
        int lb = be.phase == SlotBlockEntity.SPINNING ? be.lineBet : be.lineBetNow();
        Component top = Component.translatable("casino.newyearcountdown.slot.led.bet", CasinoChips.format(lb), SlotRules.LINES.length,
                CasinoChips.format(SlotRules.totalBet(lb)));
        double cy = (SlotCabinet.LED_Y0 + SlotCabinet.LED_Y1) / 2;
        text(buffers, m, top, 0, cy + 0.058, z, fit(top, 0.0042f, SlotCabinet.LED_X * 2 - 0.04), LED_DIM);
        Component bottom;
        int color;
        if (be.phase == SlotBlockEntity.SPINNING) {
            int dots = 1 + (int) ((time / 5) % 3);
            bottom = Component.literal("● ".repeat(dots).trim());
            color = 0xFFFFE9A8;
        } else if (be.player == null) {
            bottom = Component.translatable("casino.newyearcountdown.slot.led.ready");
            color = 0xFFFFE9A8;
        } else if (be.lastWin > 0) {
            boolean flash = time - be.settledAt < SHOW_TICKS && ((int) ((time - be.settledAt) / 6)) % 2 == 0;
            bottom = Component.translatable("casino.newyearcountdown.slot.led.win", CasinoChips.format(be.lastWin));
            color = flash ? 0xFFFFFFFF : 0xFFFFD54F;
        } else {
            bottom = Component.translatable("casino.newyearcountdown.slot.led.again");
            color = LED_DIM;
        }
        text(buffers, m, bottom, 0, cy + 0.006, z, fit(bottom, 0.0075f, SlotCabinet.LED_X * 2 - 0.04), color);
    }

    /** 잭팟 간판: 위에 JACKPOT, 아래에 지금 쌓인 금액 (잭팟이 막 터졌으면 터진 금액이 깜빡인다). */
    private void drawSign(GeoBuffers buffers, PoseStack m, SlotBlockEntity be, double time) {
        double z = SlotCabinet.SIGN_Z + 0.0085;
        double cy = (SlotCabinet.SCREEN_Y0 + SlotCabinet.SCREEN_Y1) / 2;
        Component title = Component.literal("JACKPOT");
        text(buffers, m, title, 0, cy + 0.106, z, 0.0078f, GOLD_TEXT);
        boolean hit = be.jackpotLine >= 0 && be.phase == SlotBlockEntity.IDLE && time - be.settledAt < SHOW_TICKS * 2;
        long shown = hit ? be.lastJackpot : be.jackpotShown;
        Component amount = Component.literal(CasinoChips.format(shown));
        int color = hit ? (((int) ((time - be.settledAt) / 4)) % 2 == 0 ? 0xFFFFFFFF : 0xFFFF6B6B) : 0xFFFFE9A8;
        text(buffers, m, amount, 0, cy + 0.032, z, fit(amount, 0.011f, SlotCabinet.SCREEN_X * 2 - 0.05), color);
        Component chip = Component.translatable("casino.newyearcountdown.slot.sign.unit");
        text(buffers, m, chip, 0, cy - 0.064, z, 0.0042f, LED_DIM);
    }

    private float fit(Component t, float scale, double maxWidth) {
        float w = GeoBuffers.width(font, t) * scale;
        return w > maxWidth ? (float) (scale * maxWidth / w) : scale;
    }

    /** 앞(+Z)을 보는 판 위의 가운데 맞춘 글자. (x, y) 는 글자 가운데 위. */
    private void text(GeoBuffers buffers, PoseStack m, Component t, double x, double y, double z, float scale, int color) {
        m.pushPose();
        m.translate(x, y, z);
        m.scale(scale, -scale, scale);
        buffers.text(m, t, -GeoBuffers.width(font, t) / 2f, 0, color, false, 0, FULL_BRIGHT);
        m.popPose();
    }

    /** 간판 둘레 전구: 쉴 때는 천천히 흐르고, 돌 때는 빠르게 쫓아가고, 당첨되면 다 같이 깜빡인다. */
    private static void drawBulbs(GeoBuffers buffers, PoseStack m, SlotBlockEntity be, double time, int light) {
        VertexConsumer vc = buffers.getBuffer(RenderTypes.entityCutout(WHITE));
        VertexConsumer glow = buffers.getBuffer(RenderTypes.entityTranslucent(WHITE));
        List<double[]> spots = SlotCabinet.bulbSpots();
        int n = spots.size();
        double since = time - be.settledAt;
        boolean win = be.phase == SlotBlockEntity.IDLE && be.lastWin > 0 && since >= 0 && since < SHOW_TICKS;
        boolean jack = win && be.jackpotLine >= 0;
        double z = SlotCabinet.SIGN_Z + 0.01;
        for (int i = 0; i < n; i++) {
            boolean on;
            int color = BULB_ON;
            if (be.phase == SlotBlockEntity.SPINNING) on = Math.floorMod(i - (int) (time / 1.5), 4) == 0;
            else if (win) {
                on = ((int) (since / 4)) % 2 == 0;
                if (jack && i % 2 == 0) color = 0xFFFF8A80;
            } else on = Math.floorMod(i - (int) (time / 6), 6) < 3;
            double[] p = spots.get(i);
            double s = 0.016;
            box(vc, m, p[0] - s, p[1] - s, z, p[0] + s, p[1] + s, z + 0.012, on ? color : BULB_OFF, on ? FULL_BRIGHT : light);
            if (on) box(glow, m, p[0] - s * 1.7, p[1] - s * 1.7, z + 0.012, p[0] + s * 1.7, p[1] + s * 1.7, z + 0.0125, 0x50000000 | (color & 0xFFFFFF), FULL_BRIGHT);
        }
    }

    // ------------------------------------------------------------------ 레버

    /** 레버 팔 각도: 당기면 4틱 만에 끝까지, 2틱 머문 뒤 용수철처럼 튕겨 돌아온다. 돌릴 수 없는 당김은 조금만 덜컥. */
    static double leverAngle(SlotBlockEntity be, double time) {
        double t = time - be.leverAt;
        double rest = SlotCabinet.LEVER_REST, swing = SlotCabinet.LEVER_PULL - rest;
        if (t < 0 || t > SlotBlockEntity.LEVER_TICKS + 6) return rest;
        double full = be.leverOk ? 1.0 : 0.22;
        double down = be.leverOk ? 4.0 : 2.0, hold = be.leverOk ? 2.0 : 0.0;
        double k;
        if (t < down) {
            double u = t / down;
            k = 1 - (1 - u) * (1 - u);
        } else if (t < down + hold) {
            k = 1;
        } else {
            double u = Math.min(1, (t - down - hold) / (SlotBlockEntity.LEVER_TICKS + 6 - down - hold));
            k = Math.exp(-4.2 * u) * Math.cos(u * Math.PI * 1.35) * (1 - u);
        }
        return rest + swing * full * k;
    }

    /** 레버: 옆 받침의 축에서 뻗은 금 팔과 붉은 손잡이 공 (돌림판 레버와 같은 모양). angle 만큼 앞으로 눕는다. */
    static void drawLever(VertexConsumer vc, PoseStack m, int light, double angle, int ghost) {
        m.pushPose();
        m.translate(SlotCabinet.LEVER_X, SlotCabinet.LEVER_Y, SlotCabinet.LEVER_Z);
        m.rotate(Axis.XP.rotation((float) angle));
        lever(vc, m, light, ghost);
        m.popPose();
    }

    private static final GeoBuffers.Part LEVER = new GeoBuffers.Part(p -> lever(p.providers.cutout(WHITE), p.m, p.light, 0));

    /** 축을 원점으로 한 레버의 모양. */
    private static void lever(VertexConsumer vc, PoseStack m, int light, int ghost) {
        double len = SlotCabinet.LEVER_LEN, k = SlotCabinet.LEVER_KNOB;
        int arm = ghost != 0 ? ghost : ARM, armDark = ghost != 0 ? ghost : ARM_DARK;
        int knob = ghost != 0 ? ghost : KNOB, knobHi = ghost != 0 ? ghost : KNOB_HI;
        box(vc, m, -0.03, -0.03, -0.03, 0.03, 0.045, 0.03, armDark, light);
        box(vc, m, -0.016, 0.045, -0.014, 0.016, len - k * 0.6, 0.014, arm, light);
        box(vc, m, -0.022, len - k * 0.95, -0.02, 0.022, len - k * 0.6, 0.02, armDark, light);
        box(vc, m, -k, len - k * 0.72, -k * 0.72, k, len + k * 0.72, k * 0.72, knob, light);
        box(vc, m, -k * 0.72, len - k, -k * 0.72, k * 0.72, len + k, k * 0.72, knob, light);
        box(vc, m, -k * 0.72, len - k * 0.72, -k, k * 0.72, len + k * 0.72, k, knob, light);
        box(vc, m, -k * 0.3, len + k * 0.3, k * 0.55, k * 0.15, len + k * 0.75, k * 0.76, knobHi, light);
    }
}
