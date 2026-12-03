import { CommonModule } from '@angular/common';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, RouterModule, convertToParamMap } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouSharedLibModule } from 'rou-shared-lib';
import { Mock, vi } from 'vitest';
import { of, throwError } from 'rxjs';
import { TeamMovementView } from '../../agent/agent-wallet.models';
import { TeamMovementTable } from '../../shared/ui/team-movement-table/team-movement-table';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import { WalletTeamMovement } from './wallet-team-movement';
import { ScreenHelp } from '../../shared/ui/screen-help/screen-help';
import { LoadingState } from '../../shared/ui/view-states/loading-state';

const inr = (value: number) => ({ code: 'INR', value });
const VIEW: TeamMovementView = {
  rootUserId: 'mgr-1',
  nodes: [
    { userId: 'mgr-1', displayName: null, managerUserId: null, depth: 0, balance: inr(1), funded: inr(2), received: inr(0), shared: inr(1), spent: inr(0), subtreeBalance: inr(1), subtreeSpent: inr(0) },
  ],
};

describe('WalletTeamMovement', { timeout: 30_000 }, () => {
  let fixture: ComponentFixture<WalletTeamMovement>;
  let component: WalletTeamMovement;
  let service: { teamMovement: Mock; departmentHeads: Mock };

  async function setup(userParam: string | null): Promise<void> {
    await TestBed.configureTestingModule({
      imports: [
        CommonModule,
        ReactiveFormsModule,
        RouterModule.forRoot([]),
        TranslateModule.forRoot(),
        RouSharedLibModule.forRoot({ gatewayUrl: '', adminApiUrl: '', currentUserId: () => null }),
      ],
      declarations: [WalletTeamMovement, TeamMovementTable, ScreenHelp, LoadingState],
      providers: [
        { provide: WalletAdminService, useValue: service },
        { provide: WalletErrorService, useValue: { messageFor: () => 'could not load' } },
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap(userParam ? { user: userParam } : {}) } } },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(WalletTeamMovement);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  beforeEach(() => {
    service = {
      teamMovement: vi.fn(() => of(VIEW)),
      departmentHeads: vi.fn(() => of([{ unitId: 'u1', unitCode: 'TECH', unitName: 'Technology', userId: 'user-asha', headName: 'Asha' }])),
    };
  });

  it('waits for a user id when opened from the menu', async () => {
    await setup(null);
    expect(service.teamMovement).not.toHaveBeenCalled();
    component.load();
    expect(service.teamMovement).not.toHaveBeenCalled();
    expect(component.form.controls.userId.invalid).toBe(true);
  });

  it('opens straight away for the user named in the link', async () => {
    await setup('mgr-1');
    expect(service.teamMovement).toHaveBeenCalledWith('mgr-1', { app: '', from: '', to: '' });
    expect(component.view).toEqual(VIEW);
  });

  it('loads for a typed user id with the filters, trimming the app', async () => {
    await setup(null);
    component.form.setValue({ userId: 'mgr-2', app: ' MATRIMONY ', from: '2026-10-01', to: '' });

    component.load();

    expect(service.teamMovement).toHaveBeenCalledWith('mgr-2', { app: 'MATRIMONY', from: '2026-10-01', to: '' });
  });

  it('shows the reason when it can not be loaded', async () => {
    service.teamMovement.mockReturnValue(throwError(() => new Error('down')));
    await setup('mgr-1');
    expect(component.view).toBeNull();
    expect(component.errorMessage).toBe('could not load');
  });

  it('offers the department heads and opens a picked head straight away', async () => {
    await setup(null);

    expect(component.heads.map((h) => h.userId)).toEqual(['user-asha']);
    component.pickHead('user-asha');

    expect(service.teamMovement).toHaveBeenCalledWith('user-asha', expect.anything());
  });
});
