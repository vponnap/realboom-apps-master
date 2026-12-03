# Design Pattern Catalog and Usage Guide

Date: 2026-04-12  
Scope: `Rider_ReportService`

## 1. Purpose

This document is the working reference for design patterns used in the reports backend.  
It explains:
- where each pattern is implemented,
- why it is used,
- what engineering benefit it provides,
- how to extend it without reintroducing branching-heavy code.

---

## 2. Pattern Catalog (Existing + New)

### 2.1 Pipeline Pattern

**Where**
- `src/main/java/com/railcab/reports/execution/ReportExecutionPipeline.java`

**Use**
- Models report execution as ordered stages: validation, config load, data fetch, generation, delivery, persistence.

**Benefits**
- Consistent execution lifecycle.
- Better observability through stage tracking.
- Easier to insert new steps without controller/service sprawl.

---

### 2.2 Factory + Strategy (Datasource Selection)

**Where**
- `src/main/java/com/railcab/reports/datasources/factory/DataSourceFactory.java`
- datasource clients implementing `UnifiedDataSourceClient`

**Use**
- Resolves provider-specific datasource client from enum key.

**Benefits**
- Open/closed extension for new datasource providers.
- Removes provider `switch` logic from use-case services.

---

### 2.3 Strategy (Report Format Writers) [New]

**Where**
- `src/main/java/com/railcab/reports/serviceImpl/format/ReportFormatWriterStrategy.java`
- `.../CsvReportFormatWriterStrategy.java`
- `.../XlsxReportFormatWriterStrategy.java`
- `.../PdfReportFormatWriterStrategy.java`
- integrated in `src/main/java/com/railcab/reports/serviceImpl/ReportFileGeneratorImpl.java`

**Use**
- Replaces format `switch` branches with pluggable format handlers.

**Benefits**
- New format addition is isolated to one class.
- Shared generator flow remains unchanged.
- Reduces duplicate logic between normal generation and preview generation.

---

### 2.4 Strategy/Registry (Provider Handling) [New]

**Where**
- `src/main/java/com/railcab/reports/serviceImpl/ReportDownloadService.java`
- `src/main/java/com/railcab/reports/serviceImpl/SystemConfigurationServiceImpl.java`

**Use**
- Storage download handlers and provider validators/mappers are resolved by map registry instead of `switch`.

**Benefits**
- Provider-specific behavior is extensible and explicit.
- Lower risk of accidental regression when adding providers.
- Cleaner testability for provider branches.

---

### 2.5 State Pattern (Metadata Lifecycle) [New]

**Where**
- `src/main/java/com/railcab/reports/metadata/ReportsMetadataStateMachine.java`
- used by:
  - `execution/ReportExecutionPipeline`
  - `serviceImpl/ManualReportExecutionService`
  - `serviceImpl/ManualExecutionOutcomeService`
  - `serviceImpl/ManualReportPreparationService`
  - `serviceImpl/ReportMetadataServiceImpl`
  - `serviceImpl/ReportJobCommandService`
  - `serviceImpl/ReportJobQueryService`
  - `serviceImpl/ScheduledReportExecutionService`
  - `execution/ReportRetryHandler`

**Use**
- Centralizes transitions for `ReportsMetadata` status fields:
  - queued
  - in-progress
  - generated
  - success
  - failed
  - cancelled

**Benefits**
- Consistent status transitions across scheduler/manual/retry/job APIs.
- Reduced duplicate status-setting code.
- Safer lifecycle evolution (single place to change transition behavior).

---

### 2.6 Command Pattern (Execution Steps) [New]

**Where**
- `src/main/java/com/railcab/reports/execution/command/ReportExecutionCommand.java`
- `src/main/java/com/railcab/reports/execution/command/ReportExecutionCommandRunner.java`
- applied in `src/main/java/com/railcab/reports/serviceImpl/ManualReportExecutionService.java`

**Use**
- Encapsulates each manual flow step as a command with step number + description + execution logic.

**Benefits**
- Uniform step logging and timing.
- Clear separation between orchestration and step implementation.
- Simplifies addition/reordering of manual execution steps.

---

### 2.7 Policy Pattern (Retry Eligibility) [New]

