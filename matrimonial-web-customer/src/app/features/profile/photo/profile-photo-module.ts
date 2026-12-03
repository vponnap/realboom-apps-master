import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ProfilePhoto } from './profile-photo';

/** The profile photo element, shared by every screen that shows a member's picture. */
@NgModule({
  declarations: [ProfilePhoto],
  imports: [CommonModule],
  exports: [ProfilePhoto],
})
export class ProfilePhotoModule {}
