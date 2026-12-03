import { ChangeDetectorRef, Component, OnInit, inject } from '@angular/core';
import { ActivatedRoute } from '@angular/router';
import { RECORD_TYPE_ONBOARDED_USER } from '../../workspace/workspace.constants';
import { TranslateService } from '@ngx-translate/core';
import { OnboardingAdminService } from '../../shared/services/onboarding-admin-service';
import { NotificationService } from '../../shared/services/notification-service';
import { AppDialogService } from '../../shared/services/app-dialog-service';
import { MatDialog } from '@angular/material/dialog';
import { DocumentPreviewData, DocumentPreviewDialog } from '../document-preview-dialog/document-preview-dialog';
import { RouCommonTableColumn, RouTimezoneService } from 'rou-shared-lib';
import { EMPTY_VALUE } from '../onboarded-users.constants';
import { OnboardingDocumentRef, OnboardingSubmission } from '../onboarded-users.models';
import { answerText, displayValue, formatBytes, formatDateTime } from '../onboarded-users.utils';

interface AnswerRow {
  field: string;
  value: string;
}

/** Full view of one onboarding submission -- its own screen, reached from the list's eye icon. */
@Component({
  selector: 'app-onboarded-user-detail',
  standalone: false,
  templateUrl: './onboarded-user-detail.html',
  styleUrl: './onboarded-user-detail.scss',
})
export class OnboardedUserDetail implements OnInit {
  private readonly rouTimezone = inject(RouTimezoneService);
  submissionId = '';
  /** Type under which the team's notes on this record are filed. */
  readonly recordType = RECORD_TYPE_ONBOARDED_USER;
  submission: OnboardingSubmission | null = null;
  isLoading = false;

  answerRows: AnswerRow[] = [];
  answerColumns: RouCommonTableColumn<AnswerRow>[] = [];
  documentColumns: RouCommonTableColumn<OnboardingDocumentRef>[] = [];
  isRetrying = false;

  constructor(
    private route: ActivatedRoute,
    private onboarding: OnboardingAdminService,
    private notify: NotificationService,
    private dialogs: AppDialogService,
    private matDialog: MatDialog,
    private translate: TranslateService,
    private cdr: ChangeDetectorRef,
  ) {}

  ngOnInit(): void {
    const t = (key: string) => this.translate.instant(key);
    this.answerColumns = [
      { key: 'field', label: t('onboardingSubmissions.fields.field') },
      { key: 'value', label: t('onboardingSubmissions.fields.value') },
    ];
    this.documentColumns = [
      { key: 'label', label: t('onboardingSubmissions.documents.field') },
      {
        key: 'fileName',
        label: t('onboardingSubmissions.documents.file'),
        render: (row: OnboardingDocumentRef) => row.fileName || (row.documentId ? row.documentId : t('onboardingSubmissions.documents.notUploaded')),
      },
      {
        key: 'contentType',
        label: t('onboardingSubmissions.documents.type'),
        render: (row: OnboardingDocumentRef) => (row.stored === false ? t('onboardingSubmissions.documents.placeholderOnly') : row.contentType || EMPTY_VALUE),
      },
      { key: 'sizeBytes', label: t('onboardingSubmissions.documents.size'), render: (row: OnboardingDocumentRef) => formatBytes(row.sizeBytes) },
    ];
    this.submissionId = this.route.snapshot.paramMap.get('id') ?? '';
    this.load();
  }

  get displayName(): string {
    return this.submission ? answerText(this.submission, 'fullName') : EMPTY_VALUE;
  }

  get subtitle(): string {
    if (!this.submission) return '';
    const status = this.translate.instant('onboardingSubmissions.statuses.' + this.submission.status);
    const contact = [answerText(this.submission, 'mobile'), answerText(this.submission, 'email')]
      .filter((v) => v !== EMPTY_VALUE)
      .join(' · ');
    return [contact, status].filter(Boolean).join(' · ');
  }

  date(iso: string | null | undefined): string {
    return formatDateTime(iso, this.rouTimezone.effectiveTimezone());
  }

  get canRetryProvisioning(): boolean {
    return this.submission?.status === 'APPROVED' || this.submission?.status === 'ACCOUNT_CREATION_FAILED';
  }

  get documents(): OnboardingDocumentRef[] {
    return this.submission?.documents ?? [];
  }

  /** Shows the stored file (fetched from Rider_DMS through the onboarding service) in a modal. */
  openDocument(doc: OnboardingDocumentRef): void {
    const data: DocumentPreviewData = {
      title: doc.label,
      fileName: doc.fileName,
      blob$: this.onboarding.downloadDocument(this.submissionId, doc.fieldKey),
    };
    this.matDialog.open(DocumentPreviewDialog, {
      width: 'min(920px, 94vw)',
      maxWidth: '94vw',
      autoFocus: false,
      restoreFocus: true,
      panelClass: 'app-dialog-panel',
      data,
    });
  }

  retryProvisioning(): void {
    if (this.isRetrying || !this.submission) return;
    this.dialogs
      .confirm({
        title: this.translate.instant('onboardingSubmissions.retry.title'),
        message: this.translate.instant('onboardingSubmissions.retry.message', { name: this.displayName }),
        icon: 'bi-arrow-repeat',
        confirmText: this.translate.instant('onboardingSubmissions.retry.confirm'),
      })
      .subscribe((confirmed) => {
        if (!confirmed) return;
        this.isRetrying = true;
        this.onboarding.retryProvisioning(this.submissionId).subscribe({
          next: (updated) => {
            this.isRetrying = false;
            if (updated.status === 'APPROVED') {
              this.notify.success(this.translate.instant('onboardingSubmissions.retry.success'));
            } else {
              this.notify.error(updated.rejectionReason || this.translate.instant('onboardingSubmissions.retry.failed'));
            }
            this.load();
          },
          error: () => {
            this.isRetrying = false;
            this.notify.error(this.translate.instant('onboardingSubmissions.retry.failed'));
            this.cdr.detectChanges();
          },
        });
      });
  }

  private load(): void {
    this.isLoading = true;
    this.onboarding.get(this.submissionId).subscribe({
      next: (submission) => {
        this.submission = submission;
        this.answerRows = Object.entries(submission.answers ?? {}).map(([field, value]) => ({
          field,
          value: displayValue(value),
        }));
        this.isLoading = false;
        this.cdr.detectChanges();
      },
      error: () => {
        this.isLoading = false;
        this.notify.error(this.translate.instant('onboardingSubmissions.detailLoadFailed'));
        this.cdr.detectChanges();
      },
    });
  }
}
