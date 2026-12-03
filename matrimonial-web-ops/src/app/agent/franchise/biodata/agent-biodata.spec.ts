import { HttpErrorResponse } from '@angular/common/http';
import { TestBed } from '@angular/core/testing';
import { FormsModule, ReactiveFormsModule } from '@angular/forms';
import { TranslateModule } from '@ngx-translate/core';
import { RouPrivilegeAccessService, RouSharedLibModule } from 'rou-shared-lib';
import { of, throwError } from 'rxjs';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ToastService } from '../../../shared/services/toast-service';
import { FranchiseBiodata } from '../franchise-matrimony.models';
import { FranchiseMatrimonyService } from '../franchise-matrimony.service';
import { AgentBiodata } from './agent-biodata';

const biodata = (patch: Partial<FranchiseBiodata> = {}): FranchiseBiodata => ({
  profileId: 'pa', franchiseId: 'fr-1', landAcres: 4.5, landDetails: 'wet land', propertyDetails: null, employer: 'Bank', jobSector: 'GOVERNMENT',
  jobLocation: null, fatherName: 'Ramesh', fatherOccupation: null, motherName: null, motherOccupation: null, siblings: null, nativePlace: null,
  relatives: null, expectations: null, birthTime: null, birthPlace: null, horoscopeDocumentId: null, consentGiven: false, consentAt: null,
  consentMode: null, consentEvidenceDocumentId: null, updatedAt: null, ...patch,
});
const page = <T>(content: T[]) => ({ content, totalElements: content.length, totalPages: 1, number: 0, size: 200, first: true, last: true, numberOfElements: content.length, empty: !content.length });

