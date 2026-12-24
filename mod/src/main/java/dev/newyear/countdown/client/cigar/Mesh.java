package dev.newyear.countdown.client.cigar;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import dev.newyear.countdown.ModReg;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;

/** tools/cigar 가 구운 메시 (CGM1 소품, CGH1 손). 한 번 읽어 GPU 에 둔다. */
final class Mesh {
    static final VertexFormat PROP = VertexFormat.builder(0).addAttribute("Position", GpuFormat.RGB32_FLOAT).addAttribute("Normal", GpuFormat.RGBA8_SNORM)
            .addAttribute("UV0", GpuFormat.RG16_FLOAT).addAttribute("Data", GpuFormat.RGBA8_UNORM).build();
    static final VertexFormat HAND = VertexFormat.builder(0).addAttribute("Position", GpuFormat.RGB32_FLOAT).addAttribute("Normal", GpuFormat.RGBA8_SNORM)
            .addAttribute("UV0", GpuFormat.RG16_FLOAT).addAttribute("Data", GpuFormat.RGBA8_UNORM).addAttribute("Joints", GpuFormat.RGBA8_UNORM).addAttribute("Weights", GpuFormat.RGBA8_UNORM).build();

    /** 움직이는 부분: 색인 범위, 회전축(또는 미는 방향). */
    record Part(int first, int count, Vector3f pivot, Vector3f axis) {}

    /** 붙잡거나 놓는 자리 (mm). */
    record Anchor(Vector3f pos, Vector3f dir) {}

    record Joint(String name, int parent, Matrix4f bind) {}

    final Map<String, Part> parts = new LinkedHashMap<>();
    final Map<String, Anchor> anchors = new HashMap<>();
    final Joint[] joints;
    final int indices;
    final boolean glass;
    private ByteBuffer vraw, iraw;
    private GpuBuffer vb, ib;

    private static final Map<String, Mesh> ALL = new HashMap<>();

    static Mesh get(String name) {
        return ALL.computeIfAbsent(name, n -> {
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(ModReg.id("cigar/" + n + (n.equals("hand") ? ".cgh" : ".cgm")))) {
                return new Mesh(ByteBuffer.wrap(in.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN));
            } catch (IOException e) {
                throw new IllegalStateException("시가 모델을 읽지 못했습니다: " + n, e);
            }
        });
    }

    private static String str(ByteBuffer b) {
        byte[] s = new byte[24];
        b.get(s);
        int n = 0;
        while (n < 24 && s[n] != 0) n++;
        return new String(s, 0, n, StandardCharsets.UTF_8);
    }

    private static Vector3f vec(ByteBuffer b) {
        return new Vector3f(b.getFloat(), b.getFloat(), b.getFloat());
    }

    private Mesh(ByteBuffer b) {
        boolean hand = b.getInt() == ('C' | 'G' << 8 | 'H' << 16 | '1' << 24);
        int nv = b.getInt();
        indices = b.getInt();
        int stride = hand ? 32 : 24;
        if (hand) {
            joints = new Joint[b.getInt()];
            for (int i = 0; i < joints.length; i++) {
                String n = str(b);
                int p = b.getInt();
                float[] m = new float[16];
                for (int k = 0; k < 16; k++) m[k] = b.getFloat();
                joints[i] = new Joint(n, p, new Matrix4f().set(m));
            }
        } else {
            joints = null;
            int np = b.getInt(), na = b.getInt();
            for (int i = 0; i < np; i++) {
                String n = str(b);
                parts.put(n, new Part(b.getInt(), b.getInt(), vec(b), vec(b)));
            }
            for (int i = 0; i < na; i++) anchors.put(str(b), new Anchor(vec(b), vec(b)));
        }
        vraw = MemoryUtil.memAlloc(nv * stride);
        boolean gl = false;
        for (int i = 0, o = b.position(); i < nv * stride; i++) {
            byte v = b.get(o + i);
            vraw.put(i, v);
            if (!hand && i % 24 == 21 && (v == 5 || v == 13)) gl = true;
        }
        glass = gl;
        b.position(b.position() + nv * stride);
        iraw = MemoryUtil.memAlloc(indices * 4);
        for (int i = 0; i < indices; i++) iraw.putInt(i * 4, b.getInt());
    }

    private void upload() {
        if (vb != null) return;
        vb = RenderSystem.getDevice().createBuffer(() -> "newyearcountdown cigar mesh", GpuBuffer.USAGE_VERTEX, vraw);
        ib = RenderSystem.getDevice().createBuffer(() -> "newyearcountdown cigar mesh index", GpuBuffer.USAGE_INDEX, iraw);
        MemoryUtil.memFree(vraw);
        MemoryUtil.memFree(iraw);
        vraw = iraw = null;
    }

    GpuBuffer vertices() {
        upload();
        return vb;
    }

    GpuBuffer index() {
        upload();
        return ib;
    }

    Vector3f anchor(String n) {
        Anchor a = anchors.get(n);
        return a == null ? new Vector3f() : new Vector3f(a.pos);
    }
}
