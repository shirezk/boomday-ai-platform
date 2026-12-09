# Production AI Workflow: Multi-Platform Content Generation with Human-in-the-Loop Agents

This document answers the five questions Maxify asked about representative production AI work. It describes the system that runs at <https://www.boomday.top>, what I personally built, how it behaves in production, what failed, and what is still missing.

---

## 1. Business problem and my role

### The problem

Small marketing teams and independent creators need the same piece of content in six different shapes: a Xiaohongshu note, a Douyin script, a Bilibili script, a WeChat article, a Weibo post and a Zhihu answer. Each channel has different tone, length, structure and hashtag conventions. Producing all six by hand takes hours; using six single-purpose AI tools produces inconsistent messaging and no shared context.

The second problem is operational: AI generation is expensive, slow, and unreliable. A product that just calls a model has no answer for "who is allowed to use this", "what does one generation cost", "what happens when the provider is down", or "how do we stop a bad output before it reaches a customer".

### What I built

I designed and built the product end to end as an independent developer:

- **Product and data model**: 4-tier membership, feature permissions, points ledger, task lifecycle, workflow definitions.
- **Backend**: Spring Boot API, 124 Flyway migrations, 103 REST controllers, async task center, scheduler jobs.
- **AI layer**: provider adapters, model registry, routing with circuit breaker and fallback, RAG retrieval, agent workflow engine, prompt versioning.
- **Frontend**: Vue 3 user app and admin console.
- **Operations**: Docker Compose, Nginx, HTTPS, deployment and incident handling.

The parts most relevant to an AI engineering role are in:

| Concern | Code |
| --- | --- |
| Model registry and routing | `src/main/java/com/marketing/generator/service/LlmDispatchService.java` |
| Circuit breaker | `src/main/java/com/marketing/generator/service/LlmCircuitBreaker.java` |
| Health checks | `src/main/java/com/marketing/generator/scheduler/ModelHealthScheduler.java` |
| Agent workflow / checkpoints | `src/main/java/com/marketing/generator/workflow/WorkflowEngine.java` |
| RAG assistant | `src/main/java/com/marketing/generator/service/impl/ChatbotServiceImpl.java` |
| Channel processors | `src/main/java/com/marketing/generator/engine/processor/` |
| Task recovery | `src/main/java/com/marketing/generator/scheduler/` |

---

## 2. How the system runs in production

### Topology

```mermaid
flowchart LR
    B[Browser] --> N[Nginx :443]
    N -->|static| SPA[Vue SPA]
    N -->|/api, /files| APP[Spring Boot :8080]
    APP --> DB[(MySQL)]
    APP --> REDIS[(Redis)]
    APP --> QD[(Qdrant)]
    APP --> LLM[DeepSeek / MiniMax / MiMo]
    APP --> MEDIA[Image / video / TTS / ASR]
    APP --> PUB[AiToEarn]
    SCH[Schedulers] --> DB
```

Nginx terminates TLS, serves the hashed frontend bundle with immutable caching, and proxies `/api` and `/files`. The backend is a single Spring Boot process; MySQL is the source of truth, Redis handles short-lived state, Qdrant stores RAG embeddings.

### How a generation actually flows

```mermaid
sequenceDiagram
    participant U as User
    participant API as API
    participant DB as MySQL
    participant W as Worker
    participant L as LLM router
    participant P as Provider
    U->>API: brief + platform
    API->>DB: insert task (queued) + reserve points
    API-->>U: taskId
    W->>DB: claim task
    W->>DB: load prompt, model config, RAG context
    W->>L: dispatch(request)
    L->>P: primary model
    alt primary fails
        L->>P: fallback model
    end
    P-->>L: content
    L-->>W: result + token usage
    W->>DB: task success + result + cost
    U->>API: SSE / poll
    API-->>U: streamed progress and final content
```

Three decisions make this workable:

1. **The task row is the state machine.** SSE is only a transport. If the user closes the tab, the worker keeps going and the result is available on return.
2. **Model choice is data, not code.** Each model row carries provider, priority, weight, timeout, fallback target and rate card. Swapping a model or changing priority does not require a deploy.
3. **Prompts are versioned.** Prompt templates are stored and versioned, so a quality change can be rolled back independently of application code.

### How models, tools, data and external systems collaborate

| Component | Role |
| --- | --- |
| LLM providers | Copywriting, analysis, extraction, code, translation |
| Embedding model | Encodes knowledge-base chunks for Qdrant |
| Image / video providers | Generate marketing visuals and short video clips |
| TTS / ASR | Voice-over generation and meeting transcription |
| Qdrant | Top-k retrieval over uploaded documents and case library |
| MySQL | Users, permissions, tasks, points, prompts, model registry |
| Redis | Rate limits, short-lived caches, distributed locks |
| AiToEarn | Publishes finished content to external platforms |
| SMTP | Verification codes and notifications |

---

## 3. Quality, permissions, monitoring and failure handling

### Quality

- **Channel-specific prompts**: six processors encode tone, structure, length and hashtag rules per platform instead of one generic prompt.
- **Grounding**: RAG retrieval injects the most relevant case-library segments; answers can cite the source chunks.
- **Structured outputs**: task results are parsed and validated before being stored; malformed provider output becomes a task error, not a broken page.
- **Human review**: the agent workflow pauses at checkpoints; content moderation endpoints catch policy violations before publishing.
- **Prompt versioning and experiments**: prompts have versions and experiment records, so changes are attributable.

### Permissions

