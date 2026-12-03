import { CommonModule } from '@angular/common';
import { NO_ERRORS_SCHEMA } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { FormsModule } from '@angular/forms';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { PrivilegeStub, partial } from '../../../testing/component-test.helpers';
import { ApiErrorService } from '../../shared/services/api-error.service';
import { NotificationService } from '../../shared/services/notification-service';
import { DriverReviewDecisionService } from '../driver-review-decision.service';
import { Driver, DriverDetail, ReviewSubmission } from '../drivers.models';
import { DriverReviewDialog } from './driver-review-dialog';

const REVIEW_PRIVILEGES = ['ONBOARDING_ADMIN_REVIEW_APPROVE', 'ONBOARDING_ADMIN_REVIEW_REJECT', 'RIDER_ONBOARDING_ADMIN_ACCESS'];
const DRIVER_PRIVILEGES = ['ADMIN_DRIVER_APPROVE', 'ADMIN_DRIVER_REJECT'];

const applicant = partial<Driver>({
  fullName: 'Ravi', status: 'UNDER_REVIEW', reviewOnly: true,
  review: { stepName: 'Verify documents', reference: 'DRV-2026-000009', submissionId: 'sub-9' },
});
const account = partial<Driver>({ id: 'd1', fullName: 'Asha', status: 'DOCS_UPLOADED', review: { stepName: '', reference: '', submissionId: '' } });

const submission: ReviewSubmission = {
  id: 'sub-9', status: 'UNDER_REVIEW', createdAt: '2026-11-01T10:00:00Z',
  answers: Object.fromEntries(Array.from({ length: 10 }, (_, i) => [`field${i}Name`, `value ${i}`])),
  documents: [
    { fieldKey: 'licence', label: 'Driving licence', fileName: 'dl.pdf', contentType: 'application/pdf', sizeBytes: 2048, stored: true },
    { fieldKey: 'old', label: 'Old upload', fileName: null, contentType: null, sizeBytes: null, stored: false },
  ],
};

