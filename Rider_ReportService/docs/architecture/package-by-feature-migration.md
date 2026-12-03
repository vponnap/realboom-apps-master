# Package-by-Feature Migration Plan

## Goal
Move from mixed layer-oriented packages to feature-oriented packages without large-bang refactors.

## Target Structure
For each feature, use:
- `com.railcab.reports.<feature>.controller`
- `com.railcab.reports.<feature>.service`
- `com.railcab.reports.<feature>.service.impl`
- `com.railcab.reports.<feature>.model`
- `com.railcab.reports.<feature>.dto`
- `com.railcab.reports.<feature>.repository` (if needed)

Example features in this codebase:
- `reports`
- `systemconfig`
- `templateconfig`
- `customfield`
- `audit`
- `archival`
- `stats`
- `dashboard`

## Migration Policy
- Do not move all packages in one PR.
- Migrate one feature per PR with tests.
- Keep public API contracts unchanged during internal package moves.
- Use adapter facades where a moved feature still serves legacy callers.

## Recommended Order
1. `stats` (smaller surface area).
2. `audit` (clear domain boundary).
3. `templateconfig` and `customfield`.
4. `systemconfig`.
5. `reports` orchestration.

## Definition of Done (per feature)
- Feature classes are colocated in a single root package.
- Controllers depend on service interfaces, not implementations.
- Existing tests pass; new package-level architecture tests added.
- No endpoint path or request/response schema regressions.

## Non-Goals
- No behavior changes.
- No data model or API contract rewrites.
- No cross-feature renaming outside migrated scope.
