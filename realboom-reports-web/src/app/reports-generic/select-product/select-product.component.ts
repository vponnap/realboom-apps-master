import { Component, DestroyRef, Inject, OnInit, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouApplicationsService } from 'rou-shared-lib';
import { RPT_DIALOG_DATA, RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { Router } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { PostService } from '../../shared/service/post.service';
import { APIPath } from '../../shared/api-enum';
import { ToastService } from '../../shared/service/toast.service';
import { RC_TOAST_KEYS as T } from '../reports-configuration-new/reports-configuration-new.constants';
import { REPORTS_ROUTES } from './select-product.constants';

/** A product the report configuration can be created for (as returned by the product list endpoint). */
export interface ReportProduct {
  productName: string;
  description?: string;
}

/** Product picker dialog opened by the Create button of the report configuration list. */
@Component({
  selector: 'app-select-product',
  templateUrl: './select-product.component.html',
  styleUrl: './select-product.component.scss',
  standalone: false
})
export class SelectProductComponent implements OnInit {
  private readonly translate = inject(TranslateService);
  private readonly applications = inject(RouApplicationsService);
  private readonly destroyRef = inject(DestroyRef);
  products?: Array<ReportProduct>;
  isLoading!: boolean;
  constructor(@Inject(RPT_DIALOG_DATA) public dialogData: unknown,
    private postService: PostService, private toaster: ToastService,
    private dialogRef: RptDialogRef<SelectProductComponent>, private router: Router) {

  }
  ngOnInit(): void {
    this.getProductNames();
    // names only decorate the codes: a failed lookup leaves the codes as they are
    this.applications.load().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({ error: () => undefined });
  }
  /** The friendly name of an application code (the code itself when UAM has no such application). */
  appName(code: string): string {
    return this.applications.nameOf(code);
  }
  getProductNames() {
    this.isLoading = true;
    this.postService.getAllData(APIPath.SYSTEM_PRODUCTNAMES).subscribe((response: any) => {
      this.isLoading = false;
      if (response.success) {
        this.products = response.responseObject;
        this.toaster.success(this.translate.instant(T.retrieve), response.message.toString());
      } else {
        this.toaster.error(this.translate.instant(T.apiFailed), response.message.toString());
      }
    }, err => {
      this.isLoading = false;
      this.toaster.error(this.translate.instant(T.apiFailed), err.errorMessage.toString());
    })
  }
  cancel() {
    this.dialogRef.close();
  }
  selectProduct(name: string) {
    this.router.navigate(
      [REPORTS_ROUTES.newConfiguration],
      { queryParams: { productName: name } }
    );
    this.dialogRef.close();
  }
  goToSystemConfiguration() {
    this.router.navigate([REPORTS_ROUTES.newSystemConfiguration]);
    this.dialogRef.close();
  }
}