**Where**
- `src/main/java/com/railcab/reports/execution/retry/ReportRetryPolicy.java`
- `src/main/java/com/railcab/reports/execution/retry/DefaultReportRetryPolicy.java`
- integrated in `src/main/java/com/railcab/reports/execution/ReportRetryHandler.java`

**Use**
- Encapsulates retry eligibility rules from handler flow control.

**Benefits**
- Retry rules can evolve without rewriting handler orchestration.
- Enables future policy variants (tenant/product/priority-specific).

---

### 2.8 Builder Pattern (Document and Metric Builders)

**Where**
- XLSX builders under `src/main/java/com/railcab/reports/xlsx/*`
- PDF builders (`PdfBodyBuilder`, `PdfFooterBuilder`)
- Dashboard chart builders (`dashboard/metric/*Builder*`)

**Use**
- Builds complex documents/metrics progressively from data + config.

**Benefits**
- Improves readability for complex object construction.
- Encourages composable rendering pipelines.

---

### 2.9 Facade Pattern

**Where**
- `src/main/java/com/railcab/reports/execution/ReportDeliveryFacade.java`

**Use**
- Provides a simplified entry point for delivery fallback orchestration.

**Benefits**
- Shields callers from delivery subsystem details.
- Consolidates fallback behavior.

---

### 2.10 Domain Event Pattern [New]

**Where**
- Event model:
  - `src/main/java/com/railcab/reports/domain/events/ReportJobLifecycleEvent.java`
  - `src/main/java/com/railcab/reports/domain/events/ReportJobLifecycleEventType.java`
  - `src/main/java/com/railcab/reports/domain/events/ReportUserNotificationEvent.java`
- Event publisher:
  - `src/main/java/com/railcab/reports/domain/events/ReportDomainEventPublisher.java`
- Event listeners:
  - `src/main/java/com/railcab/reports/domain/events/ReportJobLifecycleEventListener.java`
  - `src/main/java/com/railcab/reports/domain/events/ReportUserNotificationEventListener.java`
  - `src/main/java/com/railcab/reports/domain/events/ReportJobLifecycleMetricsListener.java`
  - `src/main/java/com/railcab/reports/domain/events/ReportJobLifecycleWebhookListener.java`
- Integrated producers:
  - `serviceImpl/ReportJobCommandService`
  - `serviceImpl/ReportJobQueryService`
  - `serviceImpl/ScheduledReportExecutionService`
  - `execution/ReportExecutionPipeline`
  - `serviceImpl/ManualExecutionOutcomeService`
  - `serviceImpl/ManualReportExecutionService`

**Use**
- Producers publish domain events for lifecycle transitions and user-visible status messages.
- Listeners execute side effects (audit logging and websocket/user notification delivery).

**Benefits**
- Orchestration services are no longer tightly coupled to side-effect services.
- Easier to add new side effects (metrics, webhooks, external bus) without changing core execution code.
- Better separation of command flow vs. integration concerns.
- Lifecycle metrics stream can be added via listener-only changes.

---

### 2.11 Chain of Responsibility (Failure Resolution) [New]

**Where**
- `src/main/java/com/railcab/reports/execution/failure/ReportFailureResolver.java`
- `src/main/java/com/railcab/reports/execution/failure/ReportFailureResolutionChain.java`
- `src/main/java/com/railcab/reports/execution/failure/AesMissingFailureResolver.java`
- `src/main/java/com/railcab/reports/execution/failure/ProviderTransientFailureResolver.java`
- `src/main/java/com/railcab/reports/execution/failure/TenantScopedTransientFailureResolver.java`
- `src/main/java/com/railcab/reports/execution/failure/TransientOperationFailureResolver.java`
- `src/main/java/com/railcab/reports/execution/failure/DefaultFailureResolver.java`
- integrated in `src/main/java/com/railcab/reports/execution/ReportExecutionPipeline.java`

**Use**
- Failure mapping is resolved through ordered handlers instead of hardcoded condition checks in orchestration.

**Benefits**
- Adding new failure-specific user code/message handling is isolated to a new resolver.
- Keeps pipeline logic focused on flow, not exception-branch internals.
- Retryable vs non-retryable decisions are now encoded in failure mapping, reducing orchestration branching.

