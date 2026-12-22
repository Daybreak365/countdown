package dev.newyear.countdown.decor;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;

/**
 * /decorlights 명령어 (관리자). 그룹 이름을 맨 끝에 두어 한글도 따옴표 없이 쓴다.
 * <pre>
 *   list                                그룹 목록
 *   info 이름                           설정 보기
 *   set 설정 값 이름                    설정 바꾸기 (없는 그룹이면 만든다)
 *   add 처음 끝 순번 이름               상자 안의 조명을 그룹에
 *   clear 처음 끝                       상자 안의 조명을 그룹에서 뺀다
 *   delete 이름                         그룹 지우기
 *   rehearse 초 [이름]                  목표 그만큼 전부터 조명만 미리 보기 (이름이 없으면 모두)
 *   stop [이름]                         리허설 멈추고 되돌리기
 * </pre>
 */
final class LightCommands {
    private LightCommands() {}

    private static final SuggestionProvider<CommandSourceStack> NAMES = (c, b) -> SharedSuggestionProvider.suggest(DecorLights.get(c.getSource().getServer()).groups().keySet(), b);
    private static final SuggestionProvider<CommandSourceStack> KEYS = (c, b) -> SharedSuggestionProvider.suggest(LightGroup.KEYS, b);
    private static final SuggestionProvider<CommandSourceStack> VALUES = (c, b) -> SharedSuggestionProvider.suggest(switch (StringArgumentType.getString(c, "key")) {
        case "enabled", "sequence", "restore" -> List.of("true", "false");
        case "preset" -> LightGroup.PRESETS;
        case "color_a", "color_b" -> List.of("ffc247");
        case "normal" -> List.of("none", "ffd694");
        default -> List.of(LightGroup.of("").get(StringArgumentType.getString(c, "key")));
    }, b);

    static void register() {
        CommandRegistrationCallback.EVENT.register((d, ctx, selection) -> d.register(Commands.literal("decorlights").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("list").executes(LightCommands::list))
                .then(Commands.literal("info").then(name().executes(c -> {
                    LightGroup g = group(c);
                    if (g == null) return 0;
                    line(c, ChatFormatting.AQUA, Component.literal(g.name()));
                    for (String k : LightGroup.KEYS) line(c, ChatFormatting.GRAY, Component.translatable("lights.newyearcountdown.key." + k).append(" (" + k + ") = ").append(value(k, g.get(k))));
                    return 1;
                })))
                .then(Commands.literal("set").then(Commands.argument("key", StringArgumentType.word()).suggests(KEYS).then(Commands.argument("value", StringArgumentType.word()).suggests(VALUES).then(name().executes(c -> {
                    String n = LightGroup.name(StringArgumentType.getString(c, "name")), k = StringArgumentType.getString(c, "key"), v = StringArgumentType.getString(c, "value");
                    DecorLights all = DecorLights.get(c.getSource().getServer());
                    LightGroup g = all.groups().getOrDefault(n, LightGroup.of(n)).with(k, v);
                    if (n.isEmpty() || g == null || !all.put(g)) return fail(c, g == null ? "bad_value" : "bad_name", k + " " + v);
                    return say(c, "changed", ChatFormatting.GREEN, n, Component.translatable("lights.newyearcountdown.key." + k), value(k, g.get(k)));
                })))))
                .then(Commands.literal("add").then(Commands.argument("from", BlockPosArgument.blockPos()).then(Commands.argument("to", BlockPosArgument.blockPos()).then(Commands.argument("order", IntegerArgumentType.integer(0, 127)).then(name().executes(c -> {
                    String n = LightGroup.name(StringArgumentType.getString(c, "name"));
                    DecorLights all = DecorLights.get(c.getSource().getServer());
                    if (n.isEmpty() || !all.groups().containsKey(n) && !all.put(LightGroup.of(n))) return fail(c, "bad_name", n);
                    return box(c, n, IntegerArgumentType.getInteger(c, "order"));
                }))))))
                .then(Commands.literal("clear").then(Commands.argument("from", BlockPosArgument.blockPos()).then(Commands.argument("to", BlockPosArgument.blockPos()).executes(c -> box(c, "", 0)))))
                .then(Commands.literal("delete").then(name().executes(c -> {
                    LightGroup g = group(c);
                    if (g == null) return 0;
                    DecorLights.get(c.getSource().getServer()).delete(g.name());
                    return say(c, "deleted", ChatFormatting.YELLOW, g.name());
                })))
                .then(Commands.literal("rehearse").then(Commands.argument("seconds", IntegerArgumentType.integer(-3600, 3600)).executes(c -> rehearse(c, LightRehearsal.ALL)).then(name().executes(c -> {
                    LightGroup g = group(c);
                    return g == null ? 0 : rehearse(c, g.name());
                }))))
                .then(Commands.literal("stop").executes(c -> stop(c, "")).then(name().executes(c -> stop(c, LightGroup.name(StringArgumentType.getString(c, "name"))))))));
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> name() {
        return Commands.argument("name", StringArgumentType.greedyString()).suggests(NAMES);
    }

