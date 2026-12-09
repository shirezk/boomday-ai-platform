# Architecture

English first, 中文摘要 at the end.

## 1. System context

```mermaid
flowchart TB
    subgraph Client
        U[User SPA<br/>Vue 3 + Vite]
        AD[Admin SPA<br/>Vue 3 + Vite]
    end

    subgraph Edge
        N[Nginx<br/>TLS · gzip · SPA fallback]
    end

    subgraph Application
        API[Spring Boot API<br/>REST + SSE]
        WK[Task workers<br/>async generation]
        SC[Schedulers<br/>recovery · health · metrics]
    end

    subgraph Data
        MY[(MySQL 8)]
        RD[(Redis)]
        QD[(Qdrant)]
        FS[(File storage)]
    end

    subgraph External
        LLM[LLM providers<br/>DeepSeek · MiniMax · MiMo]
        MEDIA[Image / video / TTS / ASR]
        PUB[AiToEarn publishing API]
        MAIL[SMTP]
    end

    U --> N
    AD --> N
    N --> API
    API --> MY
    API --> RD
    API --> QD
    API --> FS
    API --> LLM
    API --> MEDIA
    API --> PUB
    API --> MAIL
    WK --> MY
    SC --> MY
```

The backend is a modular monolith: one deployable Spring Boot process, separated internally by controller / service / engine / integration / workflow packages. This keeps operational complexity low while leaving clear seams for extracting workers or providers later.

## 2. Backend layering

| Layer | Responsibility | Examples |
| --- | --- | --- |
| `controller` | HTTP contracts, validation, auth annotations | user and admin REST endpoints, SSE endpoints |
| `service` | Business orchestration | generation, billing, membership, RAG, prompt management |
| `engine` | Channel-specific content strategy | `XiaohongshuTextProcessor`, `DouyinScriptProcessor`, … |
| `workflow` | Agent run/step state machine | `WorkflowEngine`, `WorkflowRunService`, checkpoint handling |
| `integration` | External adapters | LLM providers, ASR provider, MCP, AiToEarn |
| `scheduler` | Background jobs | task recovery, model health, metrics sync |
| `security` | AuthN/AuthZ | JWT filter, permission checks |
| `mapper` / `entity` | Persistence | MyBatis-Plus mappers and entities |

## 3. Request lifecycle

### 3.1 Synchronous request (read, config, lightweight AI)

```mermaid
sequenceDiagram
    participant B as Browser
    participant N as Nginx
    participant C as Controller
    participant S as Service
    participant DB as MySQL
    B->>N: HTTPS /api/...
    N->>C: proxy_pass
    C->>C: JWT + permission check
    C->>S: business call
    S->>DB: query / update
    S-->>C: DTO
    C-->>B: Result<T>
```

### 3.2 Asynchronous generation (image / video / long-form content)

```mermaid
sequenceDiagram
    participant B as Browser
    participant A as API
    participant T as Task table
    participant W as Worker
    participant P as Provider
    participant L as Points ledger
    B->>A: POST /api/.../tasks
    A->>L: reserve points
    A->>T: insert task (queued)
    A-->>B: taskId
    W->>T: claim task
    W->>P: call model / media API
    alt success
        W->>T: status=success + result
    else failure / timeout
        W->>T: status=failed + reason
        W->>L: refund points
    end
    B->>A: GET /api/tasks/{id} (poll) or SSE stream
    A-->>B: status / result
```

Long-running work never blocks an HTTP thread. The task row is the source of truth; SSE is only a delivery channel. If the browser disconnects, the run continues and can be resumed from the task detail page.

## 4. AI routing

```mermaid
flowchart LR
    R[Request] --> S[LlmDispatchService]
    S --> C{Candidate chain}
    C -->|circuit closed| M1[Primary model]
    C -->|circuit open / failed| M2[Fallback model]
    M1 -->|success| OK[Result + usage]
    M1 -->|failure| CB[Circuit breaker<br/>3 failures → 60s]
    CB --> M2
    M2 -->|success| OK
    M2 -->|failure| ERR[Business error<br/>task failed + refund]
    H[ModelHealthScheduler] --> C
```

