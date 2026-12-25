package dev.newyear.countdown.ai.ui;

import dev.newyear.countdown.NewYearCountdown;
import dev.newyear.countdown.ai.WishEngine;
import dev.newyear.countdown.ai.extension.NativeExtensions;
import dev.newyear.countdown.ai.script.ScriptRecord;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

import java.util.ArrayList;
import java.util.List;

/**
 * 운영자(첫눈 관리자)에게 보내는 승인 요청: 누르는 단추가 달린 채팅 두 줄 + 화면 알림 + 종소리.
 * 무엇이 기다리는지는 저장된 스크립트 상태에서 바로 읽으므로, 아무도 없을 때 온 요청도 다음에 접속하면 다시 뜬다.
 */
public final class ApprovalNotices {
    private ApprovalNotices() {}

    private static final String K = "wish.newyearcountdown.approval.";
    /** 접속했을 때 한꺼번에 보여 줄 요청 수. 나머지는 개수만 알린다. */
    private static final int ON_JOIN = 4;

    /** 접속한 관리자 모두에게 요청을 보낸다. 반환: 받은 관리자 수. */
    public static int request(WishEngine eng, ScriptRecord r) {
        NewYearCountdown.LOGGER.info("[WishAI] approval request {} ({}, {}): {}", r.id, r.name, r.ownerName, r.stateReason);
        int sent = 0;
        for (ServerPlayer p : admins(eng)) {
            send(eng, p, r);
            alert(eng, p, title(r));
            sent++;
        }
        return sent;
    }

    /** 원시 확장: 시험할 수 있거나 승인할 수 있게 되었을 때만 단추를 보낸다 (그 밖의 상태는 글로만). */
    public static void extension(WishEngine eng, NativeExtensions.Draft d) {
        for (ServerPlayer p : admins(eng)) {
            if (sendExtension(eng, p, d)) alert(eng, p, d.name);
        }
    }

    /** 관리자가 접속했을 때: 기다리는 요청을 다시 보여 준다. */
    public static void onJoin(WishEngine eng, ServerPlayer p) {
        if (!WishEngine.isAdmin(p)) return;
        List<ScriptRecord> waiting = pending(eng.state().scripts.values());
        int shown = 0;
        for (ScriptRecord r : waiting) {
            if (shown++ == ON_JOIN) break;
            send(eng, p, r);
        }
        if (waiting.size() > ON_JOIN) p.sendSystemMessage(text("more", " 그 밖에 %s건이 더 기다립니다 (ESC → 관리자 도구 → 스크립트 → 승인 대기)",
                waiting.size() - ON_JOIN).withStyle(ChatFormatting.GRAY));
        int extensions = 0;
        for (NativeExtensions.Draft d : eng.state().extensions.values()) if (sendExtension(eng, p, d)) extensions++;
        if (!waiting.isEmpty() || extensions > 0) alert(eng, p, waiting.isEmpty() ? "" : title(waiting.getFirst()));
    }

    /** 승인을 기다리는 스크립트, 오래된 것부터. */
    static List<ScriptRecord> pending(java.util.Collection<ScriptRecord> scripts) {
        List<ScriptRecord> out = new ArrayList<>();
        for (ScriptRecord r : scripts) if (r.state == ScriptRecord.State.PENDING_APPROVAL) out.add(r);
        out.sort(java.util.Comparator.comparingLong(r -> r.created));
        return out;
    }

    private static List<ServerPlayer> admins(WishEngine eng) {
        return eng.server().getPlayerList().getPlayers().stream().filter(WishEngine::isAdmin).toList();
    }

    private static void send(WishEngine eng, ServerPlayer p, ScriptRecord r) {
        p.sendSystemMessage(head(r));
        p.sendSystemMessage(buttons(r));
    }

    static MutableComponent head(ScriptRecord r) {
        return text("request", "승인 요청 — %s님의 소원 '%s'", r.ownerName == null ? "?" : r.ownerName, title(r)).withStyle(ChatFormatting.YELLOW);
    }

