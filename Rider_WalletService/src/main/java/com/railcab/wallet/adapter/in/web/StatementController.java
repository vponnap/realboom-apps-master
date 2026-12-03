package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.adapter.in.web.statement.StatementExportWriter;
import com.railcab.wallet.application.CallerIdentity;
import com.railcab.wallet.application.Inputs;
import com.railcab.wallet.application.statement.StatementService;
import com.railcab.wallet.application.statement.StatementService.Locator;
import com.railcab.wallet.common.CommonResponseObject;
import com.railcab.wallet.domain.model.AccountType;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.API_BASE;

/**
 * Monthly account statements: a person's own accounts under {@code /me/statement} (the account is found by the token's
 * subject and organization, never by an id from the request) and any account of the admin's own organization under
 * {@code /admin/accounts/{accountId}/statement}. Each path has its own privilege in the catalog.
 */
@RestController
@RequestMapping(API_BASE)
@Tag(name = "Statements", description = "Bank-statement style monthly history of a wallet, float or earnings account")
public class StatementController {

    private static final String ME = "/me/statement";
    private static final String ADMIN = "/admin/accounts/{accountId}/statement";

    private final StatementService statements;

    public StatementController(StatementService statements) {
        this.statements = statements;
    }

    // ---------------------------------------------------------------- own accounts

    @Operation(summary = "My statement for a month", description = "Opening and closing balance, a page of lines with the "
            + "running balance, totals and category summary of the WHOLE month, and a reconciliation flag. account is "
            + "WALLET (default), HELD, FLOAT or EARNINGS; month is YYYY-MM (default: this month).")
    @GetMapping(ME)
    public CommonResponseObject myStatement(@RequestParam(required = false) String month,
                                            @RequestParam(required = false) String account,
                                            @RequestParam(required = false) String app,
                                            @RequestParam(required = false) Integer page,
                                            @RequestParam(required = false) Integer size) {
        return CommonResponseObject.success(statements.statement(own(account), month, app, page, size,
                CurrentUser.correlationId()));
    }

    @Operation(summary = "Months in which my account has activity", description = "For a month picker, newest first.")
    @GetMapping(ME + "/months")
    public CommonResponseObject myMonths(@RequestParam(required = false) String account) {
        return CommonResponseObject.success(statements.months(own(account)));
    }

    @Operation(summary = "My year at a glance", description = "Twelve months with opening, credits, debits and closing balance.")
    @GetMapping(ME + "/summary")
    public CommonResponseObject mySummary(@RequestParam(required = false) Integer year,
                                          @RequestParam(required = false) String account,
                                          @RequestParam(required = false) String app) {
        return CommonResponseObject.success(statements.summary(own(account), year, app, CurrentUser.correlationId()));
    }

    @Operation(summary = "Download my statement", description = "format=csv or pdf for one month; 413 STATEMENT_TOO_LARGE "
            + "when the month has more lines than an export may hold.")
    @GetMapping(ME + "/export")
    public ResponseEntity<?> myExport(@RequestParam(defaultValue = "csv") String format,
                                      @RequestParam(required = false) String month,
                                      @RequestParam(required = false) String account,
                                      @RequestParam(required = false) String app) {
        CallerIdentity caller = CurrentUser.requireUser();
        return export(caller, own(account), format, month, app);
    }

    // ---------------------------------------------------------------- admin

    @Operation(summary = "Statement of any account of my organization", description = "Same shape as the personal statement.")
    @GetMapping(ADMIN)
    public CommonResponseObject accountStatement(@PathVariable String accountId,
                                                 @RequestParam(required = false) String month,
                                                 @RequestParam(required = false) String app,
                                                 @RequestParam(required = false) Integer page,
                                                 @RequestParam(required = false) Integer size) {
        return CommonResponseObject.success(statements.statement(account(accountId), month, app, page, size,
                CurrentUser.correlationId()));
    }

    @Operation(summary = "Months in which an account has activity")
    @GetMapping(ADMIN + "/months")
    public CommonResponseObject accountMonths(@PathVariable String accountId) {
        return CommonResponseObject.success(statements.months(account(accountId)));
    }

    @Operation(summary = "Year at a glance of an account")
    @GetMapping(ADMIN + "/summary")
    public CommonResponseObject accountSummary(@PathVariable String accountId,
                                               @RequestParam(required = false) Integer year,
                                               @RequestParam(required = false) String app) {
        return CommonResponseObject.success(statements.summary(account(accountId), year, app, CurrentUser.correlationId()));
    }

    @Operation(summary = "Download the statement of an account", description = "format=csv or pdf for one month.")
    @GetMapping(ADMIN + "/export")
    public ResponseEntity<?> accountExport(@PathVariable String accountId,
                                           @RequestParam(defaultValue = "csv") String format,
                                           @RequestParam(required = false) String month,
                                           @RequestParam(required = false) String app) {
        CallerIdentity caller = CurrentUser.requireUser();
        return export(caller, Locator.byId(caller.tenantId(), Inputs.pathId(accountId, "Account")), format, month, app);
    }

    @Operation(summary = "Statement of a user's account", description = "account is WALLET (default), HELD, FLOAT or "
            + "EARNINGS. A user with no such account yet gets an empty statement.")
    @GetMapping("/admin/users/{userId}/statement")
    public CommonResponseObject userStatement(@PathVariable String userId,
                                              @RequestParam(required = false) String account,
                                              @RequestParam(required = false) String month,
                                              @RequestParam(required = false) String app,
                                              @RequestParam(required = false) Integer page,
                                              @RequestParam(required = false) Integer size) {
        CallerIdentity admin = CurrentUser.requireUser();
        AccountType type = StatementService.accountType(account);
        return CommonResponseObject.success(statements.statement(Locator.owned(admin.tenantId(), userId, type), month, app,
                page, size, CurrentUser.correlationId()));
    }

    // ---------------------------------------------------------------- helpers

    /** The caller's own account: owner and organization come from the token only. */
    private static Locator own(String account) {
        CallerIdentity caller = CurrentUser.requireUser();
        return Locator.owned(caller.tenantId(), caller.userId(), StatementService.accountType(account));
    }

    private static Locator account(String accountId) {
        CallerIdentity admin = CurrentUser.requireUser();
        return Locator.byId(admin.tenantId(), Inputs.pathId(accountId, "Account"));
    }

    private ResponseEntity<?> export(CallerIdentity caller, Locator locator, String format, String month, String app) {
        StatementExportWriter.Format chosen = StatementExportWriter.Format.parse(format);
        StatementService.ExportData data = statements.export(caller, locator, month, app, chosen.name().toLowerCase(),
                CurrentUser.correlationId());
        return StatementExportWriter.response(chosen, data);
    }
}
