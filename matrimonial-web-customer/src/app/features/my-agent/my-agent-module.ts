import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';

import { SharedModule } from '../../shared/shared-module';
import { MY_AGENT_SCREEN_KEY } from './my-agent.constants';
import { MyAgent } from './my-agent';

const routes: Routes = [{ path: '', component: MyAgent, data: { screenKey: MY_AGENT_SCREEN_KEY } }];

/** The member's own agent: rating and complaints. */
@NgModule({
  declarations: [MyAgent],
  imports: [SharedModule, RouterModule.forChild(routes)],
})
export class MyAgentModule {}
