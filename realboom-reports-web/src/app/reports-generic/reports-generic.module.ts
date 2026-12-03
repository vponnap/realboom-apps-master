import { NgModule } from '@angular/core';
import { RouChart, RouChartCard, RouKpiCard } from 'rou-shared-lib';
import { CommonModule } from '@angular/common';
import { ReportsGenericRoutingModule } from './reports-generic-routing.module';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { SharedModule } from '../shared/shared.module';
import { DragDropModule } from '@angular/cdk/drag-drop';
import { SystemConfigurationNewComponent } from './system-configuration-new/system-configuration-new.component';
import { ReportsConfigurationNewComponent } from './reports-configuration-new/reports-configuration-new.component';
import { icons, LucideAngularModule } from 'lucide-angular';
import { ReportsCustomFieldsNewComponent } from './reports-custom-fields-new/reports-custom-fields-new.component';
import { SystemConfigViewComponent } from './system-config-view/system-config-view.component';
import { ReportTemplateComponent } from './report-template/report-template.component';
import { SelectProductComponent } from './select-product/select-product.component';
import { ReportConfigurationViewComponent } from './report-configuration-view/report-configuration-view.component';
import { ReportsCustomFieldConfigViewComponent } from './reports-custom-field-config-view/reports-custom-field-config-view.component';
import { MaskSecretPipe } from '../shared/pipes/secret-mask.pipe';
import { EmailMaskPipe } from '../shared/pipes/email-mask.pipe';
import { ReportTemplateViewComponent } from './report-template-view/report-template-view.component';
import { AuditLogViewComponent } from './audit-log-view/audit-log-view.component';
import { JobLogsViewComponent } from './job-logs-view/job-logs-view.component';
import { ReportPreviewComponent } from './report-preview/report-preview.component';
import { HomeComponent } from '../home/home.component';
import { HtmlTemplateEditorComponent } from './report-template/html-template/html-template-editor.component';


@NgModule({
  declarations: [
    SystemConfigurationNewComponent,
    ReportsConfigurationNewComponent,
    ReportsCustomFieldsNewComponent,
    SystemConfigViewComponent,
    ReportTemplateComponent,
    SelectProductComponent,
    ReportConfigurationViewComponent,
    ReportsCustomFieldConfigViewComponent,
    MaskSecretPipe,
    EmailMaskPipe,
    ReportTemplateViewComponent,
    AuditLogViewComponent,
    JobLogsViewComponent,
    ReportPreviewComponent,
    HomeComponent,
    HtmlTemplateEditorComponent
  ],
  imports: [
    CommonModule,
    ReportsGenericRoutingModule,
    FormsModule,
    SharedModule,
    ReactiveFormsModule,
    DragDropModule,
    LucideAngularModule.pick(icons),
    // standalone chart components, used by the dashboard home
    RouKpiCard,
    RouChart,
    RouChartCard,
  ]
})
export class ReportsGenericModule { }
