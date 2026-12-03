import { CommonModule } from '@angular/common';
import { TestBed } from '@angular/core/testing';
import { TranslateModule } from '@ngx-translate/core';
import { RouAmount } from 'rou-shared-lib';
import { describe, expect, it } from 'vitest';
import { TeamMovementNode, TeamMovementView } from '../../../agent/agent-wallet.models';
import { TeamMovementTable } from './team-movement-table';

function node(userId: string, displayName: string | null, depth: number, managerUserId: string | null, extra: Partial<TeamMovementNode> = {}): TeamMovementNode {
  return {
    userId,
    displayName,
    managerUserId,
    depth,
    balance: { code: 'INR', value: 10 },
    funded: { code: 'INR', value: 0 },
    received: { code: 'INR', value: 0 },
    shared: { code: 'INR', value: 0 },
    spent: { code: 'INR', value: 0 },
    subtreeBalance: { code: 'INR', value: 10 },
    subtreeSpent: { code: 'INR', value: 0 },
    ...extra,
  };
}

const VIEW: TeamMovementView = {
  rootUserId: 'boss',
  nodes: [node('boss', null, 0, null, { funded: { code: 'INR', value: 1000 }, subtreeBalance: { code: 'INR', value: 900 } }), node('asha', 'Asha', 1, 'boss'), node('bala', 'Bala', 2, 'asha')],
};

describe('TeamMovementTable', () => {
  async function render(view: TeamMovementView | null, rootLabel = '') {
    await TestBed.configureTestingModule({
      imports: [CommonModule, TranslateModule.forRoot()],
      declarations: [TeamMovementTable],
    }).compileComponents();
    const fixture = TestBed.createComponent(TeamMovementTable);
    fixture.componentInstance.view = view;
    fixture.componentInstance.rootLabel = rootLabel;
    fixture.detectChanges();
    return fixture;
  }

  it('lists the manager first and indents each level of the team', async () => {
    const fixture = await render(VIEW, 'You');
    const component = fixture.componentInstance;
    const rows = (fixture.nativeElement as HTMLElement).querySelectorAll('tbody tr');

    expect(rows.length).toBe(3);
    expect(component.label(VIEW.nodes[0])).toBe('You');
    expect(component.label(VIEW.nodes[1])).toBe('Asha');
    expect(component.label(VIEW.nodes[2])).toBe('Bala');
    expect(component.indent(VIEW.nodes[2])).toBeGreaterThan(component.indent(VIEW.nodes[1]));
    expect(rows[0].classList.contains('movement-root')).toBe(true);
  });

  it('draws the table on the shared theme table (scrolling frame + common-table), like every other wallet table', async () => {
    const el = (await render(VIEW, 'You')).nativeElement as HTMLElement;
    const table = el.querySelector('.table-frame > table');
    expect(table).not.toBeNull();
    expect(table?.classList).toContain('common-table');
    expect(el.querySelectorAll('thead th.num').length).toBe(7);
  });

  it('falls back to the user id when nobody gave a name', async () => {
    const fixture = await render(VIEW);
    expect(fixture.componentInstance.label(VIEW.nodes[0])).toBe('boss');
  });

  it('shows the figures formatted, and a note when the manager has no team', async () => {
    const alone: TeamMovementView = { rootUserId: 'solo', nodes: [node('solo', null, 0, null, { balance: { code: 'INR', value: 1234567.5 } })] };
    const fixture = await render(alone);
    const text = (fixture.nativeElement as HTMLElement).textContent ?? '';

    expect(fixture.componentInstance.alone).toBe(true);
    expect(text).toContain('12,34,567.50');
    expect(text).toContain('teamMovement.alone');
  });

  it('still shows a legacy decimal-string amount sent during the rollout', async () => {
    const legacy: TeamMovementView = { rootUserId: 'solo', nodes: [node('solo', null, 0, null, { balance: '7654.3' as unknown as RouAmount })] };
    const fixture = await render(legacy);
    expect((fixture.nativeElement as HTMLElement).textContent ?? '').toContain('7,654.30');
  });

  it('renders nothing before there is a view', async () => {
    const fixture = await render(null);
    expect((fixture.nativeElement as HTMLElement).querySelector('table')).toBeNull();
  });
});