    /** 빈칸으로 시작하는 줄은 윗줄에 딸린 줄로 그려진다 (SystemChat). */
    static MutableComponent buttons(ScriptRecord r) {
        MutableComponent line = Component.empty();
        if (!r.preview.isEmpty()) line.append(button("preview", "미리보기", ChatFormatting.AQUA, "/wishai script " + r.id + " preview",
                text("preview.tip", "바뀔 블록 %s칸을 2분 동안 보여 줍니다", r.preview.size()))).append(" ");
        line.append(button("yes", "승인", ChatFormatting.GREEN, "/wishai approve " + r.id, Component.literal(r.id))).append(" ");
        line.append(button("no", "거절", ChatFormatting.RED, "/wishai deny " + r.id, Component.literal(r.id)));
        if (r.stateReason != null && !r.stateReason.isBlank()) {
            line.append(Component.literal("  ").append(reason(r.stateReason)).withStyle(s -> s.withColor(ChatFormatting.GRAY)
                    .withHoverEvent(new HoverEvent.ShowText(Component.literal(r.stateReason)))));
        }
        return line(line);
    }

    /** 번역 키가 있는 줄이라야 윗줄과 같은 종류(색 막대)로 그려진다. */
    private static MutableComponent line(Component content) {
        return text("line", "  %s", content);
    }

    private static final java.util.regex.Pattern BLOCKS = java.util.regex.Pattern.compile("changes (\\d+) blocks.*");

    /** 검증기가 적은 이유(영어)를 짧게. 모르는 이유는 그대로 보여 준다. 전체 글은 마우스를 올리면 나온다. */
    static Component reason(String raw) {
        var m = BLOCKS.matcher(raw);
        if (m.matches()) return text("blocks", "블록 %s칸을 바꿉니다", String.format("%,d", Long.parseLong(m.group(1))));
        return Component.literal(raw.length() > 90 ? raw.substring(0, 90) + "…" : raw);
    }

    private static boolean sendExtension(WishEngine eng, ServerPlayer p, NativeExtensions.Draft d) {
        if (!eng.extensions().testable()) return false;
        boolean compiled = "COMPILED".equals(d.status), tested = "TESTED".equals(d.status);
        if (!compiled && !tested) return false;
        p.sendSystemMessage(text(tested ? "ext.tested" : "ext.compiled",
                tested ? "승인 요청 — 시험을 통과한 확장 '%s'" : "승인 요청 — 확장 '%s' 을(를) 먼저 시험해 주세요", d.name).withStyle(ChatFormatting.YELLOW));
        p.sendSystemMessage(line(tested
                ? button("yes", "승인", ChatFormatting.GREEN, "/wishai extension " + d.id + " approve " + d.hash, Component.literal(d.id))
                : button("test", "시험 실행", ChatFormatting.AQUA, "/wishai extension " + d.id + " test", Component.literal(d.id))));
        return true;
    }

    private static MutableComponent button(String key, String label, ChatFormatting color, String command, Component tip) {
        return Component.literal("[").append(text(key, label)).append("]").withStyle(s -> s.withColor(color).withBold(true)
                .withClickEvent(new ClickEvent.RunCommand(command)).withHoverEvent(new HoverEvent.ShowText(tip)));
    }

    private static MutableComponent text(String key, String ko, Object... args) {
        return Component.translatableWithFallback(K + key, ko, args);
    }

    private static String title(ScriptRecord r) {
        return r.abilityLabel == null || r.abilityLabel.isEmpty() ? r.name : r.abilityLabel;
    }

    private static void alert(WishEngine eng, ServerPlayer p, String what) {
        eng.ui().notify(p, "승인 요청", (what.isEmpty() ? "" : "'" + what + "' · ") + "채팅창의 단추로 승인하거나 거절하세요.", "warning", 10);
        p.level().playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 0.7f, 1.2f);
    }
}
