# Coding Conventions

## Java Conventions
- Use constructor injection only; avoid field injection.
- Keep controllers thin; orchestration and business rules belong in service layer.
- Do not expose persistence entities directly in API responses. Use DTOs.
- Use explicit exceptions with global handlers; avoid catching `Exception` unless rethrowing with context.
- Keep method size small; extract helper methods when a method has multiple responsibilities.

## Naming and Packaging
- Use feature-first package layout for new code:
  - `com.railcab.reports.<feature>.controller`
  - `com.railcab.reports.<feature>.service`
  - `com.railcab.reports.<feature>.model`
  - `com.railcab.reports.<feature>.dto`
- Keep legacy layer packages unchanged until migrated (`controller`, `service`, `serviceImpl`).
- New service interfaces should end with `Service`; implementations should end with `ServiceImpl`.

## API and Security
- Keep API paths versioned under `/api/v1/reports/**`.
- Add OpenAPI metadata for new endpoints and keep response contracts stable.
- Enforce authentication and authorization by default; explicit public endpoints only.
- Apply rate limiting for heavy endpoints and include `429` response behavior in API docs.

## Data and Reliability
- Use archival policy config, not hardcoded retention values.
- Add idempotency guarantees for write endpoints where retries are expected.
- Ensure every external call has timeout + retry/circuit-breaker boundaries.
- Add structured logs with correlation IDs for every request path.

## Testing and Quality Gates
- Add/maintain unit tests for service logic and edge cases.
- Add controller tests for validation and auth behavior.
- Run `compileJava` and `test` before merge; fail fast on architecture rule violations.
