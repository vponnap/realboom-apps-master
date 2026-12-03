import { Component, Input } from '@angular/core';
import { TeamMovementNode, TeamMovementView } from '../../../agent/agent-wallet.models';
import { formatAmount } from '../../../agent/agent-wallet.utils';

/** Pixels of indent per level of the team tree. */
const INDENT_PX = 20;

/**
 * The team money movement as an indented table: the manager first, then everyone below them. Presentational only; both
 * the manager's own screen and the admin screen feed it the same view.
 */
@Component({
  selector: 'app-team-movement-table',
  standalone: false,
  templateUrl: './team-movement-table.html',
  styleUrl: './team-movement-table.scss',
})
export class TeamMovementTable {
  @Input() view: TeamMovementView | null = null;
  /** What to call the top of the tree when the API gave no name (the manager's own screen says "You"). */
  @Input() rootLabel = '';

  readonly amount = formatAmount;

  get nodes(): readonly TeamMovementNode[] {
    return this.view?.nodes ?? [];
  }

  get alone(): boolean {
    return this.nodes.length === 1;
  }

  label(node: TeamMovementNode): string {
    if (node.depth === 0 && !node.displayName && this.rootLabel) return this.rootLabel;
    return node.displayName || node.userId;
  }

  indent(node: TeamMovementNode): number {
    return node.depth * INDENT_PX;
  }
}
