# Distributed Snippet Service

A full-stack snippet-sharing application using **Java 21 + Spring Boot**, **PostgreSQL**, **Redis**, and **React + TypeScript**. The repository contains the complete backend and frontend source, database migrations, tests, and local configuration. Docker Compose can run the API, PostgreSQL, and Redis together; the React development server remains a local Node.js process.

## Project status and license

This is a **proprietary, non-open-source project**. No permission to use, copy, modify, or redistribute this project is granted except with separate written authorization from the copyright holder. Repository visibility does not grant a license.

## What it does

- Account registration and login with BCrypt password hashing and 24-hour opaque bearer sessions stored in Redis.
- Account password changes, account deletion, and revocation of every active session; account deletion requires ownership transfer for any shared workspace.
- Create, view, edit, and delete owned snippets with public, unlisted, or private visibility.
- Optional password-protected sharing; snippet passwords are BCrypt-hashed and never returned by the API.
- Expiration choices of 1 hour, 1 day, 7 days, or 30 days; edits can preserve, replace, or clear expiration.
- Search and pagination for public snippets, plus a separate owner-only listing for all unexpired snippets.
- Immutable version snapshots on create and every edit; owners can compare versions and restore a snapshot as a new version.
- Snippet tags are searchable and shown in the library; signed-in users can keep a paginated favorites list.
- Optimistic locking prevents simultaneous edits from silently overwriting one another; conflicts return HTTP 409.
- Owners can revoke shared access, rotate a password, or rotate a share link while preserving version history and favorites.
- Syntax-highlighted previews for common code tokens, with plain text still rendered as text.
- Raw text endpoint with `text/plain`, `nosniff`, and `no-store` headers.
- Redis-backed public-search cache (20-second TTL, cleared after writes) and atomic, shared per-IP request limits.
- PostgreSQL full-text search for public and owner snippet lists, backed by a generated search vector and GIN index.
- Actuator health/readiness endpoints (readiness checks PostgreSQL and Redis) and Prometheus metrics for operations.
- React UI for editing, browsing, tag search, favorites, conflict recovery, syntax-highlighted previews, version compare/restore, and sharing controls.
- Shared team workspaces with owner/editor/viewer roles. Owners send seven-day invitations to existing usernames; invitees must accept before gaining access and may decline. Editors can create, edit, and delete team snippets; viewers can read. Workspace snippets are not publicly listed or accessible outside their membership.
- A private invitation inbox and owner-only pending-invitation controls; invitations are delivered in-app with no external email provider.
- A workspace activity feed showing workspace creation, invitation and membership changes, ownership transfers, and workspace snippet creation, edits, and deletion. Current members can read the 50 most recent events; entries remain until the workspace is deleted.
- A scheduled, bounded cleanup removes expired snippets in batches; PostgreSQL cascades remove their versions, tags, and favorites.

## Project layout

```text
src/main/java/com/distributedsnippetservice/  Spring Boot API and domain code
src/main/resources/application.yml            Backend configuration
src/main/resources/db/migration/              PostgreSQL Flyway migrations
src/test/java/                                Backend unit tests
frontend/src/                                 React application and client tests
frontend/package.json                         Frontend dependency manifest
compose.yaml                                  Local API, PostgreSQL, and Redis services
Dockerfile                                    API container build
openapi.yaml                                  Static OpenAPI 3.1 API contract
DEPLOYMENT.md                                 Production deployment and operations guide
pom.xml                                       Maven/Spring Boot dependency manifest
.editorconfig                                 Shared editor formatting defaults
.java-version                                 JDK version selector (21)
.nvmrc                                        Node.js version selector (20)
LICENSE                                       Proprietary rights notice
```

For a guided explanation of the technologies, request flow, and key files, see [STACK_GUIDE.md](STACK_GUIDE.md).
The machine-readable OpenAPI 3.1 contract is in [openapi.yaml](openapi.yaml); the deployment and operations procedures are in [DEPLOYMENT.md](DEPLOYMENT.md).

There is no `requirements.txt`: this project has no Python runtime or Python dependencies. `pom.xml` declares the backend dependencies, and `frontend/package.json` with the committed `frontend/package-lock.json` pins the frontend dependency tree. The CI frontend job uses `npm ci` to install the locked versions reproducibly.

