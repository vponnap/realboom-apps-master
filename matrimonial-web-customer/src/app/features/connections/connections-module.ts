import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { SharedModule } from '../../shared/shared-module';
import { ProfilePhotoModule } from '../profile/photo/profile-photo-module';
import { Connections } from './connections';
import { CONNECTION_KIND_DATA_KEY, CONNECTION_SCREEN_KEYS } from './connections.constants';
import { ConnectionKind } from './connections.models';

const route = (kind: ConnectionKind) => ({
  path: kind,
  component: Connections,
  data: { [CONNECTION_KIND_DATA_KEY]: kind, screenKey: CONNECTION_SCREEN_KEYS[kind] },
});

const routes: Routes = [route('favorites'), route('viewers'), route('blocked'), route('referrals')];

/** The lists of people around the member: favourites, profile viewers, blocked members and referrals. Mounted at the top level. */
@NgModule({
  declarations: [Connections],
  imports: [SharedModule, ProfilePhotoModule, RouterModule.forChild(routes)],
})
export class ConnectionsModule {}
