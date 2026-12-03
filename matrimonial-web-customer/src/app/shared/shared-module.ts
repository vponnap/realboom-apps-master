import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { RouMaterialModule, RouSharedLibModule } from 'rou-shared-lib';
import { AccountCentreTabs } from './account-centre/account-centre-tabs';

/**
 * What every feature module imports: Angular basics, Material, rou-shared-lib's components/directives
 * (`rou-*`, `*rouHasPrivilege`) and the `translate` pipe. Root configuration lives in CoreModule.
 */
@NgModule({
  declarations: [AccountCentreTabs],
  imports: [CommonModule, RouterModule, TranslateModule],
  exports: [
    AccountCentreTabs,
    CommonModule,
    FormsModule,
    ReactiveFormsModule,
    RouterModule,
    RouMaterialModule,
    RouSharedLibModule,
    TranslateModule,
  ],
})
export class SharedModule {}
