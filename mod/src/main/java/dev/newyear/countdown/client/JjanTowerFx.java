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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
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
 * 넘친 샴페인은 잔 테두리에서 아래층 잔들로 흘러내리고, 탑이 다 차면 둘러앉은 사람마다 위층부터 한 잔씩 들려 자기 자리로 온다.
 * 시간표는 JjanTower, 시작 시각은 탑을 받는 자리들의 "준비 중" 시작 틱(서버가 모두 같은 틱에 시작한다).
 */
final class JjanTowerFx {
    private static final float S = (float) JjanRules.GLASS_SCALE;

    /** 지금 쌓고 있는 탑: 시작 틱, 받는 자리들(자리 번호 순, 이 순서로 잔을 받는다), 술. */
    record Tower(long start, int[] seats, JjanCatalog.Drink drink, JjanCatalog.Look look) {
        /** 탑 소리를 내는 대표 자리. */
        int leader() {
            return seats[0];
        }

        /** 이 자리가 몇 번째로 잔을 받는지 (받지 않으면 -1). */
        int rank(int seat) {
            for (int k = 0; k < seats.length; k++) if (seats[k] == seat) return k;
            return -1;
        }
    }

    private JjanTowerFx() {}

    /** 이 자리가 샴페인 타워를 받는 중인지 (새로 주문한 탑. 탑 샴페인을 채우는 건 보통 병으로 따른다). */
    static boolean receiving(JjanCatalog.Look look, JjanPackets.SeatSnap s) {
        return look != null && look.is("tower") && s.action() == JjanSession.PREPARING && s.actionLen() == JjanTower.ticks();
    }

    /** 이 테이블에서 지금 쌓는 탑 (여럿이면 먼저 시작한 것). */
    static Tower find(JjanCatalog cat, List<JjanPackets.SeatSnap> seats) {
        long start = Long.MAX_VALUE;
        for (JjanPackets.SeatSnap s : seats) if (receiving(JjanFx.look(cat, s), s)) start = Math.min(start, s.actionStart());
        return start == Long.MAX_VALUE ? null : group(cat, seats, start);
    }

    /** start 틱에 시작한 탑과 그 탑을 받는 자리들. */
    static Tower group(JjanCatalog cat, List<JjanPackets.SeatSnap> seats, long start) {
        JjanPackets.SeatSnap first = null;
        List<Integer> who = new ArrayList<>();
        for (JjanPackets.SeatSnap s : seats) {
            if (s.actionStart() != start || !receiving(JjanFx.look(cat, s), s)) continue;
            who.add(s.seat());
            if (first == null) first = s;
        }
        if (first == null) return null;
        int[] order = who.stream().mapToInt(Integer::intValue).sorted().toArray();
        return new Tower(start, order, cat.drinks().get(first.drink()), JjanFx.look(cat, first));
    }

    /** 탑을 받는 이 자리에 잔이 다 왔는지. 그 전에는 자리에 잔이 없고, 탑에서 들려 오는 잔만 보인다. */
    static boolean landed(JjanCatalog cat, List<JjanPackets.SeatSnap> seats, JjanPackets.SeatSnap s, float time) {
        Tower tw = group(cat, seats, s.actionStart());
        int k = tw == null ? -1 : tw.rank(s.seat());
        return k < 0 || (time - s.actionStart()) / 20.0 >= JjanTower.arrive(k, tw.seats().length);
    }

    /** 받는 자리마다 집어 가는 탑 잔 {층, 번호}: 위층부터, 같은 층에서는 그 사람 잔 자리 쪽 잔. */
    static int[][] picks(JjanTables.Def def, JjanTower.Place at, Tower tw) {
        double[] c = {at.x(), at.z()};
        double[][] dirs = new double[tw.seats().length][];
        for (int k = 0; k < dirs.length; k++) {
            int seat = tw.seats()[k];
            JjanTables.Seat st = seat >= 0 && seat < def.seats.size() ? def.seats.get(seat) : null;
            dirs[k] = st == null ? new double[]{0, 0} : new double[]{st.homeX() - c[0], st.homeZ() - c[1]};
        }
        return JjanTower.assign(at.levels(), dirs);
    }

    private static JjanPackets.SeatSnap snap(List<JjanPackets.SeatSnap> seats, int seat) {
        for (JjanPackets.SeatSnap s : seats) if (s.seat() == seat) return s;
        return null;
    }

    /** 각도를 잔 모양이 같아 보이는 90° 단위로 줄여 -45°..45° 로 (돌며 오다가 내려앉을 때 툭 돌지 않게). */
    private static float quarter(double angle) {
        double q = Math.PI / 2;
        return (float) (angle - Math.round(angle / q) * q);
    }

    private static final Map<JjanTables.Def, JjanTower.Place> PLACES = new IdentityHashMap<>();
    private static JjanCatalog.Glass placedFor;

    /** 잔 간격(복셀): 쿠프 잔 테두리끼리 살짝 겹치게. */
    static float pitch(JjanCatalog.Glass coupe) {
        return (float) (coupe.rimR() * 2 - 0.3);
    }

