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

## Adding shadcn/ui components

`components.json` and `lib/utils.ts` are configured, so the CLI works out of the box:

```bash
npx shadcn@latest add dialog
```

## Environment variables

| Variable               | Default                 | Description              |
| ---------------------- | ----------------------- | ------------------------ |
| `NEXT_PUBLIC_API_URL`  | `http://localhost:8080` | Base URL of the API      |
| `NEXT_PUBLIC_AI_URL`   | `http://localhost:8000` | Base URL of the AI service |
| `PORT`                 | `3000`                  | Port the server binds to |

## Layout

```
app/
  layout.tsx      root layout
  page.tsx        landing page
  globals.css     Tailwind + design tokens
  health/route.ts GET /health
components/ui/    shadcn/ui primitives
lib/utils.ts      cn() helper
```
