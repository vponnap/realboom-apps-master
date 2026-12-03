import { ChangeDetectorRef, Component, DestroyRef, Inject, OnInit, ViewEncapsulation, inject } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouApplicationsService } from 'rou-shared-lib';
import { RPT_DIALOG_DATA, RptDialogRef } from '../../shared/dialog/rpt-dialog.types';
import { TranslateService } from '@ngx-translate/core';
import { FileStorageInfo, StorageProvider, SystemConfig } from '../../shared/model';
import { PostService } from '../../shared/service/post.service';
import { APIPath } from '../../shared/api-enum';
import { Router } from '@angular/router';
import { ToastService } from '../../shared/service/toast.service';
import { AesAlgorithmService } from '../../shared/service/aes-algorithm.service';
import { REPORTS_PRIVILEGES } from '../../core/constants/reports-privileges.constants';
import { SYSTEM_CONFIG_I18N } from '../system-configuration-new/system-configuration-new.constants';
import { SYSTEM_CONFIG_VIEW_CLASS, VIEW_STORAGE_PROVIDERS } from './system-config-view.constants';

/** Data the list passes when it opens the dialog: the clicked row. */
export interface SystemConfigViewData {
  element: { id: string };
}

@Component({
  selector: 'app-system-config-view',
  templateUrl: './system-config-view.component.html',
  styleUrl: './system-config-view.component.scss',
  encapsulation: ViewEncapsulation.None,
  standalone: false,
})
export class SystemConfigViewComponent implements OnInit {
  private readonly translate = inject(TranslateService);
  private readonly applications = inject(RouApplicationsService);
  private readonly destroyRef = inject(DestroyRef);

  readonly privileges = REPORTS_PRIVILEGES;
  readonly rootClass = SYSTEM_CONFIG_VIEW_CLASS;

  isLoading!: boolean;
  config = new SystemConfig();
  sftp = new FileStorageInfo();
  cloud = new FileStorageInfo();
  mount = new FileStorageInfo();
  providers = VIEW_STORAGE_PROVIDERS;
  selectedFileStorageProviders: StorageProvider[] = [];
  isStorageProvider!: boolean;
  isCloudStorageVerified!: boolean;
  isSFTPStorageVerified!: boolean;
  selectedMailProvider: string | null = null;
  isMailProvider!: boolean;
  constructor(@Inject(RPT_DIALOG_DATA) public dialogData: SystemConfigViewData,
    private dialogRef: RptDialogRef<SystemConfigViewComponent>,
    private postService: PostService, private router: Router,
    private toaster: ToastService,
    private cdr: ChangeDetectorRef,
    private aesService: AesAlgorithmService
  ) {
  }

  /** Translated text of a key below `reports.systemConfig`. */
  private t(key: string): string {
    return this.translate.instant(`${SYSTEM_CONFIG_I18N}.${key}`);
  }

  /** The friendly name of the configuration's application (its code when UAM has no such application). */
  get applicationName(): string {
    return this.applications.nameOf(this.config.productName);
  }

  ngOnInit(): void {
    // names only decorate the code: a failed lookup leaves the code as it is
    this.applications.load().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({ error: () => undefined });
    if (this.dialogData) {
      const modelkey = this.dialogData.element.id;
      this.getAesKey(modelkey);
    }
  }
  getAesKey(modelkey: string) {
    this.isLoading = true;
    this.postService.doPostPreToken(APIPath.PRETOKENIZE_AES, { id: '' }).subscribe((res: any) => {
      this.isLoading = false;
      if (res.success) {
        const { aesKey, key_index } = res.responseObject;
        // STORE AES CONTEXT
        this.aesService.setContext(aesKey, key_index);
        this.toaster.success(this.t('toasts.retrieve'), res?.message?.toString());
        if (modelkey) {
          this.view(modelkey);
        } else {
          this.cdr.detectChanges();
        }
      } else {
        this.toaster.error(this.t('toasts.apiOperationFailed'), res.message.toString());
      }
    }, err => {
      this.isLoading = false;
      this.toaster.error(this.t('toasts.apiOperationFailed'), err.errorMessage.toString());
    })
  }
  view(modelkey: string) {
    this.isLoading = true;
    const keyIndex = this.aesService.getKeyIndex();
    if (!keyIndex) {
      return;
    }
    this.postService.doPostInqWithEncryption(APIPath.SYSTEM_CONFIGURATION_INQ, modelkey, keyIndex)
      .subscribe((res: any) => {
      this.isLoading = false;
      if (res.success) {
        this.config = res.responseObject;
        this.sftp = this.config.fileStorageInfo.find(f => f.provider === 'SFTP')!;
        this.cloud = this.config.fileStorageInfo.find(f => f.provider === 'CLOUD')!;
        this.mount = this.config.fileStorageInfo.find(f => f.provider === 'MOUNT')!;
        this.config.fileStorageInfo.forEach((ele: FileStorageInfo) => {
          if (ele.provider) {
            const provider = this.providers.find(p => p.key === ele.provider);
            // a stored provider this dialog has no card for (for example MOUNT) is skipped instead of breaking the whole view
            if (provider) {
              this.toggleFileStorageProvider(provider);
              this.isSelected(ele.provider);
            }
          }
          this.selectMailProvider(this.config.mailProvider);
        })
        this.toaster.success(this.t('toasts.retrieve'), res.message.toString());
      } else {
        this.toaster.error(this.t('toasts.apiOperationFailed'), res.message.toString());
      }
    }, err => {
      this.isLoading = false;
      this.toaster.error(this.t('toasts.apiOperationFailed'), err.errorMessage.toString());
    })
  }
  toggleFileStorageProvider(provider: any) {
    this.isStorageProvider = false;
    const existing = this.selectedFileStorageProviders.find(p => p.key === provider.key);
    if (existing)
      this.selectedFileStorageProviders = this.selectedFileStorageProviders.filter(p => p.key !== provider.key);
    else
      this.selectedFileStorageProviders.push(provider);
    if (this.selectedFileStorageProviders.length === 0) {
      this.isStorageProvider = true;
    }
    if (provider.key === 'CLOUD') {
      this.isCloudStorageVerified = this.hasProvider(provider.key);
    }
    if (provider.key === 'SFTP') {
      this.isSFTPStorageVerified = this.hasProvider(provider.key);
    }
  }
  isSelected(key: string) {
    return this.selectedFileStorageProviders.some(p => p.key === key);
  }
  selectMailProvider(provider: string) {
    this.isMailProvider = false
    this.selectedMailProvider = provider;
    if (!this.selectedMailProvider) {
      this.isMailProvider = true;
    }
  }
  hasProvider(key: string): boolean {
    return this.selectedFileStorageProviders.some(
      (provider: StorageProvider) => provider.key === key
    );
  }
  cancel() {
    this.dialogRef.close();
  }
  edit() {
    this.dialogRef.close();
    this.router.navigate(['reports/system-config/' + this.config.id]);
  }
}