describe('DriverReviewDialog', () => {
  const decisions = {
    submission: vi.fn(), document: vi.fn(), driver: vi.fn(), decideReview: vi.fn(), decideDriver: vi.fn(),
  };
  const ref = { close: vi.fn() };
  const notify = { success: vi.fn(), error: vi.fn() };
  const errors = { messageFor: vi.fn((err: { message?: string }, key: string) => err?.message || key) };
  let access: PrivilegeStub;

  beforeEach(() => {
    vi.clearAllMocks();
    decisions.submission.mockReturnValue(of(submission));
    decisions.driver.mockReturnValue(of(partial<DriverDetail>({ driver: account, documents: { licence: { url: 'https://dms/x', status: 'uploaded' } } })));
    decisions.decideReview.mockReturnValue(of(undefined));
    decisions.decideDriver.mockReturnValue(of({}));
  });

  function create(driver: Driver, privileges: string[] = [...REVIEW_PRIVILEGES, ...DRIVER_PRIVILEGES]) {
    access = new PrivilegeStub(privileges);
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({
      declarations: [DriverReviewDialog],
      imports: [CommonModule, FormsModule, TranslateModule.forRoot()],
      schemas: [NO_ERRORS_SCHEMA],
      providers: [
        { provide: MAT_DIALOG_DATA, useValue: { driver } },
        { provide: MatDialogRef, useValue: ref },
        { provide: DriverReviewDecisionService, useValue: decisions },
        { provide: RouPrivilegeAccessService, useValue: access },
        { provide: ApiErrorService, useValue: errors },
        { provide: NotificationService, useValue: notify },
      ],
    });
    const fixture = TestBed.createComponent(DriverReviewDialog);
    fixture.detectChanges();
    return { fixture, dialog: fixture.componentInstance, el: fixture.nativeElement as HTMLElement };
  }

  it('shows an open review: the applicant\'s answers (eight first), the documents and every decision', () => {
    const { dialog, el, fixture } = create(applicant);

    expect(decisions.submission).toHaveBeenCalledWith('sub-9');
    expect(decisions.driver).not.toHaveBeenCalled();
    expect(dialog.state).toBe('ready');
    expect(dialog.visibleAnswers).toHaveLength(8);
    expect(dialog.visibleAnswers[0]).toEqual({ field: 'Field0 name', value: 'value 0' });
    expect(dialog.hiddenAnswerCount).toBe(2);
    dialog.toggleAllAnswers();
    expect(dialog.visibleAnswers).toHaveLength(10);
    dialog.toggleAllAnswers();
    expect(dialog.visibleAnswers).toHaveLength(8);
    dialog.toggleAllAnswers();
    fixture.detectChanges();
    expect(el.querySelectorAll('[data-testid="review-documents"] li')).toHaveLength(2);
    expect(dialog.allowed).toEqual(['APPROVED', 'RETURNED', 'REJECTED']);
    expect(el.querySelector('[data-testid="decision-RETURNED"]')).not.toBeNull();
    expect(dialog.canOpenPage).toBe(false);
    expect(el.querySelector('[data-testid="review-open-page"]')).toBeNull();
  });

  it('approves an open review without a note and closes as decided', () => {
    const { dialog } = create(applicant);

    expect(dialog.canSubmit).toBe(false);
    dialog.choose('APPROVED');
    expect(dialog.canSubmit).toBe(true);
    dialog.submit();

    expect(decisions.decideReview).toHaveBeenCalledWith('sub-9', 'APPROVED', '');
    expect(notify.success).toHaveBeenCalledWith('adminDrivers.reviewDialog.toast.APPROVED');
    expect(ref.close).toHaveBeenCalledWith('decided');
  });

  it('needs a note to reject or return, and sends it', () => {
    const { dialog } = create(applicant);

    dialog.choose('RETURNED');
    expect(dialog.noteRequired).toBe(true);
    dialog.submit();
    expect(decisions.decideReview).not.toHaveBeenCalled();

    dialog.note = '  ';
    expect(dialog.canSubmit).toBe(false);
    dialog.note = 'Upload the back of the licence';
    dialog.submit();
    expect(decisions.decideReview).toHaveBeenCalledWith('sub-9', 'RETURNED', 'Upload the back of the licence');
  });

  it('keeps the dialog open with the service\'s reason and the note when a decision is refused', () => {
    decisions.decideReview.mockReturnValue(throwError(() => ({ message: 'No open review task found' })));
    const { dialog, el, fixture } = create(applicant);
    dialog.choose('REJECTED');
    dialog.note = 'Fake documents';

    dialog.submit();
    fixture.detectChanges();

    expect(dialog.saveError).toBe('No open review task found');
    expect(el.querySelector('[data-testid="review-save-error"]')?.textContent).toContain('No open review task found');
    expect(ref.close).not.toHaveBeenCalled();
    expect(dialog.note).toBe('Fake documents');
    expect(dialog.saving).toBe(false);
    dialog.choose('APPROVED');
    expect(dialog.saveError).toBe('');
  });

  it('offers only the decisions the reviewer holds, and none (read only) without them', () => {
    expect(create(applicant, ['ONBOARDING_ADMIN_REVIEW_APPROVE']).dialog.allowed).toEqual(['APPROVED']);

    const { dialog, el } = create(applicant, ['ADMIN_DRIVER_APPROVE']);
    expect(dialog.allowed).toEqual([]);
    expect(el.querySelector('[data-testid="review-read-only"]')).not.toBeNull();
    expect(el.querySelector('[data-testid="review-submit"]')).toBeNull();
    dialog.decision = 'APPROVED';
    dialog.submit();
    expect(decisions.decideReview).not.toHaveBeenCalled();
  });

  it('shows a driver account with no open review and decides it with the driver\'s approve / reject, never return', () => {
    const { dialog, el } = create(account);

    expect(decisions.driver).toHaveBeenCalledWith('d1');
    expect(decisions.submission).not.toHaveBeenCalled();
    expect(el.querySelector('[data-testid="review-profile"]')).not.toBeNull();
    expect(dialog.accountDocuments).toHaveLength(1);
    expect(dialog.documentLink(dialog.accountDocuments[0][1])).toBe('https://dms/x');
    expect(dialog.allowed).toEqual(['APPROVED', 'REJECTED']);

    dialog.choose('REJECTED');
    dialog.note = 'Blurred licence';
    dialog.submit();
    expect(decisions.decideDriver).toHaveBeenCalledWith('d1', 'REJECTED', 'Blurred licence');
    expect(ref.close).toHaveBeenCalledWith('decided');
  });

  it('shows the load failure with a retry', () => {
    decisions.submission.mockReturnValue(throwError(() => new Error('down')));
    const { dialog, el, fixture } = create(applicant);

    expect(dialog.state).toBe('error');
    expect(el.querySelector('[data-testid="review-load-error"]')).not.toBeNull();
    decisions.submission.mockReturnValue(of(submission));
    dialog.load();
    fixture.detectChanges();
    expect(dialog.state).toBe('ready');
  });

  it('fails to load a row that has neither a review nor a driver id', () => {
    const { dialog } = create(partial<Driver>({ status: 'UNDER_REVIEW' }));
    expect(dialog.state).toBe('error');
  });

  it('opens a stored document in a new tab and says so when it cannot', () => {
    const tab = { location: { href: '' }, close: vi.fn() };
    const open = vi.spyOn(window, 'open').mockReturnValue(tab as unknown as Window);
    const createUrl = vi.spyOn(URL, 'createObjectURL').mockReturnValue('blob:doc');
    decisions.document.mockReturnValue(of(new Blob(['pdf'])));
    const { dialog } = create(applicant);

    dialog.openDocument(submission.documents![0]);
    expect(decisions.document).toHaveBeenCalledWith('sub-9', 'licence');
    expect(tab.location.href).toBe('blob:doc');
    expect(dialog.openingDocument).toBeNull();

    decisions.document.mockReturnValue(throwError(() => new Error('gone')));
    dialog.openDocument(submission.documents![0]);
    expect(dialog.documentFailed).toBe(true);
    expect(tab.close).toHaveBeenCalled();
    open.mockRestore();
    createUrl.mockRestore();
  });

  it('asks for the driver page of an account, and closes without a result, but not while saving', () => {
    const { dialog } = create(account);
    dialog.saving = true;
    dialog.close();
    dialog.openPage();
    expect(ref.close).not.toHaveBeenCalled();

    dialog.saving = false;
    dialog.openPage();
    expect(ref.close).toHaveBeenLastCalledWith('openPage');
    dialog.close();
    expect(ref.close).toHaveBeenLastCalledWith();
  });
});
