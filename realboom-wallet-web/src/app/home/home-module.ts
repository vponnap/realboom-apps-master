import { NgModule } from '@angular/core';
import { RouterModule } from '@angular/router';
import { RouBriefing, RouChart, RouChartCard, RouKpiCard } from 'rou-shared-lib';
import { SharedModule } from '../shared/shared-module';
import { WalletHome } from './wallet-home';

/** The task-based Wallet home, mounted at /home: platform figures for admins, plus cards that only link to screens that already exist. */
@NgModule({
  declarations: [WalletHome],
  // The chart components are standalone: ApexCharts is loaded with this screen, not with the rest of the app.
  imports: [SharedModule, RouBriefing, RouChart, RouChartCard, RouKpiCard, RouterModule.forChild([{ path: '', component: WalletHome }])],
})
export class HomeModule {}