---

### 2.12 Specification Pattern (Validation Rules) [New]

**Where**
- Core framework:
  - `src/main/java/com/railcab/reports/validation/spec/ValidationSpecification.java`
  - `src/main/java/com/railcab/reports/validation/spec/ValidationFailure.java`
  - `src/main/java/com/railcab/reports/validation/spec/CompositeValidationSpecification.java`
- Request specifications:
  - `.../request/CommonRequestHasPayloadSpecification.java`
  - `.../request/CommonRequestProductNameSpecification.java`
  - `.../request/ReportSpecOutputFileNameSpecification.java`
  - `.../request/ReportsMetadataIdSpecification.java`
- System configuration specifications:
  - `.../systemconfig/ProviderTypeSpecification.java`
  - `.../systemconfig/StorageConfigPresentSpecification.java`
  - `.../systemconfig/MailConfigPresentSpecification.java`
  - `.../systemconfig/SmtpMailConfigRequiredFieldsSpecification.java`
- Archival correction specifications:
  - `.../archival/ArchivalCorrectionCollectionSpecification.java`
  - `.../archival/ArchivalCorrectionIdSpecification.java`
  - `.../archival/ArchivalCorrectionFieldsSpecification.java`
- Integrated consumers:
  - `serviceImpl/ManualReportPreparationService`
  - `serviceImpl/ReportJobCommandService`
  - `serviceImpl/ReportJobQueryService`
  - `serviceImpl/SystemConfigurationServiceImpl`
  - `archival/service/ArchivalCorrectionService`

**Use**
- Validation rules are expressed as composable specifications returning typed failures.
- Entry services compose specs per use-case instead of hardcoded ad hoc checks.

**Benefits**
- Reusable, testable validation rules.
- Clear separation of validation intent from orchestration logic.
- Easier to enforce consistent error messages/codes across endpoints.

---

## 3. How To Extend Patterns

### 3.1 Add a New Report Format
1. Implement `ReportFormatWriterStrategy`.
2. Return new `ReportFormatEnum` in `format()`.
3. Register as Spring `@Component`.
4. No changes required in main generator flow.

### 3.2 Add a New Storage/Mail Provider
1. Add provider-specific mapper/validator/handler.
2. Register it in the relevant registry map.
3. Avoid adding new `switch` branches.

### 3.3 Add a New Manual Execution Step
1. Add a new command invocation in `ManualReportExecutionService`.
2. Keep side effects inside command body.
3. Preserve step numbering for audit/log continuity.

### 3.4 Add/Modify Metadata Lifecycle States
1. Update `ReportsMetadataStateMachine`.
2. Adjust transition semantics in one place.
3. Reuse state machine methods from all orchestration flows.

### 3.5 Add New Side Effects for Lifecycle Changes
1. Publish an appropriate domain event through `ReportDomainEventPublisher`.
2. Create or extend an `@EventListener`.
3. Keep producers free from direct integration calls.

### 3.6 Add New Failure Mapping Rules
1. Implement `ReportFailureResolver`.
2. Add `@Order` if precedence is required.
3. Return user-safe code/message via `ReportFailureMapping`.

### 3.7 Add New Validation Rules
1. Implement `ValidationSpecification<T>`.
2. Return `ValidationFailure` with explicit message and code.
3. Compose via `CompositeValidationSpecification` in the target use-case service.

---

## 4. Benefits Achieved in Current Refactor

- Reduced direct status mutation duplication across execution flows.
- Reduced provider branching and format branching.
- Isolated retry decisions from retry orchestration.
- Standardized manual step execution logs and timing.
- Improved extension model for providers/formats/states.

---

## 5. Pending Pattern Opportunities

1. **Domain Event pattern for side effects**
   - Implemented for job lifecycle, user notifications, lifecycle metrics stream listener, and optional webhook listener.
   - Remaining scope: none in current scope.
2. **Chain of Responsibility for pipeline failure handling**
   - Implemented for user code/message mapping, retryability flags, provider-scoped transient failures, and tenant-scoped transient failures.
   - Remaining scope: none in current scope.
