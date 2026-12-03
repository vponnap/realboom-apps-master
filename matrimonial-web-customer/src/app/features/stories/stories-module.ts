import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { SharedModule } from '../../shared/shared-module';
import { Stories } from './stories';
import { STORIES_SCREEN_KEY } from './stories.constants';

const routes: Routes = [{ path: '', component: Stories, data: { screenKey: STORIES_SCREEN_KEY } }];

/** Success stories. */
@NgModule({
  declarations: [Stories],
  imports: [SharedModule, RouterModule.forChild(routes)],
})
export class StoriesModule {}
