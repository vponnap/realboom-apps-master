import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { SharedModule } from '../../shared/shared-module';
import { ProfilePhotoModule } from '../profile/photo/profile-photo-module';
import { MESSAGES_SCREEN_KEY } from './messages.constants';
import { Messages } from './messages';
import { EmojiPicker } from './emoji/emoji-picker';
import { ChatThread } from './thread/chat-thread';

const routes: Routes = [{ path: '', component: Messages, data: { screenKey: MESSAGES_SCREEN_KEY } }];

/** Messaging between matched members. */
@NgModule({
  declarations: [Messages, ChatThread, EmojiPicker],
  imports: [SharedModule, ProfilePhotoModule, RouterModule.forChild(routes)],
})
export class MessagesModule {}
