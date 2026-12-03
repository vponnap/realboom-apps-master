package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;

/**
 * Which lot paid (part of) a journal: "paid from credits loaded by ...".
 *
 * @param lotId            lot
 * @param sourceAppCode    app the lot's credits came from
 * @param sourceAgentId    agent who loaded the lot, if any
 * @param amount           amount drawn
 * @param consumingAppCode app that consumed the credits
 */
public record AllocationView(String lotId, String sourceAppCode, String sourceAgentId, MoneyAmount amount,
                             String consumingAppCode) {
}