## Requirements before running

The local environment currently has Java 25 and `javac` available, but does **not** have Maven, Node.js/npm, Docker, PostgreSQL, or Redis available on `PATH`. No dependencies, packages, databases, toolchains, or downloads were installed as part of this change, so the app could not be launched or built here.

The version selector files document the intended JDK and Node.js versions; they do not install either runtime or npm. The npm manifest requires Node.js 20+ and npm 9+. The committed `frontend/package-lock.json` records the frontend's transitive dependency versions for reproducible installs with `npm ci`.

To run it later, provide:

- JDK 21 or later and Maven 3.9+
- Node.js 20+ and npm
- PostgreSQL 15+ and Redis 7+

No third-party dependencies are vendored in the repository. Maven and npm resolve the dependencies declared in their manifests when you choose to provision them. The setup commands below are instructions only; they have **not** been run here.

## Local setup

### Docker Compose

With Docker Engine and the Compose plugin already available, run the API and its backing services from the repository root:

```powershell
docker compose up --build
```

The API is available at `http://localhost:8080`; PostgreSQL and Redis are also published on their usual local ports. The Compose password default is only for local development. Set `DATABASE_PASSWORD` in the environment or a local `.env` file before using non-local environments. Start the frontend separately using the steps below.

### Running services without Compose

1. Create a PostgreSQL database and user, for example:

   ```sql
   CREATE USER snippets WITH PASSWORD 'replace-with-a-local-password';
   CREATE DATABASE snippets OWNER snippets;
   ```

2. Start PostgreSQL and Redis locally. Set the backend environment variables in the terminal that will run Spring Boot:

   ```powershell
   $env:DATABASE_URL = "jdbc:postgresql://localhost:5432/snippets"
   $env:DATABASE_USERNAME = "snippets"
   $env:DATABASE_PASSWORD = "replace-with-a-local-password"
   $env:REDIS_HOST = "localhost"
   $env:REDIS_PORT = "6379"
   ```

   Flyway applies the SQL migration on backend startup. `DATABASE_PASSWORD` must be supplied; no production credential is hard-coded.

3. From the repository root, start the API:

   ```powershell
   mvn spring-boot:run
   ```

   The API listens at `http://localhost:8080`. Its health endpoint is `GET /api/health`.

4. In a second terminal, install the declared frontend dependencies when you are ready to provision them, then run Vite:

   ```powershell
   Set-Location frontend
   npm ci
   npm run dev
   ```

   Open `http://localhost:5173`. Vite proxies `/api` requests to the backend on port 8080. No frontend or backend build commands were run in this environment because the required tools are unavailable.

For alternate endpoints, configure `SERVER_PORT`, `FRONTEND_ORIGIN`, `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`, `REDIS_HOST`, and `REDIS_PORT`. `FRONTEND_ORIGIN` defaults to the Vite local URL.

## API overview

All API routes are under `/api`. JSON request and response properties use camelCase. Send the session token as `Authorization: Bearer <token>` after registration or login.

