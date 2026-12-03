import {
  ChangeDetectionStrategy,
  Component,
  OnInit,
  signal,
} from "@angular/core";
import { MatIconModule } from "@angular/material/icon";
import { AdminApiService } from "../core/admin-api.service";
@Component({
  standalone: true,
  imports: [MatIconModule],
  templateUrl: "./dashboard.component.html",
  styleUrls: ["./dashboard.component.css"],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DashboardComponent implements OnInit {
  loading = signal(true);
  metrics = signal<{ label: string; value: unknown; icon: string }[]>([]);
  orders = signal<Record<string, unknown>[]>([]);
  revenueTrend = signal<[string, number][]>([]);
  orderBreakdown = signal<[string, unknown][]>([]);
  paymentBreakdown = signal<[string, unknown][]>([]);
  constructor(private api: AdminApiService) {}
  ngOnInit() {
    this.api.dashboard().subscribe((v) => {
      this.metrics.set(
        [
          ["Customers", v["totalCustomers"], "people"],
          ["Active restaurants", v["activeRestaurants"], "store"],
          ["Total orders", v["totalOrders"], "receipt_long"],
          ["Orders today", v["ordersToday"], "today"],
          ["Revenue today", `INR ${v["revenueToday"]}`, "payments"],
          ["Monthly revenue", `INR ${v["revenueThisMonth"]}`, "trending_up"],
          ["Average order", `INR ${v["averageOrderValue"]}`, "analytics"],
          ["Refund amount", `INR ${v["refundAmount"]}`, "undo"],
        ].map(([label, value, icon]) => ({
          label: String(label),
          value,
          icon: String(icon),
        })),
      );
      this.orders.set((v["recentOrders"] ?? []) as Record<string, unknown>[]);
      this.revenueTrend.set(
        Object.entries((v["revenueTrend"] ?? {}) as Record<string, number>),
      );
      this.orderBreakdown.set(
        Object.entries(
          (v["orderStatusBreakdown"] ?? {}) as Record<string, unknown>,
        ),
      );
      this.paymentBreakdown.set(
        Object.entries(
          (v["paymentStatusBreakdown"] ?? {}) as Record<string, unknown>,
        ),
      );
      this.loading.set(false);
    });
  }
  bar(value: number) {
    const maximum = Math.max(
      ...this.revenueTrend().map((item) => Number(item[1])),
      1,
    );
    return (Number(value) * 100) / maximum;
  }
}
