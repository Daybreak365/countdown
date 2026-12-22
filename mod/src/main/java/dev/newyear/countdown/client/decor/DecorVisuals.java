package dev.newyear.countdown.client.decor;

import dev.newyear.countdown.client.ClientCountdown;
import dev.newyear.countdown.decor.DecorBlock;
import dev.newyear.countdown.decor.DecorEntity;
import dev.newyear.countdown.decor.DecorField;
import dev.newyear.countdown.decor.DecorLinkEntity;
import dev.newyear.countdown.decor.DecorLinks;
import dev.newyear.countdown.decor.LinkCurve;
import dev.newyear.countdown.decor.NeonText;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.ToIntFunction;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;

/** 블록 엔티티 설정 → 모양 (DecorMesh). 설정이 바뀔 때만 불린다. */
final class DecorVisuals {
    private static final int SOLID = DecorMesh.SOLID, GLASS = DecorMesh.GLASS;
    private static final float PX = 1 / 16f;

    private DecorVisuals() {}

    /** 스스로 내용이 바뀌는 것(전광판)은 지금 내용, 나머지는 null. */
    static String key(DecorEntity be, net.minecraft.world.phys.Vec3 eye, String was) {
        return switch (be.def().id) {
            case "tower_clock" -> TowerClock.key(be);
            case "chandelier" -> be.string("Design").equals("grand") ? GrandChandelier.key(be, eye, was) : null;
            case "countdown_board" -> DecorBoards.countdownKey();
            case "jackpot_board" -> DecorBoards.jackpotKey();
            case dev.newyear.countdown.decor.RankBoards.ID -> "board";      // 줄은 따로 움직이므로 틀은 다시 만들 것이 없다. 혼자 한 구역을 쓴다
            default -> null;
        };
    }

    /** 결과가 false 면 아직 불리지 않은 상대 블록이 있다: 블록이 새로 오면 다시 만든다. */
    static boolean build(DecorEntity be, DecorMesh m, ClientLevel level, ToIntFunction<BlockPos> light) {
        if (be instanceof DecorLinkEntity l) return links(l, m, level, light);
        BlockState s = be.getBlockState();
        switch (be.def().id) {
            case "neon_sign" -> neon(be, m, s);
            case "hanok_plaque" -> plaque(be, m, s);
            case "aframe_sign" -> aframe(be, m, s);
            case "signpost" -> signpost(be, m, s);
            case "chandelier" -> Chandeliers.build(be, m);
            case "countdown_board" -> DecorBoards.countdown(be, m, s);
            case "jackpot_board" -> DecorBoards.jackpot(be, m, s);
            case dev.newyear.countdown.decor.RankBoards.ID -> RankBoard.build(be, m, s);
            case "tower_clock" -> TowerClock.build(be, m, s);
            case "arched_window", "arched_doorway", "roof_spire", "luminous_skylight", "fountain", "mirror", "decorative_statue" -> ArchVisuals.build(be, m, s);
            case "tree_topper", "curtain_lights", "snowflake_light", "giant_bow", "balcony_swag", "searchlight" -> FestiveVisuals.build(be, m, s);
            default -> {}
        }
        return true;
    }

    static int mode(String name) {
        return switch (name) {
            case "breathe" -> DecorMesh.BREATHE;
            case "twinkle" -> DecorMesh.TWINKLE;
            case "chase" -> DecorMesh.CHASE;
            case "wave" -> DecorMesh.WAVE;
            case "blink" -> DecorMesh.BLINK;
            case "odd_even" -> DecorMesh.ODD_EVEN;
            default -> DecorMesh.STEADY;
        };
    }

    static int argb(int rgb) {
        return 0xFF000000 | rgb;
    }

    static int mix(int a, int b, float t) {
        int r = 0;
        for (int i = 0; i < 24; i += 8) r |= Math.round((a >> i & 255) * (1 - t) + (b >> i & 255) * t) << i;
        return r;
    }

