# NetScope

NetScope is a self-hosted network availability and incident-monitoring console. It checks only HTTP/HTTPS and TCP endpoints explicitly registered by an operator, persists real check results in PostgreSQL, and derives the dashboard and incident lifecycle from those records. A fresh deployment has no seeded targets or synthetic metrics: the dashboard remains empty until targets are added and checks run.

> **Deployment boundary:** the current MVP is a single-operator application and does not implement user accounts or API authentication. Keep it on a trusted network or behind an authenticated reverse proxy/VPN. Do not expose it directly to the public Internet.

## Features

- HTTP/HTTPS (`GET` or `HEAD`) and TCP host/port target CRUD, enable/disable, and manual checks.
- Scheduled checks, bounded worker pool/queue, per-target overlap prevention, configured connect/request timeouts, and a global concurrency ceiling.
- Persisted current status, response duration, HTTP status, sanitized failure category, and check timestamp.
- Automatic incident creation on a transition to unavailable and resolution after a successful check; repeated failures do not create duplicate active incidents.
- Dashboard status counts, sampled availability, successful-check response averages, status distribution, recent results, and range-filtered charts.
- Paginated/searchable/filterable/sortable target inventory; paginated target history; incident filtering and details.
- STOMP over WebSocket events with browser reconnect and REST-query refresh after an event.
- Responsive React console with light/dark themes, validation, confirmation before deletion, loading/error/empty states, and OpenAPI docs.
- PostgreSQL migrations, Docker Compose, and CI workflow.

## Stack

| Area | Technologies |
| --- | --- |
| API | Java 21, Spring Boot 3.3, Spring MVC, Spring Data JPA, Bean Validation, STOMP/WebSocket, Spring Actuator |
| Persistence | PostgreSQL 16, Flyway migrations, Hibernate schema validation |
| Web | React 18, TypeScript, Vite 8, React Router 7, TanStack Query, Recharts, STOMP.js |
| Delivery | Docker Compose, Nginx, GitHub Actions |

## Architecture

```text
Browser (React / TanStack Query) ── REST + STOMP ── Nginx
                                                       │
                                                       ▼
                                        Spring Boot API / scheduler
                                        ├── Target and incident services
                                        ├── Bounded network-check workers
                                        ├── HTTP/TCP probes + destination policy
                                        ├── Result writer / WebSocket publisher
                                        └── JPA repositories ───────── PostgreSQL
```

The API is layered under `backend/src/main/java/com/netscope`: controllers, DTOs, services, persistence models/repositories, monitoring, WebSocket and configuration. Database schema changes are under `backend/src/main/resources/db/migration`. The SPA is under `frontend/src` (`pages`, `components`, and `lib`).

### Monitoring execution

A five-second scheduler tick scans enabled target configurations and submits only targets whose persisted interval has elapsed. A bounded fixed-size worker pool (`MONITOR_MAX_CONCURRENCY`, default 12) and a bounded 128-item queue prevent unbounded work; the scheduler skips already-running target IDs. Manual checks share a semaphore and per-target in-flight guard. Saturated manual requests return HTTP 429; an overlapping check for the same target returns 409.

The network probe runs outside the result-write transaction. The writer reloads the target, writes a `MonitoringResult`, updates current status, manages the active `Incident`, and publishes events after commit. HTTP requests use an explicit socket connected to a previously resolved and validated IP (including TLS hostname verification/SNI), support only GET/HEAD, inspect response headers/status only, and never follow redirects. TCP probes connect to an approved resolved address. A failed target is a normal result, not an application failure.

### Availability calculation

The summary's last-24-hour availability is `number of successful persisted checks / all persisted checks in that window × 100`. It is check-sample-weighted (a target checked more often contributes more samples). With no checks, the API reports zero samples and a numeric zero; the UI renders availability as `—` rather than implying 100%. Response average uses successful persisted checks only. Target up/down/unknown counts are for enabled targets; total configured targets includes disabled targets. Target and dashboard chart endpoints return at most the latest 500 actual records in the selected range for bounded response sizes; target history itself is paginated. No missing interval is counted as success.

