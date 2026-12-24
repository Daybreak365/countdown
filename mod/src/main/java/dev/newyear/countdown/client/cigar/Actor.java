package dev.newyear.countdown.client.cigar;

import static dev.newyear.countdown.client.cigar.Pose.bump;
import static dev.newyear.countdown.client.cigar.Pose.mix;
import static dev.newyear.countdown.client.cigar.Pose.reach;
import static dev.newyear.countdown.client.cigar.Pose.s;

import dev.newyear.countdown.cigar.Act;
import dev.newyear.countdown.cigar.CigarPackets;
import dev.newyear.countdown.cigar.CigarPackets.StateS2C;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * 시가를 피우는 한 사람의 몸짓. 물건(시가·커터·라이터·케이스)이 길을 정하고, 손은 물건의 접촉점에서 거꾸로 풀려 따라간다.
 * 그래서 물건을 넘겨받는 순간에도 손과 물건이 떨어지지 않는다. 모든 좌표는 눈 좌표다: 1인칭은 카메라, 남은 머리에 붙는다.
 */
final class Actor {
    static final float MM = CigarView.MM, S = 1.6f;
    final int entity;
    StateS2C st;
    Act act = Act.NONE, prev = Act.NONE;
    /** 동작 안의 시각(초), 나타난 뒤의 시각. */
    float t, age;
    /** 이 동작을 시작한 게임 시각 (소수). */
    double started;
    CigarView cig;
    boolean gone;
    float goneT;
    /** 내가 먼저 움직인 뒤 흐른 시간 (0 = 서버와 맞음)과 그때의 게임 시각. */
    float guess;
    long guessFrom;
    float headK = 0.35f, steam, wick, hot, bendX, bendZ;
    /** 1인칭 자세인지 (쉬는 자리가 다르다). */
    boolean first;
    /** 다른 손의 잔에게 자리를 비켜 준 정도 (짠·마시기). */
    float aside;

    /** 한 손. grip 이 없으면 빈손. */
    static final class HandOut {
        final Pose at = new Pose();
        float[] angles = Hand.RELAX;
        boolean shown;

        void set(HandOut o) {
            at.set(o.at);
            angles = o.angles;
            shown = o.shown;
        }
    }

    // ---- 이번 프레임의 결과
    final HandOut right = new HandOut(), left = new HandOut();
    /** 시가: 쥔 자리의 자세, 제 축으로 돈 각, 쥔 자리(머리에서 mm). */
    final Pose cigar = new Pose();
    float spin, gripS;
    boolean cigarShown;
    final Pose lighter = new Pose(), cutter = new Pose(), box = new Pose(), top = new Pose();
    boolean lighterShown, cutterShown, boxShown, topShown;
    float lid, wheel, flame, close, topOff, bandOpen, drawing, breath, blowEmber;
    /** 케이스에 남은 시가 수 (지금 꺼내는 것 빼고). */
    int boxLeft;

    private final HandOut r0 = new HandOut(), l0 = new HandOut();
    private final Pose c0 = new Pose();
    private float spin0, grip0, fade = 1;
    private boolean had;
    private final int noise;
    /** 재떨이의 홈에 걸친 시가 자리 (눈 좌표, 쥔 자리 기준)와 재떨이 가운데. null 이면 재떨이 없음. */
    Pose traySlot;
    Vector3f trayMid;

    Actor(int entity) {
        this.entity = entity;
        noise = entity * 131 + 17;
    }

    boolean torchKind() {
        return (st.kit() & CigarPackets.TORCH) != 0;
    }

    /** 시가를 재떨이에 두고 빈손을 거두는 중 (서버에서는 이미 끝났다). */
    boolean leaving() {
        return gone && (act == Act.TO_TRAY || act == Act.STUB) && t < act.len;
    }

    /** 재떨이로 몸을 숙인 정도 0~1. 손보다 조금 먼저 숙이고, 손을 거두며 편다. */
    float leaning() {
        return switch (act) {
            case TO_TRAY -> s(t, 0.02f, Act.SET_DOWN - 0.25f) - s(t, Act.SET_DOWN + 0.05f, 1.75f);
            case FROM_TRAY -> s(t, 0, Act.PICK - 0.25f) - s(t, Act.PICK + 0.05f, 1.5f);
            case TAP_TRAY -> s(t, 0, 0.7f) - s(t, 1.5f, 2.15f);
            case STUB -> s(t, 0, Act.STUB_AT - 0.25f) - s(t, 2.65f, 3.35f);
            default -> 0;
        };
    }

    boolean vCut() {
        return (st.kit() & CigarPackets.VCUT) != 0;
    }

    void start(Act a, double at) {
        if (had) {
            r0.set(right);
            l0.set(left);
            c0.set(cigar);
            spin0 = spin % 6.2831855f;
            grip0 = gripS;
            fade = 0;
        }
        prev = act;
        act = a;
        started = at;
        t = 0;
    }

