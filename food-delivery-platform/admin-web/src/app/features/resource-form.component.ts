import {
  ChangeDetectionStrategy,
  Component,
  OnInit,
  signal,
} from "@angular/core";
import {
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  Validators,
} from "@angular/forms";
import { ActivatedRoute } from "@angular/router";
import { FoodNavigation } from "../core/food-navigation";
import { MatButtonModule } from "@angular/material/button";
import { MatCheckboxModule } from "@angular/material/checkbox";
import { MatFormFieldModule } from "@angular/material/form-field";
import { MatInputModule } from "@angular/material/input";
import { MatIconModule } from "@angular/material/icon";
import { MatSelectModule } from "@angular/material/select";
import { AdminApiService } from "../core/admin-api.service";
type Field = {
  key: string;
  label: string;
  type?: "text" | "number" | "email" | "boolean" | "json";
  required?: boolean;
  options?: string[];
  reference?: "restaurants" | "categories" | "customers" | "orders";
};
const schemas: Record<string, Field[]> = {
  restaurants: [
    { key: "name", label: "Restaurant name", required: true },
    { key: "description", label: "Description" },
    { key: "logo", label: "Logo URL" },
    { key: "coverImage", label: "Cover image URL" },
    { key: "address", label: "Address", required: true },
    { key: "city", label: "City", required: true },
    { key: "ownerName", label: "Owner name" },
    { key: "ownerMobile", label: "Owner mobile" },
    { key: "ownerEmail", label: "Owner email", type: "email" },
    { key: "deliveryTime", label: "Delivery time (minutes)", type: "number" },
    { key: "deliveryFee", label: "Delivery fee", type: "number" },
    { key: "packingCharge", label: "Packing charge", type: "number" },
    { key: "minimumOrderAmount", label: "Minimum order", type: "number" },
    { key: "active", label: "Active", type: "boolean" },
  ],
  categories: [
    { key: "name", label: "Category name", required: true },
    { key: "description", label: "Description" },
    { key: "imageUrl", label: "Image URL" },
    { key: "displayOrder", label: "Display order", type: "number" },
    { key: "active", label: "Active", type: "boolean" },
  ],
  foods: [
    { key: "name", label: "Food name", required: true },
    { key: "description", label: "Description" },
    { key: "imageUrl", label: "Image URL" },
    { key: "restaurantId", label: "Restaurant", required: true, reference: "restaurants" },
    { key: "categoryId", label: "Category", required: true, reference: "categories" },
    { key: "foodType", label: "Food type", required: true, options: ["VEG", "NON_VEG", "EGG"] },
    { key: "price", label: "Price", type: "number", required: true },
    { key: "discountPrice", label: "Discount price", type: "number" },
    { key: "preparationTime", label: "Preparation time", type: "number" },
    { key: "available", label: "Available", type: "boolean" },
    { key: "recommended", label: "Recommended", type: "boolean" },
    { key: "bestseller", label: "Bestseller", type: "boolean" },
  ],
  coupons: [
    { key: "code", label: "Code", required: true },
    { key: "description", label: "Description" },
    { key: "discountType", label: "Discount type", required: true, options: ["PERCENTAGE", "FLAT"] },
    {
      key: "discountValue",
      label: "Discount value",
      type: "number",
      required: true,
    },
    { key: "minimumOrder", label: "Minimum order", type: "number" },
    { key: "maximumDiscount", label: "Maximum discount", type: "number" },
    { key: "usageLimit", label: "Usage limit", type: "number" },
    { key: "perCustomerLimit", label: "Per-customer limit", type: "number" },
    { key: "restaurantId", label: "Restaurant (optional)", reference: "restaurants" },
    { key: "active", label: "Active", type: "boolean" },
  ],
  offers: [
    { key: "title", label: "Title", required: true },
    { key: "description", label: "Description" },
    { key: "offerType", label: "Offer type", required: true, options: ["PLATFORM", "RESTAURANT", "CATEGORY"] },
    { key: "discountType", label: "Discount type", required: true, options: ["PERCENTAGE", "FLAT"] },
    { key: "discountValue", label: "Discount value", type: "number" },
    { key: "active", label: "Active", type: "boolean" },
  ],
  "delivery-partners": [
    { key: "name", label: "Name", required: true },
    { key: "mobile", label: "Mobile", required: true },
    { key: "email", label: "Email", type: "email" },
    { key: "vehicleType", label: "Vehicle type", options: ["BIKE", "SCOOTER", "BICYCLE", "CAR"] },
    { key: "vehicleNumber", label: "Vehicle number" },
    { key: "status", label: "Status", options: ["ACTIVE", "INACTIVE", "SUSPENDED"] },
    { key: "availability", label: "Availability", options: ["AVAILABLE", "BUSY", "OFFLINE"] },
  ],
  "support-tickets": [
    { key: "customerId", label: "Customer", required: true, reference: "customers" },
    { key: "orderId", label: "Related order", reference: "orders" },
    { key: "subject", label: "Subject", required: true },
    { key: "description", label: "Description", required: true },
    { key: "status", label: "Status", options: ["OPEN", "IN_PROGRESS", "RESOLVED", "CLOSED"] },
    { key: "priority", label: "Priority", options: ["LOW", "MEDIUM", "HIGH", "URGENT"] },
  ],
  settings: [
    { key: "key", label: "Setting key", required: true },
    { key: "description", label: "Description" },
    { key: "value", label: "Configuration value", type: "json", required: true },
  ],
};
@Component({
  standalone: true,
  imports: [
    ReactiveFormsModule,
    MatButtonModule,
    MatCheckboxModule,
    MatFormFieldModule,
    MatInputModule,
    MatIconModule,
    MatSelectModule,
  ],
  templateUrl: "./resource-form.component.html",
  styleUrls: ["./resource-form.component.css"],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ResourceFormComponent implements OnInit {
  resource = "";
  id = signal<string | null>(null);
  title = signal("Record");
  fields = signal<Field[]>([]);
  saving = signal(false);
  uploading = signal(false);
  referenceOptions = signal<Record<string, Record<string, unknown>[]>>({});
  form = new FormGroup<Record<string, FormControl<unknown>>>({});
  constructor(
    private route: ActivatedRoute,
    private nav: FoodNavigation,
    private api: AdminApiService,
  ) {}
  ngOnInit() {
    this.resource = this.route.snapshot.paramMap.get("resource") ?? "";
    this.id.set(this.route.snapshot.paramMap.get("id"));
    this.title.set(
      this.resource
        .split("-")
        .map((v) => v[0]?.toUpperCase() + v.slice(1))
        .join(" "),
    );
    this.fields.set(schemas[this.resource] ?? []);
    for (const reference of new Set(this.fields().map((field) => field.reference).filter(Boolean))) {
      this.api.list(reference!, 0, 100).subscribe((page) =>
        this.referenceOptions.update((current) => ({ ...current, [reference!]: page.content })),
      );
    }
    for (const field of this.fields()) {
      const validators = field.required ? [Validators.required] : [];
      if (field.type === "email") validators.push(Validators.email);
      this.form.addControl(
        field.key,
        new FormControl(field.type === "boolean" ? false : "", {
          nonNullable: true,
          validators,
        }),
      );
    }
    if (this.id())
      this.api
        .get(this.resource, this.id()!)
        .subscribe((value) => {
          const patch = { ...value };
          if (this.resource === "settings" && patch["value"] != null)
            patch["value"] = JSON.stringify(patch["value"], null, 2);
          this.form.patchValue(patch);
        });
  }
  save() {
    if (this.form.invalid) return;
    this.saving.set(true);
    const payload = { ...this.form.getRawValue() };
    if (this.resource === "settings") {
      try {
        payload["value"] = JSON.parse(String(payload["value"]));
      } catch {
        this.form.controls["value"].setErrors({ json: true });
        this.saving.set(false);
        return;
      }
    }
    this.api
      .save(this.resource, payload, this.id() ?? undefined)
      .subscribe({
        next: () => this.back(),
        error: () => this.saving.set(false),
      });
  }
  back() {
    void this.nav.go(this.resource);
  }
  supportsImage() {
    return ["restaurants", "categories", "foods"].includes(this.resource);
  }
  options(field: Field) {
    return field.reference ? this.referenceOptions()[field.reference] ?? [] : [];
  }
  optionId(field: Field, option: Record<string, unknown>) {
    const key = field.reference === "restaurants" ? "restaurantId" : field.reference === "categories" ? "categoryId" : field.reference === "customers" ? "customerId" : "orderId";
    return option[key];
  }
  optionLabel(field: Field, option: Record<string, unknown>) {
    if (field.reference === "customers") return [option["firstName"], option["lastName"]].filter(Boolean).join(" ") + ` · ${option["email"] ?? ""}`;
    if (field.reference === "orders") return `${option["orderNumber"] ?? "Order"} · ${option["customerName"] ?? ""}`;
    return String(option["name"] ?? "Unnamed");
  }
  upload(event: Event) {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (!file) return;
    this.uploading.set(true);
    this.api.upload(file).subscribe((value) => {
      const field =
        this.form.controls["imageUrl"] ?? this.form.controls["logo"];
      if (field) field.setValue(value.url);
      this.uploading.set(false);
    });
  }
}
