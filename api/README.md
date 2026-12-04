# api

Spring Boot 3 · Java 21 · Maven.

## Requirements

- JDK 21
- Maven 3.9+ (or the `mvnw` wrapper from `mvn wrapper:wrapper`)

## Local development

```bash
cd api
mvn spring-boot:run
```

The service listens on http://localhost:8080.

## Build and run the jar

```bash
mvn clean package
java -jar target/api.jar
```

## Health check

```bash
curl -i http://localhost:8080/health
# HTTP/1.1 200
# {"status":"ok","service":"api","timestamp":"..."}
```

## Docker

```bash
docker build -t monorepo-api .
docker run --rm -p 8080:8080 monorepo-api
```

Or start it with the rest of the stack from the repository root:

```bash
make up
```

## Configuration

| Variable | Default | Description                  |
| -------- | ------- | ---------------------------- |
| `PORT`   | `8080`  | HTTP port (Spring `server.port`) |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5432/app` | JDBC URL |
| `SPRING_DATASOURCE_USERNAME` | `postgres` | Database user |
| `SPRING_DATASOURCE_PASSWORD` | `postgres` | Database password |

Additional Spring settings can be supplied as `SPRING_*` environment variables,
for example `SPRING_PROFILES_ACTIVE=prod`.

## Database and migrations

Flyway owns the schema. Migrations live in
`src/main/resources/db/migration`, run automatically on startup, and
`spring.jpa.hibernate.ddl-auto=validate` fails the boot if an entity drifts from
what the migrations created.

`V1__initial_schema.sql` creates `tenants`, `users`, `roles`, `user_roles`,
`businesses` and `audit_logs`. Every table except `tenants` carries an indexed
`tenant_id` foreign key, `roles` is seeded with the five system roles, and
triggers make `audit_logs` append-only (UPDATE, DELETE and TRUNCATE are all
rejected).

Postgres must be reachable before the app starts: `make up` from the repository
root, or start just the database with
`docker compose -f infra/docker-compose.yml --env-file infra/.env up -d postgres`.

## Layout

```
src/main/java/com/example/api/
  ApiApplication.java          entry point
  health/HealthController.java GET /health
  tenant/                      Tenant + repository
  user/                        AppUser, Role, UserRole + repositories
  business/                    Business + repository
  audit/                       AuditLog + repository
src/main/resources/
  application.yml
  db/migration/V1__initial_schema.sql
```
