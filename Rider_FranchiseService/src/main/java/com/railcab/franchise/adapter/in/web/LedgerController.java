package com.railcab.franchise.adapter.in.web;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.railcab.franchise.application.EarningsQueryUseCase;
import com.railcab.franchise.application.LedgerQueryUseCase;
import com.railcab.franchise.common.CommonResponseObject;
import com.railcab.franchise.domain.EnumParser;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.commission.CommissionParty;
import com.railcab.franchise.domain.earnings.EarningsOwnerType;
import com.railcab.franchise.domain.earnings.EarningsState;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * The organization comes from the token. The {@code /ledger/...} endpoints are for staff and read Franchise's split log (the
 * commission split computed for each event, kept for split history and reconciliation; it is not a balance). The
 * {@code /ledger/mine/...} endpoints show the signed-in person's earnings as the wallet holds them (the wallet is the only ledger of
 * money): pending apart from available, per account (their own agent earnings, each franchise they own). The person is the token
 * subject, never a parameter.
 */
@RestController
@RequestMapping(WebConstants.BASE + "/ledger")
@Tag(name = "Franchise ledger", description = "Split log (staff) and the signed-in person's earnings read from the wallet.")
public class LedgerController {

    private final LedgerQueryUseCase ledger;
    private final EarningsQueryUseCase earnings;

    public LedgerController(LedgerQueryUseCase ledger, EarningsQueryUseCase earnings) {
        this.ledger = ledger;
        this.earnings = earnings;
    }

    @Operation(summary = "List split log entries", description = "Newest first. Filters: franchise, party, party reference, event type, and a period of UTC days (both included).")
    @GetMapping("/entries")
    public CommonResponseObject entries(@RequestParam(required = false) String franchiseId, @RequestParam(required = false) String party,
                                        @RequestParam(required = false) String partyRef, @RequestParam(required = false) String eventType,
                                        @RequestParam(required = false) String from, @RequestParam(required = false) String to,
                                        @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return CommonResponseObject.success(ledger.entries(CallerContext.tenant(), query(franchiseId, party, partyRef, eventType, from, to),
                new Paging.Query(page, size)).map(MoneyResponses::entry));
    }

    @Operation(summary = "Split statement", description = "Totals per party of the split log for a period, per currency, with net, GST and gross, each amount as {code, value}. Reversals are included.")
    @GetMapping("/statement")
    public CommonResponseObject statement(@RequestParam(required = false) String franchiseId, @RequestParam(required = false) String party,
                                          @RequestParam(required = false) String partyRef, @RequestParam(required = false) String from,
                                          @RequestParam(required = false) String to) {
        return CommonResponseObject.success(MoneyResponses.statement(ledger.statement(CallerContext.tenant(), query(franchiseId, party, partyRef, null, from, to))));
    }

    @Operation(summary = "List my earnings entries", description = "From the wallet, newest first. account=AGENT (default, the caller's own) or FRANCHISE (with franchiseId, one the caller owns); state=AVAILABLE (default) or PENDING; from/to are days. 503 when the wallet cannot be reached.")
    @GetMapping("/mine/entries")
    public CommonResponseObject myEntries(@RequestParam(required = false) String account, @RequestParam(required = false) String franchiseId,
                                          @RequestParam(required = false) String state, @RequestParam(required = false) String from,
                                          @RequestParam(required = false) String to, @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        return CommonResponseObject.success(earnings.myEntries(CallerContext.tenant(), CallerContext.userId(), account(account, franchiseId),
                EnumParser.parseOrNull(EarningsState.class, state, "state"), CoreWebMapper.day(from, "from"), CoreWebMapper.day(to, "to"),
                new Paging.Query(page, size)).map(EarningsResponses::entry));
    }

    @Operation(summary = "My earnings", description = "From the wallet: per account (the caller's agent earnings, each franchise they own) the settled, pending (money not arrived, not payable), reserved (payouts waiting) and available amounts. 503 when the wallet cannot be reached.")
    @GetMapping("/mine/statement")
    public CommonResponseObject myStatement() {
        return CommonResponseObject.success(EarningsResponses.earnings(earnings.myAccounts(CallerContext.tenant(), CallerContext.userId())));
    }

    /** The account of a "mine" call: AGENT unless FRANCHISE is named. */
    static EarningsQueryUseCase.AccountRef account(String account, String franchiseId) {
        EarningsOwnerType type = EnumParser.parseOrNull(EarningsOwnerType.class, account, "account");
        return new EarningsQueryUseCase.AccountRef(type == null ? EarningsOwnerType.AGENT : type, franchiseId);
    }

    private static LedgerQueryUseCase.Query query(String franchiseId, String party, String partyRef, String eventType, String from, String to) {
        return new LedgerQueryUseCase.Query(franchiseId, EnumParser.parseOrNull(CommissionParty.class, party, "party"), partyRef, eventType,
                CoreWebMapper.day(from, "from"), CoreWebMapper.day(to, "to"));
    }
}