    // ------------------------------------------------------------------ 간판의 틀

    /** 벽·천장·바닥에 놓은 판. 원점 = 판의 왼쪽 아래, z=0 이 판의 앞면. depth = 판 두께. */
    record Board(Frame front, Frame back, float w, float h, float depth) {}

    /** 판의 자리를 잡고, 매다는 막대나 다리를 그린다. */
    static Board board(DecorEntity be, DecorMesh m, BlockState s, float w, float h, float depth, String metal) {
        Direction f = DecorBlock.facing(s);
        Frame b = Frame.block(f);
        String mount = DecorBlock.get(s, "mount");
        float drop = be.number("Drop") * PX, x0 = 0.5f - w / 2, y0, z;
        switch (mount) {
            case "ceiling" -> {
                y0 = 1 - drop - h;
                z = 0.5f + depth / 2;
                if (drop > 0) for (float x : new float[]{x0 + Math.min(0.4f, w * 0.15f), x0 + w - Math.min(0.4f, w * 0.15f)}) {
                    m.box(SOLID, b, metal, x - 0.03f, 1 - drop, 0.47f, x + 0.03f, 1, 0.53f, -1, 0);
                    m.box(SOLID, b, metal, x - 0.1f, 0.95f, 0.4f, x + 0.1f, 1, 0.6f, -1, 0);
                }
            }
            case "floor" -> {
                y0 = drop;
                z = 0.5f + depth / 2;
                for (float x : new float[]{x0 + Math.min(0.5f, w * 0.18f), x0 + w - Math.min(0.5f, w * 0.18f)}) {
                    if (drop > 0) m.box(SOLID, b, metal, x - 0.06f, 0, 0.44f, x + 0.06f, drop, 0.56f, -1, 0);
                    m.box(SOLID, b, metal, x - 0.12f, 0, 0.1f, x + 0.12f, 0.07f, 0.9f, -1, 0);
                }
            }
            default -> {
                y0 = 0.5f - h / 2;
                z = depth;
            }
        }
        Frame front = b.at(x0, y0, z);
        return new Board(front, b.at(x0 + w, y0, z - depth).back(), w, h, depth);
    }

    static String metal(String name) {
        return switch (name) {
            case "chrome" -> "mat/chrome";
            case "silver" -> "mat/silver";
            case "black" -> "mat/black";
            case "walnut" -> "mat/walnut";
            case "brass" -> "mat/brass";
            default -> "mat/gold";
        };
    }

    /** 판의 테두리 틀 (앞으로 lip 만큼 나온다). */
    static void rim(DecorMesh m, Board b, String tex, float t, float lip) {
        Frame f = b.front;
        float z0 = -b.depth - 0.01f, z1 = lip;
        m.box(SOLID, f, tex, -t, -t, z0, b.w + t, 0, z1, -1, 0);
        m.box(SOLID, f, tex, -t, b.h, z0, b.w + t, b.h + t, z1, -1, 0);
        m.box(SOLID, f, tex, -t, 0, z0, 0, b.h, z1, -1, 0);
        m.box(SOLID, f, tex, b.w, 0, z0, b.w + t, b.h, z1, -1, 0);
    }

    // ------------------------------------------------------------------ 네온사인

