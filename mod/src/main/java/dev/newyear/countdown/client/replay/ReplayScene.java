package dev.newyear.countdown.client.replay;

import dev.newyear.countdown.client.fireworks.FireworksClient;
import dev.newyear.countdown.fireworks.Cue;
import dev.newyear.countdown.fireworks.Shell;
import dev.newyear.countdown.mixin.WalkAnimationAccessor;
import dev.newyear.countdown.sparkler.Sparkler;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;

/**
 * 영상 한 편의 장면: 기록에서 꺼낸 엔티티를 꼭두각시(월드에 넣지 않은 클라이언트 엔티티)로 만들어 시각마다 자세를 잡고,
 * 그 구간의 불꽃 포탄을 같은 시드로 다시 만든다. 움직이지 않은 엔티티(장식)는 지금 월드의 것을 그대로 그린다.
 */
final class ReplayScene {
    /** 포탄 하나와 그 쇼의 시작 시각(초). 포탄의 시각들은 쇼 시각이므로 더하면 서버 시각이 된다. */
    /** start: 쇼가 시작한 시각(초), cut: 쇼를 멈춘 시각(초, 안 멈췄으면 무한대), instant: 소리를 거리만큼 늦추지 않음(음악 쇼). */
    record ShellAt(Shell shell, double start, double cut, boolean instant) {
        double burst() {
            return start + shell.tBreak;
        }

        double launch() {
            return start + shell.tLaunch;
        }
    }

    static final class Puppet {
        final Track track;
        final Entity entity;
        boolean visible;
        List<SynchedEntityData.DataValue<?>> data;
        ItemStack[] eq;

        Puppet(Track track, Entity entity) {
            this.track = track;
            this.entity = entity;
        }
    }

    final ReplayRecorder.Recording rec;
    final List<FireworksClient.ShowRec> shows = new ArrayList<>();
    final List<ShellAt> shells = new ArrayList<>();
    final List<Puppet> puppets = new ArrayList<>();
    private final Set<Integer> dynamic = new HashSet<>();
    private final Set<Integer> tracked = new HashSet<>();
    final Track me;
    private final double[] v = new double[9];

    /** 내 기록이 없을 때 쓸 자리 (지금 내 자리). */
    private final double[] fallback = new double[4];

