package dev.newyear.countdown.client.cigar;

import com.mojang.blaze3d.platform.InputConstants;
import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.cigar.Act;
import dev.newyear.countdown.cigar.AshtrayEntity;
import dev.newyear.countdown.cigar.CigarCaseItem;
import dev.newyear.countdown.cigar.CigarItem;
import dev.newyear.countdown.cigar.CigarPackets;
import dev.newyear.countdown.cigar.CigarRackEntity;
import dev.newyear.countdown.client.JjanCamera;
import dev.newyear.countdown.client.ShaderPacks;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientBlockEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.item.Item;

/** 시가의 클라이언트 쪽 시작점: 조작, 서버 소식, 그리기 연결. */
public final class CigarClient {
    private CigarClient() {}

    private static final CigarSmoke SMOKE = new CigarSmoke();
    static final CigarScene SCENE = new CigarScene();
    private static final TestRig RIG = new TestRig();
    static CigarSmoke.Scene scene = SCENE;
    /** 시험용: 0 이상이면 설정 대신 이 단계. */
    static int force = -1;
    private static KeyMapping draw, tap, inspect, mouth, band, tray;
    /** 오른쪽 버튼으로 빨기 시작했다 / 키로 빨기 시작했다. */
    private static boolean holding, keyDown;