    private static void neon(DecorEntity be, DecorMesh m, BlockState s) {
        float w = be.number("Width"), h = be.number("Height"), depth = 1.5f * PX;
        String frame = be.string("Frame"), back = be.string("Back");
        Board b = board(be, m, s, w, h, depth, metal(frame));
        switch (back) {
            case "clear" -> m.box(GLASS, b.front, "mat/white", 0, 0, -depth, w, h, 0, 0x30C8DCE8, 0);
            case "none" -> {
                // 배경이 없으면 글자를 잡아 줄 얇은 가로 막대 둘
                for (float y : new float[]{h * 0.3f, h * 0.7f}) m.box(SOLID, b.front, metal(frame), 0, y - 0.02f, -depth, w, y + 0.02f, -depth + 0.04f, -1, 0);
            }
            default -> m.box(SOLID, b.front, back.equals("metal") ? "mat/brushed" : back.equals("walnut") ? "mat/walnut" : "mat/black", 0, 0, -depth, w, h, 0, -1, 0);
        }
        if (!frame.equals("none") && !back.equals("none")) rim(m, b, metal(frame), 0.07f, 0.05f);
        letters(be, m, b.front, w, h);
        if (be.flag("DoubleSided")) letters(be, m, b.back, w, h);
    }

    private static void letters(DecorEntity be, DecorMesh m, Frame f, float w, float h) {
        int color = be.color("Color"), border = be.color("BorderColor"), speed = be.number("Speed");
        boolean rainbow = be.string("Mode").equals("rainbow");
        int mode = mode(be.string("Mode"));
        float r = be.number("Tube") * 0.011f * (float) Math.sqrt(Math.max(1, Math.min(w, h))), glow = be.number("Glow") / 100f, z = r + 0.05f;
        float pad = 0.12f * Math.min(1, h);
        String style = be.string("Border");
        if (!style.equals("none")) {
            long still = DecorMesh.anim(rainbow || mode == DecorMesh.BREATHE ? DecorMesh.BREATHE : DecorMesh.STEADY, speed, rainbow, 0);
            border(m, f, pad, w, h, z, r * 0.8f, border, glow, still);
            pad += r * 2 + 0.06f;
            if (style.equals("double")) {
                border(m, f, pad, w, h, z, r * 0.8f, color, glow, still);
                pad += r * 2 + 0.06f;
            }
        }
        // 글자: 줄마다 같은 높이, 가장 긴 줄이 폭에 맞게
        String[] lines = be.string("Text").split("\n", -1);
        List<NeonText.Line> parsed = new ArrayList<>();
        float widest = 0.01f;
        for (String l : lines) {
            NeonText.Line n = NeonText.line(l, PixelFont::glyph);
            parsed.add(n);
            widest = Math.max(widest, n.width());
        }
        float margin = Math.min(1, h) * 0.12f, room = h - pad * 2 - r * 2 - margin, size = Math.min((w - pad * 2 - r * 4 - margin * 2) / widest, room / (lines.length * 1.35f - 0.35f)) * be.number("TextSize") / 100f;
        if (size <= 0.02f) return;
        float total = size * (lines.length * 1.35f - 0.35f), y = h / 2 + total / 2 - size;
        int seen = 0;
        for (NeonText.Line l : parsed) {
            float x = w / 2 - l.width() * size / 2;
            for (NeonText.Stroke k : l.strokes()) {
                int c = k.rgb() < 0 ? color : k.rgb();
                long anim = DecorMesh.anim(mode, speed, rainbow, seen + k.index());
                float ax = x + k.x0() * size, ay = y + k.y0() * size, bx = x + k.x1() * size, by = y + k.y1() * size;
                m.tube(f, ax, ay, bx, by, z, r, argb(mix(c, 0xFFFFFF, 0.45f)), anim);
                if (glow > 0) m.glowLine(f, ax, ay, bx, by, z - r * 0.5f, r * 3 + size * 0.17f, c, glow * 0.5f, anim);
            }
            seen += l.strokes().isEmpty() ? 0 : l.strokes().getLast().index() + 1;
            y -= size * 1.35f;
        }
        // 판 전체에 은은하게 번지는 빛 (멀리서 색이 보이게)
        if (glow > 0) m.glowLine(f, w * 0.3f, h / 2, w * 0.7f, h / 2, z + r + 0.02f, h * 0.75f, color, glow * 0.16f, DecorMesh.anim(mode == DecorMesh.BLINK || mode == DecorMesh.BREATHE ? mode : DecorMesh.STEADY, speed, rainbow, 0));
    }

