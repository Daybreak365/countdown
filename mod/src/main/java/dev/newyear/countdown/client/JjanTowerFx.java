package dev.newyear.countdown.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.newyear.countdown.jjan.Jjan;
import dev.newyear.countdown.jjan.JjanCatalog;
import dev.newyear.countdown.jjan.JjanLayout;
import dev.newyear.countdown.jjan.JjanPackets;
import dev.newyear.countdown.jjan.JjanRules;
import dev.newyear.countdown.jjan.JjanSession;
import dev.newyear.countdown.jjan.JjanTableEntity;
import dev.newyear.countdown.jjan.JjanTables;
import dev.newyear.countdown.jjan.JjanTower;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * 짠 샴페인 타워 (모드 전용): 테이블 가운데에 쿠프 잔 탑(위에서부터 1 · 4 · 9 잔)을 쌓고, 병을 기울여 꼭대기에 붓는다.
 * 넘친 샴페인은 잔 테두리에서 아래층 잔들로 흘러내리고, 탑이 다 차면 맨 아래층에서 둘러앉은 사람들의 잔으로 물줄기가 날아간다.
 * 시간표는 JjanTower, 시작 시각은 탑을 받는 자리들의 "준비 중" 시작 틱(서버가 모두 같은 틱에 시작한다).
 */
final class JjanTowerFx {
    private static final float S = (float) JjanRules.GLASS_SCALE;

    /** 지금 쌓고 있는 탑: 시작 틱, 소리를 내는 대표 자리, 술. */
    record Tower(long start, int leader, JjanCatalog.Drink drink, JjanCatalog.Look look) {}

    private JjanTowerFx() {}

    /** 이 자리가 샴페인 타워를 받는 중인지 (새로 주문한 탑. 탑 샴페인을 채우는 건 보통 병으로 따른다). */
    static boolean receiving(JjanCatalog.Look look, JjanPackets.SeatSnap s) {
        return look != null && look.is("tower") && s.action() == JjanSession.PREPARING && s.actionLen() == JjanTower.ticks();
    }

    static Tower find(JjanCatalog cat, List<JjanPackets.SeatSnap> seats) {
        Tower best = null;
        for (JjanPackets.SeatSnap s : seats) {
            JjanCatalog.Look look = JjanFx.look(cat, s);
            if (!receiving(look, s)) continue;
            if (best == null || s.actionStart() < best.start() || (s.actionStart() == best.start() && s.seat() < best.leader())) {
                best = new Tower(s.actionStart(), s.seat(), cat.drinks().get(s.drink()), look);
            }
        }
        return best;
    }

    /** 탑 자리 (테이블 로컬 {x, z}): 잔 받침들의 한가운데. */
    static double[] center(JjanTables.Def def) {
        double x = 0, z = 0;
        int n = def.seats.size();
        for (JjanTables.Seat s : def.seats) {
            x += s.homeX();
            z += s.homeZ();
        }
        return n == 0 ? new double[]{0, 0} : new double[]{x / n, z / n};
    }

