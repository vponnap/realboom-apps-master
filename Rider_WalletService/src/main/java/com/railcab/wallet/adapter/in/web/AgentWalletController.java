package com.railcab.wallet.adapter.in.web;

import com.railcab.wallet.adapter.in.web.dto.WalletRequests;
import com.railcab.wallet.application.AgentWalletUseCase;
import com.railcab.wallet.application.CallerIdentity;
import com.railcab.wallet.application.WalletCommands;
import com.railcab.wallet.application.WalletQueryService;
import com.railcab.wallet.application.statement.AgentCustomerStatementService;
import com.railcab.wallet.common.CommonResponseObject;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.railcab.wallet.adapter.in.web.WebConstants.*;

/** Agent endpoints, for a signed-in user. The gateway allows each call by its WALLET_AGENT_* privilege; no role name is checked here. */
@RestController
@RequestMapping(AGENT_BASE)
@Tag(name = "Agent wallet", description = "Agent float, loads, linked customers and earnings")
public class AgentWalletController {

    private final AgentWalletUseCase agents;
    private final WalletQueryService queries;
    private final AgentCustomerStatementService customerStatements;

    public AgentWalletController(AgentWalletUseCase agents, WalletQueryService queries,
                                 AgentCustomerStatementService customerStatements) {
        this.agents = agents;
        this.queries = queries;
        this.customerStatements = customerStatements;
    }

    @Operation(summary = "Apps I can add credits in", description = "The registered apps that are enabled and may issue credits, each with whether my own access includes it.")
    @GetMapping("/apps")
    public CommonResponseObject apps() {
        return CommonResponseObject.success(queries.issuingApps(agent()));
    }

    @Operation(summary = "My float and earnings")
    @GetMapping("/me")
    public CommonResponseObject me() {
        CallerIdentity agent = agent();
        return CommonResponseObject.success(queries.agentSummary(agent.tenantId(), agent.userId()));
    }

    @Operation(summary = "My float (default) or earnings ledger")
    @GetMapping("/me/transactions")
    public CommonResponseObject transactions(@RequestParam(required = false) String account,
                                             @RequestParam(required = false) String app,
                                             @RequestParam(required = false) String direction,
                                             @RequestParam(required = false) String from,
                                             @RequestParam(required = false) String to,
                                             @RequestParam(defaultValue = DEFAULT_PAGE) Integer page,
                                             @RequestParam(defaultValue = DEFAULT_SIZE) Integer size) {
        return CommonResponseObject.success(queries.agentTransactions(agent(), account, app, direction,
                WebInputs.window(from, to), WebInputs.paging(page, size)));
    }

    @Operation(summary = "Load credits from my float into a customer's wallet",
            description = "Requires Idempotency-Key. Creates an agent link when the customer has none.")
    @RequiresIdempotencyKey
    @PostMapping("/loads")
    public CommonResponseObject load(@RequestHeader(name = IDEMPOTENCY_KEY_HEADER, required = false) String key,
                                     @Valid @RequestBody WalletRequests.AgentLoadRequest body) {
        return CommonResponseObject.success(agents.load(agent(), key, CurrentUser.correlationId(),
                new WalletCommands.AgentLoad(body.customerUserId(), WireAmount.parse(body.amount()), body.appCode(), body.note(),
                        body.fundingSource())));
    }

    @Operation(summary = "My linked customers", description = "Lifetime loaded/consumed and commission generated.")
    @GetMapping("/me/customers")
    public CommonResponseObject customers(@RequestParam(defaultValue = DEFAULT_PAGE) Integer page,
                                          @RequestParam(defaultValue = DEFAULT_SIZE) Integer size) {
        return CommonResponseObject.success(queries.agentCustomers(agent(), WebInputs.paging(page, size)));
    }

    @Operation(summary = "A linked customer's wallet statement for a month",
            description = "Opening and closing balance, credit and debit totals and the lines of the month. Only for a customer "
                    + "actively linked to me; anyone else is NOT_FOUND. month is YYYY-MM (default: this month).")
    @GetMapping("/me/customers/{customerUserId}/statement")
    public CommonResponseObject customerStatement(@PathVariable String customerUserId,
                                                  @RequestParam(required = false) String month,
                                                  @RequestParam(required = false) String app,
                                                  @RequestParam(required = false) Integer page,
                                                  @RequestParam(required = false) Integer size) {
        return CommonResponseObject.success(customerStatements.statement(agent(), customerUserId, month, app, page, size,
                CurrentUser.correlationId()));
    }

    @Operation(summary = "Months in which a linked customer's wallet has activity", description = "For a month picker, newest first.")
    @GetMapping("/me/customers/{customerUserId}/statement/months")
    public CommonResponseObject customerStatementMonths(@PathVariable String customerUserId) {
        return CommonResponseObject.success(customerStatements.months(agent(), customerUserId));
    }

    @Operation(summary = "My commission entries")
    @GetMapping("/me/earnings")
    public CommonResponseObject earnings(@RequestParam(required = false) String app,
                                         @RequestParam(required = false) String from,
                                         @RequestParam(required = false) String to,
                                         @RequestParam(defaultValue = DEFAULT_PAGE) Integer page,
                                         @RequestParam(defaultValue = DEFAULT_SIZE) Integer size) {
        return CommonResponseObject.success(queries.agentEarnings(agent(), app, WebInputs.window(from, to),
                WebInputs.paging(page, size)));
    }

    @Operation(summary = "Find a customer by phone or email", description = "At least 5 characters; contact details "
            + "are masked.")
    @GetMapping("/customers/lookup")
    public CommonResponseObject lookup(@RequestParam(name = "q", required = false) String query) {
        return CommonResponseObject.success(agents.lookup(agent(), query));
    }

    private CallerIdentity agent() {
        CallerIdentity caller = CurrentUser.requireUser();
        agents.requireUserCaller(caller);
        return caller;
    }
}