    /** 모서리를 깎은 네온 테두리. */
    private static void border(DecorMesh m, Frame f, float pad, float w, float h, float z, float r, int rgb, float glow, long anim) {
        float c = Math.min(0.16f, h * 0.12f), x0 = pad, y0 = pad, x1 = w - pad, y1 = h - pad;
        float[][] p = {{x0 + c, y0}, {x1 - c, y0}, {x1, y0 + c}, {x1, y1 - c}, {x1 - c, y1}, {x0 + c, y1}, {x0, y1 - c}, {x0, y0 + c}};
        for (int i = 0; i < 8; i++) {
            float[] a = p[i], b = p[(i + 1) % 8];
            m.tube(f, a[0], a[1], b[0], b[1], z, r, argb(mix(rgb, 0xFFFFFF, 0.4f)), anim);
            if (glow > 0) m.glowLine(f, a[0], a[1], b[0], b[1], z - r * 0.5f, r * 3 + 0.08f, rgb, glow * 0.45f, anim);
        }
    }

    // ------------------------------------------------------------------ 칠한 글자 (현판·입간판·이정표)

    /** 점 글꼴로 칠한 한 줄. (x, y) = 줄의 가운데, size = 글자 높이. 폭이 max 를 넘으면 줄인다. */
    static void paint(DecorMesh m, Frame f, String text, float x, float y, float size, float max, float z, int argb, long anim) {
        int w = PixelFont.width(text);
        if (w <= 0) return;
        float p = Math.min(size / 14, max / w), x0 = x - w * p / 2, top = y + 8 * p;
        PixelFont.runs(text, (px, py, n) -> m.plate(SOLID, f, "mat/white", x0 + px * p, top - (py + 1) * p, x0 + (px + n) * p, top - py * p, z, argb, anim));
    }

    private static void plaque(DecorEntity be, DecorMesh m, BlockState s) {
        float w = be.number("Width") - 0.12f, h = be.number("Height") - 0.12f, depth = 2 * PX;
        Board b = board(be, m, s, w, h, depth, "mat/walnut");
        String back = be.string("Back");
        m.box(SOLID, b.front, back.equals("walnut") ? "mat/walnut_dark" : "mat/white", 0, 0, -depth, w, h, 0, back.equals("blue") ? 0xFF1D3557 : back.equals("walnut") ? -1 : 0xFF17130F, 0);
        // 단청 테두리: 붉은 틀 안쪽에 청록 띠와 금 점
        rimmed(m, b, 0.13f, 0.06f, 0xFF9C2A1E);
        rimmed(m, b, 0.05f, 0.075f, 0xFF1F7A5C);
        Frame f = b.front;
        for (float x = 0.25f; x < w - 0.1f; x += 0.5f) for (float y : new float[]{-0.09f, h + 0.05f}) m.box(SOLID, f, "mat/gold", x - 0.025f, y, 0.06f, x + 0.025f, y + 0.04f, 0.085f, -1, 0);
        // 양쪽 귀에 구름 모양 끝
        for (int sx = 0; sx < 2; sx++) for (int sy = 0; sy < 2; sy++) {
            float x = sx == 0 ? -0.2f : w + 0.06f, y = sy == 0 ? -0.2f : h + 0.06f;
            m.box(SOLID, f, "mat/white", x, y, -depth, x + 0.14f, y + 0.14f, 0.09f, 0xFF9C2A1E, 0);
            m.box(SOLID, f, "mat/gold", x + 0.04f, y + 0.04f, 0.09f, x + 0.1f, y + 0.1f, 0.11f, -1, 0);
        }
        paintAll(be, m, b.front, w, h, 0.02f);
        if (be.flag("DoubleSided")) paintAll(be, m, b.back, w, h, 0.02f);
    }

