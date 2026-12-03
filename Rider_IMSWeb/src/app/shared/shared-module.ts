import { NgModule } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { MaterialModule } from './material-module';
import { AppDialog } from './dialogs/app-dialog/app-dialog';
import { PageHeader } from './components/page-header/page-header';
import { ToastHost } from './components/toast-host/toast-host';

@NgModule({
  declarations: [
    AppDialog,
    PageHeader,
    ToastHost,
  ],
  imports: [
    CommonModule,
    FormsModule,
    ReactiveFormsModule,
    RouterModule,
    MaterialModule,
  ],
  exports: [
    CommonModule,
    FormsModule,
    ReactiveFormsModule,
    RouterModule,
    MaterialModule,
    AppDialog,
    PageHeader,
    ToastHost,
  ],
})
export class SharedModule {}
