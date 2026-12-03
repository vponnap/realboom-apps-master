import { Injectable, InjectionToken, inject } from "@angular/core";
import { Router } from "@angular/router";
import { FOOD_STANDALONE_BASE_PATH } from "./food-admin.constants";

/**
 * Path the food console is mounted at: "" when it runs on its own, "/food" inside Rider_Web. The routes set it for their
 * subtree (see food.routes.ts), so every link and redirect below is built from one place.
 */
export const FOOD_BASE_PATH = new InjectionToken<string>("FOOD_BASE_PATH", {
  providedIn: "root",
  factory: () => FOOD_STANDALONE_BASE_PATH,
});

/** Router commands for a path inside the console, for example foodCommands("/food", ["orders", "7"]) -> ["/food", "orders", "7"]. */
export function foodCommands(basePath: string, segments: readonly string[]): string[] {
  return [basePath === "" ? "/" : basePath, ...segments];
}

/**
 * Links and redirects inside the console. Provided by the console's own routes (not in root), so it reads the base path of
 * the mount it lives in.
 */
@Injectable()
export class FoodNavigation {
  private readonly router = inject(Router);
  readonly basePath = inject(FOOD_BASE_PATH);

  /** True when the console runs inside another app (Rider_Web). */
  get embedded(): boolean {
    return this.basePath !== FOOD_STANDALONE_BASE_PATH;
  }

  /** Commands for `routerLink`, for example `[routerLink]="nav.link('orders')"`. */
  link(...segments: string[]): string[] {
    return foodCommands(this.basePath, segments);
  }

  go(...segments: string[]): Promise<boolean> {
    return this.router.navigate(this.link(...segments));
  }
}