describe('AgentBiodata', () => {
  const service = { customers: vi.fn(), biodata: vi.fn(), saveBiodata: vi.fn(), recordConsent: vi.fn() };
  const toast = { success: vi.fn(), error: vi.fn() };

  function create(): AgentBiodata {
    TestBed.configureTestingModule({
      declarations: [AgentBiodata],
      imports: [FormsModule, ReactiveFormsModule, TranslateModule.forRoot(), RouSharedLibModule.forRoot({ gatewayUrl: '', adminApiUrl: '', currentUserId: () => null })],
      providers: [
        { provide: FranchiseMatrimonyService, useValue: service },
        { provide: ToastService, useValue: toast },
        { provide: RouPrivilegeAccessService, useValue: { can: () => true, changes$: of() } },
      ],
    });
    const fixture = TestBed.createComponent(AgentBiodata);
    fixture.detectChanges();
    return fixture.componentInstance;
  }

  beforeEach(() => {
    vi.clearAllMocks();
    TestBed.resetTestingModule();
    service.customers.mockReturnValue(of(page([
      { referredUserId: 'u1', profileId: 'pa', fullName: 'Anil', email: null },
      { referredUserId: 'u2', profileId: null, fullName: 'No profile', email: null },
    ])));
    service.biodata.mockReturnValue(of(biodata()));
  });

  it('offers only customers that have a profile', () => {
    const component = create();

    expect(component.customers.map((c) => c.profileId)).toEqual(['pa']);
    expect(component.customerLabel(component.customers[0])).toBe('Anil');
  });

  it('keeps an empty list when the customers cannot be read', () => {
    service.customers.mockReturnValue(throwError(() => new Error('down')));

    expect(create().customers).toEqual([]);
  });

  it('fills the form with the chosen customer\'s biodata', () => {
    const component = create();
    component.profileId = 'pa';

    component.selectCustomer();

    expect(service.biodata).toHaveBeenCalledWith('pa');
    expect(component.form.controls.landAcres.value).toBe('4.5');
    expect(component.form.controls.employer.value).toBe('Bank');
    expect(component.form.controls.propertyDetails.value).toBe('');
    expect(component.biodata?.consentGiven).toBe(false);
  });

  it('clears everything when no customer is chosen', () => {
    const component = create();
    component.profileId = 'pa';
    component.selectCustomer();

    component.profileId = '';
    component.selectCustomer();

    expect(component.biodata).toBeNull();
    expect(component.form.controls.employer.value).toBe('');
  });

  it('reports a failure to read the biodata', () => {
    service.biodata.mockReturnValue(throwError(() => new Error('down')));
    const component = create();
    component.profileId = 'pa';

    component.selectCustomer();

    expect(component.loading).toBe(false);
    expect(toast.error).toHaveBeenCalledWith('matrimonyOps.agent.franchise.biodata.errors.loadFailed');
  });

  it('saves the form with blanks as null', () => {
    service.saveBiodata.mockReturnValue(of(biodata({ landAcres: 6 })));
    const component = create();
    component.profileId = 'pa';
    component.selectCustomer();
    component.form.patchValue({ landAcres: '6', employer: ' ', siblings: ' two ' });

    component.save();

    expect(service.saveBiodata).toHaveBeenCalledWith('pa', expect.objectContaining({ landAcres: 6, employer: null, siblings: 'two' }));
    expect(toast.success).toHaveBeenCalledWith('matrimonyOps.agent.franchise.biodata.toast.saved');
    expect(component.saving).toBe(false);
  });

  it('will not save or record consent before a customer is chosen', () => {
    const component = create();

    component.save();
    component.recordConsent();

    expect(service.saveBiodata).not.toHaveBeenCalled();
    expect(service.recordConsent).not.toHaveBeenCalled();
    expect(toast.error).toHaveBeenCalledTimes(2);
    expect(toast.error).toHaveBeenCalledWith('matrimonyOps.agent.franchise.biodata.errors.chooseCustomer');
  });

  it('shows the server\'s reason when saving fails, or a general message', () => {
    const component = create();
    component.profileId = 'pa';
    service.saveBiodata.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ error: { message: 'Only a franchise customer has biodata' }, status: 400 })));
    component.save();
    service.saveBiodata.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 500 })));
    component.save();

    expect(toast.error).toHaveBeenNthCalledWith(1, 'Only a franchise customer has biodata');
    expect(toast.error).toHaveBeenNthCalledWith(2, 'matrimonyOps.agent.franchise.biodata.errors.saveFailed');
  });

  it('needs a mode, and the scanned form for a signed form, before consent is recorded', () => {
    const component = create();
    component.profileId = 'pa';

    component.recordConsent();
    component.consentForm.patchValue({ mode: 'SIGNED_FORM', evidenceDocumentId: '  ' });
    component.recordConsent();

    expect(service.recordConsent).not.toHaveBeenCalled();
    expect(toast.error).toHaveBeenNthCalledWith(1, 'matrimonyOps.agent.franchise.biodata.errors.chooseConsentMode');
    expect(toast.error).toHaveBeenNthCalledWith(2, 'matrimonyOps.agent.franchise.biodata.errors.evidence');
  });

  it('records consent and shows that it is given', () => {
    service.recordConsent.mockReturnValue(of(biodata({ consentGiven: true, consentMode: 'OTP', consentAt: '2026-11-03T10:00:00Z' })));
    const component = create();
    component.profileId = 'pa';
    component.consentForm.patchValue({ mode: 'OTP' });

    component.recordConsent();

    expect(service.recordConsent).toHaveBeenCalledWith('pa', { mode: 'OTP', evidenceDocumentId: null });
    expect(component.biodata?.consentGiven).toBe(true);
    expect(toast.success).toHaveBeenCalledWith('matrimonyOps.agent.franchise.biodata.toast.consentRecorded');
    expect(component.recording).toBe(false);
  });

  it('sends the scanned form id with a signed-form consent, and reports a failure', () => {
    const component = create();
    component.profileId = 'pa';
    component.consentForm.patchValue({ mode: 'SIGNED_FORM', evidenceDocumentId: ' scan-1 ' });
    service.recordConsent.mockReturnValueOnce(throwError(() => new HttpErrorResponse({ status: 500 })));

    component.recordConsent();

    expect(service.recordConsent).toHaveBeenCalledWith('pa', { mode: 'SIGNED_FORM', evidenceDocumentId: 'scan-1' });
    expect(toast.error).toHaveBeenCalledWith('matrimonyOps.agent.franchise.biodata.errors.consentFailed');
    expect(component.recording).toBe(false);
  });
});