    /** 이 테이블에서 탑을 놓는 자리·층 수·크기 (테이블마다 한 번 구해 둔다). */
    static synchronized JjanTower.Place place(JjanTables.Def def, JjanCatalog.Glass coupe) {
        if (coupe != placedFor) {
            PLACES.clear();
            placedFor = coupe;
        }
        return PLACES.computeIfAbsent(def, d -> JjanTower.place(d, pitch(coupe)));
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
        JjanTower.Place at = place(def, coupe);
        double[] c = {at.x(), at.z()};
        float k = (float) at.scale() * S;
        float pitch = pitch(coupe), lift = coupe.height() - 0.8f;
        int H = coupe.height(), L = at.levels();
        int[] lut = JjanGlassMesh.lut(look);
        int alpha = look.opacity() >= 0.98 ? 255 : (int) (255 * Mth.clamp(look.opacity(), 0.24, 1.0));
        int stream = 0xBF000000 | (look.bottle().stream() & 0xFFFFFF);
        VertexConsumer translucent = buffers.getBuffer(RenderTypes.entityTranslucent(JjanTableRenderer.WHITE));
        float sec = time / 20f;
        // 받는 사람이 집어 가는 잔: 들린 뒤로는 탑에서 빠진다
        int n = tw.seats().length;
        int[][] picks = picks(def, at, tw);
        int[][] taker = new int[L][];
        for (int lv = 0; lv < L; lv++) Arrays.fill(taker[lv] = new int[JjanTower.count(lv)], -1);
        for (int q = 0; q < n; q++) if (picks[q] != null) taker[picks[q][0]][picks[q][1]] = q;

        m.pushPose();
        m.translate(c[0], def.top, c[1]);
        m.scale(k, k, k);
        // 술을 먼저, 잔 껍데기를 나중에 (유리 너머로 술이 보이게)
        for (int pass = 0; pass < 2; pass++) {
            for (int lv = L - 1; lv >= 0; lv--) {
                float a = (float) JjanTower.appear(L, lv, t);
                if (a < 0.01f) continue;
                double f = JjanTower.levelFill(L, lv, t);
                double level = coupe.level(look.fill(), f);
                float y = (L - 1 - lv) * lift;
                for (int i = 0; i < JjanTower.count(lv); i++) {
                    int q = taker[lv][i];
                    if (q >= 0 && t >= JjanTower.depart(q, n)) continue;
                    double[] p = JjanTower.spot(lv, i, pitch);
                    m.pushPose();
                    m.translate(p[0], y, p[1]);
                    m.scale(a, a, a);
                    double foam = f > 0.6 ? look.foamHeight() * (0.6 + 0.8 * (1 - f)) : 0;
                    coupe(translucent, m.last(), light, mesh, coupe, look, lut, alpha, pass, f, level, foam, sec);
                    m.popPose();
                }
            }
        }
        // 넘쳐흐르기: 위층 잔 테두리의 네 모서리에서 그 아래 잔들로
        float rim = (float) coupe.rimR() + 0.2f, d = rim * 0.7071f, w = 0.25f + Mth.sin(sec * 31f) * 0.04f;
        for (int lv = 0; lv < L - 1; lv++) {
            if (!JjanTower.overflowing(L, lv, t)) continue;
            float top = (L - 1 - lv) * lift + H - 0.4f;
            float below = (L - 2 - lv) * lift + (float) coupe.level(look.fill(), JjanTower.levelFill(L, lv + 1, t));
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
                float bottom = (float) coupe.level(look.fill(), JjanTower.levelFill(L, 0, t));
                bottom = Math.max(bottom, coupe.cavityStart()) + (L - 1) * lift;
                float sw = 0.38f + Mth.sin(sec * 40f) * 0.05f;
                JjanGlassMesh.box(translucent, m.last(), mouthX + 0.25f - sw, bottom, -sw, mouthX + 0.25f + sw, y - 0.2f, sw, stream, light);
            }
        }
        m.popPose();