    private static void rimmed(DecorMesh m, Board b, float t, float lip, int argb) {
        Frame f = b.front;
        float d = -b.depth - 0.012f;
        m.box(SOLID, f, "mat/white", -t, -t, d, b.w + t, 0, lip, argb, 0);
        m.box(SOLID, f, "mat/white", -t, b.h, d, b.w + t, b.h + t, lip, argb, 0);
        m.box(SOLID, f, "mat/white", -t, 0, d, 0, b.h, lip, argb, 0);
        m.box(SOLID, f, "mat/white", b.w, 0, d, b.w + t, b.h, lip, argb, 0);
    }

    private static void paintAll(DecorEntity be, DecorMesh m, Frame f, float w, float h, float z) {
        String[] lines = be.string("Text").split("\n", -1);
        float row = h * 0.86f / lines.length;
        for (int i = 0; i < lines.length; i++) {
            paint(m, f, lines[i], w / 2, h / 2 + row * ((lines.length - 1) / 2f - i), row * 0.86f, w * 0.88f, z, argb(be.color("Color")), be.flag("Lit") ? DecorMesh.GLOWING : 0);
        }
    }

    private static void aframe(DecorEntity be, DecorMesh m, BlockState s) {
        Frame b = Frame.block(DecorBlock.facing(s));
        float h = 0.98f, lean = 0.19f;
        Vector3f up = new Vector3f(b.up()).mul(h).sub(new Vector3f(b.out()).mul(lean)).normalize(), out = new Vector3f(b.right()).cross(up);
        for (int side = 0; side < 2; side++) {
            Frame base = side == 0 ? b.at(0.08f, 0, 0.5f + lean + 0.05f) : b.at(0.92f, 0, 0.5f - lean - 0.05f).back();
            Vector3f u = side == 0 ? up : new Vector3f(b.up()).mul(h).add(new Vector3f(b.out()).mul(lean)).normalize();
            Frame f = new Frame(base.ox(), base.oy(), base.oz(), base.right(), u, side == 0 ? out : new Vector3f(base.right()).cross(u));
            m.box(SOLID, f, "mat/walnut", 0, 0, -0.06f, 0.07f, 1, 0, -1, 0);
            m.box(SOLID, f, "mat/walnut", 0.77f, 0, -0.06f, 0.84f, 1, 0, -1, 0);
            m.box(SOLID, f, "mat/walnut", 0.07f, 0.93f, -0.06f, 0.77f, 1, 0, -1, 0);
            m.box(SOLID, f, "mat/walnut", 0.07f, 0.14f, -0.06f, 0.77f, 0.2f, 0, -1, 0);
            m.box(SOLID, f, "mat/chalkboard", 0.07f, 0.2f, -0.05f, 0.77f, 0.93f, -0.015f, -1, 0);
            String[] lines = be.string("Text").split("\n", -1);
            float row = 0.68f / Math.max(3, lines.length);
            for (int i = 0; i < lines.length; i++) paint(m, f, lines[i], 0.42f, 0.565f + row * ((lines.length - 1) / 2f - i), row * 0.8f, 0.64f, -0.008f, argb(be.color("Color")), 0);
        }
        m.box(SOLID, b, "mat/brass", 0.2f, 0.94f, 0.42f, 0.27f, 0.99f, 0.58f, -1, 0);
        m.box(SOLID, b, "mat/brass", 0.73f, 0.94f, 0.42f, 0.8f, 0.99f, 0.58f, -1, 0);
    }

