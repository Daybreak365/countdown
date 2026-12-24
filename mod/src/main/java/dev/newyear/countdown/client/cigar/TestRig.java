package dev.newyear.countdown.client.cigar;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;

/** 유체만 따로 볼 때 쓰는 고정 시가 끝과 입김 (개발용). */
final class TestRig implements CigarSmoke.Scene {
    private boolean on;
    private double x, y, z;
    private float blow, wave, waveT, heat = 1700, rate = 0.0105f, blowAmt = 0.17f, bv = 2.6f, sheet = 0.35f;
    private boolean side;

    void set(String k, String v) {
        switch (k) {
            case "on" -> {
                on = v.equals("1");
                Vec3 e = Minecraft.getInstance().player.getEyePosition(), d = Minecraft.getInstance().player.getViewVector(1);
                x = e.x + d.x * 0.9;
                y = e.y + d.y * 0.9 - 0.25;
                z = e.z + d.z * 0.9;
            }
            case "blow" -> blow = Float.parseFloat(v);
            case "wave" -> wave = Float.parseFloat(v);
            case "heat" -> heat = Float.parseFloat(v);
            case "rate" -> rate = Float.parseFloat(v);
            case "amt" -> blowAmt = Float.parseFloat(v);
            case "side" -> side = v.equals("1");
            case "sheet" -> sheet = Float.parseFloat(v);
            case "bv" -> bv = Float.parseFloat(v);
            default -> showSet(k, v);
        }
    }

    @Override
    public boolean active() {
        return on || blow > 0 || !show.isEmpty();
    }

    @Override
    public SmokeSim.StepInput input(SmokeSim sim, CameraRenderState cam, float dt) {
        float t0 = waveT;
        waveT += dt;
        blow = Math.max(0, blow - dt);
        Vec3 look = new Vec3(new org.joml.Vector3f(0, 0, -1).rotate(cam.orientation));
        SmokeSim.StepInput in = new SmokeSim.StepInput() {
            @Override
            void at(float f) {
                sources.clear();
                double t = t0 + dt * f, tx = x + Math.sin(t * 2.4) * wave, vx = Math.cos(t * 2.4) * 2.4 * wave;
                roomX = cam.pos.x;
                roomY = cam.pos.y;
                roomZ = cam.pos.z;
                Vec3 m = side ? new Vec3(x, y + 0.35, z) : cam.pos.add(look.scale(0.12)).add(0, -0.1, 0), b = side ? new Vec3(0.97, -0.24, 0) : look;
                faceX = m.x + b.x * 0.9;
                faceY = m.y + b.y * 0.9;
                faceZ = m.z + b.z * 0.9;
                tipX = tx;
                tipY = y;
                tipZ = z;
                SmokeSim.Emitter e = sim.emitters[0];
                e.on = on;
                e.x = tx;
                e.y = y;
                e.z = z;
                e.r = 0.014f;
                e.ux = 1;
                e.wz = 1;
                e.uy = e.uz = e.wx = e.wy = 0;
                e.vx = (float) vx * 0.3f;
                e.rise = 0.25f;
                e.rate = rate;
                if (on) {
                    SmokeSim.Source s = new SmokeSim.Source();
                    s.ax = s.bx = tx;
                    s.ay = s.by = y;
                    s.az = s.bz = z;
                    s.r = 0.018f;
                    s.heat = heat;
                    s.side = rate * 0.12f;
                    sources.add(s);
                }
                for (int i = 1; i <= 4; i++) {
                    SmokeSim.Emitter q = sim.emitters[i];
                    q.on = blow > 0;
                    q.turbulent = true;
                    q.x = m.x + b.x * 0.05;
                    q.y = m.y + b.y * 0.05;
                    q.z = m.z + b.z * 0.05;
                    q.r = 0.0085f * i;
                    // 입김에 수직인 두 축
                    Vec3 u = b.cross(new Vec3(0, 1, 0)).normalize(), w = b.cross(u);
                    q.ux = (float) u.x;
                    q.uy = (float) u.y;
                    q.uz = (float) u.z;
                    q.wx = (float) w.x;
                    q.wy = (float) w.y;
                    q.wz = (float) w.z;
                    double yaw = 0.09 * Math.sin(t * 27) + 0.06 * Math.sin(t * 61 + 1), pit = 0.08 * Math.sin(t * 33 + 2) + 0.05 * Math.sin(t * 71);
                    q.vx = (float) ((b.x + u.x * yaw + w.x * pit) * bv);
                    q.vy = (float) ((b.y + u.y * yaw + w.y * pit) * bv);
                    q.vz = (float) ((b.z + u.z * yaw + w.z * pit) * bv);
                    q.rate = blowAmt * sheet * i / 10;
                }
                if (blow > 0) {
                    SmokeSim.Source s = new SmokeSim.Source();
                    s.ax = m.x;
                    s.ay = m.y;
                    s.az = m.z;
                    s.bx = s.ax + b.x * 0.05;
                    s.by = s.ay + b.y * 0.05;
                    s.bz = s.az + b.z * 0.05;
                    s.r = 0.035f;
                    s.vx = sim.emitters[1].vx;
                    s.vy = sim.emitters[1].vy;
                    s.vz = sim.emitters[1].vz;
                    s.grip = 60;
                    s.heat = 12;
                    s.exhaled = blowAmt * (1 - sheet);
                    s.pulse = 0.25f;
                    sources.add(s);
                }
            }
        };
        return in;
    }

