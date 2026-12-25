package dev.newyear.countdown.client;

import dev.newyear.countdown.client.fireworks.MusicClient;
import dev.newyear.countdown.decor.Decor;
import dev.newyear.countdown.decor.DecorBlock;
import dev.newyear.countdown.decor.DecorSeat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 신문지 자리: 온몸에 힘이 빠진 채 다리를 뻗고 팔을 늘어뜨려 멍하니 앉은 자세와 노래. 고개가 조금씩 떨어지다가 옅은 한숨과 함께 겨우 돌아온다.
 * 노래는 한 번에 하나만 튼다: 내가 앉으면 크게, 아니면 가까이 앉은 사람 곁에서 작게.
 */
public final class NewspaperSeat {
    /** 한 바퀴(틱): 고개가 천천히 떨어짐 → 한숨 → 겨우 되돌아옴. */
    private static final int LOOP = 400, SINK = 40, SIGH = 300;
    private static final double PX = 0.9375 / 16, NEAR = 8;
    private static Song song;
    private static int songAge;

    private NewspaperSeat() {}

    /** 이 사람이 앉은 신문지의 바닥 높이. 신문지에 앉지 않았으면 NaN. */
    private static double ground(Player p) {
        if (!(p.getVehicle() instanceof DecorSeat seat)) return Double.NaN;
        BlockPos at = seat.blockPosition();
        BlockState s = p.level().getBlockState(at);
        return s.getBlock() instanceof DecorBlock b && b.def.id.equals("newspaper_seat") ? at.getY() + 0.04 : Double.NaN;
    }

    public static boolean isSitting(Player p) {
        return !Double.isNaN(ground(p));
    }

    /** 신문지가 놓인 방향 (앉은 사람의 몸이 향할 쪽). */
    private static float facing(Player p) {
        return DecorBlock.facing(p.level().getBlockState(p.getVehicle().blockPosition())).toYRot();
    }

    /** 둘러보아도 처진 몸은 신문지 방향 그대로, 고개만 돌아간다. */
    public static void extract(Player p, AvatarRenderState st) {
        if (!isSitting(p)) return;
        float head = st.bodyRot + st.yRot;
        st.bodyRot = facing(p);
        st.yRot = Mth.clamp(Mth.wrapDegrees(head - st.bodyRot), -75f, 75f);
    }

    /** 사람마다 어긋나게: 나란히 앉아도 똑같이 움직이지 않는다. */
    private static float clock(Player p, float partial) {
        return Math.floorMod(p.level().getGameTime() + p.getUUID().hashCode() % LOOP, (long) LOOP) + partial;
    }

    public static void apply(HumanoidModel<?> m, Player p) {
        double ground = ground(p);
        if (Double.isNaN(ground)) return;
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true);
        float t = clock(p, partial), size = Math.max(0.1f, p.getScale());
        float floor = (float) (24.016 - (ground - p.getY()) / PX / size);

        float sink = SebaePose.track(t, SINK, 0, SIGH - 30, 1, SIGH + 6, 1, SIGH + 70, 0);
        float sigh = SebaePose.track(t, SIGH - 26, 0, SIGH - 4, 1, SIGH + 26, 0);
        float breath = 0.014f * Mth.sin(t / LOOP * Mth.TWO_PI * 5);

        // 상체: 허리에 힘이 없어 앞으로 구부정하게 처진다
        float hipY = floor - 2f, hipZ = 0f;
        float a = 0.47f + 0.07f * sink + breath - 0.06f * sigh;
        float neckY = hipY - 12f * Mth.cos(a) + 0.4f, neckZ = hipZ - 12f * Mth.sin(a);
        m.body.x = 0f;
        m.body.y = neckY;
        m.body.z = neckZ;
        m.body.xRot = a;
        m.body.yRot = 0f;
        m.body.zRot = 0.03f;

        // 고개: 한쪽으로 기운 채 멍하니 앞을 본다. 둘러보아도 조금만 따라 돌아간다
        m.head.x = -0.2f;
        m.head.y = neckY + 0.5f;
        m.head.z = neckZ - 0.4f;
        m.head.xRot = 0.20f + 0.36f * sink + breath - 0.08f * sigh;
        m.head.yRot = 0.4f * Mth.clamp(m.head.yRot, -1.2f, 1.2f);
        m.head.zRot = 0.13f + 0.06f * sink;