    private static void signpost(DecorEntity be, DecorMesh m, BlockState s) {
        Direction d = DecorBlock.facing(s);
        Frame b = Frame.block(d);
        float top = 2.35f;
        m.box(SOLID, b, "mat/walnut_dark", 0.43f, 0, 0.43f, 0.57f, top, 0.57f, -1, 0);
        m.box(SOLID, b, "mat/walnut", 0.36f, 0, 0.36f, 0.64f, 0.12f, 0.64f, -1, 0);
        m.box(SOLID, b, "mat/walnut", 0.4f, top, 0.4f, 0.6f, top + 0.05f, 0.6f, -1, 0);
        m.box(SOLID, b, "mat/snow", 0.39f, top + 0.05f, 0.39f, 0.61f, top + 0.1f, 0.61f, -1, 0);
        for (int i = 1; i <= 4; i++) {
            String text = be.string("Text" + i), dir = be.string("Dir" + i);
            if (text.isEmpty()) continue;
            float y = top - 0.12f - i * 0.36f, len = 1.05f;
            // 팔은 기둥에서 가리키는 쪽으로 뻗고, 글자는 양면에 쓴다
            Direction to = switch (dir) {
                case "left" -> d.getClockWise();
                case "front" -> d;
                case "back" -> d.getOpposite();
                default -> d.getCounterClockWise();
            };
            Frame q = Frame.block(to.getClockWise());   // 가리키는 쪽이 오른쪽
            Frame f = q.at(0.5f, y, 0.57f);
            m.box(SOLID, f, "mat/walnut", -0.16f, 0, 0, len, 0.28f, 0.06f, -1, 0);
            m.box(SOLID, f, "mat/walnut", len, 0.05f, 0, len + 0.07f, 0.23f, 0.06f, -1, 0);
            m.box(SOLID, f, "mat/walnut", len + 0.07f, 0.1f, 0, len + 0.13f, 0.18f, 0.06f, -1, 0);
            m.box(SOLID, f, "mat/snow", -0.16f, 0.28f, -0.005f, len, 0.32f, 0.065f, -1, 0);
            int c = argb(be.color("Color"));
            paint(m, f, text, 0.5f, 0.14f, 0.2f, 0.96f, 0.066f, c, 0);
            paint(m, f.at(len, 0, 0).back(), text, 0.55f, 0.14f, 0.2f, 0.96f, 0.006f, c, 0);
        }
    }

    // ------------------------------------------------------------------ 줄

    private static final int[] FESTIVE = {0xFF4A3D, 0xFFC247, 0x4BE07A, 0x4AA8FF, 0xFF6FC0};

    private static int bulbColor(String color, int i) {
        return switch (color) {
            case "cool" -> 0xDCEBFF;
            case "multi" -> FESTIVE[i % FESTIVE.length];
            case "red_green" -> i % 2 == 0 ? 0xFF3A30 : 0x37D860;
            case "gold" -> 0xFFB52E;
            case "rgb" -> 0xFFFFFF;
            default -> 0xFFD694;
        };
    }

    private static boolean links(DecorLinkEntity be, DecorMesh m, ClientLevel level, ToIntFunction<BlockPos> light) {
        boolean all = true;
        BlockPos a = be.getBlockPos();
        for (DecorLinkEntity.Link l : be.links()) {
            BlockPos b = a.offset(l.to());
            BlockState bs = level.getBlockState(b);
            if (!DecorLinks.isAnchor(bs)) {
                all = false;
                continue;
            }
            CompoundTag t = l.data();
            LinkCurve c = DecorLinks.curve(BlockPos.ZERO, be.getBlockState(), l.to(), bs, t.getIntOr("Sag", 6));
            link(m, c, be.def().id.equals("rope_stanchion") ? "rope" : t.getStringOr("Kind", "lights"), t, DecorBlock.get(be.getBlockState(), "finish"),
                    p -> light.applyAsInt(BlockPos.containing(a.getX() + p[0], a.getY() + p[1], a.getZ() + p[2])));
        }
        return all;
    }

    interface LightAt {
        int at(double[] p);
    }

