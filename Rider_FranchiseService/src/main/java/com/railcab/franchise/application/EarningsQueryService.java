package com.railcab.franchise.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Service;

import com.railcab.franchise.domain.FranchiseException;
import com.railcab.franchise.domain.FranchiseModels.FranchiseView;
import com.railcab.franchise.domain.FranchiseStore;
import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.earnings.EarningsOwnerType;
import com.railcab.franchise.domain.earnings.EarningsState;
import com.railcab.franchise.domain.earnings.WalletEarnings;

/**
 * Reads a person's earnings from the wallet. Franchise decides which accounts the person may see (their own agent account, and the
 * franchises they own in the session's organization); the wallet holds every amount. Franchise's own {@code ledger_entry} is a split
 * log and is never read here. A wallet outage is a 503 for the whole answer, never a zero balance.
 */
@Service
public class EarningsQueryService implements EarningsQueryUseCase {

    private final WalletEarnings wallet;
    private final FranchiseStore franchises;

    public EarningsQueryService(WalletEarnings wallet, FranchiseStore franchises) {
        this.wallet = wallet;
        this.franchises = franchises;
    }

    @Override
    public List<Account> myAccounts(String tenantId, String callerUserId) {
        String caller = requireCaller(callerUserId);
        List<FranchiseView> owned = franchises.list(tenantId, caller);
        List<Account> accounts = new ArrayList<>();
        WalletEarnings.Balance agent = wallet.balance(tenantId, EarningsOwnerType.AGENT, caller);
        // An owner who has never earned as an agent is not shown an empty agent account; someone with nothing at all still sees one row.
        if (owned.isEmpty() || hasMoney(agent)) {
            accounts.add(new Account(EarningsOwnerType.AGENT, caller, null, agent));
        }
        for (FranchiseView franchise : owned) {
            accounts.add(new Account(EarningsOwnerType.FRANCHISE, franchise.unitId(), franchise.code(),
                    wallet.balance(tenantId, EarningsOwnerType.FRANCHISE, franchise.unitId())));
        }
        return accounts;
    }

    @Override
    public Paging.Result<WalletEarnings.Entry> myEntries(String tenantId, String callerUserId, AccountRef account, EarningsState state,
                                                         LocalDate from, LocalDate to, Paging.Query page) {
        if (from != null && to != null && to.isBefore(from)) {
            throw FranchiseException.invalid("The end day cannot be before the start day");
        }
        AccountRef ref = account == null ? new AccountRef(EarningsOwnerType.AGENT, null) : account;
        return wallet.entries(tenantId, ref.ownerType(), ownerId(tenantId, requireCaller(callerUserId), ref),
                state == null ? EarningsState.AVAILABLE : state, from, to, page);
    }

    @Override
    public Paging.Result<WalletEarnings.Payout> myPayouts(String tenantId, String callerUserId, AccountRef account, Paging.Query page) {
        AccountRef ref = account == null ? new AccountRef(EarningsOwnerType.AGENT, null) : account;
        return wallet.payouts(tenantId, ref.ownerType(), ownerId(tenantId, requireCaller(callerUserId), ref), page);
    }

    /**
     * The wallet owner id of an account the caller may see: themself as an agent, or a franchise they own (closed ones too, what it
     * earned stays readable). Any other franchise is "not found", so ids cannot be probed.
     */
    String ownerId(String tenantId, String caller, AccountRef ref) {
        if (ref.ownerType() == EarningsOwnerType.AGENT) {
            return caller;
        }
        if (ref.franchiseId() == null || ref.franchiseId().isBlank()) {
            throw FranchiseException.invalid("The franchise is required");
        }
        return franchises.findIncludingClosed(tenantId, ref.franchiseId()).filter(f -> caller.equals(f.ownerUserId())).map(FranchiseView::unitId)
                .orElseThrow(() -> FranchiseException.notFound("Franchise not found: " + ref.franchiseId()));
    }

    private static String requireCaller(String callerUserId) {
        if (callerUserId == null || callerUserId.isBlank()) {
            throw FranchiseException.invalid("The caller is not identified");
        }
        return callerUserId;
    }

    private static boolean hasMoney(WalletEarnings.Balance balance) {
        return nonZero(balance.settled()) || nonZero(balance.pending()) || nonZero(balance.reserved());
    }

    private static boolean nonZero(BigDecimal amount) {
        return amount != null && amount.signum() != 0;
    }
}
