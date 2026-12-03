import { ModuleWithProviders, NgModule, NO_ERRORS_SCHEMA } from '@angular/core';
import { CommonModule, CurrencyPipe, DecimalPipe, LowerCasePipe } from '@angular/common';
import { CommonTableComponent } from './common-table/common-table.component';
import { FormsModule, } from '@angular/forms';
import { NgApexchartsModule } from 'ng-apexcharts';
import { TranslateModule } from '@ngx-translate/core';
import { ROU_UPLOAD_TEXTS, RouSharedLibModule } from 'rou-shared-lib';
import { CommonSearchComponent } from './common-search/common-search.component';
import { DocUploadComponent } from './doc-upload/doc-upload.component';
import { DashboardGraphComponent } from './dashboard-graph/dashboard-graph.component';
import { LoaderComponent } from './loader/loader.component';
import { icons, LucideAngularModule } from 'lucide-angular';
import { MaskSecretPipe } from './pipes/secret-mask.pipe';
import { EmailMaskPipe } from './pipes/email-mask.pipe';
import { JsonBeautifyPipe } from './pipes/json-beautify.pipe';
import { ChatComponent } from './chat/chat.component';
import { RptStepper } from './stepper/rpt-stepper.component';
import { uploadTexts } from './upload-texts';

/**
 * Declarations shared by every reports screen. It also re-exports TranslateModule and rou-shared-lib's module, so the
 * screens that import SharedModule get the `translate` pipe, `*rouHasPrivilege` and the `rouDate` pipe without
 * importing them again.
 */
@NgModule({
  declarations: [
    CommonTableComponent,
    CommonSearchComponent,
    DocUploadComponent,
    DashboardGraphComponent,
    LoaderComponent,
    JsonBeautifyPipe,
    ChatComponent,
    RptStepper
  ],
  imports: [
    CommonModule,
    FormsModule,
    NgApexchartsModule,
    LucideAngularModule.pick(icons),
    TranslateModule,
    RouSharedLibModule,
  ],
  schemas: [NO_ERRORS_SCHEMA],
  exports: [
    ChatComponent,
    CommonTableComponent,
    TranslateModule,
    RouSharedLibModule,
    DocUploadComponent,
    DashboardGraphComponent,
    LoaderComponent,
    JsonBeautifyPipe,
    RptStepper
  ],
  providers: [
    LowerCasePipe,
    CurrencyPipe,
    DecimalPipe,
    MaskSecretPipe,
    EmailMaskPipe,
    { provide: ROU_UPLOAD_TEXTS, useFactory: uploadTexts },
  ],
})
export class SharedModule {
  static forRoot(): ModuleWithProviders<SharedModule> {
    return {
      ngModule: SharedModule,
      providers: [MaskSecretPipe, JsonBeautifyPipe]
    };
  }
}
