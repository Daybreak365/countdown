package dev.newyear.countdown.client.fishing;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.client.FishMarketRenderer;
import dev.newyear.countdown.fishing.Angling;
import dev.newyear.countdown.fishing.FishFight;
import dev.newyear.countdown.fishing.FishFight.Heave;
import dev.newyear.countdown.fishing.FishFight.Move;
import dev.newyear.countdown.fishing.FishPackets.BiteS2C;
import dev.newyear.countdown.fishing.FishPackets.BookS2C;
import dev.newyear.countdown.fishing.FishPackets.CaughtS2C;
import dev.newyear.countdown.fishing.FishPackets.InputC2S;
import dev.newyear.countdown.fishing.FishPackets.LostS2C;
import dev.newyear.countdown.fishing.FishPackets.SoldS2C;
import dev.newyear.countdown.fishing.FishPackets.StrikeC2S;
import dev.newyear.countdown.fishing.FishRules;
import dev.newyear.countdown.fishing.Fishing;
import dev.newyear.countdown.fishing.FloatEntity;
import java.io.ByteArrayOutputStream;
import java.util.function.DoubleSupplier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 낚시 조작 (클라이언트): 찌가 물에 있는 동안의 우클릭을 맡고(거두기·챔질·당기기), 줄다리기를 지연 없이 먼저 계산해 보여 준다.
 *
 * <p>줄다리기 입력은 둘이다: 클릭 한 번이 당기기 한 번이고, 물고기가 달아나면 시점이 끌려가므로 마우스로 버틴다. 당길 때마다 시점이 채이고
 * 낚싯대가 튕기고 소리가 나서, 한 번 한 번이 손에 걸리게 한다.
 */
public final class FishingClient {
    /** 줄다리기의 지금 모습. side 는 -1 ~ 1, heave 는 당긴 뒤 흐른 틱, leap 은 뛰어오른 진행(아니면 -1). */
    record Tug(float tension, float side, Move move, boolean running, float resist, float heave, float leap) {}

    // 우클릭: 한 번 누를 때 한 번만 (바닐라는 누르고 있으면 되풀이해 부른다)
    private static boolean armed = true;

    static @Nullable BiteS2C bite;
    static int biteTicks;

    static @Nullable FishFight fight;
    private static FloatEntity.@Nullable Path path;
    private static int fightFloat, overTicks;
    private static float dist0, side0;
    private static boolean pull, restless;
    /** 당긴 뒤, 채인 뒤 흐른 틱과 마지막으로 당긴 결과. */
    static int heaveTicks = 1000;
    static Heave lastHeave = Heave.NONE;
    /** 물고기가 움직이기 시작할 때 보던 쪽. */
    private static float baseYaw, basePitch;
    private static final ByteArrayOutputStream INPUT = new ByteArrayOutputStream();
    /** 줄다리기를 몇 번 했는지 (처음 몇 번만 하는 방법을 화면에 적는다). */
    static int fights;

    // 시점: 끌림과 채임 (프레임마다)
    private static double frameAt = Double.NaN, kickAt = -100;
    private static float kickUp, kickSide, kickNow, kickNowSide;

    private static int lifter = -1;
    private static double liftUntil;

    private static @Nullable Loop dragSound, creakSound;

    private FishingClient() {}

    public static void init() {
        ItemModels.ID_MAPPER.put(ModReg.id("fish"), FishItemModel.Unbaked.MAP_CODEC);
        ItemModels.ID_MAPPER.put(ModReg.id("bending_rod"), BendingRodModel.Unbaked.MAP_CODEC);
        EntityRendererRegistry.register(Fishing.FLOAT, FloatRenderer::new);
        EntityRendererRegistry.register(Fishing.SCHOOL, SchoolRenderer::new);
        BlockEntityRenderers.register(Fishing.MARKET_BE, FishMarketRenderer::new);
        HudElementRegistry.addLast(ModReg.id("fishing"), FishingHud::render);
        ClientTickEvents.END_CLIENT_TICK.register(FishingClient::tick);

        ClientPlayNetworking.registerGlobalReceiver(BiteS2C.ID, (payload, ctx) -> {
            bite = payload;
            biteTicks = 0;
        });
        ClientPlayNetworking.registerGlobalReceiver(LostS2C.ID, (payload, ctx) -> {
            endFight();
            bite = null;
            FishingHud.lost(payload.reason());
        });
        ClientPlayNetworking.registerGlobalReceiver(CaughtS2C.ID, (payload, ctx) -> {
            endFight();
            bite = null;
            lifter = ctx.player().getId();
            liftUntil = FishingAnim.now() + 14;
            kick(3.2f, 0);
            FishingHud.caught(payload);
        });
        ClientPlayNetworking.registerGlobalReceiver(SoldS2C.ID, (payload, ctx) -> {
            FishingHud.sold(payload);
            if (Minecraft.getInstance().gui.screen() instanceof FishMarketScreen s) s.refresh();
        });
        ClientPlayNetworking.registerGlobalReceiver(BookS2C.ID, (payload, ctx) -> Minecraft.getInstance().gui.setScreen(new FishMarketScreen(payload)));
    }

