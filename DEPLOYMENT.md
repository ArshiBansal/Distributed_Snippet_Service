# Production deployment and operations

This guide describes a deployment shape for the current application; it is not a certification of production readiness. The repository builds a backend container only. Build the React frontend separately (`npm ci` and `npm run build` in `frontend/`) and publish the generated `frontend/dist/` directory to a static web server or CDN. Put both behind HTTPS and route `/api` to the backend. Do not expose PostgreSQL, Redis, or the backend directly to the public internet.

## Runtime configuration

The backend requires Java 21 and PostgreSQL and Redis reachable from the application. The checked-in `Dockerfile` builds the Spring Boot JAR with Maven and runs it as the unprivileged UID 10001 in a Java 21 JRE image. Build and tag that image in your own release process:

```powershell
docker build -t distributed-snippet-service:release .
```

Run the API on a private container/network interface and supply credentials through your platform's secret manager, not in the image, source control, or command-line arguments. Required application variables and supported operational settings:

| Variable / property | Purpose |
| --- | --- |
| `DATABASE_URL` | Required JDBC URL, for example `jdbc:postgresql://db.internal:5432/snippets`. For remote PostgreSQL, configure certificate-verified TLS in the JDBC URL (for example `sslmode=verify-full`) and make the required CA certificates available to the JVM. |
| `DATABASE_USERNAME`, `DATABASE_PASSWORD` | Least-privilege database identity and its secret. The password has no production default; the application must not start with a missing credential. |
| `REDIS_HOST`, `REDIS_PORT` | Redis endpoint. Spring Boot's standard `SPRING_DATA_REDIS_USERNAME`, `SPRING_DATA_REDIS_PASSWORD`, and `SPRING_DATA_REDIS_SSL_ENABLED=true` properties can configure Redis ACL authentication and TLS; verify the selected Redis service's TLS/auth mode before deployment. |
| `SERVER_PORT` | HTTP port inside the API container; defaults to `8080`. Terminate public TLS at the reverse proxy/load balancer. |
| `FRONTEND_ORIGIN` | Exact browser origin allowed by CORS, including scheme and port where applicable; defaults to the local Vite origin. Use the deployed frontend's HTTPS origin. |
| `TRUSTED_PROXY_REGEX` | Java regular expression for the IP addresses of trusted immediate reverse proxies. The default trusts loopback only. Restrict this to actual proxy addresses. |
| `SNIPPET_CLEANUP_INTERVAL` | Expired-snippet cleanup cadence as a Spring duration (default `PT5M`). |
| `SNIPPET_CLEANUP_BATCH_SIZE`, `SNIPPET_CLEANUP_MAX_BATCHES` | Bounded cleanup work per run (defaults `500` and `20`). Tune against database capacity and monitor backlog. |

Spring's Redis connection properties may also be supplied using standard `SPRING_DATA_REDIS_*` environment variables. Test connectivity, TLS, credentials, DNS, firewall rules, and failover behavior before routing user traffic. Redis stores sessions, rate-limit counters, and short-lived caches: Redis loss or eviction invalidates active sessions and may temporarily affect limits/cache, but PostgreSQL remains the durable source of snippet/account data. Use a protected, appropriately available Redis service with capacity and eviction settings that do not unexpectedly evict live sessions.

Flyway applies pending migrations automatically at API startup using the configured `DATABASE_USERNAME` and `DATABASE_PASSWORD`; that account therefore needs both application access and the schema privileges required by pending migrations. The current configuration does not provide a separate migration identity. If policy requires a runtime-only database role, use a separately controlled migration/deployment process and adjust application startup accordingly rather than assuming this application separates those credentials. Deploy one migration-capable instance at a time during schema changes. Back up first, review each new migration, and retain the prior application image. Migrations are forward-only in normal operation: roll back application code only when it remains compatible with the migrated schema; restore a tested database backup for schema/data recovery rather than editing Flyway history manually. V6 adds workspace invitations and activity records; both are durable PostgreSQL data, and activity is retained until its workspace is deleted.

## Reverse proxy and network boundaries

Serve the frontend over HTTPS and proxy `/api/` to the private API listener. The API does not serve the built frontend. For a single trusted proxy, the proxy should replace, not append to, the client-supplied forwarding address. Example Nginx directives for the API location:

```nginx
location /api/ {
    proxy_pass http://snippet-api:8080;
    proxy_set_header Host $host;
    proxy_set_header X-Forwarded-Proto $scheme;
    proxy_set_header X-Forwarded-For $remote_addr;
}
```

