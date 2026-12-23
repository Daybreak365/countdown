package dev.newyear.countdown.client;

import dev.newyear.countdown.casino.Casino;
import dev.newyear.countdown.casino.CrashBlockEntity;
import dev.newyear.countdown.casino.CrashFlight;
import dev.newyear.countdown.casino.CrashRules;
import dev.newyear.countdown.casino.CrashTable;
import dev.newyear.countdown.casino.ZoneTableEntity;
import dev.newyear.countdown.client.fireworks.MiniShows;
import dev.newyear.countdown.fireworks.Cue;
import dev.newyear.countdown.fireworks.FwColor;
import dev.newyear.countdown.fireworks.FwLod;
import dev.newyear.countdown.fireworks.FwSink;
import dev.newyear.countdown.fireworks.Shell;
import dev.newyear.countdown.fireworks.ShellType;
import dev.newyear.countdown.fireworks.Site;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** 불꽃 크래시의 돔 속에서 타고 터지는 것: 도화선, 오르는 불꽃의 꼬리, 흘러내리는 별, 내린 사람마다의 작은 불꽃, 마지막 큰 불꽃. */
final class CrashFx implements MiniShows.Scene {
    private static final Site ORIGIN = new Site(0, 0, 0, 0);
    private static final String[] COLORS = {"red", "gold", "aqua", "purple", "green", "pink", "blue", "orange"};
    private static final int STARS = 70;

    private final CrashBlockEntity be;
    /** 지금 만들어 둔 큰 불꽃이 어느 판의 것인지. */
    private long builtAt = Long.MIN_VALUE;
    private final List<Shell> finale = new ArrayList<>();
    private final Map<UUID, Shell> outs = new HashMap<>();
    private long outsOf = Long.MIN_VALUE;
    private Rise sound;

    private CrashFx(CrashBlockEntity be) {
        this.be = be;
    }

    static CrashFx of(CrashBlockEntity be) {
        if (!(be.fx instanceof CrashFx)) be.fx = new CrashFx(be);
        return (CrashFx) be.fx;
    }

    /** 렌더러가 프레임마다 부른다. */
    void seen(double dist) {
        if (be.phase != CrashBlockEntity.OPEN && dist < 48) MiniShows.show(this);
        if (be.phase == CrashBlockEntity.FLY && dist < 14 && (sound == null || sound.isStopped())) Minecraft.getInstance().getSoundManager().play(sound = new Rise(be));
    }

    private static float hash(int n) {
        n = (n ^ n >>> 15) * 0x2C1B3C6D;
        n = (n ^ n >>> 12) * 0x297A2D39;
        return ((n ^ n >>> 15) & 0xFFFFFF) / (float) 0x1000000;
    }

    private static Shell shell(ShellType type, double y, double x, double z, double size, String color, int seed, double at) {
        Cue c = new Cue();
        c.type = type;
        c.t = at;
        c.lift = 0.3;
        c.h = (y - CrashTable.LAUNCH_Y) / CrashTable.SCALE;
        c.x = x / CrashTable.SCALE;
        c.z = z / CrashTable.SCALE;
        c.size = size;
        c.color = FwColor.named(color);
        c.seed = seed * 31L + 7;
        return Shell.build(c, ORIGIN, seed, 0, 0);
    }