    // ------------------------------------------------------------------ 자세 (눈 좌표)

    private static final Pose LOW = Pose.of(0.26, -0.52, -0.34, 110, 10, -30), REST1 = Pose.of(0.195, -0.165, -0.42, 122, 20, -30), REST3 = Pose.of(0.31, -0.62, -0.30, 100, 6, -30),
            LOOK = Pose.of(0.055, -0.055, -0.33, 138, 12, -20), CUTP = Pose.of(0.085, -0.060, -0.36, 62, 4, -24), LIGHTP = Pose.of(0.105, -0.075, -0.39, 134, 6, -22),
            CHECKP = Pose.of(0.085, -0.080, -0.33, 146, 22, -26), TAPP = Pose.of(0.120, -0.125, -0.40, 120, -9, -26), NEAR = Pose.of(0.045, -0.035, -0.26, 150, 10, -14),
            BANDP = Pose.of(0.075, -0.085, -0.32, 12, 6, -20);
    private static final Pose MOUTHP = Pose.of(0.012, -0.108, -0.085, 88, -3, 40);
    private static final Pose LFREE = Pose.of(-0.30, -0.60, -0.26, 0, 0, 0), RFREE = Pose.of(0.30, -0.62, -0.24, 0, 0, 0);

    /** 개발용: 이름으로 자세를 바꾼다. */
    static void tune(String name, String v) {
        String[] a = v.split(",");
        Pose q = switch (name) {
            case "low" -> LOW;
            case "rest" -> REST1;
            case "rest3" -> REST3;
            case "look" -> LOOK;
            case "cut" -> CUTP;
            case "light" -> LIGHTP;
            case "check" -> CHECKP;
            case "tap" -> TAPP;
            case "near" -> NEAR;
            case "band" -> BANDP;
            case "box" -> BOXAT;
            case "mouth" -> MOUTHP;
            default -> null;
        };
        if (q == null) return;
        double[] d = new double[6];
        for (int i = 0; i < 6; i++) d[i] = Double.parseDouble(a[i]);
        q.set(Pose.of(d[0], d[1], d[2], d[3], d[4], d[5]));
    }

    Pose rest() {
        return first ? REST1 : REST3;
    }

    /** 문 시가: 머리가 입술 사이에 6mm 들어간다. 반환은 쥔 자리 g 의 자세. */
    Pose mouth(float g) {
        Pose m = new Pose(MOUTHP);
        if (!first) m.p.set(0.012f, -0.118f, -0.215f);
        Vector3f x = new Vector3f(1, 0, 0).rotate(m.q);
        m.p.fma((g - 6) * MM, x);
        return m;
    }

    /** 손가락이 놓일 자리: 불에서 넉넉히 떨어지고, 짧아지면 머리 쪽으로 물러난다. */
    private float hold() {
        return Math.clamp(Math.min(cig.v.length * 0.36f, cig.burn.front - 34), 22, 62);
    }

    // ------------------------------------------------------------------ 한 프레임

