import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { SharedModule } from '../../shared/shared-module';
import { ProfileEdit } from './edit/profile-edit';
import { ProfileOverview } from './overview/profile-overview';
import { ProfilePhotoModule } from './photo/profile-photo-module';
import { PROFILE_SCREEN_KEYS } from './profile.constants';

const routes: Routes = [
  { path: '', component: ProfileOverview, data: { screenKey: PROFILE_SCREEN_KEYS.overview } },
  { path: 'edit', component: ProfileEdit, data: { screenKey: PROFILE_SCREEN_KEYS.edit } },
];

/** The member's own profile: overview with photos, and the create/edit form. */
@NgModule({
  declarations: [ProfileOverview, ProfileEdit],
  imports: [SharedModule, ProfilePhotoModule, RouterModule.forChild(routes)],
})
export class ProfileModule {}
