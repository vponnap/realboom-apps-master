import { ApplicationConfig, provideZoneChangeDetection } from "@angular/core";
import { provideRouter } from "@angular/router";
import { FOOD_STANDALONE_BASE_PATH } from "./core/food-admin.constants";
import { createFoodRoutes } from "./food.routes";

// Standalone app (ng serve): the console is mounted at the root. HttpClient and the interceptors come with the routes.
export const appConfig: ApplicationConfig = {
  providers: [
    provideZoneChangeDetection({ eventCoalescing: true }),
    provideRouter(createFoodRoutes(FOOD_STANDALONE_BASE_PATH)),
  ],
};
