import {
  ChangeDetectionStrategy,
  Component,
  OnInit,
  signal,
} from "@angular/core";
import { FormControl, ReactiveFormsModule } from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import { MatFormFieldModule } from "@angular/material/form-field";
import { MatInputModule } from "@angular/material/input";
import { MatIconModule } from "@angular/material/icon";
import { MatSelectModule } from "@angular/material/select";
import { AdminApiService } from "../core/admin-api.service";
import { ResourceColumn, presentation } from "./resource-presentation";
@Component({
  standalone: true,
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatIconModule,
    MatSelectModule,
  ],
  templateUrl: "./reports.component.html",
  styleUrls: ["./reports.component.css"],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReportsComponent implements OnInit {
  report = new FormControl("orders", { nonNullable: true });
  start = new FormControl("", { nonNullable: true });
  end = new FormControl("", { nonNullable: true });
  rows = signal<Record<string, unknown>[]>([]);
  analytics = signal<Record<string, unknown>>({});
  constructor(private api: AdminApiService) {}
  ngOnInit() {
    this.load();
  }
  load() {
    const filters = {
      startDate: this.iso(this.start.value, false),
      endDate: this.iso(this.end.value, true),
    };
    this.api
      .report(this.report.value, filters)
      .subscribe((v) => this.rows.set(v));
    this.api
      .analytics(filters.startDate, filters.endDate)
      .subscribe((v) => this.analytics.set(v));
  }
  columns() {
    return presentation(this.report.value).columns.filter((column) =>
      this.rows().some((row) => row[column.key] != null),
    );
  }
  metrics() {
    const analytics = this.analytics();
    return [
      "grossMerchandiseValue",
      "platformRevenue",
      "platformFeeCollected",
      "averageOrderValue",
      "repeatCustomerRate",
      "cancellationRate",
      "paymentFailureRate",
    ]
      // null = no local figure (platform revenue comes from the franchise ledger when the sales journal is on)
      .filter((key) => analytics[key] !== null)
      .map((key) => [key.replace(/([A-Z])/g, " $1"), analytics[key] ?? 0]);
  }
  trend() {
    return Object.entries(
      (this.analytics()["revenueTrend"] ?? {}) as Record<string, number>,
    );
  }
  bar(value: number) {
    const max = Math.max(...this.trend().map((v) => Number(v[1])), 1);
    return (Number(value) * 100) / max;
  }
  display(v: unknown) {
    if (v == null || v === "") return "—";
    if (Array.isArray(v)) return v.join(", ");
    return typeof v === "object" ? "Structured data" : String(v).replaceAll("_", " ");
  }
  cell(row: Record<string, unknown>, column: ResourceColumn) {
    const value = row[column.key];
    if (column.kind === "currency") return new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR" }).format(Number(value));
    if (column.kind === "date" && value) return new Intl.DateTimeFormat("en-IN", { dateStyle: "medium" }).format(new Date(String(value)));
    return this.display(value);
  }
  iso(value: string, end: boolean) {
    if (!value) return "";
    return new Date(`${value}T${end ? "23:59:59" : "00:00:00"}`).toISOString();
  }
}
