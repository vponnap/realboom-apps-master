import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { Header } from './header/header';
import { Layout } from './layout';
import { Sidebar } from './sidebar/sidebar';

/** The signed-in shell (sidebar + header + routed screen) that hosts the agent and admin areas. */
@NgModule({
  declarations: [Layout, Sidebar, Header],
  imports: [SharedModule],
  exports: [Layout],
})
export class LayoutModule {}
