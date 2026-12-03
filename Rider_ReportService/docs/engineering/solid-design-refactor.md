# SOLID Design Refactor Log

Date: 2026-04-12  
Scope: `Rider_ReportService`

## 1. Objective

Implement practical SOLID improvements in high-impact modules without changing business behavior.

## 2. Implemented Changes (Step-by-Step)

### Step 1: Enforce Dependency Inversion in orchestration layer

Problem:
- Orchestrator depended on concrete implementation (`MerchantServiceImpl`) instead of abstraction.

Change:
- Replaced concrete dependency with interface dependency (`MerchantService`).

Updated file:
- `src/main/java/com/railcab/reports/serviceImpl/ReportGenerationOrchestratorImpl.java`

SOLID mapping:
- DIP: High-level module now depends on abstraction.

---

### Step 2: Enforce Dependency Inversion in delivery layer

Problem:
- Delivery service used concrete `S3ServiceImpl` for presigned URL generation.

Change:
- Removed concrete `S3ServiceImpl` dependency.
- Reused existing `S3Service` interface for presigned URL generation.

Updated file:
- `src/main/java/com/railcab/reports/serviceImpl/ReportDeliveryServiceImpl.java`

SOLID mapping:
- DIP: Delivery module now depends only on `S3Service` contract.

---

### Step 3: Replace field injection with constructor injection (Dashboard)

Problem:
- Field injection with `@Autowired` in controller.

Change:
- Converted to constructor injection with `final` dependency.

Updated file:
- `src/main/java/com/railcab/reports/dashboard/controller/DashboardController.java`

SOLID mapping:
- DIP + better testability and immutability.

---

### Step 4: Replace field injection with constructor injection (Security filter)

Problem:
- `JwtAuthenticationFilter` used field injection for required collaborators.

Change:
- Converted to constructor injection for `TokenUtility` and `ObjectMapper`.

Updated file:
- `src/main/java/com/railcab/reports/filter/JwtAuthenticationFilter.java`

SOLID mapping:
- DIP + explicit dependencies.

---

### Step 5: Replace field injection with constructor injection (Notifications)

Problem:
- `NotificationController` mixed constructor-injected and field-injected dependencies.

Change:
- Converted `SimpMessagingTemplate` to constructor injection.
- Removed Lombok constructor shortcut to keep constructor explicit.

Updated file:
- `src/main/java/com/railcab/reports/notification/NotificationController.java`

SOLID mapping:
- SRP support (cleaner wiring) + DIP.

---

### Step 6: Add architecture guardrail for constructor injection

Problem:
- No automated rule to prevent `@Autowired` fields in controllers.

Change:
- Added ArchUnit rule to fail when a `@Controller`/`@RestController` has field-level `@Autowired`.

Updated file:
- `src/test/java/com/railcab/reports/ArchitectureRulesTest.java`

SOLID mapping:
- Governance for DIP-aligned injection style.

---

### Step 7 (Phase 2): Extract communication notifier from delivery service

Problem:
- `ReportDeliveryServiceImpl` mixed file delivery logic with notification payload construction and NMS WebClient calls.
- This violated SRP and made delivery behavior harder to test and evolve.

Change:
- Introduced dedicated component `ReportCommunicationNotifier`.
- Moved communication event payload creation and NMS call logic out of `ReportDeliveryServiceImpl`.
- Rewired delivery service to delegate notification responsibilities to the new component.

Updated files:
- `src/main/java/com/railcab/reports/notification/ReportCommunicationNotifier.java`
- `src/main/java/com/railcab/reports/serviceImpl/ReportDeliveryServiceImpl.java`

SOLID mapping:
- SRP: delivery service now focuses on artifact delivery orchestration.
- DIP: delivery service depends on notifier abstraction component rather than low-level notification plumbing.

---

### Step 8 (Phase 2): Remove dead helper code after extraction

Problem:
- Post-extraction, email-body helper methods in delivery service became unused.

Change:
- Removed dead private helper methods from `ReportDeliveryServiceImpl`.

Updated file:
- `src/main/java/com/railcab/reports/serviceImpl/ReportDeliveryServiceImpl.java`

SOLID mapping:
- SRP + cleaner class surface; lower maintenance overhead.

---

### Step 9 (Phase 2): Extract manual report orchestration flow from main orchestrator

Problem:
- `ReportGenerationOrchestratorImpl` contained a large manual-trigger execution flow and helper methods, mixing scheduler/job concerns with manual use-case orchestration.

