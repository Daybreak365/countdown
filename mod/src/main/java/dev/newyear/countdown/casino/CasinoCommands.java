package dev.newyear.countdown.casino;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.util.Collection;
import java.util.List;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * /casino 명령어: 내 칩·기록 보기, 순위표, 처음 한 번 무료 칩 받기(칩 교환소의 무료 칩 버튼과 같다).
 * /casino lottery: 복권 회차·상금표 보기.
 * 관리자: /casino give <플레이어> <금액> (가상의 칩을 준다).
 */
public final class CasinoCommands {
    private CasinoCommands() {}

    public static void register() {
        CommandRegistrationCallback.EVENT.register((d, ctx, selection) -> d.register(Commands.literal("casino")
                .executes(CasinoCommands::status)
                .then(Commands.literal("claim").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayer();
                    if (p == null) return 0;
                    CasinoBank.claimStarter(p);
                    return 1;
                }))
                .then(Commands.literal("top").executes(CasinoCommands::top))
                .then(Commands.literal("lottery")
                        .executes(c -> {
                            ServerPlayer p = c.getSource().getPlayer();
                            if (p == null) return 0;
                            Lottery.info(p);
                            return 1;
                        }))
                .then(Commands.literal("give").requires(Commands.hasPermission(Commands.LEVEL_ADMINS))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("amount", IntegerArgumentType.integer(1, 1_000_000))
                                        .executes(CasinoCommands::give))))));
    }

    private static int status(CommandContext<CommandSourceStack> c) {
        ServerPlayer p = c.getSource().getPlayer();
        if (p == null) return 0;
        CasinoData.Account a = CasinoData.get(c.getSource().getServer()).account(p.getUUID());
        long held = CasinoBank.chipValue(p);
        boolean claim = CasinoBank.starterAvailable(c.getSource().getServer(), p.getUUID());
        c.getSource().sendSuccess(() -> Component.translatable("casino.newyearcountdown.status", CasinoChips.format(held), a.rounds,
                CasinoChips.format(a.wagered), signed(a.net()), CasinoChips.format(a.biggest)).withStyle(ChatFormatting.GOLD), false);
        if (a.pouchValue() > 0) c.getSource().sendSuccess(() -> Component.translatable("casino.newyearcountdown.status.pouch", CasinoChips.format(a.pouchValue())).withStyle(ChatFormatting.GRAY), false);
        c.getSource().sendSuccess(() -> Component.translatable(claim ? "casino.newyearcountdown.status.claim" : "casino.newyearcountdown.status.claimed")
                .withStyle(ChatFormatting.GRAY), false);
        return 1;
    }

    private static int top(CommandContext<CommandSourceStack> c) {
        // 순위 전광판과 같은 집계
        List<CasinoRanking.Row> list = CasinoRanking.top(c.getSource().getServer(), CasinoRanking.Mode.NET_PROFIT);
        c.getSource().sendSuccess(() -> Component.translatable("casino.newyearcountdown.top").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), false);
        if (list.isEmpty()) {
            c.getSource().sendSuccess(() -> Component.translatable("casino.newyearcountdown.top.empty").withStyle(ChatFormatting.GRAY), false);
            return 1;
        }
        for (int i = 0; i < Math.min(10, list.size()); i++) {
            CasinoData.Account a = CasinoData.get(c.getSource().getServer()).account(list.get(i).id());
            int rank = i + 1;
            c.getSource().sendSuccess(() -> Component.translatable("casino.newyearcountdown.top.line", rank, a.name.isEmpty() ? "?" : a.name,
                    signed(a.net()), a.rounds, CasinoChips.format(a.biggest)), false);
        }
        return 1;
    }

    private static int give(CommandContext<CommandSourceStack> c) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        Collection<ServerPlayer> targets = EntityArgument.getPlayers(c, "targets");
        int amount = IntegerArgumentType.getInteger(c, "amount");
        for (ServerPlayer p : targets) {
            CasinoBank.giveValue(p, amount);
            p.sendSystemMessage(Component.translatable("casino.newyearcountdown.given", CasinoChips.format(amount)).withStyle(ChatFormatting.AQUA));
        }
        c.getSource().sendSuccess(() -> Component.translatable("casino.newyearcountdown.give.done", targets.size(), CasinoChips.format(amount)), true);
        return targets.size();
    }

    private static String signed(long v) {
        return (v > 0 ? "+" : v < 0 ? "-" : "") + CasinoChips.format(Math.abs(v));
    }
}