    static void link(DecorMesh m, LinkCurve c, String kind, CompoundTag t, String metal, LightAt light) {
        int n = c.segments();
        double[] p = c.at(0);
        String tex = kind.equals("rope") ? "mat/velvet_" + t.getStringOr("Rope", "red") : "mat/white";
        int wire = switch (t.getStringOr("Wire", "black")) { case "green" -> 0xFF1E3A24; case "white" -> 0xFFE4E0D8; default -> 0xFF16161A; };
        if (kind.equals("rope")) n = Math.max(10, n * 2);
        for (int i = 1; i <= n; i++) {
            double[] q = c.at((double) i / n);
            m.light = light.at(p);
            float ax = (float) p[0], ay = (float) p[1], az = (float) p[2], bx = (float) q[0], by = (float) q[1], bz = (float) q[2];
            if (kind.equals("rope")) {
                // 양 끝은 금속 고리로 가늘게
                boolean cap = i <= 1 || i == n;
                m.rod(SOLID, cap ? DecorVisuals.metal(metal) : tex, ax, ay, az, bx, by, bz, cap && i == 1 ? 0.02f : 0.045f, cap && i == n ? 0.02f : 0.045f, 6, -1, 0, true);
            } else {
                m.rod(SOLID, "mat/white", ax, ay, az, bx, by, bz, 0.02f, 0.02f, 4, wire, 0, false);
            }
            p = q;
        }
        if (kind.equals("rope")) return;
        if (kind.equals("garland")) garland(m, c, light);
        String color = t.getStringOr("Color", "warm"), shape = t.getStringOr("Bulb", "globe"), modeName = t.getStringOr("Mode", "steady");
        boolean rainbow = color.equals("rgb") || modeName.equals("cycle");
        int mode = mode(modeName), speed = t.getIntOr("Speed", 3), k = 0;
        float bright = t.getIntOr("Bright", 80) / 100f;
        for (double at : c.bulbs(t.getIntOr("Spacing", 10))) {
            double[] q = c.at(at);
            m.light = light.at(q);
            long anim = DecorMesh.anim(mode, speed, rainbow, k);
            bulb(m, (float) q[0], (float) q[1], (float) q[2], shape, bulbColor(color, k), wire, bright, anim, kind.equals("garland") ? 0.7f : 1);
            k++;
        }
    }

    private static final Frame WORLD = new Frame(0, 0, 0, new Vector3f(1, 0, 0), new Vector3f(0, 1, 0), new Vector3f(0, 0, 1));

    /** 전선 → 소켓 → 전구. */
    private static void bulb(DecorMesh m, float x, float y, float z, String shape, int rgb, int wire, float bright, long anim, float s) {
        Frame f = WORLD.at(x, y, z);
        m.box(SOLID, f, "mat/white", -0.022f * s, -0.07f * s, -0.022f * s, 0.022f * s, 0.018f * s, 0.022f * s, wire, 0);
        int glass = argb(mix(rgb, 0xFFFFFF, 0.35f)), tip = argb(mix(rgb, 0xFFFFFF, 0.7f));
        float cy;
        switch (shape) {
            case "candle" -> {
                m.box(SOLID, f, "mat/glass_bulb", -0.03f * s, -0.15f * s, -0.03f * s, 0.03f * s, -0.07f * s, 0.03f * s, glass, anim);
                m.box(SOLID, f, "mat/glass_bulb", -0.02f * s, -0.19f * s, -0.02f * s, 0.02f * s, -0.15f * s, 0.02f * s, tip, anim);
                cy = -0.12f * s;
            }
            case "star" -> {
                for (int i = 0; i < 5; i++) {
                    double a = Math.PI * 2 * i / 5 + Math.PI / 2;
                    m.rod(SOLID, "mat/glass_bulb", x, y - 0.15f * s, z, x + (float) Math.cos(a) * 0.085f * s, y - 0.15f * s + (float) Math.sin(a) * 0.085f * s, z, 0.034f * s, 0.004f, 4, i == 0 ? tip : glass, anim, false);
                }
                cy = -0.15f * s;
            }
            case "lantern" -> {
                m.box(SOLID, f, "mat/gold", -0.045f * s, -0.09f * s, -0.045f * s, 0.045f * s, -0.07f * s, 0.045f * s, -1, 0);
                m.box(SOLID, f, "mat/hanji", -0.075f * s, -0.23f * s, -0.075f * s, 0.075f * s, -0.09f * s, 0.075f * s, glass, anim);
                m.box(SOLID, f, "mat/gold", -0.045f * s, -0.25f * s, -0.045f * s, 0.045f * s, -0.23f * s, 0.045f * s, -1, 0);
                m.box(SOLID, f, "mat/white", -0.01f * s, -0.33f * s, -0.01f * s, 0.01f * s, -0.25f * s, 0.01f * s, argb(rgb), 0);
                cy = -0.16f * s;
            }
            default -> {
                m.box(SOLID, f, "mat/glass_bulb", -0.03f * s, -0.09f * s, -0.03f * s, 0.03f * s, -0.07f * s, 0.03f * s, glass, anim);
                m.box(SOLID, f, "mat/glass_bulb", -0.05f * s, -0.17f * s, -0.05f * s, 0.05f * s, -0.09f * s, 0.05f * s, glass, anim);
                m.box(SOLID, f, "mat/glass_bulb", -0.03f * s, -0.19f * s, -0.03f * s, 0.03f * s, -0.17f * s, 0.03f * s, tip, anim);
                cy = -0.13f * s;
            }
        }
        m.glow(x, y + cy, z, 0.34f * s, rgb, bright * 0.62f, anim);
    }