    /** 현재 변환은 테이블 로컬(블록). */
    static void draw(GeoBuffers buffers, PoseStack m, int light, JjanTableEntity be, JjanTables.Def def, JjanCatalog cat,
                     List<JjanPackets.SeatSnap> seats, float time) {
        Tower tw = find(cat, seats);
        if (tw == null) return;
        double t = (time - tw.start()) / 20.0;
        if (t < 0 || t > JjanTower.SECONDS) return;
        JjanCatalog.Glass coupe = cat.glass(tw.drink().glass());
        if (coupe == null) return;
        JjanCatalog.Look look = tw.look();
        JjanGlassMesh mesh = JjanGlassMesh.of(coupe);
        double[] c = center(def);
        float k = (float) JjanTower.SCALE * S;
        float pitch = (float) (coupe.rimR() * 2 - 0.3), lift = coupe.height() - 0.8f;
        int H = coupe.height(), L = JjanTower.LEVELS;
        int[] lut = JjanGlassMesh.lut(look);
        int alpha = look.opacity() >= 0.98 ? 255 : (int) (255 * Mth.clamp(look.opacity(), 0.24, 1.0));
        int stream = 0xBF000000 | (look.bottle().stream() & 0xFFFFFF);
        VertexConsumer translucent = buffers.getBuffer(RenderTypes.entityTranslucent(JjanTableRenderer.WHITE));
        float sec = time / 20f;

        m.pushPose();
        m.translate(c[0], def.top, c[1]);
        m.scale(k, k, k);
        // 술을 먼저, 잔 껍데기를 나중에 (유리 너머로 술이 보이게)
        for (int pass = 0; pass < 2; pass++) {
            for (int lv = L - 1; lv >= 0; lv--) {
                float a = (float) JjanTower.appear(lv, t);
                if (a < 0.01f) continue;
                double f = JjanTower.levelFill(lv, t);
                double level = coupe.level(look.fill(), f);
                float y = (L - 1 - lv) * lift;
                for (int i = 0; i < JjanTower.count(lv); i++) {
                    double[] p = JjanTower.spot(lv, i, pitch);
                    m.pushPose();
                    m.translate(p[0], y, p[1]);
                    m.scale(a, a, a);
                    PoseStack.Pose e = m.last();
                    if (pass == 0) {
                        if (f > 0.02) {
                            double foam = f > 0.6 ? look.foamHeight() * (0.6 + 0.8 * (1 - f)) : 0;
                            mesh.liquid(translucent, e, light, level, lut, level - coupe.cavityStart(), alpha, 0.03, foam,
                                    look.foamColor() & 0xFFFFFF, Mth.floor(sec * 2.5f), 0);
                        }
                    } else {
                        mesh.shell(translucent, e, light, JjanGlassMesh.glassAlpha(coupe), 0, false, f > 0.02 ? level - 0.3 : -1, JjanGlassMesh.glassDim(look));
                    }
                    m.popPose();
                }
            }
        }
        // 넘쳐흐르기: 위층 잔 테두리의 네 모서리에서 그 아래 잔들로
        float rim = (float) coupe.rimR() + 0.2f, d = rim * 0.7071f, w = 0.25f + Mth.sin(sec * 31f) * 0.04f;
        for (int lv = 0; lv < L - 1; lv++) {
            if (!JjanTower.overflowing(lv, t)) continue;
            float top = (L - 1 - lv) * lift + H - 0.4f;
            float below = (L - 2 - lv) * lift + (float) coupe.level(look.fill(), JjanTower.levelFill(lv + 1, t));
            for (int i = 0; i < JjanTower.count(lv); i++) {
                double[] p = JjanTower.spot(lv, i, pitch);
                for (int q = 0; q < 4; q++) {
                    float x = (float) p[0] + (q % 2 == 0 ? -d : d), z = (float) p[1] + (q < 2 ? -d : d);
                    JjanGlassMesh.box(translucent, m.last(), x - w, below, z - w, x + w, top, z + w, stream, light);
                }
            }
        }
        // 병: 옆에서 나타나 꼭대기 잔 위로 와서 기울여 붓고, 다 부으면 세워서 치운다
        float shown = (float) JjanTower.bottle(t);
        if (shown > 0.01f) {
            JjanCatalog.Bottle b = look.bottle();
            JjanCatalog.Vessel v = cat.vessels().get(b.vessel());
            float tilt = (float) JjanTower.tilt(t);
            float topY = (L - 1) * lift + H;
            float mouthX = -(float) coupe.rimR() * 0.3f, restX = -pitch * 1.4f - (float) v.maxX();
            float x = Mth.lerp(tilt, restX, mouthX);
            float y = topY + 5 + (1 - tilt) * (float) (v.maxY() - v.minY()) * 0.9f;
            m.pushPose();
            m.translate(x, y, 0);
            m.rotate(Axis.ZP.rotation((float) -v.angle() * tilt));
            m.scale(shown, shown, shown);
            JjanGlassMesh.vessel(v.glassy() ? translucent : buffers.getBuffer(RenderTypes.entityCutout(JjanTableRenderer.WHITE)), m.last(), light, v, b, v.glassy() ? 0x9E : 0xFF);
            m.popPose();
            if (JjanTower.pouring(t) && tilt > 0.85f) {
                float bottom = (float) coupe.level(look.fill(), JjanTower.levelFill(0, t));
                bottom = Math.max(bottom, coupe.cavityStart()) + (L - 1) * lift;
                float sw = 0.38f + Mth.sin(sec * 40f) * 0.05f;
                JjanGlassMesh.box(translucent, m.last(), mouthX + 0.25f - sw, bottom, -sw, mouthX + 0.25f + sw, y - 0.2f, sw, stream, light);
            }
        }
        m.popPose();

        // 나눠 주기: 맨 아래층에서 둘러앉은 사람들의 잔으로 샴페인이 포물선을 그리며 날아간다
        if (!JjanTower.serving(t)) return;
        double u = (t - JjanTower.SERVE0) / (JjanTower.SERVE1 - 0.15 - JjanTower.SERVE0);
        double head = Mth.clamp(u / 0.3, 0, 1), tail = Mth.clamp((u - 0.75) / 0.25, 0, 1);
        float r = (float) (pitch * 1.5f * k), y0 = (float) def.top + (H - 1) * k;
        float size = 0.022f;
        for (JjanPackets.SeatSnap s : seats) {
            if (!receiving(JjanFx.look(cat, s), s) || s.actionStart() != tw.start()) continue;
            JjanCatalog.Glass g = cat.glasses().get(s.glass());
            double[] at = JjanClient.glassAt(be, s);
            double dx = at[0] - c[0], dz = at[2] - c[1], len = Math.max(1e-4, Math.hypot(dx, dz));
            double sx = c[0] + dx / len * r, sz = c[1] + dz / len * r;
            double ex = at[0], ez = at[2], ey = at[1] + (g.height() - 1) * S;
            double arc = 0.25 + len * 0.18;
            for (int n = 0; n <= 18; n++) {
                double q = n / 18.0;
                if (q > head || q < tail) continue;
                double px = Mth.lerp(q, sx, ex), pz = Mth.lerp(q, sz, ez), py = Mth.lerp(q, y0, ey) + Math.sin(q * Math.PI) * arc;
                JjanGlassMesh.box(translucent, m.last(), (float) px - size, (float) py - size, (float) pz - size,
                        (float) px + size, (float) py + size, (float) pz + size, stream, light);
            }
        }
    }

