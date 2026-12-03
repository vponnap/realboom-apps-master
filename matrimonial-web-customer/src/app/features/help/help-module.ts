import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { SharedModule } from '../../shared/shared-module';
import { Help } from './help';
import { HELP_SCREEN_KEY } from './help.constants';

const routes: Routes = [{ path: '', component: Help, data: { screenKey: HELP_SCREEN_KEY } }];

/** Help and support. */
@NgModule({
  declarations: [Help],
  imports: [SharedModule, RouterModule.forChild(routes)],
})
export class HelpModule {}
