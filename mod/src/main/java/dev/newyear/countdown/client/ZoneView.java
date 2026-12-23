package dev.newyear.countdown.client;

import dev.newyear.countdown.protect.Zone;
import dev.newyear.countdown.protect.ZoneFlag;
import dev.newyear.countdown.protect.ZoneTool;
import dev.newyear.countdown.protect.Zones;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.TextGizmo;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 구역이 어디까지인지 보여 주기. 구역은 흔히 세계 높이를 다 쓰고 수백 칸이라 상자 테두리로는 보이지 않는다. 그래서
 * 땅을 따라가는 선과 그 위의 낮은 빛 커튼, 모서리 기둥, 가까운 경계에 선 이름표로 그린다. 구역마다 색이 다르고 구역 창에서도 같은 색이다.
 */
final class ZoneView {
    private static final int[] COLORS = {0x4FD08A, 0x5AA9FF, 0xFF9D4D, 0xC58BFF, 0xFF7EB0, 0x46D6D0};
    private static final int GOLD = 0xF4CB3C, RANGE = 96, STEP = 8;
    static final int OK = 0xFF6FE39A, NO = 0xFFFF7A6E;

    private ZoneView() {}

    static int color(int index) {
        return COLORS[Math.floorMod(index, COLORS.length)];
    }

    private static int argb(int rgb, double alpha) {
        return (int) Math.round(255 * Math.clamp(alpha, 0, 1)) << 24 | rgb;
    }

    static AABB box(Zone z) {
        return new AABB(z.min().getX(), z.min().getY(), z.min().getZ(), z.max().getX() + 1, z.max().getY() + 1, z.max().getZ() + 1);
    }

    // ------------------------------------------------------------------ 월드

    /** tool: 구역 도구를 들었다. 아니면 편집 모드라 땅의 선만 그린다. */
    static void draw(Minecraft mc, boolean tool) {
        List<Zone> all = Zones.clientZones(Zones.dim(mc.level));
        Vec3 eye = mc.player.getEyePosition();
        for (int i = 0; i < all.size(); i++) border(mc, all.get(i), color(i), eye, tool);
        if (tool) selection(mc, eye);
    }

    private static void border(Minecraft mc, Zone z, int rgb, Vec3 eye, boolean tool) {
        AABB b = box(z);
        double best = RANGE;
        Vec3 label = null;
        for (int side = 0; side < 4; side++) {
            boolean alongX = side < 2;   // 북·남 변은 x 를 따라, 서·동 변은 z 를 따라
            double plane = switch (side) { case 0 -> b.minZ; case 1 -> b.maxZ; case 2 -> b.minX; default -> b.maxX; };
            double off = Math.abs((alongX ? eye.z : eye.x) - plane), at = alongX ? eye.x : eye.z;
            if (off > RANGE) continue;
            int from = (int) Math.max(alongX ? b.minX : b.minZ, Math.floor(at) - RANGE), to = (int) Math.min(alongX ? b.maxX : b.maxZ, Math.floor(at) + RANGE);
            if (from >= to) continue;
            side(mc, b, alongX, plane, from, to, rgb, eye, tool);
            double near = Math.clamp(at, from + 0.5, to - 0.5), d = Math.hypot(off, at - near);
            if (d < best) {
                double y = ground(mc, b, alongX, plane, Mth.floor(near));
                if (Double.isNaN(y)) continue;
                best = d;
                // 땅과 높이가 많이 다르면(공중·지하) 이름표도 눈높이로
                y = Math.abs(eye.y - y) > 12 ? Math.clamp(eye.y, b.minY, b.maxY) : y + 4;
                label = new Vec3(alongX ? near : plane, y, alongX ? plane : near);
            }
        }
        for (double x : new double[]{b.minX, b.maxX}) for (double zz : new double[]{b.minZ, b.maxZ}) {
            double d = Math.hypot(x - eye.x, zz - eye.z);
            if (d > RANGE) continue;
            double lo = Math.max(b.minY, eye.y - 48), hi = Math.min(b.maxY, eye.y + 48);
            if (lo < hi) line(new Vec3(x, lo, zz), new Vec3(x, hi, zz), rgb, 1 - 0.6 * d / RANGE);
        }
        // 높이를 정해 만든 구역은 천장과 바닥도 보여 준다
        if (tool && b.getYsize() < mc.level.getHeight() && b.distanceToSqr(eye) < RANGE * RANGE) Gizmos.cuboid(b.inflate(0.01), GizmoStyle.stroke(argb(rgb, 0.7), 2.5f));
        if (tool && label != null) Gizmos.billboardText(z.name(), label, TextGizmo.Style.forColorAndCentered(0xFFFFFFFF).withScale((float) Math.clamp(best * 0.07, 0.8, 4.5))).setAlwaysOnTop();
    }

