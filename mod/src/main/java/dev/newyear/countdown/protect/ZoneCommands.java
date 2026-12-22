package dev.newyear.countdown.protect;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.Arrays;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;

/**
 * /zone 명령어 (관리자):
 * list · info 이름 · create 처음 끝 이름 · resize 처음 끝 이름 · allow 갈래 true|false 이름 · remove 이름 · edit (내 편집 모드) · tool.
 * 이름을 맨 끝에 두어 한글도 따옴표 없이 쓴다 (따옴표 없는 낱말은 영문만 받는다).
 */
final class ZoneCommands {
    private ZoneCommands() {}

    private static final SuggestionProvider<CommandSourceStack> NAMES = (c, b) -> SharedSuggestionProvider.suggest(Zones.get(c.getSource().getServer()).all().stream().map(Zone::name), b);
    private static final SuggestionProvider<CommandSourceStack> FLAGS = (c, b) -> SharedSuggestionProvider.suggest(Arrays.stream(ZoneFlag.values()).map(ZoneFlag::key), b);

    static void register() {
        CommandRegistrationCallback.EVENT.register((d, ctx, selection) -> d.register(Commands.literal("zone").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("list").executes(ZoneCommands::list))
                .then(Commands.literal("tool").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    p.getInventory().placeItemBackInInventory(new net.minecraft.world.item.ItemStack(ZoneItems.TOOL), net.minecraft.util.Prediction.SERVER_ONLY);
                    return 1;
                }))
                .then(Commands.literal("edit").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    boolean on = !Zones.editing(p);
                    Zones.setEditing(p, on);
                    return say(c, on ? "edit_on" : "edit_off", ChatFormatting.AQUA);
                }))
                .then(Commands.literal("info").then(name().executes(c -> {
                    Zone z = zone(c);
                    if (z == null) return 0;
                    describe(c, z);
                    return 1;
                })))
                .then(Commands.literal("create").then(Commands.argument("from", BlockPosArgument.blockPos()).then(Commands.argument("to", BlockPosArgument.blockPos()).then(Commands.argument("name", StringArgumentType.greedyString()).executes(c -> {
                    String n = Zone.name(StringArgumentType.getString(c, "name"));
                    Zones all = Zones.get(c.getSource().getServer());
                    if (n.isEmpty() || all.find(n) != null || all.all().size() >= 64) return fail(c, n.isEmpty() ? "bad_name" : "exists", n);
                    all.put(c.getSource().getServer(), Zone.of(n, Zones.dim(c.getSource().getLevel()), BlockPosArgument.getBlockPos(c, "from"), BlockPosArgument.getBlockPos(c, "to")));
                    return say(c, "created", ChatFormatting.GREEN, n);
                })))))
                .then(Commands.literal("resize").then(Commands.argument("from", BlockPosArgument.blockPos()).then(Commands.argument("to", BlockPosArgument.blockPos()).then(name().executes(c -> {
                    Zone z = zone(c);
                    if (z == null) return 0;
                    Zones.get(c.getSource().getServer()).put(c.getSource().getServer(), z.resized(BlockPosArgument.getBlockPos(c, "from"), BlockPosArgument.getBlockPos(c, "to")));
                    return say(c, "changed", ChatFormatting.GREEN, z.name());
                })))))
                .then(Commands.literal("allow").then(Commands.argument("what", StringArgumentType.word()).suggests(FLAGS).then(Commands.argument("allowed", BoolArgumentType.bool()).then(name().executes(c -> {
                    Zone z = zone(c);
                    if (z == null) return 0;
                    ZoneFlag f = ZoneFlag.of(StringArgumentType.getString(c, "what"));
                    if (f == null) return fail(c, "bad_flag", StringArgumentType.getString(c, "what"));
                    boolean on = BoolArgumentType.getBool(c, "allowed");
                    Zones.get(c.getSource().getServer()).put(c.getSource().getServer(), z.with(f, on));
                    return say(c, on ? "allowed" : "blocked", ChatFormatting.GREEN, z.name(), Component.translatable("zone.newyearcountdown.flag." + f.key()));
                })))))
                .then(Commands.literal("remove").then(name().executes(c -> {
                    Zone z = zone(c);
                    if (z == null) return 0;
                    Zones.get(c.getSource().getServer()).remove(c.getSource().getServer(), z.name());
                    return say(c, "removed", ChatFormatting.YELLOW, z.name());
                })))));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> name() {
        return Commands.argument("name", StringArgumentType.greedyString()).suggests(NAMES);
    }

    private static Zone zone(CommandContext<CommandSourceStack> c) {
        String n = Zone.name(StringArgumentType.getString(c, "name"));
        Zone z = Zones.get(c.getSource().getServer()).find(n);
        if (z == null) fail(c, "missing", n);
        return z;
    }

    private static int say(CommandContext<CommandSourceStack> c, String key, ChatFormatting color, Object... args) {
        c.getSource().sendSuccess(() -> Component.translatable("zone.newyearcountdown." + key, args).withStyle(color), true);
        return 1;
    }

    private static int fail(CommandContext<CommandSourceStack> c, String key, Object... args) {
        c.getSource().sendFailure(Component.translatable("zone.newyearcountdown." + key, args));
        return 0;
    }

    private static int list(CommandContext<CommandSourceStack> c) {
        var all = Zones.get(c.getSource().getServer()).all();
        if (all.isEmpty()) return say(c, "none", ChatFormatting.GRAY) - 1;
        for (Zone z : all) describe(c, z);
        return all.size();
    }

    private static void describe(CommandContext<CommandSourceStack> c, Zone z) {
        BlockPos a = z.min(), b = z.max();
        MutableComponent m = Component.literal(z.name()).withStyle(ChatFormatting.GOLD).append(Component.literal("  " + z.dim().replace("minecraft:", "") + "  " + a.toShortString() + " ~ " + b.toShortString()).withStyle(ChatFormatting.GRAY));
        for (ZoneFlag f : ZoneFlag.values()) m.append(Component.literal("\n  ")).append(Component.translatable("zone.newyearcountdown.flag." + f.key()).withStyle(z.allows(f) ? ChatFormatting.GREEN : ChatFormatting.RED))
                .append(Component.literal(" (" + f.key() + ")").withStyle(ChatFormatting.DARK_GRAY));
        c.getSource().sendSuccess(() -> m, false);
    }
}