Change:
- Introduced dedicated `ManualReportExecutionService`.
- Moved manual trigger execution flow and associated helper methods into the new class.
- Updated `ReportGenerationOrchestratorImpl#triggerReport` to delegate to this collaborator.

Updated files:
- `src/main/java/com/railcab/reports/serviceImpl/ManualReportExecutionService.java`
- `src/main/java/com/railcab/reports/serviceImpl/ReportGenerationOrchestratorImpl.java`

SOLID mapping:
- SRP: separated manual-report use case from the general orchestrator.
- DIP: orchestrator now coordinates via collaborator dependency rather than owning all manual execution internals.

---

### Step 10 (Phase 2): Extract preview-report generation flow from orchestrator

Problem:
- Preview generation concerns (validation, data fetch, in-memory file generation, response shaping) were embedded in `ReportGenerationOrchestratorImpl`.

Change:
- Added dedicated `ReportPreviewService` containing preview flow and helpers.
- Updated orchestrator preview endpoint method to delegate.

Updated files:
- `src/main/java/com/railcab/reports/serviceImpl/ReportPreviewService.java`
- `src/main/java/com/railcab/reports/serviceImpl/ReportGenerationOrchestratorImpl.java`

SOLID mapping:
- SRP: separates preview use case from orchestration and job/scheduler responsibilities.
- DIP: orchestrator depends on collaborator for preview behavior.

---

### Step 11 (Phase 2): Extract scheduled/job execution flow from orchestrator

Problem:
- Scheduled/job execution (`executeJob`) was still embedded in `ReportGenerationOrchestratorImpl`, coupling job lifecycle handling with unrelated concerns.

Change:
- Added `ScheduledReportExecutionService` to own job lifecycle orchestration.
- Updated orchestrator `executeJob` to delegate directly.

Updated files:
- `src/main/java/com/railcab/reports/serviceImpl/ScheduledReportExecutionService.java`
- `src/main/java/com/railcab/reports/serviceImpl/ReportGenerationOrchestratorImpl.java`

SOLID mapping:
- SRP: separates scheduled/job execution use case from API-facing orchestrator responsibilities.
- DIP: orchestrator now depends on dedicated collaborator for scheduled job behavior.

---

### Step 12 (Phase 2): Extract report download/storage resolution flow from orchestrator

Problem:
- Download handling and storage-provider branching logic (S3 vs SFTP) was still in `ReportGenerationOrchestratorImpl`.

Change:
- Added dedicated `ReportDownloadService` for download request mapping, configuration resolution, and provider-specific response handling.
- Updated orchestrator `downloadReport(...)` to delegate.

Updated files:
- `src/main/java/com/railcab/reports/serviceImpl/ReportDownloadService.java`
- `src/main/java/com/railcab/reports/serviceImpl/ReportGenerationOrchestratorImpl.java`

SOLID mapping:
- SRP: isolates download/use-case logic from orchestrator.
- DIP: orchestrator collaborates with dedicated download service rather than embedding provider branching.

---

### Step 13 (Phase 2): Cleanup orchestrator dependency surface and add complexity guardrail

Problem:
- After use-case extraction, `ReportGenerationOrchestratorImpl` still carried legacy constructor dependencies and imports no longer used.
- There was no enforceable guardrail to prevent orchestrator classes from becoming over-coupled again.

Change:
- Removed unused fields/imports/constructor dependencies from `ReportGenerationOrchestratorImpl`.
- Added ArchUnit rule to cap orchestrator field count (`<= 12`) for classes ending with `OrchestratorImpl`.

Updated files:
- `src/main/java/com/railcab/reports/serviceImpl/ReportGenerationOrchestratorImpl.java`
- `src/test/java/com/railcab/reports/ArchitectureRulesTest.java`

SOLID mapping:
- SRP: keeps orchestration class focused and lean.
- DIP: reduces unnecessary collaborator coupling.
- Governance: introduces architecture test to prevent regression.

---

### Step 14 (Phase 2): Split delivery staging and SFTP dispatch into dedicated services

Problem:
- `ReportDeliveryServiceImpl` still mixed artifact staging, transport dispatch, and notification coordination.

Change:
- Added `ReportArtifactStorageService` for S3 staging concerns.
- Added `ReportSftpDeliveryService` for optional SFTP transfer concerns.
- Updated `ReportDeliveryServiceImpl` to orchestrate these collaborators and keep notification coordination.
- Added ArchUnit rule to cap `ReportDeliveryServiceImpl` field count (`<= 8`) to avoid regression.

