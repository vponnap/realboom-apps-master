import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { SharedModule } from '../../shared/shared-module';
import { Credits } from './credits';
import { CREDITS_SCREEN_KEY } from './credits.constants';

const routes: Routes = [{ path: '', component: Credits, data: { screenKey: CREDITS_SCREEN_KEY } }];

/** The member's credits (Rider_WalletService): balance and history. */
@NgModule({
  declarations: [Credits],
  imports: [SharedModule, RouterModule.forChild(routes)],
})
export class CreditsModule {}
