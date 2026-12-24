package dev.newyear.countdown.cigar;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** 서버: 한 사람이 피우고 있는 시가. 태우고, 재를 떨어뜨리고, 동작의 차례를 정한다. */
final class CigarSession {
    final ServerPlayer p;
    CigarData d;
    boolean lit;
    Act act = Act.NONE;
    long start;
    float held;
    int kit;
    BlockPos tray = BlockPos.ZERO;
    int slot;
    /** 불 붙이기까지 이어서 하는 중. */
    boolean preparing;
    /** 케이스에서 꺼내는 중이면 케이스의 몇 번째인지, 아니면 -1. */
    int caseSlot = -1;
    /** 누르고 있는지 (동작이 끝나면 이어서 빤다). */
    boolean down;
    private long lastDraw, saved;
    private float rain;
    private float yaw, jerk;
    private Vec3 pos;
    private CigarPackets.StateS2C sent;
    private long sentAt;

    CigarSession(ServerPlayer p, CigarData d) {
        this.p = p;
        this.d = d;
        yaw = p.getYRot();
        pos = p.position();
        lastDraw = now();
    }

    ServerLevel level() {
        return p.level();
    }

    long now() {
        return level().getGameTime();
    }

    float t() {
        return (now() - start) / 20f;
    }

    void go(Act a) {
        act = a;
        start = now();
        if (a == Act.DRAW || a == Act.MOUTH_DRAW) lastDraw = start;
        send(true);
    }

    CigarPackets.StateS2C state() {
        return new CigarPackets.StateS2C(p.getId(), d, lit, act.ordinal(), start, held, kit, tray, slot);
    }

    void send(boolean force) {
        if (!force && now() - sentAt < 40) return;
        sentAt = now();
        sent = state();
        Cigars.broadcast(p, sent);
    }

