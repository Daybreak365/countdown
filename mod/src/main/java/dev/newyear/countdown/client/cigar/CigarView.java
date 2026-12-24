package dev.newyear.countdown.client.cigar;

import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import dev.newyear.countdown.cigar.Vitola;
import java.nio.ByteBuffer;
import java.util.SplittableRandom;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

/** 보이는 시가 한 개비: 종류·씨앗에서 정해지는 생김새와 연소 격자. 자리는 바깥에서 정한다. */
final class CigarView implements AutoCloseable {
    /** 실물 mm → 블록 (1.6배). */
    static final float MM = 0.0016f;

    final Vitola v;
    final long seed;
    final Burn burn;
    /** 머리를 잘랐는지(mm, 0 = 아직), 밴드가 벗겨진 정도(0~1, 1 넘으면 없음), 젖은 길이, 비벼 끈 정도, 재에 금이 간 정도. */
    float cut, bandOpen, wet, crush, crack;
    boolean everLit;
    /** 시가 좌표(mm, x = 머리에서 발 쪽) → 세계 좌표(블록). 카메라 자리를 뺀 것은 그릴 때 만든다. */
    final Matrix4f at = new Matrix4f();
    double x, y, z;
    private final float s0, s1, s2, oval;
    private Gpu.Tex map;
    private ByteBuffer raw;
    private short[] px;

    CigarView(Vitola v, long seed) {
        this.v = v;
        this.seed = seed;
        burn = new Burn(v.length, v.density, seed);
        SplittableRandom r = new SplittableRandom(seed * 31 + 7);
        s0 = (float) r.nextDouble();
        s1 = (float) r.nextDouble();
        s2 = (float) r.nextDouble();
        oval = (float) (0.012 + r.nextDouble() * 0.03);
    }

    private static float lin(int c, int shift) {
        return (float) Math.pow((c >> shift & 255) / 255.0, 2.2);
    }

    void upload(CommandEncoder enc) {
        if (map == null) {
            map = new Gpu.Tex("burn", Gpu.F16, burn.nx, (Burn.NT + 1) * 2);
            px = new short[map.w * map.h * 4];
            raw = MemoryUtil.memAlloc(px.length * 2);
        }
        burn.write(px);
        raw.clear();
        raw.asShortBuffer().put(px);
        enc.writeToTexture(map.tex, raw, 0, 0, 0, 0, map.w, map.h);
    }

    /** 그릴 목록에 넣는다. at/x/y/z 는 이미 정해져 있어야 한다. */
    void draw(ObjRender o, double cx, double cy, double cz, int nx, int nt, int group) {
        ObjRender.Item it = o.cigar(map, nx, nt);
        model(it.model, cx, cy, cz);
        fill(it, group);
        if (bandOpen <= 1 && burn.front > v.bandAt() + Vitola.BAND * 0.5f - 2) {
            ObjRender.Item b = o.band();
            b.model.set(it.model);
            b.set(0, v.radius(v.bandAt()) + 0.1, v.bandAt(), Vitola.BAND, bandOpen).set(1, s1 * 6.28, 0.42, 0.13, s2);
            b.set(8, group, 0, 0, 0);
        }
    }

    private void model(Matrix4f m, double cx, double cy, double cz) {
        m.translation((float) (x - cx), (float) (y - cy), (float) (z - cz)).mul(at);
    }

    private void fill(ObjRender.Item it, int group) {
        float lit = everLit ? 1 : 0;
        it.set(0, v.length, v.diameter * 0.5, cut, burn.end).set(1, v.headLen, v.point, v.footLen, v.footFrac).set(2, s0, s1, s2, oval);
        it.set(3, burn.front, burn.end, lit, 0);
        it.set(4, lin(v.wrapper, 16), lin(v.wrapper, 8), lin(v.wrapper, 0), v.oil).set(5, lin(v.ash, 16), lin(v.ash, 8), lin(v.ash, 0), 1.15 - 0.25 * (v.cohesion - 1));
        it.set(6, burn.nx, Burn.NT, 1, 0).set(7, wet, everLit || wet > 0 ? 0.6 : 0, crush, crack);
        // 시가 좌표에서 본 아래쪽 (재가 처지는 쪽)
        Vector3f dn = new Matrix4f(at).invert().transformDirection(new Vector3f(0, -1, 0)).normalize();
        it.set(8, group, dn.y, dn.z, 0);
    }

    private CigarView(CigarView o) {
        v = o.v;
        seed = o.seed;
        burn = new Burn(o.burn);
        s0 = o.s0;
        s1 = o.s1;
        s2 = o.s2;
        oval = o.oval;
        cut = o.cut;
        everLit = o.everLit;
    }

    /** 떨어져 나간 조각이 쓸 그림 (지금 모습 그대로 멈춘 복사본). */
    CigarView copy() {
        return new CigarView(this);
    }

    /** s0~s1(mm) 토막만 그린다. m = 토막 좌표(mm, 원점은 토막 가운데) → 세계 방향·배율. */
    void piece(ObjRender o, double cx, double cy, double cz, Matrix4f m, double px, double py, double pz, float a, float b, int nx, int nt, int group) {
        ObjRender.Item it = o.cigar(map, nx, nt);
        it.model.translation((float) (px - cx), (float) (py - cy), (float) (pz - cz)).mul(m).translate(-(a + b) * 0.5f, 0, 0);
        Matrix4f keep = new Matrix4f(at);
        at.set(m);
        fill(it, group);
        at.set(keep);
        it.q[3] = b;
        it.q[13] = b;
        it.q[27] = Math.max(a, 0.01f);
    }

    boolean ready() {
        return map != null;
    }

    /** 세계 좌표에서 축 위의 자리. */
    Vector3f point(float s, Vector3f out) {
        return out.set(s, 0, 0).mulPosition(at);
    }

    @Override
    public void close() {
        if (map != null) {
            map.close();
            MemoryUtil.memFree(raw);
            map = null;
        }
    }
}
