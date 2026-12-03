# infra

Docker Compose stack for local development: the three apps plus their backing
services.

| Service    | Image                 | Ports            | Purpose                          |
| ---------- | --------------------- | ---------------- | -------------------------------- |
| `postgres` | `postgres:16-alpine`  | 5432             | Primary database                 |
| `redis`    | `redis:7-alpine`      | 6379             | Cache / queue (password auth)    |
| `minio`    | `pgsty/silo` (MinIO fork) | 9000, 9001   | S3-compatible object storage     |
| `minio-init` | `pgsty/mc`          | –                | Creates the `MINIO_BUCKET`       |
| `mailpit`  | `axllent/mailpit`     | 1025, 8025       | SMTP sink + web inbox            |
| `api`      | built from `../api`   | 8080             | Spring Boot 3 / Java 21          |
| `ai`       | built from `../ai`    | 8000             | FastAPI / Python 3.12            |
| `web`      | built from `../web`   | 3000             | Next.js 14 / TypeScript          |

## Requirements

- Docker Engine 24+ with Compose v2 (`docker compose version`)

## Setup

```bash
cd infra
cp .env.example .env
```

`infra/.env` is git-ignored; `make up` from the repository root creates it for
you when it is missing.

## Run

From the repository root:

```bash
make up      # build + start, then wait for all three /health endpoints
make logs    # follow logs
make down    # stop and remove containers
```

Or directly with Compose:

```bash
docker compose -f infra/docker-compose.yml --env-file infra/.env up -d --build
```

## Health checks

```bash
curl -i http://localhost:3000/health   # web
curl -i http://localhost:8080/health   # api
curl -i http://localhost:8000/health   # ai
```

Compose also waits for the infrastructure to be healthy before starting the
apps (`depends_on` with `condition: service_healthy`).

## Service endpoints

| What             | URL                                  | Credentials                     |
| ---------------- | ------------------------------------ | ------------------------------- |
| Web app          | http://localhost:3000                | –                               |
| API              | http://localhost:8080                | –                               |
| AI service       | http://localhost:8000/docs           | –                               |
| PostgreSQL       | `localhost:5432` / db `app`          | `POSTGRES_USER` / `POSTGRES_PASSWORD` |
| Redis            | `localhost:6379`                     | `REDIS_PASSWORD`                |
| MinIO API        | http://localhost:9000                | `MINIO_ROOT_USER` / `MINIO_ROOT_PASSWORD` |
| MinIO Console    | http://localhost:9001                | same as above                   |
| Mailpit inbox    | http://localhost:8025                | –                               |
| SMTP             | `localhost:1025`                     | no auth                         |

## Data

Named volumes `postgres_data`, `redis_data` and `minio_data` persist data.
`docker compose down -v` deletes them — that also re-runs
`postgres/init/01-init.sql` on the next start.

## Troubleshooting

- **MinIO image cannot be pulled** — upstream `minio/minio` and `minio/mc` were
  archived: their Docker Hub repositories were deleted in September 2026 and
  quay.io stopped serving anonymous pulls. This stack therefore pins the
  community-maintained fork (`pgsty/silo`, `pgsty/mc`), which is drop-in
  compatible — same `server /data` command, S3 API, console, `MINIO_ROOT_*`
  variables and on-disk format. Change `MINIO_IMAGE` / `MC_IMAGE` in `.env` to
  use a different tag or a mirror.
- **Port already in use** — change the matching `*_PORT` value in `infra/.env`.
- **MinIO init failed** — check `docker compose logs minio-init`; credentials
  must match the `minio` service.
- **App cannot reach a service** — containers use the compose service names
  (`postgres`, `redis`, `minio`, `mailpit`), not `localhost`.