## Requirements

- Java 21 and Maven 3.9+ for backend development.
- Node.js 22+ and npm for frontend development.
- Docker Engine and Docker Compose v2 for the containerized stack.

## Local development

### 1. PostgreSQL

Start a local PostgreSQL 16 instance and create a database/user. For example, set `DATABASE_URL`, `DATABASE_USER`, and `DATABASE_PASSWORD` in your shell. The backend uses Flyway on startup and Hibernate `ddl-auto=validate`; it does not create production schema from entities.

### 2. Start the API

```bash
cd backend
mvn spring-boot:run
```

Defaults target `jdbc:postgresql://localhost:5432/netscope` with user/password `netscope`. Override with environment variables:

```bash
DATABASE_URL=jdbc:postgresql://localhost:5432/netscope \
DATABASE_USER=netscope DATABASE_PASSWORD='your-local-password' \
NETSCOPE_ALLOW_PRIVATE=false mvn spring-boot:run
```

### 3. Start the web app

In a second terminal:

```bash
cd frontend
npm ci
npm run dev
```

Vite serves the SPA on port 5173 and proxies `/api` and `/ws` to `http://localhost:8080` for local development. Browser code always uses same-origin relative API and WebSocket paths.

## Docker Compose

From the repository root:

```bash
cp .env.example .env
# Replace DATABASE_PASSWORD with a unique local secret before starting.
docker compose up --build
```

Open `http://localhost:3000`. Compose runs PostgreSQL, waits for its health check before starting the API, waits for the API health endpoint before starting Nginx, and keeps database files in the `postgres_data` volume. The database port is bound to `127.0.0.1` only; the backend is internal to the Compose network. Stop with `docker compose down`; use `docker compose down -v` only if you intentionally want to remove persisted monitoring data.

### Environment variables

| Variable | Default | Description |
| --- | --- | --- |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/netscope` | JDBC URL (Compose overrides host to `db`) |
| `DATABASE_USER` | `netscope` | PostgreSQL role |
| `DATABASE_PASSWORD` | `netscope` locally; required by Compose | Database password; provide a unique value in `.env` |
| `SERVER_PORT` | `8080` | Spring server port |
| `WEB_BIND` | `127.0.0.1` | Host interface to publish the SPA on (keep loopback unless a trusted proxy fronts it) |
| `WEB_PORT` | `3000` | Host port for the Nginx SPA |
| `DB_PORT` | `5432` | Host loopback port for PostgreSQL |
| `NETSCOPE_ALLOW_PRIVATE` | `false` | Explicitly permits private/loopback targets; use only on a trusted local deployment |
| `MONITOR_MAX_CONCURRENCY` | `12` | Maximum simultaneous scheduled/manual checks |
| `MONITOR_SCHEDULER_DELAY_MS` | `5000` | Delay between scheduler scans |

## REST API

Interactive OpenAPI documentation is available at `http://localhost:8080/swagger-ui.html` in local mode (or through the backend service). JSON OpenAPI is at `/v3/api-docs`.

| Method | Path | Behavior |
| --- | --- | --- |
| `GET` | `/api/targets` | Paginated `q`, `type`, `status`, `sort`, `direction` filtering |
| `GET` | `/api/targets/{id}` | Target detail |
| `POST` | `/api/targets` | Create an HTTP or TCP target |
| `PUT` | `/api/targets/{id}` | Update target configuration |
| `DELETE` | `/api/targets/{id}` | Delete target and cascade its history/incidents |
| `PATCH` | `/api/targets/{id}/enabled` | Body: `{"enabled":true}` |
| `POST` | `/api/targets/{id}/check` | Request an immediate check (bounded; 409/429 on contention) |
| `GET` | `/api/targets/{id}/history` | Paginated checks, `range=1h\|24h\|7d\|30d` |
| `GET` | `/api/targets/{id}/availability` | Actual check availability points, selected range |
| `GET` | `/api/targets/{id}/response-times` | Actual response-time points, selected range |
| `GET` | `/api/dashboard/summary` | Persisted target/result/incident-derived totals |
| `GET` | `/api/dashboard/activity` | Up to 30 latest persisted checks in the last day |
| `GET` | `/api/dashboard/availability` | Actual check points, selected range |
| `GET` | `/api/dashboard/response-times` | Actual successful-check durations, selected range |
| `GET` | `/api/incidents` | Paginated incident list, optional `status` or `targetId` |
| `GET` | `/api/incidents/{id}` | Incident detail |
| `GET` | `/api/incidents/target/{targetId}` | Paginated incident history for a target |