    /** 경계선이 놓일 높이: 안쪽과 바깥쪽 땅 가운데 높은 쪽, 구역 높이 안에서. 청크가 없으면 NaN. */
    private static double ground(Minecraft mc, AABB b, boolean alongX, double plane, int i) {
        int p = (int) plane, x = alongX ? i : p, z = alongX ? p : i;
        if (!mc.level.hasChunk(x >> 4, z >> 4) || !mc.level.hasChunk((alongX ? x : x - 1) >> 4, (alongX ? z - 1 : z) >> 4)) return Double.NaN;
        int y = Math.max(mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, alongX ? x : x - 1, alongX ? z - 1 : z));
        return Math.clamp((double) y, b.minY, b.maxY);
    }

    private static void side(Minecraft mc, AABB b, boolean alongX, double plane, int from, int to, int rgb, Vec3 eye, boolean tool) {
        double last = Double.NaN;
        for (int i = from; i < to; ) {
            double y = ground(mc, b, alongX, plane, i);
            int start = i++;
            // 높이가 같은 칸은 한 줄로. 멀수록 옅어지게 여덟 칸마다 끊는다
            while (i < to && Math.floorMod(i, STEP) != 0 && ground(mc, b, alongX, plane, i) == y) i++;
            if (Double.isNaN(y)) {
                last = y;
                continue;
            }
            double mid = (start + i) / 2.0, d = Math.hypot((alongX ? eye.z : eye.x) - plane, (alongX ? eye.x : eye.z) - mid), fade = 1 - d / RANGE;
            if (fade > 0) {
                double ly = y + 0.06;
                Vec3 p = at(alongX, plane, start, ly), q = at(alongX, plane, i, ly);
                // 경계는 흔히 숲이나 건물 속이라 가려도 비쳐 보이게 그린다. 눈 위에서도 보이게 어두운 테두리를 먼저
                line(p, q, rgb, fade);
                if (!Double.isNaN(last) && last != y) line(at(alongX, plane, start, last + 0.06), p, rgb, fade);
                if (Math.floorMod(start, STEP) == 0) line(p, at(alongX, plane, start, Math.min(b.maxY, y + 3)), rgb, fade * 0.8);
                if (tool) through(alongX, plane, start, i, y, Math.min(b.maxY, y + 3), argb(rgb, 0.13 * fade));
                if (tool) {
                    double top = b.maxY;
                    for (int k = 0; k < 4; k++) curtain(alongX, plane, start, i, y + k * 0.75, Math.min(top, y + (k + 1) * 0.75), argb(rgb, fade * (0.42 - k * 0.1)));
                    // 날고 있거나 땅속이면 눈높이에도 띠를 두른다
                    if (Math.abs(eye.y - y) > 12) {
                        double h = Math.clamp(Math.floor(eye.y) - 1, b.minY, b.maxY);
                        curtain(alongX, plane, start, i, h, Math.min(top, h + 2), argb(rgb, fade * 0.14));
                        line(at(alongX, plane, start, h), at(alongX, plane, i, h), rgb, fade * 0.6);
                    }
                }
            }
            last = y;
        }
    }

    private static Vec3 at(boolean alongX, double plane, double i, double y) {
        return alongX ? new Vec3(i, y, plane) : new Vec3(plane, y, i);
    }

    private static void line(Vec3 p, Vec3 q, int rgb, double fade) {
        Gizmos.line(p, q, argb(0x0A1210, 0.45 * fade), 7).setAlwaysOnTop();
        Gizmos.line(p, q, argb(rgb, 0.15 + 0.75 * fade), 3.5f).setAlwaysOnTop();
    }

    /** 앞을 가린 것 너머로도 비치는 옅은 면. */
    private static void through(boolean alongX, double plane, int from, int to, double lo, double hi, int argb) {
        if (hi <= lo || argb >>> 24 < 4) return;
        Gizmos.rect(at(alongX, plane, from, lo), at(alongX, plane, to, lo), at(alongX, plane, to, hi), at(alongX, plane, from, hi), GizmoStyle.fill(argb)).setAlwaysOnTop();
    }

    private static void curtain(boolean alongX, double plane, int from, int to, double lo, double hi, int argb) {
        if (hi <= lo || argb >>> 24 < 4) return;
        Gizmos.rect(at(alongX, plane, from, lo), at(alongX, plane, to, lo), at(alongX, plane, to, hi), at(alongX, plane, from, hi), GizmoStyle.fill(argb));
    }

    /** 도구로 고르는 중인 범위: 두 모서리에 1·2, 크기, 하나만 골랐으면 바라보는 칸까지 미리 보기. */
    private static void selection(Minecraft mc, Vec3 eye) {
        BlockPos a = ZoneClient.corner(mc, "A"), b = ZoneClient.corner(mc, "B");
        if (a == null && b == null) return;
        BlockPos look = mc.hitResult instanceof BlockHitResult h && h.getType() == HitResult.Type.BLOCK ? h.getBlockPos() : null;
        boolean preview = (a == null || b == null) && look != null;
        BlockPos p = a != null ? a : preview ? look : b, q = b != null ? b : preview ? look : a;
        Zone s = Zone.of("", "", p, q);
        AABB box = box(s).inflate(0.01);
        Gizmos.cuboid(box, GizmoStyle.strokeAndFill(argb(GOLD, preview ? 0.6 : 1), 3, box.contains(eye) ? 0 : argb(GOLD, preview ? 0.06 : 0.14))).setAlwaysOnTop();
        if (a != null) mark(a, "1", eye);
        if (b != null) mark(b, "2", eye);
        if (a != null && b != null || preview) {
            Vec3 c = box.getCenter();
            Vec3 at = box.contains(eye) ? eye.add(mc.player.getLookAngle().scale(5)) : new Vec3(c.x, Math.min(box.maxY, Math.max(c.y, eye.y)) + 0.6, c.z);
            Gizmos.billboardText((int) Math.round(box.getXsize()) + " × " + (int) Math.round(box.getYsize()) + " × " + (int) Math.round(box.getZsize()), at,
                    TextGizmo.Style.forColorAndCentered(argb(GOLD, 1)).withScale(size(at, eye))).setAlwaysOnTop();
        }
    }

    private static void mark(BlockPos p, String n, Vec3 eye) {
        Gizmos.cuboid(p, 0.03f, GizmoStyle.strokeAndFill(argb(GOLD, 1), 3, argb(GOLD, 0.35))).setAlwaysOnTop();
        Vec3 at = Vec3.atCenterOf(p).add(0, 1, 0);
        Gizmos.billboardText(n, at, TextGizmo.Style.forColorAndCentered(0xFFFFFFFF).withScale(size(at, eye) * 2)).setAlwaysOnTop();
    }

    private static float size(Vec3 at, Vec3 eye) {
        return (float) Math.clamp(at.distanceTo(eye) * 0.04, 0.4, 2.6);
    }

    // ------------------------------------------------------------------ 화면

    /** 옆으로 경계까지 남은 칸 (안이든 밖이든). */
    static int edge(Zone z, double x, double zz) {
        AABB b = box(z);
        double dx = Math.max(b.minX - x, x - b.maxX), dz = Math.max(b.minZ - zz, zz - b.maxZ);
        return (int) Math.ceil(dx <= 0 && dz <= 0 ? -Math.max(dx, dz) : Math.hypot(Math.max(dx, 0), Math.max(dz, 0)));
    }

    /** 도구를 들고 있을 때: 지금 서 있는 구역과 여기서 되는 일·막힌 일. */
    static void hud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.gui.screen() != null || !ZoneClient.manage || !ZoneClient.holdsTool(mc)) return;
        List<Zone> all = Zones.clientZones(Zones.dim(mc.level));
        BlockPos at = mc.player.blockPosition();
        double x = mc.player.getX(), z = mc.player.getZ();
        Font f = mc.font;
        record Line(Component text, int color, int chip) {}
        List<Line> lines = new ArrayList<>();
        boolean inside = false;
        int near = -1;
        for (int i = 0; i < all.size(); i++) {
            Zone q = all.get(i);
            if (q.contains(at.getX(), at.getY(), at.getZ())) {
                inside = true;
                lines.add(new Line(Component.literal(q.name()), 0xFFFFFFFF, color(i)));
                lines.add(new Line(ZoneClient.t("hud.edge", edge(q, x, z)), 0xFFA9B2BD, 0));
            } else if (near < 0 || edge(q, x, z) < edge(all.get(near), x, z)) near = i;
        }
        if (!inside) {
            lines.add(new Line(ZoneClient.t("hud.out"), 0xFFFFFFFF, 0));
            if (near >= 0) lines.add(new Line(ZoneClient.t("hud.near", all.get(near).name(), edge(all.get(near), x, z)), 0xFFA9B2BD, color(near)));
        }
        if (Zones.editing(mc.player)) lines.add(new Line(ZoneClient.t("hud.editing"), 0xFFF4CB3C, 0));

        ZoneFlag[] flags = inside ? ZoneFlag.values() : new ZoneFlag[0];
        int col = 0, w = 0, rows = (flags.length + 1) / 2;
        for (ZoneFlag q : flags) col = Math.max(col, f.width(flag(mc, at, q)) + 10);
        for (Line l : lines) w = Math.max(w, f.width(l.text) + (l.chip != 0 ? 11 : 0));
        w = Math.max(w, col * 2 - 10) + 12;
        int h = lines.size() * 11 + (rows > 0 ? rows * 10 + 5 : 0) + 9, left = 6, top = Math.max(6, (g.guiHeight() - h) / 2 - 10), y = top + 5;
        g.fill(left, top, left + w, top + h, 0xC0101216);
        g.outline(left, top, w, h, 0x40FFFFFF);
        for (Line l : lines) {
            if (l.chip != 0) g.fill(left + 6, y + 1, left + 13, y + 8, 0xFF000000 | l.chip);
            g.text(f, l.text, left + 6 + (l.chip != 0 ? 11 : 0), y, l.color);
            y += 11;
        }
        if (rows > 0) g.fill(left + 6, y, left + w - 6, y + 1, 0x40FFFFFF);
        for (int i = 0; i < flags.length; i++) g.text(f, flag(mc, at, flags[i]), left + 6 + i % 2 * col, y + 4 + i / 2 * 10, 0xFFFFFFFF);
    }

    private static Component flag(Minecraft mc, BlockPos at, ZoneFlag q) {
        return mark(Zones.allows(mc.level, at, q)).append(ZoneClient.t("flag." + q.key()).copy().withColor(0xD5DBE3));
    }

    /** 허용은 초록 ✔, 막음은 빨강 ✖. */
    static net.minecraft.network.chat.MutableComponent mark(boolean on) {
        return Component.literal(on ? "✔ " : "✖ ").withColor(0xFFFFFF & (on ? OK : NO));
    }
}
