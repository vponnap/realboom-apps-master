import { Component, OnDestroy, OnInit, inject } from '@angular/core';
import { RouAmount } from 'rou-shared-lib';
import { Subject } from 'rxjs';
import { takeUntil } from 'rxjs/operators';
import { PrivilegeService } from '../../core/services/privilege.service';
import { WalletAdminService } from '../shared/wallet-admin.service';
import { WalletScopeService } from '../shared/wallet-scope.service';
import { WalletErrorService } from '../shared/wallet-error.service';
import { ADMIN_WALLET_PERMISSIONS, OVERVIEW_TILES, OverviewTile, RECON_STATUS_TONES } from '../shared/wallet.constants';
import { OverviewAppRow, WalletOverview as WalletOverviewData } from '../shared/wallet.models';

/** Wallet overview (`/admin`, screen key admin.wallet): platform credit position, per-app totals, last reconciliation. */
@Component({
  selector: 'app-wallet-overview',
  standalone: false,
  templateUrl: './wallet-overview.html',
  styleUrl: './wallet-overview.scss',
})
export class WalletOverview implements OnInit, OnDestroy {
  private readonly service = inject(WalletAdminService);
  private readonly scope = inject(WalletScopeService);
  private readonly errors = inject(WalletErrorService);
  private readonly privileges = inject(PrivilegeService);
  private readonly destroy$ = new Subject<void>();
  private readonly request$ = new Subject<void>();

  readonly tiles = OVERVIEW_TILES;
  readonly reconTones = RECON_STATUS_TONES;
  readonly canOpenReconciliation = this.privileges.canAccess(ADMIN_WALLET_PERMISSIONS.reconciliation);

  data: WalletOverviewData | null = null;
  loading = false;
  errorMessage = '';
  lastUpdated: Date | null = null;
  /** True while the figures are those of every organization together (the platform organization only; anyone else gets their own). */
  allOrganizations = true;
  /** Whether the combined view could be read, so the switch back and forth is offered. */
  canSwitchScope = false;

  ngOnInit(): void {
    this.allOrganizations = this.scope.resolved ? this.scope.allOrganizations : true;
    this.load();
  }

  /** Switches between every organization together and the session's own organization. */
  toggleScope(): void {
    this.allOrganizations = !this.allOrganizations;
    this.load();
  }

  ngOnDestroy(): void {
    this.request$.next();
    this.request$.complete();
    this.destroy$.next();
    this.destroy$.complete();
  }

  load(): void {
    this.loading = true;
    this.errorMessage = '';
    this.request$.next();
    this.service
      .overview(this.allOrganizations)
      .pipe(takeUntil(this.request$), takeUntil(this.destroy$))
      .subscribe({
        next: (data) => {
          this.loading = false;
          this.data = data;
          this.canSwitchScope = this.canSwitchScope || this.allOrganizations;
          this.scope.set(this.allOrganizations);
          this.lastUpdated = new Date();
        },
        error: (e: unknown) => {
          if (this.allOrganizations && !this.canSwitchScope) {
            // not the platform organization: show this organization's own figures instead
            this.allOrganizations = false;
            this.load();
            return;
          }
          this.loading = false;
          this.errorMessage = this.errors.messageFor(e, 'adminWallet.overview.loadError');
        },
      });
  }

  tileValue(tile: OverviewTile, data: WalletOverviewData): RouAmount | number | null {
    return data[tile.field];
  }

  /** A count tile's number (0 when the field is not a count). */
  tileCount(tile: OverviewTile, data: WalletOverviewData): number {
    const value = this.tileValue(tile, data);
    return typeof value === 'number' ? value : 0;
  }

  trackByApp(_: number, row: OverviewAppRow): string {
    return row.appCode;
  }
}
