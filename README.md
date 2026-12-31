<div align="center">

<img src="assets/readme-header.svg" alt="Animated Distributed Snippet Service banner with a quick-start command, Create, Version, Find, and Share labels, and a connected Create-to-Share workflow." width="100%" />

</div>

Keep the small things worth reusing: a query, a configuration fragment, a function you always look up twice. **Distributed Snippet Service** gives those fragments a home, preserves their revisions, and makes sharing an explicit choice.

<p align="center"><em>Create with care. Keep the history. Share with intent.</em></p>

<h2 id="01-start-here">
  <img src="assets/readme-heading-01.svg" alt="01 Quick start" width="100%" />
</h2>

The local stack has two parts: Compose runs the API and data services; Vite runs the browser app in a separate terminal.

<p align="center">
  <img src="assets/readme-local-start.svg" alt="Two terminal cards for Distributed Snippet Service: start the API, PostgreSQL, and Redis with Docker Compose, then run the frontend with npm and open localhost port 5173." width="100%" />
</p>

### Requirements

| Setup path | You need |
| --- | --- |
| Compose API + data services | Docker Engine and the Compose plugin |
| Frontend | Node.js 20+ and npm 9+ |
| Direct backend run | JDK 21+, Maven 3.9+, PostgreSQL 15+, and Redis 7+ |

The container build supplies Java and Maven inside Docker; they are not needed on the host for the Compose path.

### Start the local stack

The CodeSnap-style card above shows both terminal sequences. Run its Compose panel from the repository root first, then use the frontend panel in a second terminal.

Open <http://localhost:5173>. Vite sends `/api` requests to the API on port `8080`. Compose does **not** start the frontend.

<table align="center">
  <thead>
    <tr><th align="left">Local service</th><th align="left">Address</th></tr>
  </thead>
  <tbody>
    <tr><td align="left">Frontend</td><td align="left"><a href="http://localhost:5173"><code>http://localhost:5173</code></a></td></tr>
    <tr><td align="left">API</td><td align="left"><a href="http://localhost:8080"><code>http://localhost:8080</code></a></td></tr>
    <tr><td align="left">PostgreSQL</td><td align="left"><code>127.0.0.1:5432</code></td></tr>
    <tr><td align="left">Redis</td><td align="left"><code>127.0.0.1:6379</code></td></tr>
  </tbody>
</table>

Stop the foreground processes with **Ctrl+C** in their respective terminals.

> [!TIP]
> `GET /api/health` shows that the API responds. `GET /actuator/health/readiness` also checks PostgreSQL and Redis.

> [!IMPORTANT]
> Compose uses loopback port bindings and a local-only password fallback. Do not expose this stack publicly or carry the fallback into a deployment.

<h2 id="02-project-at-a-glance">
  <img src="assets/readme-heading-02.svg" alt="02 Service overview" width="100%" />
</h2>

<table align="center">
  <thead>
    <tr><th align="left">Piece</th><th align="left">Responsibility</th></tr>
  </thead>
  <tbody>
    <tr><td align="left">React + TypeScript</td><td align="left">Browser interface and API client</td></tr>
    <tr><td align="left">Java 21 / Spring Boot 3.4.5</td><td align="left">HTTP API, access rules, and application behavior</td></tr>
    <tr><td align="left">PostgreSQL</td><td align="left">Durable accounts, snippets, versions, and workspace records</td></tr>
    <tr><td align="left">Redis 7</td><td align="left">Expiring sessions, shared rate limits, and brief public-search caching</td></tr>
    <tr><td align="left">Flyway</td><td align="left">Applies versioned database migrations during API startup</td></tr>
    <tr><td align="left">OpenAPI 3.1</td><td align="left">API contract in <a href="openapi.yaml"><code>openapi.yaml</code></a></td></tr>
  </tbody>
</table>

This is a full-stack web application, not a hosted snippet catalog or a public API product. Personal snippets can be searched or shared by link; workspace snippets are limited to members.

### What it does

- Organizes snippets with language labels, tags, favorites, full-text search, and pagination.
- Keeps immutable versions, supports restoring an earlier version, and rejects stale concurrent edits with **409 Conflict**.
- Offers `PUBLIC`, `UNLISTED`, and `PRIVATE` visibility, optional snippet passwords, and fixed expiration choices.
- Shares private snippets through workspaces with owner, editor, and viewer roles.
- Tracks workspace membership and content changes in a member-visible activity feed.
- Serves a raw snippet as `text/plain` with `nosniff` and `no-store` headers.

