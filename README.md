# NetScope

NetScope is a self-hosted network availability and incident-monitoring console. It checks only HTTP/HTTPS and TCP endpoints explicitly registered by an operator, persists real check results in PostgreSQL, and derives the dashboard and incident lifecycle from those records. A fresh deployment has no seeded targets or synthetic metrics: the dashboard remains empty until targets are added and checks run.

> **Deployment boundary:** NetScope is a single-operator deployment with one administrator account, authenticated REST and STOMP access, CSRF protection, and server-side 30-minute idle sessions. It does not provide multi-user roles or an external identity provider. Keep it on a trusted network or behind TLS and an authenticated reverse proxy/VPN; do not expose the plain local Compose deployment directly to the public Internet.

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
| API | Java 21, Spring Boot 3.3, Spring MVC, Spring Data JPA, Bean Validation, Spring Security, STOMP/WebSocket, Spring Actuator |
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

Start PostgreSQL 16 and create a dedicated local database/role. Set `DATABASE_URL`, `DATABASE_USER`, and `DATABASE_PASSWORD` in your shell. There is no default password. Flyway migrates the schema at startup and Hibernate uses `ddl-auto=validate`; it never creates or drops tables automatically.

### 2. Configure the first administrator and start the API

On a clean database, set a unique bootstrap username and password of at least 16 characters. These are used only to create the initial BCrypt-hashed administrator. Startup fails closed when the users table is empty and bootstrap values are missing. Once the account exists, changing/removing the bootstrap environment values does not reset its password.

```bash
export DATABASE_URL='jdbc:postgresql://localhost:5432/netscope'
export DATABASE_USER='netscope'
export DATABASE_PASSWORD='your-unique-database-secret'
export NETSCOPE_ADMIN_USERNAME='operator'
export NETSCOPE_ADMIN_PASSWORD='a-unique-passphrase-of-16-chars-or-more'
export NETSCOPE_ALLOWED_ORIGINS='http://localhost:5173,http://127.0.0.1:5173'
export NETSCOPE_COOKIE_SECURE=false # local HTTP only; set true behind HTTPS in production
cd backend
mvn spring-boot:run
```

If the admin has already been bootstrapped in an existing database, the two `NETSCOPE_ADMIN_*` variables are no longer required. The server uses an opaque, HttpOnly session cookie with a 30-minute idle timeout, BCrypt password hashes, and CSRF tokens for unsafe REST methods. The administrator can rotate the password in **Settings** after signing in.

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
# Set DATABASE_PASSWORD and, for a clean database, a unique NETSCOPE_ADMIN_USERNAME
# plus NETSCOPE_ADMIN_PASSWORD (at least 16 characters) in .env before starting.
docker compose up --build
```

Open `http://localhost:3000`. Compose runs PostgreSQL, waits for its health check before starting the API, waits for the API health endpoint before starting Nginx, and keeps database files in the `postgres_data` volume. The database port is bound to `127.0.0.1` only; the backend is internal to the Compose network. Stop with `docker compose down`; use `docker compose down -v` only if you intentionally want to remove persisted monitoring data.

### Environment variables

| Variable | Default | Description |
| --- | --- | --- |
| --- | --- | --- |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/netscope` | JDBC URL (Compose uses host `db`) |
| `DATABASE_USER` | `netscope` | PostgreSQL role |
| `DATABASE_PASSWORD` | **required for Compose** | Unique database secret; never commit `.env` |
| `NETSCOPE_ADMIN_USERNAME` | empty | Required with the password on the first start of a clean database |
| `NETSCOPE_ADMIN_PASSWORD` | empty | First-run administrator password; minimum 16 characters; hashed with BCrypt and not reset on later starts |
| `NETSCOPE_COOKIE_SECURE` | `false` | Set `true` when served over HTTPS; only false for local HTTP development |
| `NETSCOPE_ALLOWED_ORIGINS` | Explicit local origins | Comma-separated exact HTTP(S) origins allowed for credentialed API CORS and `/ws`; no wildcard accepted |
| `SERVER_PORT` | `8080` | Spring server port |
| `WEB_BIND` | `127.0.0.1` | Host interface to publish the SPA on; keep loopback unless a trusted TLS/auth proxy fronts it |
| `WEB_PORT` | `3000` | Host port for Nginx |
| `DB_PORT` | `5432` | Host loopback port for PostgreSQL |
| `NETSCOPE_ALLOW_PRIVATE` | `false` | Permits private/loopback destinations only when deliberately enabled for a trusted network |
| `MONITOR_MAX_CONCURRENCY` | `12` | Maximum simultaneous scheduled/manual checks |
| `MONITOR_SCHEDULER_DELAY_MS` | `5000` | Delay between scheduler scans |

## REST API

After signing in, interactive OpenAPI documentation is available at `http://localhost:8080/swagger-ui.html` in local mode (or through the backend service). JSON OpenAPI is at `/v3/api-docs`; both are protected.