| Method and route | Access | Purpose |
| --- | --- | --- |
| `GET /api/health` | Public | Health check |
| `GET /actuator/health` | Public | Dependency-aware health status |
| `GET /actuator/health/liveness` | Public | Process liveness probe |
| `GET /actuator/health/readiness` | Public | Readiness probe |
| `GET /actuator/prometheus` | Signed in | Prometheus metrics |
| `POST /api/auth/register` | Public | Register with `username` and `password` |
| `POST /api/auth/login` | Public | Authenticate |
| `POST /api/auth/logout` | Signed in | Revoke the current Redis session |
| `GET /api/auth/me` | Signed in | Get the current account |
| `PUT /api/auth/password` | Signed in | Change password after confirming the current password; revokes all sessions |
| `POST /api/auth/sessions/revoke` | Signed in | Revoke every active session, including the current one |
| `DELETE /api/auth/me` | Signed in | Delete the account after password confirmation; blocked while it owns a workspace |
| `GET /api/workspaces` | Signed in | List workspaces the account belongs to and its role |
| `POST /api/workspaces` | Signed in | Create an owner-managed workspace |
| `GET /api/workspaces/{id}/members` | Workspace member | List workspace members |
| `GET /api/workspaces/invitations` | Signed in | List up to 100 unexpired invitations for the current account |
| `POST /api/workspaces/invitations/{invitationId}/accept` | Invited account | Accept a pending invitation and join the workspace |
| `POST /api/workspaces/invitations/{invitationId}/decline` | Invited account | Decline a pending invitation |
| `POST /api/workspaces/{id}/invitations` | Workspace owner | Invite an existing username as editor or viewer; expires after seven days |
| `GET /api/workspaces/{id}/invitations` | Workspace owner | List pending invitations for the workspace |
| `DELETE /api/workspaces/{id}/invitations/{invitationId}` | Workspace owner | Cancel a pending invitation |
| `POST /api/workspaces/{id}/members` | Workspace owner | Deprecated compatibility alias for creating a pending invitation |
| `GET /api/workspaces/{id}/activity` | Workspace member | List the 50 most recent workspace audit events |
| `PUT /api/workspaces/{id}/members/{accountId}` | Workspace owner | Change a member's editor/viewer role |
| `DELETE /api/workspaces/{id}/members/{accountId}` | Workspace owner | Remove a member |
| `POST /api/workspaces/{id}/transfer` | Workspace owner | Transfer ownership to an existing member |
| `DELETE /api/workspaces/{id}` | Workspace owner | Delete workspace and its snippets |
| `GET /api/workspaces/{id}/snippets?q=&page=1&size=20` | Workspace member | Search workspace snippets |
| `POST /api/workspaces/{id}/snippets` | Workspace editor/owner | Create a private-to-members workspace snippet |
| `GET /api/snippets?q=&page=1&size=20` | Public | Search listed, public, unexpired snippets |
| `GET /api/snippets/mine?q=&page=1&size=20` | Signed in | List the current user's unexpired snippets |
| `GET /api/snippets/favorites?q=&page=1&size=20` | Signed in | List favorited snippets visible to the current account |
| `POST /api/snippets` | Signed in | Create a snippet |
| `GET /api/snippets/{id}` | Public, owner, or workspace member | View a snippet; send `X-Snippet-Password` if protected |
| `GET /api/snippets/{id}/raw` | Public or owner | Get plain text, with the same visibility/password rules |
| `PUT /api/snippets/{id}` | Owner or workspace editor | Update snippet and append a version |
| `DELETE /api/snippets/{id}` | Owner or workspace editor | Delete snippet and its version history |
| `GET /api/snippets/{id}/versions` | Owner or workspace editor | Read immutable version snapshots |
| `POST /api/snippets/{id}/versions/{version}/restore` | Owner or workspace editor | Restore a snapshot as a new version |
| `POST /api/snippets/{id}/favorite` | Signed in | Favorite a snippet; send `X-Snippet-Password` if protected |
| `DELETE /api/snippets/{id}/favorite` | Signed in | Remove a snippet from favorites |
| `POST /api/snippets/{id}/rotate-link` | Owner | Replace the share ID and invalidate the previous link |

Snippet create/update JSON:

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

`visibility` accepts `PUBLIC`, `UNLISTED`, or `PRIVATE`. Content is limited to 100,000 UTF-8 bytes; title is 1–120 characters and language is a 1–32 character identifier. Tags are optional, limited to 12, and each must start with a letter or number and contain at most 24 letters, numbers, spaces, `_` or `-`. Account passwords are 10–72 UTF-8 bytes; snippet passwords are 4–72 UTF-8 bytes. `expiresIn` accepts `3600`, `86400`, `604800`, or `2592000` seconds. On update, set `keepExpiration: true` to preserve the existing expiration; otherwise a null `expiresIn` clears it. Set `clearPassword: true` to remove the current snippet password; omit `password` to keep it. Optimistic-lock conflicts return 409 and require reviewing the latest version before retrying. API errors have the shape `{"error":"..."}`.

## Security and operational limits

