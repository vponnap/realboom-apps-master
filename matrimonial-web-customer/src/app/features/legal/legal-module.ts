import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { SharedModule } from '../../shared/shared-module';
import { LEGAL_SCREEN_KEYS } from './legal.constants';
import { Legal } from './legal';

const routes: Routes = [
  { path: 'terms', component: Legal, data: { doc: 'terms', screenKey: LEGAL_SCREEN_KEYS.terms } },
  { path: 'privacy', component: Legal, data: { doc: 'privacy', screenKey: LEGAL_SCREEN_KEYS.privacy } },
];

/** The Terms of Use and the Privacy Policy: public pages (mounted at /legal, outside the signed-in shell). */
@NgModule({
  declarations: [Legal],
  imports: [SharedModule, RouterModule.forChild(routes)],
})
export class LegalModule {}
