package dev.newyear.countdown.omikuji;

import dev.newyear.countdown.ModSounds;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import java.util.UUID;

/**
 * 오미쿠지 뽑기대. 우클릭하면 종이가 가득 든 상자가 열리고({@link #open}), 뒤적이다 고른 종이가 펼쳐진다({@link #pick}).
 * 종이의 내용은 상자를 열 때 서버가 이미 정해 두었고, 연출은 모든 근처 클라이언트가 같은 시간표로 재생한다.
 */
public class OmikujiBlockEntity extends BlockEntity {
    /** 종이를 고른 뒤의 시간표 (tick): 종이가 올라옴 → 결과 공개 → (다음 사람 차례) → 종이가 사라짐 → 글자 정리. */
    public static final int RISE_END = 12;
    public static final int REVEAL_AT = 16;
    public static final int BUSY_UNTIL = 40;
    public static final int PAPER_DOWN_AT = 76;
    public static final int SLIP_UNTIL = 134;
    /** 한 사람이 뒤적일 수 있는 시간. 지나면 다음 사람에게 넘긴다. */
    public static final int RUMMAGE_TICKS = 20 * 60;
    private static final int RUSTLE_EVERY = 14;
    private static final double REACH = 10;

    // 서버 상태
    private UUID rummager;          // 지금 뒤적이는 사람
    private long rummageStart;
    private OmikujiPile pile;
    private int layout;
    private long startTick = -1;    // 종이를 고른 때
    private UUID drawer;
    private OmikujiPile.Slip slip;
    private boolean revealed;

    // 클라이언트 연출 상태
    public long animStart = -100000;
    public int animResult = -1;
    public boolean rummaging;
    public long rummageAt = -100000;

    public OmikujiBlockEntity(BlockPos pos, BlockState state) {
        super(OmikujiBlocks.OMIKUJI_BE, pos, state);
    }

    public static void tick(Level world, BlockPos pos, BlockState state, OmikujiBlockEntity be) {
        if (world instanceof ServerLevel sw) be.serverTick(sw);
    }

    private void serverTick(ServerLevel world) {
        if (rummager != null) {
            long t = world.getGameTime() - rummageStart;
            ServerPlayer p = world.getServer().getPlayerList().getPlayer(rummager);
            if (t >= RUMMAGE_TICKS || p == null || p.level() != world || !p.isAlive() || !inReach(p, worldPosition)) release(world);
            else if (t % RUSTLE_EVERY == RUSTLE_EVERY - 1) {
                // 본인은 제 화면에서 손을 움직인 만큼 듣는다
                world.playSound(p, worldPosition.above(2), SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.5f, 0.9f + 0.5f * world.getRandom().nextFloat());
            }
        }
        if (startTick < 0) return;
        long dt = world.getGameTime() - startTick;
        if (!revealed && dt >= REVEAL_AT) {
            revealed = true;
            reveal(world);
        }
        if (dt >= BUSY_UNTIL) startTick = -1;
    }

    static boolean inReach(ServerPlayer p, BlockPos pos) {
        return p.blockPosition().distSqr(pos) <= REACH * REACH;
    }

    /** 우클릭: 종이 상자를 연다 (서버). 한 번에 한 사람씩. */
    public void open(ServerPlayer sp) {
        if (!(level instanceof ServerLevel sw)) return;
        if (startTick >= 0 || rummager != null && !rummager.equals(sp.getUUID())) {
            sp.sendOverlayMessage(Component.translatable("omikuji.newyearcountdown.busy"));
            return;
        }
        if (rummager == null) {
            rummager = sp.getUUID();
            rummageStart = sw.getGameTime();
            pile = new OmikujiPile(new java.security.SecureRandom());    // 클라이언트로 가는 layout 에서 내용을 거꾸로 알아낼 수 없게
            layout = sw.getRandom().nextInt();
            sw.playSound(null, worldPosition, ModSounds.OMIKUJI_SUZU, SoundSource.BLOCKS, 0.9f, 1.0f);
            tellRummage(sw, true);
        }
        ServerPlayNetworking.send(sp, new OmikujiPackets.PileS2C(worldPosition, layout, OmikujiPile.SIZE));
    }

