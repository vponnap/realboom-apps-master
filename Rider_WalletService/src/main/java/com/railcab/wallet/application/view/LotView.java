package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;

/**
 * A credit lot.
 *
 * @param lotId           lot id
 * @param sourceAppCode   app the credits came from
 * @param sourceType      AGENT_LOAD, PURCHASE, ADMIN_GRANT, ADJUSTMENT or PROMO
 * @param sourceAgentId   agent who loaded them, if any
 * @param originalAmount  amount when created
 * @param remainingAmount amount left
 * @param createdAt       creation time
 */
public record LotView(String lotId, String sourceAppCode, String sourceType, String sourceAgentId,
                      MoneyAmount originalAmount, MoneyAmount remainingAmount, String createdAt) {
}
