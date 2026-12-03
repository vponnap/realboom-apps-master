import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { REPORTS_PERMISSIONS, ROUTE_PERMISSION_DATA_KEY, ROUTE_SCREEN_KEY_DATA_KEY, ROUTE_TABLE_ID_DATA_KEY } from '../core/constants/reports-access.constants';
import { REPORTS_SCREEN_KEYS } from '../core/constants/screen-keys.constants';
import { rouPendingChangesGuard } from 'rou-shared-lib';
import { permissionGuard } from '../core/guards/permission.guard';
import { HomeComponent } from '../home/home.component';
import { CommonTableComponent } from '../shared/common-table/common-table.component';
import { ReportsConfigurationNewComponent } from './reports-configuration-new/reports-configuration-new.component';
import { ReportsCustomFieldsNewComponent } from './reports-custom-fields-new/reports-custom-fields-new.component';
import { ReportTemplateComponent } from './report-template/report-template.component';
import { SystemConfigurationNewComponent } from './system-configuration-new/system-configuration-new.component';

const P = REPORTS_PERMISSIONS;
const K = REPORTS_SCREEN_KEYS;

/** Route data of one screen: the permission key the guard checks, the audit screen key and, for lists, the list name. */
const screen = (permission: string, screenKey: string, tableId?: string) => ({
  [ROUTE_PERMISSION_DATA_KEY]: permission,
  [ROUTE_SCREEN_KEY_DATA_KEY]: screenKey,
  ...(tableId ? { [ROUTE_TABLE_ID_DATA_KEY]: tableId } : {}),
});

/**
 * Same paths as the original app, relative to the mount prefix ('/reports' inside Rider_Web). The original's single
 * `csearch/:id` list route is one route per list here, so each list has its own permission and audit screen key; the
 * list component reads the list name (`SYSTEM_CONFIGURATION`, ...) from the route data.
 */
export const REPORTS_ROUTE_CONFIG: Routes = [
  { path: '', pathMatch: 'full', redirectTo: 'home' },
  { path: 'home', component: HomeComponent, canActivate: [permissionGuard], data: screen(P.dashboard, K.dashboard) },

  { path: 'csearch/SYSTEM_CONFIGURATION', component: CommonTableComponent, canActivate: [permissionGuard], data: screen(P.systemConfig, K.systemConfigList, 'SYSTEM_CONFIGURATION') },
  { path: 'csearch/REPORTS_CUSTOM_FIELDS', component: CommonTableComponent, canActivate: [permissionGuard], data: screen(P.customFields, K.customFieldsList, 'REPORTS_CUSTOM_FIELDS') },
  { path: 'csearch/REPORTS_TEMPLATE', component: CommonTableComponent, canActivate: [permissionGuard], data: screen(P.templates, K.templatesList, 'REPORTS_TEMPLATE') },
  { path: 'csearch/REPORTS_CONFIGURATION', component: CommonTableComponent, canActivate: [permissionGuard], data: screen(P.reportConfig, K.reportConfigList, 'REPORTS_CONFIGURATION') },
  { path: 'csearch/REPORTS', component: CommonTableComponent, canActivate: [permissionGuard], data: screen(P.generatedReports, K.generatedReports, 'REPORTS') },
  { path: 'csearch/AUDITLOG', component: CommonTableComponent, canActivate: [permissionGuard], data: screen(P.auditLogs, K.auditLogs, 'AUDITLOG') },

  { path: 'reports-custom-fields', component: ReportsCustomFieldsNewComponent, canActivate: [permissionGuard], data: screen(P.customFields, K.customFieldsForm) },
  { path: 'reports-custom-fields/cre', component: ReportsCustomFieldsNewComponent, canActivate: [permissionGuard], data: screen(P.customFields, K.customFieldsCreate) },
  { path: 'reports-custom-fields/:id', component: ReportsCustomFieldsNewComponent, canActivate: [permissionGuard], data: screen(P.customFields, K.customFieldsEdit) },
  { path: 'reports-config', component: ReportsConfigurationNewComponent, canActivate: [permissionGuard], data: screen(P.reportConfig, K.reportConfigForm) },
  { path: 'reports-config/cre', component: ReportsConfigurationNewComponent, canActivate: [permissionGuard], data: screen(P.reportConfig, K.reportConfigCreate) },
  { path: 'reports-config/:id', component: ReportsConfigurationNewComponent, canActivate: [permissionGuard], data: screen(P.reportConfig, K.reportConfigEdit) },
  { path: 'system-config', component: SystemConfigurationNewComponent, canActivate: [permissionGuard], data: screen(P.systemConfig, K.systemConfigForm) },
  { path: 'system-config/cre', component: SystemConfigurationNewComponent, canActivate: [permissionGuard], data: screen(P.systemConfig, K.systemConfigCreate) },
  { path: 'system-config/:id', component: SystemConfigurationNewComponent, canActivate: [permissionGuard], data: screen(P.systemConfig, K.systemConfigEdit) },
  { path: 'report-template', component: ReportTemplateComponent, canActivate: [permissionGuard], canDeactivate: [rouPendingChangesGuard], data: screen(P.templates, K.templatesForm) },
  { path: 'report-template/cre', component: ReportTemplateComponent, canActivate: [permissionGuard], canDeactivate: [rouPendingChangesGuard], data: screen(P.templates, K.templatesCreate) },
  { path: 'report-template/:id', component: ReportTemplateComponent, canActivate: [permissionGuard], canDeactivate: [rouPendingChangesGuard], data: screen(P.templates, K.templatesEdit) },
  { path: '**', redirectTo: 'home' },
];

@NgModule({
  imports: [RouterModule.forChild(REPORTS_ROUTE_CONFIG)],
  exports: [RouterModule]
})
export class ReportsGenericRoutingModule { }