    private static LightGroup group(CommandContext<CommandSourceStack> c) {
        String n = LightGroup.name(StringArgumentType.getString(c, "name"));
        LightGroup g = DecorLights.get(c.getSource().getServer()).groups().get(n);
        if (g == null) fail(c, "no_group", n);
        return g;
    }

    private static int rehearse(CommandContext<CommandSourceStack> c, String group) {
        int s = IntegerArgumentType.getInteger(c, "seconds");
        DecorLights.rehearse(group, s);
        return say(c, "rehearse", ChatFormatting.GREEN, group.equals(LightRehearsal.ALL) ? Component.translatable("lights.newyearcountdown.all") : group, s);
    }

    private static int stop(CommandContext<CommandSourceStack> c, String group) {
        return DecorLights.stop(group) ? say(c, "stopped", ChatFormatting.YELLOW) : fail(c, "no_rehearsal");
    }

    /** 상자 안의 조명을 그룹에 넣거나(이름이 비면) 뺀다. */
    private static int box(CommandContext<CommandSourceStack> c, String group, int order) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        BlockPos a = BlockPosArgument.getLoadedBlockPos(c, "from"), b = BlockPosArgument.getLoadedBlockPos(c, "to");
        long size = (Math.abs(a.getX() - b.getX()) + 1L) * (Math.abs(a.getY() - b.getY()) + 1L) * (Math.abs(a.getZ() - b.getZ()) + 1L);
        if (size > 400_000) return fail(c, "too_big", size);
        ServerLevel l = c.getSource().getLevel();
        DecorLights all = DecorLights.get(c.getSource().getServer());
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(a, b)) if (l.isLoaded(p) && all.set(l, p.immutable(), group, order)) n++;
        return n == 0 ? fail(c, "no_lights") : say(c, group.isEmpty() ? "cleared" : "added", ChatFormatting.GREEN, n, group);
    }

    private static int list(CommandContext<CommandSourceStack> c) {
        DecorLights all = DecorLights.get(c.getSource().getServer());
        Map<String, int[]> n = all.counted(c.getSource().getServer());
        if (n.isEmpty()) return say(c, "none", ChatFormatting.GRAY);
        n.forEach((k, v) -> {
            LightGroup g = all.groups().get(k);
            MutableComponent t = Component.literal(k).append(" · ").append(g == null ? Component.translatable("lights.newyearcountdown.msg.unmade") : value("enabled", g.get("enabled")).append(" · ").append(value("preset", g.preset())))
                    .append(" · ").append(Component.translatable("lights.newyearcountdown.msg.count", v[0] + v[1]));
            if (DecorLights.rehearsal().active(k)) t.append(" · ").append(Component.translatable("lights.newyearcountdown.msg.running"));
            line(c, g != null && g.on() ? ChatFormatting.GREEN : ChatFormatting.GRAY, t);
        });
        return n.size();
    }

    static MutableComponent value(String key, String v) {
        String k = key.equals("preset") ? "lights.newyearcountdown.preset." + v : v.equals("true") || v.equals("false") || v.equals("none") ? "lights.newyearcountdown.value." + v : "";
        return k.isEmpty() ? Component.literal(v) : Component.translatableWithFallback(k, v);
    }

    private static void line(CommandContext<CommandSourceStack> c, ChatFormatting color, Component text) {
        c.getSource().sendSuccess(() -> Component.literal("▎").withStyle(ChatFormatting.GOLD).append(text.copy().withStyle(color)), false);
    }

    private static int say(CommandContext<CommandSourceStack> c, String key, ChatFormatting color, Object... args) {
        line(c, color, Component.translatable("lights.newyearcountdown.msg." + key, args));
        return 1;
    }

    private static int fail(CommandContext<CommandSourceStack> c, String key, Object... args) {
        c.getSource().sendFailure(Component.translatable("lights.newyearcountdown.msg." + key, args));
        return 0;
    }
}
