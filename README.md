# Distributed Snippet Service

<div align="center">

<img src="https://readme-typing-svg.demolab.com?font=Fira+Code&size=24&pause=1000&color=2563EB&center=true&vCenter=true&width=720&lines=Snippets%2C+versions%2C+and+workspaces;Java+21+%7C+Spring+Boot+%7C+PostgreSQL;React+%7C+TypeScript+%7C+Redis" alt="Distributed Snippet Service technology typing banner" />

[![CI](https://github.com/ArshiBansal/Distributed_Snippet_Service/actions/workflows/ci.yml/badge.svg)](https://github.com/ArshiBansal/Distributed_Snippet_Service/actions/workflows/ci.yml)
[![Java](https://img.shields.io/badge/Java-21-2563EB?style=flat-square&logo=openjdk&logoColor=white)](https://www.java.com/)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot-3.4.5-16803A?style=flat-square&logo=springboot&logoColor=white)](https://spring.io/projects/spring-boot)
[![React](https://img.shields.io/badge/React-19-087F5B?style=flat-square&logo=react&logoColor=white)](https://react.dev/)
[![TypeScript](https://img.shields.io/badge/TypeScript-5.8-7C3AED?style=flat-square&logo=typescript&logoColor=white)](https://www.typescriptlang.org/)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-1D4ED8?style=flat-square&logo=postgresql&logoColor=white)](https://www.postgresql.org/)
[![Redis](https://img.shields.io/badge/Redis-7-B91C1C?style=flat-square&logo=redis&logoColor=white)](https://redis.io/)
[![License](https://img.shields.io/badge/License-Proprietary-374151?style=flat-square)](LICENSE)

</div>

**Distributed Snippet Service** is a full-stack snippet-sharing application for creating, organizing, protecting, versioning, and collaboratively managing code or text.

> [!IMPORTANT]
> This is a **proprietary, non-open-source project**. Copyright (c) 2026 Arshi Bansal. All rights reserved. No permission to use, copy, modify, or redistribute this project is granted except with separate written authorization from the copyright holder.

> [!NOTE]
> The application is suitable for **local development and evaluation**. It is not presented as production-certified; HTTPS, managed credentials, network controls, monitoring, backups, and a reviewed proxy configuration are required before public exposure.

## At a glance

| Area | Included |
| --- | --- |
| **Purpose** | Private and shared snippet storage, discovery, version history, and collaboration |
| **Backend** | Java 21, Spring Boot 3.4.5, Spring Security, JPA/Hibernate, Flyway, Actuator |
| **Databases** | PostgreSQL 16 for durable data and full-text search; Redis 7 for sessions, cache, and rate limits |
| **Frontend** | React 19, TypeScript 5.8, Vite 6.3, Vitest |
| **API** | REST/JSON under `/api`, plus `text/plain` raw snippet responses |
| **Deployment** | Docker Compose for local services and a multi-stage API container |
| **Status** | `Local development-ready` · <u>not production-certified</u> · proprietary |

---

## Technology stack

| Layer | Technology | Responsibility |
| --- | --- | --- |
| Browser UI | React 19 + TypeScript 5.8 | Editing, browsing, favorites, workspaces, versions, sharing controls |
| Build/dev server | Vite 6.3 | Frontend development and production asset generation |
| API | Java 21 + Spring Boot 3.4.5 | REST routes, validation, security, business rules |
| Persistence | Spring Data JPA/Hibernate | PostgreSQL mappings and transactions |
| Schema management | Flyway | Ordered, repeatable startup migrations |
| Search/durable storage | PostgreSQL 16 | Accounts, snippets, history, tags, favorites, workspaces, search vectors |
| Ephemeral/shared state | Redis 7 | 24-hour sessions, public-search cache, rate-limit counters |
| Operations | Spring Actuator + Micrometer | Health, liveness, readiness, and Prometheus metrics |
| Containerization | Docker + Docker Compose | Local API, PostgreSQL, and Redis services |

---

## Features

### Account and sharing

- Registration and login with BCrypt password hashing and 24-hour opaque bearer sessions stored in Redis.
- Password changes and full-session revocation; account deletion requires password confirmation and ownership transfer for any shared workspace.
- Public, unlisted, and private snippet visibility, with optional BCrypt-hashed password protection.
- Configurable expiration: 1 hour, 1 day, 7 days, or 30 days.
- Owner-only snippet listing and paginated, searchable favorites.
- Link rotation that invalidates the old share ID while preserving version history and favorites.

### Versions and editing

- Immutable version snapshots on creation and every edit.
- Side-by-side version comparison and restoration as a new version.
- Optimistic locking: concurrent edits return **HTTP 409** instead of silently overwriting data.
- Syntax-highlighted previews for common code tokens; plain text remains text.
- Raw snippet delivery as `text/plain` with `nosniff` and `no-store` headers.

### Search and organization

- PostgreSQL full-text search for public and owner snippet lists.
- Stored generated search vectors and a GIN index.
- Redis-backed public-search cache with a 20-second TTL, cleared after writes.
- Searchable tags, paginated snippets, and a signed-in favorites list.

### Workspaces and collaboration

- Shared workspaces with **owner**, **editor**, and **viewer** roles.
- Seven-day in-app invitations to existing usernames; no external email provider.
- Invitation inbox, owner-only pending-invitation controls, acceptance, and decline.
- Editors can create and manage workspace snippets; viewers can read.
- Workspace snippets are never publicly listed or accessible outside membership.
- Activity feed for the 50 most recent workspace events, retained for the workspace lifetime.

> [!TIP]
> Use *unlisted* for a link-only snippet, *private* for owner or workspace-only access, and *public* for discoverable listings.

---

## Architecture and request flow

```mermaid
flowchart LR
    Browser["React + TypeScript"] -->|HTTP /api| Vite["Vite dev proxy"]
    Vite -->|local port 8080| API["Spring Boot API"]
    Browser -->|production static assets| CDN["Static web server/CDN"]
    CDN -->|/api proxy| API
    API -->|JPA/Flyway| PG[(PostgreSQL)]
    API -->|sessions/cache/limits| Redis[(Redis)]
    API -->|JSON or text/plain| Browser

    subgraph "Public boundary"
        CDN
    end

    subgraph "Private application boundary"
        API
        PG
        Redis
    end
```

1. React sends requests through `frontend/src/api.ts`.
2. Vite forwards `/api` to `http://localhost:8080` during local development.
3. Spring routes each request through Security and a controller.
4. Controllers delegate rules to services.
5. Services use JPA repositories for PostgreSQL and Redis for expiring/shared state.
6. The API returns JSON or plain text; React renders the response.

During snippet creation, the React form reaches `SnippetController`, then `SnippetService`, then snippet repositories. PostgreSQL stores the snippet and initial version; Redis is used for sessions and rate limits rather than durable snippet data.

---

## Project layout

```text
frontend/src/                 React application and tests
frontend/src/App.tsx          Main UI and interactions
frontend/src/api.ts           Browser-to-API client
frontend/package.json         Frontend dependencies and scripts
frontend/package-lock.json    Locked frontend dependency tree

src/main/java/com/distributedsnippetservice/
  account/                    Registration, login, password, and sessions
  workspace/                 Workspaces, invitations, roles, activity
  snippet/                   Snippet rules, versions, search, favorites
  security/                   Session authentication and Redis rate limits
  config/                     Spring Security and Redis configuration
  common/                     Shared API errors and exception handling

src/main/resources/
  application.yml             Runtime configuration
  db/migration/               Flyway V1-V6 database migrations

src/test/java/                Backend unit/integration tests
.github/workflows/ci.yml      Backend and frontend CI
compose.yaml                  Local PostgreSQL, Redis, and API services
Dockerfile                    Multi-stage API container build
openapi.yaml                  Machine-readable OpenAPI 3.1 contract
DEPLOYMENT.md                 Deployment and operations guide
STACK_GUIDE.md                Architecture and technology guide
pom.xml                       Maven and backend dependency manifest
.env.example                  Example direct-run environment variables
LICENSE                       Proprietary rights notice
```

See [STACK_GUIDE.md](STACK_GUIDE.md) for the guided stack and request walkthrough, [openapi.yaml](openapi.yaml) for the API contract, and [DEPLOYMENT.md](DEPLOYMENT.md) for deployment operations.

---

## Requirements

| Component | Required version |
| --- | --- |
| JDK | 21+ |
| Maven | 3.9+ |
| Node.js | 20+ |
| npm | 9+ |
| PostgreSQL | 15+ (Compose uses 16) |
| Redis | 7+ |
| Docker Engine + Compose plugin | Docker Compose path |

The repository includes `.java-version` (`21`) and `.nvmrc` (`20`) selectors, but these files do **not** install runtimes.

There is no `requirements.txt`: this project has no Python runtime or Python dependencies. Maven resolves `pom.xml`; npm uses `frontend/package-lock.json` for reproducible installs.

---

## Setup

### Option A: Docker Compose

Docker Compose starts PostgreSQL, Redis, and the API. It **does not** start the frontend.

```powershell
docker compose up --build
```

- API: <http://localhost:8080>
- PostgreSQL: loopback port `5432`
- Redis: loopback port `6379`
- Frontend: start separately at <http://localhost:5173>

The Compose password fallback is for local development only. Set a replacement before any non-local use:

```powershell
$env:DATABASE_PASSWORD = "replace-with-a-local-password"
docker compose up --build
```

### Option B: direct local run

#### 1. Start PostgreSQL and Redis

Create a local database and account:

```sql
CREATE USER snippets WITH PASSWORD 'replace-with-a-local-password';
CREATE DATABASE snippets OWNER snippets;
```

#### 2. Configure the backend

PowerShell:

```powershell
$env:DATABASE_URL = "jdbc:postgresql://localhost:5432/snippets"
$env:DATABASE_USERNAME = "snippets"
$env:DATABASE_PASSWORD = "replace-with-a-local-password"
$env:REDIS_HOST = "localhost"
$env:REDIS_PORT = "6379"
$env:FRONTEND_ORIGIN = "http://localhost:5173"
$env:TRUSTED_PROXY_REGEX = "127[.]0[.]0[.]1|::1"
$env:SERVER_PORT = "8080"
```

Flyway applies the SQL migrations on API startup. `DATABASE_PASSWORD` has no production default.

#### 3. Run the API

```powershell
mvn spring-boot:run
```

The API is available at <http://localhost:8080>. Health is available at `GET http://localhost:8080/api/health`.

#### 4. Run the frontend

```powershell
Set-Location frontend
npm ci
npm run dev
```

Open <http://localhost:5173>. Vite proxies `/api` requests to the backend.

> [!CAUTION]
> Do not expose PostgreSQL or Redis publicly. For local development, Compose publishes PostgreSQL and Redis only on loopback interfaces.

---

## Environment variables

| Variable | Default | Purpose |
| --- | --- | --- |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/snippets` | PostgreSQL JDBC URL |
| `DATABASE_USERNAME` | `snippets` | Database user |
| `DATABASE_PASSWORD` | **required** | Database password; no production default |
| `REDIS_HOST` | `localhost` | Redis host |
| `REDIS_PORT` | `6379` | Redis port |
| `SERVER_PORT` | `8080` | API HTTP port |
| `FRONTEND_ORIGIN` | `http://localhost:5173` | Exact CORS origin |
| `TRUSTED_PROXY_REGEX` | `127[.]0[.]0[.]1\|::1` | Immediate trusted proxy IP pattern |
| `SNIPPET_CLEANUP_INTERVAL` | `PT5M` | Spring duration for cleanup runs |
| `SNIPPET_CLEANUP_BATCH_SIZE` | `500` | Rows deleted per cleanup batch |
| `SNIPPET_CLEANUP_MAX_BATCHES` | `20` | Maximum cleanup batches per run |

Standard Spring Redis properties such as `SPRING_DATA_REDIS_USERNAME`, `SPRING_DATA_REDIS_PASSWORD`, and `SPRING_DATA_REDIS_SSL_ENABLED` can also be supplied. Use credential-protected and TLS-configured Redis services in deployed environments.

---

## API overview

All application routes are under `/api`. JSON properties use camelCase. After registration or login, send `Authorization: Bearer <token>`.

| Group | Representative routes | Access |
| --- | --- | --- |
| Health | `GET /api/health` | Public |
| Actuator | `GET /actuator/health`, `/liveness`, `/readiness`, `/prometheus` | Health public; metrics signed in |
| Auth | `POST /api/auth/register`, `POST /login`, `POST /logout`, `GET /me` | Public or signed in |
| Account | `PUT /api/auth/password`, `POST /sessions/revoke`, `DELETE /me` | Signed in |
| Workspaces | `GET/POST /api/workspaces`, `/{id}/members`, `/{id}/snippets`, `/{id}/activity` | Workspace member or owner/editor where applicable |
| Invitations | `/api/workspaces/invitations`, `/{id}/invitations/{invitationId}/accept`, `/decline` | Invited account or workspace owner |
| Snippets | `GET/POST /api/snippets`, `GET/PUT/DELETE /api/snippets/{id}` | Public or signed in according to visibility and role |
| Versions | `GET /api/snippets/{id}/versions`, `POST /.../{version}/restore` | Owner or workspace editor |
| Favorites | `POST/DELETE /api/snippets/{id}/favorite`, `GET /api/snippets/favorites` | Signed in |
| Compatibility | ~~`POST /api/workspaces/{id}/members`~~ | Deprecated alias for creating a pending invitation |

### Core snippet routes

| Method and route | Purpose |
| --- | --- |
| `GET /api/snippets?q=&page=1&size=20` | Search public, unexpired snippets |
| `GET /api/snippets/mine?q=&page=1&size=20` | List the current user's unexpired snippets |
| `GET /api/snippets/favorites?q=&page=1&size=20` | List visible favorite snippets |
| `POST /api/snippets` | Create a snippet |
| `GET /api/snippets/{id}` | Read a visible snippet; password-protected reads use `X-Snippet-Password` |
| `GET /api/snippets/{id}/raw` | Read plain text |
| `PUT /api/snippets/{id}` | Update and append a version |
| `DELETE /api/snippets/{id}` | Delete a snippet and associated history |
| `POST /api/snippets/{id}/rotate-link` | Replace the share ID |

### Workspace routes

| Method and route | Purpose |
| --- | --- |
| `GET /api/workspaces` | List joined workspaces and roles |
| `POST /api/workspaces` | Create an owner-managed workspace |
| `GET /api/workspaces/{id}/members` | List members |
| `POST /api/workspaces/{id}/invitations` | Invite an existing username as editor or viewer |
| `GET /api/workspaces/{id}/invitations` | List pending workspace invitations |
| `DELETE /api/workspaces/{id}/invitations/{invitationId}` | Cancel an invitation |
| `POST /api/workspaces/invitations/{invitationId}/accept` | Accept an invitation |
| `POST /api/workspaces/invitations/{invitationId}/decline` | Decline an invitation |
| `GET /api/workspaces/{id}/activity` | Read the newest 50 workspace events |
| `PUT /api/workspaces/{id}/members/{accountId}` | Change a member role |
| `DELETE /api/workspaces/{id}/members/{accountId}` | Remove a member |
| `POST /api/workspaces/{id}/transfer` | Transfer ownership |
| `DELETE /api/workspaces/{id}` | Delete a workspace and its snippets |
| `GET /api/workspaces/{id}/snippets?q=&page=1&size=20` | Search workspace snippets |
| `POST /api/workspaces/{id}/snippets` | Create a workspace snippet |

### Create or update a snippet

```json
{
  "title": "Useful example",
  "content": "const answer = 42;",
  "language": "javascript",
  "visibility": "PUBLIC",
  "password": null,
  "expiresIn": null,
  "keepExpiration": false,
  "clearPassword": false,
  "tags": ["javascript", "utilities"]
}
```

- `visibility`: `PUBLIC`, `UNLISTED`, or `PRIVATE`
- `expiresIn`: `3600`, `86400`, `604800`, or `2592000` seconds
- `keepExpiration: true`: preserve the existing expiration on update
- `clearPassword: true`: remove the current snippet password
- `password`: omit on update to keep it; set a value to replace it
- Content: maximum 100,000 UTF-8 bytes
- Title: 1–120 characters
- Language: 1–32 characters
- Tags: up to 12; each starts with a letter or number and contains at most 24 letters, numbers, spaces, `_`, or `-`
- Account passwords: 10–72 UTF-8 bytes
- Snippet passwords: 4–72 UTF-8 bytes

Optimistic-lock conflicts return **409** and require reviewing the latest version before retrying. API errors use `{"error":"..."}`.

---

## Security and operational limits

> [!WARNING]
> Redis is not a durable store. Loss or eviction invalidates sessions and can affect cache/rate-limit state, while PostgreSQL remains the source of truth.

- Sessions use Redis, expire after 24 hours, and are revoked on logout.
- BCrypt protects account and snippet passwords; plaintext passwords are not stored.
- Password changes and account revocations invalidate all active session tokens.
- Account deletion is blocked while the account owns a workspace; workspace ownership must be transferred or the workspace deleted first.
- Private snippets and owner-only endpoints return not-found responses to non-owners to avoid confirming private IDs.
- Workspace membership is required for workspace snippets. Removing a member revokes access immediately.
- Invitations are one-time actions, expire after seven days, reveal no workspace content, and grant no access until accepted.
- Activity entries are member-visible snapshots of account names and actions; they do not contain snippet contents or passwords.
- React renders snippet bodies as text, and the raw endpoint is `text/plain`; pasted markup is never inserted as HTML.
- Redis enforces a shared 60-second per-IP limit: 12 authentication requests, 30 writes, or 180 reads.
- Forwarded client IP headers are trusted only when the immediate peer matches `TRUSTED_PROXY_REGEX`. The default trusts loopback only.
- PostgreSQL search uses a generated `tsvector` and GIN index with the `simple` text-search configuration.
- Prometheus metrics require a valid application bearer session and should be reachable only on a trusted monitoring network.
- Expired snippets are filtered from reads/search and deleted in bounded batches. The defaults are 500 rows per batch and 20 batches per run.
- Foreign-key cascades remove versions, tags, favorites, invitations, and activity associated with deleted snippets/workspaces where applicable.

### Proxy requirements

| Requirement | Correct behavior |
| --- | --- |
| Trusted peer | Match only actual immediate proxy addresses |
| Forwarding headers | Proxy overwrites client-supplied forwarding headers |
| Public network | Prevent direct public access to the API |
| Pattern scope | Never use a catch-all or arbitrary-peer expression |
| TLS | Terminate HTTPS at the reverse proxy/load balancer |

Tomcat honors forwarded IP data only for peers matched by `TRUSTED_PROXY_REGEX`. A catch-all proxy trust setting could allow clients to bypass rate limits by forging forwarding headers.

---

## Tests

Run these commands after the required toolchains and services are available:

```powershell
# Backend unit and integration verification
mvn test

# Frontend test suite
Set-Location frontend
npm test

# Frontend type-check and production build
npm run build
```

The Java tests cover snippet creation and versioning, full-text normalization, input bounds, authentication, workspace roles, and invitation authorization/expiry.

The frontend tests cover draft validation, UTF-8 content/password limits, save workflows for personal and workspace snippets, and collaboration API requests.

To enable backend integration tests locally:

```powershell
$env:RUN_INTEGRATION_TESTS = "true"
$env:DATABASE_URL = "jdbc:postgresql://localhost:5432/snippets"
$env:DATABASE_USERNAME = "snippets"
$env:DATABASE_PASSWORD = "replace-with-a-local-password"
$env:REDIS_HOST = "localhost"
$env:REDIS_PORT = "6379"
mvn test
```

Integration tests use real PostgreSQL and Redis. There is no Testcontainers dependency.

---

## CI

[.github/workflows/ci.yml](.github/workflows/ci.yml) runs on pushes to `main`, pushes to `feat/**`, and pull requests.

| Job | Environment | Commands |
| --- | --- | --- |
| Backend | Ubuntu, Temurin JDK 21, PostgreSQL 16, Redis 7 | `mvn --batch-mode verify` |
| Frontend | Ubuntu, Node.js 20 | `npm ci --no-audit --no-fund`, `npm test`, `npm run build` |

---

## Deployment

The repository builds a backend container only:

```dockerfile
# Dockerfile summary
# Build stage: Maven 3.9 + Temurin JDK 21
# Runtime: Temurin JRE 21
# Container user: UID 10001
```

Build and tag the API image:

```powershell
docker build -t distributed-snippet-service:release .
```

Build the React assets separately:

```powershell
Set-Location frontend
npm ci
npm run build
```

Publish `frontend/dist/` to a static web server or CDN. Place the frontend and API behind HTTPS, route `/api/` to the private API, and do not expose PostgreSQL, Redis, or the API directly to the internet.

Before deployment:

1. Set secrets through the deployment platform.
2. Configure PostgreSQL TLS and a least-privilege database identity.
3. Configure Redis authentication/TLS if supported by the service.
4. Set `FRONTEND_ORIGIN` to the exact deployed HTTPS origin.
5. Set `TRUSTED_PROXY_REGEX` to actual proxy addresses.
6. Restrict health, metrics, database, and Redis networks.
7. Back up PostgreSQL and verify the restore procedure.
8. Deploy one migration-capable instance at a time during schema changes.

Flyway applies pending migrations at startup using the configured database account. That account needs both application access and migration schema privileges. Back up before migration, review the migration, retain the previous application image, and roll back application code only when it remains schema-compatible. Do not edit Flyway history manually.

For the full deployment checklist and reverse-proxy examples, see [DEPLOYMENT.md](DEPLOYMENT.md).

---

## Backup and recovery

PostgreSQL contains durable accounts, snippets, versions, workspaces, invitations, activity, tags, and favorites. Use provider backups/PITR or scheduled custom-format dumps, encrypt backups, and store them separately from the database.

For the local Compose database:

```powershell
cmd.exe /c "docker compose exec -T postgres pg_dump -U snippets -d snippets --format=custom > snippets.dump"
```

Restore into an empty or deliberately recovered target:

```powershell
cmd.exe /c "docker compose exec -T postgres pg_restore -U snippets -d snippets --clean --if-exists < snippets.dump"
```

> [!CAUTION]
> The restore command overwrites matching objects. Test restores periodically in an isolated environment and never run it against a live database without an approved recovery plan.

Redis backup is not the recovery mechanism for durable application data. Re-provision Redis if sessions, cache, or rate limits are lost.

---

## Usage and contribution

- Review [STACK_GUIDE.md](STACK_GUIDE.md) before changing request or data flow.
- Review [openapi.yaml](openapi.yaml) before changing externally visible API shapes.
- Add or update Flyway migrations for PostgreSQL schema changes; never edit an applied migration.
- Preserve authorization checks for workspace owner/editor/viewer roles.
- Use text-safe rendering for snippet content; do not render user content as HTML.
- Keep new environment variables documented in `.env.example`, `application.yml`, this README, and deployment guidance.
- Run the smallest relevant backend/frontend test commands available after changes.

Contributions are accepted only as permitted by the project owner. By participating, do not assume this repository grants any license beyond separate written authorization.

---

<div align="center">

**Distributed Snippet Service** · <kbd>Java 21</kbd> · <kbd>Spring Boot</kbd> · <kbd>PostgreSQL</kbd> · <kbd>Redis</kbd> · <kbd>React</kbd>

<sub><i>Built for private, searchable, versioned snippets and governed team collaboration.</i></sub>

</div>