    public static void init() {
        SmokeSim.init();
        SmokeRender.init();
        ObjRender.init();
        LevelRenderEvents.END_MAIN.register(ctx -> {
            if (!ShaderPacks.active()) frame(ctx.levelState().cameraRenderState);
        });
        ShaderPacks.late(CigarClient::frame);
        ClientPlayNetworking.registerGlobalReceiver(CigarPackets.StateS2C.ID, (m, ctx) -> {
            CigarReplay.log(m);
            SCENE.state(m);
        });
        ClientPlayNetworking.registerGlobalReceiver(CigarPackets.AshS2C.ID, (m, ctx) -> {
            CigarReplay.log(m);
            SCENE.ash(m);
        });
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((h, mc) -> mc.execute(() -> {
            CigarReplay.forget();
            SMOKE.close();
            SCENE.close();
            broken = filmBroken = false;
        }));
        ClientBlockEntityEvents.BLOCK_ENTITY_LOAD.register((be, l) -> {
            if (be instanceof AshtrayEntity || be instanceof CigarRackEntity) SCENE.blocks.add(be);
        });
        ClientBlockEntityEvents.BLOCK_ENTITY_UNLOAD.register((be, l) -> SCENE.blocks.remove(be));
        CigarItem.pressed = CigarClient::pressed;
        net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback.EVENT.register((d, reg) -> {
            var root = net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal("cigarview");
            String[] n = {"off", "temperature", "density", "velocity", "pressure", "collision", "burn", "char"};
            int[] m = {0, 10, 11, 12, 13, 14, 20, 21};
            for (int i = 0; i < n.length; i++) {
                int v = m[i];
                root.then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal(n[i]).executes(c -> {
                    SMOKE.debug = v;
                    return 1;
                }));
            }
            root.then(net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal("stats").executes(c -> {
                c.getSource().sendFeedback(net.minecraft.network.chat.Component.literal(SMOKE.stats()));
                return 1;
            }));
            d.register(root);
        });
        var cat = KeyMapping.Category.register(ModReg.id("cigar"));
        draw = key("draw", InputConstants.KEY_U, cat);
        tap = key("tap", InputConstants.KEY_V, cat);
        inspect = key("inspect", InputConstants.KEY_I, cat);
        mouth = key("mouth", InputConstants.KEY_Y, cat);
        band = key("band", InputConstants.KEY_K, cat);
        tray = key("tray", InputConstants.KEY_H, cat);
        ClientTickEvents.END_CLIENT_TICK.register(CigarClient::tick);
    }

    private static KeyMapping key(String name, int code, KeyMapping.Category cat) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.newyearcountdown.cigar_" + name, InputConstants.Type.KEYBOARD, code, cat));
    }

    private static void send(int what) {
        if (ClientPlayNetworking.canSend(CigarPackets.DoC2S.ID)) ClientPlayNetworking.send(new CigarPackets.DoC2S(what));
    }

    /** 우클릭을 눌렀다 (누르고 있으면 4틱마다 다시 온다). */
    private static void pressed(boolean sneak) {
        if (holding) return;
        if (sneak) {
            Actor a = SCENE.mine();
            holding = true;
            if (a != null) send(CigarPackets.STOP);
            return;
        }
        holding = true;
        down();
    }

    private static void down() {
        send(CigarPackets.DOWN);
        Actor a = SCENE.mine();
        if (a == null || !a.st.lit() || a.act.busy()) return;
        SCENE.guess(a.act.mouth() ? Act.MOUTH_DRAW : Act.DRAW, 0);
    }

    private static void up() {
        send(CigarPackets.UP);
        Actor a = SCENE.mine();
        if (a == null) return;
        if (a.act == Act.DRAW) {
            float held = Math.max(0, a.t - Act.LIPS);
            SCENE.guess(held < 0.12f ? Act.IDLE : Act.EXHALE, held);
        } else if (a.act == Act.MOUTH_DRAW) SCENE.guess(a.t < 0.12f ? Act.MOUTH : Act.MOUTH_EXHALE, a.t);
    }

    private static void tick(Minecraft mc) {
        if (mc.player == null) {
            holding = keyDown = false;
            return;
        }
        if (holding && !mc.options.keyUse.isDown()) {
            holding = false;
            up();
        }
        if (pick >= 0 && --pick == 0) {
            down();
            send(CigarPackets.UP);
        }
        if (mc.gui.screen() == null) {
            if (draw.isDown() != keyDown) {
                keyDown = !keyDown;
                if (keyDown) down();
                else up();
            }
            while (tap.consumeClick()) send(CigarPackets.TAP);
            while (inspect.consumeClick()) send(CigarPackets.INSPECT);
            while (mouth.consumeClick()) send(CigarPackets.MOUTH);
            while (band.consumeClick()) send(CigarPackets.BAND);
            while (tray.consumeClick()) send(CigarPackets.TRAY);
        } else if (keyDown && !(mc.gui.screen() instanceof dev.newyear.countdown.client.JjanTableScreen)) {
            keyDown = false;
            up();
        }
    }

    /** 핫바의 시가를 집은 뒤 피우기 시작할 때까지 남은 틱. */
    private static int pick = -1;

    private static boolean smokes(net.minecraft.world.item.ItemStack s) {
        return s.getItem() instanceof CigarItem && !CigarItem.data(s).spent() || s.getItem() instanceof CigarCaseItem && !CigarCaseItem.cigars(s).isEmpty();
    }

    private static boolean ready() {
        return Minecraft.getInstance().player != null && smokes(Minecraft.getInstance().player.getMainHandItem());
    }

    private static boolean select() {
        var p = Minecraft.getInstance().player;
        if (p == null) return false;
        for (int i = 0; i < 9; i++) if (smokes(p.getInventory().getItem(i))) {
            p.getInventory().setSelectedSlot(i);
            return true;
        }
        return false;
    }

    /** 탁자 위의 소품들: 월드 자리 x, y, z, 반지름, 높이 (블록). 짠의 잔이 비켜 간다. */
    public static java.util.List<double[]> props(net.minecraft.world.phys.Vec3 near, double r) {
        java.util.List<double[]> out = new java.util.ArrayList<>();
        for (var b : SCENE.blocks) {
            if (b.isRemoved() || b.getBlockPos().distToCenterSqr(near) > r * r || !(b.getBlockState().getBlock() instanceof dev.newyear.countdown.cigar.CigarBlock c)) continue;
            var o = CigarScene.origin(b.getBlockPos());
            out.add(new double[]{o.x, o.y, o.z, Math.max(c.kind.w, c.kind.d) / 32, c.kind.h / 16});
        }
        return out;
    }

    /** 커서의 광선이 닿은 소품을 쓴다 (짠 화면). 닿은 것이 없으면 false. */
    public static boolean click(double[] ray) {
        Minecraft mc = Minecraft.getInstance();
        if (ray == null || mc.player == null || mc.level == null || mc.gameMode == null) return false;
        var from = new net.minecraft.world.phys.Vec3(ray[0], ray[1], ray[2]);
        var to = from.add(ray[3] * 12, ray[4] * 12, ray[5] * 12);
        net.minecraft.world.phys.BlockHitResult best = null;
        for (var b : SCENE.blocks) {
            if (b.isRemoved()) continue;
            var h = b.getBlockState().getShape(mc.level, b.getBlockPos()).clip(from, to, b.getBlockPos());
            if (h != null && (best == null || h.getLocation().distanceToSqr(from) < best.getLocation().distanceToSqr(from))) best = h;
        }
        if (best == null) return false;
        // 다른 물건을 든 채면 뚜껑만 여닫는다 (재떨이를 눌렀는데 블록이 놓이지 않게)
        var held = mc.player.getMainHandItem();
        if (!held.isEmpty() && !(held.getItem() instanceof dev.newyear.countdown.cigar.CigarItem)
                && !(mc.level.getBlockState(best.getBlockPos()).getBlock() instanceof dev.newyear.countdown.cigar.CigarBlock k && k.kind.lid)) return false;
        mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, best);
        return true;
    }

    /** 짠 화면처럼 커서가 나온 화면에서 누른 키. 시가의 키면 true. */
    public static boolean screenKey(KeyEvent e, boolean press) {
        if (draw == null) return false;
        if (draw.matches(e)) {
            if (press == keyDown) return keyDown;
            if (press && SCENE.mine() == null) {
                // 커서가 나온 화면에서는 손에 든 것을 바꿀 수 없으니 시가를 대신 집어 준다
                if (pick < 0 && !ready() && !select()) {
                    var p = Minecraft.getInstance().player;
                    if (p == null || !p.getMainHandItem().isEmpty()) return false;
                    send(CigarPackets.TRAY);     // 재떨이에 걸쳐 둔 것을 다시 집는다
                    return true;
                }
                pick = 6;
                return true;
            }
            keyDown = press;
            if (press) down();
            else up();
            return true;
        }
        if (!press) return false;
        KeyMapping[] k = {tap, inspect, mouth, band, tray};
        int[] w = {CigarPackets.TAP, CigarPackets.INSPECT, CigarPackets.MOUTH, CigarPackets.BAND, CigarPackets.TRAY};
        for (int i = 0; i < k.length; i++) if (k[i].matches(e)) {
            send(w[i]);
            return true;
        }
        return false;
    }

    /** 카메라가 내 눈을 떠나 있는지 (짠 시점, 기절, 기계 앞 시점). */
    static boolean outsideView() {
        return JjanCamera.active() || dev.newyear.countdown.client.BlackoutPose.mine();
    }

    /** 1인칭 카메라가 재떨이 쪽으로 숙는 만큼 {x, y, z, 내려다보는 각도} (없으면 null). */
    public static double[] lean(net.minecraft.world.phys.Vec3 eye, float pitch, org.joml.Quaternionf rot) {
        return SCENE.lean(eye, pitch, rot);
    }

    /** 1인칭에서 바닐라의 손 대신 시가를 쥔 손을 그리는지. */
    public static boolean hidesHands(net.minecraft.world.item.ItemStack drawn) {
        Actor a = SCENE.mine();
        if (SCENE.leaving()) return true;
        Minecraft mc = Minecraft.getInstance();
        Item it = mc.player == null ? null : mc.player.getMainHandItem().getItem();
        if (it instanceof CigarItem) return true;
        // 방금 내려놓거나 던진 시가를 게임이 납작한 그림으로 내리는 짧은 동안
        if (drawn.getItem() instanceof CigarItem) return true;
        return a != null && (!a.act.mouth() || it instanceof CigarCaseItem && a.act == Act.TAKE);
    }

    /** 문제가 생겨 이번 접속 동안 끈 것 (게임 화면, 영상). */
    private static boolean broken, filmBroken;

    private static void frame(CameraRenderState cam) {
        int tier = force >= 0 ? force : dev.newyear.countdown.client.ClientConfig.get().cigarQuality;
        boolean film = dev.newyear.countdown.client.replay.ReplayExport.inPass();
        if (film ? filmBroken : broken) return;
        try {
            if (film) CigarReplay.frame(cam, tier);
            else SMOKE.frame(cam, scene, tier);
        } catch (Exception e) {
            // 시가 때문에 게임이나 영상이 멈추면 안 된다
            if (film) filmBroken = true;
            else broken = true;
            SCENE.fail();
            dev.newyear.countdown.NewYearCountdown.LOGGER.error("[시가] 그리다가 문제가 생겨 끕니다", e);
        }
    }

    // 시험용 (개발 중 원격으로 부른다)
    public static String test(String what, String v) {
        switch (what) {
            case "tier" -> force = Integer.parseInt(v);
            case "debug" -> SMOKE.debug = Integer.parseInt(v);
            case "stats" -> {}
            case "rig" -> scene = v.equals("1") ? RIG : SCENE;
            case "do" -> {
                int w = Integer.parseInt(v);
                if (w == 0) down();
                else if (w == 1) up();
                else send(w);
            }
            case "tune" -> {
                String[] a = v.split(",");
                Grips.TUNE[Integer.parseInt(a[0])] = Float.parseFloat(a[1]);
                Grips.clear();
            }
            case "pk" -> {
                String[] a = v.split(",");
                SmokeProbe.K[Integer.parseInt(a[0])] = Float.parseFloat(a[1]);
                SMOKE.clear();
                SmokeProbe.emitted = 0;
            }
            case "probe" -> {
                SmokeProbe.on = v.equals("1");
                SmokeProbe.emitted = 0;
            }
            case "act" -> {
                Actor a = SCENE.mine();
                return a == null ? "none" : a.act + " " + a.t + " " + a.st.data() + " lit " + a.st.lit() + " smoke " + a.cig.burn.smoke + " glow " + a.cig.burn.glow + " front " + a.cig.burn.front + " end " + a.cig.burn.end;
            }
            case "embers" -> {
                return SCENE.embers();
            }
            case "freeze" -> {
                String[] a = v.split(",");
                SCENE.freezeAct = a[0].equals("off") ? null : Act.valueOf(a[0]);
                SCENE.freezeT = a.length > 1 ? Float.parseFloat(a[1]) : 0;
            }
            case "pose" -> Actor.tune(v.substring(0, v.indexOf(':')), v.substring(v.indexOf(':') + 1));
            case "reload" -> Minecraft.getInstance().reloadResourcePacks();
            default -> RIG.set(what, v);
        }
        return SMOKE.stats() + SmokeProbe.text();
    }
}
