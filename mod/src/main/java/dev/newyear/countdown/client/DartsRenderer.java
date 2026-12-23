package dev.newyear.countdown.client;

import com.google.common.base.Suppliers;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoChips;
import dev.newyear.countdown.casino.DartsBlockEntity;
import dev.newyear.countdown.casino.DartsRules;
import dev.newyear.countdown.casino.DartsTable;
import dev.newyear.countdown.casino.MatchTableEntity;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** 다트 렌더러: 캐비닛과 다트판, 꽂힌 다트와 날아가는 다트, 손에 쥔 다트, 화면과 단추, 던지는 선. */
public class DartsRenderer extends CasinoTableRenderer<DartsBlockEntity> {
    private static final Identifier BOARD = ModReg.id("textures/entity/casino/dart_board.png");
    private static final Supplier<GeoBuffers.Mesh> STATIC = Suppliers.memoize(() -> GeoBuffers.Mesh.bake(p -> parts(p, DartsTable.PARTS)));
    /** 다트의 깃: 세 발의 색이 다르다. */
    private static final int[] FLIGHT = {0xFFD7263A, 0xFF2F7FD0, 0xFFF2B820};
    private static final GeoBuffers.Mesh[] DART = new GeoBuffers.Mesh[3];
    private static final int GOLD = 0xFFE8C46A, LIT = 0xE000E0;
    private static final String K = "casino.newyearcountdown.darts.", M = "casino.newyearcountdown.match.";
    /** 바늘 끝에서 깃 끝까지. */
    private static final double LEN = 0.215;

    public DartsRenderer(BlockEntityRendererProvider.Context ctx) {
        super(ctx);
    }

    public static void drawGhost(GeoBuffers buffers, PoseStack m, int argb) {
        parts(new BellModel.Painter(buffers, m, FULL_BRIGHT, argb), DartsTable.PARTS);
    }

    /** 다트 하나: 바늘 끝이 원점, 앞이 +z (깃은 -z 쪽). */
    static void dart(GeoBuffers b, PoseStack m, int light, int k) {
        int n = Math.floorMod(k, 3);
        if (DART[n] == null) DART[n] = GeoBuffers.Mesh.bake(p -> shape(p, FLIGHT[n]));
        b.mesh(DART[n], m, Math.max(light, 0xB000B0));
    }

    private static void shape(BellModel.Painter p, int color) {
        p.use(WHITE, 0xFFFFFFFF);
        VertexConsumer vc = p.buffer();
        double[][] seg = {{0, 0.034, 0.0020, 0xFFD5DCE4}, {0.034, 0.042, 0.0050, 0xFF8A949E}, {0.042, 0.094, 0.0072, 0xFFE8C46A}, {0.052, 0.058, 0.0078, 0xFF8E6F2E}, {0.066, 0.072, 0.0078, 0xFF8E6F2E},
                {0.080, 0.086, 0.0078, 0xFF8E6F2E}, {0.094, 0.150, 0.0034, 0xFF20242C}, {0.150, LEN, 0.0022, 0xFF20242C}};
        for (double[] s : seg) BlackjackRenderer.box(vc, p.m, -s[2], -s[2], -s[1], s[2], s[2], -s[0], (int) (long) s[3], p.light);
        // 깃 넉 장
        double[][] fin = {{0.148, 0.160, 0.014}, {0.160, 0.200, 0.026}, {0.200, LEN, 0.020}};
        for (double[] f : fin) {
            BlackjackRenderer.box(vc, p.m, -f[2], -0.0012, -f[1], f[2], 0.0012, -f[0], color, p.light);
            BlackjackRenderer.box(vc, p.m, -0.0012, -f[2], -f[1], 0.0012, f[2], -f[0], color, p.light);
        }
    }

    /** 바늘 끝이 at, 앞이 dir 인 다트. */
    private static void dart(Frame f, Vec3 at, Vec3 dir, int k, double roll) {
        PoseStack m = f.m();
        m.pushPose();
        m.translate(at.x, at.y, at.z);
        m.rotate(Axis.YP.rotation((float) Math.atan2(dir.x, dir.z)));
        m.rotate(Axis.XP.rotation((float) -Math.asin(Math.max(-1, Math.min(1, dir.y / dir.length())))));
        m.rotate(Axis.ZP.rotation((float) (0.78 + roll)));
        dart(f.buffers(), m, f.light(), k);
        m.popPose();
    }

