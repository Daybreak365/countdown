package dev.newyear.countdown.client.cigar;

import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.commands.RenderPassDescriptor;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.newyear.countdown.ModReg;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.util.Mth;

/**
 * 연기의 유체 계산 (GPU). 세 겹의 격자를 1/60 초 고정 걸음으로 푼다:
 * L0 은 둘레의 방 전체, L1 은 얼굴과 손 앞, L2 는 시가 끝. 안쪽 격자는 바깥 격자를 경계로 삼고, 푼 결과를 바깥으로 되돌린다.
 * 격자는 칸 단위로만 옮기므로 카메라나 손이 움직여도 연기는 세계에 그대로 남는다.
 */
final class SmokeSim implements AutoCloseable {
    static final float DT = 1f / 60f;
    static final int MAX_SRC = 16, MAX_CAP = 24, EMITTERS = 12;

    /** 연기를 내는 곳 (선분 a → b 둘레 r). 세계 좌표, 블록·초. rate 는 1초에 나오는 연기량(밀도 × 블록³). */
    static final class Source {
        double ax, ay, az, bx, by, bz;
        float r, heat, vx, vy, vz, grip, side, exhaled, steam, pulse;
    }

    /** 공기를 밀어내는 것 (손·팔·몸·잔). */
    static final class Capsule {
        double ax, ay, az, bx, by, bz;
        float r, vx, vy, vz;
        boolean solid;
    }

    /** 연기 막이 나오는 고리 (타는 끝). */
    static final class Emitter {
        double x, y, z;
        float r, ux, uy, uz, wx, wy, wz, vx, vy, vz, rise, rate;
        boolean on, reset = true, turbulent;
    }

    record Quality(int per0, int ex, int ey, int ez, int h1, int n1x, int n1y, int h2, int n2x, int n2y, int jacobi, int ages, int strands) {}

    static final Quality[] TIERS = {
            new Quality(4, 12, 8, 12, 20, 48, 56, 0, 0, 0, 12, 256, 16),
            new Quality(6, 12, 8, 12, 24, 64, 80, 56, 40, 64, 16, 384, 24),
            new Quality(8, 12, 8, 12, 32, 88, 104, 80, 48, 80, 20, 512, 32),
            new Quality(8, 16, 8, 16, 40, 112, 128, 96, 64, 96, 24, 640, 40),
            new Quality(10, 16, 10, 16, 56, 160, 176, 112, 80, 128, 30, 768, 48),
    };

    static final class Grid {
        final int nx, ny, nz, tiles, perBlock;
        final double h;
        Gpu.Tex mac, vel, velHat, velTmp, den, denHat, denTmp, curl, div, pres, presTmp, presOld;
        long ox, oy, oz;
        int sx, sy, sz;
        boolean placed;

        Grid(String n, int perBlock, int nx, int ny, int nz) {
            this.perBlock = perBlock;
            this.h = 1.0 / perBlock;
            this.nx = nx;
            this.ny = ny;
            this.nz = nz;
            this.tiles = Math.max(1, (int) Math.round(Math.sqrt((double) nz * ny / nx)));
            int w = nx * tiles, hh = ny * ((nz + tiles - 1) / tiles);
            mac = new Gpu.Tex(n + " mac", Gpu.F16, w, hh);
            vel = new Gpu.Tex(n + " vel", Gpu.F16, w, hh);
            velHat = new Gpu.Tex(n + " vel hat", Gpu.F16, w, hh);
            velTmp = new Gpu.Tex(n + " vel tmp", Gpu.F16, w, hh);
            den = new Gpu.Tex(n + " den", Gpu.F16, w, hh);
            denHat = new Gpu.Tex(n + " den hat", Gpu.F16, w, hh);
            denTmp = new Gpu.Tex(n + " den tmp", Gpu.F16, w, hh);
            curl = new Gpu.Tex(n + " curl", Gpu.F16, w, hh);
            div = new Gpu.Tex(n + " div", Gpu.F16, w, hh);
            pres = new Gpu.Tex(n + " pres", Gpu.R32, w, hh);
            presTmp = new Gpu.Tex(n + " pres tmp", Gpu.R32, w, hh);
            presOld = new Gpu.Tex(n + " pres old", Gpu.R32, w, hh);
        }

