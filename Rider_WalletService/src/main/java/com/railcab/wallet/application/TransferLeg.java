package com.railcab.wallet.application;

import com.railcab.wallet.domain.model.Money;

/** One recipient of a member transfer and the amount they receive. */
public record TransferLeg(String recipientUserId, Money amount) {
}