    @Override
    void draw(DartsBlockEntity be, Frame f) {
        PoseStack m = f.m();
        f.buffers().mesh(STATIC.get(), m, f.light());
        float r = (float) DartsRules.FACE, y = (float) DartsTable.BOARD_Y, z = (float) DartsTable.BOARD_Z - 0.004f;
        VertexConsumer vc = f.buffers().getBuffer(RenderTypes.entityCutout(BOARD));
        float[][] q = {{-r, -r, 0, 1}, {r, -r, 1, 1}, {r, r, 1, 0}, {-r, r, 0, 0}};
        for (float[] v : q) vc.addVertex(m.last(), v[0], y + v[1], z).setColor(0xFFFFFFFF).setUv(v[2], v[3]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(LIT).setNormal(m.last(), 0, 0, 1);
        if (f.dist() > 32) return;
        darts(be, f);
        if (DartsClient.aimingAt(be)) reticle(be, f);
        line(be, f);
        screen(be, f);
        buttons(be, f);
    }

    // ------------------------------------------------------------------ 다트

    private void darts(DartsBlockEntity be, Frame f) {
        for (int i = 0; i < be.darts.size(); i++) {
            DartsBlockEntity.Dart d = be.darts.get(i);
            double age = f.time() - d.at(), shake = age < 0 ? 0 : 0.16 * Math.exp(-age / 3) * Math.sin(age * 2.6);
            dart(f, new Vec3(d.x(), DartsTable.BOARD_Y + d.y(), DartsTable.BOARD_Z - 0.022), new Vec3(-0.03 * Math.signum(d.x()), 0.10 + shake, -1), i, 0);
            if (age >= 0 && age < 28 && f.dist() < 14) {
                // 맞힌 점수가 떠오른다
                boolean big = d.points() >= 40;
                int a = (int) (255 * Math.min(1, (28 - age) / 8)), color = d.points() == 0 ? 0xB8C2CC : big ? 0xFFD54F : 0xFFFFFF;
                Component t = d.points() == 0 ? Component.translatable(K + "miss") : Component.empty().append(DartsClient.name(d.base(), d.mult())).append(d.mult() > 1 || d.base() == 25 ? " +" + d.points() : "");
                label(f, t.copy().withStyle(ChatFormatting.BOLD), d.x(), DartsTable.BOARD_Y + d.y() + 0.10 + age * 0.002, DartsTable.BOARD_Z + 0.26, big ? 0.0095f : 0.0070f, a << 24 | color);
            }
        }
        MatchTableEntity.Seat s = be.active();
        Minecraft mc = Minecraft.getInstance();
        Player p = s == null || mc.level == null ? null : mc.level.getPlayerByUUID(s.id);
        boolean first = p != null && p == mc.player && mc.options.getCameraType().isFirstPerson();
        if (be.phase == DartsBlockEntity.FLY) {
            double t = Math.max(0, Math.min(1, (f.time() - be.throwAt - 0.8) / (DartsBlockEntity.FLIGHT - 0.8)));
            Vec3 to = new Vec3(be.flyX, DartsTable.BOARD_Y + be.flyY, DartsTable.BOARD_Z - 0.022), from = p == null ? new Vec3(0, 1.5, DartsTable.LINE_Z)
                    : first ? be.local(mc.player.getEyePosition(MatchTables.partial()).add(0, -0.12, 0)).add(0.10, 0, -0.5) : be.local(DartPose.hands(be, p, f.time())[0]);
            Vec3 at = from.lerp(to, t), dir = to.subtract(from);
            double arc = 0.16;
            dart(f, at.add(0, arc * 4 * t * (1 - t), 0), new Vec3(dir.x, dir.y + arc * 4 * (1 - 2 * t), dir.z), be.darts.size(), t * 5);
        }
        if (p == null || first || !DartPose.ready(be, p)) return;
        Vec3[] h = DartPose.hands(be, p, f.time());
        Vec3 to = new Vec3(0, DartsTable.BOARD_Y, DartsTable.BOARD_Z);
        if (DartPose.loaded(be, f.time())) {
            Vec3 a = be.local(h[0]), d = to.subtract(a).normalize();
            dart(f, a.add(d.x * 0.09, d.y * 0.09 + 0.045, d.z * 0.09), d.add(0, 0.12, 0), be.darts.size(), 0);
        }
        for (int k = 0, n = DartPose.spare(be, f.time()); k < n; k++) {
            Vec3 a = be.local(h[1]);
            dart(f, a.add(0.02 * k, 0.11, -0.03 + 0.02 * k), new Vec3(0.12 * k, 1, -0.35), 2 - k, 0);
        }
    }

    /** 겨누는 고리: 다트가 이 안의 어딘가에 꽂힌다. */
    private void reticle(DartsBlockEntity be, Frame f) {
        double[] at = DartsClient.point(be);
        if (at == null) return;
        double t = DartsClient.heldFor(), r = DartsRules.spread(t);
        int color = t < DartsRules.SETTLE ? 0xFFFFFF : t < DartsRules.HOLD ? 0x7FF0A8 : 0xFF8A65;
        PoseStack m = f.m();
        m.pushPose();
        m.translate(at[0], DartsTable.BOARD_Y + at[1], DartsTable.BOARD_Z + 0.012);
        VertexConsumer vc = f.buffers().getBuffer(RenderTypes.entityTranslucentEmissive(WHITE));
        circle(vc, m, r + 0.0045, r - 0.0045, 0xC0101418);
        m.translate(0, 0, 0.002);
        circle(vc, m, r + 0.0025, r - 0.0025, 0xFF000000 | color);
        circle(vc, m, 0.0045, 0, 0xFF000000 | color);
        m.popPose();
    }

    private static void circle(VertexConsumer vc, PoseStack m, double out, double in, int color) {
        int n = 32;
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n, b = Math.PI * 2 * (i + 1) / n;
            float ax = (float) Math.cos(a), ay = (float) Math.sin(a), bx = (float) Math.cos(b), by = (float) Math.sin(b), o = (float) out, k = (float) Math.max(0, in);
            quad(vc, m.last(), ax * k, ay * k, 0, ax * o, ay * o, 0, bx * o, by * o, 0, bx * k, by * k, 0, color);
        }
    }

