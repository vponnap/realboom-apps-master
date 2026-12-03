import { NgModule } from "@angular/core";
import { RouterModule } from "@angular/router";
import { FOOD_MOUNT_PATH } from "../core/food-admin.constants";
import { createFoodRoutes } from "../food.routes";

/**
 * Federated entry point loaded by Rider_Web (the native-federation host shell) via
 * `loadRemoteModule('railcab-food', './FoodRoutes').then(m => m.FoodRemoteEntryModule)`
 * (Rider_Web/src/app/app-routing-module.ts, path 'food'). The exposed key ('./FoodRoutes') and the class name are what that
 * call site names, so change them in both places or neither.
 *
 * The console keeps its own sign-in (the food API has its own accounts, it is not on UAM), its own HttpClient with its
 * own interceptors, and its own storage keys; all of it is provided on the top route (see food.routes.ts), so nothing
 * leaks into the host. Every path is relative; FOOD_MOUNT_PATH is the prefix the host mounts it at, used for the console's
 * own links and redirects.
 */
@NgModule({
  imports: [RouterModule.forChild(createFoodRoutes(FOOD_MOUNT_PATH))],
})
export class FoodRemoteEntryModule {}