        double x() { return ox * h; }

        double y() { return oy * h; }

        double z() { return oz * h; }

        int cells() { return nx * ny * nz; }

        void clear(CommandEncoder enc) {
            for (Gpu.Tex t : new Gpu.Tex[]{mac, vel, den, pres, velHat, denHat, velTmp, denTmp, curl, div, presTmp, presOld}) t.clear(enc, 0, 0, 0, 0);
        }

        void close() {
            Gpu.close(mac, vel, velHat, velTmp, den, denHat, denTmp, curl, div, pres, presTmp, presOld);
        }
    }

    // ------------------------------------------------------------------ 파이프라인

    private static final BindGroupLayout IN_ADVECT = Gpu.layout(new String[]{"Fluid"}, "VelOld", "DenOld", "VelParent", "DenParent", "Solid", "Mac", "MacParent");
    private static final BindGroupLayout IN_CORRECT = Gpu.layout(new String[]{"Fluid"}, "VelOld", "DenOld", "VelParent", "DenParent", "Solid", "Mac", "MacParent", "VelHat", "DenHat");
    private static final BindGroupLayout IN_CURL = Gpu.layout(new String[]{"Fluid"}, "Vel");
    private static final BindGroupLayout IN_FORCE = Gpu.layout(new String[]{"Fluid"}, "Vel", "Den", "Curl", "Solid");
    private static final BindGroupLayout IN_DIV = Gpu.layout(new String[]{"Fluid"}, "Vel", "Solid", "VelParent");
    private static final BindGroupLayout IN_JACOBI = Gpu.layout(new String[]{"Fluid", "Iter"}, "Pres", "PresOld", "Div", "PresParent");
    private static final BindGroupLayout IN_PROLONG = Gpu.layout(new String[]{"Fluid"}, "PresParent");
    private static final BindGroupLayout IN_PROJECT = Gpu.layout(new String[]{"Fluid"}, "Vel", "Pres", "Div", "PresParent", "VelParent");
    private static final BindGroupLayout IN_RESTRICT = Gpu.layout(new String[]{"Fluid"}, "Vel", "Den");
    static final BindGroupLayout IN_NODES = Gpu.layout(new String[]{"Nodes"}, "Node", "NodeV", "Vel0", "Vel1", "Vel2");
    private static final BindGroupLayout IN_DEPOSIT = Gpu.layout(new String[]{"Nodes"}, "Node", "Atlas");

    private static final GpuFormat[] VD = {Gpu.F16, Gpu.F16}, V = {Gpu.F16}, P = {Gpu.R32};
    private static final RenderPipeline ADVECT = Gpu.screen("advect", "cg_advect", false, Gpu.NONE, null, VD, IN_ADVECT);
    private static final RenderPipeline CORRECT = Gpu.screen("advect_correct", "cg_advect", false, new String[]{"CORRECT"}, null, VD, IN_CORRECT);
    private static final RenderPipeline CURL = Gpu.screen("curl", "cg_curl", false, Gpu.NONE, null, V, IN_CURL);
    private static final RenderPipeline FORCE = Gpu.screen("force", "cg_force", false, Gpu.NONE, null, VD, IN_FORCE);
    private static final RenderPipeline DIV = Gpu.screen("div", "cg_div", false, Gpu.NONE, null, V, IN_DIV);
    private static final RenderPipeline JACOBI = Gpu.screen("jacobi", "cg_jacobi", false, Gpu.NONE, null, P, IN_JACOBI);
    private static final RenderPipeline PROLONG = Gpu.screen("prolong", "cg_prolong", false, Gpu.NONE, null, P, IN_PROLONG);
    private static final RenderPipeline PROJECT = Gpu.screen("project", "cg_project", false, Gpu.NONE, null, VD, IN_PROJECT);
    private static final RenderPipeline RESTRICT = Gpu.screen("restrict", "cg_restrict", false, Gpu.NONE, null, VD, IN_RESTRICT);
    private static final RenderPipeline NODES = Gpu.screen("nodes", "cg_nodes", false, Gpu.NONE, null, new GpuFormat[]{GpuFormat.RGBA32_FLOAT, Gpu.F16}, IN_NODES);
    private static final RenderPipeline[] DEPOSIT = {deposit(0), deposit(1)};