    /** 고른 종이를 펼친다 (서버). 그 종이에 이미 적혀 있던 운세가 나온다. */
    public void pick(ServerPlayer sp, int index) {
        if (!(level instanceof ServerLevel sw) || startTick >= 0) return;
        if (!sp.getUUID().equals(rummager) || !pile.has(index)) return;
        slip = pile.get(index);
        drawer = rummager;
        revealed = false;
        startTick = sw.getGameTime();
        release(sw);
        sw.playSound(null, worldPosition, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 1.0f, 0.7f);
        for (ServerPlayer p : PlayerLookup.tracking(sw, worldPosition)) {
            ServerPlayNetworking.send(p, new OmikujiPackets.AnimS2C(worldPosition, slip.result()));
        }
    }

    /** 고르지 않고 손을 뗐다 (서버). */
    public void leave(ServerPlayer sp) {
        if (level instanceof ServerLevel sw && sp.getUUID().equals(rummager)) release(sw);
    }

    private void release(ServerLevel sw) {
        rummager = null;
        pile = null;
        tellRummage(sw, false);
    }

    private void tellRummage(ServerLevel sw, boolean active) {
        for (ServerPlayer p : PlayerLookup.tracking(sw, worldPosition)) {
            ServerPlayNetworking.send(p, new OmikujiPackets.RummageS2C(worldPosition, active));
        }
    }

    private void reveal(ServerLevel sw) {
        Fortunes.Fortune f = Fortunes.get(slip.result());
        sw.playSound(null, worldPosition, ModSounds.OMIKUJI_REVEAL, SoundSource.BLOCKS, 1.0f, f.tier() < 0 ? 0.7f : 1.0f);
        if (f.tier() == 2) sw.playSound(null, worldPosition, SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.BLOCKS, 1.0f, 1.0f);
        if (f.tier() == -2) sw.playSound(null, worldPosition, SoundEvents.WITHER_AMBIENT, SoundSource.BLOCKS, 0.4f, 1.6f);

        spawnParticles(sw);

        ServerPlayer p = drawer == null ? null : sw.getServer().getPlayerList().getPlayer(drawer);
        if (p == null) return;

        Component name = Component.translatable("omikuji.newyearcountdown.fortune." + f.key()).withStyle(f.color(), ChatFormatting.BOLD);
        // 결과는 채팅이 아니라 뽑은 사람 화면에 운세 종이 UI 로 보여 준다
        OmikujiData.Entry saved = OmikujiData.get(sw.getServer())
                .add(p.getUUID(), slip.result(), slip.number(), System.currentTimeMillis(), slip.seed());
        ServerPlayNetworking.send(p, new OmikujiPackets.ResultS2C(saved.result, saved.number, saved.time, saved.seed));

        if (f.tier() == 2) { // 대길은 서버 전체에 알린다
            sw.getServer().getPlayerList().broadcastSystemMessage(
                    Component.translatable("omikuji.newyearcountdown.broadcast", p.getDisplayName(), name), false);
        }
    }

    /** 결과에 맞는 파티클 연출 (서버가 뿌리면 근처 모두에게 보인다). */
    private void spawnParticles(ServerLevel sw) {
        double x = worldPosition.getX() + 0.5, y = worldPosition.getY() + 2.9, z = worldPosition.getZ() + 0.5;
        Fortunes.Fortune f = Fortunes.get(slip.result());
        switch (f.key()) {
            case "daekil" -> { // 대길: 황금빛 폭죽
                sw.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, x, y, z, 50, 0.5, 0.3, 0.5, 0.4);
                sw.sendParticles(ParticleTypes.END_ROD, x, y + 0.3, z, 30, 0.8, 0.5, 0.8, 0.05);
            }
            case "jungil", "sokil" -> sw.sendParticles(ParticleTypes.HAPPY_VILLAGER, x, y, z, 24, 0.7, 0.4, 0.7, 0.0);
            case "malgil" -> sw.sendParticles(ParticleTypes.END_ROD, x, y, z, 14, 0.5, 0.3, 0.5, 0.02);
            case "pyeongta" -> sw.sendParticles(ParticleTypes.CHERRY_LEAVES, x, y + 0.5, z, 30, 0.9, 0.4, 0.9, 0.0);
            case "jwejwe" -> { // 대흉
                sw.sendParticles(ParticleTypes.SOUL, x, y, z, 20, 0.5, 0.3, 0.5, 0.03);
                sw.sendParticles(ParticleTypes.LARGE_SMOKE, x, y, z, 16, 0.5, 0.2, 0.5, 0.02);
            }
            default -> sw.sendParticles(ParticleTypes.SMOKE, x, y, z, 20, 0.4, 0.2, 0.4, 0.02);   // 흉 계열
        }
    }
}
