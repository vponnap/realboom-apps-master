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
import { InlineConfirm } from './inline-confirm/inline-confirm';
import { ScreenPlaceholder } from './screen-placeholder/screen-placeholder';

const UI_COMPONENTS = [StatusBadge, DataPager, SideDrawer, KeyValueList, LoadingState, EmptyState, ErrorState, ScreenPlaceholder, InlineConfirm];

/**
 * Presentational building blocks shared by the train / change-request / settings screens. Import it next to
 * SharedModule in a feature module (`imports: [SharedModule, SharedUiModule, ...]`). Add new shared pieces here
 * only when at least two screens need them; screen-specific widgets stay in the screen's folder.
 */
@NgModule({
  declarations: UI_COMPONENTS,
  imports: [CommonModule, FormsModule, TranslateModule, RouSharedLibModule],
  exports: UI_COMPONENTS,
})
export class SharedUiModule {}