    private static RenderPipeline deposit(int level) {
        return RenderPipelines.register(RenderPipeline.builder(RenderPipelines.GLOBALS_SNIPPET).withBindGroupLayout(IN_DEPOSIT)
                .withLocation(ModReg.id("pipeline/cigar_deposit" + level)).withVertexShader(ModReg.id("core/cg_deposit")).withFragmentShader(ModReg.id("core/cg_deposit"))
                .withShaderDefine("LEVEL", level).withPrimitiveTopology(PrimitiveTopology.POINTS)
                .withColorTargetState(new ColorTargetState(Optional.of(Gpu.ADD), Gpu.F16, ColorTargetState.WRITE_ALL)).build());
    }

    static void init() {}

    // ------------------------------------------------------------------ 상태

    final int tier;
    /** 가볍게 하는 정도 (0~1). */
    float ease;
    /** 비가 오는 정도: 트인 곳에서는 빗방울이 연기를 씻어 내린다. */
    float rain;
    final Quality q;
    final Grid[] g;
    final SmokeWalls walls;
    final Emitter[] emitters = new Emitter[EMITTERS];
    Gpu.Tex node, nodeTmp, nodeV, nodeVTmp;
    double nox, noy, noz;
    private double rebX, rebY, rebZ;
    private boolean nodesPlaced;
    int head;
    boolean cleared;
    private int frame;
    float simTime;
    /** 마지막 걸음에서 지금까지 남은 시간 (막을 그 만큼 앞당겨 그린다). */
    float rest;
    private float acc;
    private final Gpu.Ubo ubo = new Gpu.Ubo(), iter = new Gpu.Ubo();
    final float[] wind = new float[3];
    final Gpu.Timer timer = new Gpu.Timer();

    SmokeSim(int tier) {
        this.tier = tier;
        q = TIERS[tier];
        List<Grid> l = new ArrayList<>();
        l.add(new Grid("L0", q.per0, q.ex * q.per0, q.ey * q.per0, q.ez * q.per0));
        l.add(new Grid("L1", q.h1, q.n1x, q.n1y, q.n1x));
        if (q.h2 > 0) l.add(new Grid("L2", q.h2, q.n2x, q.n2y, q.n2x));
        g = l.toArray(new Grid[0]);
        walls = new SmokeWalls(g[0].nx, g[0].ny, g[0].nz, q.per0, g[0].tiles);
        node = new Gpu.Tex("nodes", GpuFormat.RGBA32_FLOAT, q.ages, q.strands * EMITTERS);
        nodeTmp = new Gpu.Tex("nodes tmp", GpuFormat.RGBA32_FLOAT, q.ages, q.strands * EMITTERS);
        nodeV = new Gpu.Tex("nodes vel", Gpu.F16, q.ages, q.strands * EMITTERS);
        nodeVTmp = new Gpu.Tex("nodes vel tmp", Gpu.F16, q.ages, q.strands * EMITTERS);
        for (int i = 0; i < EMITTERS; i++) emitters[i] = new Emitter();
    }

