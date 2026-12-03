import { EnvironmentProviders, Provider } from "@angular/core";
import { provideHttpClient, withInterceptors } from "@angular/common/http";
import { Routes } from "@angular/router";
import { AdminApiService } from "./core/admin-api.service";
import { errorInterceptor } from "./core/error.interceptor";
import { FOOD_BASE_PATH, FoodNavigation } from "./core/food-navigation";
import { hostTokenInterceptor } from "./core/host-token.interceptor";
import { FoodShellComponent } from "./shell/food-shell.component";

/**
 * Everything the console needs that must belong to the console alone, provided on its top route so it is shared by every
 * screen under it and by nothing else:
 *  - the mount path (see FoodNavigation),
 *  - its own HttpClient with the console's interceptors (portal token on food API calls only), so the host app's HttpClient
 *    (Rider_Web) is never touched,
 *  - the API service, created from that HttpClient.
 * There is no sign-in of its own: the portal's session is the only one.
 */
export function foodRouteProviders(basePath: string): (Provider | EnvironmentProviders)[] {
  return [
    { provide: FOOD_BASE_PATH, useValue: basePath },
    provideHttpClient(withInterceptors([hostTokenInterceptor, errorInterceptor])),
    AdminApiService,
    FoodNavigation,
  ];
}

/** The console's routes, for the mount path given: "" for the standalone app, "/food" inside Rider_Web. Every path is relative. */
export function createFoodRoutes(basePath: string): Routes {
  return [
    {
      path: "",
      component: FoodShellComponent,
      providers: foodRouteProviders(basePath),
      children: [
        {
          path: "",
          loadComponent: () =>
            import("./layout/admin-layout.component").then(
              (m) => m.AdminLayoutComponent,
            ),
          children: [
            {
              path: "dashboard",
              loadComponent: () =>
                import("./features/dashboard.component").then(
                  (m) => m.DashboardComponent,
                ),
            },
            {
              path: ":resource/new",
              loadComponent: () =>
                import("./features/resource-form.component").then(
                  (m) => m.ResourceFormComponent,
                ),
            },
            {
              path: ":resource/:id/edit",
              loadComponent: () =>
                import("./features/resource-form.component").then(
                  (m) => m.ResourceFormComponent,
                ),
            },
            {
              path: "reports",
              loadComponent: () =>
                import("./features/reports.component").then(
                  (m) => m.ReportsComponent,
                ),
            },
            {
              path: "analytics",
              loadComponent: () =>
                import("./features/reports.component").then(
                  (m) => m.ReportsComponent,
                ),
            },
            {
              path: "notifications/send",
              loadComponent: () =>
                import("./features/notification-form.component").then(
                  (m) => m.NotificationFormComponent,
                ),
            },
            {
              path: ":resource/:id",
              loadComponent: () =>
                import("./features/entity-detail.component").then(
                  (m) => m.EntityDetailComponent,
                ),
            },
            {
              path: ":resource",
              loadComponent: () =>
                import("./features/resource-list.component").then(
                  (m) => m.ResourceListComponent,
                ),
            },
            { path: "", pathMatch: "full", redirectTo: "dashboard" },
          ],
        },
        { path: "**", redirectTo: "dashboard" },
      ],
    },
  ];
}