    // ------------------------------------------------------------------ 우클릭

    /** 우클릭마다 바닐라보다 먼저 불린다 (MinecraftMixin). true 면 바닐라는 아무것도 하지 않는다: 앞의 블록이나 엔티티도 건드리지 않는다. */
    public static boolean onUse(LocalPlayer p) {
        FloatEntity f = FloatEntity.of(p);
        boolean mine = f != null && f.phase() != FloatEntity.FLY || fight != null || bite != null;
        if (!mine && !p.getMainHandItem().is(Items.FISHING_ROD)) return false;
        // 누르고 있다고 던졌다 거뒀다 하지 않는다
        if (!armed) return true;
        armed = false;
        if (!mine) return false;
        if (fight != null) {
            pull = true;
            return true;
        }
        if (f == null) return false;
        if (bite != null && bite.floatId() == f.getId()) strike(p, f);
        else if (f.phase() == FloatEntity.WAIT || f.phase() == FloatEntity.APPROACH) {
            ClientPlayNetworking.send(new StrikeC2S(-1));
            p.swing(FishingAnim.hand(p), SwingAnimation.DEFAULT, false);
        }
        return true;
    }

    private static void strike(Player p, FloatEntity f) {
        BiteS2C b = bite;
        int reaction = biteTicks;
        bite = null;
        ClientPlayNetworking.send(new StrikeC2S(reaction));
        kick(3.4f, 0);
        if (reaction > b.window()) {
            FishingHud.lost("late");
            return;
        }
        boolean perfect = reaction <= FishRules.PERFECT;
        fight = new FishFight(b.seed(), b.power(), perfect);
        path = new FloatEntity.Path(p.level(), f.position(), p.position());
        fightFloat = f.getId();
        overTicks = 0;
        dist0 = 1;
        side0 = 0;
        pull = false;
        restless = false;
        heaveTicks = 1000;
        INPUT.reset();
        fights++;
        play(Fishing.HOOK, perfect ? 1.15f : 1f, 1f);
        if (perfect) FishingHud.perfect();
    }

    // ------------------------------------------------------------------ 한 틱

