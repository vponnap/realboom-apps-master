package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.adapter.in.web.dto.WalletRequests;
import com.railcab.wallet.application.AdminLedgerUseCase;
import com.railcab.wallet.application.AdminSettingsUseCase;
import com.railcab.wallet.application.CallerIdentity;
import com.railcab.wallet.application.ReportQueryService;
import com.railcab.wallet.application.WalletCommands;
import com.railcab.wallet.application.WalletQueryService;
import com.railcab.wallet.application.WalletTrendConstants;
import com.railcab.wallet.application.WalletTrendService;
import com.railcab.wallet.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.*;

/**
 * Admin endpoints. Which staff may call which endpoint is enforced by the gateway from {@code privilege.json}; this
 * service only requires a signed-in user (not a service) and records the admin as the initiator.
 */
@RestController
@RequestMapping(ADMIN_BASE)
@Tag(name = "Admin wallet", description = "Ledger operations, settings, reports and reconciliation")
public class AdminWalletController {

    private final AdminLedgerUseCase ledger;
    private final AdminSettingsUseCase settings;
    private final WalletQueryService queries;
    private final ReportQueryService reports;
    private final com.railcab.wallet.application.TeamMovementService teamMovement;
    private final WalletTrendService trend;

    public AdminWalletController(AdminLedgerUseCase ledger, AdminSettingsUseCase settings,
                                 WalletQueryService queries, ReportQueryService reports,
                                 com.railcab.wallet.application.TeamMovementService teamMovement,
                                 WalletTrendService trend) {
        this.ledger = ledger;
        this.settings = settings;
        this.queries = queries;
        this.reports = reports;
        this.teamMovement = teamMovement;
        this.trend = trend;
    }

    @Operation(summary = "Daily ledger activity for the dashboard trend chart",
            description = "One date axis and a series per journal type (the busiest). days is 7 to 90, default 30. Read from stored daily numbers.")
    @GetMapping("/trend")
    public CommonResponseObject trend(@RequestParam(defaultValue = "" + WalletTrendConstants.DEFAULT_DAYS) int days) {
        return CommonResponseObject.success(trend.trend(admin().tenantId(), days));
    }

    @Operation(summary = "Liabilities, per-app totals and the last reconciliation")
    @GetMapping("/overview")
    public CommonResponseObject overview(@RequestParam(required = false) String scope) {
        // scope=ALL: the platform organization's combined, read-only view of every organization (FORBIDDEN for anyone else)
        return CommonResponseObject.success(reports.overview(admin().tenantId(), "ALL".equalsIgnoreCase(scope)));
    }