    ReplayScene(ReplayRecorder.Recording rec, List<FireworksClient.ShowRec> allShows, double t0, double t1, ClientLevel level) {
        this.rec = rec;
        this.me = rec.me();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            fallback[0] = mc.player.getX();
            fallback[1] = mc.player.getY();
            fallback[2] = mc.player.getZ();
            fallback[3] = mc.player.getYRot();
        }
        for (FireworksClient.ShowRec s : allShows) {
            if (!s.dim().equals(rec.dim())) continue;
            if (s.endMs() / 1000.0 < t0 - 1 || s.startMs() / 1000.0 > t1 + 1) continue;
            shows.add(s);
            double start = s.startMs() / 1000.0;
            boolean instant = dev.newyear.countdown.client.fireworks.MusicClient.instantSound(s.script());
            for (Cue c : s.script().cues) {
                double tl = start + c.launchTime();
                if (tl > t1 + 1 || start + c.visualEnd() < t0 - 1 || tl >= s.cutSec()) continue;
                shells.add(new ShellAt(Shell.build(c, s.site(), s.seed(), s.script().windX, s.script().windZ), start, s.cutSec(), instant));
            }
        }
        double tk0 = rec.tickAt(t0), tk1 = rec.tickAt(t1);
        for (Track t : rec.tracks()) {
            tracked.add(t.id);
            if (!(t.player || t.moved)) continue;
            if (t.lastTick < tk0 - 1 || t.firstTick > tk1 + 1) continue;
            Entity e;
            try {
                e = t.player ? new RemotePlayer(level, t.profile) : t.type.create(level, EntitySpawnReason.LOAD);
            } catch (RuntimeException ex) {
                e = null;
            }
            if (e == null) continue;
            e.setId(t.id);
            if (!t.player) e.setUUID(t.uuid);
            dynamic.add(t.id);
            puppets.add(new Puppet(t, e));
        }
    }

    /** 지금 월드의 엔티티를 영상에서 숨길지: 플레이어, 기록 중 움직인 것, 기록에 없는 생물·발사체. */
    boolean hides(Entity live) {
        if (live instanceof Player) return true;
        int id = live.getId();
        if (dynamic.contains(id)) return true;
        return !tracked.contains(id) && (live instanceof LivingEntity || live instanceof Projectile);
    }

    /** 꼭두각시들을 시각 sec(초)의 자세로. */
    void pose(double sec) {
        lastSec = sec;
        double tk = rec.tickAt(sec);
        for (Puppet p : puppets) {
            Track t = p.track;
            p.visible = t.alive(tk) && t.n > 0;
            if (!p.visible) continue;
            Entity e = p.entity;
            List<SynchedEntityData.DataValue<?>> d = t.dataAt(tk);
            if (d != null && d != p.data) {
                p.data = d;
                try {
                    e.getEntityData().assignValues(d);
                } catch (RuntimeException ignored) {
                    // 버전이 달라진 값 등: 그 묶음은 건너뛴다
                }
            }
            t.at(tk, v);
            e.setPos(v[0], v[1], v[2]);
            e.xo = v[0];
            e.yo = v[1];
            e.zo = v[2];
            e.xOld = v[0];
            e.yOld = v[1];
            e.zOld = v[2];
            e.setYRot((float) v[3]);
            e.yRotO = (float) v[3];
            e.setXRot((float) v[4]);
            e.xRotO = (float) v[4];
            e.setPose(t.poseAt(tk));
            int fl = t.flagsAt(tk);
            e.setShiftKeyDown((fl & Track.CROUCH) != 0);
            e.setSprinting((fl & Track.SPRINT) != 0);
            e.setInvisible((fl & Track.INVISIBLE) != 0);
            e.tickCount = t.firstAge + (int) Math.max(0, tk - t.firstTick);
            if (e instanceof LivingEntity le) {
                le.yBodyRot = le.yBodyRotO = (float) v[5];
                le.yHeadRot = le.yHeadRotO = (float) v[6];
                WalkAnimationAccessor w = (WalkAnimationAccessor) le.walkAnimation;
                w.newyearcountdown$setPosition((float) v[7]);
                w.newyearcountdown$setSpeed((float) v[8]);
                w.newyearcountdown$setSpeedOld((float) v[8]);
                ItemStack[] eq = t.equipmentAt(tk);
                if (eq != null && eq != p.eq) {
                    p.eq = eq;
                    EquipmentSlot[] slots = Track.slots();
                    for (int i = 0; i < slots.length && i < eq.length; i++) {
                        try {
                            le.setItemSlot(slots[i], eq[i]);
                        } catch (RuntimeException ignored) {
                            // 그 엔티티에 없는 자리
                        }
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------ 화면 비우기

    /** 장면마다 빼는 꼭두각시: 카메라와 주인공 사이를 막거나 렌즈에 붙는 것. */
    private final Map<Shot, Set<Puppet>> blockers = new IdentityHashMap<>();
    private Set<Puppet> hidden = Set.of();

    /**
     * 이번에 그릴 장면을 알린다. 장면을 처음 그릴 때 그 장면 전체를 0.1초마다 훑어,
     * 한 번이라도 주인공을 가리거나 렌즈에 붙는 꼭두각시는 그 장면 내내 뺀다 (도중에 깜빡이지 않게).
     */
    void clearView(Shot s) {
        hidden = blockers.computeIfAbsent(s, this::scanBlockers);
    }

    private Set<Puppet> scanBlockers(Shot s) {
        Set<Puppet> out = new HashSet<>();
        double[] cam = new double[6], w = new double[9], sub = new double[9];
        int steps = Math.max(2, (int) Math.ceil((s.end - s.start) / 0.1));
        for (int i = 0; i <= steps; i++) {
            double t = s.start + (s.end - s.start) * i / steps;
            double tk = rec.tickAt(t);
            s.pose(t, this, cam);
            Vec3 eye = new Vec3(cam[0], cam[1], cam[2]);
            Vec3 head = null, chest = null;
            Puppet who = s.subject;
            if (who != null && who.track.n > 0 && who.track.alive(tk)) {
                who.track.at(tk, sub);
                double h = who.entity.getBbHeight();
                head = new Vec3(sub[0], sub[1] + h * 0.88, sub[2]);
                chest = new Vec3(sub[0], sub[1] + h * 0.55, sub[2]);
            }
            for (Puppet p : puppets) {
                if (p == who || out.contains(p) || p.track.n == 0 || !p.track.alive(tk)) continue;
                p.track.at(tk, w);
                double r = p.entity.getBbWidth() / 2 + 0.15, top = p.entity.getBbHeight() + 0.1;
                AABB box = new AABB(w[0] - r, w[1] - 0.05, w[2] - r, w[0] + r, w[1] + top, w[2] + r);
                if (box.inflate(0.6).contains(eye)
                        || head != null && (box.clip(eye, head).isPresent() || box.clip(eye, chest).isPresent())) {
                    out.add(p);
                }
            }
        }
        return out;
    }

    /** 보이는 꼭두각시를 그린다 (이름표 없이). */
    void submit(CameraRenderState cam, PoseStack pose, SubmitNodeCollector collector) {
        EntityRenderDispatcher d = Minecraft.getInstance().getEntityRenderDispatcher();
        for (Puppet p : puppets) {
            if (!p.visible || hidden.contains(p)) continue;
            Entity e = p.entity;
            try {
                EntityRenderState st = d.extractEntity(e, 1f);
                st.nameTag = null;
                if (st instanceof HumanoidRenderState h) h.isPassenger = (p.track.flagsAt(rec.tickAt(lastSec)) & Track.PASSENGER) != 0;
                d.submit(st, cam, e.getX() - cam.pos.x, e.getY() - cam.pos.y, e.getZ() - cam.pos.z, pose, collector);
            } catch (RuntimeException ex) {
                p.visible = false;   // 그릴 수 없는 꼭두각시는 이번 영상에서 뺀다
            }
        }
    }

    double lastSec;

    /** 스파클러를 든 보이는 꼭두각시. */
    /** 지금 보이는 사람들. */
    List<Player> cast() {
        List<Player> out = new ArrayList<>();
        for (Puppet p : puppets) if (p.visible && !hidden.contains(p) && p.entity instanceof Player pl) out.add(pl);
        return out;
    }

    List<LivingEntity> holders() {
        List<LivingEntity> out = new ArrayList<>();
        for (Puppet p : puppets) {
            if (p.visible && !hidden.contains(p) && p.entity instanceof LivingEntity le
                    && (Sparkler.litAt(le.getMainHandItem()) != 0 || Sparkler.litAt(le.getOffhandItem()) != 0)) out.add(le);
        }
        return out;
    }

    // ------------------------------------------------------------------ 감독이 묻는 것

    /** 기록한 나(카메라 주인)의 자리·방향. out: x y z yaw */
    void me(double sec, double[] out) {
        if (me == null || me.n == 0) {
            out[0] = fallback[0];
            out[1] = fallback[1];
            out[2] = fallback[2];
            out[3] = fallback[3];
            return;
        }
        double[] w = new double[9];
        me.at(rec.tickAt(sec), w);
        out[0] = w[0];
        out[1] = w[1];
        out[2] = w[2];
        out[3] = w[6] != 0 ? w[6] : w[3];
    }

    /** 기록한 나의 꼭두각시 (없으면 null). */
    Puppet mePuppet() {
        if (me == null) return null;
        for (Puppet p : puppets) if (p.track == me) return p;
        return null;
    }

    /** 시각 sec 에 있는 플레이어 꼭두각시 (기록 순). */
    List<Puppet> playersAt(double sec) {
        double tk = rec.tickAt(sec);
        List<Puppet> out = new ArrayList<>();
        for (Puppet p : puppets) if (p.track.player && p.track.alive(tk) && p.track.n > 0) out.add(p);
        return out;
    }

    /** 꼭두각시의 자리·방향. out: x y z yaw(머리) */
    void where(Puppet p, double sec, double[] out) {
        double[] w = new double[9];
        p.track.at(rec.tickAt(sec), w);
        out[0] = w[0];
        out[1] = w[1];
        out[2] = w[2];
        out[3] = w[6];
    }

    /** 그 시각에 불붙은 스파클러를 들고 있는지. */
    boolean holdsSparkler(Puppet p, double sec) {
        ItemStack[] eq = p.track.equipmentAt(rec.tickAt(sec));
        if (eq == null) return false;
        long ms = (long) (sec * 1000);
        for (int i = 0; i < Math.min(2, eq.length); i++) {
            long lit = Sparkler.litAt(eq[i]);
            if (lit != 0 && ms >= lit && ms - lit < Sparkler.BURN_MS) return true;
        }
        return false;
    }
}