    /** 격자들을 자리 잡는다. room = 방 가운데로 삼을 곳, face = L1 가운데, tip = 시가 끝. */
    private void place(ClientLevel level, double rx, double ry, double rz, double fx, double fy, double fz, double tx, double ty, double tz) {
        // L0: 블록 단위, 한 블록 넘게 어긋나면 옮긴다
        Grid a = g[0];
        int per = a.perBlock;
        move(a, per, 1.3 * per, rx * per - a.nx * 0.5, ry * per - a.ny * 0.45, rz * per - a.nz * 0.5);
        move(g[1], 1, 1.5, fx * g[1].perBlock - g[1].nx * 0.5, fy * g[1].perBlock - g[1].ny * 0.42, fz * g[1].perBlock - g[1].nz * 0.5);
        if (g.length > 2) move(g[2], 1, 1.0, tx * g[2].perBlock - g[2].nx * 0.5, ty * g[2].perBlock - g[2].ny * 0.3, tz * g[2].perBlock - g[2].nz * 0.5);
        walls.update(level, (int) (a.ox / per), (int) (a.oy / per), (int) (a.oz / per));
    }

    private static void move(Grid g, int unit, double slack, double x, double y, double z) {
        long nx = g.ox, ny = g.oy, nz = g.oz;
        if (!g.placed || Math.abs(x - g.ox) > slack) nx = Math.round(x / unit) * unit;
        if (!g.placed || Math.abs(y - g.oy) > slack) ny = Math.round(y / unit) * unit;
        if (!g.placed || Math.abs(z - g.oz) > slack) nz = Math.round(z / unit) * unit;
        g.sx = g.placed ? (int) Mth.clamp(nx - g.ox, -4096, 4096) : 0;
        g.sy = g.placed ? (int) Mth.clamp(ny - g.oy, -4096, 4096) : 0;
        g.sz = g.placed ? (int) Mth.clamp(nz - g.oz, -4096, 4096) : 0;
        g.ox = nx;
        g.oy = ny;
        g.oz = nz;
        g.placed = true;
    }

    /** 실제로 흐른 시간만큼 고정 걸음을 밟는다. 걸음마다 pose 가 그 시점의 발생원·캡슐·중심을 채운다. */
    void advance(CommandEncoder enc, ClientLevel level, float dt, StepInput input) {
        if (!cleared) {
            for (Grid x : g) x.clear(enc);
            for (Gpu.Tex t : new Gpu.Tex[]{node, nodeTmp, nodeV, nodeVTmp}) t.clear(enc, 0, 0, 0, 0);
            cleared = true;
        }
        acc = Math.min(acc + dt, DT * (3.5f - 1.4f * ease));
        int n = (int) (acc / DT);
        for (int i = 0; i < n; i++) {
            acc -= DT;
            input.at((i + 1f) / n);
            place(level, input.roomX, input.roomY, input.roomZ, input.faceX, input.faceY, input.faceZ, input.tipX, input.tipY, input.tipZ);
            walls.upload(enc);
            step(enc, input);
        }
        rest = acc;
    }

    /** 걸음마다 새로 채우는 입력. */
    abstract static class StepInput {
        double roomX, roomY, roomZ, faceX, faceY, faceZ, tipX, tipY, tipZ;
        final List<Source> sources = new ArrayList<>();
        final List<Capsule> capsules = new ArrayList<>();

        /** 이번 프레임의 걸음들 가운데 f(0~1] 자리의 모습으로 채운다. */
        abstract void at(float f);
    }

    Gpu.Tex nodeTex() {
        return node;
    }

    private void step(CommandEncoder enc, StepInput in) {
        frame++;
        simTime += DT;
        GpuBufferSlice[] u = new GpuBufferSlice[g.length];
        for (int l = 0; l < g.length; l++) u[l] = fluidUbo(enc, l, in);
        for (int l = 0; l < g.length; l++) {
            solve(enc, l, u[l]);
            timer.mark(enc, "L" + l);
        }
        if (SmokeProbe.K[1] > 0) for (int l = g.length - 1; l > 0; l--) {
            Grid c = g[l], p = g[l - 1];
            Gpu.pass(enc, "restrict", RESTRICT, r -> {
                r.setUniform("Fluid", u(u, c));
                r.setUniform("Vel", c.vel.view, Gpu.linear());
                r.setUniform("Den", c.den.view, Gpu.linear());
            }, p.vel.view, p.den.view);
        }
        nodes(enc);
        timer.mark(enc, "nodes");
        if (SmokeProbe.on) {
            for (Source s : in.sources) SmokeProbe.emitted += (s.side + s.exhaled + s.steam) * DT;
            for (Emitter e : emitters) if (e.on) SmokeProbe.emitted += e.rate * DT;
            SmokeProbe.step(enc, this);
        }
    }

