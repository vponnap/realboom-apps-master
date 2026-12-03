import {
  ChangeDetectionStrategy,
  Component,
  OnDestroy,
  OnInit,
  signal,
} from "@angular/core";
import { ActivatedRoute } from "@angular/router";
import { FoodNavigation } from "../core/food-navigation";
import { FormControl, ReactiveFormsModule } from "@angular/forms";
import { Subject, debounceTime, takeUntil } from "rxjs";
import { MatInputModule } from "@angular/material/input";
import { MatButtonModule } from "@angular/material/button";
import { MatIconModule } from "@angular/material/icon";
import { MatPaginatorModule, PageEvent } from "@angular/material/paginator";
import { AdminApiService } from "../core/admin-api.service";
import {
  ResourceColumn,
  presentation,
} from "./resource-presentation";
@Component({
  standalone: true,
  imports: [
    ReactiveFormsModule,
    MatInputModule,
    MatButtonModule,
    MatIconModule,
    MatPaginatorModule,
  ],
  templateUrl: "./resource-list.component.html",
  styleUrls: ["./resource-list.component.css"],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ResourceListComponent implements OnInit, OnDestroy {
  private stop$ = new Subject<void>();
  resource = signal("");
  title = signal("");
  rows = signal<Record<string, unknown>[]>([]);
  columns = signal<ResourceColumn[]>([]);
  loading = signal(true);
  error = signal("");
  total = signal(0);
  page = signal(0);
  size = signal(20);
  search = new FormControl("", { nonNullable: true });
  status = new FormControl("", { nonNullable: true });
  startDate = new FormControl("", { nonNullable: true });
  endDate = new FormControl("", { nonNullable: true });
  minimumAmount = new FormControl("", { nonNullable: true });
  maximumAmount = new FormControl("", { nonNullable: true });
  constructor(
    private route: ActivatedRoute,
    private nav: FoodNavigation,
    private api: AdminApiService,
  ) {}
  ngOnInit() {
    this.route.paramMap.pipe(takeUntil(this.stop$)).subscribe((p) => {
      this.resource.set(p.get("resource") ?? "");
      this.title.set(presentation(this.resource()).title);
      this.load();
    });
    this.search.valueChanges
      .pipe(debounceTime(350), takeUntil(this.stop$))
      .subscribe(() => {
        this.page.set(0);
        this.load();
      });
  }
  ngOnDestroy() {
    this.stop$.next();
    this.stop$.complete();
  }
  load() {
    this.loading.set(true);
    this.api
      .list(this.resource(), this.page(), this.size(), this.search.value, {
        status: this.status.value,
        startDate: this.iso(this.startDate.value, false),
        endDate: this.iso(this.endDate.value, true),
        minimumAmount: this.minimumAmount.value,
        maximumAmount: this.maximumAmount.value,
      })
      .subscribe({
        next: (p) => {
          this.rows.set(p.content);
          this.total.set(p.totalElements);
          this.columns.set(presentation(this.resource()).columns);
          this.loading.set(false);
        },
        error: (e) => {
          this.error.set(e.error?.message ?? "Unable to load records");
          this.loading.set(false);
        },
      });
  }
  changePage(e: PageEvent) {
    this.page.set(e.pageIndex);
    this.size.set(e.pageSize);
    this.load();
  }
  identity(row: Record<string, unknown>) {
    return (
      Object.entries(row).find(
        ([k]) => k.endsWith("Id") || k === "ticketId",
      )?.[1] ?? row
    );
  }
  display(v: unknown) {
    if (v == null || v === "") return "—";
    if (Array.isArray(v)) return v.join(", ");
    if (typeof v === "object")
      return Object.entries(v as Record<string, unknown>)
        .map(([key, value]) => `${this.readableKey(key)}: ${value}`)
        .join(" · ");
    return String(v).replaceAll("_", " ");
  }
  description() {
    return presentation(this.resource()).description;
  }
  resourceIcon() {
    return (
      {
        restaurants: "storefront",
        categories: "category",
        foods: "restaurant_menu",
        customers: "groups",
        "admin-users": "admin_panel_settings",
        orders: "receipt_long",
        payments: "payments",
        refunds: "currency_exchange",
        coupons: "confirmation_number",
        offers: "local_offer",
        reviews: "reviews",
        "delivery-partners": "delivery_dining",
        "support-tickets": "support_agent",
        notifications: "notifications_active",
        settings: "tune",
        "audit-logs": "manage_history",
      } as Record<string, string>
    )[this.resource()] ?? "view_list";
  }
  primary(row: Record<string, unknown>, column: ResourceColumn) {
    if (column.kind === "image")
      return row["name"] ?? this.fullName(row) ?? presentation(this.resource()).singular;
    return this.display(row[column.key]);
  }
  secondary(row: Record<string, unknown>, column: ResourceColumn) {
    if (column.kind === "image") {
      if (row["name"]) return row[column.secondary ?? ""];
      return row["email"] ?? row["mobile"];
    }
    return column.secondary ? row[column.secondary] : null;
  }
  fullName(row: Record<string, unknown>) {
    return [row["firstName"], row["lastName"]].filter(Boolean).join(" ");
  }
  image(row: Record<string, unknown>, column: ResourceColumn) {
    return String(row[column.key] ?? "");
  }
  initials(row: Record<string, unknown>) {
    const name = String(row["name"] ?? this.fullName(row) ?? "FO");
    return name.split(/\s+/).slice(0, 2).map((part) => part[0]).join("").toUpperCase();
  }
  currency(value: unknown) {
    const amount = Number(value);
    return Number.isFinite(amount)
      ? new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR", maximumFractionDigits: 2 }).format(amount)
      : "—";
  }
  date(value: unknown) {
    if (!value) return "—";
    const date = new Date(String(value));
    return Number.isNaN(date.valueOf()) ? this.display(value) : new Intl.DateTimeFormat("en-IN", { dateStyle: "medium", timeStyle: "short" }).format(date);
  }
  state(value: unknown) {
    if (typeof value === "boolean") return value ? "Active" : "Inactive";
    return this.display(value);
  }
  stateClass(value: unknown) {
    const state = String(value).toLowerCase();
    if (["active", "available", "success", "delivered", "visible", "true", "read"].includes(state)) return "positive";
    if (["inactive", "blocked", "failed", "cancelled", "hidden", "false"].includes(state)) return "negative";
    return "neutral";
  }
  readableKey(key: string) {
    return key.replace(/([A-Z])/g, " $1").replace(/^./, (letter) => letter.toUpperCase());
  }
  showStatusFilter() {
    return !["settings", "audit-logs"].includes(this.resource());
  }
  showDateFilters() {
    return ["orders", "payments", "customers", "refunds", "reviews", "support-tickets", "audit-logs"].includes(this.resource());
  }
  showAmountFilters() {
    return ["orders", "payments", "refunds"].includes(this.resource());
  }
  showListActions() {
    return this.resource() !== "settings";
  }
  canCreate() {
    return [
      "restaurants",
      "categories",
      "foods",
      "coupons",
      "offers",
      "delivery-partners",
      "support-tickets",
      "settings",
      "notifications",
    ].includes(this.resource());
  }
  canView() {
    return this.resource() !== "audit-logs";
  }
  canDelete() {
    return [
      "restaurants",
      "categories",
      "foods",
      "coupons",
      "offers",
      "reviews",
      "delivery-partners",
      "support-tickets",
    ].includes(this.resource());
  }
  remove(row: Record<string, unknown>) {
    if (confirm("Delete this record?"))
      this.api
        .delete(this.resource(), String(this.identity(row)))
        .subscribe(() => this.load());
  }
  create() {
    void (this.resource() === "notifications"
      ? this.nav.go("notifications", "send")
      : this.nav.go(this.resource(), "new"));
  }
  edit(row: Record<string, unknown>) {
    void this.nav.go(this.resource(), String(this.identity(row)));
  }
  exportCsv() {
    if (
      ["orders", "payments", "customers", "restaurants", "refunds"].includes(
        this.resource(),
      )
    ) {
      this.api
        .exportReport(this.resource(), {
          status: this.status.value,
          startDate: this.iso(this.startDate.value, false),
          endDate: this.iso(this.endDate.value, true),
          minimumAmount: this.minimumAmount.value,
          maximumAmount: this.maximumAmount.value,
        })
        .subscribe((blob) => this.download(blob));
      return;
    }
    const values = [
      this.columns().map((column) => column.label),
      ...this.rows().map((r) => this.columns().map((column) => this.display(r[column.key]))),
    ];
    const csv = values
      .map((line) =>
        line.map((v) => `"${String(v).replaceAll('"', '""')}"`).join(","),
      )
      .join("\n");
    const a = document.createElement("a");
    a.href = URL.createObjectURL(new Blob([csv], { type: "text/csv" }));
    a.download = `${this.resource()}.csv`;
    a.click();
    URL.revokeObjectURL(a.href);
  }
  download(blob: Blob) {
    const a = document.createElement("a");
    a.href = URL.createObjectURL(blob);
    a.download = `${this.resource()}.csv`;
    a.click();
    URL.revokeObjectURL(a.href);
  }
  iso(value: string, end: boolean) {
    return value
      ? new Date(`${value}T${end ? "23:59:59" : "00:00:00"}`).toISOString()
      : "";
  }
}