Updated files:
- `src/main/java/com/railcab/reports/serviceImpl/ReportArtifactStorageService.java`
- `src/main/java/com/railcab/reports/serviceImpl/ReportSftpDeliveryService.java`
- `src/main/java/com/railcab/reports/serviceImpl/ReportDeliveryServiceImpl.java`
- `src/test/java/com/railcab/reports/ArchitectureRulesTest.java`

SOLID mapping:
- SRP: delivery orchestration, storage staging, and SFTP dispatch are now separate responsibilities.
- DIP: delivery implementation depends on focused collaborators.
- Governance: complexity guardrail added for delivery service.

---

### Step 15 (Phase 2): Extract manual preparation concerns from manual execution service

Problem:
- `ManualReportExecutionService` still contained mixed responsibilities: request validation, spec/config loading, row-count validation, and data-fetch failure handling.

Change:
- Added `ManualReportPreparationService` to own manual preparation concerns:
  - request validation
  - report spec loading
  - system configuration validation
  - row-count validation
  - data fetch + failure mapping
- Updated `ManualReportExecutionService` to delegate these concerns.
- Added field-count guardrail for `ManualReportExecutionService` (`<= 14`) to prevent dependency growth.

Updated files:
- `src/main/java/com/railcab/reports/serviceImpl/ManualReportPreparationService.java`
- `src/main/java/com/railcab/reports/serviceImpl/ManualReportExecutionService.java`
- `src/test/java/com/railcab/reports/ArchitectureRulesTest.java`

SOLID mapping:
- SRP: preparation flow separated from execution/finalization flow.
- DIP: manual execution depends on a focused collaborator for pre-execution responsibilities.
- Governance: complexity guardrail added for manual execution service.

---

### Step 16 (Phase 2): Extract manual outcome/failure handling from manual execution service

Problem:
- `ManualReportExecutionService` still owned metadata finalization and global-failure response handling, mixing execution path with outcome/error policy.

Change:
- Added `ManualExecutionOutcomeService` to own:
  - metadata creation
  - success finalization/persistence updates
  - global failure mapping, notification, and API error response
- Updated `ManualReportExecutionService` to delegate these concerns.
- Tightened `ManualReportExecutionService` field-count guardrail from `<= 14` to `<= 12`.

Updated files:
- `src/main/java/com/railcab/reports/serviceImpl/ManualExecutionOutcomeService.java`
- `src/main/java/com/railcab/reports/serviceImpl/ManualReportExecutionService.java`
- `src/test/java/com/railcab/reports/ArchitectureRulesTest.java`

SOLID mapping:
- SRP: execution flow now separated from outcome/error policy handling.
- DIP: execution service delegates outcome responsibilities to a focused collaborator.
- Governance: stricter complexity bound to protect future maintainability.

---

### Step 17 (Phase 2): Extract manual dispatch responsibilities and tighten manual-service guardrails

Problem:
- `ManualReportExecutionService` still contained file generation, delivery dispatch, and stream-response building responsibilities.

Change:
- Added `ManualReportDispatchService` to own:
  - report file generation dispatch to generator executor
  - delivery dispatch to delivery executor
  - response stream building from stored artifact
- Updated `ManualReportExecutionService` to delegate dispatch/stream concerns.
- Tightened and expanded architecture guardrails:
  - `ManualReportExecutionService` field bound changed to `<= 10`
  - added field-count guardrails for:
    - `ManualReportPreparationService` (`<= 6`)
    - `ManualExecutionOutcomeService` (`<= 8`)

Updated files:
- `src/main/java/com/railcab/reports/serviceImpl/ManualReportDispatchService.java`
- `src/main/java/com/railcab/reports/serviceImpl/ManualReportExecutionService.java`
- `src/test/java/com/railcab/reports/ArchitectureRulesTest.java`

SOLID mapping:
- SRP: dispatch concerns removed from manual execution service.
- DIP: manual execution collaborates with dedicated dispatch service.
- Governance: manual-flow components now have bounded complexity guardrails.

---

### Step 18 (Phase 2): Remove legacy dead-code blocks in delivery service and tighten guardrail baselines

Problem:
- `ReportDeliveryServiceImpl` still contained large commented legacy logic blocks that no longer represented active behavior.
- Guardrail thresholds could be tightened to current post-refactor baseline.

Change:
- Removed obsolete commented-out legacy blocks from `ReportDeliveryServiceImpl` while keeping behavior unchanged.
- Tightened architecture thresholds:
  - `ReportDeliveryServiceImpl` field bound `<= 6` (was `<= 8`)
  - `ManualReportExecutionService` field bound `<= 8` (was `<= 10`)
- Added new field-count guardrail:
  - `ManualReportDispatchService` field bound `<= 6`