    void frame(float dt) {
        age += dt;
        fade = Math.min(1, fade + dt / 0.34f);
        if (gone && !leaving()) goneT += dt;
        float g = hold();
        gripS = g;
        spin = spinRest;
        cigarShown = !leaving();
        lighterShown = cutterShown = boxShown = topShown = false;
        lid = wheel = flame = close = topOff = drawing = blowEmber = 0;
        breath = 0;
        right.shown = true;
        left.shown = false;
        float[] rAngles = null;
        Pose c;
        float rFree = 0;                // 오른손이 시가를 놓은 정도
        Pose rest = rest();
        switch (act) {
            case EQUIP, STOW -> c = mix(LOW, rest, act == Act.STOW ? 1 - s(t, 0, 0.6f) : reach(t, 0, 0.62f));
            case TAKE -> {
                takeAct(g);
                smoothOut(null, 0);
                return;
            }
            case TWIRL -> {
                float in = reach(t, 0, 0.65f), out = s(t, 1.95f, 2.4f);
                c = mix(mix(rest, LOOK, in, 0.02f), CUTP, out);
                float u = s(t, 0.45f, 2.0f);
                spin = spinRest + u * 7.6f;
                rAngles = roll(Grips.cigar(rad(g)).angles(), u * 7.6f, u > 0 && u < 1 ? 1 : 0);
            }
            case CUT -> c = cutAct(g);
            case LIGHT -> {
                c = lightAct(g);
                if (shielded()) {
                    // 바깥에서는 시가를 문 채, 놓은 오른손으로 바람을 막는다. 불을 대며 뻐끔뻐끔 빤다
                    rFree = s(t, 0.62f, 1.0f) - s(t, 7.55f, 8.05f);
                    drawing = torching() * Math.max(0, (float) Math.sin((t - 2.2f) * 3.4f)) * 0.8f;
                    break;
                }
                float u = turn(t);
                spin = spinRest + u;
                rAngles = roll(Grips.cigar(rad(g)).angles(), u, bump(t, 1.8f, 2.1f, 6.7f, 6.95f));
            }
            case CHECK -> {
                c = mix(mix(LIGHTP, CHECKP, reach(t, 0, 0.45f)), rest, s(t, 1.15f, 1.7f), 0.01f);
                blowEmber = bump(t, 0.45f, 0.6f, 0.95f, 1.15f);
            }
            case DRAW -> {
                c = mix(rest, mouth(g), reach(t, 0, Act.LIPS), 0.035f);
                drawing = s(t, Act.LIPS + 0.02f, Act.LIPS + 0.35f);
            }
            case EXHALE -> {
                c = mix(mouth(g), rest, reach(t, 0.05f, 0.75f), 0.02f);
                breath = breathing(t - 0.42f, st.held());
            }
            case TO_MOUTH -> {
                c = mix(rest, mouth(g), reach(t, 0, 0.62f), 0.035f);
                rFree = s(t, 0.70f, 1.1f);
            }
            case MOUTH, MOUTH_DRAW, MOUTH_EXHALE -> {
                c = mouth(g);
                rFree = 1;
                if (act == Act.MOUTH_DRAW) drawing = s(t, 0, 0.3f);
                if (act == Act.MOUTH_EXHALE) breath = breathing(t - 0.15f, st.held()) * 0.8f;
                float k = act == Act.MOUTH_DRAW ? 0.006f : 0;
                c.q.rotateZ(k * 4 + 0.012f * Pose.noise(age * 0.9, noise));
            }
            case FROM_MOUTH -> {
                rFree = 1 - s(t, 0, 0.35f);
                c = mix(mouth(g), rest, reach(t, 0.36f, 0.9f), 0.02f);
            }
            case TAP -> {
                float in = reach(t, 0, 0.45f), out = s(t, 1.05f, 1.5f), hit = tapHit(t - Act.TAP_HIT) + 0.7f * tapHit(t - Act.TAP_HIT - 0.24f);
                c = mix(mix(rest, TAPP, in), rest, out);
                c.q.rotateZ(-0.11f * hit);
                c.p.y -= 0.004f * hit;
                float up = bump(t, 0.42f, 0.62f, Act.TAP_HIT - 0.03f, Act.TAP_HIT) + 0.8f * bump(t, Act.TAP_HIT + 0.06f, Act.TAP_HIT + 0.16f, Act.TAP_HIT + 0.21f, Act.TAP_HIT + 0.24f);
                float[] a = Grips.cigar(rad(g)).angles();
                rAngles = Hand.mix(a, tapAngles(a), up);
            }
            case TAP_TRAY -> {
                Pose over = traySlot == null ? TAPP : overTray(g, 0.030f);
                float in = reach(t, 0, 0.75f), out = s(t, 1.55f, 2.2f), hit = tapHit(t - Act.TRAY_HIT) + 0.75f * tapHit(t - Act.TRAY_HIT - 0.26f);
                c = mix(mix(rest, over, in, 0.05f), rest, out, 0.04f);
                float dip = bump(t, 0.7f, Act.TRAY_HIT, Act.TRAY_HIT + 0.05f, Act.TRAY_HIT + 0.2f) + bump(t, Act.TRAY_HIT + 0.12f, Act.TRAY_HIT + 0.26f, Act.TRAY_HIT + 0.3f, Act.TRAY_HIT + 0.45f);
                c.p.y -= 0.018f * dip;
                c.q.rotateZ(-0.05f * hit);
            }
            case INSPECT -> {
                c = mix(mix(rest, NEAR, reach(t, 0, 0.7f)), rest, s(t, 3.0f, 3.6f));
                float u = s(t, 0.6f, 1.7f) * 2.6f + s(t, 1.9f, 2.9f) * 3.7f;
                spin = spinRest + u;
                rAngles = roll(Grips.cigar(rad(g)).angles(), u, bump(t, 0.6f, 0.9f, 2.7f, 2.95f));
                c.q.rotateY(0.25f * bump(t, 1.4f, 2.1f, 2.4f, 3.0f));
            }
            case BAND -> c = bandAct(g);
            case TO_TRAY -> {
                Pose rs = traySlot == null ? TAPP : traySlot;
                c = mix(rest, rs, reach(t, 0, Act.SET_DOWN - 0.03f), 0.07f);
                rFree = s(t, Act.SET_DOWN, 1.75f);
            }
            case FROM_TRAY -> {
                Pose rs = traySlot == null ? TAPP : traySlot;
                rFree = 1 - s(t, 0, Act.PICK - 0.05f);
                c = mix(rs, rest, s(t, Act.PICK, 1.55f), 0.07f);
            }
            case STUB -> {
                Pose p = traySlot == null ? TAPP : pressTray(g);
                float in = reach(t, 0, Act.STUB_AT - 0.15f), press = s(t, Act.STUB_AT - 0.15f, Act.STUB_AT + 0.05f);
                Pose hi = new Pose(p).move(0, 0.05, 0);
                c = mix(mix(rest, hi, in, 0.05f), p, press);
                float w = bump(t, Act.STUB_AT, Act.STUB_AT + 0.2f, 2.3f, 2.5f);
                c.q.rotateY(0.16f * w * (float) Math.sin((t - Act.STUB_AT) * 9)).rotateX(0.4f * w * (float) Math.sin((t - Act.STUB_AT) * 7 + 1));
                c.p.y += 0.003f * w * (float) Math.sin((t - Act.STUB_AT) * 18);
                cig.crush = Math.max(cig.crush, 0.9f * s(t, Act.STUB_AT, 2.4f));
                rFree = s(t, 2.7f, 3.3f);
            }
            case THROW -> {
                Pose back = Pose.of(0.26, -0.16, -0.30, 40, 30, -30), fwd = Pose.of(0.16, -0.12, -0.52, 85, 5, -30);
                c = mix(mix(rest, back, s(t, 0, 0.36f)), fwd, reach(t, 0.36f, 0.62f));
                if (t > Act.THROW_AT) {
                    cigarShown = false;
                    rAngles = Hand.mix(Grips.cigar(rad(g)).angles(), Hand.OPEN, s(t, Act.THROW_AT - 0.05f, Act.THROW_AT + 0.08f));
                }
                c = mix(c, LOW, s(t, 0.8f, 1.2f));
            }
            default -> c = new Pose(rest);
        }
        if (aside > 0.001f && !act.mouth()) c = mix(c, Pose.of(0.40, -0.70, -0.26, 118, 4, -24), aside);
        if (gone && !act.mouth()) c = mix(c, LOW, s(goneT, 0, 0.35f));
        smoothOut(c, rFree);
        Grips.Grip gr = Grips.cigar(rad(gripS));
        // 손: 시가의 쥔 자리에서 거꾸로 (쓰러지는 손은 화면 밖 아래로)
        grab(right, gr, cigar, false);
        if (rAngles != null) right.angles = rAngles;
        if (rFree > 0) {
            Pose off = freeHand(false);
            boolean cup = act == Act.LIGHT;
            if (cup) off = mix(off, shield(), reach(t, 0.75f, 1.7f) - s(t, 7.0f, 7.6f));
            // 재떨이에서 거두는 손은 물건 위로 살짝 들렸다가 돌아온다
            boolean tray = act == Act.TO_TRAY || act == Act.FROM_TRAY || act == Act.STUB;
            right.at.set(mix(right.at, off, tray ? rFree * rFree : rFree, tray ? 0.10f : 0));
            right.angles = Hand.mix(right.angles, rFree < 0.35f ? Hand.OPEN : Hand.RELAX, s(rFree, 0, 0.35f));
            if (cup) right.angles = Hand.mix(right.angles, SHIELD, Math.min(rFree, s(t, 0.9f, 1.5f)));
            else if (rFree >= 0.999f) right.shown = false;
        }
        blendHands();
        had = true;
    }