    private void build() {
        if (outsOf != be.flyAt) {
            outsOf = be.flyAt;
            outs.clear();
        }
        for (ZoneTableEntity.Bet b : be.bets) {
            Integer t = be.outs.get(b.player);
            if (t == null || outs.containsKey(b.player)) continue;
            Vec3 o = be.world(0, 0, 0), at = be.world(b.x, 0, b.z);
            double k = 0.52 / CrashTable.CHIP_R, y = Math.max(CrashTable.GROUND + 0.45, CrashFlight.rocket(be.turns, be.seed, t)[1] - 0.12);
            Shell s = shell(ShellType.PEONY, y, -(at.x - o.x) * k, (at.z - o.z) * k, 9, "white", b.player.hashCode() ^ be.seed, t / 20.0);
            int rgb = RouletteRenderer.ownerColor(b.player);
            Cue c = s.cue;
            c.color = new float[]{lin(rgb >> 16), lin(rgb >> 8), lin(rgb)};
            c.count = 46;
            c.life = 1.1;
            outs.put(b.player, Shell.build(c, ORIGIN, be.seed, 0, 0));
        }
        if (be.phase != CrashBlockEntity.BURST || builtAt == be.burstAt) return;
        builtAt = be.burstAt;
        finale.clear();
        int seed = be.seed;
        // 터진 자리에서: 유리에 닿지 않게 비껴 난 만큼 작게
        double[] r = CrashFlight.rocket(be.turns, be.seed, be.flown(be.burstAt));
        Vec3 o = be.world(0, 0, 0), c = be.world(r[0], 0, r[2]);
        double y = r[1], ox = o.x - c.x, oz = c.z - o.z, k0 = Math.min(1, (CrashTable.GLASS_R * 0.96 - Math.hypot(r[0], r[2])) / 0.8);
        String color = COLORS[(seed & 0xFFFF) % COLORS.length], other = COLORS[((seed & 0xFFFF) + 3) % COLORS.length];
        switch (CrashRules.tier(be.lastCents)) {
            case 0 -> finale.add(shell(ShellType.CRACKLE, y, ox, oz, Math.min(11, (y - CrashTable.GROUND) / CrashTable.SCALE), "gold", seed, 0));
            case 1 -> {
                ShellType[] t = {ShellType.PEONY, ShellType.CHRYSANTHEMUM, ShellType.DAHLIA, ShellType.SATURN};
                finale.add(shell(t[(seed >> 4 & 0xFFF) % t.length], y, ox, oz, 27 * k0, color, seed, 0));
                finale.add(shell(ShellType.PEONY, y, ox, oz, 11, other, seed + 1, 0));
            }
            case 2 -> {
                finale.add(shell(ShellType.WILLOW, y, ox, oz, 31 * k0, "gold", seed, 0));
                finale.add(shell(ShellType.PEONY, y, ox, oz, 13, color, seed + 1, 0));
                finale.add(shell(ShellType.KAMURO, y - 0.08, ox, oz, 25 * k0, "gold", seed + 2, 0.7));
            }
            default -> {
                ShellType[] t = {ShellType.KAMURO, ShellType.PEONY, ShellType.PEONY, ShellType.DAHLIA, ShellType.PALM, ShellType.CHRYSANTHEMUM, ShellType.WILLOW};
                double[] size = {29, 14, 14, 24, 26, 27, 32}, x = {0, -0.45, 0.45, 0, 0, 0, 0};
                for (int k = 0; k < t.length; k++)
                    finale.add(shell(t[k], y - (k % 2) * 0.12, x[k], k == 1 ? 0.2 : k == 2 ? -0.2 : 0, size[k], k == 0 || k == 6 ? "gold" : COLORS[((seed & 0xFFFF) + k * 3) % COLORS.length], seed + k, CrashTable.FINALE[k] / 20.0));
            }
        }
    }

    private static float lin(int c) {
        float v = (c & 255) / 255f;
        return v * v;
    }

    private FwSink small(FwSink s) {
        Vec3 o = be.world(CrashTable.LAUNCH_X, CrashTable.LAUNCH_Y, CrashTable.LAUNCH_Z);
        return new MiniShows.Scaled(s, o.x, o.y, o.z, CrashTable.SCALE);
    }

    @Override
    public void light(FwSink s, double ticks) {
        if (be.phase == CrashBlockEntity.OPEN) return;
        build();
        FwSink k = small(s);
        for (Shell o : outs.values()) if (since(ticks) >= o.tBreak) o.collectLight(since(ticks), k);
        if (be.phase == CrashBlockEntity.FLY) {
            Vec3 r = rocket(ticks);
            s.light(r.x, r.y, r.z, 1f, 0.72f, 0.4f, ticks < be.flyAt ? 0.25f : 0.55f, 1.4f);
            return;
        }
        double e = (ticks - be.burstAt) / 20;
        for (Shell f : finale) if (e >= f.tBreak) f.collectLight(e, k);
        if (CrashRules.tier(be.lastCents) == 3) {
            // 피날레의 빛은 돔 밖까지 넘친다
            Vec3 c = be.world(0, CrashTable.HOVER_Y, 0);
            for (Shell f : finale) if (e >= f.tBreak) s.light(c.x, c.y, c.z, f.color()[0], f.color()[1], f.color()[2], (float) (0.9 * Math.exp(-(e - f.tBreak) * 1.6)), 9f);
        }
    }

    /** 떠난 뒤 흐른 초. */
    private double since(double ticks) {
        return (ticks - be.flyAt) / 20;
    }

