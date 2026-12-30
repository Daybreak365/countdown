package dev.newyear.countdown.ai.wish;

import java.util.ArrayList;
import java.util.List;

/**
 * 소원 하나의 생명주기 기록. 소원의 상태와 그 소원이 만든 스크립트의 상태는 따로 관리한다
 * (소원은 완료되어도 영구 능력 스크립트는 계속 돌 수 있다).
 */
public final class Wish {
    public enum State {
        CREATED, ANALYZING, NEGOTIATING, AWAITING_ACCEPTANCE, AWAITING_APPROVAL, PREPARING, VALIDATING, ACTIVE,
        COMPLETED, FAILED, REJECTED, CANCELLED,
        /** 이루어 준 것 없이 대화로 끝남 (예전에는 이것도 COMPLETED 로 적혔다). */
        CLOSED,
        /** 맡긴 칩이나 횟수 한도에 걸려 일하는 도중에 멈춤. 같은 대화에서 이어 간다. */
        PAUSED;

        public boolean terminal() {
            return this == COMPLETED || this == FAILED || this == REJECTED || this == CANCELLED || this == CLOSED;
        }

        /** 플레이어 대화가 아직 열려 있는 상태. */
        public boolean conversational() {
            return this == CREATED || this == ANALYZING || this == NEGOTIATING
                    || this == AWAITING_ACCEPTANCE || this == PREPARING || this == PAUSED;
        }
    }

    public record Line(String role, String text, long time) {}

    public static final class Contract {
        public String id;
        public String terms = "";
        public String reward = "";
        public String penalty = "";
        public int timeLimitSeconds;
        public boolean accepted;
        public boolean declined;
        public long proposedAt;
        public int revision;
        public String buildPlanId;
        public int buildPlanRevision;
    }

    public static final class Transition {
        public State from, to;
        public String reason;
        public long time;

        public Transition() {}

        public Transition(State from, State to, String reason, long time) {
            this.from = from;
            this.to = to;
            this.reason = reason;
            this.time = time;
        }
    }

    public String id;
    public String player;
    public String playerName;
    public String text = "";
    /** chat / command / autonomous / script (lantern 은 예전 저장 데이터에만 있다) */
    public String origin = "chat";
    public State state = State.CREATED;
    public long created;
    public long updated;
    public List<Line> conversation = new ArrayList<>();
    /** 오래된 대화 요약 (최근 대화만 원문으로 보낸다). */
    public String conversationSummary = "";
    public String summary = "";
    /** 이 소원이 실제로 이루어 낸 일의 수 (켜진 스크립트, 고친 능력, 멈춘 능력). 0 이면 완료가 될 수 없다. */
    public int results;
    public String outcome = "";
    public List<String> scriptIds = new ArrayList<>();
    public List<String> questIds = new ArrayList<>();
    public List<String> memoryIds = new ArrayList<>();
    public List<String> statusIds = new ArrayList<>();
    /** 다른 플레이어 동의 (uuid). */
    public List<String> consents = new ArrayList<>();
    public Contract contract;
    public dev.newyear.countdown.ai.script.BuildPlan buildPlan;
    /** Last successful preview delivery and latest attempt, including fixed world bounds. */
    @com.google.gson.annotations.JsonAdapter(dev.newyear.countdown.ai.NullableJson.class)
    public com.google.gson.JsonObject lastBuildPreview;
    @com.google.gson.annotations.JsonAdapter(dev.newyear.countdown.ai.NullableJson.class)
    public com.google.gson.JsonObject lastBuildPreviewAttempt;
    public List<Transition> history = new ArrayList<>();
    /** 도중에 끊긴 대답이 이미 한 일 (agent.PausedWork). 이어서 한 대답이 끝까지 가면 비운다. */
    public String pausedWork = "";
    public int turns;
    public int failures;
    /** AI 응답 대기 중 (재접속 시 표시용). */
    public transient boolean thinking;

    /** 도중에 끊긴 대답을 이어 가야 하는지. */
    public boolean hasPausedWork() {
        return pausedWork != null && !pausedWork.isEmpty();
    }

    public void addLine(String role, String text, long now) {
        conversation.add(new Line(role, text, now));
        updated = now;
    }
}