    /** 왼손으로 피우는 사람은 모두 거울에 비춘다 (물건은 제 대칭면으로 되돌려 글자가 뒤집히지 않게). */
    private boolean mirrored;

    private static void flip(Pose p, int axis) {
        p.p.x = -p.p.x;
        Matrix4f m = new Matrix4f().scaling(-1, 1, 1).rotate(p.q).scale(axis == 0 ? -1 : 1, axis == 1 ? -1 : 1, axis == 2 ? -1 : 1);
        m.getNormalizedRotation(p.q);
    }

    void mirror() {
        mirrored = !mirrored;
        flip(cigar, 2);
        spin = -spin;
        flip(lighter, 2);
        flip(cutter, 1);
        flip(box, 0);
        flip(top, 0);
        HandOut k = new HandOut();
        k.set(right);
        right.set(left);
        left.set(k);
        flip(right.at, 0);
        flip(left.at, 0);
        if (traySlot != null) flip(traySlot, 2);
        if (trayMid != null) trayMid.x = -trayMid.x;
    }

    boolean leftHanded() {
        return (st.kit() & CigarPackets.LEFT) != 0;
    }

    void advance(float dt) {
        // 셈은 언제나 오른손잡이로 하고 마지막에 비춘다. 재떨이 자리는 새로 들어온 값이라 따로 비춘다
        Pose slot = traySlot == null ? null : new Pose(traySlot);
        Vector3f mid = trayMid == null ? null : new Vector3f(trayMid);
        if (mirrored) {
            traySlot = null;
            trayMid = null;
            mirror();
        }
        traySlot = slot;
        trayMid = mid;
        boolean l = leftHanded();
        if (l && slot != null) flip(slot, 2);
        if (l && mid != null) mid.x = -mid.x;
        frame(dt);
        if (l) mirror();
    }

    float spinRest;

