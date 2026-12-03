import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { SharedModule } from '../../shared/shared-module';
import { Landing } from './landing';
import { LANDING_SCREEN_KEY } from './landing.constants';

const routes: Routes = [{ path: '', component: Landing, data: { screenKey: LANDING_SCREEN_KEY } }];

/** The public opening page (mounted at the app's root, outside the signed-in shell). */
@NgModule({
  declarations: [Landing],
  imports: [SharedModule, RouterModule.forChild(routes)],
})
export class LandingModule {}