        // 나눠 주기: 받는 사람마다 탑에서 잔 하나가 살짝 들려 그 사람 잔 자리로 와서 내려앉는다 (오면서 앉은 자리 잔 크기로)
        double full = coupe.level(look.fill(), 1.0);
        for (int pass = 0; pass < 2; pass++) {
            for (int q = 0; q < n; q++) {
                double u = JjanTower.carry(q, n, t);
                JjanPackets.SeatSnap s = snap(seats, tw.seats()[q]);
                if (picks[q] == null || u <= 0 || u >= 1 || s == null || s.seat() >= def.seats.size()) continue;
                int lv = picks[q][0];
                double[] p = JjanTower.spot(lv, picks[q][1], pitch), to = JjanClient.glassAt(be, s);
                double fx = c[0] + p[0] * k, fy = def.top + (L - 1 - lv) * lift * k, fz = c[1] + p[1] * k;
                // 들어 올리고(처음 12%) → 옮기고 → 내려놓는다(마지막 12%)
                float e = (float) JjanTower.smooth((u - 0.12) / 0.76);
                double hop = (0.1 + 0.06 * Math.hypot(to[0] - fx, to[2] - fz)) * JjanTower.smooth(u / 0.22) * (1 - JjanTower.smooth((u - 0.78) / 0.22));
                float size = Mth.lerp(e, k, S);
                m.pushPose();
                m.translate(Mth.lerp(e, fx, to[0]), Mth.lerp(e, fy, to[1]) + hop, Mth.lerp(e, fz, to[2]));
                m.rotate(Axis.YP.rotation(quarter(def.seats.get(s.seat()).angle()) * e));
                m.scale(size, size, size);
                coupe(translucent, m.last(), light, mesh, coupe, look, lut, alpha, pass, 1, full, look.foamHeight() * Mth.lerp(e, 0.6f, 1f), sec);
                m.popPose();
            }
        }
    }

    /** 샴페인이 든 쿠프 잔 하나: pass 0 은 술, pass 1 은 잔 (같은 반투명 버퍼에서 유리 너머로 술이 보이게). */
    private static void coupe(VertexConsumer vc, PoseStack.Pose e, int light, JjanGlassMesh mesh, JjanCatalog.Glass coupe, JjanCatalog.Look look,
                              int[] lut, int alpha, int pass, double f, double level, double foam, float sec) {
        if (pass == 0) {
            if (f > 0.02) mesh.liquid(vc, e, light, level, lut, level - coupe.cavityStart(), alpha, 0.03, foam, look.foamColor() & 0xFFFFFF, Mth.floor(sec * 2.5f), 0);
        } else {
            mesh.shell(vc, e, light, JjanGlassMesh.glassAlpha(coupe), 0, false, f > 0.02 ? level - 0.3 : -1, JjanGlassMesh.glassDim(look));
        }
    }

    /** 탑의 소리·입자: 잔 쌓는 딸깍, 코르크 펑, 콸콸, 넘치는 소리, 나눠 줄 때 반짝. JjanFx.tick 이 대표 자리에서 한 번 부른다. */
    static void sounds(ClientLevel level, JjanTableEntity be, Tower tw, long prev, long now, RandomSource rnd) {
        double a = (prev - tw.start()) / 20.0, b = (now - tw.start()) / 20.0;
        if (b < 0 || a > JjanTower.SECONDS) return;
        JjanTables.Def def = be.def();
        JjanCatalog.Glass coupe = JjanCatalog.get().glass(tw.drink().glass());
        if (coupe == null) return;
        JjanTower.Place at = place(def, coupe);
        double[] c = {at.x(), at.z()};
        float k = (float) at.scale() * S;
        float h = coupe.height();
        int L = at.levels();
        Vec3 base = JjanLayout.toWorld(be.getBlockPos(), be.facing(), c[0], def.top, c[1]);
        Vec3 top = base.add(0, (L * (h - 0.8) + 6) * k, 0);
        // 아래층부터 잔을 하나씩 쌓는 딸깍
        for (int lv = L - 1; lv >= 0; lv--) {
            double when = (L - 1 - lv) * 0.18 + 0.12;
            if (a < when && b >= when) play(level, base.add(0, (L - 1 - lv) * h * k, 0), SoundEvents.AMETHYST_CLUSTER_HIT, 0.5f, 1.6f + lv * 0.15f);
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
        for (int lv = 0; lv < L - 1; lv++) {
            if (JjanTower.overflowing(L, lv, b) && !JjanTower.overflowing(L, lv, a)) play(level, base.add(0, (L - 1 - lv) * h * k, 0), Jjan.POUR, 0.6f, 1.1f + lv * 0.1f);
        }
        if (b > JjanTower.POUR0 && b < JjanTower.POUR1 && now % 5 == 0) {
            level.addParticle(ParticleTypes.SPLASH, base.x + (rnd.nextDouble() - 0.5) * 0.6, base.y + rnd.nextDouble() * 0.6, base.z + (rnd.nextDouble() - 0.5) * 0.6, 0, 0, 0);
        }
        // 잔을 들 때 탑에서 쨍, 자리에 내려놓을 때 톡 + 보글
        int n = tw.seats().length;
        List<JjanPackets.SeatSnap> seats = be.clientSnap == null ? List.of() : be.clientSnap.seats();
        SoundEvent clink = Jjan.clink(coupe.material());
        for (int q = 0; q < n; q++) {
            double d0 = JjanTower.depart(q, n), d1 = JjanTower.arrive(q, n);
            if (a < d0 && b >= d0) play(level, top.add(0, -0.25, 0), clink, 0.22f, 1.75f + rnd.nextFloat() * 0.2f);
            JjanPackets.SeatSnap s = snap(seats, tw.seats()[q]);
            if (s != null && a < d1 && b >= d1) {
                double[] g = JjanClient.glassAt(be, s);
                Vec3 w = JjanLayout.toWorld(be.getBlockPos(), be.facing(), g[0], g[1], g[2]);
                play(level, w, clink, 0.3f, 1.2f + rnd.nextFloat() * 0.1f);
                play(level, w, Jjan.FIZZ, 0.25f, 1.3f);
            }
        }
        double done = JjanTower.arrive(n - 1, n);
        if (a < done && b >= done) {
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