    /** 동작이 바뀔 때 앞 자세에서 이어지게. */
    private void smoothOut(Pose c, float rFree) {
        float u = fade * fade * (3 - 2 * fade);
        if (c != null) {
            cigar.set(fade < 1 ? mix(c0, c, u) : c);
            if (fade < 1) {
                gripS = grip0 + (gripS - grip0) * u;
                float d = (float) Math.IEEEremainder(spin - spin0, Math.PI * 2);
                spin = spin - d * (1 - u);
            }
            // 숨과 잔떨림
            if (!act.mouth()) {
                cigar.p.add(0.0011f * Pose.noise(age * 0.8, noise + 1), 0.0024f * (float) Math.sin(age * 1.55) + 0.0008f * Pose.noise(age * 3.1, noise + 2), 0.0011f * Pose.noise(age * 0.7, noise + 3));
                cigar.q.rotateXYZ(0.004f * Pose.noise(age * 5.3, noise + 4), 0.010f * Pose.noise(age * 0.6, noise + 5), 0.008f * Pose.noise(age * 0.9, noise + 6) + 0.002f * Pose.noise(age * 7.7, noise + 7));
            }
        } else {
            blendHands();
            had = true;
        }
    }

    private void blendHands() {
        if (fade >= 1) return;
        float u = fade * fade * (3 - 2 * fade);
        blend(right, r0, u, false);
        blend(left, l0, u, true);
    }

    private void blend(HandOut h, HandOut from, float u, boolean lft) {
        if (!from.shown && !h.shown) return;
        Pose a = from.shown ? from.at : freeHand(lft), b = h.shown ? h.at : freeHand(lft);
        // 시가를 쥔 손은 시가와 함께 이미 섞였다
        if (!lft && from.shown && h.shown) {
            h.angles = Hand.mix(from.angles, h.angles, u);
            return;
        }
        h.at.set(mix(a, b, u));
        h.angles = Hand.mix(from.shown ? from.angles : Hand.RELAX, h.shown ? h.angles : Hand.RELAX, u);
        h.shown = true;
    }

    /** 화면 밖에서 쉬는 손 (손목 좌표: -z 손끝, +y 손등). */
    static Pose freeHand(boolean lft) {
        Pose p = new Pose(lft ? LFREE : RFREE);
        p.q.identity().rotateY(lft ? -0.25f : 0.25f).rotateX(0.35f).rotateZ(lft ? 0.9f : -0.9f);
        return p;
    }

    private float rad(float g) {
        return cig.v.radius(g);
    }

    /** 물건 obj 를 grip 으로 쥔 손. */
    static void grab(HandOut h, Grips.Grip g, Pose obj, boolean lft) {
        // 손은 1.6배로 그리므로 쥔 자리도 1.6배
        Matrix4f o = new Matrix4f().rotation(obj.q), w = g.wrist(o, lft);
        Vector3f d = w.getTranslation(new Vector3f()).mul(S);
        w.setTranslation(0, 0, 0);
        w.getNormalizedRotation(h.at.q);
        h.at.p.set(obj.p).add(d);
        h.angles = g.angles();
        h.shown = true;
    }

    /** 시가를 굴리는 손가락: 엄지와 검지가 엇갈려 민다. */
    private static float[] roll(float[] a, float u, float k) {
        if (k <= 0) return a;
        float[] o = a.clone();
        float f = u * 1.9f, w = (float) Math.sin(f), v = (float) Math.cos(f);
        o[0] += 0.10f * w * k;
        o[2] += 0.13f * v * k;
        o[4] += 0.07f * (float) Math.sin(f + 1) * k;
        o[6] += 0.10f * (float) Math.cos(f + 0.8) * k;
        o[16] -= 0.08f * w * k;
        o[18] += 0.10f * v * k;
        o[19] -= 0.09f * w * k;
        return o;
    }

    private static float[] tapAngles(float[] a) {
        float[] o = a.clone();
        o[0] -= 0.42f;
        o[2] -= 0.30f;
        o[3] -= 0.12f;
        return o;
    }

    private static float tapHit(float t) {
        return t < 0 ? 0 : (float) (Math.exp(-t * 16) * Math.cos(t * 55));
    }

    static float breathing(float t, float held) {
        float n = Act.exhale(held);
        if (t < 0 || t > n) return 0;
        float x = t / n;
        return (float) (Math.min(1, t / 0.10f) * Math.pow(1 - x, 0.7)) * (0.35f + 0.65f * Math.min(1, held / 1.6f));
    }

    // ------------------------------------------------------------------ 자르기

    private static final Pose CUTFAR = Pose.of(-0.30, -0.42, -0.34, 0, 0, 0);