Updated files:
- `src/main/java/com/railcab/reports/serviceImpl/ReportDeliveryServiceImpl.java`
- `src/test/java/com/railcab/reports/ArchitectureRulesTest.java`

SOLID mapping:
- SRP: clearer implementation focused on active responsibilities only.
- Governance: tighter complexity bounds aligned to current design baseline.

---

### Step 19 (Phase 2): Extract report-job query/cancel responsibilities from controller

Problem:
- `ReportGenerationController` still contained job query/status/cancel business logic, making the controller heavy and reducing endpoint-focused clarity.

Change:
- Added `ReportJobQueryService` to own:
  - job status response assembly
  - job cancellation flow + audit publish
  - job fetch-by-id flow
- Updated `ReportGenerationController` endpoints to delegate:
  - `getReportJobStatus`
  - `cancelReportJob`
  - `getById`
- Added a field-count guardrail for `ReportGenerationController` (`<= 10`) to avoid regression.

Updated files:
- `src/main/java/com/railcab/reports/serviceImpl/ReportJobQueryService.java`
- `src/main/java/com/railcab/reports/controller/ReportGenerationController.java`
- `src/test/java/com/railcab/reports/ArchitectureRulesTest.java`

SOLID mapping:
- SRP: controller stays endpoint-focused while query/cancel logic moves to service layer.
- DIP: controller depends on focused collaborator for job-query use cases.
- Governance: controller complexity now bounded by architecture test.

---

### Step 20 (Phase 2): Extract job-command flow from controller and tighten job/controller guardrails

Problem:
- `ReportGenerationController` still directly owned job-command/enqueue behavior and retained legacy injected dependencies no longer required after previous extractions.

Change:
- Added `ReportJobCommandService` to own report-job enqueue command flow.
- Updated controller `createReportJob` to delegate to command service.
- Removed stale controller dependencies and constructor parameters that were no longer used.
- Tightened and expanded guardrails:
  - `ReportGenerationController` field bound tightened to `<= 8`
  - added field-count guardrails for:
    - `ReportJobCommandService` (`<= 7`)
    - `ReportJobQueryService` (`<= 4`)

Updated files:
- `src/main/java/com/railcab/reports/serviceImpl/ReportJobCommandService.java`
- `src/main/java/com/railcab/reports/controller/ReportGenerationController.java`
- `src/test/java/com/railcab/reports/ArchitectureRulesTest.java`

SOLID mapping:
- SRP: command/query flows separated from controller endpoint orchestration.
- DIP: controller depends on focused command/query collaborators.
- Governance: bounded complexity for controller and job services.

---

### Step 21 (Phase 2): Extract job-download endpoint logic from controller

Problem:
- `ReportGenerationController#download(jobId)` still contained inline artifact lookup/response logic.
- The method returned a placeholder `ByteArrayResource` backed by `null` bytes instead of delegating to the existing storage-aware download path.

Change:
- Added `ReportJobQueryService#download(String jobId)` to own:
  - job-id validation
  - metadata lookup and 404 handling
  - delegation to existing provider-aware download flow via orchestrator
- Updated controller `/jobs/{jobId}/download` endpoint to delegate directly to `ReportJobQueryService`.
- Removed now-unused imports from `ReportGenerationController`.
- Tightened controller complexity guardrail:
  - `ReportGenerationController` field bound changed to `<= 6` (was `<= 8`).

Updated files:
- `src/main/java/com/railcab/reports/serviceImpl/ReportJobQueryService.java`
- `src/main/java/com/railcab/reports/controller/ReportGenerationController.java`
- `src/test/java/com/railcab/reports/ArchitectureRulesTest.java`

SOLID mapping:
- SRP: controller now remains endpoint-focused with no inline download business logic.
- DIP: controller delegates job-download use case to query service collaborator.
- Governance: tighter controller bound aligned with current reduced responsibility.

---

### Step 22 (Phase 2): Consolidate current-user resolution for job services

Problem:
- `ReportJobCommandService` and `ReportJobQueryService` duplicated security-context username extraction logic.
- Repetition increases maintenance risk and creates inconsistent null-handling over time.

Change:
- Added reusable utility `SecurityContextUtil` with `currentUsernameOrNull()`.
- Replaced duplicated username extraction blocks in:
  - `ReportJobCommandService#enqueueReportJob`
  - `ReportJobQueryService#cancelReportJob`

Updated files:
- `src/main/java/com/railcab/reports/util/SecurityContextUtil.java`
- `src/main/java/com/railcab/reports/serviceImpl/ReportJobCommandService.java`
- `src/main/java/com/railcab/reports/serviceImpl/ReportJobQueryService.java`

