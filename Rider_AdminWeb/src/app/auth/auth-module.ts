import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { AuthRoutingModule } from './auth-routing-module';
import { Login } from './login/login';
import { ChangePassword } from './change-password/change-password';
import { ForgotPassword } from './forgot-password/forgot-password';

@NgModule({
  declarations: [Login, ChangePassword, ForgotPassword],
  imports: [SharedModule, AuthRoutingModule],
})
export class AuthModule {}