    /** 가방에 있는 이 시가 (없으면 빈 것). */
    ItemStack stack() {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (s.getItem() instanceof CigarItem && CigarItem.data(s).seed() == d.seed()) return s;
        }
        return ItemStack.EMPTY;
    }

    void save() {
        ItemStack s = stack();
        if (!s.isEmpty()) s.set(Cigars.DATA, d);
        saved = now();
    }

    /** 한 틱. 끝났으면 false. */
    boolean tick() {
        if (act == Act.TAKE) return take();
        ItemStack s = stack();
        if (s.isEmpty() || !p.isAlive() || p.isSpectator()) return false;
        if (now() % 10 == 0 && !act.busy()) {
            int k = Cigars.kit(p);
            if (k != kit) {
                kit = k;
                send(true);
            }
        }
        boolean inHand = p.getMainHandItem() == s;
        float t = t();
        if (!inHand && !act.mouth() && act != Act.TO_MOUTH && act != Act.TO_TRAY && act != Act.STUB && act != Act.THROW) {
            // 다른 것을 들었다: 타고 있으면 입에 물고, 아니면 넣는다
            if (!lit) return false;
            preparing = false;
            down = false;
            go(Act.TO_MOUTH);
        }
        if (p.isSleeping() || p.isSwimming() || p.isFallFlying()) {
            if (!lit) {
                if (act != Act.IDLE) go(Act.IDLE);
            } else if (!act.mouth() && act != Act.TO_MOUTH) go(Act.TO_MOUTH);
        }
        if (act.len > 0 && t >= act.len) finish();
        else during(t);
        if (act == Act.NONE) return false;
        burn();
        if (now() - saved > 100) save();
        send(false);
        return true;
    }

    private boolean take() {
        ItemStack c = p.getMainHandItem();
        if (!(c.getItem() instanceof CigarCaseItem) || !p.isAlive()) return false;
        if (t() < act.len) return true;
        // 시가는 손에, 케이스는 가방의 빈 칸에. 그사이 가방이 찼으면 꺼내지 않는다
        if (p.getInventory().getFreeSlot() < 0) return false;
        CigarData taken = CigarCaseItem.take(c, caseSlot);
        caseSlot = -1;
        if (taken == null) return false;
        // 꺼내는 사이에 케이스 속이 바뀌었으면 보이던 시가가 아니다
        d = taken.vitola() == d.vitola() && taken.burnt() == d.burnt() ? taken.seed(d.seed()) : Cigars.unique(p, c, taken);
        ItemStack cigar = Cigars.stack(d);
        var inv = p.getInventory();
        int free = inv.getFreeSlot();
        int sel = inv.getSelectedSlot();
        inv.setItem(free, c);
        inv.setItem(sel, cigar);
        lastDraw = now();
        preparing = true;
        next();
        return true;
    }

    /** 동작이 끝났다: 다음 동작. */
    private void finish() {
        switch (act) {
            case CUT -> d = d.withCut();
            case BAND -> d = d.withoutBand();
            case LIGHT -> {
                lit = true;
                lastDraw = now();
            }
            default -> {}
        }
        save();
        switch (act) {
            case TO_MOUTH -> go(down ? Act.MOUTH_DRAW : Act.MOUTH);
            case MOUTH_EXHALE -> go(Act.MOUTH);
            case TO_TRAY, STUB, THROW, STOW -> act = Act.NONE;
            default -> next();
        }
    }

    /** 준비를 이어 하거나, 다 됐으면 손에 들고 쉰다. */
    void next() {
        if (preparing && !d.spent()) {
            if (act == Act.EQUIP || act == Act.IDLE || act == Act.TAKE) {
                if (!d.cut() && d.burnt() == 0) {
                    go(Act.TWIRL);
                    return;
                }
            }
            if (!d.cut()) {
                go(Act.CUT);
                return;
            }
            if (!lit && d.ash() > 1.5f && act != Act.TAP) {
                // 꺼진 시가에는 재를 털고 나서 다시 붙인다
                go(Act.TAP);
                return;
            }
            if (!lit) {
                go(Act.LIGHT);
                return;
            }
            if (act == Act.LIGHT) {
                go(Act.CHECK);
                return;
            }
        }
        preparing = false;
        if (down && lit) {
            held = 0;
            go(Act.DRAW);
        } else go(Act.IDLE);
    }

    private boolean done;

    private void during(float t) {
        if (act == Act.CUT && !d.cut() && t >= Act.CUT_AT) d = d.withCut();
        else if (act == Act.LIGHT && !lit && t >= Act.FLAME_OFF - 1.2f) {
            lit = true;
            lastDraw = now();
            send(true);
        } else if (act == Act.TAP && t >= Act.TAP_HIT && !done) {
            done = true;
            dropAsh(1, 0.92f);
        } else if (act == Act.TAP_TRAY && t >= Act.TRAY_HIT && !done) {
            done = true;
            AshtrayEntity a = Cigars.tray(level(), tray);
            float n = dropAsh(2, 1);
            if (a != null) a.addAsh(n, d.v());
        } else if (act == Act.TO_TRAY && t >= Act.SET_DOWN && !done) {
            done = true;
            AshtrayEntity a = Cigars.tray(level(), tray);
            if (a == null || !Cigars.reaches(p, tray, 0.4) || !a.put(new AshtrayEntity.Rest(d, lit, slot, 0))) {
                go(Act.IDLE);
                return;
            }
            stack().setCount(0);
            act = Act.NONE;
        } else if (act == Act.STUB && t >= Act.STUB_AT && !done) {
            done = true;
            lit = false;
            AshtrayEntity a = Cigars.tray(level(), tray);
            float n = dropAsh(2, 1);
            if (a != null) a.addAsh(n, d.v());
        } else if (act == Act.STUB && t >= Act.STUB.len - 0.6f) {
            AshtrayEntity a = Cigars.tray(level(), tray);
            if (a != null) a.addButt(d);
            stack().setCount(0);
            act = Act.NONE;
        } else if (act == Act.THROW && t >= Act.THROW_AT + 0.3f && !done) {
            done = true;
            stack().setCount(0);
            act = Act.NONE;
        } else if (act == Act.MOUTH_DRAW || act == Act.DRAW) {
            lastDraw = now();
            if (t > 9) release();
        }
        if (t < 0.1f) done = false;
    }

    void release() {
        down = false;
        if (act == Act.DRAW) {
            held = Math.max(0, t() - Act.LIPS);
            go(held < 0.12f ? Act.IDLE : Act.EXHALE);
        } else if (act == Act.MOUTH_DRAW) {
            held = Math.max(0, t());
            go(held < 0.12f ? Act.MOUTH : Act.MOUTH_EXHALE);
        }
    }

    float dropAsh(int why, float part) {
        float n = d.ash() * part;
        if (n < 0.4f) return 0;
        d = d.burn(d.burnt(), d.ash() - n);
        Cigars.broadcast(p, new CigarPackets.AshS2C(p.getId(), n, why));
        save();
        send(true);
        return n;
    }

    void extinguish(int why) {
        if (!lit) return;
        lit = false;
        Cigars.broadcast(p, new CigarPackets.AshS2C(p.getId(), 0, why));
        save();
        if (act == Act.DRAW || act == Act.EXHALE) go(Act.IDLE);
        else if (act == Act.MOUTH_DRAW) go(Act.MOUTH);
        else send(true);
    }

    /** 초당 타는 길이(mm). 가만히 두면 천천히, 빨면 빠르게. 로부스토가 배속 1 에서 40분쯤 간다. */
    static float rate(Vitola v, boolean drawing) {
        return v.burnRate * (drawing ? 0.42f : 0.030f) * CigarConfig.speed();
    }

    private void burn() {
        // 손의 흔들림: 고개를 홱 돌리거나 떨어져 부딪치면 재가 버티지 못한다
        float dy = Math.abs(Mth.wrapDegrees(p.getYRot() - yaw));
        double mv = pos.distanceTo(p.position());
        yaw = p.getYRot();
        pos = p.position();
        jerk = jerk * 0.6f + dy * 0.012f + (float) Math.min(1.5, mv) * (p.isSprinting() ? 0.35f : 0.10f);
        if (p.hurtTime > 0) jerk += 0.4f;
        if (!lit) return;
        boolean draw = act == Act.DRAW && t() > Act.LIPS || act == Act.MOUTH_DRAW;
        float b = rate(d.v(), draw) / 20f;
        d = d.burn(d.burnt() + b, d.ash() + b * 0.94f);
        if (d.spent()) {
            extinguish(4);
            return;
        }
        if (act.mouth() ? p.isEyeInFluid(net.minecraft.tags.FluidTags.WATER) : p.isInWater() && (p.isUnderWater() || p.isSwimming())) {
            extinguish(3);
            return;
        }
        if (level().isRainingAt(BlockPos.containing(p.getEyePosition()))) {
            rain += 0.05f;
            if (rain > 45) {
                rain = 0;
                extinguish(3);
                return;
            }
        } else rain = Math.max(0, rain - 0.02f);
        // 오래 빨지 않으면 저절로 꺼진다
        if (now() - lastDraw > CigarConfig.IDLE_OUT * 20L) {
            extinguish(5);
            return;
        }
        if (snap(level().getRandom().nextFloat(), d.ash(), d.v().cohesion, jerk)) dropAsh(0, 0.75f + 0.25f * level().getRandom().nextFloat());
    }

    /** 이번 틱에 재가 제 무게와 흔들림을 못 이기고 떨어지는지. 좋은 시가는 3cm 까지도 버틴다. */
    static boolean snap(float roll, float ash, float cohesion, float jerk) {
        float x = ash / (26f * cohesion);
        double risk = Math.pow(x, 5) * 0.0012 + Math.pow(Math.max(0, jerk - 0.10), 1.6) * x * x * 0.10;
        return ash > 4 && roll < risk;
    }
}
