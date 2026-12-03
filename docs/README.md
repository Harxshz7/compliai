# docs

Documentation for the monorepo.

| Document                    | Contents                                        |
| --------------------------- | ----------------------------------------------- |
| [architecture.md](architecture.md) | Services, ports, data flow and conventions |
| [../README.md](../README.md)       | Repository overview and quick start        |
| [../infra/README.md](../infra/README.md) | Local stack, ports and credentials   |

## Conventions

- Every app lives in its own folder with a `Dockerfile` and a `README.md`.
- Every app exposes `GET /health` returning `200` with `{"status":"ok", ...}`.
- Configuration comes from environment variables; defaults live in
  `infra/.env.example`.
- The root `Makefile` is the only supported entry point for the whole stack.

## Adding a service

1. Create `<service>/` with a `Dockerfile`, README and `/health` endpoint.
2. Add it to `infra/docker-compose.yml` (build context `../<service>`).
3. Add its variables to `infra/.env.example`.
4. If it exposes HTTP, add it to `infra/wait-for-health.sh`.
5. Document it in this folder.
