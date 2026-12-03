import { NgModule } from '@angular/core';

import { SharedModule } from '../shared/shared-module';
import { StoryDetailDialog } from './story-detail-dialog/story-detail-dialog';
import { SuccessStories } from './success-stories';
import { SuccessStoriesRoutingModule } from './success-stories-routing-module';

@NgModule({
  declarations: [SuccessStories, StoryDetailDialog],
  imports: [SharedModule, SuccessStoriesRoutingModule],
})
export class SuccessStoriesModule {}
