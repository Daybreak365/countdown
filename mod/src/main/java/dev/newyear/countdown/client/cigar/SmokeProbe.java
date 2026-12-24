package dev.newyear.countdown.client.cigar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * 연기 계산의 검산: 격자를 GPU 에서 읽어 와 연기의 총량·가장 빠른 흐름·가장 뜨거운 온도를 더한다.
 * 나온 양과 견주어 연기가 저절로 불거나 새지 않는지 본다. 개발용이라 켤 때만 돈다.
 */
final class SmokeProbe {
    static boolean on;
    /** 원인을 가리려고 하나씩 꺼 보는 값: 와도 보존, 되돌림, 캡슐, 열, 맥코맥 보정, (안 씀), 체비쇼프, 바람, 일렁임. */
    static final float[] K = {1, 1, 1, 1, 1, 1, 1, 1, 1};
    /** 지금까지 나온 연기 (밀도 × 블록³). */
    static double emitted;
    private static final String[] LINE = new String[4];
    private static int wait, busy;

    static void step(CommandEncoder enc, SmokeSim sim) {
        if (!on || busy > 0 || wait++ < 30) return;
        wait = 0;
        for (int l = 0; l < sim.g.length; l++) {
            SmokeSim.Grid g = sim.g[l];
            int k = l;
            read(enc, g.den, d -> {
                double m = 0, top = 0;
                for (int i = 0; i < g.den.w * g.den.h; i++) {
                    float r = Float.float16ToFloat(d.getShort(i * 8)) + Float.float16ToFloat(d.getShort(i * 8 + 2));
                    m += r;
                    top = Math.max(top, r);
                }
                LINE[k] = String.format("L%d mass %.4f top %.2f", k, m * g.h * g.h * g.h, top) + (LINE[k] != null && LINE[k].contains(" |") ? LINE[k].substring(LINE[k].indexOf(" |")) : "");
            });
            read(enc, g.vel, d -> {
                double v = 0, t = 0, e = 0;
                for (int i = 0; i < g.vel.w * g.vel.h; i++) {
                    float x = Float.float16ToFloat(d.getShort(i * 8)), y = Float.float16ToFloat(d.getShort(i * 8 + 2)), z = Float.float16ToFloat(d.getShort(i * 8 + 4)), w = Float.float16ToFloat(d.getShort(i * 8 + 6));
                    double q = x * x + y * y + z * z;
                    v = Math.max(v, q);
                    e += q;
                    t = Math.max(t, w);
                }
                String s = LINE[k] == null ? "" : LINE[k].contains(" |") ? LINE[k].substring(0, LINE[k].indexOf(" |")) : LINE[k];
                LINE[k] = s + String.format(" | v %.2f T %.0f E %.4f", Math.sqrt(v), t, e * g.h * g.h * g.h);
            });
        }
        read(enc, sim.nodeTex(), d -> {
            double m = 0;
            int n = 0;
            for (int i = 0; i < d.capacity() / 16; i++) {
                float a = d.getFloat(i * 16 + 12);
                if (a > 0) n++;
                m += Math.max(0, a);
            }
            LINE[3] = String.format("nodes %.4f (%d)", m, n);
        });
    }

    private interface Use { void take(ByteBuffer b); }

    private static void read(CommandEncoder enc, Gpu.Tex t, Use use) {
        int px = t.tex.getFormat() == Gpu.F16 ? 8 : 16;
        GpuBuffer b = RenderSystem.getDevice().createBuffer(() -> "newyearcountdown cigar probe", 9, (long) t.w * t.h * px);
        busy++;
        enc.copyTextureToBuffer(t.tex, b, 0L, () -> {
            busy--;
            try (GpuBufferSlice.MappedView v = b.map(true, false)) {
                use.take(v.data().order(ByteOrder.nativeOrder()));
            }
            b.close();
        }, 0);
    }

    static String text() {
        return on ? String.format(" emitted %.4f ", emitted) + String.join(" ; ", LINE) : "";
    }
}
