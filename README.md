# BoomDay / MarketGen AI

**An AI-native marketing content platform: multi-platform generation, multi-model routing, RAG, and human-in-the-loop agent workflows — running as a real product, not a demo.**

[中文说明](#中文说明) · [Architecture](docs/ARCHITECTURE.md) · [AI workflow & reliability](docs/AI-WORKFLOW.md) · [Deployment](docs/DEPLOYMENT.md)

Live demo: <https://www.boomday.top> (shared environment, rate-limited — do not upload sensitive data)

---

## 1. What it is

BoomDay turns a single marketing brief into platform-native content for **6 Chinese channels** (Xiaohongshu, Douyin, Bilibili, WeChat Official Account, Weibo, Zhihu), then produces the supporting image / video / voice assets, and publishes through an external distribution API.

The interesting part is not "call an LLM". It is the machinery that makes generation **repeatable, permissioned, cost-aware and recoverable**:

- 4-tier membership and a feature-permission model on top of JWT;
- a points ledger that prices every AI feature and refunds failed tasks;
- a model registry with routing, circuit breaking, fallback and health checks;
- an agent workflow engine with persisted steps and human checkpoints;
- RAG grounding over an internal case library and a customer-service knowledge base;
- async task center with retry, cancellation, idempotency and audit trails.

## 2. Core capabilities

| Area | What is implemented |
| --- | --- |
| Multi-platform generation | 6 platform processors with channel-specific prompts, tone, length limits and hashtag rules |
| Context grounding | Live hot-topic ingestion + LLM trend analysis + RAG retrieval over a case library |
| Multi-model routing | Provider-agnostic LLM adapters (DeepSeek, MiniMax, Xiaomi MiMo) behind one dispatch service; priority/weight routing, failover, rate cards |
| Reliability | Per-model circuit breaker (3 failures → 60s open), automatic fallback model, scheduled model health checks |
| Multimodal | Image generation, video generation (multiple engines), TTS with 3 voice modes, ASR for meeting notes |
| Agent workflow | 7-step marketing agent with SSE streaming, explicit step state, human checkpoints (`confirm / modify / skip / cancel`) and a 300s timeout fallback |
| RAG assistant | Document upload → parse → chunk → embedding → Qdrant → top-k retrieval → SSE answer with citations |
| Office suite | Meeting notes, document Q&A, PPT outline, code assistant, NL2SQL data query, translation |
| Commerce | Membership tiers, credits, orders, Alipay integration, usage billing, task market |
| Governance | Admin console, RBAC, audit logs, content moderation, prompt versioning, model quotas |

## 3. Architecture

```mermaid
flowchart LR
    U[Browser / Vue 3 SPA] --> N[Nginx]
    N -->|/api| A[Spring Boot API]
    A --> DB[(MySQL 8<br/>Flyway 124 migrations)]
    A --> R[(Redis)]
    A --> Q[(Qdrant)]
    A -->|routing + fallback| L[LLM providers<br/>DeepSeek / MiniMax / MiMo]
    A -->|image / video / TTS / ASR| M[Media providers]
    A -->|publish| P[AiToEarn API]
    A -->|SSE| U
    S[Scheduler] --> A
```

Detailed component and data-flow diagrams: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## 4. Engineering decisions that matter

### 4.1 Multi-model routing instead of a single vendor

Every model is a row in `sys_llm_model` with provider, priority, weight, timeout, fallback target and per-token rate card. `LlmDispatchService` selects a candidate chain, skips models whose circuit is open, and falls back to the configured backup model when the primary fails.

This makes vendor outages a routing event rather than an incident, and it makes cost visible per model instead of a single monthly bill.

### 4.2 Circuit breaker + health checks

`LlmCircuitBreaker` opens after 3 consecutive failures for 60 seconds; skipped calls are counted with reason `circuit_open`. `ModelHealthScheduler` probes registered models periodically and flags unhealthy ones so routing prefers the backup path.

### 4.3 Human-in-the-loop checkpoints

The agent workflow does not silently run to completion. Each checkpoint publishes an `action_required` SSE event with `expiresInSeconds=300`, waits on a `CompletableFuture`, and falls back to the step's default action on timeout. Run and step status are persisted before waiting, so a page refresh does not lose the run.

### 4.4 Cost and failure accounting

Generation tasks are billed through a points ledger. When a task fails or is cancelled, the reserved points are refunded and the reason is recorded. Pricing is configurable per feature, which makes unit economics measurable per workflow rather than per month.

### 4.5 Security boundaries

- JWT for users, separate admin authentication and RBAC for the console.
- Feature permissions are resolved per membership tier; navigation and API checks share the same permission source.
- Provider API keys are AES-encrypted at rest and never returned in plaintext.
- `prod` profile disables Swagger and detailed actuator endpoints.

## 5. Tech stack

| Layer | Stack |
| --- | --- |
| Backend | Java 17, Spring Boot 3.2.5, Spring Security, MyBatis-Plus 3.5.5, Flyway, SpringDoc, Actuator/Prometheus |
| Data | MySQL 8, Redis 7, Qdrant 1.11 |
| AI integration | DeepSeek, MiniMax, Xiaomi MiMo, Zhipu embeddings, image/video providers, AiToEarn publishing |
| Frontend | Vue 3.5, Vite, Element Plus, Pinia, Vue Router, ECharts, markdown-it |
| Infra | Docker Compose, Nginx (gzip + immutable asset caching) |
| Media | FFmpeg with Noto CJK fonts for subtitle burn-in |

## 6. Repository layout

```
.
├── src/main/java/com/marketing/generator
│   ├── controller/      # 103 REST controllers (user + admin)
│   ├── service/         # LLM dispatch, RAG, billing, membership, tasks
│   ├── workflow/        # agent workflow engine, steps, checkpoints
│   ├── integration/     # LLM / ASR / MCP / publishing adapters
│   ├── engine/          # 6 platform content processors
│   ├── scheduler/       # task recovery, model health, metrics sync
│   └── security/        # JWT, permission model
├── src/main/resources
│   ├── application*.yml
│   └── db/migration/    # 124 Flyway migrations
├── user-frontend/       # Vue 3 user-facing app
├── admin-frontend/      # Vue 3 admin console
├── docs/                # architecture, AI workflow, deployment
├── docker-compose.yml
└── Dockerfile
```

## 7. Quick start

Requirements: Docker 24+ and Docker Compose v2. For local development without Docker: JDK 17, Maven 3.9+, Node 20+, MySQL 8, Redis 7, Qdrant.

```bash
git clone https://github.com/<your-account>/boomday-ai-platform.git
cd boomday-ai-platform
cp .env.example .env
# edit .env: DB_PASSWORD, JWT_SECRET, AES_KEY, FILE_SIGNING_SECRET ...
docker compose up -d --build
```

| Service | URL |
| --- | --- |
| User app | http://localhost:8082 |
| Admin console | http://localhost:8081 |
| Backend API | http://localhost:8080 |
| Swagger (dev only) | http://localhost:8080/swagger-ui.html |

Seed admin account: `admin / admin123` — change it immediately after first login.

AI features require provider keys. Add them in **Admin Console → Model Management**. Without keys, the app still starts and non-AI features work; AI calls fail with a recorded task error instead of crashing the process.

## 8. Configuration

All runtime configuration is environment-driven. See [.env.example](.env.example) for the full list. The most important ones:

| Variable | Purpose |
| --- | --- |
| `DB_*` | MySQL connection |
| `REDIS_*` | Redis connection |
| `QDRANT_*` | Vector database for RAG |
| `JWT_SECRET` | JWT signing key |
| `AES_KEY` | At-rest encryption for provider keys |
| `PUBLIC_BASE_URL` | Public URL used to build file links |
| `CORS_ALLOWED_ORIGINS` | Allowed browser origins |
| `SPRING_PROFILES_ACTIVE=prod` | Hardened production profile |

## 9. Production notes

- The public demo runs this codebase with Nginx + HTTPS; static assets are content-hashed and served with `immutable` caching, the SPA entry is `no-cache`.
- AI calls are asynchronous: a task row is created first, the worker updates status, and the UI subscribes over SSE. This keeps long generations from blocking HTTP threads.
- Failure paths are first-class: task errors are persisted, points are refunded, and the admin console exposes task and model-health views.
- What is intentionally **not** in this repository: production credentials, TLS keys, customer data, third-party API keys, and internal business documents.

## 10. Documentation

- [Architecture](docs/ARCHITECTURE.md) — components, request lifecycle, data model, security.
- [AI workflow & reliability](docs/AI-WORKFLOW.md) — the 5 questions every AI engineering interview asks: problem, production runtime, evaluation/guardrails, a real failure, measurable results and gaps.
- [Deployment](docs/DEPLOYMENT.md) — Docker Compose, Nginx, TLS, operations checklist.

## 11. License

MIT — see [LICENSE](LICENSE).

---

## 中文说明

**BoomDay / MarketGen AI** 是一个 AI 原生的营销内容平台：输入一个营销主题，自动产出小红书、抖音、B站、公众号、微博、知乎 6 个平台的差异化文案，并生成配图、视频、配音，最后通过分发接口发布。

这个仓库真正想展示的不是「调通了大模型」，而是让 AI 生成**可重复、可计费、可管控、可恢复**的那套工程机制：

- **多模型路由**：所有模型注册在数据库里，按优先级/权重选择，失败自动切换备用模型；单模型连续失败 3 次熔断 60 秒，定时健康检查。
- **Agent 工作流**：7 步流程 + 人工确认点，支持 `确认 / 修改 / 跳过 / 取消`，确认超时 300 秒后走默认动作；运行状态和步骤状态落库，刷新页面不丢任务。
- **RAG**：文档解析 → 分段 → 向量化 → Qdrant → Top-K 检索 → SSE 流式回答。
- **成本与失败**：每个 AI 功能独立定价，积分流水记账；任务失败或取消自动退积分并记录原因。
- **权限**：JWT + 会员档位 + 功能权限，导航和接口共用同一套权限数据；管理后台独立 RBAC。
- **安全**：供应商 API Key 使用 AES 加密存储，生产 profile 关闭 Swagger 和详细监控端点。

**技术栈**：Java 17 / Spring Boot 3.2.5 / MyBatis-Plus / MySQL / Redis / Qdrant / Flyway（124 个迁移脚本）/ Vue 3 / Vite / Element Plus / ECharts / Docker Compose / Nginx。

**本地启动**：

```bash
cp .env.example .env
docker compose up -d --build
```

用户端 `http://localhost:8082`，管理后台 `http://localhost:8081`，后端 `http://localhost:8080`。默认管理员 `admin / admin123`，首次登录后请立即修改。

更完整的设计说明见 [架构文档](docs/ARCHITECTURE.md) 和 [AI 工作流与可靠性](docs/AI-WORKFLOW.md)。