Target page size is capped at 100; history page size at 200. Error responses use a JSON error object and do not expose internal exception traces. Target input bounds are enforced in the API as well as the UI.

### WebSocket events

Connect with STOMP to `/ws`, subscribe to:

- `/topic/results` — a result record was committed.
- `/topic/targets` — a target's current DTO changed.
- `/topic/status` — a target transitioned status (`targetId`, `previousStatus`, `status`, `at`).
- `/topic/incidents` — an incident was created or resolved (`type`, `incident`).

The frontend reconnects automatically and invalidates REST queries after receiving an event, so missed events do not replace the authoritative REST state.

## Data model

- `monitored_target`: HTTP/TCP configuration, enabled state, current status, and last-check summary; unique partial indexes prevent duplicate URL or TCP endpoint configurations.
- `monitoring_result`: immutable result history, indexed by target and check time.
- `incident`: outage lifecycle linked to a target; one active incident is maintained by service transition logic.

Target deletion cascades to its result and incident rows. Flyway `V1__initial_schema.sql` defines the initial schema and indexes.

## Network safety

Targets must be explicitly created; the product does not scan networks or ranges. URL schemes are limited to HTTP/HTTPS, embedded credentials and fragments are rejected, redirects are disabled, DNS answers are checked for loopback/private/link-local/reserved destinations by default, and the actual HTTP/TCP socket connects to the validated resolved address. HTTP TLS uses the configured host for SNI and certificate-name verification. Connection/request timeouts, safe error summaries, bounded concurrency, duplicate checks, and no user-controlled headers reduce SSRF and resource risks.

`NETSCOPE_ALLOW_PRIVATE=true` is a deliberate trusted-network exception for local development and internal monitoring, and disables the private-address block. It is not an authentication mechanism. DNS lookup itself uses the JVM/system resolver; a platform-level DNS resolver stall is not cancellable by the socket timeout, so restrict deployment egress and monitor the worker pool. This MVP does not include authentication, per-user authorization, notification delivery, TLS termination, retention/compaction, or arbitrary response-body/JSON health assertions. Use a trusted network and/or authenticated reverse proxy; do not publish the API directly.

## Testing and quality checks

```bash
# Backend (Java 21 + Maven required)
mvn -f backend/pom.xml clean verify

# Frontend
cd frontend
npm ci
npm run typecheck
npm test
npm run build
npm audit

# Compose (Docker Compose v2 required)
docker compose config
```

Backend unit tests cover network safety, target validation, local HTTP/TCP check behavior, result/status transitions, incident creation/recovery, and dashboard calculations. HTTP test fixtures bind only to local loopback; no public website is contacted. Frontend tests cover data-derived dashboard values/empty states and target protocol form behavior. The CI workflow runs backend Maven verification, frontend typecheck/tests/build, and both container builds.

## Known limitations

- This is a single-operator MVP without login, role-based access control, or API authorization. Keep it behind a trusted boundary.
- There is no result retention policy or database partitioning; high-frequency, long-lived deployments need an operational retention plan.
- Charts are bounded to the latest 500 records per selected time range; high-volume 30-day visualization is intentionally not a full-resolution export.
- Health semantics are status/connectivity-only. Response body validation, custom request headers, alert delivery, and target groups are not implemented.
- DNS resolver calls use the host JVM resolver and cannot be forcibly timed out by Java's socket timeout alone.
- PostgreSQL integration tests/Testcontainers are not part of this MVP yet; run Compose against a disposable database to verify migrations before production use.