SOLID mapping:
- SRP: job services focus on command/query business flow, not auth-context plumbing.
- DRY support for maintainability: one source of truth for current-username resolution.

---

### Step 23 (Phase 2): Reuse security-context utility across additional modules

Problem:
- Username/actor extraction from `SecurityContextHolder` was still duplicated in multiple modules outside job services.
- Some modules directly cast principal and could fail with null/cast issues.

Change:
- Extended `SecurityContextUtil` with:
  - `currentUsernameOrDefault(String defaultUsername)`
  - `currentUsernameOrThrow()`
- Migrated additional modules to use the utility:
  - `NotificationService`: replaced direct principal casts and added safe skip when user context is unavailable.
  - `ArchivalController`: unified correction actor resolution with `currentUsernameOrDefault("SYSTEM")`.
  - `ReportsConfigurationServiceImpl`: replaced repeated auth extraction blocks with `currentUsernameOrThrow()`.

Updated files:
- `src/main/java/com/railcab/reports/util/SecurityContextUtil.java`
- `src/main/java/com/railcab/reports/notification/NotificationService.java`
- `src/main/java/com/railcab/reports/archival/controller/ArchivalController.java`
- `src/main/java/com/railcab/reports/serviceImpl/ReportsConfigurationServiceImpl.java`

SOLID mapping:
- SRP: business services/controllers no longer own low-level security-context extraction logic.
- DRY: shared utility reduces duplication and keeps auth-lookup behavior consistent.

---

### Step 24 (Phase 2): Complete security-context utility adoption in core config/template services

Problem:
- `SystemConfigurationServiceImpl` and `TemplateConfigServiceImpl` still had repeated direct `SecurityContextHolder` principal extraction blocks.

Change:
- Replaced repeated auth extraction with `SecurityContextUtil.currentUsernameOrThrow()` in:
  - `SystemConfigurationServiceImpl` (create/update/delete/excel-save flows)
  - `TemplateConfigServiceImpl` (create/update/delete/rollback flows)
- Removed now-unused security imports from both services.

Updated files:
- `src/main/java/com/railcab/reports/serviceImpl/SystemConfigurationServiceImpl.java`
- `src/main/java/com/railcab/reports/serviceImpl/TemplateConfigServiceImpl.java`

SOLID mapping:
- SRP: service methods remain focused on domain behavior, not auth-context plumbing.
- DRY: consolidated username resolution path across major services.

---

### Step 25 (Phase 2): Extend security-context consolidation to custom-field service

Problem:
- `CustomFieldConfigServiceImpl` still duplicated direct principal extraction via `SecurityContextHolder` in create/update/delete flows.

Change:
- Replaced duplicated auth extraction with `SecurityContextUtil.currentUsernameOrThrow()` in:
  - `saveCustomConfigs`
  - `updateCustomConfig`
  - `deleteConfigById`
- Removed now-unused security imports from `CustomFieldConfigServiceImpl`.

Updated file:
- `src/main/java/com/railcab/reports/serviceImpl/CustomFieldConfigServiceImpl.java`

SOLID mapping:
- SRP: custom-field service methods focus on persistence/use-case logic only.
- DRY: one reusable auth-context lookup path across report/job/config/template/custom-field modules.

---

### Step 26 (Phase 2): Reduce remaining direct principal casts in interceptor/manual/notification modules

Problem:
- A few modules still used direct `SecurityContextHolder` principal casts:
  - `AuditLoggingInterceptor`
  - `ManualReportExecutionService`
  - `NotificationController`

Change:
- Extended `SecurityContextUtil` with principal-level helpers:
  - `currentUserOrNull()`
  - `currentUserOrThrow()`
- Replaced direct auth extraction with utility usage:
  - `AuditLoggingInterceptor`: now resolves username via `currentUsernameOrDefault("SYSTEM")`.
  - `ManualReportExecutionService`: now uses `currentUsernameOrThrow()` and removed local auth helper.
  - `NotificationController`: now uses `currentUsernameOrThrow()` in `getUserNotifications()`.
- Removed now-unused security imports in migrated classes.

Updated files:
- `src/main/java/com/railcab/reports/util/SecurityContextUtil.java`
- `src/main/java/com/railcab/reports/configuration/AuditLoggingInterceptor.java`
- `src/main/java/com/railcab/reports/serviceImpl/ManualReportExecutionService.java`
- `src/main/java/com/railcab/reports/notification/NotificationController.java`