| Method | Path | Behavior |
| --- | --- | --- |
| `GET` | `/api/auth/csrf` | Initialize CSRF cookie/token before a session or unsafe request |
| `POST` | `/api/auth/login` | Authenticate the bootstrap administrator and create a session |
| `GET` | `/api/auth/me` | Current authenticated administrator/session check |
| `POST` | `/api/auth/logout` | Invalidate the server-side session and cookies |
| `POST` | `/api/auth/password` | Verify current password and rotate administrator password |
| `GET` | `/api/targets` | Paginated `q`, `type`, `status`, `sort`, `direction` filtering |
| `GET` | `/api/targets/{id}` | Target detail |
| `POST` | `/api/targets` | Create an HTTP or TCP target |
| `PUT` | `/api/targets/{id}` | Update target configuration |
| `DELETE` | `/api/targets/{id}` | Permanently delete the target and cascade all its monitoring history and incidents; UI requires explicit confirmation |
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

### Authentication and session security

`POST /api/auth/login` accepts JSON credentials. `GET /api/auth/csrf` provides the CSRF cookie/token; the SPA sends its token in `X-XSRF-TOKEN` for every state-changing REST request. Successful login creates a server-side `JSESSIONID` session (HttpOnly, SameSite=Lax, 30-minute idle timeout); no JWT, signing key, default account, or browser-stored password is used. `NETSCOPE_COOKIE_SECURE=true` marks cookies Secure and should be enabled whenever the app is behind HTTPS. `POST /api/auth/logout` invalidates the session. `GET /api/auth/me` supports session restoration; on 401 the SPA returns to sign-in. Only the initial administrator role is supported.

A clean database requires `NETSCOPE_ADMIN_USERNAME` and a unique `NETSCOPE_ADMIN_PASSWORD` (at least 16 characters) at startup. The password is BCrypt-hashed and the bootstrap values are ignored once any user exists. Rotate the account password in Settings and remove the bootstrap variables from the deployment environment afterwards. `/actuator/health` is the only public actuator endpoint and reveals no component details. All monitoring, settings, OpenAPI, and WebSocket endpoints require an authenticated administrator.

### WebSocket events

Connect with an authenticated session and the CSRF token in the STOMP `CONNECT` header to `/ws`, subscribe to:

- `/topic/results` — a result record was committed.
- `/topic/targets` — a target's current DTO changed.
- `/topic/status` — a target transitioned status (`targetId`, `previousStatus`, `status`, `at`).
- `/topic/incidents` — an incident was created or resolved (`type`, `incident`).

The frontend reconnects automatically and invalidates REST queries after receiving an event or reconnecting, so missed events do not replace the authoritative REST state. `NETSCOPE_ALLOWED_ORIGINS` is a comma-separated exact origin allowlist shared by credentialed API CORS and WebSocket handshakes; the default contains only local Vite/Compose origins. Wildcards are rejected at startup. Production deployments must configure their explicit HTTPS origin(s). Cross-origin browser API clients must use credentialed requests; the normal Vite and production reverse-proxy paths remain same-origin. Spring Security requires a valid authenticated session and CSRF token on STOMP CONNECT, authorizes subscriptions to the four monitoring topics, and denies all other client messages.

## Data model

- `monitored_target`: HTTP/TCP configuration, enabled state, current status, and last-check summary; unique partial indexes prevent duplicate URL or TCP endpoint configurations.
- `monitoring_result`: immutable result history, indexed by target and check time.
- `incident`: outage lifecycle linked to a target; one active incident is maintained by service transition logic.
- `users` and `authorities`: additive Spring Security administrator/session identity schema introduced by Flyway V2; passwords are BCrypt hashes, never plaintext.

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

Backend unit tests cover network safety, target validation, bounded/concurrent check behavior, local HTTP/TCP check behavior, result/status transitions, incident creation/recovery, and dashboard calculations. When `NETSCOPE_POSTGRES_TESTS=true`, PostgreSQL-backed tests exercise missing/empty/case-insensitive target search, type/status filters, pagination, session login, protected endpoints, public health, anonymous WebSocket rejection, authenticated event delivery, manual checks, and reconnects. CI supplies a disposable PostgreSQL 16 service named `netscope_test`; tests never reset a user database. Its final auth smoke test starts the backend plus Vite and verifies the cookie-jar CSRF/login/session flow directly and through the proxy. HTTP/TCP fixtures connect only to local loopback; no public website is contacted. Frontend tests cover dashboard empty states, target form behavior, explicit incident resolution labels, login/CSRF, 401 session expiry, and session gating. The CI workflow runs Java 21 Maven verification, frontend typecheck/tests/build, and both container builds.

## Known limitations

- This is a single-administrator MVP; multi-user role management, account recovery, and external identity-provider integration are not implemented. Keep it behind a trusted boundary.
- There is no result retention policy or database partitioning; high-frequency, long-lived deployments need an operational retention plan.
- Charts are bounded to the latest 500 records per selected time range; high-volume 30-day visualization is intentionally not a full-resolution export.
- Health semantics are status/connectivity-only. Response body validation, custom request headers, alert delivery, and target groups are not implemented.
- DNS resolver calls use the host JVM resolver and cannot be forcibly timed out by Java's socket timeout alone.
- PostgreSQL integration tests/Testcontainers are not part of this MVP yet; run Compose against a disposable database to verify migrations before production use.
