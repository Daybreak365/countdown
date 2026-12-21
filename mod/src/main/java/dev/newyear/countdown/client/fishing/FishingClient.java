package dev.newyear.countdown.client.fishing;

import dev.newyear.countdown.ModReg;
import dev.newyear.countdown.client.FishMarketRenderer;
import dev.newyear.countdown.fishing.FishFight;
import dev.newyear.countdown.fishing.FishPackets.BiteS2C;
import dev.newyear.countdown.fishing.FishPackets.BookC2S;
import dev.newyear.countdown.fishing.FishPackets.BookS2C;
import dev.newyear.countdown.fishing.FishPackets.CastC2S;
import dev.newyear.countdown.fishing.FishPackets.CaughtS2C;
import dev.newyear.countdown.fishing.FishPackets.ChargeC2S;
import dev.newyear.countdown.fishing.FishPackets.InputC2S;
import dev.newyear.countdown.fishing.FishPackets.LostS2C;
import dev.newyear.countdown.fishing.FishPackets.SoldS2C;
import dev.newyear.countdown.fishing.FishPackets.StrikeC2S;
import dev.newyear.countdown.fishing.FishRules;
import dev.newyear.countdown.fishing.Fishing;
import dev.newyear.countdown.fishing.FloatEntity;
import dev.newyear.countdown.fishing.WinterRodItem;
import java.io.ByteArrayOutputStream;
import java.util.function.DoubleSupplier;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.renderer.item.ItemModels;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * 낚시 조작 (클라이언트): 우클릭을 무엇으로 볼지 정하고(힘 모으기·챔질·감기·거두기), 줄다리기를 지연 없이 먼저 계산해 보여 준다.
 *
 * <p>줄다리기 입력은 둘뿐이다: 우클릭을 누르고 있으면 감고, 물고기가 달아나기 시작한 뒤 고개를 돌린 쪽으로 낚싯대가 눕는다.
 */
public final class FishingClient {
    /** 줄다리기의 지금 모습. lean·side 는 -1 ~ 1. */
    record Tug(float tension, float lean, float side, boolean reeling, boolean running) {}

    /** 이만큼(도) 고개를 돌리면 낚싯대를 눕힌 것으로 친다. */
    static final float LEAN_DEGREES = 7;
    /** 담가 둔 찌를 거두면서 이만큼(틱) 넘게 누르고 있으면 곧바로 다시 던진다. */
    private static final int RECAST = 5;

    // 우클릭: 한 번 누를 때 한 번만 (바닐라는 누르고 있으면 되풀이해 부른다)
    private static boolean armed = true;
    private static @Nullable FloatEntity retrieved;

    static @Nullable BiteS2C bite;
    static int biteTicks;

    static @Nullable FishFight fight;
    private static FloatEntity.@Nullable Path path;
    private static int fightFloat, overTicks;
    private static float baseYaw, dist0, side0, lean0;
    private static int lean;
    private static boolean reeling, ran;
    private static final ByteArrayOutputStream INPUT = new ByteArrayOutputStream();
    /** 줄다리기를 몇 번 했는지 (처음 몇 번만 하는 방법을 화면에 적는다). */
    static int fights;

    private static int lifter = -1;
    private static double liftUntil;

    private static @Nullable Loop reelSound, dragSound, creakSound;

    private FishingClient() {}

