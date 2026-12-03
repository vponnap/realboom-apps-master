package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;
import java.util.List;

/**
 * A staff member's cash position: what they hold, how much of it is already waiting to be handed over, and their requests.
 *
 * @param cashInHand cash collected and not yet handed over
 * @param pending    part of it already requested and waiting for an administrator
 * @param available  what they can still ask to hand over (cash in hand minus pending)
 * @param items      their requests, newest first
 */
public record CashHandoverSummary(MoneyAmount cashInHand, MoneyAmount pending, MoneyAmount available, List<CashHandoverView> items) {
}