<h2 id="03-request-path">
  <img src="assets/readme-heading-03.svg" alt="03 Request lifecycle" width="100%" />
</h2>

```mermaid
flowchart LR
    Browser["Browser<br/>React + TypeScript"] -->|"/api in development"| Vite["Vite proxy"]
    Vite --> API["Spring Boot API"]
    Browser -->|"/api in deployment"| Edge["HTTPS web host / reverse proxy"]
    Edge --> API
    API -->|durable records + migrations| PG[("PostgreSQL")]
    API -->|sessions, limits, short cache| Redis[("Redis")]
    API -->|JSON or text/plain| Browser

    classDef client fill:#dbeafe,stroke:#2563eb,color:#1e3a8a
    classDef service fill:#e0e7ff,stroke:#6366f1,color:#312e81
    classDef store fill:#ccfbf1,stroke:#0f766e,color:#134e4a
    class Browser,Vite,Edge client
    class API service
    class PG,Redis store
```

In development, `frontend/src/api.ts` calls the API through Vite. In deployment, the frontend is built as static files and served separately; the web host or reverse proxy routes `/api` to a private API listener. PostgreSQL is the source of truth. Redis holds short-lived or shared state, not the durable snippet records.

<h2 id="04-snippets-and-sharing">
  <img src="assets/readme-heading-04.svg" alt="04 Snippet lifecycle and sharing" width="100%" />
</h2>

### Visibility is a discovery rule

<table align="center">
  <thead>
    <tr><th align="left">Mode</th><th align="left">Listed in public search?</th><th align="left">Read access</th></tr>
  </thead>
  <tbody>
    <tr><td align="left"><code>PUBLIC</code></td><td align="left">Yes</td><td align="left">Anyone; an optional snippet password may still be required</td></tr>
    <tr><td align="left"><code>UNLISTED</code></td><td align="left">No</td><td align="left">Anyone with the direct link, subject to an optional password</td></tr>
    <tr><td align="left"><code>PRIVATE</code></td><td align="left">No</td><td align="left">Owner or authorized workspace members</td></tr>
  </tbody>
</table>

> [!NOTE]
> ~~Unlisted means private.~~ Unlisted snippets are link-accessible, not membership-protected. Use `PRIVATE` when access must be restricted to the owner or workspace members.

Password-protected reads send `X-Snippet-Password`. Snippets may have no expiration or expire after 1 hour, 1 day, 7 days, or 30 days.

### Workspace roles

```mermaid
flowchart TD
    Item["Snippet"] --> Type{"Personal or workspace?"}
    Type -->|Personal| Visibility{"Visibility"}
    Visibility --> Public["PUBLIC<br/>discoverable"]
    Visibility --> Unlisted["UNLISTED<br/>direct link"]
    Visibility --> Private["PRIVATE<br/>owner only"]
    Type -->|Workspace| Member["PRIVATE<br/>member access required"]
    Member --> Role{"Role"}
    Role --> Owner["OWNER<br/>manage workspace + membership"]
    Role --> Editor["EDITOR<br/>change snippets"]
    Role --> Viewer["VIEWER<br/>read snippets"]

    classDef decision fill:#e0e7ff,stroke:#6366f1,color:#312e81
    classDef shared fill:#dbeafe,stroke:#2563eb,color:#1e3a8a
    classDef member fill:#ccfbf1,stroke:#0f766e,color:#134e4a
    class Type,Visibility,Role decision
    class Public,Unlisted shared
    class Private,Member,Owner,Editor,Viewer member
```

<table align="center">
  <thead>
    <tr><th align="left">Capability</th><th align="left">Owner</th><th align="left">Editor</th><th align="left">Viewer</th></tr>
  </thead>
  <tbody>
    <tr><td align="left">Read workspace snippets and activity</td><td align="left">Yes</td><td align="left">Yes</td><td align="left">Yes</td></tr>
    <tr><td align="left">Create, edit, or delete workspace snippets</td><td align="left">Yes</td><td align="left">Yes</td><td align="left">No</td></tr>
    <tr><td align="left">Invite or manage members</td><td align="left">Yes</td><td align="left">No</td><td align="left">No</td></tr>
    <tr><td align="left">Transfer ownership or delete the workspace</td><td align="left">Yes</td><td align="left">No</td><td align="left">No</td></tr>
  </tbody>