SOLID mapping:
- SRP: business/interceptor logic no longer owns security-context extraction details.
- DRY: centralized principal/username lookup in one utility.

---

### Step 27 (Phase 2): Centralize rate-limit principal resolution

Problem:
- `RateLimitFilter` still used inline security-context extraction logic for subject-key resolution.

Change:
- Added `SecurityContextUtil.currentPrincipalNameOrNull()` to support:
  - `AuthUserPrincipal` username resolution
  - non-anonymous string principal resolution
- Updated `RateLimitFilter` to use `currentPrincipalNameOrNull()` and keep existing fallback order (token-hash, then IP).
- Removed now-unused security imports from `RateLimitFilter`.

Updated files:
- `src/main/java/com/railcab/reports/util/SecurityContextUtil.java`
- `src/main/java/com/railcab/reports/configuration/RateLimitFilter.java`

SOLID mapping:
- SRP: filter focuses on rate-limit policy logic, not security-context parsing.
- DRY: principal resolution is shared across all calling modules.

---

### Step 28 (Phase 2): Add architecture guardrail for centralized security-context access

Problem:
- Without a test guardrail, direct `SecurityContextHolder` usage could reappear across services/controllers and undo recent refactors.

Change:
- Added ArchUnit rule `securityContextHolderUsageShouldBeCentralized`:
  - blocks any class in `com.railcab.reports..` from depending on `SecurityContextHolder`
  - allows only:
    - `SecurityContextUtil`
    - `JwtAuthenticationFilter` (framework integration point)

Updated file:
- `src/test/java/com/railcab/reports/ArchitectureRulesTest.java`

SOLID mapping:
- Governance: enforces SRP/DRY design intent for auth-context access at architecture-test level.

---

### Step 29 (Phase 2): Introduce explicit command/query service contracts for report jobs

Problem:
- `ReportGenerationController` still depended directly on concrete `serviceImpl` job services.
- This reduced substitution/test seam flexibility and weakened dependency inversion at the API boundary.

Change:
- Added new service-layer contracts:
  - `ReportJobCommandService` (interface)
  - `ReportJobQueryService` (interface)
- Updated existing implementations in `serviceImpl` package to implement these contracts.
- Updated `ReportGenerationController` to depend on service interfaces instead of concrete implementation classes.

Updated files:
- `src/main/java/com/railcab/reports/service/ReportJobCommandService.java`
- `src/main/java/com/railcab/reports/service/ReportJobQueryService.java`
- `src/main/java/com/railcab/reports/serviceImpl/ReportJobCommandService.java`
- `src/main/java/com/railcab/reports/serviceImpl/ReportJobQueryService.java`
- `src/main/java/com/railcab/reports/controller/ReportGenerationController.java`

SOLID mapping:
- DIP: controller now depends on abstractions, not concrete job-service implementations.
- ISP: command/query contracts are narrowly scoped to their use cases.

---

### Step 30 (Phase 2): Add abstraction contracts for extracted orchestrator collaborators

Problem:
- `ReportGenerationOrchestratorImpl` still referenced concrete extracted collaborators from `serviceImpl` package.
- This limited substitution/test seams and left partial concrete coupling in orchestration boundary.

Change:
- Added explicit service contracts:
  - `ManualReportExecutionUseCaseService`
  - `ReportPreviewGenerator`
  - `ScheduledReportExecutionUseCaseService`
  - `ReportDownloadUseCaseService`
- Updated corresponding implementations to implement these interfaces:
  - `ManualReportExecutionService`
  - `ReportPreviewService`
  - `ScheduledReportExecutionService`
  - `ReportDownloadService`
- Updated `ReportGenerationOrchestratorImpl` constructor/fields to depend on the new interfaces.

Updated files:
- `src/main/java/com/railcab/reports/service/ManualReportExecutionUseCaseService.java`
- `src/main/java/com/railcab/reports/service/ReportPreviewGenerator.java`
- `src/main/java/com/railcab/reports/service/ScheduledReportExecutionUseCaseService.java`
- `src/main/java/com/railcab/reports/service/ReportDownloadUseCaseService.java`
- `src/main/java/com/railcab/reports/serviceImpl/ManualReportExecutionService.java`
- `src/main/java/com/railcab/reports/serviceImpl/ReportPreviewService.java`
- `src/main/java/com/railcab/reports/serviceImpl/ScheduledReportExecutionService.java`
- `src/main/java/com/railcab/reports/serviceImpl/ReportDownloadService.java`
- `src/main/java/com/railcab/reports/serviceImpl/ReportGenerationOrchestratorImpl.java`