    private Vec3 rocket(double ticks) {
        double[] r = CrashFlight.rocket(be.turns, be.seed, be.flown(ticks));
        return be.world(r[0], r[1] - 0.05, r[2]);
    }

    @Override
    public void draw(FwSink s, FwLod lod, double ticks) {
        if (be.phase == CrashBlockEntity.OPEN) return;
        build();
        FwSink k = small(s);
        for (Shell o : outs.values()) if (since(ticks) >= o.tBreak) o.collect(since(ticks), k, lod);
        double t = be.flown(ticks);
        if (be.phase == CrashBlockEntity.FLY) {
            if (ticks < be.flyAt) fuse(s, ticks);
            else {
                stars(s, t, 1, lod);
                kinks(s, t);
                tail(s, ticks, lod);
            }
            return;
        }
        double e = (ticks - be.burstAt) / 20;
        stars(s, be.flown(be.burstAt) + e * 6, Math.max(0, 1 - e / 1.5), lod);
        for (Shell f : finale) if (e >= f.tBreak) f.collect(e, k, lod);
    }

    /** 도화선: 발사통 입구에서 튀는 불티. */
    private void fuse(FwSink s, double ticks) {
        Vec3 o = be.world(0, CrashTable.LAUNCH_Y - 0.02, 0);
        s.glow(o.x, o.y, o.z, 1f, 0.8f, 0.5f, 1.2f, 0.02f);
        for (int i = 0; i < 14; i++) {
            int n = (int) Math.floor(ticks * 0.6 + i / 14.0) * 31 + i;
            double u = ticks * 0.6 + i / 14.0;
            u -= Math.floor(u);
            double a = hash(n) * Math.PI * 2, v = 0.05 + 0.07 * hash(n + 9001), up = 0.05 + 0.09 * hash(n + 77);
            s.glow(o.x + Math.cos(a) * v * u, o.y + up * u - 0.08 * u * u, o.z + Math.sin(a) * v * u, 1f, 0.7f, 0.35f, (float) (0.9 * (1 - u)), 0.006f);
        }
    }

    /** 꺾인 자리에 튀는 불티: 떨어지면 붉게, 솟구치면 금빛으로. */
    private void kinks(FwSink s, double t) {
        for (int turn : be.turns) {
            double age = (t - CrashFlight.at(turn)) / 20;
            if (age < 0 || age > 0.8) continue;
            boolean dive = CrashFlight.factor(turn) < 1;
            double[] r = CrashFlight.rocket(be.turns, be.seed, CrashFlight.at(turn));
            Vec3 o = be.world(r[0], r[1], r[2]);
            float in = (float) (1.6 * (1 - age / 0.8)), g = dive ? 0.28f : 0.82f, b = dive ? 0.16f : 0.4f;
            s.glow(o.x, o.y, o.z, 1f, g, b, in * 0.5f, (float) (0.10 + 0.16 * age));
            for (int i = 0; i < 34; i++) {
                int id = turn * 37 + i * 3;
                double a = hash(id) * Math.PI * 2, up = hash(id + 1) * 2 - 1, f = Math.sqrt(1 - up * up), v = (0.16 + 0.20 * hash(id + 2)) * (1 - Math.exp(-age * 4)), w = v * 0.8;
                double dx = Math.cos(a) * f, dz = Math.sin(a) * f, fall = 0.12 * age * age;
                s.streak(o.x + dx * w, o.y + up * w - fall, o.z + dz * w, o.x + dx * v, o.y + up * v - fall, o.z + dz * v, 1f, g, b, 0f, in, 0.006f);
            }
        }
    }

    /** 떨어질 때는 별이 위로, 솟구칠 때는 더 빨리 아래로 흐른다. */
    private double rush(double t) {
        double k = 0;
        for (int turn : be.turns) k += (CrashFlight.factor(turn) < 1 ? -0.7 : 0.6) * Math.max(0, Math.min(1, (t - CrashFlight.at(turn)) / 14));
        return k;
    }