</table>

Invitations go to existing usernames, expire after seven days, and grant no access until accepted. There is no email integration. Activity is visible to current members and returns up to the 50 newest events.

<h2 id="05-api-walkthrough">
  <img src="assets/readme-heading-05.svg" alt="05 API examples" width="100%" />
</h2>

Application endpoints live under `/api`; JSON fields use `camelCase`. After registration or login, pass the bearer token in `Authorization`.

<p align="center">
  <img src="assets/readme-api-request.svg" alt="A dark, blue-and-teal API code card showing a bearer-authenticated POST request to create a snippet with title, content, language, and unlisted visibility." width="100%" />
</p>

The card shows the route, bearer header, content type, and a representative payload. Use [`openapi.yaml`](openapi.yaml) for the complete request and response contract.

### Routes to know

| Use | Representative routes |
| --- | --- |
| Authentication | `POST /api/auth/register`, `/login`, `/logout`; `GET /api/auth/me` |
| Account | `PUT /api/auth/password`; `POST /api/auth/sessions/revoke`; `DELETE /api/auth/me` |
| Snippets | `GET/POST /api/snippets`; `GET/PUT/DELETE /api/snippets/{id}` |
| Search and favorites | `GET /api/snippets?q=&page=1&size=20`, `/mine`, `/favorites`; `POST/DELETE /api/snippets/{id}/favorite` |
| Raw text, links, history | `GET /api/snippets/{id}/raw`; `POST /api/snippets/{id}/rotate-link`; `/versions` and `/versions/{version}/restore` |
| Workspaces | `GET/POST /api/workspaces`; `GET/DELETE /api/workspaces/{workspaceId}` |
| Members and invitations | `/api/workspaces/{workspaceId}/members`; `/invitations`; `/api/workspaces/invitations/...` |
| Workspace data | `/api/workspaces/{workspaceId}/snippets`, `/activity`, `/transfer` |

`POST /api/workspaces/{workspaceId}/members` remains as a compatibility alias for creating a pending invitation; use `/invitations` in new clients. The complete contract is in [`openapi.yaml`](openapi.yaml).

### Request limits

| Field | Rule |
| --- | --- |
| `title` | 1-120 characters |
| `content` | Maximum 100,000 UTF-8 bytes |
| `language` | 1-32 letters, digits, `_`, `+`, `#`, `.` or `-` |
| `visibility` | `PUBLIC`, `UNLISTED`, or `PRIVATE`; workspace snippets must be `PRIVATE` |
| `password` | Optional; 4-72 UTF-8 bytes |
| `expiresIn` | `null`, `3600`, `86400`, `604800`, or `2592000` seconds |
| `tags` | At most 12; values are trimmed and normalized to lowercase |

On updates, `keepExpiration` preserves the current expiry and `clearPassword` removes a snippet password. Account passwords are 10-72 UTF-8 bytes. Search text is capped at 100 characters; pages default to 20 results and allow up to 50. API errors use `{"error":"..."}`.

<h2 id="06-develop-locally">
  <img src="assets/readme-heading-06.svg" alt="06 Local development" width="100%" />
</h2>

Compose is the shortest path. For a host-run backend, start PostgreSQL and Redis yourself, create a database, then launch Spring Boot.

<pre><code><em>CREATE USER snippets WITH PASSWORD 'replace-with-a-local-password';
CREATE DATABASE snippets OWNER snippets;</em></code></pre>

From the repository root in PowerShell:

<pre><code><em>$env:DATABASE_URL = "jdbc:postgresql://localhost:5432/snippets"
$env:DATABASE_USERNAME = "snippets"
$env:DATABASE_PASSWORD = "replace-with-a-local-password"
$env:REDIS_HOST = "localhost"
$env:REDIS_PORT = "6379"
$env:FRONTEND_ORIGIN = "http://localhost:5173"
$env:TRUSTED_PROXY_REGEX = "127[.]0[.]0[.]1|::1"
$env:SERVER_PORT = "8080"
mvn spring-boot:run</em></code></pre>