SOLID mapping:
- DIP: orchestrator now depends on abstractions for extracted use-case collaborators.
- ISP: each contract remains use-case focused and minimal.

---

### Step 31 (Phase 2): Add abstraction contracts for delivery collaborator services

Problem:
- `ReportDeliveryServiceImpl` still depended on concrete collaborator implementations for artifact staging, SFTP dispatch, and communication notifications.

Change:
- Added dedicated service contracts:
  - `ReportArtifactStagingService`
  - `ReportSftpDispatchService`
  - `ReportCommunicationNotificationService`
- Updated implementations to implement these interfaces:
  - `ReportArtifactStorageService`
  - `ReportSftpDeliveryService`
  - `ReportCommunicationNotifier`
- Updated `ReportDeliveryServiceImpl` constructor/fields to depend on the new interfaces instead of concrete classes.

Updated files:
- `src/main/java/com/railcab/reports/service/ReportArtifactStagingService.java`
- `src/main/java/com/railcab/reports/service/ReportSftpDispatchService.java`
- `src/main/java/com/railcab/reports/service/ReportCommunicationNotificationService.java`
- `src/main/java/com/railcab/reports/serviceImpl/ReportArtifactStorageService.java`
- `src/main/java/com/railcab/reports/serviceImpl/ReportSftpDeliveryService.java`
- `src/main/java/com/railcab/reports/notification/ReportCommunicationNotifier.java`
- `src/main/java/com/railcab/reports/serviceImpl/ReportDeliveryServiceImpl.java`

SOLID mapping:
- DIP: delivery orchestration now depends on collaborator abstractions.
- ISP: delivery collaborator contracts are separated by distinct responsibilities (staging, dispatch, notification).

---

### Step 32 (Phase 2): Add controller-to-serviceImpl dependency guardrail

Problem:
- Even after moving controllers to service interfaces, there was no architecture test to prevent future regressions back to concrete `serviceImpl` dependencies.

Change:
- Added ArchUnit rule `controllersShouldNotDependOnServiceImplConcretes`:
  - applies to classes annotated with `@RestController` or `@Controller`
  - fails if controller depends on any class in `..serviceImpl..`

Updated file:
- `src/test/java/com/railcab/reports/ArchitectureRulesTest.java`

SOLID mapping:
- DIP governance: enforces controller dependency on service-layer abstractions/contracts rather than implementation classes.

---

### Step 33 (Phase 2): Migrate additional field-injected classes to constructor injection

Problem:
- Several non-controller classes still used field-level `@Autowired`, reducing immutability and making dependency requirements less explicit.

Change:
- Converted field injection to constructor injection in:
  - `DashboardService`
  - `GenericAggregationMetricProvider`
  - `ReportLockService`
  - `CustomFilterChain` (filter collaborators)
- Marked dependencies as `final` where applicable.

Updated files:
- `src/main/java/com/railcab/reports/dashboard/service/DashboardService.java`
- `src/main/java/com/railcab/reports/dashboard/metric/GenericAggregationMetricProvider.java`
- `src/main/java/com/railcab/reports/execution/ReportLockService.java`
- `src/main/java/com/railcab/reports/filter/CustomFilterChain.java`

SOLID mapping:
- DIP: dependencies are explicit constructor contracts.
- SRP support: classes declare required collaborators upfront and become easier to test.

---

### Step 34 (Phase 2): Normalize constructor-injection style in websocket config

Problem:
- `WebSocketConfig` already used constructor injection but still declared `@Autowired` on its constructor, which is redundant in modern Spring and inconsistent with the project’s explicit-constructor style.

Change:
- Removed constructor-level `@Autowired` and related import from `WebSocketConfig`.
- Kept constructor injection unchanged.

Updated file:
- `src/main/java/com/railcab/reports/notification/WebSocketConfig.java`

SOLID mapping:
- DIP consistency: constructor injection remains explicit and uniform across configuration/controller components.

---

### Step 35 (Phase 2): Convert external/mongo utility field injection to constructor injection

Problem:
- Additional infrastructure classes still relied on field-level `@Autowired`, reducing explicit dependency contracts.

Change:
- Converted field injection to constructor injection in:
  - `MongoUtil`
  - `S3ServiceImpl`
  - `SFTPServiceImpl`
  - `EmailGunServiceImpl`
- Kept `@Value` configuration-property fields as-is (no behavior change).

Updated files:
- `src/main/java/com/railcab/reports/mongo/MongoUtil.java`
- `src/main/java/com/railcab/reports/serviceImpl/externalServicesImpl/S3ServiceImpl.java`
- `src/main/java/com/railcab/reports/serviceImpl/externalServicesImpl/SFTPServiceImpl.java`
- `src/main/java/com/railcab/reports/serviceImpl/externalServicesImpl/EmailGunServiceImpl.java`

