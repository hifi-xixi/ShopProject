# shop-frontend

Vue 2 single-page application for E-commerce Platform. See the [root README](../README.md) and
[development guide](../docs/development.md) for the full project setup.

## Requirements

- Node.js 18+ and npm (verified with Node.js 22.22.0 / npm 10.9.4)
- A running backend gateway (see `shop-backend`), default `http://localhost:80`

## Configuration

Copy `.env.example` to `.env` and adjust the values:

| Variable | Description |
| --- | --- |
| `VUE_APP_BACKEND_BASE_URL` | backend gateway URL |
| `VUE_APP_FRONTEND_BASE_URL` | public frontend URL used for payment redirects |
| `VUE_APP_OSS_DOMAIN` | public CDN domain bound to your Qiniu bucket |

`VUE_APP_*` variables are inlined at build time; restart the dev server or rebuild after changes.
Do not commit `.env` files with real values.

## Scripts

```bash
npm ci              # install locked dependencies
npm run serve       # dev server with hot reload, http://localhost:8888
npm run build       # production build into dist/
```

## Notes

- The Qiniu browser SDK is loaded from jsDelivr in `public/index.html`; uploads need access to that
  CDN.
- The build prints performance warnings about large vendor chunks and an `eval` warning from
  element-ui's bundled lodash. These are non-fatal.
- See the Vue CLI configuration reference at <https://cli.vuejs.org/config/>.
