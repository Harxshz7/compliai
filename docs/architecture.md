# Architecture

## Services

```
                 ┌────────────────────────────┐
   browser ─────►│ web  :3000  Next.js 14     │
                 └────────────┬───────────────┘
                              │ HTTP
                 ┌────────────▼───────────────┐
                 │ api  :8080  Spring Boot 3  │──┐
                 └────────────────────────────┘  │
                 ┌────────────────────────────┐  │  JDBC
                 │ ai   :8000  FastAPI        │  │  TCP
                 └────────────┬───────────────┘  │
                              │                  │
        ┌─────────────────────┼──────────────┬───┴────────┐
        │                     │              │            │
   ┌────▼────┐          ┌─────▼────┐   ┌─────▼────┐  ┌────▼─────┐
   │redis:6379│         │minio:9000│   │postgres  │  │mailpit   │
   └──────────┘         └──────────┘   │  :5432   │  │:1025/8025│
                                       └──────────┘  └──────────┘
```

All services run on the default Compose network and address each other by
service name (`postgres`, `redis`, `minio`, `mailpit`). Only the host-facing
ports are published.

## Responsibilities

| App   | Stack                                        | Role                                                        |
| ----- | -------------------------------------------- | ----------------------------------------------------------- |
| `web` | Next.js 14 App Router, TypeScript, Tailwind, shadcn/ui | UI, server components, BFF-style calls to `api`/`ai` |
| `api` | Spring Boot 3, Java 21, Maven                 | Domain/business logic, transactional data access            |
| `ai`  | FastAPI, Python 3.12                          | Model inference and AI endpoints                            |

## Health contract

Every app implements `GET /health` returning HTTP `200` and a JSON body:

```json
{ "status": "ok", "service": "<name>", "timestamp": "<RFC 3339>" }
```

- Docker image `HEALTHCHECK` instructions probe the endpoint locally.
- Compose `depends_on` uses the infrastructure health checks before starting
  the apps.
- `make up` runs `infra/wait-for-health.sh`, which polls all three endpoints
  and fails the target if any stays unhealthy.

## Object storage

MinIO upstream was archived: `minio/minio` and `minio/mc` are gone from Docker
Hub and quay.io requires authentication, so the stack uses the maintained fork
`pgsty/silo` / `pgsty/mc`. The compose service is still called `minio` and keeps
the `MINIO_*` variables, `server /data` command, console on `:9001` and on-disk
format, so application code and SDKs need no changes.

## Configuration

- `infra/.env.example` is the single source of truth for variable names.
- `infra/.env` is local-only and git-ignored.
- Compose interpolates `${VARS}` using `--env-file infra/.env` and applies
  development defaults when a variable is absent.

### Notable variables

| Variable                | Consumer | Notes                                            |
| ----------------------- | -------- | ------------------------------------------------ |
| `POSTGRES_*`            | postgres | User, password, database name                    |
| `SPRING_DATASOURCE_*`   | api      | JDBC URL and credentials                         |
| `REDIS_PASSWORD`        | redis    | Passed to `redis-server --requirepass`           |
| `MINIO_ROOT_USER/PASSWORD` | minio | Also used by `minio-init` and `mc`               |
| `MINIO_BUCKET`          | minio-init | Created on startup, idempotent                 |
| `MINIO_IMAGE` / `MC_IMAGE` | minio, minio-init | Pinned MinIO server/client images    |
| `MAILPIT_*`             | mailpit  | SMTP/UI ports and message retention              |
| `NEXT_PUBLIC_*`         | web      | Inlined at **build** time, passed as build args   |
| `CORS_ORIGINS`          | ai       | Comma-separated allow list                       |

## Images

Each app uses a multi-stage Dockerfile producing a small runtime image running
as a non-root user:

- `web`: `node:20-alpine`, `next build` with `output: "standalone"`.
- `api`: Maven build on `maven:3.9-eclipse-temurin-21`, run on
  `eclipse-temurin:21-jre-alpine`.
- `ai`: `python:3.12-slim` with dependencies installed, served by Uvicorn.

## Local development without Docker

Each app folder has a README with native run steps; the infrastructure
containers can still be started with `docker compose up postgres redis minio
mailpit`.
