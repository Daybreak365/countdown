package dev.newyear.countdown.casino;

import dev.newyear.countdown.CountdownConfig;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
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
 * 칩 받침에서 받는 처음 칩(STARTER)과 하루 칩(DAILY, 서버 시간대의 날짜가 바뀌면 다시 받을 수 있음).
 */
public final class CasinoBank {
    public static final long STARTER = 1000, DAILY = 500;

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

    /** 주인에게 칩을 돌려준다: 접속 중이면 바로, 아니면 다음 접속 때. */
    public static void credit(MinecraftServer server, UUID owner, String name, long value) {
        if (value <= 0) return;
        ServerPlayer p = server.getPlayerList().getPlayer(owner);
        if (p != null) {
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
        if (a.pending <= 0) return;
        long v = a.pending;
        a.pending = 0;
        data.touch();
        giveValue(p, v);
        p.sendSystemMessage(Component.translatable("casino.newyearcountdown.pending", CasinoChips.format(v)).withStyle(ChatFormatting.GOLD));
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

    private static ZoneId zone() {
        return CountdownConfig.get().zoneId();
    }

    /** 칩 받침: 처음이면 STARTER, 아니면 오늘 아직 안 받았을 때 DAILY. */
    public static void claim(ServerPlayer p) {
        MinecraftServer server = p.level().getServer();
        if (server == null) return;
        CasinoData data = CasinoData.get(server);
        CasinoData.Account a = data.account(p.getUUID());
        a.name = p.getGameProfile().name();
        long today = LocalDate.now(zone()).toEpochDay();
        long amount;
        String key;
        if (!a.starter) {
            a.starter = true;
            a.lastDaily = today;
            amount = STARTER;
            key = "casino.newyearcountdown.claim.starter";
        } else if (a.lastDaily < today) {
            a.lastDaily = today;
            amount = DAILY;
            key = "casino.newyearcountdown.claim.daily";
        } else {
            ZonedDateTime now = ZonedDateTime.now(zone());
            ZonedDateTime next = now.toLocalDate().plusDays(1).atTime(LocalTime.MIDNIGHT).atZone(zone());
            long min = Math.max(1, java.time.Duration.between(now, next).toMinutes());
            p.sendOverlayMessage(Component.translatable("casino.newyearcountdown.claim.wait", min / 60, min % 60));
            return;
        }
        data.touch();
        giveValue(p, amount);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), Casino.CHIP, SoundSource.PLAYERS, 0.9f, 0.9f);
        p.sendSystemMessage(Component.translatable(key, CasinoChips.format(amount)).withStyle(ChatFormatting.AQUA));
    }

    /** 오늘 칩을 받을 수 있는지 (처음이거나 날짜가 바뀌었을 때). */
    public static boolean canClaim(MinecraftServer server, UUID id) {
        CasinoData.Account a = CasinoData.get(server).account(id);
        return !a.starter || a.lastDaily < LocalDate.now(zone()).toEpochDay();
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
    }
}