    private GpuBufferSlice u(GpuBufferSlice[] u, Grid c) {
        for (int i = 0; i < g.length; i++) if (g[i] == c) return u[i];
        throw new IllegalStateException();
    }

    private GpuBufferSlice fluidUbo(CommandEncoder enc, int l, StepInput in) {
        Grid a = g[l], p = g[Math.max(0, l - 1)], r = g[0];
        double h = a.h;
        ubo.begin().i(a.nx, a.ny, a.nz, a.tiles).i(a.sx, a.sy, a.sz, l).v(h, DT, simTime % 4096, l > 0 ? 1 : 0)
                .v((a.x() - p.x()) / p.h, (a.y() - p.y()) / p.h, (a.z() - p.z()) / p.h, h / p.h).i(p.nx, p.ny, p.nz, p.tiles)
                .v((a.x() - r.x()) / r.h, (a.y() - r.y()) / r.h, (a.z() - r.z()) / r.h, h / r.h).i(r.nx, r.ny, r.nz, r.tiles)
                .v(wind[0] * SmokeProbe.K[7], wind[1] * SmokeProbe.K[7], wind[2] * SmokeProbe.K[7], 0.9)
                .v(0.052, new double[]{0.35, 0.3, 0.0}[l] * SmokeProbe.K[0], new double[]{0.10, 0.07, 0.03}[l] * new double[]{2.2, 1.5, 1, 1, 1}[tier] + 0.5 * rain * walls.open, new double[]{1.1, 0.9, 0.7}[l]);
        double ex = a.nx * h, ey = a.ny * h, ez = a.nz * h;
        List<Source> src = new ArrayList<>();
        // 모닥불·용암 위로 오르는 더운 공기 (시가가 낼 자리를 남긴다)
        List<Source> all = new ArrayList<>(in.sources);
        for (float[] f : walls.heats) {
            Source s = new Source();
            s.ax = s.bx = f[0];
            s.ay = s.by = f[1];
            s.az = s.bz = f[2];
            s.r = 0.2f;
            s.heat = 130 * f[3];
            all.add(s);
        }
        for (Source s : all) {
            double m = Math.max(s.r * 3, 0.1);
            if (Math.max(s.ax, s.bx) < a.x() - m || Math.min(s.ax, s.bx) > a.x() + ex + m || Math.max(s.ay, s.by) < a.y() - m || Math.min(s.ay, s.by) > a.y() + ey + m
                    || Math.max(s.az, s.bz) < a.z() - m || Math.min(s.az, s.bz) > a.z() + ez + m) continue;
            if (src.size() < MAX_SRC) src.add(s);
        }
        List<Capsule> cap = new ArrayList<>();
        for (Capsule c : in.capsules) {
            double m = c.r + 0.1;
            if (Math.max(c.ax, c.bx) < a.x() - m || Math.min(c.ax, c.bx) > a.x() + ex + m || Math.max(c.ay, c.by) < a.y() - m || Math.min(c.ay, c.by) > a.y() + ey + m
                    || Math.max(c.az, c.bz) < a.z() - m || Math.min(c.az, c.bz) > a.z() + ez + m) continue;
            if (c.r < h * 0.4 || SmokeProbe.K[2] <= 0) continue;
            if (cap.size() < MAX_CAP) cap.add(c);
        }
        if (SmokeProbe.on && frame % 60 == 0) {
            StringBuilder b = new StringBuilder("wind " + java.util.Arrays.toString(wind) + " caps L" + l);
            for (Capsule c : cap) b.append(String.format(" r%.3f v%.2f,%.2f,%.2f", c.r, c.vx, c.vy, c.vz));
            for (Source c : src) b.append(String.format(" S r%.3f h%.0f g%.0f v%.2f,%.2f,%.2f", c.r, c.heat, c.grip, c.vx, c.vy, c.vz));
            System.out.println("[probe] " + b);
        }
        ubo.v(Mth.positiveModulo(a.x(), 1000), Mth.positiveModulo(a.y(), 1000), Mth.positiveModulo(a.z(), 1000), 0.06 * SmokeProbe.K[8]).i(src.size(), cap.size(), frame, 0);
        float[] reff = new float[MAX_SRC], k = new float[MAX_SRC];
        for (int i = 0; i < src.size(); i++) {
            Source s = src.get(i);
            reff[i] = (float) Math.max(s.r, 1.25 * h);
            // 가우스 덩이(선분이면 원기둥 + 양끝)의 부피로 나눠 격자가 거칠어도 나오는 양을 같게 한다
            double len = Math.sqrt(sq(s.bx - s.ax) + sq(s.by - s.ay) + sq(s.bz - s.az)), rr = reff[i];
            k[i] = (float) (1 / (1.97 * rr * rr * rr + 1.5708 * rr * rr * len));
        }
        for (int i = 0; i < MAX_SRC; i++) if (i < src.size()) ubo.v(src.get(i).ax - a.x(), src.get(i).ay - a.y(), src.get(i).az - a.z(), reff[i]); else ubo.v(0, 0, 0, 0);
        for (int i = 0; i < MAX_SRC; i++) if (i < src.size()) {
            Source s = src.get(i);
            float d = s.r / reff[i];
            ubo.v(s.bx - a.x(), s.by - a.y(), s.bz - a.z(), s.heat * d * d * SmokeProbe.K[3]);
        } else ubo.v(0, 0, 0, 0);
        for (int i = 0; i < MAX_SRC; i++) if (i < src.size()) {
            Source s = src.get(i);
            float d = s.r / reff[i];
            ubo.v(s.vx, s.vy, s.vz, s.grip * d * d);
        } else ubo.v(0, 0, 0, 0);
        for (int i = 0; i < MAX_SRC; i++) if (i < src.size()) ubo.v(src.get(i).side * k[i], src.get(i).exhaled * k[i], src.get(i).steam * k[i], src.get(i).pulse); else ubo.v(0, 0, 0, 0);
        for (int i = 0; i < MAX_CAP; i++) if (i < cap.size()) ubo.v(cap.get(i).ax - a.x(), cap.get(i).ay - a.y(), cap.get(i).az - a.z(), cap.get(i).r); else ubo.v(0, 0, 0, 0);
        for (int i = 0; i < MAX_CAP; i++) if (i < cap.size()) ubo.v(cap.get(i).bx - a.x(), cap.get(i).by - a.y(), cap.get(i).bz - a.z(), cap.get(i).solid ? 1 : 0); else ubo.v(0, 0, 0, 0);
        for (int i = 0; i < MAX_CAP; i++) if (i < cap.size()) ubo.v(cap.get(i).vx, cap.get(i).vy, cap.get(i).vz, 0); else ubo.v(0, 0, 0, 0);
        return ubo.upload(enc);
    }