    /** 솔잎 줄기: 줄을 따라 엇갈린 잔가지 판과 붉은 열매. */
    private static void garland(DecorMesh m, LinkCurve c, LightAt light) {
        int n = Math.max(3, (int) (c.length * 6));
        for (int i = 0; i < n; i++) {
            double[] p = c.at((i + 0.5) / n), q = c.at(Math.min(1, (i + 1.5) / n));
            m.light = light.at(p);
            Vector3f d = new Vector3f((float) (q[0] - p[0]), (float) (q[1] - p[1]), (float) (q[2] - p[2])).normalize();
            if (!d.isFinite()) d.set(1, 0, 0);
            Vector3f side = Math.abs(d.y) > 0.95f ? new Vector3f(1, 0, 0) : new Vector3f(d).cross(0, 1, 0).normalize(), up = new Vector3f(side).cross(d);
            float l = 0.15f, r = 0.15f;
            for (int k = 0; k < 3; k++) {
                double a = Math.PI * k / 3 + i * 0.7;
                Vector3f v = new Vector3f(side).mul((float) Math.cos(a) * r).add(new Vector3f(up).mul((float) Math.sin(a) * r));
                float x = (float) p[0], y = (float) p[1], z = (float) p[2];
                m.quad(SOLID, new float[]{x - d.x * l + v.x, y - d.y * l + v.y, z - d.z * l + v.z, x - d.x * l - v.x, y - d.y * l - v.y, z - d.z * l - v.z,
                        x + d.x * l - v.x, y + d.y * l - v.y, z + d.z * l - v.z, x + d.x * l + v.x, y + d.y * l + v.y, z + d.z * l + v.z}, "mat/pine_sprig", 0, 0, 1, 1, -1, 0);
            }
            if (i % 4 == 1) for (int k = 0; k < 3; k++) {
                float ox = (k - 1) * 0.04f, oy = k == 1 ? 0.03f : -0.02f;
                Frame f = WORLD.at((float) p[0] + ox + side.x * 0.09f, (float) p[1] + oy + 0.02f, (float) p[2] + ox + side.z * 0.09f);
                m.box(SOLID, f, "mat/white", -0.024f, -0.024f, -0.024f, 0.024f, 0.024f, 0.024f, 0xFFC42A2A, 0);
            }
        }
    }
}
