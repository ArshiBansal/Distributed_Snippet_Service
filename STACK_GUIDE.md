# Stack guide

This project is a small full-stack web application. The browser displays the user interface, a Java API applies the application's rules, PostgreSQL stores durable data, and Redis handles short-lived data such as login sessions and rate-limit counters.

## The technologies

| Technology | What it does here |
| --- | --- |
| Java 21 | Language used for the API and business rules. |
| Spring Boot | Runs the API and connects web routes, security, database access, and operational endpoints. |
| Spring Data JPA / Hibernate | Maps Java objects to PostgreSQL rows and performs database operations. |
| Flyway | Applies versioned SQL migrations in order when the API starts. |
| PostgreSQL | Durable storage for accounts, snippets, and snippet history; it also performs full-text search. |
| Redis | Stores expiring login sessions, a short-lived public-search cache, and shared rate-limit counters. |
| React + TypeScript | Builds the interactive browser interface with type-checked application code. |
| Vite | Runs the frontend development server and builds the frontend assets. |
| Docker Compose | Starts the API, PostgreSQL, and Redis as a local group of services. It does not run the frontend. |

These are already declared in the repository's manifests and configuration. This guide does not install any tools or dependencies.

## How a request moves through the app

1. A user opens the React interface in a browser. The frontend calls the API through `frontend/src/api.ts`.
2. During local frontend development, Vite forwards `/api` requests to the API on port 8080.
3. Spring routes the request to a controller. The controller delegates application rules to a service.
4. Services use repositories for PostgreSQL data and Redis for expiring or shared state.
5. The API returns JSON (or plain text for a raw snippet); React renders the result.

For example, creating a snippet goes from the React form to the API client, then `SnippetController`, `SnippetService`, and the snippet repositories. PostgreSQL stores the snippet and its first version. Redis is used for sessions and rate limits rather than as the permanent snippet database.

## Where to look in the repository

| Path | Start here when you want to understand... |
| --- | --- |
| `frontend/src/App.tsx` | The main screen and user interactions. |
| `frontend/src/api.ts` | How the browser sends requests to the API. |
| `frontend/src/types.ts` and `frontend/src/validation.ts` | Frontend data shapes and form validation. |
| `src/main/java/com/distributedsnippetservice/account/` | Account registration, login, and session behavior. |
| `src/main/java/com/distributedsnippetservice/snippet/` | Snippet routes, business rules, database access, and response types. |
| `src/main/java/com/distributedsnippetservice/security/` | Session authentication and Redis-backed rate limiting. |
| `src/main/java/com/distributedsnippetservice/config/` | Spring Security and Redis configuration. |
| `src/main/resources/application.yml` | Runtime settings and environment-variable names. |
| `src/main/resources/db/migration/` | Database schema history. V1 creates the original tables; V2 adds a generated full-text search vector and GIN index without changing V1. |
| `src/test/java/` and `frontend/src/*.test.ts` | Backend and frontend tests. |
| `pom.xml` and `frontend/package.json` | Backend and frontend dependency declarations and frontend scripts. |
| `compose.yaml` and `Dockerfile` | Local backing services and API container build. |
| `.github/workflows/ci.yml` | Backend verification and frontend test/build jobs. |

## The database and migrations

PostgreSQL is the source of truth for accounts, snippets, and immutable snippet versions. On startup, Flyway checks which migrations have already run and applies only new ones. Existing installations must keep old migrations unchanged; schema changes belong in a new, numbered migration.

The V2 migration creates a stored `tsvector` from each snippet's title, content, and language, then adds a PostgreSQL GIN index. Public and owner-only searches use that vector. A blank search still lists all snippets that the caller is allowed to see.

## Running and checking the app

The commands below assume the required tools are already installed. They do not install tools or packages:

- `docker compose up --build` starts the API, PostgreSQL, and Redis. The API listens on `http://localhost:8080`.
- To run the frontend separately, use the scripts declared in `frontend/package.json`; Vite serves it on `http://localhost:5173`.
- `mvn test` runs backend tests. From `frontend`, `npm test` runs frontend tests and `npm run build` type-checks and builds the UI.

The frontend does not currently have a checked-in `package-lock.json`. Direct dependency versions are pinned in `frontend/package.json`, but transitive versions may vary. A lockfile should be generated with npm and committed before changing CI from `npm install` to `npm ci`.

## Operational and security notes

- `/actuator/health` reports application health, and `/actuator/health/readiness` checks the readiness state, PostgreSQL, and Redis. Prometheus metrics are at `/actuator/prometheus` and require application authentication.
- The rate limiter uses the request's remote address. Forwarded client-IP headers are honored only when the immediate proxy matches `TRUSTED_PROXY_REGEX`; the default trusts loopback only. In deployment, allow only known proxy addresses and prevent clients from bypassing the proxy.
- PostgreSQL data is persistent in the Compose volume. Redis is not the durable store. Follow the backup and restore guidance in the README and test restores.
- Compose credentials are for local development only. Use appropriate credentials, TLS, network restrictions, monitoring, and tested backups before exposing a deployment.
