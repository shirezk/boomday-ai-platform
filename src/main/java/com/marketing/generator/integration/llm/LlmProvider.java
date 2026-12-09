package com.marketing.generator.integration.llm;

import com.marketing.generator.entity.SysLlmModel;

import java.util.List;
import java.util.function.Consumer;

/**
 * LLM 厂商适配器。新增厂商只需实现该接口并注册为 Spring Bean，无需修改调度 switch。
 */
public interface LlmProvider {

    /**
     * 对应 sys_llm_model.provider 的值。
     */
    String provider();

    /**
     * 同步对话调用。
     */
    String chat(SysLlmModel model, String systemPrompt, String userPrompt);

    /**
     * 带 token 用量的同步调用。默认委托 {@link #chat} 且用量为 0，
     * 具体厂商可覆盖以解析响应中的 usage 字段，供网关成本计量。
     */
    default LlmResult chatWithUsage(SysLlmModel model, String systemPrompt, String userPrompt) {
        return LlmResult.ofContent(chat(model, systemPrompt, userPrompt));
    }

    /**
     * 轻量探活调用：仅用于模型健康检查，默认复用 {@link #chatWithUsage}。
     * 支持思考模式的厂商应覆盖此方法关闭思考，避免探活产生大量 token 消耗。
     */
    default LlmResult probe(SysLlmModel model) {
        return chatWithUsage(model, "ping", "test");
    }

    /**
     * 流式调用（消息模式，保留多轮上下文），逐段回调 {@code onDelta}。
     * 默认退化为同步一次性输出整段内容；具体厂商可覆盖为真实 SSE 流式。
     * 返回 token 用量（若厂商支持）。
     */
    default LlmResult streamChat(SysLlmModel model, List<LlmMessage> messages, Consumer<String> onDelta) {
        String system = null;
        StringBuilder user = new StringBuilder();
        if (messages != null) {
            for (LlmMessage m : messages) {
                if ("system".equals(m.role())) {
                    system = m.content();
                } else if ("user".equals(m.role())) {
                    if (user.length() > 0) {
                        user.append('\n');
                    }
                    user.append(m.content());
                }
            }
        }
        LlmResult result = chatWithUsage(model, system, user.toString());
        if (result.content() != null && !result.content().isEmpty() && onDelta != null) {
            onDelta.accept(result.content());
        }
        return result;
    }
}