    private Pose cutAct(float g) {
        Pose c = mix(mix(prev == Act.TWIRL ? CUTP : rest(), CUTP, reach(t, 0, 0.4f)), LIGHTP, s(t, 2.6f, 3.4f), 0.015f);
        cutterShown = t < 2.75f;
        close = bump(t, Act.CUT_AT - 0.17f, Act.CUT_AT, Act.CUT_AT + 0.18f, Act.CUT_AT + 0.42f);
        // 커터의 구멍 축(z)이 시가 축과 나란하고, 자르는 자리에서 왼쪽으로 비켜 있다가 머리에 끼운다
        Pose at = new Pose();
        Vector3f x = new Vector3f(1, 0, 0).rotate(c.q);
        float s0 = cig.v.cut();
        at.p.set(c.p).fma((s0 - g) * MM, x);
        at.q.set(c.q).rotateY((float) Math.PI / 2).rotateZ((vCut() ? 4.5f : 4.25f) + Grips.TUNE[0]);
        Pose pre = new Pose(at);
        pre.p.fma(-46 * MM, x).add(-0.012f, -0.012f, 0);
        Pose far = new Pose(at);
        far.p.set(CUTFAR.p);
        cutter.set(mix(mix(mix(far, pre, reach(t, 0.1f, 0.85f), 0.02f), at, s(t, 0.9f, 1.28f)), pre, s(t, 1.95f, 2.2f)));
        if (t > 2.15f) cutter.set(mix(pre, far, s(t, 2.15f, 2.75f)));
        c.p.x += 0.0025f * bump(t, Act.CUT_AT - 0.02f, Act.CUT_AT + 0.01f, Act.CUT_AT + 0.03f, Act.CUT_AT + 0.12f);
        if (cutterShown) {
            Grips.Grip gr = Grips.cutter();
            grab(left, gr, cutter, true);
            float[] a = gr.angles().clone();
            a[4] += 0.20f * close;
            a[6] += 0.12f * close;
            a[16] += 0.16f * close;
            a[19] += 0.10f * close;
            left.angles = a;
        }
        return c;
    }

    // ------------------------------------------------------------------ 불 붙이기

    /** 불 위에서 시가를 돌린 각: 손가락으로 조금씩 밀어 돌리므로 고르지 않다. */
    static float turn(float t) {
        float u = Math.clamp((t - 1.9f) / 4.9f, 0, 1);
        return (float) (u * 13.4 + 0.22 * Math.sin(u * 13.4 * 1.9) * Math.sin(Math.PI * u));
    }

    /** 토치·불꽃이 발에 닿아 있는 정도. */
    float torching() {
        return act == Act.LIGHT ? bump(t, Act.FLAME_AT_FOOT - 0.25f, Act.FLAME_AT_FOOT + 0.1f, 6.75f, 7.05f) : 0;
    }

    boolean shielded() {
        return (st.kit() & CigarPackets.SHIELD) != 0;
    }

    private static final float[] SHIELD = Hand.pose(30, -7, 28, 14, 32, -1, 30, 16, 35, 5, 32, 17, 39, 12, 34, 18, 14, 18, 14, 18, 20);

    /** 불꽃 너머에서 손바닥으로 바람을 막는 손목 자리. */
    private Pose shield() {
        Vector3f x = new Vector3f(1, 0, 0).rotate(cigar.q), f = new Vector3f(cigar.p).fma((cig.burn.end - gripS) * MM, x);
        Vector3f z = new Vector3f(0.80f, -0.52f, 0.30f).normalize(), y = new Vector3f(0.42f, 0.12f, -0.90f);
        y.fma(-y.dot(z), z).normalize();
        Pose p = new Pose();
        p.q.setFromNormalized(new org.joml.Matrix3f(new Vector3f(y).cross(z), y, z));
        p.p.set(f).fma(0.050f, y).fma(0.088f, z).add(0.002f * Pose.noise(age * 1.7, noise + 20), 0.002f * Pose.noise(age * 1.3, noise + 21), 0);
        return p;
    }