3. **Specification pattern for validation rules**
   - Implemented for request checks, system-configuration provider/storage/mail deep validation, and archival-correction request constraints.
   - Remaining scope: none in current scope.

---

## 6. Review Checklist for New PRs

- No new provider/format `switch` when registry/strategy exists.
- Metadata status updates go through `ReportsMetadataStateMachine`.
- Retry conditions go through `ReportRetryPolicy`.
- Manual step additions use command runner.
- Side effects for lifecycle/notifications should use domain events.
- New complex construction favors builders over long constructors.

---

## 7. Application-Wide Pattern Mapping (Existing Modules Included)

### 7.1 API and Orchestration Layer

**Modules**
- `controller/*`
- `serviceImpl/ReportGenerationOrchestratorImpl`
- `serviceImpl/ManualReportExecutionService`
- `serviceImpl/ScheduledReportExecutionService`
- `serviceImpl/ReportJobCommandService`
- `serviceImpl/ReportJobQueryService`

**Pattern Use**
- Facade/Orchestrator for endpoint flow coordination.
- Command for manual execution steps.
- Specification for request guards.
- Domain events for side effects.

**Primary Benefits**
- Controller classes remain endpoint-focused.
- Core flows can be extended with less branching.
- Side effects remain decoupled from orchestration.

### 7.2 Execution Core Layer

**Modules**
- `execution/ReportExecutionPipeline`
- `execution/ReportRetryHandler`
- `execution/retry/*`
- `execution/failure/*`
- `metadata/ReportsMetadataStateMachine`

**Pattern Use**
- Pipeline for ordered execution stages.
- Policy for retry eligibility.
- Chain of Responsibility for failure mapping.
- State pattern for metadata transitions.

**Primary Benefits**
- Deterministic execution lifecycle.
- Single source of truth for status changes.
- Failure handling can evolve safely per resolver.

### 7.3 Data, Provider, and Delivery Layer

**Modules**
- `datasources/factory/*`
- `serviceImpl/format/*`
- `serviceImpl/ReportDownloadService`
- `serviceImpl/SystemConfigurationServiceImpl`
- `serviceImpl/ReportDeliveryServiceImpl`
- `serviceImpl/ReportArtifactStorageService`
- `serviceImpl/ReportSftpDeliveryService`

**Pattern Use**
- Factory/Strategy for data source and format resolution.
- Registry/Strategy for provider mapping and validations.
- Facade for delivery fallback orchestration.

**Primary Benefits**
- New providers and formats are onboarded with minimal churn.
- Lower regression risk in existing execution paths.
- Better separation of transport-specific behavior.

### 7.4 Rendering and Analytics Layer

**Modules**
- `xlsx/*`
- `pdf/*`
- `dashboard/metric/*`

**Pattern Use**
- Builder pattern for complex document/chart construction.

**Primary Benefits**
- Incremental, readable construction logic.
- Lower cognitive load for large rendering code paths.

### 7.5 Cross-Cutting Validation and Integration Layer

**Modules**
- `validation/spec/*`
- `domain/events/*`
- `test/.../ArchitectureRulesTest`

**Pattern Use**
- Specification for reusable validation rules.
- Domain event publisher/listener contracts for integrations.
- Architecture tests as governance pattern.

**Primary Benefits**
- Reusable validation with consistent error semantics.
- New integrations added without modifying core flows.
- Rule-based prevention of architecture regressions.

---

## 8. One-After-Another Implementation Order (For New Refactor Work)

Use this sequence when extending patterns to another legacy module:

1. Introduce service contract first (`service/*`) and move orchestration to `serviceImpl/*`.
2. Extract request validation into `ValidationSpecification` implementations.
3. Replace branch-heavy provider/format logic with Strategy/Registry.
4. Route status transitions through `ReportsMetadataStateMachine`.
5. Move retry conditions into `ReportRetryPolicy` variant(s) as needed.
6. Publish domain events for external side effects; keep listeners integration-specific.
7. Extract exception-to-user mapping into `ReportFailureResolver` chain.
8. Add/adjust ArchUnit guardrails for the new boundary to prevent regressions.

Expected outcome for each step:
- Lower coupling in endpoint/orchestration classes.
- Safer extension points for new providers and report types.
- More reliable and testable lifecycle/error behavior.