- JWT authentication for users; separate admin authentication and RBAC.
- Feature permissions resolved from membership tier plus explicit grants; navigation and API checks read the same permission source.
- Provider API keys are AES-encrypted at rest; admin APIs never return plaintext keys.
- Production profile disables Swagger and detailed actuator endpoints.

### Monitoring

- Actuator + Prometheus metrics, including model-level call counts and failures.
- Log pattern includes `traceId`, `taskId` and `flowId`; one user-visible task can be traced through routing to the provider call.
- Admin views for task status, failure reasons, refunds and model health.
- Scheduler re-queues tasks that were stuck by a restart.

### Failure handling

| Failure | Handling |
| --- | --- |
| Provider 5xx / timeout | Retry, then fallback model; circuit opens after 3 failures for 60s |
| Provider misconfigured | Health scheduler marks it unhealthy; routing prefers backup |
| Long generation | Async task + polling/SSE; HTTP thread is released |
| User closes page | Task continues; result is recoverable |
| Task fails or is cancelled | Points refunded, reason persisted |
| Checkpoint never answered | 300s timeout → per-step default action |
| Process restart | Recovery scheduler re-queues unfinished tasks |

---

## 4. A real failure that became a permanent guardrail

**The failure:** in the first version of the agent workflow, the user's choice at a checkpoint (`confirm` or `skip`) did not reliably affect the following step, and the progress bar could stay stuck after a decision. The root cause was that the checkpoint wait was treated as an in-memory detail rather than as persisted run state: if the completion signal arrived before the waiter was registered, or the page reconnected, the run could sit in a waiting state with no one to resume it.

**The fix, and the guardrail it became:**

1. Persist `waiting_confirm` on the run and the step **before** waiting, so the state is observable and recoverable.
2. Key the `CompletableFuture` by `runId` in an explicit checkpoint map, and complete it from the decision endpoint.
3. Publish an `action_required` SSE event containing the step, allowed actions, default action and `expiresInSeconds = 300`.
4. On timeout, execute the step's configured default action instead of hanging forever.
5. In a `finally` block, always move the run back to `running` and remove the checkpoint entry.
6. Treat `cancelled` and `partial_success` as first-class terminal states rather than generic errors.

The code is in `WorkflowEngine.waitCheckpoint` (`workflow/WorkflowEngine.java`). The important part is not the timeout number — it is the principle: **any human-in-the-loop step is a persisted state with an expiry and a default, never an in-memory wait.**

A second example: an early ASR integration assumed the transcription endpoint existed on the same provider as the chat model. It returned 404 in production. The fix was to verify the provider contract separately, introduce an ASR provider abstraction, and add a health/configuration check. Lesson: **do not infer one API surface from another; verify each external contract explicitly.**

---

## 5. Measurable results and what is still missing

### What is verifiable in this repository

| Metric | Value |
| --- | --- |
| Supported content channels | 6 |
| LLM providers behind one router | 3 adapters (DeepSeek, MiniMax, Xiaomi MiMo), extensible via DB |
| Voice modes | 3 (preset / designed / cloned) |
| Agent workflow | 7 steps, 4 checkpoint actions, 300s timeout |
| Database migrations | 124 |
| REST controllers | 103 |
| Automated checks | GitHub Actions: backend tests with Testcontainers, both frontends build |

### What is instrumented at runtime

- Task success / failure / cancellation counts and failure reasons.
- Points reserved, settled and refunded per task.
- Token usage and rate-card cost per model call.
- Model health status and circuit-open skips.

These make it possible to answer "what does one successful generation cost" and "which model is failing", which is the foundation of any ROI conversation.

### What I have not proven yet

I do not publish a business conversion or retention number, because this is an independent product and those figures are not part of the public repo. What is missing, and what I would build next:

1. **A golden evaluation set** per channel, with automated scoring for structure, factuality and brand voice — today quality is enforced by prompts, grounding and human review, not by a regression suite.
2. **LLM-as-judge regression runs** on prompt changes, with a fixed sample and a diff report.
3. **End-to-end tracing** from user task to provider request, with cost and latency per span.
4. **PII redaction and retention policy** for uploaded documents.
5. **Cost anomaly alerts** when a model or tenant exceeds its budget.

If the team needs someone to turn a working AI workflow into a measured, monitored, cost-controlled production system, this is exactly the gap I want to work on next.

---

## 中文摘要

这份文档对应 Maxify 邮件里的五个问题：

1. **业务问题与我的角色**：把一份营销主题变成 6 个平台的差异化内容，并解决 AI 生成的权限、成本、可靠性问题。产品、后端、前端、部署均由我独立完成。
2. **生产运行方式**：Nginx + Spring Boot + MySQL/Redis/Qdrant；长任务先落任务表再异步执行，SSE 只负责推送；模型配置在数据库，支持路由、熔断、备用模型和健康检查。
3. **质量、权限、监控、失败处理**：6 套平台提示词、RAG 检索增强、结构化输出校验、人工确认点、内容审核；JWT + 会员档位 + 功能权限；Prometheus + traceId/taskId 日志；失败重试、降级、退积分、任务恢复。
4. **一次真实失败**：Agent 确认点最初没有持久化等待状态，用户选择可能不影响后续步骤、进度条卡住。修复后把确认点做成「持久化状态 + runId 级 Future + 300 秒超时 + 默认动作」，并补上取消/部分成功状态。
5. **可衡量结果与缺口**：6 平台、3 个 LLM 适配器、3 种音色、7 步工作流、124 个迁移、103 个控制器；运行时记录任务成败、积分、token 成本和模型健康。缺口是离线评测集、LLM-as-judge 回归、全链路 tracing、PII 脱敏和成本告警。
