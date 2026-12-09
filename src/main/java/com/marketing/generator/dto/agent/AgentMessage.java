package com.marketing.generator.dto.agent;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

/**
 * AI Agent 消息统一结构（5 种消息类型）。
 *
 * <p>架构借鉴 AiToEarn Agent 工作流消息协议：</p>
 * <ul>
 *   <li>{@code text}     — 普通文本</li>
 *   <li>{@code step}     — 步骤展示（含 steps 数组）</li>
 *   <li>{@code action}   — 可执行操作（含 actions 数组）</li>
 *   <li>{@code error}    — 错误信息</li>
 *   <li>{@code progress} — 进度更新（含 current/total/percent）</li>
 * </ul>
 */
@Data
@Schema(description = "AI Agent消息")
public class AgentMessage {

    @Schema(description = "消息类型: text/step/action/error/progress")
    private String type;

    @Schema(description = "消息内容(文本/错误信息/步骤说明)")
    private String content;

    @Schema(description = "步骤列表(type=step时使用)")
    private List<Step> steps;

    @Schema(description = "可执行操作列表(type=action时使用)")
    private List<Action> actions;

    @Schema(description = "进度信息(type=progress时使用)")
    private Progress progress;

    @Schema(description = "消息时间戳(毫秒)")
    private Long timestamp;

    public AgentMessage() {
        this.timestamp = System.currentTimeMillis();
    }

    /* ---------- 静态工厂方法 ---------- */

    public static AgentMessage text(String content) {
        AgentMessage m = new AgentMessage();
        m.setType("text");
        m.setContent(content);
        return m;
    }

    public static AgentMessage error(String content) {
        AgentMessage m = new AgentMessage();
        m.setType("error");
        m.setContent(content);
        return m;
    }

    public static AgentMessage step(String content, List<Step> steps) {
        AgentMessage m = new AgentMessage();
        m.setType("step");
        m.setContent(content);
        m.setSteps(steps);
        return m;
    }

    public static AgentMessage action(String content, List<Action> actions) {
        AgentMessage m = new AgentMessage();
        m.setType("action");
        m.setContent(content);
        m.setActions(actions);
        return m;
    }

    public static AgentMessage progress(String content, int current, int total) {
        return progress(content, current, total, null);
    }

    public static AgentMessage progress(String content, int current, int total, String phase) {
        AgentMessage m = new AgentMessage();
        m.setType("progress");
        m.setContent(content);
        Progress p = new Progress();
        p.setCurrent(current);
        p.setTotal(total);
        p.setPercent(total <= 0 ? 0 : (int) Math.round(current * 100.0 / total));
        p.setPhase(phase);
        m.setProgress(p);
        return m;
    }

    /**
     * 步骤项。
     */
    @Data
    @Schema(description = "工作流步骤")
    public static class Step {

        @Schema(description = "步骤标题")
        private String title;

        @Schema(description = "步骤描述")
        private String desc;

        @Schema(description = "步骤序号(从1开始)")
        private Integer stepIndex;

        public Step() {
        }

        public Step(String title, String desc, Integer stepIndex) {
            this.title = title;
            this.desc = desc;
            this.stepIndex = stepIndex;
        }
    }

    /**
     * 可执行操作项。
     */
    @Data
    @Schema(description = "可执行操作")
    public static class Action {

        @Schema(description = "操作ID")
        private String id;

        @Schema(description = "操作标签")
        private String label;

        @Schema(description = "按钮类型: primary/default/success")
        private String type;

        public Action() {
        }

        public Action(String id, String label, String type) {
            this.id = id;
            this.label = label;
            this.type = type;
        }
    }

    /**
     * 进度信息。
     */
    @Data
    @Schema(description = "进度信息")
    public static class Progress {

        @Schema(description = "当前进度")
        private Integer current;

        @Schema(description = "总进度")
        private Integer total;

        @Schema(description = "百分比(0-100)")
        private Integer percent;

        @Schema(description = "进度阶段标识(同阶段的进度消息前端会合并更新)")
        private String phase;
    }
}