Only configure `TRUSTED_PROXY_REGEX` to match the proxy addresses that can connect directly to the application. Restrict the backend's inbound network policy so clients cannot bypass the proxy; otherwise a client could supply forwarding headers and circumvent the intended per-client rate limits. For multiple proxy hops, configure the complete trusted proxy chain and forwarding behavior deliberately, then verify the address observed by the application. Do not set a catch-all trusted-proxy expression.

If frontend and API are on separate origins, set `FRONTEND_ORIGIN` to the exact browser origin and allow only HTTPS between the client and each public endpoint. The app allows only its configured origin and does not enable credentialed CORS. Keep `/actuator/prometheus` reachable only by the authenticated monitoring identity on a trusted network. Health endpoints intentionally disclose no component details but are public at the application layer; expose them only to the orchestrator's trusted probe network. Keep other management routes private as well.

## Health, metrics, and capacity

- `GET /actuator/health` reports overall health, `GET /actuator/health/liveness` is the process liveness probe, and `GET /actuator/health/readiness` checks readiness, PostgreSQL, and Redis. These endpoints are public and suppress component details. Configure orchestrator probes with conservative startup/readiness delays to avoid restart loops during database migrations.
- `GET /actuator/prometheus` exposes Prometheus-format metrics and requires a valid application bearer session. Scrape it from a restricted monitoring network using a dedicated account/session and rotate that session per your credential policy. Do not publish it openly.
- `GET /api/health` is a lightweight application response and does not verify dependencies; use the Actuator readiness endpoint when deciding whether to send traffic.
- Rate limits are Redis-backed and shared across API instances: 12 authentication requests, 30 writes, and 180 reads per IP per 60 seconds. `Retry-After` is returned on throttling. Capacity planning should account for application connection pools (Hikari maximum 10 per API instance by default), Redis command load, request-body limits, and cleanup activity.
- The cleanup job deletes expired snippets in batches of at most `SNIPPET_CLEANUP_BATCH_SIZE × SNIPPET_CLEANUP_MAX_BATCHES` rows per run. It relies on PostgreSQL foreign-key cascades for versions, tags, and favorites.
- Alert on failed liveness/readiness probes, elevated 5xx/429 responses, database connection saturation, Redis unavailability/evictions, disk growth, failed migrations, and backup age. Metrics do not themselves create alerts; configure the monitoring platform.

## PostgreSQL backup and recovery

PostgreSQL contains durable accounts, snippets, workspaces, invitations, activity history, versions, tags, and favorites. Use your managed provider's consistent backup/PITR facility or scheduled `pg_dump` backups, encrypt backups at rest and in transit, store them separately from the database, and restrict restore access. Document and test recovery time and recovery point objectives. A successful backup job is not proof of recoverability: periodically restore into an isolated environment, verify migrations/application reads, and record the result.

For the local Compose database, a custom-format dump and restore can be performed from PowerShell as follows (these commands are examples for the development Compose service, not an automated production backup):

```powershell
cmd.exe /c "docker compose exec -T postgres pg_dump -U snippets -d snippets --format=custom > snippets.dump"
cmd.exe /c "docker compose exec -T postgres pg_restore -U snippets -d snippets --clean --if-exists < snippets.dump"
```

The restore example overwrites matching objects and should only be used against a disposable or deliberately recovered target. Validate the dump before relying on it and do not overwrite a live database without an approved recovery plan.

## Release and incident checklist

1. Review the code and migrations; build the API image and frontend assets in CI with pinned dependency locks.
2. Scan and promote immutable build artifacts; provide secrets via the deployment platform and verify HTTPS, origin, proxy trust, network rules, PostgreSQL TLS, and Redis authentication/TLS.
3. Back up PostgreSQL, deploy the API so Flyway can apply migrations, check readiness, and then publish/route the frontend. Avoid overlapping migration-capable rollout instances unless the migration behavior has been reviewed for that rollout strategy.
4. Verify registration/login, snippet read/write access, workspace authorization, rate limiting, and metrics scraping with a non-production account.
5. On incidents, use health/readiness and restricted metrics, check database and Redis connectivity, inspect deployment logs, and preserve relevant evidence. Rotate exposed credentials/sessions and restore PostgreSQL only through the tested recovery procedure.

The supplied Compose file is intended for local development: it uses a development password fallback and publishes loopback ports for PostgreSQL, Redis, and the API. Do not deploy it unchanged as a public production stack.