SOLID mapping:
- DIP: infrastructure components now declare mandatory collaborators through constructors.
- Testability: constructor-based wiring makes dependencies explicit and easier to stub.

---

### Step 36 (Phase 2): Convert core Mongo templates and helper beans to constructor injection

Problem:
- Remaining `@Autowired` field injection existed in core Mongo template classes and selected helper components.
- These classes are foundational wiring points; explicit constructor contracts improve maintainability and safety.

Change:
- Converted field injection to constructor injection in:
  - `CoreReportsMongoTemplate` (including optional secondary template via `ObjectProvider`)
  - `ReportsMongoTemplate`
  - `SystemConfigurationHistoryHelper`
  - `ReportGenerationOrchestratorHelperImpl`
- Preserved optional-secondary-template behavior by resolving `secondaryMongoTemplate` with `getIfAvailable()`.

Updated files:
- `src/main/java/com/railcab/reports/coremongo/CoreReportsMongoTemplate.java`
- `src/main/java/com/railcab/reports/coremongo/ReportsMongoTemplate.java`
- `src/main/java/com/railcab/reports/servicehelperImpl/SystemConfigurationHistoryHelper.java`
- `src/main/java/com/railcab/reports/servicehelperImpl/ReportGenerationOrchestratorHelperImpl.java`

SOLID mapping:
- DIP: foundational persistence/helper components now declare explicit collaborator contracts.
- SRP support: constructor signatures make object assembly and dependency expectations clear.

---

### Step 37 (Phase 2): Convert remaining generator/storage/merchant service field injection

Problem:
- A remaining set of high-use classes still used field-level `@Autowired` wiring:
  - `PdfGenerator`
  - `XLSXGenerator`
  - `FileStorageServiceImpl`
  - `MerchantServiceImpl`

Change:
- Converted these classes to constructor-based dependency injection.
- Preserved static API behavior in `XLSXGenerator` by setting the static template reference through constructor wiring.
- Removed redundant Lombok constructor annotation where explicit constructors are now used.

Updated files:
- `src/main/java/com/railcab/reports/pdf/PdfGenerator.java`
- `src/main/java/com/railcab/reports/xlsx/XLSXGenerator.java`
- `src/main/java/com/railcab/reports/serviceImpl/FileStorageServiceImpl.java`
- `src/main/java/com/railcab/reports/serviceImpl/MerchantServiceImpl.java`

SOLID mapping:
- DIP: dependencies are now explicit constructor contracts for core generation/storage/merchant workflows.
- Testability: constructor wiring improves predictability and reduces hidden runtime dependency coupling.

---

### Step 38 (Phase 2): Add service-layer constructor-injection guardrail

Problem:
- Constructor-injection standard was enforced for controllers, but not yet for service/serviceImpl/servicehelper layers.

Change:
- Added ArchUnit rule `servicesShouldUseConstructorInjection`:
  - scopes to classes in `..service..`, `..serviceImpl..`, and `..servicehelperImpl..`
  - fails on field-level `@Autowired`

Updated file:
- `src/test/java/com/railcab/reports/ArchitectureRulesTest.java`

SOLID mapping:
- Governance: enforces explicit dependency contracts and prevents future field-injection regressions in service layers.

## 3. Summary of SOLID Coverage

- S (Single Responsibility): Improved composition clarity in controller/filter wiring.
- O (Open/Closed): Existing extension points preserved (`S3Service`, `MerchantService` abstractions).
- L (Liskov): No contract-breaking subtype changes introduced.
- I (Interface Segregation): Existing service contracts reused; no broad interface expansion.
- D (Dependency Inversion): Primary improvement focus; concrete-to-interface dependencies reduced.

## 4. Verification

Recommended commands:

```powershell
.\gradlew.bat compileJava
.\gradlew.bat test --tests com.railcab.reports.ArchitectureRulesTest
```

Note:
- `compileJava` executed successfully after these refactors.
- Architecture-rule test execution may require elevated environment permission where Gradle cache lock access is restricted.
- `compileTestJava` could not be completed in this session because elevated execution was not approved.

## 5. Next Refactor Candidates (Phase 2)

1. Clean up temporary legacy compatibility interfaces introduced during naming normalization and remove them once deletion permissions are available.
2. Migrate remaining field-injected legacy classes (`coremongo`, websocket config, selected helpers).
3. Expand architecture guardrails for heavy classes still above preferred complexity limits.