    /** 바닥의 던지는 선. 던질 차례인 내가 선을 넘어와 있으면 밝게 깜박인다. */
    private void line(DartsBlockEntity be, Frame f) {
        Minecraft mc = Minecraft.getInstance();
        boolean call = mc.player != null && be.phase == DartsBlockEntity.THROW && be.myTurn(mc.player.getUUID()) && !DartsTable.behindLine(be.local(mc.player.position()));
        float w = (float) DartsTable.LANE, z = (float) DartsTable.LINE_Z, y = 0.012f;
        int a = call ? (int) (190 + 60 * Math.sin(f.time() / 3)) : 150;
        VertexConsumer vc = f.glow();
        quad(vc, f.m().last(), -w, y, z - 0.025f, -w, y, z + 0.025f, w, y, z + 0.025f, w, y, z - 0.025f, a << 24 | (call ? 0xFFD54F : 0xE8C46A));
        if (!call) return;
        flat(f, Component.translatable(K + "here").withStyle(ChatFormatting.BOLD), 0, 0.016, z + 0.24, 0, 0.018f, 0xFFFFD54F, 1.6);
    }

    // ------------------------------------------------------------------ 화면과 단추

    private void screen(DartsBlockEntity be, Frame f) {
        double z = DartsTable.FRONT + 0.0235, top = DartsTable.SCREEN_Y1, l = -DartsTable.SCREEN_X + 0.03, r = DartsTable.SCREEN_X - 0.03;
        Component mode = Component.translatable(K + "mode." + be.mode);
        if (be.phase == MatchTableEntity.OPEN) {
            upright(f, Component.translatable("casino.newyearcountdown.name.darts").withStyle(ChatFormatting.BOLD), 0, top - 0.05, z, 0.017f, GOLD, 0, 0.8);
            if (be.seats.isEmpty()) {
                upright(f, Component.translatable(K + "idle"), 0, top - 0.24, z, 0.0080f, 0xFFFFFFFF, 0, 0.8);
                if (be.best[be.mode] > 0) upright(f, Component.translatable(K + "best." + be.mode, be.best[be.mode], be.bestName[be.mode]), 0, top - 0.42, z, 0.0068f, 0xFF9FB0C2, 0, 0.8);
            } else for (int i = 0; i < be.seats.size(); i++) upright(f, Component.literal(be.seats.get(i).name), i % 2 == 0 ? l : 0.02, top - 0.24 - i / 2 * 0.13, z, 0.0085f, 0xFFFFFFFF, -1, 0.38);
            return;
        }
        boolean over = be.phase == MatchTableEntity.OVER;
        upright(f, mode, l, top - 0.03, z, 0.0072f, GOLD, -1, 0.5);
        upright(f, over ? Component.translatable(K + "over") : Component.translatable(K + "round", be.round + 1, DartsRules.rounds(be.mode)), r, top - 0.03, z, 0.0072f, 0xFF9FB0C2, 1, 0.4);
        int n = be.seats.size();
        if (n == 1) {
            upright(f, Component.literal(be.seats.get(0).name), 0, top - 0.125, z, 0.0070f, 0xFFC9D2DA, 0, 0.8);
            upright(f, Component.literal(String.valueOf(be.scores[0])).withStyle(ChatFormatting.BOLD), 0, top - 0.195, z, 0.0265f, 0xFFFFFFFF, 0, 0.8);
        } else for (int i = 0; i < n; i++) {
            MatchTableEntity.Seat s = be.seats.get(i);
            boolean on = i == be.turn && !over;
            double h = n == 2 ? 0.125 : 0.078, y = top - 0.120 - i * h;
            float sc = n == 2 ? 0.0100f : 0.0066f;
            int color = s.out ? 0xFF55606C : over && s.won ? 0xFFFFD54F : on ? 0xFFFFE9A8 : 0xFFB8C2CC;
            if (on) BlackjackRenderer.box(f.solid(), f.m(), l - 0.02, y - sc * 9, z - 0.001, r + 0.02, y + sc * 1.5, z - 0.0004, 0xFF2B3A4C, FULL_BRIGHT);
            upright(f, Component.literal(s.name), l, y, z, sc, color, -1, 0.52);
            upright(f, Component.literal(String.valueOf(be.scores[i])).withStyle(ChatFormatting.BOLD), r, y, z, sc, color, 1, 0.3);
        }
        double y = DartsTable.SCREEN_Y0 + 0.105;
        if (over) {
            for (MatchTableEntity.Seat s : be.seats) if (s.won && n > 1) {
                upright(f, Component.translatable(M + "winner", s.name).withStyle(ChatFormatting.BOLD), 0, y, z, 0.0085f, 0xFFFFD54F, 0, 0.8);
                return;
            }
            if (be.best[be.mode] > 0) upright(f, Component.translatable(K + "best." + be.mode, be.best[be.mode], be.bestName[be.mode]), 0, y, z, 0.0070f, 0xFFFFE9A8, 0, 0.8);
            return;
        }
        if (be.phase == DartsBlockEntity.SHOW) {
            upright(f, (be.bust ? Component.translatable(K + "bust") : Component.translatable(K + "sum", be.turnPoints())).withStyle(ChatFormatting.BOLD), 0, y, z, 0.0090f, be.bust ? 0xFFFF8A65 : 0xFFFFD54F, 0, 0.8);
            return;
        }
        for (int i = 0; i < DartsRules.DARTS; i++) {
            double x = (i - 1) * 0.27;
            BlackjackRenderer.box(f.solid(), f.m(), x - 0.12, y - 0.085, z - 0.001, x + 0.12, y + 0.018, z - 0.0004, 0xFF1D2733, FULL_BRIGHT);
            if (i < be.darts.size()) upright(f, DartsClient.name(be.darts.get(i).base(), be.darts.get(i).mult()).copy().withStyle(ChatFormatting.BOLD), x, y, z, 0.0085f, 0xFFFFFFFF, 0, 0.22);
        }
    }

