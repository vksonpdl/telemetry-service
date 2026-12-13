# Quickstart Validation Guide: Split README Documentation

**Feature**: `010-split-readme-documentation`

## Validation Steps

1. **Line-Count & Conciseness Check**:
   - Confirm `README.md` is concise (at least 50% fewer lines than the original 363 lines).
2. **Content Completeness Check**:
   - Confirm all sections from the original `README.md` (overview, repository layout, technologies, dashboard, REST API & error contract, observability & resilience, prerequisites/env vars/run/test commands, documentation maintenance) are present in `README.md` or one of `docs/*.md`.
3. **Link Integrity Check**:
   - Verify every relative Markdown link in `README.md` (`docs/*.md`, `.specify/memory/constitution.md`, `src/main/resources/application.yml`) and every back-link (`../README.md`) in `docs/*.md` points to an existing file.
4. **Governance & Maintenance Gate Check**:
   - Confirm `.specify/memory/constitution.md` and `README.md` (`Documentation Maintenance`) both mandate synchronized updates to `README.md` and affected `docs/*.md` files on future changes.
5. **Test Suite Sanity Check**:
   - Run `mvn test` to confirm no unintended impact on build or tests.
