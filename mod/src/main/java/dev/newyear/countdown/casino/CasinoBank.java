package dev.newyear.countdown.casino;

import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 칩 출납: 칩 지급(가방이 차면 발밑에 떨어뜨림), 접속하지 않은 사람의 당첨금 보관과 다음 접속 때 지급,
 * 칩 교환소(ChipExchangeMenu)의 무료 칩 버튼으로 처음 한 번만 받는 시작 칩(STARTER).
 */
public final class CasinoBank {
    public static final long STARTER = 2000;
    /** 한 번에 이만큼 넘게 벌면 큰 당첨으로 크게 알린다. */
    public static final long BIG_WIN = 2000;

    private CasinoBank() {}

    /** 칩 count 개를 준다. 64개씩 나눠 가방에 넣고, 자리가 없으면 발밑에 떨어뜨린다. */
    public static void give(ServerPlayer p, Item chip, int count) {
        while (count > 0) {
            int n = Math.min(count, chip.getDefaultMaxStackSize());
            p.getInventory().placeItemBackInInventory(new ItemStack(chip, n), Prediction.SERVER_ONLY);
            count -= n;
        }
    }

    /** 금액만큼 칩을 큰 단위부터 나눠 준다. */
    public static void giveValue(ServerPlayer p, long value) {
        int[] counts = CasinoChips.breakdown(value);
        for (int t = CasinoChips.TIERS - 1; t >= 0; t--) if (counts[t] > 0) give(p, Casino.chip(t), counts[t]);
    }

    /** 주인에게 칩을 돌려준다: 접속 중이면 바로, 아니면 다음 접속 때. 쓰러져 있으면 되살아날 때 (쓰러진 몸의 가방에 넣으면 사라진다). */
    public static void credit(MinecraftServer server, UUID owner, String name, long value) {
        if (value <= 0) return;
        ServerPlayer p = server.getPlayerList().getPlayer(owner);
        if (p != null && p.isAlive()) {
            giveValue(p, value);
            return;
        }
        CasinoData data = CasinoData.get(server);
        CasinoData.Account a = data.account(owner);
        a.pending += value;
        if (!name.isEmpty()) a.name = name;
        data.touch();
    }

    public static void deliverPending(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        if (server == null) return;
        CasinoData data = CasinoData.get(server);
        CasinoData.Account a = data.account(p.getUUID());
        a.name = p.getGameProfile().name();
        if (a.pending <= 0 || !p.isAlive()) return;
        long v = a.pending;
        a.pending = 0;
        data.touch();
        giveValue(p, v);
        p.sendSystemMessage(Component.translatable("casino.newyearcountdown.pending", CasinoChips.format(v)).withStyle(ChatFormatting.GOLD));
    }

    /**
     * 가방의 칩으로 value 만큼 낸다 (짠의 비싼 술 등). 모자라면 아무것도 건드리지 않고 false.
     * 작은 칩부터 거두고, 큰 칩을 깨야 하면 거스름돈을 큰 단위부터 돌려준다.
     */
    public static boolean pay(ServerPlayer p, long value) {
        if (value <= 0) return true;
        if (chipValue(p) < value) return false;
        Inventory inv = p.getInventory();
        long left = value;
        for (int t = 0; t < CasinoChips.TIERS && left > 0; t++) {
            for (int i = 0; i < inv.getContainerSize() && left > 0; i++) {
                ItemStack s = inv.getItem(i);
                if (Casino.tierOf(s) != t) continue;
                long need = (left + CasinoChips.VALUES[t] - 1) / CasinoChips.VALUES[t];
                int take = (int) Math.min(s.getCount(), need);
                s.shrink(take);
                left -= (long) take * CasinoChips.VALUES[t];
            }
        }
        inv.setChanged();
        if (left < 0) giveValue(p, -left);
        MinecraftServer server = p.level().getServer();
        if (server != null) CasinoRescue.check(server, p.getUUID());
        return true;
    }

    /** 가방(손·갑옷 칸 포함)에 든 칩의 합계. */
    public static long chipValue(Player p) {
        Inventory inv = p.getInventory();
        long v = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            int t = Casino.tierOf(s);
            if (t >= 0) v += (long) CasinoChips.VALUES[t] * s.getCount();
        }
        return v;
    }

    /** 처음 한 번 받는 무료 칩을 아직 받지 않았는지. */
    public static boolean starterAvailable(MinecraftServer server, UUID id) {
        CasinoData.Account a = CasinoData.get(server).all().get(id);
        return a == null || !a.starter;
    }

    public static boolean starterAvailable(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        return server != null && starterAvailable(server, p.getUUID());
    }

    /** 무료 칩 STARTER 를 준다. 이미 받았으면 안내만 하고 false. */
    public static boolean claimStarter(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        if (server == null) return false;
        CasinoData data = CasinoData.get(server);
        CasinoData.Account a = data.account(p.getUUID());
        a.name = p.getGameProfile().name();
        if (a.starter) {
            p.sendSystemMessage(Component.translatable("casino.newyearcountdown.claim.used").withStyle(ChatFormatting.GRAY));
            return false;
        }
        a.starter = true;
        data.touch();
        giveValue(p, STARTER);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), Casino.CHIP, SoundSource.PLAYERS, 0.9f, 0.9f);
        p.sendSystemMessage(Component.translatable("casino.newyearcountdown.claim.starter", CasinoChips.format(STARTER)).withStyle(ChatFormatting.AQUA));
        return true;
    }

    /** 판 수를 늘리지 않고 받은 칩만 더한다 (복권: 살 때 베팅을, 정산 때 받은 칩을 따로 적는다). net 은 최고 당첨 비교용 순이익. */
    public static void recordReturn(MinecraftServer server, UUID id, String name, long returned, long net) {
        CasinoData data = CasinoData.get(server);
        CasinoData.Account a = data.account(id);
        if (!name.isEmpty()) a.name = name;
        a.returned += returned;
        a.biggest = Math.max(a.biggest, net);
        data.touch();
    }

    /** 이번 판 정산 기록. */
    public static void record(MinecraftServer server, UUID id, String name, long wagered, long returned) {
        CasinoData data = CasinoData.get(server);
        CasinoData.Account a = data.account(id);
        if (!name.isEmpty()) a.name = name;
        a.wagered += wagered;
        a.returned += returned;
        a.biggest = Math.max(a.biggest, returned - wagered);
        a.rounds++;
        data.touch();
        if (returned < wagered) CasinoRescue.check(server, id);
    }
}