- Sessions live in Redis with a 24-hour expiry and are revoked on logout. Account and snippet passwords use BCrypt; no plaintext password is stored.
- Password changes and account deletion require the current password. Changing a password or revoking all sessions invalidates every session token. Account deletion is blocked until every owned workspace is deleted or its ownership transferred; snippets in other members' workspaces are retained and attributed to the workspace owner.
- Workspace membership is required to read workspace snippets. Owners control membership and ownership; editors can manage workspace snippets; viewers can read. Removing a member revokes access immediately. Deleting a workspace permanently deletes its snippets and associated history/favorites.
- Invitation creation, cancellation, acceptance, and decline are restricted to the workspace owner or the invited account as appropriate. Pending invitations reveal no workspace content and grant no access until accepted. Expired invitations are hidden from inboxes and cannot be accepted; accepting and declining are one-time actions.
- Workspace activity is visible to current members only and contains account-name snapshots and action details, not snippet contents or passwords. It retains up to 50 entries in the API response but keeps the full history for the lifetime of the workspace; deleting the workspace cascades its invitations and activity history.
- Authenticated access is enforced by Spring Security. Private snippets and owner-only endpoints return not-found for non-owners to avoid confirming private IDs.
- Snippet bodies are rendered as text in React and served as `text/plain` from the raw endpoint; pasted markup is never inserted as HTML.
- Redis implements a 60-second per-IP limit (12 auth requests, 30 writes, and 180 reads) and a shared short-lived search cache. Tomcat honors forwarded client IP headers only when the immediate peer matches `TRUSTED_PROXY_REGEX`; the default trusts loopback only. Set this to a narrowly scoped Java regular expression matching only your proxy addresses, block direct public access to the API when behind a proxy, and ensure the proxy overwrites client-supplied forwarding headers. Never use a pattern that trusts arbitrary peers.
- PostgreSQL is the durable store; Redis stores sessions, the short-lived cache, and rate-limit counters. Search uses PostgreSQL's `simple` text-search configuration with a stored generated vector and GIN index; Flyway's V2 migration computes vectors for existing rows. Prometheus metrics are authenticated by the application and should be scraped only on a trusted network.
- Back up PostgreSQL regularly and keep backups outside the database host. For a Compose deployment, create a custom-format dump with `cmd.exe /c "docker compose exec -T postgres pg_dump -U snippets -d snippets --format=custom > snippets.dump"`; restore to an empty database with `cmd.exe /c "docker compose exec -T postgres pg_restore -U snippets -d snippets --clean --if-exists < snippets.dump"`. Test restores periodically. This is guidance, not an automated backup or a guarantee of production readiness.
- Expired snippets are filtered out of reads and search and are automatically deleted by a scheduled PostgreSQL cleanup. Each run deletes a configurable number of bounded batches (defaults: 500 rows per batch and at most 20 batches per run); dependent versions, tags, and favorites are deleted by foreign-key cascades. Configure `SNIPPET_CLEANUP_INTERVAL`, `SNIPPET_CLEANUP_BATCH_SIZE`, and `SNIPPET_CLEANUP_MAX_BATCHES` if needed.
- Local application defaults are not a production deployment recipe. Use HTTPS, managed database/Redis credentials, network controls, backups, monitoring, and an appropriately configured proxy/server before exposing it publicly. The project does not claim production readiness or horizontal-scaling guarantees.

## Tests

Run these after the required dependencies are available:

```powershell
mvn test
Set-Location frontend
npm test
npm run build
```

The Java tests cover snippet creation/versioning, full-text query normalization, input bounds, HTTP authentication, workspace roles, and invitation authorization and expiry. The frontend tests cover draft validation, UTF-8 content/password size limits, snippet save workflows across personal and workspace contexts, and collaboration API requests. GitHub Actions runs backend verification and frontend tests/builds on pushes to `main` and feature branches and on pull requests.

The backend integration tests run against real PostgreSQL and Redis. GitHub Actions provisions these through its existing service-container support. To run them locally, start the services configured in `compose.yaml` and set `RUN_INTEGRATION_TESTS=true` with the same `DATABASE_*` and `REDIS_*` settings used by the app before running `mvn test`. No Testcontainers dependency is used.
