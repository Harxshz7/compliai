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
| `JWT_SECRET` | dev-only value | HS256 key, at least 32 bytes. Set outside dev |
| `JWT_ACCESS_TTL` | `PT15M` | Access-token lifetime |
| `JWT_REFRESH_TTL` | `P7D` | Refresh-token lifetime |
| `AUTH_RATE_LIMIT_MAX_REQUESTS` | `20` | `/auth/*` requests per client per window |
| `CORS_ORIGINS` | `http://localhost:3000,http://127.0.0.1:3000` | Comma-separated browser origins allowed to call the API |
| `AUTH_RATE_LIMIT_WINDOW` | `PT1M` | Rate-limit window |
| `SMTP_HOST` | `localhost` | SMTP host (`mailpit` inside Compose) |
| `SMTP_PORT` | `1025` | SMTP port |
| `SMTP_FROM` | `no-reply@example.test` | From address for notification emails |
| `PUBLIC_BASE_URL` | `http://localhost:8080` | Base URL used in email links (application, unsubscribe) |
| `NOTIFICATION_DISPATCH_INTERVAL_MS` | `2000` | Delivery worker poll interval |
| `NOTIFICATION_MAX_ATTEMPTS` | `5` | Max send attempts before a delivery is FAILED |
| `NOTIFICATION_RETRY_BASE_DELAY` | `PT30S` | First retry delay; doubles per attempt |
| `NOTIFICATION_RETRY_MAX_DELAY` | `PT1H` | Retry backoff cap |
| `WHATSAPP_ENABLED` | `false` | Feature flag for the WhatsApp Cloud API channel |
| `WHATSAPP_ACCESS_TOKEN` | empty | Meta Cloud API access token |
| `WHATSAPP_PHONE_NUMBER_ID` | empty | Meta Cloud API phone-number id |

Additional Spring settings can be supplied as `SPRING_*` environment variables,
for example `SPRING_PROFILES_ACTIVE=prod`.

## Authentication

Stateless JWT auth. Except for `POST /auth/register`, `POST /auth/login`,
`POST /auth/refresh` and `GET /health`, every request needs
`Authorization: Bearer <access-token>`.

| Method | Path            | Notes                                                        |
| ------ | --------------- | ------------------------------------------------------------ |
| POST   | `/auth/register` | Creates a tenant and its first user, granted `BUSINESS_OWNER` |
| POST   | `/auth/login`    | Email + password, returns an access and refresh token        |
| POST   | `/auth/refresh`  | Rotates the refresh token and returns a new pair             |
| POST   | `/auth/logout`   | Revokes the supplied refresh token (204)                     |
| GET    | `/me`            | Current user, tenant and roles                               |

- Access tokens live 15 minutes, refresh tokens 7 days.
- Refresh tokens are opaque random values stored as SHA-256 hashes. Every
  refresh revokes the presented token; replaying a revoked token is treated as
  theft and revokes all of that user's sessions.
- Passwords are hashed with Argon2.
- Role checks use `@PreAuthorize` (`ROLE_BUSINESS_OWNER`, `ROLE_COMPLIANCE_MANAGER`,
  `ROLE_OFFICER`, `ROLE_DEPT_HEAD`, `ROLE_ADMIN`).
- `/auth/*` is rate limited per client address.

## Businesses

The business endpoints are limited to `BUSINESS_OWNER` and `ADMIN` via
`@PreAuthorize`, and every query carries the tenant predicate, so a caller never
sees another tenant's rows.

| Method | Path                 | Notes                                                     |
| ------ | -------------------- | --------------------------------------------------------- |
| GET    | `/businesses`        | Businesses of the caller's tenant, ordered by name         |
| GET    | `/businesses/options`| Dropdown values for legal type, sector and turnover band  |
| GET    | `/businesses/{id}`   | One profile; another tenant's id returns 404              |
| POST   | `/businesses`        | Creates a draft (201); `"complete": true` activates it   |
| PUT    | `/businesses/{id}`   | Saves wizard progress or edits a profile                  |

### Onboarding drafts

A business is created as `DRAFT` and carries `onboardingStep` (1-5), so the
wizard can save after each step and resume where the user stopped. `PUT` never
downgrades an `ACTIVE` profile, and sending `"complete": true` validates the
whole profile before switching `status` to `ACTIVE`.

### Registration validation

`gstin`, `pan` and `udyamNo` are optional, but when present they are normalised
to upper case and checked:

