import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { SharedModule } from '../../shared/shared-module';
import { ProfilePhotoModule } from '../profile/photo/profile-photo-module';
import { INTERESTS_SCREEN_KEY } from './interests.constants';
import { Interests } from './interests';

const routes: Routes = [{ path: '', component: Interests, data: { screenKey: INTERESTS_SCREEN_KEY } }];

/** The member's received and sent interests. */
@NgModule({
  declarations: [Interests],
  imports: [SharedModule, ProfilePhotoModule, RouterModule.forChild(routes)],
})
export class InterestsModule {}