    /** 불꽃이 다 올라간 뒤에는 별이 아래로 흘러 계속 오르는 것처럼 보인다. */
    private void stars(FwSink s, double t, double k, FwLod lod) {
        double show = Math.min(1, Math.max(0, (t - 40) / 60)) * k;
        if (show <= 0) return;
        double y0 = CrashTable.GROUND + 0.35, h = 1.62, speed = 0.010 + 0.022 * Math.min(1, t / 700), scroll = 0.010 * t + 0.011 * t * Math.min(1, t / 700) + rush(t);
        Vec3 o = be.world(0, 0, 0);
        for (int i = 0; i < STARS * Math.max(0.4f, lod.detail); i++) {
            double depth = 0.45 + 0.55 * hash(i * 7 + 1), y = hash(i * 7 + 2) * h - scroll * depth;
            y -= Math.floor(y / h) * h;
            double a = hash(i * 7 + 3) * Math.PI * 2, r = 0.28 + 0.68 * Math.sqrt(hash(i * 7 + 4));
            double wall = y + y0 > CrashTable.WALL_Y ? Math.sqrt(Math.max(0, 1 - Math.pow((y + y0 - CrashTable.WALL_Y) / CrashTable.CAP_H, 2))) : 1;
            r *= wall * 0.97;
            float in = (float) (show * (0.45 + 0.75 * hash(i * 7 + 5)) * Math.min(1, Math.min(y, h - y) / 0.22));
            double x = o.x + Math.cos(a) * r, z = o.z + Math.sin(a) * r, len = speed * depth * 1.6;
            s.streak(x, o.y + y0 + y + len, z, x, o.y + y0 + y, z, 0.75f, 0.87f, 1f, 0f, in, 0.0065f);
        }
    }

    /** 오르는 불꽃의 꼬리: 지나온 자리에 뿌린 불티가 처지며 식는다. */
    private void tail(FwSink s, double ticks, FwLod lod) {
        double sec = (ticks - be.flyAt) / 20, rate = 150 * Math.max(0.35f, lod.detail), life = 0.75;
        Vec3 head = rocket(ticks);
        float pulse = 0.85f + 0.15f * hash((int) (ticks * 3));
        s.glow(head.x, head.y, head.z, 1f, 0.78f, 0.45f, 1.5f * pulse, 0.032f);
        s.glow(head.x, head.y, head.z, 1f, 0.5f, 0.2f, 0.10f, 0.22f);
        long last = (long) Math.floor(sec * rate);
        for (long n = last; n >= 0 && n > last - rate * life; n--) {
            double age = sec - n / rate;
            if (age < 0) continue;
            int id = (int) n * 5;
            double l = life * (0.35 + 0.65 * hash(id));
            if (age > l) continue;
            Vec3 from = rocket(ticks - age * 20);
            double a = hash(id + 1) * Math.PI * 2, v = 0.045 * hash(id + 2), fall = 0.32 + 0.3 * hash(id + 3);
            double x = from.x + Math.cos(a) * v * age / l, z = from.z + Math.sin(a) * v * age / l, y = from.y - fall * age - 0.25 * age * age;
            if (y < be.getBlockPos().getY() + CrashTable.GROUND) continue;
            double u = age / l, vy = fall + 0.5 * age;
            float in = (float) ((1 - u) * (0.55 + 0.7 * hash(id + 4)));
            s.streak(x, y + vy * 0.045, z, x, y, z, 1f, (float) (0.78 - 0.42 * u), (float) (0.42 - 0.32 * u), 0f, in, 0.005f);
        }
    }

    /** 날아가는 동안 이어지는 소리: 배수가 자랄수록 높아진다. */
    private static final class Rise extends AbstractTickableSoundInstance {
        private final CrashBlockEntity be;

        Rise(CrashBlockEntity be) {
            super(Casino.CRASH_RISE, SoundSource.BLOCKS, RandomSource.create(be.seed));
            this.be = be;
            looping = true;
            delay = 0;
            volume = 0.02f;
            pitch = 0.6f;
            attenuation = SoundInstance.Attenuation.LINEAR;
            Vec3 c = be.world(0, CrashTable.HOVER_Y, 0);
            x = c.x;
            y = c.y;
            z = c.z;
        }

        @Override
        public void tick() {
            Minecraft mc = Minecraft.getInstance();
            boolean on = be.phase == CrashBlockEntity.FLY && !be.isRemoved() && mc.level == be.getLevel();
            if (!on) {
                volume *= 0.45f;
                if (volume < 0.02f) stop();
                return;
            }
            double t = be.flown(mc.level.getGameTime());
            volume += ((t < 0 ? 0.12f : 0.42f) - volume) * 0.2f;
            // 떨어지면 소리도 미끄러지듯 낮아진다
            pitch += ((float) Math.max(0.35, Math.min(2, 0.7 + 0.19 * Math.log(CrashFlight.mult(be.turns, t)) / Math.log(2))) - pitch) * 0.35f;
        }
    }
}
