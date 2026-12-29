# web

Next.js 14 (App Router) + TypeScript + Tailwind CSS + shadcn/ui.

## Requirements

- Node.js 20+
- npm 10+

## Local development

```bash
cd web
npm install
cp ../infra/.env.example ../infra/.env   # only if you have not done it yet
npm run dev
```

Open http://localhost:3000.

## Health check

```bash
curl -i http://localhost:3000/health
# HTTP/1.1 200 OK
# {"status":"ok","service":"web",...}
```

## Scripts

| Script              | Purpose                          |
| ------------------- | -------------------------------- |
| `npm run dev`       | Dev server on port 3000          |
| `npm run build`     | Production build (standalone)    |
| `npm start`         | Serve the production build       |
| `npm run typecheck` | `tsc --noEmit`                   |
| `npm run lint`      | ESLint via `next lint`           |

## Docker

```bash
docker build -t monorepo-web .
docker run --rm -p 3000:3000 -e NEXT_PUBLIC_API_URL=http://localhost:8080 monorepo-web
```

Or start it with the rest of the stack from the repository root:

```bash
make up
```

## Authentication

The app talks to the API directly (`NEXT_PUBLIC_API_URL`); the API allows the
web origin through `CORS_ORIGINS`.

- **Tokens** live in first-party cookies (`app_access_token`,
  `app_refresh_token`), so the Next.js middleware can guard routes. The access
token lasts 15 minutes, the refresh token 7 days.
- **Automatic refresh** — `lib/api/client.ts` retries any 401 once after
  exchanging the refresh token. Concurrent 401s share a single refresh request,
  because the API treats refresh-token reuse as theft.
- **Route protection** — `middleware.ts` sends unauthenticated requests for
  `/dashboard/**` to `/login?next=…` and signed-in users away from `/login` and
  `/register`.
- **Role-aware nav** — sidebar sections are filtered by the roles on `GET /me`,
  and each section is guarded again in the UI. The API enforces the same rules
  with `@PreAuthorize`.

| Route | Purpose |
| ---- | ---- |
| `/` | Public landing page |
| `/login` | Email + password sign-in |
| `/register` | Creates a tenant and its `BUSINESS_OWNER` |
| `/forgot-password` | Explains the admin-driven reset (the API has no reset flow) |
| `/dashboard` | Authenticated shell (sidebar + overview) |
| `/dashboard/businesses` | `BUSINESS_OWNER`, `ADMIN` |
| `/dashboard/businesses/new` | Onboarding wizard (five steps, saves drafts) |
| `/dashboard/businesses/{id}/edit` | Resume a draft or edit an active profile |
| `/dashboard/calendar` | `BUSINESS_OWNER`, `ADMIN` — month/list due dates and renewals with iCal export |
| `/dashboard/compliance` | `COMPLIANCE_MANAGER`, `ADMIN` |
| `/dashboard/reports` | `OFFICER`, `DEPT_HEAD`, `ADMIN` |
| `/dashboard/settings` | `ADMIN` |

## Adding shadcn/ui components

`components.json` and `lib/utils.ts` are configured, so the CLI works out of the box:

```bash
npx shadcn@latest add dialog
```

## Environment variables

| Variable               | Default                 | Description              |
| ---------------------- | ----------------------- | ------------------------ |
| `NEXT_PUBLIC_API_URL`  | `http://localhost:8080` | Base URL of the API (also set on the API as `CORS_ORIGINS` for the web origin) |
| `NEXT_PUBLIC_AI_URL`   | `http://localhost:8000` | Base URL of the AI service |
| `PORT`                 | `3000`                  | Port the server binds to |

## Layout

```
app/
  layout.tsx          root layout (Inter font)
  page.tsx            landing page
  (auth)/             login + register (centred card layout)
  (dashboard)/        authenticated shell + role-guarded sections
  globals.css         design tokens: neutral palette + indigo accent
  health/route.ts     GET /health
components/ui/        shadcn/ui primitives
components/auth/      session provider + role guard
components/dashboard/ sidebar, shell, page header
lib/api/              typed API client with automatic token refresh
lib/auth/             cookie storage + zod schemas
middleware.ts         route protection
```
