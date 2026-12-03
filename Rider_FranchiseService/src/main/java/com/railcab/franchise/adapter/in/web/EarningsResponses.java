package com.railcab.franchise.adapter.in.web;

import java.util.List;

import com.railcab.franchise.application.EarningsQueryUseCase;
import com.railcab.franchise.common.money.Money;
import com.railcab.franchise.domain.earnings.WalletEarnings;

/** The wire shapes of a person's earnings and payouts as read from the wallet; every amount is {@code {code, value}}. */
final class EarningsResponses {

    private EarningsResponses() {
    }

    /**
     * One earnings account: AGENT (the person's own) or FRANCHISE (with its code). {@code available} is what a payout may ask for
     * (settled less reserved); {@code pending} is earned but not payable until the sale's money arrives.
     */
    record AccountView(String ownerType, String ownerId, String franchiseCode, Money settled, Money pending, Money reserved, Money available) {
    }

    /** The person's earnings accounts. */
    record MyEarningsView(List<AccountView> accounts) {
    }

    record EntryView(String entryId, String journalId, String journalType, String direction, Money amount, String appCode, String postedAt,
                     String description, String referenceType, String referenceId, String journalStatus) {
    }

    record PayoutView(String payoutId, String ownerType, String ownerId, String appCode, Money amount, String status, String note,
                      String statusReason, String bankReference, String createdAt, boolean replayed) {
    }

    static MyEarningsView earnings(List<EarningsQueryUseCase.Account> accounts) {
        return new MyEarningsView(accounts.stream().map(EarningsResponses::account).toList());
    }

    static AccountView account(EarningsQueryUseCase.Account a) {
        WalletEarnings.Balance b = a.balance();
        String c = b.currency();
        return new AccountView(a.ownerType().name(), a.ownerId(), a.franchiseCode(), WebMoney.money(b.settled(), c), WebMoney.money(b.pending(), c),
                WebMoney.money(b.reserved(), c), WebMoney.money(b.available(), c));
    }

    static EntryView entry(WalletEarnings.Entry e) {
        return new EntryView(e.entryId(), e.journalId(), e.journalType(), e.direction(), WebMoney.money(e.amount(), e.currency()), e.appCode(),
                e.postedAt(), e.description(), e.referenceType(), e.referenceId(), e.journalStatus());
    }

    static PayoutView payout(WalletEarnings.Payout p) {
        return new PayoutView(p.payoutId(), p.ownerType() == null ? null : p.ownerType().name(), p.ownerId(), p.appCode(),
                WebMoney.money(p.amount(), p.currency()), p.status(), p.note(), p.statusReason(), p.bankReference(), p.createdAt(), p.replayed());
    }
}
