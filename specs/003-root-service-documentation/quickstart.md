# Quickstart Validation Guide: Root Service Documentation

**Feature**: `003-root-service-documentation` | **Date**: 2026-12-10

Use the following validation scenarios after implementing `README.md` and updating `.specify/memory/constitution.md` to verify all requirements (`FR-001`–`FR-008`) and success criteria (`SC-001`–`SC-004`).

## 1. Verify Root Documentation Completeness & Accuracy

1. Confirm `README.md` exists in the repository root (`Test-Path README.md`).
2. Cross-check every section against [contracts/root-documentation-structure.md](file:///C:/USER_FILES/REPO/telemetry-service/specs/003-root-service-documentation/contracts/root-documentation-structure.md):
   - All 4 application REST endpoints (`POST /api/v1/events`, `GET /api/v1/events`, `GET /api/v1/events/{eventId}`, `GET /api/v1/events/summary`) and 3 Actuator endpoints (`/actuator/health`, `/actuator/metrics`, `/actuator/prometheus`) are documented with accurate HTTP methods, paths, status codes, JSON request/response examples, error payloads, and `curl` commands.
   - All technology stack entries match `pom.xml` and `docker-compose.yml` (Java 17, Spring Boot 3.4.5, Maven, Lombok, JUnit 5, Micrometer/OTel/OTLP/Prometheus, Jaeger).
   - All environment variables and default values match `src/main/resources/application.yml`.
3. Confirm no unimplemented or removed features are referenced (`FR-006`).

## 2. Verify Runnable Commands from `README.md`

1. Run the Maven test suite exactly as documented in `README.md`:
   ```powershell
   mvn test
   ```
   **Expected**: All existing JUnit 5 unit and integration tests pass with exit code `0`.

## 3. Verify Future-Change Governance Gate

1. Open `.specify/memory/constitution.md` and verify:
   - Version is `1.1.0` with updated `Sync Impact Report` and `Last Amended: 2026-12-10`.
   - `## Development Workflow & Quality Gates` includes the mandatory requirement to update `README.md` whenever functionalities, technologies, configuration, or operational setup change.
2. Open `README.md` and verify the **Documentation Maintenance** section clearly states the update triggers and references `.specify/memory/constitution.md`.
