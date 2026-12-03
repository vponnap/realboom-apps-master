import { NgModule } from '@angular/core';
import { SharedModule } from '../shared/shared-module';
import { ChangePassword } from './change-password/change-password';
import { Login } from './login/login';
import { Register } from './register/register';
import { RegisterDone } from './register/register-done';
import { RegisterVerify } from './register/register-verify';

/** The pre-sign-in screens (login and "Create account") and the forced change of a temporary password. */
@NgModule({
  declarations: [Login, ChangePassword, Register, RegisterVerify, RegisterDone],
  imports: [SharedModule],
  exports: [Login, ChangePassword, Register, RegisterVerify, RegisterDone],
})
export class AuthModule {}
