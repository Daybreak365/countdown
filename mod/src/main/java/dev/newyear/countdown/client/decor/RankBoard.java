package dev.newyear.countdown.client.decor;

import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CasinoRanking.Mode;
import dev.newyear.countdown.client.ClientCountdown;
import dev.newyear.countdown.decor.DecorBlock;
import dev.newyear.countdown.decor.DecorEntity;
import dev.newyear.countdown.decor.DecorPackets;
import dev.newyear.countdown.decor.RankBoards;
import dev.newyear.countdown.decor.RankLayout;
import dev.newyear.countdown.decor.RankMotion;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.PlayerSkinRenderCache;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 카지노 순위 전광판. 틀·왕관·월계수는 한 번만 만들고, 줄마다 따로 된 부분(live)이 자리만 옮기거나 제 내용이 바뀔 때만 다시 만들어진다.
 * 순위 하나의 모습(RankMotion)과 스킨은 모든 전광판이 함께 쓴다.
 */
final class RankBoard {
    private RankBoard() {}

    private static final int SOLID = DecorMesh.SOLID;
    /** 제 색으로 빛난다. 카운트다운 조명 그룹에서는 밝기만 따라간다. */
    private static final long KEEP = DecorMesh.anim(DecorMesh.KEEP, 1, false, 0);
    private static final int GOLD = 0xFFD98A, SILVER = 0xDDE6F2, BRONZE = 0xE0A070;
    private static final int UP = 0xFF7CF5C4, DOWN = 0xFFFF9A94, FLAT = 0xFFC4C8D0, CREAM = 0xFFFFE9B8;

    private static final Map<Mode, RankMotion> STATE = new EnumMap<>(Mode.class);
    private static final Map<UUID, Supplier<PlayerSkinRenderCache.RenderInfo>> SKINS = new HashMap<>();

    static double now() {
        return System.nanoTime() / 1e9;
    }

    static void clear() {
        STATE.clear();
        SKINS.clear();
    }

    private static RankMotion state(Mode m) {
        return STATE.computeIfAbsent(m, k -> new RankMotion());
    }

    static void receive(DecorPackets.RanksS2C p) {
        if (p.mode() < 0 || p.mode() >= Mode.ALL.size()) return;
        Mode m = Mode.ALL.get(p.mode());
        if (state(m).set(p.rows(), now(), p.quiet())) fanfare(m);
    }

