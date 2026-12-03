package com.railcab.wallet.application.view;

import java.util.List;

/**
 * A customer found by phone or email. Contact details are masked.
 *
 * @param userId      UAM user id
 * @param displayName display name
 * @param maskedPhone masked phone
 * @param maskedEmail masked email
 * @param apps        application codes the customer may use
 */
public record CustomerLookup(String userId, String displayName, String maskedPhone, String maskedEmail,
                             List<String> apps) {
}