    public static void init() {
        ItemModels.ID_MAPPER.put(ModReg.id("fish"), FishItemModel.Unbaked.MAP_CODEC);
        ItemModels.ID_MAPPER.put(ModReg.id("rod"), RodItemModel.Unbaked.MAP_CODEC);
        EntityRendererRegistry.register(Fishing.FLOAT, FloatRenderer::new);
        EntityRendererRegistry.register(Fishing.SCHOOL, SchoolRenderer::new);
        BlockEntityRenderers.register(Fishing.MARKET_BE, FishMarketRenderer::new);
        HudElementRegistry.addLast(ModReg.id("fishing"), FishingHud::render);
        ClientTickEvents.END_CLIENT_TICK.register(FishingClient::tick);

        WinterRodItem.client = new WinterRodItem.ClientUse() {
            @Override
            public boolean use(Player player, InteractionHand hand) {
                return press(player);
            }

            @Override
            public void release(Player player, int ticks) {
                FishingClient.release(player, ticks);
            }
        };
        // 줄다리기 중에는 앞의 블록이나 엔티티를 건드리지 않는다
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> level.isClientSide() && busy(player) ? InteractionResult.FAIL : InteractionResult.PASS);
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> level.isClientSide() && busy(player) ? InteractionResult.FAIL : InteractionResult.PASS);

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
            FishingHud.caught(payload);
        });
        ClientPlayNetworking.registerGlobalReceiver(SoldS2C.ID, (payload, ctx) -> {
            FishingHud.sold(payload);
            if (Minecraft.getInstance().gui.screen() instanceof FishMarketScreen s) s.refresh();
        });
        ClientPlayNetworking.registerGlobalReceiver(BookS2C.ID, (payload, ctx) -> Minecraft.getInstance().gui.setScreen(new FishMarketScreen(payload)));
    }

    private static boolean busy(Player p) {
        return p == Minecraft.getInstance().player && (fight != null || bite != null) && WinterRodItem.hand(p) != null;
    }

    // ------------------------------------------------------------------ 우클릭

    private static boolean press(Player p) {
        if (p != Minecraft.getInstance().player || !armed) return false;
        armed = false;
        retrieved = null;
        if (fight != null) return false;
        FloatEntity f = FloatEntity.of(p);
        if (f == null) {
            if (p.isShiftKeyDown()) {
                ClientPlayNetworking.send(new BookC2S());
                return false;
            }
            ClientPlayNetworking.send(new ChargeC2S());
            return true;
        }
        if (bite != null && bite.floatId() == f.getId()) {
            strike(p, f);
            return false;
        }
        switch (f.phase()) {
            case FloatEntity.WAIT -> {
                // 거둔다. 그대로 누르고 있으면 다시 던질 힘을 모은다
                ClientPlayNetworking.send(new StrikeC2S(-1));
                ClientPlayNetworking.send(new ChargeC2S());
                retrieved = f;
                return true;
            }
            case FloatEntity.APPROACH -> {
                ClientPlayNetworking.send(new StrikeC2S(-1));
                return false;
            }
            default -> {
                return false;
            }
        }
    }

    private static void release(Player p, int ticks) {
        if (p != Minecraft.getInstance().player) return;
        boolean tap = retrieved != null && ticks < RECAST;
        retrieved = null;
        if (!tap) ClientPlayNetworking.send(new CastC2S(WinterRodItem.power(ticks)));
    }

    private static void strike(Player p, FloatEntity f) {
        BiteS2C b = bite;
        int reaction = biteTicks;
        bite = null;
        ClientPlayNetworking.send(new StrikeC2S(reaction));
        FishRules.Rod rod = WinterRodItem.rodOf(p);
        if (reaction > b.window() || rod == null) {
            FishingHud.lost("late");
            return;
        }
        boolean perfect = reaction <= FishRules.PERFECT;
        fight = new FishFight(b.seed(), b.power(), rod, perfect);
        path = new FloatEntity.Path(p.level(), f.position(), p.position());
        fightFloat = f.getId();
        overTicks = 0;
        dist0 = 1;
        side0 = 0;
        lean = 0;
        lean0 = 0;
        ran = false;
        baseYaw = p.getYRot();
        INPUT.reset();
        fights++;
        play(Fishing.HOOK, perfect ? 1.15f : 1f, 0.8f);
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
        if (fight.running() && !ran) baseYaw = p.getYRot();
        ran = fight.running();
        float turned = Mth.wrapDegrees(p.getYRot() - baseYaw);
        lean = !ran || fight.dir() == 0 ? 0 : turned > LEAN_DEGREES ? 1 : turned < -LEAN_DEGREES ? -1 : 0;
        reeling = mc.options.keyUse.isDown() && mc.gui.screen() == null;
        dist0 = fight.dist();
        side0 = fight.side();
        lean0 += (lean - lean0) * 0.4f;
        FishFight.Result r = fight.tick(reeling, lean);
        INPUT.write(InputC2S.pack(reeling, lean));
        if (INPUT.size() >= 2 || r != FishFight.Result.GOING) {
            ClientPlayNetworking.send(new InputC2S(fightFloat, INPUT.toByteArray()));
            INPUT.reset();
        }
        if (r != FishFight.Result.GOING) reeling = false;
    }

    private static void endFight() {
        fight = null;
        path = null;
        reeling = false;
        lean = 0;
        lean0 = 0;
    }

    // ------------------------------------------------------------------ 그릴 때 묻는 것

    /** 이 찌의 줄다리기 모습: 내 것이면 내 화면의 계산, 남의 것이면 서버가 알려 준 팽팽함. */
    static Tug tug(FloatEntity f, Player owner) {
        if (fight != null && f.getId() == fightFloat) return new Tug(fight.tension(), lean0, fight.side(), reeling, fight.running());
        float t = f.tension();
        return new Tug(t, 0, 0, t > 0.45f, t > 0.75f);
    }

    /** 내가 줄다리기 중인 물고기의 자리. 내 것이 아니면 null. */
    static @Nullable Vec3 mine(FloatEntity f, float pt) {
        if (fight == null || path == null || f.getId() != fightFloat) return null;
        return path.at(f.level(), Mth.lerp(pt, dist0, fight.dist()), Mth.lerp(pt, side0, fight.side()));
    }

    static int lean() {
        return lean;
    }

    static boolean reeling() {
        return reeling;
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
        if (reelSound == null || reelSound.isStopped()) mc.getSoundManager().play(reelSound = new Loop(Fishing.REEL, () -> reeling ? 0.55 : 0, () -> fight == null ? 1 : 1.15 - 0.35 * fight.tension()));
        if (dragSound == null || dragSound.isStopped()) mc.getSoundManager().play(dragSound = new Loop(Fishing.DRAG, () -> fight != null && fight.running() && !reeling ? 0.6 : 0, () -> fight == null ? 1 : 0.85 + 0.35 * fight.stamina()));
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