    // ---- 물건 보기: show = cigar | 소품 이름, 거리·돌림은 dist/yaw/pitch
    private String show = "";
    private float dist = 0.45f, yaw = 20, pitch = 10, roll, len = 0, offY;
    private boolean litc;
    private CigarView cv;
    private Hand hand;
    private int vit = 2;

    private void showSet(String k, String v) {
        switch (k) {
            case "show" -> show = v;
            case "dist" -> dist = Float.parseFloat(v);
            case "yaw" -> yaw = Float.parseFloat(v);
            case "pitch" -> pitch = Float.parseFloat(v);
            case "roll" -> roll = Float.parseFloat(v);
            case "offy" -> offY = Float.parseFloat(v);
            case "vit" -> {
                vit = Integer.parseInt(v);
                cv = null;
            }
            case "cut" -> cv.cut = cv.v.cut();
            case "peel" -> cv.bandOpen = Float.parseFloat(v);
            case "burn" -> {
                String[] a = v.split(",");
                cv.everLit = true;
                litc = true;
                len = Float.parseFloat(a[0]);
                cv.burn.jump(cv.v.length - len, cv.v.length - len + Float.parseFloat(a[1]), true);
            }
            case "draw" -> drawing = Float.parseFloat(v);
            default -> {}
        }
    }

    private float drawing;

    @Override
    public void objects(ObjRender o, com.mojang.renderpearl.api.commands.CommandEncoder enc, CameraRenderState cam, float dt) {
        if (show.isEmpty()) return;
        var rot = new org.joml.Quaternionf(cam.orientation);
        var p = new org.joml.Vector3f(0, offY, -dist).rotate(rot);
        var m = new org.joml.Matrix4f().rotate(rot).rotateY((float) Math.toRadians(yaw)).rotateX((float) Math.toRadians(pitch)).rotateZ((float) Math.toRadians(roll));
        if (show.equals("cigar") || show.equals("held")) {
            if (cv == null) cv = new CigarView(dev.newyear.countdown.cigar.Vitola.of(vit), 77 + vit);
            if (litc) cv.burn.advance(dt, drawing, 0, 0, 0, cv.v.length - len, true);
            cv.upload(enc);
            float mid = show.equals("held") ? 46 : cv.v.length * 0.5f;
            cv.at.set(m).scale(CigarView.MM).translate(-mid, 0, 0);
            cv.x = cam.pos.x + p.x;
            cv.y = cam.pos.y + p.y;
            cv.z = cam.pos.z + p.z;
            cv.draw(o, cam.pos.x, cam.pos.y, cam.pos.z, 200, 72, 1);
            if (show.equals("held")) {
                if (hand == null) hand = new Hand();
                float r = cv.v.diameter * 0.0005f;
                Hand.Grip g = hand.gripCigar(r, 0);
                Gpu.Ubo b = new Gpu.Ubo();
                hand.write(b);
                // 시가 자리에서 거꾸로 손목 자리를 얻는다
                ObjRender.Item it = o.hand(hand.mesh, b, enc);
                it.model.translation(p).mul(m).scale(CigarView.MM * 1000).mul(new org.joml.Matrix4f(g.held()).invert());
                it.set(0, 0.52, 0.30, 0.20, 0).set(1, 0.70, 0.45, 0.36, 0).set(8, 2, 0, 0, 0);
                hand.capsules((a, c, rr) -> {
                    a.mulPosition(it.model);
                    c.mulPosition(it.model);
                    o.caps.add(new ObjRender.Cap(cam.pos.x + a.x, cam.pos.y + a.y, cam.pos.z + a.z, cam.pos.x + c.x, cam.pos.y + c.y, cam.pos.z + c.z, rr * 1.6f, 2));
                });
                var h = cv.point(0, new org.joml.Vector3f());
                var e = cv.point(cv.burn.end, new org.joml.Vector3f());
                o.caps.add(new ObjRender.Cap(cv.x + h.x, cv.y + h.y, cv.z + h.z, cv.x + e.x, cv.y + e.y, cv.z + e.z, r * 1.6f, 1));
            }
            return;
        }
        Mesh mesh = Mesh.get(show);
        ObjRender.Item it = o.prop(mesh, null);
        it.model.translation(p).mul(m).scale(CigarView.MM);
        it.set(8, 3, 0, 0, 0);
    }

    @Override
    public Vec3 focus(CameraRenderState cam) {
        return cam.pos.add(new Vec3(new org.joml.Vector3f(0, 0, -dist).rotate(cam.orientation)));
    }

    @Override
    public void nearLights(List<SmokeLights.Light> out) {}
}
