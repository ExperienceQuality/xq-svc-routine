# xq-svc-routine

Java 21 and Spring Boot service for managing workout routines, ordered sessions, and
exercise-history composition.

## Local development

Prerequisites: Java 21 and Docker (for the GHCR `xq-db` Postgres image used by tests and CI).

```shell
SPRING_PROFILES_ACTIVE=local ./gradlew bootRun
```

The `local` profile supplies localhost datasource defaults for database `xq`, user `routine_app`,
and Hikari schema `routine`. Point that profile at a running Postgres from the pinned
`xq-db` image in `src/main/resources/xq-db.properties`. Schema migrations are owned by `xq-db`;
this service does not run Flyway. Integration tests and CI start that same GHCR image via
Testcontainers / `docker run`.

## Source of truth

BDD scenarios under `src/e2e/resources/features` are the acceptance contract for the service.
`docs/routine-domain-contract.md` records the domain boundary, invariants, persistence decisions,
and exercise-service composition rules derived from those scenarios.

## Verification

```shell
./gradlew --no-daemon test
./gradlew --no-daemon bootJar
./gradlew --no-daemon e2e
```

Gradle `e2e` starts the pinned `xq-db` Postgres on host port `55433`, boots the packaged service
on port `18090`, and runs Cucumber against `http://127.0.0.1:18090`. Set `XQORB_BASE_URI` when
the service uses another URL. The E2E source set uses the JVM Test Kit dependency from GitHub
Packages and therefore needs `GITHUB_ACTOR` and `GITHUB_TOKEN` when dependency resolution
requires authentication.

## HTTP and dependencies

Health endpoints are `GET /livez` and `GET /readyz`. Routine CRUD and session operations are
served under `/api/v1/routines`; the OpenAPI document is available at
`src/main/resources/static/openapi/routine-service.yaml`.

Routine definitions and session mutations are local and must not call the exercise service.
The exercise service is a read-only downstream dependency used only when composing exercise
history for `GET /api/v1/routines/{id}/exercise-records`. Configure its base URL with
`EXERCISE_SERVICE_BASE_URL` (default `http://127.0.0.1:8090`). Downstream failures map to the
documented unavailable or bad-response contracts; routine definitions remain readable without
that dependency.

## CI and delivery

GitHub Actions keeps Build, Test, Publish, Deploy, and Deployment Smoke Test responsibilities
separate. Build and Test use the Gradle Wrapper and Java 21. Publish and Deploy are gated
delivery workflows; they must use immutable tested artifacts and repository/environment secrets,
never values committed to this repository.

Schema migrations are owned by `xq-db`. After cutover, Flyway will not run in this service;
do not rely on classpath migrations here for production schema changes.