    private Pose lightAct(float g) {
        Pose c = shielded() ? mix(mix(prev == Act.CUT ? LIGHTP : rest(), mouth(g), reach(t, 0, 0.6f), 0.03f), rest(), s(t, 8.1f, 9.0f), 0.03f) : mix(prev == Act.CUT ? LIGHTP : rest(), LIGHTP, reach(t, 0, 0.6f));
        // 빙 돌리는 동안 조금 다가갔다 물러난다
        c.p.add(0, 0.002f * (float) Math.sin(t * 1.7), 0.003f * (float) Math.sin(t * 1.1 + 1));
        boolean torch = torchKind();
        lighterShown = t < 8.35f;
        Vector3f x = new Vector3f(1, 0, 0).rotate(c.q);
        Vector3f foot = new Vector3f(c.p).fma((cig.burn.end - g) * MM, x);
        // 불꽃 끝이 발의 아래쪽 가장자리를 핥는다
        Pose at = Pose.of(0, 0, 0, torch ? -28 : 24, 0, 0);
        if (torch) at.q.rotateZ(-0.55f);
        Vector3f fl = new Vector3f(torch ? -6 : 1.2f, torch ? 61.2f : 48.2f, 0).mul(MM).rotate(at.q);
        Vector3f aim = new Vector3f(foot).fma(5 * MM, x).add(0, -25 * MM, 0);
        if (torch) aim.set(foot).fma(10 * MM, x).add(-15 * MM, -17 * MM, 0);
        at.p.set(aim).sub(fl);
        // 토치 불이 둘레를 따라 돈다
        float w = torching();
        at.p.add(0.006f * w * (float) Math.sin(t * 2.3), 0.003f * w * (float) Math.sin(t * 3.1 + 1), 0.005f * w * (float) Math.cos(t * 2.3));
        Pose ready = Pose.of(-0.085, -0.215, -0.40, torch ? -20 : 14, 0, 0), far = Pose.of(-0.26, -0.50, -0.32, 0, 0, 0);
        Pose l = mix(far, ready, reach(t, 0.05f, 0.62f), 0.01f);
        l = mix(l, at, s(t, Act.FLAME_ON + 0.12f, Act.FLAME_AT_FOOT));
        l = mix(l, ready, s(t, 6.85f, 7.25f));
        l = mix(l, far, s(t, 7.65f, 8.35f));
        lighter.set(l);
        if (torch) {
            boolean press = t > 0.98f && t < Act.FLAME_OFF - 0.1f;
            lid = bump(t, 0.95f, 1.03f, Act.FLAME_OFF - 0.1f, Act.FLAME_OFF);
            flame = t > 1.05f && t < Act.FLAME_OFF - 0.05f ? Math.min(1, (t - 1.05f) / 0.06f) : 0;
            if (lighterShown) {
                grab(left, Grips.torch(false), lighter, true);
                left.angles = Hand.mix(Grips.torch(false).angles(), Grips.torch(true).angles(), lid);
            }
        } else {
            lid = s(t, 0.70f, 0.80f) - s(t, Act.FLAME_OFF, Act.FLAME_OFF + 0.09f);
            wheel = s(t, 1.06f, Act.FLAME_ON) * 2.4f;
            flame = t > Act.FLAME_ON && t < Act.FLAME_OFF + 0.05f ? Math.min(1, (t - Act.FLAME_ON) / 0.16f) : 0;
            if (lighterShown) {
                grab(left, Grips.lighter(0), lighter, true);
                float[] a = Grips.lighter(0).angles();
                a = Hand.mix(a, Grips.lighter(1).angles(), s(t, 0.68f, 0.80f));
                a = Hand.mix(a, Grips.lighter(2).angles(), s(t, 0.86f, 1.02f));
                a = Hand.mix(a, Grips.lighter(3).angles(), s(t, 1.06f, Act.FLAME_ON));
                a = Hand.mix(a, Grips.lighter(1).angles(), s(t, 7.0f, 7.3f));
                a = Hand.mix(a, Grips.lighter(0).angles(), s(t, Act.FLAME_OFF, Act.FLAME_OFF + 0.1f));
                left.angles = a;
                // 챙 하고 여닫는 손목 짓
                lighter.q.rotateZ(-0.10f * bump(t, 0.62f, 0.72f, 0.78f, 0.95f) + 0.12f * bump(t, Act.FLAME_OFF - 0.08f, Act.FLAME_OFF + 0.02f, Act.FLAME_OFF + 0.06f, Act.FLAME_OFF + 0.3f));
            }
        }
        return shielded() ? c : mix(c, Pose.of(0.10, -0.10, -0.36, 140, 14, -24), s(t, 8.2f, 9.2f));
    }

    // ------------------------------------------------------------------ 밴드

    private Pose bandAct(float g) {
        Pose c = mix(mix(rest(), BANDP, reach(t, 0, 0.6f)), rest(), s(t, 3.3f, 4.0f));
        // 오른손은 불 쪽으로 물러나 밴드를 드러낸다
        float at = cig.v.bandAt();
        gripS = g + (Math.clamp(at + 34, g, Math.max(g, cig.burn.front - 26)) - g) * bump(t, 0.1f, 0.6f, 3.2f, 3.8f);
        c.p.fma((gripS - g) * MM * 0.6f, new Vector3f(1, 0, 0).rotate(c.q));
        float peel = s(t, 1.0f, Act.BAND_OFF);
        bandOpen = Math.max(cig.bandOpen, peel);
        // 왼손: 밴드의 풀 붙은 자리를 집어 둘레를 돌며 벗긴다
        Vector3f x = new Vector3f(1, 0, 0).rotate(c.q);
        Pose b = new Pose();
        double a = 0.4 + peel * 2.4;
        Vector3f out = new Vector3f(0, (float) Math.sin(a), (float) Math.cos(a)).rotate(c.q);
        b.p.set(c.p).fma((at - gripS) * MM, x).fma((cig.v.radius(at) + 2 + peel * 10) * MM, out);
        // 손목은 왼쪽 아래, 손끝은 위로: 엄지와 검지가 종이 끝을 앞뒤에서 집어 밴드가 그대로 보인다
        Vector3f by = new Vector3f(-0.30f, -0.90f, 0).normalize(), bx = new Vector3f(0, 0, 1).rotateAxis(-peel * 0.9f, by.x, by.y, by.z);
        bx.fma(-bx.dot(by), by).normalize();
        b.q.setFromNormalized(new org.joml.Matrix3f(bx, by, new Vector3f(bx).cross(by)));
        HandOut h = new HandOut();
        grab(h, Grips.pinch(), b, true);
        Pose off = freeHand(true);
        float in = reach(t, 0.25f, 0.95f), away = s(t, Act.BAND_OFF + 0.05f, 3.5f);
        left.at.set(mix(mix(off, h.at, in), off, away));
        left.angles = Hand.mix(Hand.mix(Hand.RELAX, h.angles, s(t, 0.4f, 0.95f)), Hand.OPEN, s(t, Act.BAND_OFF + 0.05f, Act.BAND_OFF + 0.3f));
        left.shown = t < 3.5f && in > 0;
        return c;
    }

