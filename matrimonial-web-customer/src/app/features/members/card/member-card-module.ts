import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { ProfilePhotoModule } from '../../profile/photo/profile-photo-module';
import { MemberCard } from './member-card';

/** The member card, shared by the screens that list members (search, suggestions, the home page). */
@NgModule({
  declarations: [MemberCard],
  imports: [CommonModule, RouterModule, TranslateModule, ProfilePhotoModule],
  exports: [MemberCard],
})
export class MemberCardModule {}