    private static double sq(double v) {
        return v * v;
    }

    private void solve(CommandEncoder enc, int l, GpuBufferSlice u) {
        Grid a = g[l], p = g[Math.max(0, l - 1)];
        GpuSampler lin = Gpu.linear(), near = Gpu.nearest();
        Consumer<RenderPass> old = r -> {
            r.setUniform("Fluid", u);
            r.setUniform("VelOld", a.vel.view, lin);
            r.setUniform("DenOld", a.den.view, lin);
            r.setUniform("VelParent", p == a ? a.curl.view : p.vel.view, lin);
            r.setUniform("DenParent", p == a ? a.curl.view : p.den.view, lin);
            r.setUniform("Solid", walls.tex.view, near);
            r.setUniform("Mac", a.mac.view, lin);
            r.setUniform("MacParent", p == a ? a.curl.view : p.mac.view, lin);
        };
        Gpu.pass(enc, "advect", ADVECT, old, a.velHat.view, a.denHat.view);
        if (SmokeProbe.K[4] <= 0) {
            Gpu.Tex q = a.velTmp, w = a.denTmp;
            a.velTmp = a.velHat;
            a.denTmp = a.denHat;
            a.velHat = q;
            a.denHat = w;
        } else Gpu.pass(enc, "advect correct", CORRECT, r -> {
            old.accept(r);
            r.setUniform("VelHat", a.velHat.view, lin);
            r.setUniform("DenHat", a.denHat.view, lin);
        }, a.velTmp.view, a.denTmp.view);
        Gpu.pass(enc, "curl", CURL, r -> {
            r.setUniform("Fluid", u);
            r.setUniform("Vel", a.velTmp.view, near);
        }, a.curl.view);
        Gpu.pass(enc, "force", FORCE, r -> {
            r.setUniform("Fluid", u);
            r.setUniform("Vel", a.velTmp.view, near);
            r.setUniform("Den", a.denTmp.view, near);
            r.setUniform("Curl", a.curl.view, near);
            r.setUniform("Solid", walls.tex.view, near);
        }, a.velHat.view, a.den.view);
        Gpu.pass(enc, "div", DIV, r -> {
            r.setUniform("Fluid", u);
            r.setUniform("Vel", a.velHat.view, near);
            r.setUniform("Solid", walls.tex.view, near);
            r.setUniform("VelParent", p == a ? a.curl.view : p.velHat.view, near);
        }, a.div.view);
        GpuTextureView par = p == a ? a.curl.view : p.pres.view;
        // 앞 걸음의 압력을 이어받으면 이미 고친 흐름을 또 밀게 되므로, 맨 바깥은 0 에서, 안쪽은 부모의 압력에서 시작한다
        if (p == a) a.pres.clear(enc, 0, 0, 0, 0);
        else Gpu.pass(enc, "prolong", PROLONG, r -> {
            r.setUniform("Fluid", u);
            r.setUniform("PresParent", par, near);
        }, a.pres.view);
        // 이 횟수로 열 배 줄일 수 있는 대역에 맞춘다 (욕심내면 남은 오차의 부호가 뒤집혀 출렁인다)
        int turns = Math.max(6, Math.round(q.jacobi * (1 - 0.45f * ease)));
        double w = 1, rho = 1 / Math.cosh(2.9932 / turns);
        for (int i = 0; i < turns; i++) {
            // 체비쇼프 가속(두 걸음 앞의 값에서 더 멀리 내딛는다): 같은 횟수의 야코비보다 큰 규모의 압력이 훨씬 빨리 풀린다
            w = i == 0 || SmokeProbe.K[6] <= 0 ? 1 : i == 1 ? 1 / (1 - rho * rho / 2) : 1 / (1 - rho * rho * w / 4);
            GpuBufferSlice it = iter.begin().v(w, 0, 0, 0).upload(enc);
            Gpu.Tex from = a.pres, to = a.presTmp, old2 = a.presOld;
            a.pres = to;
            a.presOld = from;
            a.presTmp = old2;
            Gpu.pass(enc, "pressure", JACOBI, r -> {
                r.setUniform("Fluid", u);
                r.setUniform("Iter", it);
                r.setUniform("Pres", from.view, near);
                r.setUniform("PresOld", old2.view, near);
                r.setUniform("Div", a.div.view, near);
                r.setUniform("PresParent", par, near);
            }, to.view);
        }
        Gpu.pass(enc, "project", PROJECT, r -> {
            r.setUniform("Fluid", u);
            r.setUniform("Vel", a.velHat.view, near);
            r.setUniform("Pres", a.pres.view, near);
            r.setUniform("Div", a.div.view, near);
            r.setUniform("PresParent", par, near);
            r.setUniform("VelParent", p == a ? a.curl.view : p.velHat.view, near);
        }, a.vel.view, a.mac.view);
    }