To run the browser app alongside this host-run API, follow the frontend panel in the [start card](#01-start-here).

Flyway applies pending migrations at startup. `.env.example` contains sample values but PowerShell does not load it automatically. `DATABASE_PASSWORD` has no application default for a direct run.

<h2 id="07-runtime-settings">
  <img src="assets/readme-heading-07.svg" alt="07 Configuration" width="100%" />
</h2>

| Variable | Local default or purpose |
| --- | --- |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/snippets` |
| `DATABASE_USERNAME` | `snippets` |
| `DATABASE_PASSWORD` | Required for direct runs; no application default |
| `REDIS_HOST`, `REDIS_PORT` | `localhost`, `6379` |
| `SERVER_PORT` | `8080` |
| `FRONTEND_ORIGIN` | Exact CORS origin; local default `http://localhost:5173` |
| `TRUSTED_PROXY_REGEX` | Immediate trusted proxy pattern; default is loopback only |
| `SNIPPET_CLEANUP_INTERVAL` | `PT5M` |
| `SNIPPET_CLEANUP_BATCH_SIZE` | `500` |
| `SNIPPET_CLEANUP_MAX_BATCHES` | `20` |

Compose supplies a development-only database password fallback. Redis username/password and TLS can also be set with Spring Boot's standard `SPRING_DATA_REDIS_*` properties. Check the target service's configuration before deployment.

<h2 id="08-operations-and-security">
  <img src="assets/readme-heading-08.svg" alt="08 Security and operations" width="100%" />
</h2>

| Boundary | What the application does |
| --- | --- |
| Sessions | Opaque bearer tokens are stored in Redis and expire after 24 hours; password changes and explicit revocation invalidate active tokens |
| Passwords | Account and snippet passwords are BCrypt-hashed |
| Private resources | Authorization failures may return `404` rather than reveal that a private ID exists |
| Rate limits | Per-IP Redis counters shared across API instances: 12 auth, 30 write, or 180 read requests per 60 seconds; throttles include `Retry-After` |
| Proxy trust | Forwarded client IPs are accepted only from an immediate proxy matching `TRUSTED_PROXY_REGEX`; the default trusts loopback |
| CORS | Restricted to `FRONTEND_ORIGIN`; credentialed CORS is disabled |
| Public search | Redis cache lifetime is 20 seconds; writes clear the cache |
| Expiration cleanup | At most `SNIPPET_CLEANUP_BATCH_SIZE x SNIPPET_CLEANUP_MAX_BATCHES` rows per run |
| Account deletion | Requires current password and is blocked while the account owns a workspace |

**PostgreSQL is durable; Redis is not.** A Redis loss invalidates active sessions and may temporarily affect caching and rate limits. Keep the API, PostgreSQL, and Redis on private networks, use managed secrets, and configure the immediate proxy deliberately.

| Probe | Meaning |
| --- | --- |
| `GET /api/health` | Lightweight response; dependencies are not checked |
| `GET /actuator/health` | Overall status, component detail suppressed |
| `GET /actuator/health/liveness` | Process liveness |
| `GET /actuator/health/readiness` | Readiness including PostgreSQL and Redis |
| `GET /actuator/prometheus` | Prometheus metrics; valid application bearer session required |

Health routes are public at the application layer, though they hide component details. Restrict them to trusted probe networks. Keep metrics on a protected monitoring network.

<h2 id="09-checks-and-ci">
  <img src="assets/readme-heading-09.svg" alt="09 Testing and CI" width="100%" />
</h2>

Backend unit tests:

<pre><code><em>mvn test</em></code></pre>

Backend integration tests use real PostgreSQL and Redis. Start both and enable them with:

<pre><code><em>$env:RUN_INTEGRATION_TESTS = "true"
$env:DATABASE_URL = "jdbc:postgresql://localhost:5432/snippets"
$env:DATABASE_USERNAME = "snippets"
$env:DATABASE_PASSWORD = "replace-with-a-local-password"
$env:REDIS_HOST = "localhost"
$env:REDIS_PORT = "6379"
mvn test</em></code></pre>

Frontend tests and production build:

<pre><code><em>Set-Location frontend
npm test
npm run build</em></code></pre>

The frontend build type-checks before writing `frontend/dist/`.

| GitHub Actions job | Environment | Checks |
| --- | --- | --- |
| Backend | Temurin JDK 21, PostgreSQL 16, Redis 7 | `mvn --batch-mode verify`, integration tests enabled |
| Frontend | Node.js 20 | `npm ci`, `npm test`, `npm run build` |

CI runs on pushes to `main`, `feat/**`, and pull requests.

<h2 id="10-troubleshooting">
  <img src="assets/readme-heading-10.svg" alt="10 Troubleshooting guide" width="100%" />
</h2>

| Symptom | Start with |
| --- | --- |
| API container restarts | `docker compose ps` and `docker compose logs api postgres redis`; check database credentials and readiness |
| Browser requests fail | Confirm API `8080`, Vite `5173`, and the exact `FRONTEND_ORIGIN` |
| Direct API cannot connect to PostgreSQL | Verify JDBC URL, username/password, database existence, and connectivity |
| Private snippet or workspace returns 404 | Check visibility, owner identity, and current workspace membership |
| API returns 429 | Wait for `Retry-After`; counters are shared per client IP through Redis |
| Integration tests cannot connect | Start PostgreSQL and Redis; verify `RUN_INTEGRATION_TESTS` and connection values |
| A local port is unavailable | Check `5432`, `6379`, and `8080`; resolve the conflict or change port mappings |

For reverse-proxy and release issues, see [DEPLOYMENT.md](DEPLOYMENT.md).

<h2 id="11-deployment-and-recovery">
  <img src="assets/readme-heading-11.svg" alt="11 Deployment and recovery" width="100%" />
</h2>

This project is intended for local development and evaluation; it is not production-certified.

The Dockerfile builds the API only: Maven 3.9 and Temurin JDK 21 build the JAR, which runs on a Java 21 JRE as UID `10001`. Build the frontend separately with `npm ci` and `npm run build`; publish `frontend/dist/` through a static host or CDN and route `/api` to the private API.

Before any public deployment, terminate TLS at a trusted edge, keep PostgreSQL/Redis/API private, set `FRONTEND_ORIGIN` to the exact browser origin, supply secrets through the platform, and limit `TRUSTED_PROXY_REGEX` to immediate proxy addresses. Flyway migrations run using the configured database account, which needs schema privileges; deploy a single migration-capable instance during schema changes. `DEPLOYMENT.md` has proxy examples, release steps, health checks, and operational detail.

PostgreSQL stores the durable account, snippet, version, workspace, invitation, and activity records. Use provider backups or encrypted dumps held separately, and test restore in an isolated environment. The following example is for the local Compose database:

<pre><code><em>cmd.exe /c "docker compose exec -T postgres pg_dump -U snippets -d snippets --format=custom &gt; snippets.dump"
cmd.exe /c "docker compose exec -T postgres pg_restore -U snippets -d snippets --clean --if-exists &lt; snippets.dump"</em></code></pre>

> [!IMPORTANT]
> The restore command replaces matching database objects. Use it only with an approved recovery plan against a disposable or deliberately recovered target, never casually against a live database.

<h2 id="12-repository-map">
  <img src="assets/readme-heading-12.svg" alt="12 Project structure" width="100%" />
</h2>

| Path | What's there |
| --- | --- |
| `frontend/src/` | React UI, API client, and frontend tests |
| `src/main/java/.../account/` | Registration, login, passwords, sessions |
| `src/main/java/.../snippet/` | Snippet rules, search, versions, favorites |
| `src/main/java/.../workspace/` | Workspaces, roles, invitations, activity |
| `src/main/java/.../security/` | Session authentication and rate limits |
| `src/main/resources/` | Spring settings and Flyway migrations |
| `src/test/java/` | Backend tests |
| `assets/` | README title and project-specific visuals |
| `compose.yaml` | Local API, PostgreSQL, and Redis |
| `Dockerfile` | API container build |
| `openapi.yaml` | OpenAPI contract |
| `DEPLOYMENT.md` | Deployment and recovery guide |
| `STACK_GUIDE.md` | Architecture and stack guide |
| `.github/workflows/ci.yml` | Automated checks |
| `LICENSE` | Proprietary rights notice |

<h2 id="13-license">
  <img src="assets/readme-heading-13.svg" alt="13 License" width="100%" />
</h2>

This project is proprietary and all rights are reserved. No license to use, copy, modify, or redistribute this repository is granted without separate written permission from the copyright holder. See [LICENSE](LICENSE).

> **Useful code, remembered. Shared deliberately.**
>
> Start with [01 Quick start](#01-start-here).

> [!IMPORTANT]
> Proprietary project. Copyright (c) 2026 Arshi Bansal. All rights reserved. No permission to use, copy, modify, or redistribute is granted without separate written authorization. See [LICENSE](LICENSE).
