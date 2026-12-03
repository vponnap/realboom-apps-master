package com.railcab.wallet.application.view;

import com.railcab.wallet.common.money.MoneyAmount;

/**
 * One person in a team's money movement. Amounts are decimal strings with two places.
 *
 * @param userId          UAM user id
 * @param displayName     the person's name, null for the top of the tree when it is not known
 * @param managerUserId   who they report to within the tree; null for the top
 * @param depth           0 for the top, 1 for their direct reports, and so on
 * @param balance         what is in their wallet now
 * @param funded          credits that came in from outside the team (admin grants, agent loads, purchases)
 * @param received        credits received from managers sharing their wallet (member transfers)
 * @param shared          credits they shared with their own team
 * @param spent           credits they used (consumption less refunds)
 * @param subtreeBalance  their balance plus everyone below them
 * @param subtreeSpent    what they and everyone below them used
 */
public record TeamMovementNode(String userId, String displayName, String managerUserId, int depth, MoneyAmount balance,
                               MoneyAmount funded, MoneyAmount received, MoneyAmount shared, MoneyAmount spent, MoneyAmount subtreeBalance,
                               MoneyAmount subtreeSpent) {
}