    // ------------------------------------------------------------------ 연기 막

    /** 막 계산·그리기에 함께 쓰는 상수. */
    GpuBufferSlice nodesUbo(CommandEncoder enc, float ahead) {
        ubo.begin().i(q.ages, q.strands, head, frame).v(DT, simTime % 4096, 0, ahead).v(rebX, rebY, rebZ, 0);
        for (int l = 0; l < 3; l++) if (l < g.length) ubo.v(g[l].x() - nox, g[l].y() - noy, g[l].z() - noz, g[l].h); else ubo.v(0, 0, 0, 0);
        for (int l = 0; l < 3; l++) if (l < g.length) ubo.i(g[l].nx, g[l].ny, g[l].nz, g[l].tiles); else ubo.i(1, 1, 1, 1);
        // 고리의 점 하나가 한 걸음에 싣는 양
        float share = DT / q.strands;
        for (Emitter e : emitters) ubo.v(e.x - nox, e.y - noy, e.z - noz, e.r);
        for (Emitter e : emitters) ubo.v(e.ux, e.uy, e.uz, e.on ? e.rate * share : 0);
        for (Emitter e : emitters) ubo.v(e.wx, e.wy, e.wz, e.rise);
        for (Emitter e : emitters) ubo.v(e.vx, e.vy, e.vz, e.reset ? 1 : e.turbulent ? 0.25 : 0);
        return ubo.upload(enc);
    }

