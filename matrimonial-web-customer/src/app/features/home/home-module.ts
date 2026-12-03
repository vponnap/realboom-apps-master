import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { RouChart, RouChartCard, RouKpiCard } from 'rou-shared-lib';
import { SharedModule } from '../../shared/shared-module';
import { MemberCardModule } from '../members/card/member-card-module';
import { ProfilePhotoModule } from '../profile/photo/profile-photo-module';
import { Home } from './home';

const routes: Routes = [{ path: '', component: Home }];

/** The member's landing page. */
@NgModule({
  declarations: [Home],
  // The chart components are standalone: ApexCharts is loaded with this screen, not with the rest of the app.
  imports: [SharedModule, RouChart, RouChartCard, RouKpiCard, ProfilePhotoModule, MemberCardModule, RouterModule.forChild(routes)],
})
export class HomeModule {}
