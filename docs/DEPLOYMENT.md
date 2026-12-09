# Deployment

English first, 中文摘要 at the end. Replace every `example.com` placeholder with your own domain.

## 1. Local (Docker Compose)

```bash
cp .env.example .env
# edit .env: DB_PASSWORD, JWT_SECRET, AES_KEY, FILE_SIGNING_SECRET
docker compose up -d --build
```

| Service | Port |
| --- | --- |
| MySQL | 3306 |
| Redis | 6379 |
| Qdrant | 6333 / 6334 |
| Backend | 8080 |
| Admin SPA | 8081 |
| User SPA | 8082 |

Flyway runs all migrations on backend startup. The seeded admin is `admin / admin123`; change it immediately.

## 2. Production topology

```
            Internet
               │
          ┌────▼─────┐
          │  Nginx   │  443 (TLS) / 80 (redirect)
          └────┬─────┘
     ┌─────────┼──────────┐
     │         │          │
  user SPA  admin SPA   /api, /files
  (static)  (static)       │
                       ┌───▼────────┐
                       │ Spring Boot│ 127.0.0.1:8080
                       └───┬────────┘
             ┌─────────────┼─────────────┐
          MySQL         Redis         Qdrant
```

Recommended: keep MySQL, Redis and Qdrant on a private network; expose only Nginx.

## 3. Environment

Start from `.env.example`. For production at minimum:

```bash
SPRING_PROFILES_ACTIVE=prod
DB_HOST=...
DB_USER=...
DB_PASSWORD=<strong random password>
JWT_SECRET=<random 64+ chars>
AES_KEY=<base64 of 16/24/32 bytes>
FILE_SIGNING_SECRET=<random secret>
PUBLIC_BASE_URL=https://app.example.com
CORS_ALLOWED_ORIGINS=https://app.example.com,https://admin.example.com
```

`prod` profile disables Swagger and detailed actuator endpoints.

## 4. Build and run

```bash
# backend
mvn -B clean package -DskipTests
# or
docker build -t boomday-backend .

# frontends
cd user-frontend && npm ci && npm run build
cd ../admin-frontend && npm ci && npm run build
```

Place `user-frontend/dist` and `admin-frontend/dist` on the server, then point Nginx at them.

## 5. Nginx

```nginx
server {
    listen 80;
    server_name app.example.com;
    return 301 https://$host$request_uri;
}

server {
    listen 443 ssl http2;
    server_name app.example.com;

    root /srv/boomday/user;
    index index.html;
    client_max_body_size 100m;

    gzip on;
    gzip_vary on;
    gzip_comp_level 6;
    gzip_min_length 1024;
    gzip_types text/css application/javascript application/json image/svg+xml;

    location /api/ {
        proxy_pass http://127.0.0.1:8080/api/;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_read_timeout 300s;
        proxy_send_timeout 300s;
    }

    location /files/ {
        proxy_pass http://127.0.0.1:8080/files/;
        proxy_set_header Host $host;
    }

    # content-hashed assets: cache for one year
    location /assets/ {
        add_header Cache-Control "public, max-age=31536000, immutable";
        try_files $uri =404;
    }

    # SPA entry: always revalidate
    location = /index.html {
        add_header Cache-Control "no-cache, must-revalidate";
    }

    location / {
        try_files $uri $uri/ /index.html;
    }
}
```

Use a second server block for the admin SPA (`admin.example.com`, root `/srv/boomday/admin`).

For SSE endpoints, disable proxy buffering:

```nginx
location /api/user/agent/tasks {
    proxy_pass http://127.0.0.1:8080/api/user/agent/tasks;
    proxy_buffering off;
    proxy_read_timeout 300s;
    gzip off;
}
```

## 6. TLS

Use Let's Encrypt (certbot) or your own certificate. Keep private keys outside the repository and restrict permissions:

```bash
chmod 600 /etc/letsencrypt/live/app.example.com/privkey.pem
```

## 7. First-run checklist

1. Open the admin console and change the default password.
2. Configure AI provider keys under **Model Management**; they are encrypted with `AES_KEY`.
3. Enable the models you intend to use and set priority / fallback.
4. Configure SMTP if registration or password reset needs email.
5. Configure Alipay notify/return URLs under payment settings if payments are enabled.
6. Run a small generation and confirm the task succeeds, points settle, and the result is visible.

## 8. Operations

| Task | Command / location |
| --- | --- |
| Health check | `GET /actuator/health` |
| Metrics | `GET /actuator/prometheus` (restrict in prod) |
| Backups | `mysqldump` daily + Qdrant snapshot + uploads volume |
| Logs | stdout / journald; filter by `taskId` or `traceId` |
| Upgrade | build new images, run migrations on start, rolling restart |
| Rollback | redeploy previous image; Flyway migrations are forward-only, so test destructive changes first |

## 9. Troubleshooting

| Symptom | Check |
| --- | --- |
| 502 from Nginx | backend process, `proxy_pass` port, firewall |
| AI task fails immediately | model enabled? provider key valid? quota? |
| SSE disconnects | `proxy_buffering off`, read timeout, load balancer idle timeout |
| Files 404 | `PUBLIC_BASE_URL`, `/files` proxy, upload directory permissions |
| Login works but pages 401 | token expiry, `JWT_SECRET` changed between restarts |

---

## 中文摘要

本地直接用 `docker compose up -d --build`；生产推荐 Nginx 只暴露 443，后端、MySQL、Redis、Qdrant 走内网。

关键点：

1. `.env` 必须替换 `JWT_SECRET`、`AES_KEY`、`DB_PASSWORD`、`FILE_SIGNING_SECRET`，生产开启 `SPRING_PROFILES_ACTIVE=prod`。
2. `/assets/` 带 hash，可设一年 `immutable` 缓存；`index.html` 必须 `no-cache`。
3. SSE 接口要关闭 `proxy_buffering`，否则流式输出会被缓冲。
4. 首次启动后立即修改默认管理员密码，并在管理后台配置模型 Key。
5. 备份 MySQL、Qdrant 和上传目录；Flyway 迁移只向前，破坏性变更先在预发验证。