Model metadata lives in `sys_llm_model`: provider, model code, priority, weight, timeout, max tokens, fallback target, rate card, enabled flag. Routing decisions are data changes, not code changes.

## 5. Agent workflow state machine

```mermaid
stateDiagram-v2
    [*] --> queued
    queued --> running
    running --> running: step success
    running --> waiting_confirm: checkpoint
    waiting_confirm --> running: confirm / modify / skip
    waiting_confirm --> running: timeout → default action
    waiting_confirm --> cancelled: cancel
    running --> success
    running --> partial_success
    running --> failed
    running --> cancelled
    success --> [*]
    partial_success --> [*]
    failed --> [*]
    cancelled --> [*]
```

Design points:

- A run stores an immutable definition snapshot, so editing a workflow definition does not change in-flight runs.
- Each step writes its own row with input, output and status; retries can resume from the failed step.
- Checkpoints publish `action_required` over SSE and wait on a `CompletableFuture` keyed by run id, with a 300-second timeout and per-step default action.
- Cancellation and partial failure are explicit terminal states, not exceptions swallowed by a controller.

## 6. Data model highlights

| Domain | Tables | Notes |
| --- | --- | --- |
| Identity | `sys_user`, `sys_role`, `sys_permission`, `sys_user_permission` | JWT + RBAC + feature permissions |
| Billing | `sys_user_points`, points ledger, orders | reserve → settle → refund |
| AI registry | `sys_llm_model`, `sys_api_key`, prompt tables | encrypted keys, prompt versioning |
| Generation | tasks, task steps, drafts, assets | async status machine |
| Knowledge | knowledge base, documents, segments | Qdrant point ids stored alongside rows |
| Workflow | definitions, runs, step runs, artifacts | snapshot + event log |
| Governance | audit logs, moderation records, login logs | admin traceability |

124 Flyway migrations form the schema history; tests use Testcontainers to validate migrations on a real MySQL instance.

## 7. Security model

- **Authentication**: stateless JWT for users; separate admin login and token audience.
- **Authorization**: permissions are resolved from membership tier + explicit grants; the same permission set drives navigation and API checks.
- **Secrets**: provider keys are AES-encrypted at rest; decrypted only inside the integration layer.
- **Transport**: TLS terminates at Nginx; the app is not exposed directly.
- **Production profile**: Swagger, detailed health details and broad actuator endpoints are disabled.
- **File access**: uploads are served through a controlled `/files` route with a signing secret.

## 8. Observability

- Actuator + Prometheus metrics at `/actuator/prometheus` (restricted in prod).
- Log pattern carries `traceId`, `taskId` and `flowId`, so a user-visible task can be traced to provider calls.
- Model health page and task list in the admin console expose routing skips, failure reasons and refunds.
- Task recovery scheduler re-queues stuck tasks after a crash or restart.

## 9. Deployment topology

```mermaid
flowchart LR
    Internet --> N[Nginx :443]
    N -->|/| USER[user SPA static files]
    N -->|/admin| ADMIN[admin SPA static files]
    N -->|/api, /files| APP[Spring Boot :8080]
    APP --> MYSQL[(MySQL)]
    APP --> REDIS[(Redis)]
    APP --> QDRANT[(Qdrant)]
```

Docker Compose wires the same topology locally. Static assets are content-hashed and cached immutably; `index.html` is served with `no-cache` so releases take effect immediately.

---

## 中文摘要

后端是一个模块化单体：`controller` 负责接口与鉴权，`service` 负责编排，`engine` 承载 6 个平台的内容策略，`workflow` 实现 Agent 状态机，`integration` 封装外部模型与分发渠道。

关键设计：

1. **同步与异步分离**：长耗时生成先落任务表再异步执行，HTTP 线程不阻塞；SSE 只做推送，任务表才是事实来源。
2. **多模型路由**：模型信息配置在数据库，支持优先级、权重、熔断、备用模型和定时健康检查。
3. **Agent 状态机**：运行快照不可变，步骤状态落库，人工确认点 300 秒超时后执行默认动作，支持取消与部分成功。
4. **权限与成本**：JWT + 会员档位 + 功能权限同源；积分先预扣、成功结算、失败退款。
5. **安全**：供应商 Key AES 加密存储，生产环境关闭 Swagger 与详细监控端点。