    private void nodes(CommandEncoder enc) {
        double bx = g[0].x(), by = g[0].y(), bz = g[0].z();
        rebX = rebY = rebZ = 0;
        if (!nodesPlaced || Math.abs(bx - nox) > 96 || Math.abs(by - noy) > 96 || Math.abs(bz - noz) > 96) {
            if (nodesPlaced) {
                rebX = bx - nox;
                rebY = by - noy;
                rebZ = bz - noz;
            }
            nox = bx;
            noy = by;
            noz = bz;
            nodesPlaced = true;
        }
        head = (head + 1) % q.ages;
        GpuBufferSlice u = nodesUbo(enc, 0);
        GpuTextureView v2 = g.length > 2 ? g[2].vel.view : g[1].vel.view;
        Gpu.pass(enc, "nodes", NODES, r -> {
            r.setUniform("Nodes", u);
            r.setUniform("Node", node.view, Gpu.nearest());
            r.setUniform("NodeV", nodeV.view, Gpu.nearest());
            r.setUniform("Vel0", g[0].vel.view, Gpu.linear());
            r.setUniform("Vel1", g[1].vel.view, Gpu.linear());
            r.setUniform("Vel2", v2, Gpu.linear());
        }, nodeTmp.view, nodeVTmp.view);
        Gpu.Tex t = node;
        node = nodeTmp;
        nodeTmp = t;
        t = nodeV;
        nodeV = nodeVTmp;
        nodeVTmp = t;
        for (Emitter e : emitters) e.reset = false;
        for (int l = 0; l < 2; l++) {
            int lv = l;
            try (RenderPass p = enc.createRenderPass(RenderPassDescriptor.builder(() -> "newyearcountdown cigar deposit").withColorAttachment(g[l].den.view).build())) {
                p.setPipeline(RenderSystem.getCompiledPipeline(DEPOSIT[lv]));
                RenderSystem.bindDefaultUniforms(p);
                p.setUniform("Nodes", u);
                p.setUniform("Node", node.view, Gpu.nearest());
                p.setUniform("Atlas", g[l].vel.view, Gpu.nearest());
                p.draw(q.ages * q.strands * EMITTERS, 1, 0, 0);
            }
        }
    }

    @Override
    public void close() {
        ubo.close();
        iter.close();
        for (Grid x : g) x.close();
        walls.close();
        timer.close();
        Gpu.close(node, nodeTmp, nodeV, nodeVTmp);
    }
}
