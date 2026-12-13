# Contract: Documentation Navigation & Maintenance Mapping

**Feature**: `010-split-readme-documentation`

## Bidirectional Link Contract

- `README.md` MUST link to:
  - `docs/dashboard.md`
  - `docs/api-reference.md`
  - `docs/observability.md`
  - `docs/setup-and-testing.md`
  - `.specify/memory/constitution.md`
- Each `docs/*.md` file MUST include a navigation link back to `../README.md`.

## Future Change → Documentation Update Mapping

| Change Area | Files Requiring Synchronized Update |
|---|---|
| Service overview, repo layout, or tech stack | `README.md` |
| Dashboard UI widgets, controls, or pagination | `docs/dashboard.md` (+ `README.md` if high-level summary changes) |
| REST endpoints, query params, payloads, or error codes | `docs/api-reference.md` (+ `README.md` if endpoint list/summary changes) |
| Actuator, tracing, logging, or Micrometer metrics | `docs/observability.md` (+ `README.md` if stack/summary changes) |
| Prerequisites, env vars, local run, or test commands | `docs/setup-and-testing.md` (+ `README.md` if quick-start changes) |