    @Operation(summary = "Accounts")
    @GetMapping("/accounts")
    public CommonResponseObject accounts(@RequestParam(required = false) String scope,
                                         @RequestParam(required = false) String ownerType,
                                         @RequestParam(required = false) String ownerId,
                                         @RequestParam(required = false) String type,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) String appCode,
                                         @RequestParam(defaultValue = DEFAULT_PAGE) Integer page,
                                         @RequestParam(defaultValue = DEFAULT_SIZE) Integer size) {
        return CommonResponseObject.success(queries.accounts(readTenant(scope), ownerType, ownerId, type, status,
                appCode, WebInputs.paging(page, size)));
    }

    @Operation(summary = "Entries of an account")
    @GetMapping("/accounts/{accountId}/entries")
    public CommonResponseObject accountEntries(@RequestParam(required = false) String scope,
                                               @PathVariable String accountId,
                                               @RequestParam(required = false) String app,
                                               @RequestParam(required = false) String direction,
                                               @RequestParam(required = false) String from,
                                               @RequestParam(required = false) String to,
                                               @RequestParam(defaultValue = DEFAULT_PAGE) Integer page,
                                               @RequestParam(defaultValue = DEFAULT_SIZE) Integer size) {
        return CommonResponseObject.success(queries.accountEntries(readTenant(scope), accountId, app, direction,
                WebInputs.window(from, to), WebInputs.paging(page, size)));
    }

    @Operation(summary = "Every account of a user")
    @GetMapping("/users/{userId}/wallet")
    public CommonResponseObject userWallet(@PathVariable String userId) {
        return CommonResponseObject.success(queries.userWallet(admin().tenantId(), userId));
    }

    @Operation(summary = "Where a manager's credits went down their team",
            description = "The user at the top and everyone below them through reporting lines, with balances, what came in, what was shared on and what was used.")
    @GetMapping("/users/{userId}/team-movement")
    public CommonResponseObject teamMovement(@PathVariable String userId,
                                             @RequestParam(required = false) String app,
                                             @RequestParam(required = false) String from,
                                             @RequestParam(required = false) String to) {
        var window = WebInputs.window(from, to);
        return CommonResponseObject.success(teamMovement.movement(admin().tenantId(), userId, app, window.from(), window.to()));
    }

    @Operation(summary = "Journals")
    @GetMapping("/journals")
    public CommonResponseObject journals(@RequestParam(required = false) String scope,
                                         @RequestParam(required = false) String type,
                                         @RequestParam(required = false) String app,
                                         @RequestParam(required = false) String user,
                                         @RequestParam(required = false) String agent,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) String from,
                                         @RequestParam(required = false) String to,
                                         @RequestParam(defaultValue = DEFAULT_PAGE) Integer page,
                                         @RequestParam(defaultValue = DEFAULT_SIZE) Integer size) {
        return CommonResponseObject.success(queries.journals(readTenant(scope), type, app, user, agent, status,
                WebInputs.window(from, to), WebInputs.paging(page, size)));
    }

    @Operation(summary = "One journal with entries, lots and allocations")
    @GetMapping("/journals/{journalId}")
    public CommonResponseObject journal(@RequestParam(required = false) String scope, @PathVariable String journalId) {
        return CommonResponseObject.success(queries.journal(readTenant(scope), journalId));
    }

    @Operation(summary = "Grant credits to a customer (ADMIN_GRANT)")
    @RequiresIdempotencyKey
    @PostMapping("/grants")
    public CommonResponseObject grant(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                      @Valid @RequestBody WalletRequests.GrantRequest body) {
        return CommonResponseObject.success(ledger.grant(admin(), key, CurrentUser.correlationId(),
                new WalletCommands.Grant(body.userId(), WireAmount.parse(body.amount()), body.appCode(), body.reason())));
    }

    @Operation(summary = "Confirm cash a staff member collected reached the organization (OFFLINE_SETTLEMENT)",
            description = "Requires Idempotency-Key. Lowers the staff member's cash in hand; refused when they hold less than the amount.")
    @RequiresIdempotencyKey
    @PostMapping("/cash-settlements")
    public CommonResponseObject settleCash(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                           @Valid @RequestBody WalletRequests.CashSettlementRequest body) {
        return CommonResponseObject.success(ledger.settleCash(admin(), key, CurrentUser.correlationId(),
                new WalletCommands.SettleCash(body.collectorUserId(), body.appCode(), WireAmount.parse(body.amount()), body.note())));
    }

    @Operation(summary = "Top up an agent's float (AGENT_FLOAT_TOPUP)")
    @RequiresIdempotencyKey
    @PostMapping("/agents/{agentUserId}/float-topups")
    public CommonResponseObject floatTopUp(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                           @PathVariable String agentUserId,
                                           @Valid @RequestBody WalletRequests.FloatTopUpRequest body) {
        return CommonResponseObject.success(ledger.floatTopUp(admin(), key, CurrentUser.correlationId(),
                new WalletCommands.FloatTopUp(agentUserId, WireAmount.parse(body.amount()), body.appCode(), body.reason())));
    }

    @Operation(summary = "Set an agent's credit limit")
    @PutMapping("/agents/{agentUserId}/credit-limit")
    public CommonResponseObject creditLimit(@PathVariable String agentUserId,
                                            @Valid @RequestBody WalletRequests.CreditLimitRequest body) {
        return CommonResponseObject.success(settings.setCreditLimit(admin(), CurrentUser.correlationId(),
                new WalletCommands.CreditLimit(agentUserId, WireAmount.parse(body.creditLimit()), body.reason())));
    }

    @Operation(summary = "Adjust an account (ADJUSTMENT; CREDIT increases the holder's balance)")
    @RequiresIdempotencyKey
    @PostMapping("/adjustments")
    public CommonResponseObject adjust(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                       @Valid @RequestBody WalletRequests.AdjustmentRequest body) {
        return CommonResponseObject.success(ledger.adjust(admin(), key, CurrentUser.correlationId(),
                new WalletCommands.Adjustment(body.accountId(), body.direction(), WireAmount.parse(body.amount()), body.appCode(),
                        body.reason())));
    }

    @Operation(summary = "Reverse a journal (REVERSAL)")
    @RequiresIdempotencyKey
    @PostMapping("/journals/{journalId}/reverse")
    public CommonResponseObject reverse(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                        @PathVariable String journalId,
                                        @Valid @RequestBody WalletRequests.ReverseRequest body) {
        return CommonResponseObject.success(ledger.reverse(admin(), key, CurrentUser.correlationId(),
                new WalletCommands.Reversal(journalId, body.reason())));
    }

    @Operation(summary = "Freeze or unfreeze an account")
    @PutMapping("/accounts/{accountId}/status")
    public CommonResponseObject accountStatus(@PathVariable String accountId,
                                              @Valid @RequestBody WalletRequests.AccountStatusRequest body) {
        return CommonResponseObject.success(settings.setAccountStatus(admin(), CurrentUser.correlationId(),
                new WalletCommands.AccountStatusChange(accountId, body.status(), body.reason())));
    }

    @Operation(summary = "Wallet apps")
    @GetMapping("/apps")
    public CommonResponseObject apps() {
        admin();
        return CommonResponseObject.success(queries.apps());
    }

    @Operation(summary = "Departments and their heads", description = "The organization's active departments that have a head with a user account, so credits can be added to a head directly.")
    @GetMapping("/department-heads")
    public CommonResponseObject departmentHeads() {
        return CommonResponseObject.success(settings.departmentHeads(admin()));
    }

    @Operation(summary = "UAM applications that have no wallet configuration yet")
    @GetMapping("/apps/available")
    public CommonResponseObject availableApps() {
        return CommonResponseObject.success(settings.availableApps(admin()));
    }

    @Operation(summary = "Give a UAM application a wallet configuration")
    @PostMapping("/apps")
    public CommonResponseObject createApp(@Valid @RequestBody WalletRequests.AppCreateRequest body) {
        return CommonResponseObject.success(settings.createApp(admin(), CurrentUser.correlationId(),
                new WalletCommands.AppCreate(body.appCode(), body.displayName(), body.enabled(), body.canIssue(),
                        body.canConsume())));
    }

    @Operation(summary = "Update an app's wallet flags (version must match)")
    @PutMapping("/apps/{appCode}")
    public CommonResponseObject updateApp(@PathVariable String appCode,
                                          @Valid @RequestBody WalletRequests.AppUpdateRequest body) {
        return CommonResponseObject.success(settings.updateApp(admin(), CurrentUser.correlationId(), appCode,
                new WalletCommands.AppUpdate(body.displayName(), body.enabled(), body.canIssue(), body.canConsume(),
                        body.version())));
    }

    @Operation(summary = "Agent links")
    @GetMapping("/agent-links")
    public CommonResponseObject links(@RequestParam(required = false) String customer,
                                      @RequestParam(required = false) String agent,
                                      @RequestParam(required = false) String status,
                                      @RequestParam(defaultValue = DEFAULT_PAGE) Integer page,
                                      @RequestParam(defaultValue = DEFAULT_SIZE) Integer size) {
        return CommonResponseObject.success(queries.links(admin().tenantId(), customer, agent, status,
                WebInputs.paging(page, size)));
    }

    @Operation(summary = "Reassign or end an agent link")
    @PutMapping("/agent-links/{linkId}")
    public CommonResponseObject updateLink(@PathVariable String linkId,
                                           @Valid @RequestBody WalletRequests.LinkUpdateRequest body) {
        return CommonResponseObject.success(settings.updateLink(admin(), CurrentUser.correlationId(), linkId,
                new WalletCommands.LinkUpdate(body.action(), body.newAgentUserId(), body.reason())));
    }

    @Operation(summary = "Per-app issued/purchased/consumed/refunded/commission")
    @GetMapping("/reports/app-summary")
    public CommonResponseObject appSummary(@RequestParam(required = false) String scope,
                                           @RequestParam(required = false) String from,
                                           @RequestParam(required = false) String to) {
        WalletQueryService.Window window = WebInputs.window(from, to);
        return CommonResponseObject.success(reports.appSummary(readTenant(scope), window.from(), window.to()));
    }

    @Operation(summary = "Credits issued by one app and consumed in another")
    @GetMapping("/reports/inter-app-settlement")
    public CommonResponseObject settlement(@RequestParam(required = false) String scope,
                                           @RequestParam(required = false) String from,
                                           @RequestParam(required = false) String to) {
        WalletQueryService.Window window = WebInputs.window(from, to);
        return CommonResponseObject.success(reports.settlement(readTenant(scope), window.from(), window.to()));
    }

    @Operation(summary = "Reconciliation runs")
    @GetMapping("/reconciliation/runs")
    public CommonResponseObject reconciliationRuns(@RequestParam(defaultValue = DEFAULT_PAGE) Integer page,
                                                   @RequestParam(defaultValue = DEFAULT_SIZE) Integer size) {
        return CommonResponseObject.success(reports.reconciliationRuns(admin().tenantId(), WebInputs.paging(page, size)));
    }

    /**
     * The organization a read is made for: the caller's own, or, with {@code scope=ALL}, every organization together (read-only, the
     * platform organization only: FORBIDDEN for anyone else).
     */
    private String readTenant(String scope) {
        return reports.readTenant(admin().tenantId(), "ALL".equalsIgnoreCase(scope));
    }

    private static CallerIdentity admin() {
        return CurrentUser.requireUser();
    }
}
