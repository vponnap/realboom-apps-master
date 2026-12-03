import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ReactiveFormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { Mock, vi } from 'vitest';
import { Subject, of, throwError } from 'rxjs';
import { TeamMovementView } from '../agent-wallet.models';
import { AgentWalletService } from '../agent-wallet.service';
import { TeamMovementTable } from '../../shared/ui/team-movement-table/team-movement-table';
import { AgentWalletTeamMovement } from './agent-wallet-team-movement';
import { ScreenHelp } from '../../shared/ui/screen-help/screen-help';
import { LoadingState } from '../../shared/ui/view-states/loading-state';

const VIEW: TeamMovementView = {
  rootUserId: 'boss',
  nodes: [
    { userId: 'boss', displayName: null, managerUserId: null, depth: 0, balance: { code: 'INR', value: 350 }, funded: { code: 'INR', value: 1000 }, received: { code: 'INR', value: 0 }, shared: { code: 'INR', value: 650 }, spent: { code: 'INR', value: 0 }, subtreeBalance: { code: 'INR', value: 900 }, subtreeSpent: { code: 'INR', value: 100 } },
  ],
};

describe('AgentWalletTeamMovement', () => {
  let fixture: ComponentFixture<AgentWalletTeamMovement>;
  let component: AgentWalletTeamMovement;
  let wallet: { teamMovement: Mock; onboardedAppCodes: Mock };

  async function setup(): Promise<void> {
    await TestBed.configureTestingModule({
      imports: [
        CommonModule,
        ReactiveFormsModule,
        RouterModule.forRoot([]),
        TranslateModule.forRoot(),
        RouSharedLibModule.forRoot({ gatewayUrl: '', adminApiUrl: '', currentUserId: () => null }),
      ],
      declarations: [AgentWalletTeamMovement, TeamMovementTable, ScreenHelp, LoadingState],
      providers: [
        { provide: AgentWalletService, useValue: wallet },
        { provide: RouPrivilegeAccessService, useValue: { changes$: new Subject<void>(), can: () => true } },
      ],
    }).compileComponents();
    fixture = TestBed.createComponent(AgentWalletTeamMovement);
    component = fixture.componentInstance;
    fixture.detectChanges();
  }

  beforeEach(() => {
    wallet = { teamMovement: vi.fn(() => of(VIEW)), onboardedAppCodes: vi.fn(() => of(['MATRIMONY'])) };
  });

  it('loads the movement when it opens, for all apps and dates', async () => {
    await setup();
    expect(wallet.teamMovement).toHaveBeenCalledWith({ app: '', from: '', to: '' });
    expect(component.view).toEqual(VIEW);
    expect(component.apps).toEqual(['MATRIMONY']);
  });

  it('reloads with the chosen filters', async () => {
    await setup();
    component.filters.setValue({ app: 'MATRIMONY', from: '2026-10-01', to: '2026-10-15' });

    component.load();

    expect(wallet.teamMovement).toHaveBeenLastCalledWith({ app: 'MATRIMONY', from: '2026-10-01', to: '2026-10-15' });
  });

  it('shows the reason when it can not be loaded', async () => {
    wallet.teamMovement.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 503, error: { errorCode: 'DOWNSTREAM_UNAVAILABLE' } })));
    await setup();
    expect(component.view).toBeNull();
    expect(component.errorKey).toBeTruthy();
  });
});