        // 다리: 앞으로 아무렇게나 뻗는다. 무릎은 조금 떠 있고 양쪽이 다르다
        for (int side = -1; side <= 1; side += 2) {
            ModelPart leg = side < 0 ? m.rightLeg : m.leftLeg;
            float fold = side < 0 ? 0.13f : 0.30f;
            leg.x = 1.95f * side;
            leg.y = hipY;
            leg.z = hipZ;
            leg.xRot = -Mth.HALF_PI - fold;
            leg.yRot = -side * (side < 0 ? 0.26f : 0.19f);
            leg.zRot = 0f;
            Limbs.bend(leg, 2f * fold);
        }

        // 팔: 처진 어깨에서 그대로 늘어져 손이 바닥에 닿는다
        float shY = neckY + 2f * Mth.cos(a) + 0.9f - 0.8f * sigh, shZ = neckZ + 2f * Mth.sin(a);
        for (int side = -1; side <= 1; side += 2) {
            ModelPart arm = side < 0 ? m.rightArm : m.leftArm;
            double[] s = {4.9 * side, shY, shZ};
            float[] r = ArmIk.solve(s, new double[]{(side < 0 ? 7.6 : 7.2) * side, floor - 1.2, shZ + (side < 0 ? 0.4 : 2.6)}, new double[]{0.3 * side, 0, 1}, side);
            arm.x = (float) s[0];
            arm.y = (float) s[1];
            arm.z = (float) s[2];
            arm.xRot = r[0];
            arm.yRot = r[1];
            arm.zRot = r[2];
            Limbs.bend(arm, r[3]);
        }
    }

    /** 이름표를 내릴 양(블록): 처진 머리 바로 위로. */
    public static float drop(Player p) {
        return isSitting(p) ? 0.28f * p.getScale() : 0f;
    }

    // ------------------------------------------------------------------ 매 틱: 입김, 노래

    public static void tick(Minecraft mc) {
        float want = 0;
        if (mc.level != null && mc.player != null) {
            for (Player p : mc.level.players()) {
                double d = p == mc.player ? 0 : p.distanceTo(mc.player);
                if (d > 32) continue;
                double ground = ground(p);
                if (Double.isNaN(ground)) continue;
                want = Math.max(want, p == mc.player ? 1f : 0.35f * (float) Math.max(0, 1 - d / NEAR));
                if (!mc.isPaused()) breathe(mc, p, ground);
            }
            if (MusicClient.holdsMusic()) want = 0;   // 불꽃 쇼의 곡이 먼저
        }
        // 다 잦아들었거나, 소리를 꺼 두어 시작하지 못했거나, 자원을 다시 읽어 끊겼으면 새로 튼다
        if (song != null && (song.isStopped() || ++songAge > 40 && !mc.getSoundManager().isActive(song))) song = null;
        if (song == null && want > 0) {
            songAge = 0;
            song = new Song();
            mc.getSoundManager().play(song);
        }
        if (song != null) song.want = want;
    }

    private static void breathe(Minecraft mc, Player p, double ground) {
        if (p == mc.player && mc.options.getCameraType().isFirstPerson()) return;
        int t = (int) clock(p, 0);
        if (t != SIGH) return;   // 옅은 한숨
        double yaw = Math.toRadians(facing(p)), fx = -Math.sin(yaw), fz = Math.cos(yaw), k = p.getScale(), f = 0.85 * k;
        small(mc, ParticleTypes.POOF, 0.2f, p.getX() + fx * f, ground + 0.70 * k, p.getZ() + fz * f, fx * 0.015, -0.002, fz * 0.015);
    }

    /** 입김은 얼굴 크기에 맞게 줄인다. */
    private static void small(Minecraft mc, ParticleOptions type, float scale, double x, double y, double z, double vx, double vy, double vz) {
        Particle q = mc.particleEngine.createParticle(type, x, y, z, vx, vy, vz);
        if (q != null) q.scale(scale);
    }

    /** 이 노래가 나오는 동안 바닐라 배경음악은 쉰다. */
    public static boolean holdsMusic() {
        return song != null && song.want > 0;
    }

    public static void clear() {
        if (song != null) song.want = 0;
    }

    private static final class Song extends AbstractTickableSoundInstance {
        /** 원하는 크기 0 ~ 1. 앉으면 1.5초에 걸쳐 커지고 일어나면 2초에 걸쳐 잦아든다. */
        private float want;

        Song() {
            super(Decor.NEWSPAPER_SONG, SoundSource.RECORDS, RandomSource.create(0));
            looping = true;
            delay = 0;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
            volume = 0.001f;
        }

        @Override
        public void tick() {
            float to = want * 0.8f;
            volume = volume < to ? Math.min(to, volume + 0.8f / 30) : Math.max(to, volume - 0.8f / 40);
            if (volume <= 0) stop();
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }
    }
}
