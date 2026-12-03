import { RouSharedLibModule } from 'rou-shared-lib';
import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { StatusBadge } from './status-badge/status-badge';
import { DataPager } from './data-pager/data-pager';
import { SideDrawer } from './side-drawer/side-drawer';
import { KeyValueList } from './key-value-list/key-value-list';
import { LoadingState } from './view-states/loading-state';
import { EmptyState } from './view-states/empty-state';
import { ErrorState } from './view-states/error-state';
import { TeamMovementTable } from './team-movement-table/team-movement-table';
import { ScreenHelp } from './screen-help/screen-help';
import { WalletCurrencyPipe, WalletMoneyPipe } from './money.pipes';
import { WalletAmountInputDirective } from './amount-input.directive';

const UI_COMPONENTS = [StatusBadge, DataPager, SideDrawer, KeyValueList, LoadingState, EmptyState, ErrorState, TeamMovementTable, ScreenHelp, WalletMoneyPipe, WalletCurrencyPipe, WalletAmountInputDirective];

/**
 * Presentational building blocks (ported from Rider_AdminWeb's UI kit, only the pieces the wallet screens use).
 * Import it next to SharedModule in a feature module (`imports: [SharedModule, SharedUiModule, ...]`).
 */
@NgModule({
  declarations: UI_COMPONENTS,
  imports: [CommonModule, FormsModule, TranslateModule, RouSharedLibModule],
  exports: UI_COMPONENTS,
})
export class SharedUiModule {}