    private static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) {
            endFight();
            bite = null;
            armed = true;
            FishingAnim.clear();
            return;
        }
        if (mc.isPaused()) return;
        if (!mc.options.keyUse.isDown()) armed = true;
        FishingHud.tick();
        heaveTicks++;
        if (bite != null && ++biteTicks > bite.window()) {
            bite = null;
            FishingHud.lost("late");
        }
        if (fight != null) fightTick(mc, p);
        sounds(mc, p);
    }

    private static void fightTick(Minecraft mc, LocalPlayer p) {
        FloatEntity f = FloatEntity.of(p);
        // 서버가 찌를 치웠거나 결과를 보내지 않으면 그만둔다
        if (f == null || f.getId() != fightFloat || fight.result() != FishFight.Result.GOING) {
            if (++overTicks > 40) endFight();
            if (fight == null || fight.result() != FishFight.Result.GOING) return;
        } else overTicks = 0;
        boolean stirs = fight.warning() || fight.running();
        if (stirs && !restless) {
            baseYaw = p.getYRot();
            basePitch = p.getXRot();
        }
        restless = stirs;
        int yaw = stirs ? angle(yawOff(p)) : 0, pitch = stirs ? angle(pitchOff(p)) : 0;
        dist0 = fight.dist();
        side0 = fight.side();
        boolean ran = fight.running(), flew = fight.airborne(), pulled = pull;
        pull = false;
        FishFight.Result r = fight.tick(pulled, yaw, pitch);
        INPUT.write(pulled ? 1 : 0);
        INPUT.write(yaw);
        INPUT.write(pitch);
        if (INPUT.size() >= 2 * InputC2S.BYTES || r != FishFight.Result.GOING) {
            ClientPlayNetworking.send(new InputC2S(fightFloat, INPUT.toByteArray()));
            INPUT.reset();
        }
        feel(p, f, ran, flew);
    }

    private static int angle(float degrees) {
        return Mth.clamp(Math.round(degrees), -90, 90);
    }

    private static float yawOff(LocalPlayer p) {
        return Mth.wrapDegrees(p.getYRot() - kickNowSide - baseYaw);
    }

    private static float pitchOff(LocalPlayer p) {
        return p.getXRot() - kickNow - basePitch;
    }

    /** 이번 틱에 일어난 일을 손에 느끼게 한다: 시점 채임, 소리, 물보라. */
    private static void feel(LocalPlayer p, @Nullable FloatEntity f, boolean ran, boolean flew) {
        float power = fight.power();
        Heave h = fight.heave();
        if (h != Heave.NONE) {
            heaveTicks = 0;
            lastHeave = h;
            float weight = 1.1f - 0.35f * power;   // 큰 놈은 묵직하게
            switch (h) {
                case GOOD -> {
                    kick(1.5f + 1.3f * power, 0);
                    play(Fishing.HEAVE, weight, 0.8f);
                    play(Fishing.TICK, 1 + 0.075f * fight.combo(), 0.45f);
                }
                case CATCH -> {
                    kick(3.6f, 0);
                    play(Fishing.HEAVE, weight * 0.9f, 1f);
                    play(Fishing.TICK, 1.6f, 0.7f);
                }
                case WEAK -> {
                    kick(0.6f, 0);
                    play(Fishing.HEAVE, weight * 1.35f, 0.35f);
                }
                case HARD -> {
                    kick(2.2f, p.getRandom().nextBoolean() ? 1.2f : -1.2f);
                    play(Fishing.HEAVE, weight * 0.8f, 0.8f);
                    play(Fishing.SHAKE, 0.85f, 0.7f);
                }
                case TORN -> {
                    kick(1.2f, p.getRandom().nextBoolean() ? 2f : -2f);
                    play(Fishing.SHAKE, 1.3f, 0.9f);
                }
                default -> {
                }
            }
            Vec3 at = f == null ? null : mine(f, 1);
            if (at != null) for (int i = 0; i < 5; i++) p.level().addParticle(ParticleTypes.SPLASH, at.x + p.getRandom().nextGaussian() * 0.15, at.y + 0.05, at.z + p.getRandom().nextGaussian() * 0.15, 0, 0.1, 0);
        }
        if (fight.shook()) {
            kick(-1.6f - power, p.getRandom().nextBoolean() ? 1.4f : -1.4f);
            play(Fishing.SHAKE, 1.1f - 0.3f * power, 0.8f);
        }
        if (fight.running() && !ran) {
            kick(-1.5f - 2 * power, 0);
            play(Fishing.YANK, 1.15f - 0.35f * power, 0.9f);
        }
        if (fight.airborne() && !flew) kick(1.5f, 0);
    }

    // ------------------------------------------------------------------ 시점

    /** 시점을 잠깐 챈다: up 위로, right 오른쪽으로(도). 금세 제자리로 돌아온다. */
    private static void kick(float up, float right) {
        kickUp = up;
        kickSide = right;
        kickAt = FishingAnim.now();
    }

    /** 프레임마다 (MinecraftMixin): 달아나는 물고기가 시점을 끌고 가고, 채인 시점이 되돌아온다. */
    public static void frame() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) {
            kickNow = kickNowSide = 0;
            frameAt = Double.NaN;
            return;
        }
        double now = FishingAnim.now(), dt = Double.isNaN(frameAt) ? 0 : Mth.clamp(now - frameAt, 0, 2);
        frameAt = now;
        if (mc.isPaused()) return;
        float k = FishingAnim.whip((float) (now - kickAt)), up = -kickUp * k, right = kickSide * k;
        float dx = right - kickNowSide, dy = up - kickNow;
        kickNow = up;
        kickNowSide = right;
        if (fight != null && restless && fight.running() && fight.result() == FishFight.Result.GOING && mc.gui.screen() == null) {
            float d = (float) (fight.drag(fight.along(yawOff(p), pitchOff(p))) * dt);
            switch (fight.move()) {
                case LEFT -> dx -= d;
                case RIGHT -> dx += d;
                case DIVE -> dy += d;
                default -> {
                }
            }
        }
        if (dx != 0 || dy != 0) p.turn(dx / 0.15, dy / 0.15);
    }

    private static void endFight() {
        fight = null;
        path = null;
        pull = false;
        restless = false;
    }

    // ------------------------------------------------------------------ 그릴 때 묻는 것

    /** 이 찌의 줄다리기 모습: 내 것이면 내 화면의 계산, 남의 것이면 서버가 알려 준 값. */
    static Tug tug(FloatEntity f, float pt) {
        if (fight != null && f.getId() == fightFloat)
            return new Tug(fight.tension(), fight.side(), fight.warning() ? Move.CALM : fight.move(), fight.running(), fight.resist(), heaveTicks + pt, fight.leap());
        Move m = f.move();
        boolean run = m == Move.LEFT || m == Move.RIGHT || m == Move.DIVE;
        return new Tug(f.tension(), m == Move.LEFT ? -0.7f : m == Move.RIGHT ? 0.7f : 0, m, run, 1, f.heaveTicks + pt, m == Move.JUMP ? Math.min(1, (f.moveTicks + pt) / 15f) : -1);
    }

    /** 내가 줄다리기 중인 물고기의 자리. 내 것이 아니면 null. */
    static @Nullable Vec3 mine(FloatEntity f, float pt) {
        if (fight == null || path == null || f.getId() != fightFloat) return null;
        return path.at(f.level(), Mth.lerp(pt, dist0, fight.dist()), Mth.lerp(pt, side0, fight.side()));
    }

    /** 챘을 때 찌까지의 거리(칸): 남은 거리를 m 로 보여 준다. */
    static double reach() {
        return path == null ? 10 : path.length();
    }

    /** 방금 낚아 올려서 낚싯대를 치켜든 사람인지. */
    static boolean lifting(int id) {
        return id == lifter && FishingAnim.now() < liftUntil;
    }

    // ------------------------------------------------------------------ 소리

    static void play(SoundEvent s, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(s, pitch, volume));
    }

    private static void sounds(Minecraft mc, LocalPlayer p) {
        boolean on = fight != null && fight.result() == FishFight.Result.GOING;
        if (!on) return;
        if (dragSound == null || dragSound.isStopped()) mc.getSoundManager().play(dragSound = new Loop(Fishing.DRAG, () -> fight != null && fight.running() ? 0.35 + 0.4 * fight.power() : 0, () -> fight == null ? 1 : 1.25 - 0.4 * fight.resist() + 0.2 * fight.stamina()));
        if (creakSound == null || creakSound.isStopped()) mc.getSoundManager().play(creakSound = new Loop(Fishing.CREAK, () -> fight == null ? 0 : Mth.clamp((fight.tension() - 0.8) * 3, 0, 0.8), () -> fight == null ? 1 : 0.8 + 0.4 * fight.tension()));
    }

    /** 줄다리기 동안 크기와 높이가 따라 변하는 되풀이 소리. 줄다리기가 끝나면 잦아들고 멈춘다. */
    private static final class Loop extends AbstractTickableSoundInstance {
        private final DoubleSupplier loud, high;

        Loop(SoundEvent event, DoubleSupplier loud, DoubleSupplier high) {
            super(event, SoundSource.PLAYERS, RandomSource.create());
            this.loud = loud;
            this.high = high;
            looping = true;
            delay = 0;
            volume = 0.01f;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            boolean over = fight == null || fight.result() != FishFight.Result.GOING;
            volume += ((over ? 0 : (float) loud.getAsDouble()) - volume) * 0.45f;
            pitch += ((float) high.getAsDouble() - pitch) * 0.3f;
            if (over && volume < 0.02f) stop();
        }
    }
}
