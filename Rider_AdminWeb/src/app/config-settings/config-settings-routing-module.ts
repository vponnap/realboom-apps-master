import { NgModule } from '@angular/core';
import { RouterModule, Routes } from '@angular/router';
import { permissionGuard } from '../auth/permission-guard';
import { ADMIN_SUB_SCREEN_KEYS } from '../shared/constants/screen-keys';
import { SERVICEABILITY_PERMISSION } from './serviceability/serviceability.constants';

/**
 * Routes of the settings & content area (mounted at `config-settings`). Per-route permissions: `system_config`
 * for settings and cities, `view_serviceability` for the serviceability check, `manage_content` for banners, FAQs and app versions. The settings list is the empty
 * path and is listed LAST so the specific paths match first; its detail/history sub-routes belong to the
 * settings module.
 */
const routes: Routes = [
  { path: 'cities', canActivate: [permissionGuard], data: { permission: 'system_config', screenKey: ADMIN_SUB_SCREEN_KEYS.configCities },
    loadChildren: () => import('./cities/cities-module').then((m) => m.ConfigCitiesModule) },
  { path: 'vehicle-types', canActivate: [permissionGuard], data: { permission: 'view_vehicle_types', screenKey: ADMIN_SUB_SCREEN_KEYS.configVehicleTypes },
    loadChildren: () => import('./vehicle-types/vehicle-types-module').then((m) => m.ConfigVehicleTypesModule) },
  { path: 'serviceability', canActivate: [permissionGuard], data: { permission: SERVICEABILITY_PERMISSION, screenKey: ADMIN_SUB_SCREEN_KEYS.configServiceability },
    loadChildren: () => import('./serviceability/serviceability-module').then((m) => m.ConfigServiceabilityModule) },
  { path: 'banners', canActivate: [permissionGuard], data: { permission: 'manage_content', screenKey: ADMIN_SUB_SCREEN_KEYS.configBanners },
    loadChildren: () => import('./banners/banners-module').then((m) => m.ConfigBannersModule) },
  { path: 'faqs', canActivate: [permissionGuard], data: { permission: 'manage_content', screenKey: ADMIN_SUB_SCREEN_KEYS.configFaqs },
    loadChildren: () => import('./faqs/faqs-module').then((m) => m.ConfigFaqsModule) },
  { path: 'app-versions', canActivate: [permissionGuard], data: { permission: 'manage_content', screenKey: ADMIN_SUB_SCREEN_KEYS.configAppVersions },
    loadChildren: () => import('./app-versions/app-versions-module').then((m) => m.ConfigAppVersionsModule) },
  { path: '', canActivate: [permissionGuard], data: { permission: 'system_config', screenKey: ADMIN_SUB_SCREEN_KEYS.configSettingsList },
    loadChildren: () => import('./settings/settings-module').then((m) => m.ConfigSettingsModule) },
];

@NgModule({
  imports: [RouterModule.forChild(routes)],
  exports: [RouterModule],
})
export class ConfigSettingsAreaRoutingModule {}
