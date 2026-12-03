import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { SharedModule } from '../../shared/shared-module';
import { ProfilePhotoModule } from '../profile/photo/profile-photo-module';
import { MemberCardModule } from './card/member-card-module';
import { MemberDetail } from './detail/member-detail';
import { Discover } from './discover/discover';
import { MEMBERS_SCREEN_KEYS } from './members.constants';

const routes: Routes = [
  { path: 'search', component: Discover, data: { screenKey: MEMBERS_SCREEN_KEYS.discover } },
  { path: 'members/:id', component: MemberDetail, data: { screenKey: MEMBERS_SCREEN_KEYS.profile } },
];

/** Finding other members: suggestions, search and another member's page. Mounted at the top level (search, members/:id). */
@NgModule({
  declarations: [Discover, MemberDetail],
  imports: [SharedModule, ProfilePhotoModule, MemberCardModule, RouterModule.forChild(routes)],
})
export class MembersModule {}
