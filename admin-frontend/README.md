# Admin Frontend

Vue 3 + Vite console for operations: users, memberships, models, prompts, tasks, billing, auditing and permissions.

## Development

```bash
npm install
npm run dev      # http://localhost:5174, proxies /api to :8080
npm run build
npm run preview
```

## Main areas

| Area | Purpose |
| --- | --- |
| Dashboard | usage, revenue and task health |
| Users / Memberships | accounts, tiers, credits |
| Models / API Keys | provider registry, routing priority, health |
| Prompts | templates, versions, experiments |
| Tasks | status, failure reasons, refunds |
| Audit / Moderation | content review and operation logs |
| Permissions | roles, menus and feature grants |

## Conventions

- Admin routes are protected by a separate login and permission directives (`v-permission`, `v-permission-any`).
- API calls use the shared request client and surface backend error messages.
- Keep destructive operations behind explicit confirmation dialogs and audit logging.
