# User Frontend

Vue 3 + Vite SPA for the customer-facing product: content generation, AI tools, assets, membership and billing.

## Development

```bash
npm install
npm run dev      # http://localhost:5173, proxies /api and /files to :8080
npm run build    # production bundle in dist/
npm run preview
```

## Structure

```
src/
├── api/          # typed API wrappers per domain
├── components/   # shared UI components
├── composables/  # reusable stateful logic
├── layout/       # app shell and navigation
├── router/       # lazy-loaded routes
├── store/        # Pinia stores (auth, etc.)
├── styles/       # design tokens and responsive rules
├── utils/        # request client, formatting, permissions
└── views/        # page-level views
```

## Conventions

- All HTTP calls go through `src/utils/request.js`; it attaches the JWT, normalizes errors and handles 401 centrally.
- Element Plus is imported on demand via `unplugin-vue-components`; import icons explicitly in the component that uses them.
- Route-level code splitting is mandatory: views are loaded with `() => import(...)`.
- Static assets are content-hashed by Vite; `index.html` must be served with `no-cache` by Nginx.

## Build notes

The production bundle is optimized for first paint:

- system font stack (no external font CDN),
- on-demand Element Plus components and styles,
- ECharts imported modularly instead of the full package.