- **GSTIN** — structure (`^\d{2}[A-Z]{5}\d{4}[A-Z][1-9A-Z]Z[0-9A-Z]$`) plus the
  trailing base-36 check character, and its embedded PAN must match `pan`.
- **PAN** — `^[A-Z]{5}[0-9]{4}[A-Z]$`; PAN has no published checksum.
- **Udyam** — `^UDYAM-[A-Z]{2}-\d{2}-\d{7}$`.

Errors are returned as `400 {"error":"validation_failed","message":…,"fields":{"gstin":"…"}}`,
which the web client attaches to the matching inputs.

### Tenant isolation

`JwtAuthenticationFilter` puts the token's tenant in `TenantContext` for the
request. `TenantAwareJpaTransactionManager` enables the Hibernate
`tenantFilter` on every transaction, so repository queries only see that
tenant's rows. Because Hibernate does not apply filters to by-id loads,
`TenantScopedRepository.findById` also requires a tenant context and adds the
predicate explicitly.

## Reminders and calendar

The `reminder` package plans due dates and renewals in **Asia/Kolkata**:

- Rule validity: an open checklist item's `due_date` (computed from the day
  the item was created plus the rule's `due_days` when it is missing).
- Document expiry: an ACTIVE document's `expiry_date` is its renewal date.

Each source gets reminders at **30, 15, 7 and 1 days** before the date, but
only when the reminder date is today or later in Asia/Kolkata. Rows live in
`reminders` and are unique on tenant, source, due date and lead time, so a
repeat run never adds a duplicate. A closed checklist item or a document that
is no longer ACTIVE loses its reminders.

`ReminderScheduler` runs daily at midnight Asia/Kolkata (`REMINDERS_CRON`).

| Endpoint | Roles | Purpose |
| -------- | ----- | ------- |
| `GET /reminders?from=&to=` | `BUSINESS_OWNER`, `ADMIN` | Reminders between two `remind_on` dates |
| `POST /reminders/run` | `BUSINESS_OWNER`, `ADMIN` | Plan the current tenant now |
| `GET /calendar/events?from=&to=` | `BUSINESS_OWNER`, `ADMIN` | Due dates and renewals with a status (`OVERDUE`, `DUE_TODAY`, `DUE_SOON`, `UPCOMING`, `COMPLETED`) |
| `GET /calendar.ics?from=&to=` | `BUSINESS_OWNER`, `ADMIN` | iCal export of the same events |

## Notifications

The `notification` package sends one notification per recipient and stores a
delivery row per channel. Channels implement `NotificationChannel`:

- **EMAIL** — SMTP via `JavaMailSender`; HTML templates live in
  `src/main/resources/templates/notifications/email`. In Docker, Mailpit
  captures mail at http://localhost:8025.
- **WHATSAPP** — Meta Cloud API adapter, only registered when
  `WHATSAPP_ENABLED=true`; otherwise WhatsApp deliveries are marked `SKIPPED`.
- **IN_APP** — the notification row itself, shown by the bell in the web header.

Domain events create notifications:

- `ReminderPlanner` publishes the reminders due today after each run
  (`POST /reminders/run` or the daily scheduler).
- `WorkflowEngine` transitions publish `WorkflowTransitionEvent`; moves to
  `QUERY_RAISED` use the `QUERY_RAISED` event type and other moves use
  `STATUS_CHANGE`. The application creator is notified.

`NotificationDispatcher` polls due deliveries, retries failures with
exponential backoff, and records `attempts`, `lastError`, `sentAt` and
`providerMessageId`. Every email carries an unsubscribe link (and RFC 8058
one-click headers) that turns EMAIL off for that event type.

| Method | Path | Notes |
| ------ | ---- | ----- |
| GET | `/notifications` | Caller's in-app inbox with per-channel delivery status |
| GET | `/notifications/unread-count` | `{"count": n}` for the bell badge |
| POST | `/notifications/{id}/read` | Marks one notification read (204) |
| POST | `/notifications/read-all` | Marks all read (204) |
| GET | `/notifications/preferences` | Per-event/per-channel switches and phone |
| PUT | `/notifications/preferences` | Update switches and optional `phone` |
| GET | `/notifications/deliveries` | `ADMIN`: delivery log for the tenant |
| GET/POST | `/notifications/unsubscribe` | Public token link from email |

Defaults enable EMAIL and IN_APP for every event type; WHATSAPP is off until
the user enables it and the feature flag is on.

## Tests

```bash
mvn test
```

The integration tests boot the app against PostgreSQL 16 via Testcontainers.
When no Docker daemon is available they start an embedded PostgreSQL instead
and run the same assertions.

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
