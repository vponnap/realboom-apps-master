import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { Login } from './login/login';

/** The pre-sign-in screens (the login page). */
@NgModule({
  declarations: [Login],
  imports: [SharedModule],
  exports: [Login],
})
export class AuthModule {}
