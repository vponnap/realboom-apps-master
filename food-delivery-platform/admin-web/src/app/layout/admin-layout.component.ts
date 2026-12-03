import { ChangeDetectionStrategy, Component, signal } from "@angular/core";
import { RouterLink, RouterLinkActive, RouterOutlet } from "@angular/router";
import { MatIconModule } from "@angular/material/icon";
import { MatToolbarModule } from "@angular/material/toolbar";
import { MatButtonModule } from "@angular/material/button";
@Component({
  standalone: true,
  imports: [
    RouterOutlet,
    RouterLink,
    RouterLinkActive,
    MatIconModule,
    MatToolbarModule,
    MatButtonModule,
  ],
  templateUrl: "./admin-layout.component.html",
  styleUrls: ["./admin-layout.component.css"],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AdminLayoutComponent {
  compact = signal(false);
  mobileOpen = signal(false);
  readonly items = [
    ["dashboard", "Dashboard", "dashboard"],
    ["restaurants", "Restaurants", "store"],
    ["categories", "Categories", "category"],
    ["foods", "Food items", "fastfood"],
    ["customers", "Customers", "people"],
    ["admin-users", "Admin users", "admin_panel_settings"],
    ["orders", "Orders", "receipt_long"],
    ["payments", "Payments", "payments"],
    ["refunds", "Refunds", "currency_exchange"],
    ["coupons", "Coupons", "confirmation_number"],
    ["offers", "Offers", "sell"],
    ["reviews", "Reviews", "reviews"],
    ["delivery-partners", "Delivery partners", "delivery_dining"],
    ["support-tickets", "Support tickets", "support_agent"],
    ["notifications", "Notifications", "notifications"],
    ["reports", "Reports", "assessment"],
    ["analytics", "Analytics", "insights"],
    ["audit-logs", "Audit logs", "history"],
    ["settings", "Settings", "settings"],
  ].map(([path, label, icon]) => ({ path, label, icon }));
}
