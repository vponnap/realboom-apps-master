package com.railcab.wallet.application.view;

import java.util.List;

/**
 * Where a manager's credits went down the organization structure: the manager at the top and everyone below them, in
 * tree order (a person comes right after the one they report to).
 *
 * @param rootUserId the manager the view is for
 * @param nodes      the manager first, then their team
 */
public record TeamMovementView(String rootUserId, List<TeamMovementNode> nodes) {
}