    /** 1위가 바뀌었다: 이 순위를 보여 주고 있는 가장 가까운 전광판 하나에서만 소리가 난다. */
    private static void fanfare(Mode m) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Vec3 best = null;
        for (DecorEntity be : DecorGpu.all(RankBoards.ID)) {
            if (!be.flag("Sound") || RankBoards.mode(be, ClientCountdown.now()) != m) continue;
            Vec3 at = Vec3.atCenterOf(be.getBlockPos());
            if (best == null || at.distanceToSqr(mc.player.position()) < best.distanceToSqr(mc.player.position())) best = at;
        }
        if (best != null) mc.level.playLocalSound(best.x, best.y, best.z, Casino.RANK_FIRST, SoundSource.BLOCKS, 1.6f, 1, false);
    }

    /** 이 사람의 스킨. 받는 동안과 받지 못했을 때는 기본 스킨. */
    private static Identifier skin(UUID id) {
        Minecraft mc = Minecraft.getInstance();
        PlayerInfo online = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(id);
        if (online != null) return online.getSkin().body().texturePath();
        try {
            return SKINS.computeIfAbsent(id, k -> mc.playerSkinRenderCache().createLookup(ResolvableProfile.createUnresolved(k))).get().playerSkin().body().texturePath();
        } catch (RuntimeException e) {
            return DefaultPlayerSkin.get(id).body().texturePath();
        }
    }

    // ------------------------------------------------------------------ 전광판 하나

    /** 이 전광판에 지금 보이는 것. */
    private record View(DecorEntity be, RankLayout l) {
        Mode mode() {
            return RankBoards.mode(be, ClientCountdown.now());
        }

        RankMotion state() {
            return RankBoard.state(mode());
        }

        boolean moves() {
            return be.flag("Animation");
        }

        RankMotion.Row row(int k) {
            List<RankMotion.Row> r = state().rows();
            return k < r.size() ? r.get(k) : null;
        }

        /** 다른 순위로 넘어온 직후 위에서부터 차례로 펼쳐지는 정도. */
        double unfold(double pos) {
            double k = Math.clamp((RankBoards.sinceSwitch(be, ClientCountdown.now()) - pos * 0.035) / 0.3, 0, 1);
            return 1 - (1 - k) * (1 - k);
        }
    }

    static void build(DecorEntity be, DecorMesh m, BlockState s) {
        float w = be.number("Width"), h = be.number("Height"), depth = 0.18f;
        boolean crown = be.flag("Crown"), both = be.flag("DoubleSided");
        View v = new View(be, new RankLayout(w, h, be.number("Rows"), be.flag("ShowHeads"), be.flag("ShowChanges")));
        String mount = DecorBlock.get(s, "mount"), metal = DecorVisuals.metal(be.string("Frame"));
        float ft = (float) RankLayout.frame(w, h), y0 = (float) RankLayout.bottom(mount, w, h, be.number("Drop") / 16.0, crown);
        Frame b = Frame.block(DecorBlock.facing(s));
        float z = mount.equals("wall") ? depth + 0.02f : 0.5f + depth / 2;
        Frame front = b.at(0.5f - w / 2, y0, z), back = b.at(0.5f + w / 2, y0, z - depth).back();
        m.range = Math.max(160, Math.max(w, h) * 26);
        m.box(SOLID, front, "mat/black", 0, 0, -depth, w, h, -0.004f, -1, 0);
        stand(be, m, b, mount, metal, w, h, y0, ft, (float) RankLayout.crest(w, crown));
        frame(m, front, metal, w, h, ft, depth);
        if (crown) crest(m, front.at(w / 2, h + ft, -depth / 2), metal, w, (float) RankLayout.crest(w, true));
        for (Frame f : both ? new Frame[]{front, back} : new Frame[]{front}) face(v, m, f, metal, w, h, ft);
    }

    /** 천장 막대나 바닥 받침. */
    private static void stand(DecorEntity be, DecorMesh m, Frame b, String mount, String metal, float w, float h, float y0, float ft, float crest) {
        float in = Math.min(0.9f, w * 0.2f), x0 = 0.5f - w / 2 + in, x1 = 0.5f + w / 2 - in;
        for (float x : new float[]{x0, x1}) {
            if (mount.equals("ceiling")) {
                float top = y0 + h + ft;
                if (top > 0.98f) continue;
                m.block(b, metal, x - 0.045f, top - 0.02f, 0.455f, x + 0.045f, 1, 0.545f, -1, 0);
                m.block(b, metal, x - 0.13f, 0.94f, 0.37f, x + 0.13f, 1, 0.63f, -1, 0);
                m.block(b, metal, x - 0.09f, top - 0.02f, 0.41f, x + 0.09f, top + 0.06f, 0.59f, -1, 0);
            } else if (mount.equals("floor")) {
                m.block(b, "mat/walnut_dark", x - 0.24f, 0, 0.1f, x + 0.24f, 0.08f, 0.9f, -1, 0);
                m.block(b, metal, x - 0.2f, 0.08f, 0.16f, x + 0.2f, 0.12f, 0.84f, -1, 0);
                if (y0 - ft > 0.12f) m.block(b, metal, x - 0.08f, 0.12f, 0.42f, x + 0.08f, y0 - ft + 0.02f, 0.58f, -1, 0);
            }
        }
    }

    /** 겹겹의 틀: 안쪽 금속 턱 → 전구가 앉는 낮은 띠 → 바깥 금속 턱, 모서리의 눈송이 메달. */
    private static void frame(DecorMesh m, Frame f, String metal, float w, float h, float ft, float depth) {
        String bed = metal.equals("mat/silver") ? "mat/charcoal" : metal.equals("mat/black") ? "mat/brass" : "mat/walnut_dark";
        float back = -depth - 0.012f;
        ring(m, f, metal, w, h, 0, ft * 0.24f, back, 0.085f);
        ring(m, f, bed, w, h, ft * 0.24f, ft * 0.78f, back, 0.04f);
        ring(m, f, metal, w, h, ft * 0.78f, ft, back, 0.115f);
        String shine = metal.equals("mat/black") ? "mat/gold" : metal;
        float r = ft * 1.02f;
        for (int i = 0; i < 4; i++) {
            Frame c = f.at(i % 2 == 0 ? -ft / 2 : w + ft / 2, i < 2 ? -ft / 2 : h + ft / 2, 0);
            float[] eight = new float[16];
            for (int k = 0; k < 8; k++) {
                double a = Math.PI / 4 * (k + 0.5);
                eight[k * 2] = (float) Math.cos(a) * r;
                eight[k * 2 + 1] = (float) Math.sin(a) * r;
            }
            m.prism(SOLID, c, metal, eight, back - 0.004f, 0.13f, -1, 0, true);
            for (int k = 0; k < 16; k++) eight[k] *= 0.8f;
            m.prism(SOLID, c, "mat/velvet_burgundy", eight, 0.13f, 0.136f, -1, 0, false);
            snowflake(m, c, shine, r * 0.68f, 0.136f, 0.156f);
        }
    }

    private static void ring(DecorMesh m, Frame f, String tex, float w, float h, float a, float b, float z0, float z1) {
        m.block(f, tex, -b, -b, z0, w + b, -a, z1, -1, 0);
        m.block(f, tex, -b, h + a, z0, w + b, h + b, z1, -1, 0);
        m.block(f, tex, -b, -a, z0, -a, h + a, z1, -1, 0);
        m.block(f, tex, w + a, -a, z0, w + b, h + a, z1, -1, 0);
    }

    private static void snowflake(DecorMesh m, Frame f, String tex, float r, float z0, float z1) {
        for (int i = 0; i < 6; i++) {
            Frame q = f.spin(Math.PI / 3 * i);
            float t = r * 0.15f, lift = i * 0.0012f;      // 가운데에서 겹치는 팔들이 서로 다른 높이에 있게
            m.bar(SOLID, q, tex, 0, 0, 0, r, t, z0, z1 + lift, -1, 0);
            for (int g = -1; g <= 1; g += 2) m.bar(SOLID, q, tex, 0, r * 0.55f, g * r * 0.27f, r * 0.82f, t * 0.8f, z0, z1 - 0.003f + lift, -1, 0);
        }
    }

    /** 맨 위 가운데의 입체 왕관과 양옆의 월계수. f = 틀 위 가운데, 판 두께의 가운데. */
    private static void crest(DecorMesh m, Frame f, String metal, float w, float size) {
        String gold = metal.equals("mat/silver") ? "mat/silver" : "mat/gold";
        f = f.at(0, 0, 0);
        m.block(f, metal, -size * 0.78f, -0.01f, -0.13f, size * 0.78f, size * 0.09f, 0.13f, -1, 0);
        crown(m, f.at(0, size * 0.09f, 0), gold, size * 0.86f, 0.12f, 0, true);
        float len = Math.min(size * 2.5f, w / 2 - size * 0.5f), from = size * 0.62f;
        int n = Math.max(4, Math.round(len / (size * 0.27f)));
        for (int g = -1; g <= 1; g += 2) {
            float px = 0, py = 0;
            for (int i = 0; i <= n; i++) {
                float t = i / (float) n, x = g * (from + len * t * 0.86f), y = size * (0.13f + 0.32f * (float) Math.sin(Math.PI * Math.min(1, t * 1.05f) * 0.86f) * (1 - 0.35f * t));
                if (i > 0) m.bar(SOLID, f, gold, px, py, x, y, size * 0.05f, -0.03f, 0.03f, -1, 0);
                double along = Math.atan2(y - py, x - px);
                if (i > 0) {
                    leaf(m, f.at(x, y, 0), gold, size * 0.3f * (1 - 0.3f * t), along + g * 0.62, i % 2 * 0.006f);
                    leaf(m, f.at(x, y, 0), gold, size * 0.27f * (1 - 0.3f * t), along - g * 0.62, 0.003f + i % 2 * 0.006f);
                }
                if (i == n) leaf(m, f.at(x, y, 0), gold, size * 0.24f, along, 0.012f);
                px = x;
                py = y;
            }
        }
    }

    /** 가운데가 도톰한 잎 하나: a 쪽으로 길이 l. */
    private static void leaf(DecorMesh m, Frame f, String tex, float l, double a, float z) {
        Frame q = f.spin(a);
        float t = 0.055f + z;
        float[][] p = {{0, 0}, {l * 0.4f, -l * 0.2f}, {l, 0}, {l * 0.4f, l * 0.2f}};
        for (int i = 0; i < 4; i++) {
            float[] u = p[i], v = p[(i + 1) % 4];
            m.face(SOLID, q, tex, -1, 0, l * 0.42f, 0, t, u[0], u[1], 0.012f, v[0], v[1], 0.012f, l * 0.42f, 0, t);
            m.face(SOLID, q, tex, -1, 0, l * 0.42f, 0, -t, v[0], v[1], -0.012f, u[0], u[1], -0.012f, l * 0.42f, 0, -t);
            m.face(SOLID, q, tex, -1, 0, u[0], u[1], -0.012f, v[0], v[1], -0.012f, v[0], v[1], 0.012f, u[0], u[1], 0.012f);
        }
    }

    /** 왕관: 띠, 다섯 갈래, 구슬과 보석. 밑변 가운데가 원점, size = 높이. anim 이 0 이면 월드 조명을 받는다. */
    private static void crown(DecorMesh m, Frame f, String tex, float size, float thick, long anim, boolean jewels) {
        float w = size * 0.62f, band = size * 0.24f;
        m.block(f, tex, -w, 0, -thick, w, band, thick, -1, anim);
        m.block(f, tex, -w * 1.06f, band * 0.02f, -thick * 1.12f, w * 1.06f, band * 0.28f, thick * 1.12f, -1, anim);
        if (jewels) m.block(f, "mat/velvet_burgundy", -w * 0.9f, band, -thick * 0.6f, w * 0.9f, size * 0.52f, thick * 0.6f, -1, anim);
        for (int i = -2; i <= 2; i++) {
            float x = i * w * 0.46f, tip = x * 1.24f, top = size * (i == 0 ? 0.9f : Math.abs(i) == 1 ? 0.76f : 0.82f), half = w * 0.27f, t = thick * (0.86f - 0.05f * Math.abs(i));
            m.prism(SOLID, f, tex, new float[]{Math.max(-w, x - half), band, Math.min(w, x + half), band, tip, top}, -t, t, -1, anim, true);
            float r = size * (i == 0 ? 0.085f : 0.062f);
            m.block(f.at(tip, top + r * 0.5f, 0).spin(Math.PI / 4), tex, -r, -r, -r, r, r, r, -1, anim);
            if (jewels) for (int g = -1; g <= 1; g += 2) {
                Frame q = (g > 0 ? f : f.back()).at(g * i * w * 0.42f, band * 0.62f, thick).spin(Math.PI / 4);
                float d = size * 0.05f;
                m.block(q, "mat/white", -d, -d, 0, d, d, 0.02f, i % 2 == 0 ? 0xFFB4243A : 0xFFF4F0E6, 0);
            }
        }
    }

    // ------------------------------------------------------------------ 앞면

    private static String cloth(String back) {
        return switch (back) {
            case "burgundy" -> "mat/velvet_burgundy";
            case "walnut" -> "mat/walnut_dark";
            case "black" -> "mat/black";
            default -> "mat/velvet_navy";
        };
    }

    /** 줄 바탕의 색: 배경보다 조금 밝다. */
    private static int tint(String back) {
        return switch (back) {
            case "burgundy" -> 0x2B0E16;
            case "walnut" -> 0x24170F;
            case "black" -> 0x15161A;
            default -> 0x101A30;
        };
    }

    private static void face(View v, DecorMesh m, Frame f, String metal, float w, float h, float ft) {
        DecorEntity be = v.be;
        RankLayout l = v.l;
        String cloth = cloth(be.string("Background")), line = metal.equals("mat/black") ? "mat/gold" : metal;
        for (int x = 0; x < w; x++) for (int y = 0; y < h; y++) m.plate(SOLID, f, cloth, x, y, x + 1, y + 1, 0, 0xFF9A9AA4, 0);
        // 안쪽 몰딩
        float in = (float) l.pad * 0.42f, t = Math.max(0.012f, ft * 0.09f);
        ring(m, f.at(in + t, in + t, 0), line, w - 2 * (in + t), h - 2 * (in + t), 0, t, 0, 0.02f);
        for (int i = 0; i < 4; i++) {        // 모서리마다 꺾인 장식
            Frame c = f.at(i % 2 == 0 ? in + t : w - in - t, i < 2 ? in + t : h - in - t, 0);
            float gx = i % 2 == 0 ? 1 : -1, gy = i < 2 ? 1 : -1, a = (float) l.pad * 1.1f;
            m.bar(SOLID, c, line, gx * a, 0, 0, gy * a, t, 0.001f, 0.016f, -1, 0);
            m.bar(SOLID, c, line, gx * a * 0.55f, 0, 0, gy * a * 0.55f, t * 0.8f, 0.001f, 0.013f, -1, 0);
        }
        // 제목 밑의 두 줄 금선과 가운데 마름모
        float sy = (float) (h - l.pad - l.head * 0.94), d = (float) l.head * 0.075f;
        for (int g = -1; g <= 1; g += 2) {
            m.bar(SOLID, f, line, w / 2 + g * d * 2.2f, sy, w / 2 + g * (w / 2 - (float) l.pad * 1.6f), sy, t, 0.002f, 0.02f, -1, 0);
            m.bar(SOLID, f, line, w / 2 + g * d * 4, sy - t * 2.2f, w / 2 + g * (w / 2 - (float) l.pad * 3), sy - t * 2.2f, t * 0.6f, 0.002f, 0.014f, -1, 0);
        }
        m.block(f.at(w / 2, sy, 0).spin(Math.PI / 4), line, -d, -d, 0.002f, d, d, 0.035f, -1, 0);
        // 줄 사이의 가는 금선
        for (int i = 1; i < l.rows; i++) {
            float y = (float) (l.y(i) + l.card / 2 + l.pitch / 2);
            m.bar(SOLID, f, line, (float) l.left + (float) l.card * 0.2f, y, (float) l.right - (float) l.card * 0.2f, y, Math.max(0.01f, (float) l.card * 0.028f), 0.002f, 0.01f, -1, 0);
        }
        if (be.flag("Bulbs")) bulbs(v, m, f, w, h, ft);
        title(v, m, f);
        for (int k = 0; k < dev.newyear.countdown.casino.CasinoRanking.MAX; k++) row(v, m, f, k);
        ornaments(v, m, f);
    }

    // ------------------------------------------------------------------ 둘레 전구

    /** 1위가 바뀌면 아래 가운데에서 양쪽으로 차례로 켜져 왕관에서 만나고, 잠깐 흐르다가 다시 가만히 빛난다. */
    private static void bulbs(View v, DecorMesh m, Frame f, float w, float h, float ft) {
        float o = ft * 0.51f, len = 2 * (w + h + 4 * o);
        int n = Math.max(12, Math.round(len / Math.max(0.3f, ft * 1.55f) / 4) * 4);
        float r = ft * 0.13f;
        m.live((mat, look) -> true, new DecorMesh.Live() {
            @Override
            public Object key() {
                double t = now() - v.state().firstAt();
                return !v.moves() || t > 3.4 ? -1 : t > 1.1 ? 100 : (int) (t / 1.1 * 30);
            }

            @Override
            public void build(DecorMesh q) {
                int step = (Integer) key();
                float[] at = new float[2];
                for (int i = 0; i < n; i++) {
                    float u = (i + 0.5f) / n, side = Math.abs(u * 2 - 1);      // side: 0 = 위 가운데, 1 = 아래 가운데
                    around(u, w, h, o, at);
                    float x = at[0], y = at[1];
                    if (Math.min(Math.abs(x + o), Math.abs(x - w - o)) < ft && Math.min(Math.abs(y + o), Math.abs(y - h - o)) < ft) continue;   // 모서리 메달 자리
                    boolean on = step < 0 || step >= 100 || 1 - side <= step / 29f;
                    long a = !on ? 0 : step == 100 ? DecorMesh.anim(DecorMesh.CHASE, 5, false, i) : DecorMesh.GLOWING;
                    q.block(f.at(x, y, 0.04f), "mat/brass", -r * 1.35f, -r * 1.35f, 0, r * 1.35f, r * 1.35f, 0.018f, -1, 0);
                    q.block(f.at(x, y, 0.058f), "mat/glass_bulb", -r, -r, 0, r, r, r * 1.5f, on ? 0xFFFFEBC2 : 0xFF6E6250, a);
                    if (on) q.glow(f.px(x, y, 0.1f), f.py(x, y, 0.1f), f.pz(x, y, 0.1f), ft * 0.62f, 0xFFC668, 0.34f, a);
                }
            }
        });
    }

    /** 틀을 따라 도는 자리: u = 0.5 가 위 가운데, 0 과 1 이 아래 가운데. */
    private static void around(float u, float w, float h, float o, float[] at) {
        float a = w + 2 * o, b = h + 2 * o, s = u * 2 * (a + b);
        if (s < a / 2) set(at, w / 2 - s, -o);
        else if ((s -= a / 2) < b) set(at, -o, -o + s);
        else if ((s -= b) < a) set(at, -o + s, h + o);
        else if ((s -= a) < b) set(at, w + o, h + o - s);
        else set(at, w + o - (s - b), -o);
    }

    private static void set(float[] at, float x, float y) {
        at[0] = x;
        at[1] = y;
    }

    // ------------------------------------------------------------------ 제목

    private static String title(DecorEntity be, Mode m) {
        String own = be.string("Title").replace('\n', ' ').strip();
        return own.isEmpty() ? Component.translatable("decor.newyearcountdown.rank.title." + m.id()).getString() : own;
    }

    /** 순위마다의 점 그림: 칩 셋과 주사위. */
    private static void icon(DecorMesh m, Frame f, Mode mode, float x, float y, float size, float z) {
        switch (mode) {
            case NET_PROFIT -> BoardFont.picture(m, f, "textures/item/chip_gold.png", x, y, size, z, KEEP);
            case BIGGEST_WIN -> BoardFont.picture(m, f, "textures/item/chip_diamond.png", x, y, size, z, KEEP);
            case TOTAL_WAGERED -> BoardFont.picture(m, f, "textures/item/chip_netherite.png", x, y, size, z, KEEP);
            case TOTAL_ROUNDS -> BoardFont.die(m, f, x, y, size * 0.8f, z, KEEP);
        }
    }

    private record TitleKey(String text, Mode mode, boolean ready, boolean empty) {}

    private static void title(View v, DecorMesh m, Frame f) {
        RankLayout l = v.l;
        int accent = v.be.color("Accent");
        m.live((mat, look) -> true, new DecorMesh.Live() {
            @Override
            public Object key() {
                Mode mode = v.mode();
                return new TitleKey(title(v.be, mode), mode, BoardFont.ready(), RankBoard.state(mode).loaded() && RankBoard.state(mode).rows().isEmpty());
            }

            @Override
            public void build(DecorMesh q) {
                TitleKey k = (TitleKey) key();
                float cy = (float) (l.h - l.pad - l.head * 0.47), size = (float) l.head * 0.52f, pic = (float) l.head * 0.62f, room = (float) (l.w - l.pad * 3) - pic * 2.6f;
                float dots = BoardFont.width(k.text), px = Math.min(size / 8, room / Math.max(1, dots)), half = dots * px / 2;
                BoardFont.draw(q, f, k.text, (float) l.w / 2 - half + px * 0.5f, cy - px * 4.5f, px, 0.01f, 0xFF1A0E04, KEEP);
                BoardFont.draw(q, f, k.text, (float) l.w / 2 - half, cy - px * 4, px, 0.018f, DecorVisuals.argb(DecorVisuals.mix(accent, 0xFFFFFF, 0.25f)), KEEP);
                q.glowLine(f, (float) l.w / 2 - half * 0.8f, cy, (float) l.w / 2 + half * 0.8f, cy, 0.03f, size, accent, 0.10f, KEEP);
                for (int g = -1; g <= 1; g += 2) icon(q, f, k.mode, (float) l.w / 2 + g * (half + pic * 0.95f), cy, pic, 0.02f);
                if (!k.empty) return;
                String none = Component.translatable("decor.newyearcountdown.rank.none").getString();
                float p = Math.min((float) l.card * 0.5f / 8, (float) l.w * 0.7f / Math.max(1, BoardFont.width(none)));
                BoardFont.draw(q, f, none, (float) l.w / 2 - BoardFont.width(none) * p / 2, (float) (l.h - l.pad - l.head) / 2, p, 0.03f, 0xFFB9B4A8, KEEP);
            }
        });
    }

    // ------------------------------------------------------------------ 줄

    private record RowKey(Mode mode, int rank, UUID id, String name, long value, int mark, boolean ready) {}

    private static void row(View v, DecorMesh m, Frame f, int k) {
        RankLayout l = v.l;
        m.live((mat, look) -> {
            RankMotion.Row r = v.row(k);
            if (r == null) return false;
            double t = now(), pos = v.moves() ? r.pos(t) : r.rank, open = Math.min(1, l.rows - pos);      // 맨 아래로 나가는 줄은 접히며 사라진다
            if (v.moves()) open = Math.min(open, r.grown(t) * v.unfold(pos));
            if (open <= 0.02) return false;
            mat.mul(f.at(0, (float) (l.y(pos) + l.card * (1 - open) / 2), 0.022f + (float) (v.moves() ? r.lift(t) * l.card * 0.34 : 0)).matrix()).scale(1, (float) open, 1);
            return true;
        }, new DecorMesh.Live() {
            @Override
            public Object key() {
                RankMotion.Row r = v.row(k);
                double t = now();
                return new RowKey(v.mode(), r.rank, r.id, r.name, v.moves() ? r.shown(t) : r.value(), v.be.flag("ShowChanges") ? r.mark(t) : RankMotion.NONE, BoardFont.ready());
            }

            @Override
            public void build(DecorMesh q) {
                paint(v, q, (RowKey) key());
            }

            @Override
            public Identifier skin() {
                RankMotion.Row r = v.row(k);
                return r == null ? null : RankBoard.skin(r.id);
            }
        });
    }

    /** 줄 하나의 내용. 줄의 왼쪽 아래가 원점, 판의 왼쪽 끝이 x = 0. */
    private static void paint(View v, DecorMesh m, RowKey k) {
        RankLayout l = v.l;
        Frame f = Frame.WORLD;
        float c = (float) l.card, x0 = (float) l.left, x1 = (float) l.right, mid = c / 2, px = (float) l.px;
        int base = tint(v.be.string("Background")), metal = k.rank == 0 ? GOLD : k.rank == 1 ? SILVER : k.rank == 2 ? BRONZE : 0;
        int card = metal == 0 ? DecorVisuals.mix(base, 0xFFFFFF, k.rank % 2 == 0 ? 0.035f : 0.075f) : DecorVisuals.mix(base, metal, k.rank == 0 ? 0.30f : 0.17f);
        m.box(SOLID, f, "mat/white", x0, 0, -0.016f, x1, c, 0, DecorVisuals.argb(card), KEEP);
        if (metal != 0) {
            // 테두리와, 왼쪽에서 옅어지는 바탕빛
            float t = c * (k.rank == 0 ? 0.045f : 0.032f);
            int edge = DecorVisuals.argb(DecorVisuals.mix(metal, 0x000000, 0.12f));
            m.plate(SOLID, f, "mat/white", x0, 0, x1, t, 0.006f, edge, KEEP);
            m.plate(SOLID, f, "mat/white", x0, c - t, x1, c, 0.006f, edge, KEEP);
            m.plate(SOLID, f, "mat/white", x0, t, x0 + t, c - t, 0.006f, edge, KEEP);
            m.plate(SOLID, f, "mat/white", x1 - t, t, x1, c - t, 0.006f, edge, KEEP);
            for (int i = 0; i < 6; i++) {
                float a = x0 + t + (x1 - x0) * 0.055f * i;
                m.plate(SOLID, f, "mat/white", a, t, a + (x1 - x0) * 0.055f, c - t, 0.004f, DecorVisuals.argb(DecorVisuals.mix(card, metal, 0.2f * (1 - i / 6f))), KEEP);
            }
        }
        badge(m, f, (float) l.rankX, mid, c, px, k.rank, metal);
        if (k.mark != RankMotion.NONE) mark(m, f, (float) l.markX, mid, (float) l.markW, k.mark);
        if (v.be.flag("ShowHeads")) {
            float s = c * (k.rank == 0 ? 0.39f : 0.34f), x = (float) l.faceX, y = k.rank == 0 ? mid - c * 0.05f : mid, e = c * 0.028f;
            m.plate(SOLID, f, "mat/white", x - s - e, y - s - e, x + s + e, y + s + e, 0.008f, metal == 0 ? 0xFF05070C : DecorVisuals.argb(metal), KEEP);
            m.skin(f, x - s, y - s, x + s, y + s, 0.014f, 8, 8, 8, KEEP);
            m.skin(f, x - s * 1.07f, y - s * 1.07f, x + s * 1.07f, y + s * 1.07f, 0.014f + c * 0.045f, 40, 8, 8, KEEP);
        }
        // 금액 먼저: 남는 폭이 이름의 몫
        boolean signed = k.mode == Mode.NET_PROFIT;
        String unit = Component.translatable("decor.newyearcountdown.rank.unit." + (k.mode == Mode.TOTAL_ROUNDS ? "rounds" : "chips")).getString(), text = RankLayout.number(k.value, signed) + unit;
        double fit = l.fit(BoardFont.width(text), l.amountRoom());
        if (fit < RankLayout.TIGHT) {
            text = RankLayout.brief(k.value, signed) + unit;
            fit = l.fit(BoardFont.width(text), l.amountRoom());
        }
        float ap = px * (float) fit, aw = BoardFont.width(text) * ap;
        int ink = !signed ? CREAM : k.value > 0 ? UP : k.value < 0 ? DOWN : FLAT;
        BoardFont.draw(m, f, text, (float) l.amountR - aw, mid - ap * 4, ap, 0.012f, ink, KEEP);
        icon(m, f, k.mode, (float) l.iconX, mid, (float) l.icon, 0.012f);
        String name = k.name.isEmpty() ? "?" : k.name;
        double room = l.nameRoom(aw), nf = Math.max(RankLayout.TIGHT, l.fit(BoardFont.width(name), room));
        float np = px * (float) nf;
        name = BoardFont.clip(name, (float) room / np);
        BoardFont.draw(m, f, name, (float) l.nameX, mid - np * 4, np, 0.012f, k.rank == 0 ? 0xFFFFF3D0 : 0xFFF2EEE4, KEEP);
    }

    /** 순위 표시: 1위 = 월계수를 두른 금색 1, 2·3위 = 은·동 메달, 그 아래는 숫자만. */
    private static void badge(DecorMesh m, Frame f, float x, float y, float c, float px, int rank, int metal) {
        String n = String.valueOf(rank + 1);
        if (rank > 2) {
            float p = px * 0.96f;
            BoardFont.draw(m, f, n, x - BoardFont.width(n) * p / 2, y - p * 3.6f, p, 0.012f, 0xFFCFC9BA, KEEP);
            return;
        }
        float r = c * 0.29f, p = px * 0.86f;
        if (rank == 0) {
            for (int g = -1; g <= 1; g += 2) for (int i = 0; i < 6; i++) {
                double a = -Math.PI / 2 + g * (0.42 + i * 0.4);
                float lx = x + (float) Math.cos(a) * c * 0.3f, ly = y + (float) Math.sin(a) * c * 0.3f, s = c * (0.17f - 0.008f * i);
                petal(m, f.at(lx, ly, 0.012f + i % 2 * 0.004f), s, a + g * 1.05, i % 2 == 0 ? 0xFFF4C14E : 0xFFD79A2C);
                petal(m, f.at(lx, ly, 0.02f + i % 2 * 0.004f), s * 0.85f, a + g * 0.35, 0xFFE8AE3C);
            }
            p = px * 1.02f;
            BoardFont.draw(m, f, n, x - 2.5f * p, y - p * 3.6f, p, 0.03f, 0xFFFFE7A6, KEEP);
            return;
        }
        // 리본 두 가닥과 메달
        int cloth = rank == 1 ? 0xFF35538A : 0xFF7A2230;
        for (int g = -1; g <= 1; g += 2) m.prism(SOLID, f, "mat/white", slant(x + g * c * 0.10f, y + c * 0.12f, x + g * c * 0.2f, y + c * 0.45f, c * 0.13f), 0.004f, 0.01f + (g + 1) * 0.002f, cloth, KEEP, false);
        disc(m, f, x, y - c * 0.08f, r, 0.010f, 0.022f, DecorVisuals.argb(DecorVisuals.mix(metal, 0, 0.35f)));
        disc(m, f, x, y - c * 0.08f, r * 0.8f, 0.022f, 0.028f, DecorVisuals.argb(metal));
        BoardFont.draw(m, f, n, x - 2.5f * p * 0.9f, y - c * 0.08f - p * 0.9f * 3.6f, p * 0.9f, 0.034f, rank == 1 ? 0xFF26324A : 0xFF3E1D0C, KEEP);
    }

    private static float[] slant(float ax, float ay, float bx, float by, float w) {
        return new float[]{ax - w / 2, ay, ax + w / 2, ay, bx + w / 2, by, bx - w / 2, by};
    }

    private static void disc(DecorMesh m, Frame f, float x, float y, float r, float z0, float z1, int argb) {
        float[] p = new float[24];
        for (int i = 0; i < 12; i++) {
            double a = Math.PI / 6 * (i + 0.5);
            p[i * 2] = x + (float) Math.cos(a) * r;
            p[i * 2 + 1] = y + (float) Math.sin(a) * r;
        }
        m.prism(SOLID, f, "mat/white", p, z0, z1, argb, KEEP, false);
    }

    private static void petal(DecorMesh m, Frame f, float l, double a, int argb) {
        Frame q = f.spin(a);
        m.face(SOLID, q, "mat/white", argb, KEEP, 0, 0, 0, l * 0.45f, -l * 0.24f, 0, l, 0, 0, l * 0.45f, l * 0.24f, 0);
    }

    /** 잠시 보이는 변동 표시: 위·아래 화살표나 NEW. */
    private static void mark(DecorMesh m, Frame f, float x, float y, float w, int mark) {
        if (mark == RankMotion.NEW) {
            float p = w * 1.12f / BoardFont.width("NEW");
            BoardFont.draw(m, f, "NEW", x - BoardFont.width("NEW") * p / 2, y - p * 3.6f, p, 0.012f, 0xFFFFD35A, KEEP);
            return;
        }
        float g = mark == RankMotion.UP ? 1 : -1, s = w * 0.42f;
        int c = mark == RankMotion.UP ? 0xFF46E08E : 0xFFFF6B62;
        float[] tri = g > 0 ? new float[]{x - s, y, x + s, y, x, y + s * 1.1f} : new float[]{x + s, y, x - s, y, x, y - s * 1.1f};
        m.prism(SOLID, f, "mat/white", tri, 0.004f, 0.016f, c, KEEP, false);
        m.box(SOLID, f, "mat/white", x - s * 0.36f, Math.min(y, y - g * s), 0.004f, x + s * 0.36f, Math.max(y, y - g * s), 0.015f, c, KEEP);
    }

    // ------------------------------------------------------------------ 1위의 장식

    /** 얼굴 위의 왕관, 천천히 지나가는 금빛, 새 1위의 짧은 하이라이트. */
    private static void ornaments(View v, DecorMesh m, Frame f) {
        RankLayout l = v.l;
        float c = (float) l.card, x0 = (float) l.left, x1 = (float) l.right;
        boolean heads = v.be.flag("ShowHeads");
        float cx = (float) (heads ? l.faceX : l.rankX), cy = c * (heads ? 0.80f : 0.78f);
        DecorMesh crown = m.part(0.1f, (mat, look) -> {
            RankMotion s = v.state();
            if (s.rows().isEmpty()) return false;
            double t = now(), pos = v.moves() ? s.crown(t) : 0, up = v.moves() ? s.crownLift(t) : 0, open = v.moves() ? v.unfold(pos) : 1;
            if (pos > l.rows - 0.5 || open < 0.9) return false;
            mat.mul(f.at(cx, (float) (l.y(pos) + cy + up * c * 0.35), 0.022f + c * 0.07f + (float) (v.moves() ? s.rows().getFirst().lift(t) * c * 0.34 : 0) + (float) up * c * 0.2f).spin(up * 0.5).matrix());
            return true;
        });
        crown(crown, new Frame(0, 0, 0, Frame.WORLD.right(), Frame.WORLD.up(), Frame.WORLD.out()), "mat/gold", c * 0.33f, c * 0.04f, KEEP, false);

        DecorMesh sheen = m.part(0.1f, (mat, look) -> {
            RankMotion s = v.state();
            if (!v.moves() || s.rows().isEmpty() || ClientLights.effects() == 0) return false;
            double k = ClientCountdown.now() % 7000 / 1900.0;
            if (k >= 1 || v.unfold(0) < 1) return false;
            mat.mul(f.at((float) (x0 + c * 0.5 + (x1 - x0 - c) * k), (float) l.y(s.rows().getFirst().pos(now())), 0.03f + c * 0.13f + (float) s.rows().getFirst().lift(now()) * c * 0.34f).matrix());
            look.dim = (float) Math.sin(Math.PI * k);
            return true;
        });
        sheen.glowLine(Frame.WORLD, -c * 0.16f, c * 0.22f, c * 0.16f, c * 0.78f, 0, c * 0.4f, GOLD, 0.30f, KEEP);

        DecorMesh flash = m.part(0.1f, (mat, look) -> {
            RankMotion s = v.state();
            double k = (now() - s.firstAt()) / 1.7;
            if (!v.moves() || k < 0 || k >= 1 || s.rows().isEmpty()) return false;
            mat.mul(f.at(0, (float) l.y(s.rows().getFirst().pos(now())), 0.03f + c * 0.13f + (float) s.rows().getFirst().lift(now()) * c * 0.34f).matrix());
            look.dim = (float) (Math.min(1, k * 8) * (1 - k) * (1 - k));
            return true;
        });
        flash.glowLine(Frame.WORLD, x0 + c * 0.4f, c / 2, x1 - c * 0.4f, c / 2, 0, c * 0.85f, 0xFFC860, 0.6f, KEEP);
    }
}
