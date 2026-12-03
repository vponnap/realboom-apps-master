import { ChangeDetectionStrategy, Component, OnInit, signal } from "@angular/core";
import {
  FormControl,
  FormGroup,
  ReactiveFormsModule,
  Validators,
} from "@angular/forms";
import { MatButtonModule } from "@angular/material/button";
import { MatFormFieldModule } from "@angular/material/form-field";
import { MatInputModule } from "@angular/material/input";
import { MatIconModule } from "@angular/material/icon";
import { MatSelectModule } from "@angular/material/select";
import { AdminApiService } from "../core/admin-api.service";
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
  templateUrl: "./notification-form.component.html",
  styleUrls: ["./notification-form.component.css"],
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class NotificationFormComponent implements OnInit {
  sending = signal(false);
  result = signal("");
  form = new FormGroup({
    targetType: new FormControl("ALL", { nonNullable: true }),
    city: new FormControl("", { nonNullable: true }),
    customers: new FormControl<string[]>([], { nonNullable: true }),
    title: new FormControl("", {
      nonNullable: true,
      validators: [Validators.required],
    }),
    message: new FormControl("", {
      nonNullable: true,
      validators: [Validators.required],
    }),
  });
  constructor(private api: AdminApiService) {}
  customers = signal<Record<string, unknown>[]>([]);
  ngOnInit() {
    this.api.list("customers", 0, 100).subscribe((page) => this.customers.set(page.content));
  }
  send() {
    if (this.form.invalid) return;
    this.sending.set(true);
    const value = this.form.getRawValue();
    this.api
      .sendNotification({
        targetType: value.targetType,
        city: value.city,
        customerIds: value.customers,
        title: value.title,
        message: value.message,
        type: "ADMIN",
      })
      .subscribe((response: any) => {
        this.result.set(`Sent to ${response.recipientCount} customers`);
        this.sending.set(false);
      });
  }
}