    private void buttons(DartsBlockEntity be, Frame f) {
        if (f.dist() > 16) return;
        Minecraft mc = Minecraft.getInstance();
        boolean playing = be.playing(), in = mc.player != null && be.seat(mc.player.getUUID()) != null;
        TableHover<DartsBlockEntity> h = TableHover.of(Casino.DARTS);
        int hot = h != null && h.be() == be ? DartsTable.zone(h.at().x, h.at().y, h.at().z) : 0;
        double z = DartsTable.PANEL_Z - 0.008;
        for (int b = 1; b < DartsTable.BUTTON.length; b++) {
            double[] q = DartsTable.BUTTON[b], r = DartsTable.ROW[(int) q[0]];
            boolean money = b == DartsTable.MINUS || b == DartsTable.PLUS;
            boolean off = playing && b != DartsTable.TRAY && b != DartsTable.RULES && !(b == DartsTable.JOIN && in) || b == DartsTable.MINUS && be.stakeLevel == 0 || b == DartsTable.PLUS && be.stakeLevel == MatchTableEntity.STAKES.length - 1;
            Component t = switch (b) {
                case DartsTable.MINUS -> Component.literal("−");
                case DartsTable.PLUS -> Component.literal("+");
                case DartsTable.MODE -> Component.translatable(K + "mode." + be.mode);
                case DartsTable.JOIN -> Component.translatable(M + (playing && in ? "quit" : in ? "leave" : "join"));
                case DartsTable.START -> Component.translatable(M + "start");
                case DartsTable.TRAY -> Component.translatable(M + "chips");
                default -> Component.translatable(M + "rules");
            };
            int color = off ? 0xFF3A444F : switch (b) {
                case DartsTable.MODE -> 0xFF7A4FB0;
                case DartsTable.JOIN -> playing ? 0xFF8C3A3A : in ? 0xFF5F7488 : 0xFF2F7FB0;
                case DartsTable.START -> 0xFF3B9A57;
                case DartsTable.TRAY, DartsTable.RULES -> 0xFF46586C;
                default -> GOLD;
            };
            if (hot == b && !off) color = BlackjackRenderer.mix(color, 0xFFFFFFFF, 0.28);
            double up = hot == b ? 0.010 : 0.014;
            BlackjackRenderer.box(f.solid(), f.m(), q[1], r[0], z, q[2], r[1], z + up, color, off ? f.light() : LIT);
            if (!playing && b == (in ? DartsTable.START : DartsTable.JOIN)) {
                int a = (int) (95 + 35 * Math.sin(f.time() / 4.0));
                BlackjackRenderer.box(f.glow(), f.m(), q[1] - 0.007, r[0] - 0.007, z, q[2] + 0.007, r[1] + 0.007, z + 0.002, a << 24 | 0xFFE9A8, FULL_BRIGHT);
            }
            float s = money ? 0.0100f : 0.0085f;
            upright(f, t.copy().withStyle(ChatFormatting.BOLD), (q[1] + q[2]) / 2, (r[0] + r[1]) / 2 + 4 * s, z + up + 0.001, s, off ? 0xFF7F8C99 : money ? 0xFF2A1A10 : 0xFFFFFFFF, 0, q[2] - q[1] - 0.03);
        }
        Component stake = playing && be.pot() > 0 ? Component.translatable(M + "pot", CasinoChips.format(be.pot())) : be.stake() == 0 || playing ? Component.translatable(M + "free") : Component.translatable(M + "stake", CasinoChips.format(be.stake()));
        double y = (DartsTable.ROW[0][0] + DartsTable.ROW[0][1]) / 2;
        upright(f, stake.copy().withStyle(ChatFormatting.BOLD), -0.21, y + 0.026, z + 0.0055, 0.0065f, 0xFFFFE9A8, 0, 0.25);
    }
}