    /** 탑의 소리·입자: 잔 쌓는 딸깍, 코르크 펑, 콸콸, 넘치는 소리, 나눠 줄 때 반짝. JjanFx.tick 이 대표 자리에서 한 번 부른다. */
    static void sounds(ClientLevel level, JjanTableEntity be, Tower tw, long prev, long now, RandomSource rnd) {
        double a = (prev - tw.start()) / 20.0, b = (now - tw.start()) / 20.0;
        if (b < 0 || a > JjanTower.SECONDS) return;
        JjanTables.Def def = be.def();
        double[] c = center(def);
        float k = (float) JjanTower.SCALE * S;
        JjanCatalog.Glass coupe = JjanCatalog.get().glass(tw.drink().glass());
        float h = coupe == null ? 12 : coupe.height();
        Vec3 base = JjanLayout.toWorld(be.getBlockPos(), be.facing(), c[0], def.top, c[1]);
        Vec3 top = base.add(0, (JjanTower.LEVELS * (h - 0.8) + 6) * k, 0);
        // 아래층부터 잔을 하나씩 쌓는 딸깍
        for (int lv = JjanTower.LEVELS - 1; lv >= 0; lv--) {
            double at = (JjanTower.LEVELS - 1 - lv) * 0.18 + 0.12;
            if (a < at && b >= at) play(level, base.add(0, (JjanTower.LEVELS - 1 - lv) * h * k, 0), SoundEvents.AMETHYST_CLUSTER_HIT, 0.5f, 1.6f + lv * 0.15f);
        }
        if (a < JjanTower.CORK && b >= JjanTower.CORK) {
            play(level, top, SoundEvents.FIREWORK_ROCKET_BLAST, 0.5f, 1.6f);
            play(level, top, SoundEvents.BUBBLE_POP, 0.7f, 0.8f);
            for (int i = 0; i < 6; i++) level.addParticle(ParticleTypes.POOF, top.x, top.y, top.z, (rnd.nextDouble() - 0.5) * 0.04, 0.04 + rnd.nextDouble() * 0.03, (rnd.nextDouble() - 0.5) * 0.04);
        }
        if (a < JjanTower.POUR0 && b >= JjanTower.POUR0) {
            play(level, top, Jjan.POUR, 0.9f, 0.85f);
            play(level, top, Jjan.FIZZ, 0.6f, 1.0f);
        }
        // 넘쳐서 아래층으로 흐르기 시작할 때마다 콸콸
        for (int lv = 0; lv < JjanTower.LEVELS - 1; lv++) {
            if (JjanTower.overflowing(lv, b) && !JjanTower.overflowing(lv, a)) play(level, base.add(0, (JjanTower.LEVELS - 1 - lv) * h * k, 0), Jjan.POUR, 0.6f, 1.1f + lv * 0.1f);
        }
        if (b > JjanTower.POUR0 && b < JjanTower.POUR1 && now % 5 == 0) {
            level.addParticle(ParticleTypes.SPLASH, base.x + (rnd.nextDouble() - 0.5) * 0.6, base.y + rnd.nextDouble() * 0.6, base.z + (rnd.nextDouble() - 0.5) * 0.6, 0, 0, 0);
        }
        if (a < JjanTower.SERVE0 && b >= JjanTower.SERVE0) {
            play(level, base.add(0, 0.2, 0), Jjan.POUR, 0.8f, 1.2f);
            play(level, base.add(0, 0.2, 0), Jjan.FIZZ, 0.7f, 1.1f);
        }
        if (a < JjanTower.SERVE1 && b >= JjanTower.SERVE1) {
            play(level, top, SoundEvents.AMETHYST_BLOCK_CHIME, 1.0f, 1.2f);
            play(level, top, SoundEvents.PLAYER_LEVELUP, 0.35f, 1.6f);
            for (int i = 0; i < 14; i++) {
                level.addParticle(ParticleTypes.END_ROD, base.x + (rnd.nextDouble() - 0.5) * 0.8, base.y + 0.2 + rnd.nextDouble() * 0.8,
                        base.z + (rnd.nextDouble() - 0.5) * 0.8, (rnd.nextDouble() - 0.5) * 0.02, 0.02 + rnd.nextDouble() * 0.02, (rnd.nextDouble() - 0.5) * 0.02);
            }
        }
    }

    private static void play(ClientLevel level, Vec3 at, SoundEvent e, float volume, float pitch) {
        level.playLocalSound(at.x, at.y, at.z, e, SoundSource.PLAYERS, volume, pitch, false);
    }
}