    // ------------------------------------------------------------------ 케이스에서 꺼내기

    private static final Pose BOXFAR = Pose.of(-0.18, -0.62, -0.34, 0, 0, 0), BOXAT = Pose.of(-0.035, -0.245, -0.40, 10, 4, 14);

    private void takeAct(float g) {
        boxShown = t < 4.25f;
        Pose b = mix(BOXFAR, BOXAT, reach(t, 0, 0.7f));
        b = mix(b, BOXFAR, s(t, 3.45f, 4.25f));
        box.set(b);
        if (boxShown) grab(left, Grips.box(), box, true);
        // 뚜껑: 위로 뽑아 오른쪽 아래로
        topShown = t < 2.1f;
        float pull = s(t, 1.02f, 1.42f);
        topOff = 72 * pull;
        Vector3f up = new Vector3f(0, 1, 0).rotate(b.q);
        top.set(b);
        top.p.fma(topOff * MM, up);
        Pose away = new Pose(top).move(0.30, -0.45, 0.04);
        away.q.rotateZ(-0.5f);
        top.set(mix(top, away, s(t, 1.42f, 2.05f), 0.02f));
        // 오른손: 뚜껑 윗단을 집는다
        Pose tp = new Pose(top);
        tp.p.fma(182 * MM, new Vector3f(0, 1, 0).rotate(top.q));
        tp.q.rotateZ((float) Math.PI).rotateY(1.4f).rotateX(-0.35f);
        HandOut a = new HandOut();
        grab(a, Grips.pinch(), tp, false);
        Pose off = freeHand(false);
        int slot = Math.clamp(st.slot(), 0, 2);
        boxLeft = slot;
        // 시가: 머리가 위로 꽂혀 있다
        float sl = 139.8f, out = s(t, Act.TAKE_OUT, 3.35f);
        Pose in = new Pose(b);
        in.p.fma((-23 + 23 * slot) * MM, new Vector3f(1, 0, 0).rotate(b.q)).fma((sl - 24 + 128 * out) * MM, up);
        in.q.rotateZ((float) -Math.PI / 2).rotateX(-2.0f);
        gripS = 24 + (g - 24) * s(t, 3.7f, 4.6f);
        Pose c = mix(in, rest(), s(t, 3.3f, 4.5f), 0.02f);
        cigar.set(c);
        spin = spinRest;
        HandOut h = new HandOut();
        grab(h, Grips.cigar(rad(gripS)), cigar, false);
        if (t < 2.05f) {
            float u = reach(t, 0.35f, 0.98f);
            right.at.set(mix(off, a.at, u));
            right.angles = Hand.mix(Hand.OPEN, a.angles, s(t, 0.6f, 0.98f));
        } else {
            float u = reach(t, 2.05f, Act.TAKE_OUT - 0.08f);
            Pose from = a.at;
            right.at.set(mix(from, h.at, u, 0.05f));
            right.angles = Hand.mix(Hand.mix(a.angles, Hand.OPEN, s(t, 2.0f, 2.2f)), h.angles, s(t, 2.4f, Act.TAKE_OUT - 0.03f));
        }
        right.shown = t > 0.3f;
        cigarShown = t > 0.9f;
    }

    // ------------------------------------------------------------------ 재떨이

    /** 발끝이 재떨이 가운데 위에 오는 자세. */
    private Pose overTray(float g, float high) {
        Pose p = Pose.of(0, 0, 0, 78, -24, -34);
        Vector3f x = new Vector3f(1, 0, 0).rotate(p.q);
        p.p.set(trayMid).add(0, high, 0).fma(-(cig.burn.end - g) * MM, x);
        return p;
    }

    private Pose pressTray(float g) {
        Pose p = Pose.of(0, 0, 0, 80, -48, -40);
        Vector3f x = new Vector3f(1, 0, 0).rotate(p.q);
        p.p.set(trayMid).add(0, 0.006f, 0).fma(-(cig.burn.end - g) * MM, x);
        return p;
    }
}
