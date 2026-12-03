import { DOCUMENT } from "@angular/common";
import { ChangeDetectionStrategy, Component, ViewEncapsulation, inject } from "@angular/core";
import { RouterOutlet } from "@angular/router";
import { ensureFoodFonts } from "../core/food-fonts";
import { FoodNavigation } from "../core/food-navigation";

/**
 * Root of every console screen. Carries the console's styles: they are scoped under `.food-admin` (no global rules), so the
 * console looks the same on its own and inside Rider_Web, and never restyles the host page.
 */
@Component({
  selector: "app-food-shell",
  standalone: true,
  imports: [RouterOutlet],
  template: `<div class="food-admin" [class.embedded]="nav.embedded"><router-outlet /></div>`,
  styleUrls: ["./food-shell.component.scss"],
  encapsulation: ViewEncapsulation.None,
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class FoodShellComponent {
  protected readonly nav = inject(FoodNavigation);

  constructor() {
    ensureFoodFonts(inject(DOCUMENT));
  }
}
