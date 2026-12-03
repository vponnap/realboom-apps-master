package com.railcab.franchise.application;

import java.time.LocalDate;
import java.util.List;

import com.railcab.franchise.domain.Paging;
import com.railcab.franchise.domain.earnings.EarningsOwnerType;
import com.railcab.franchise.domain.earnings.EarningsState;
import com.railcab.franchise.domain.earnings.WalletEarnings;

/**
 * The signed-in person's earnings as the wallet (the only ledger of money) holds them: their agent earnings and the earnings of
 * each franchise they own, pending (money not arrived) apart from available, with the entries and payouts behind them. The person is
 * always the caller; a franchise they do not own answers "not found".
 */
public interface EarningsQueryUseCase {

    /** One earnings account the person may see: their own agent earnings, or a franchise of theirs (with its code). */
    record Account(EarningsOwnerType ownerType, String ownerId, String franchiseCode, WalletEarnings.Balance balance) {
    }

    /** Which account: AGENT (the caller's own) or FRANCHISE (then {@code franchiseId} is required and must be the caller's). */
    record AccountRef(EarningsOwnerType ownerType, String franchiseId) {
    }

    /** Every account of the caller with its settled, pending, reserved and available amounts. */
    List<Account> myAccounts(String tenantId, String callerUserId);

    Paging.Result<WalletEarnings.Entry> myEntries(String tenantId, String callerUserId, AccountRef account, EarningsState state,
                                                  LocalDate from, LocalDate to, Paging.Query page);

    Paging.Result<WalletEarnings.Payout> myPayouts(String tenantId, String callerUserId, AccountRef account, Paging.Query page);
}
