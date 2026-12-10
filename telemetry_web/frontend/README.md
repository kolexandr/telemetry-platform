# Telemetry frontend

React + TypeScript + Vite dashboard for the telemetry backend.

```sh
cp .env.example .env    # VITE_API_BASE_URL only; leave it empty to use the /api proxy
npm install
npm run dev             # http://localhost:5173, forwards /api to BACKEND_URL (default http://localhost:8080)
npm run lint
npm test                # Vitest + Testing Library
npm run build
```

Users register and log in on the dashboard. The backend keeps the session and
the browser holds it in an HttpOnly cookie; the client sends the `XSRF-TOKEN`
cookie back as the `X-XSRF-TOKEN` header on every POST. Serving the dashboard
and `/api` from one origin (Vite proxy in development, nginx in the Docker
image with `BACKEND_URL`) keeps that cookie first-party.
