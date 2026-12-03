package com.railcab.wallet.domain.model;

import java.util.List;

/**
 * A user as known by the identity directory (Rider_UAM). Contact details are already masked.
 *
 * @param userId      UAM user id
 * @param displayName display name, may be null
 * @param maskedPhone masked phone, may be null
 * @param maskedEmail masked email, may be null
 * @param apps        application codes the user may use
 */
public record DirectoryUser(String userId, String displayName, String maskedPhone, String maskedEmail,
                            List<String> apps) {
}
