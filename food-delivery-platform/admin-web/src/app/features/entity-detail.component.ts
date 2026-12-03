import {
  ChangeDetectionStrategy,
  Component,
  OnInit,
  signal,
} from "@angular/core";
import { ActivatedRoute } from "@angular/router";
import { FoodNavigation } from "../core/food-navigation";
import { FormControl, ReactiveFormsModule } from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import { MatFormFieldModule } from "@angular/material/form-field";
import { MatInputModule } from "@angular/material/input";
import { MatSelectModule } from "@angular/material/select";
import { MatTabsModule } from "@angular/material/tabs";
import { MatIconModule } from "@angular/material/icon";
import { AdminApiService } from "../core/admin-api.service";
import { presentation } from "./resource-presentation";
@Component({
  standalone: true,
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatTabsModule,
    MatIconModule,
  ],
  templateUrl: "./entity-detail.component.html",
  styleUrls: ["./entity-detail.component.css"],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class EntityDetailComponent implements OnInit {
  resource = "";
  id = "";
  loading = signal(true);
  data = signal<Record<string, unknown>>({});
  title = signal("Details");
  status = new FormControl("", { nonNullable: true });
  partner = new FormControl("", { nonNullable: true });
  reason = new FormControl("Requested by administrator", { nonNullable: true });
  resourceStatus = new FormControl("ACTIVE", { nonNullable: true });
  reply = new FormControl("", { nonNullable: true });
  ticketStatus = new FormControl("IN_PROGRESS", { nonNullable: true });
  priority = new FormControl("MEDIUM", { nonNullable: true });
  partners = signal<Record<string, unknown>[]>([]);
  statusResources = [
    "restaurants",
    "categories",
    "foods",
    "customers",
    "admin-users",
    "delivery-partners",
  ];
  orderStatuses = [
    "CONFIRMED",
    "PREPARING",
    "READY_FOR_PICKUP",
    "PICKED_UP",
    "OUT_FOR_DELIVERY",
    "DELIVERED",
    "CANCELLED",
    "REFUND_PENDING",
    "REFUNDED",
  ];
  constructor(
    private route: ActivatedRoute,
    private nav: FoodNavigation,
    private api: AdminApiService,
  ) {}
  ngOnInit() {
    this.resource = this.route.snapshot.paramMap.get("resource") ?? "";
    this.id = this.route.snapshot.paramMap.get("id") ?? "";
    if (this.resource === "orders")
      this.api.list("delivery-partners", 0, 100, "", { status: "ACTIVE" }).subscribe((page) => this.partners.set(page.content));
    this.load();
  }
  load() {
    this.api.get(this.resource, this.id).subscribe((value) => {
      this.data.set(value);
      this.title.set(
        String(
            value["name"] ??
            value["orderNumber"] ??
            value["firstName"] ??
            `${presentation(this.resource).singular} details`,
        ),
      );
      this.loading.set(false);
    });
  }
  entries() {
    const config = presentation(this.resource);
    return Object.entries(this.data()).filter(
      ([key, value]) =>
        value !== null &&
        value !== "" &&
        !config.hidden?.includes(key) &&
        key !== config.heroImage &&
        !["latitude", "longitude"].includes(key),
    );
  }
  label(key: string) {
    return key.replace(/([A-Z])/g, " $1");
  }
  display(value: unknown) {
    if (value == null || value === "") return "Not provided";
    if (typeof value === "boolean") return value ? "Yes" : "No";
    if (Array.isArray(value))
      return value.map((entry) => typeof entry === "object" ? Object.values(entry as object).join(" · ") : entry).join(", ");
    return typeof value === "object" ? "Configuration" : String(value).replaceAll("_", " ");
  }
  subtitle() {
    return presentation(this.resource).description;
  }
  heroImage() {
    const field = presentation(this.resource).heroImage;
    return field ? String(this.data()[field] ?? "") : "";
  }
  isImage(key: string, value: unknown) {
    return ["logo", "coverImage", "imageUrl", "profileImage"].includes(key) && !!value;
  }
  isCurrency(key: string) {
    return /(amount|price|fee|charge|subtotal|tax|discount|revenue)/i.test(key);
  }
  isDate(key: string, value: unknown) {
    return /(At|Date|Time)$/.test(key) && typeof value === "string" && !/^\d{2}:\d{2}/.test(value);
  }
  isStatus(key: string, value: unknown) {
    return typeof value === "boolean" || /(status|available|active|verified|read|featured|open|veg)$/i.test(key);
  }
  isObject(value: unknown) {
    return value != null && typeof value === "object" && !Array.isArray(value);
  }
  objectEntries(value: unknown) {
    return Object.entries(value as Record<string, unknown>);
  }
  currency(value: unknown) {
    return new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR", maximumFractionDigits: 2 }).format(Number(value));
  }
  date(value: unknown) {
    const date = new Date(String(value));
    return Number.isNaN(date.valueOf()) ? this.display(value) : new Intl.DateTimeFormat("en-IN", { dateStyle: "medium", timeStyle: "short" }).format(date);
  }
  locationUrl() {
    return `https://www.google.com/maps?q=${this.data()["latitude"]},${this.data()["longitude"]}`;
  }
  hasLocation() {
    return this.data()["latitude"] != null && this.data()["longitude"] != null;
  }
  stateClass(value: unknown) {
    const state = String(value).toLowerCase();
    if (["active", "available", "success", "delivered", "visible", "true"].includes(state)) return "positive";
    if (["inactive", "blocked", "failed", "cancelled", "hidden", "false"].includes(state)) return "negative";
    return "neutral";
  }
  edit() {
    void this.nav.go(this.resource, this.id, "edit");
  }
  orderStatus() {
    if (this.status.value)
      this.api
        .orderStatus(this.id, this.status.value)
        .subscribe(() => this.load());
  }
  assign() {
    if (this.partner.value)
      this.api
        .assignDelivery(this.id, this.partner.value)
        .subscribe(() => this.load());
  }
  refund() {
    this.api
      .refund(this.id, undefined, this.reason.value)
      .subscribe(() => this.load());
  }
  changeResourceStatus() {
    this.api
      .updateStatus(this.resource, this.id, this.resourceStatus.value)
      .subscribe(() => this.load());
  }
  review(status: string) {
    this.api.moderateReview(this.id, status).subscribe(() => this.load());
  }
  ticketReply() {
    this.api
      .replyTicket(this.id, {
        reply: this.reply.value,
        status: this.ticketStatus.value,
        priority: this.priority.value,
      })
      .subscribe(() => this.load());
  }
}
