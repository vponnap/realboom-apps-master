import { describe, expect, it } from 'vitest';

import {
  ConfirmFormValue, StepFormValue, confirmError, emptyBiodataForm, isEnded, stageLabelKey, stepError, stepNeeds, toBiodataForm, toBiodataRequest, toConfirmRequest, toStepRequest,
} from './franchise-matrimony.helpers';
import { FranchiseBiodata } from './franchise-matrimony.models';

const KEYS = { chooseStage: 'k.stage', answeredBy: 'k.by', reason: 'k.reason', meeting: 'k.meeting' };
const form = (patch: Partial<StepFormValue>): StepFormValue => ({
  stage: '', answeredBy: '', channel: '', reason: '', note: '', meetingAt: '', meetingVenue: '', weddingDate: '', ...patch,
});

describe('proposal step helpers', () => {
  it('asks for who answered at the stages where a customer or family answers', () => {
    for (const stage of ['A_LIKED', 'A_DECLINED', 'B_LIKED', 'B_DECLINED', 'FAMILIES_AGREED', 'FAMILIES_DECLINED'] as const) {
      expect(stepNeeds(stage).answeredBy, stage).toBe(true);
    }
    expect(stepNeeds('SHOWN_TO_B').answeredBy).toBe(false);
    expect(stepNeeds('MET').answeredBy).toBe(false);
  });

  it('asks for a reason only when a proposal ends without a marriage', () => {
    for (const stage of ['A_DECLINED', 'B_DECLINED', 'FAMILIES_DECLINED', 'WITHDRAWN'] as const) {
      expect(stepNeeds(stage).reason, stage).toBe(true);
    }
    expect(stepNeeds('A_LIKED').reason).toBe(false);
    expect(stepNeeds('MARRIAGE_FIXED').reason).toBe(false);
  });

  it('asks for a place and time for a meeting and a date for the wedding', () => {
    expect(stepNeeds('MEETING_SET').meeting).toBe(true);
    expect(stepNeeds('MARRIAGE_FIXED').weddingDate).toBe(true);
    expect(stepNeeds('')).toEqual({ answeredBy: false, reason: false, meeting: false, weddingDate: false });
  });

  it('knows which stages end a proposal', () => {
    expect(isEnded('CONFIRMED')).toBe(true);
    expect(isEnded('MARRIAGE_FIXED')).toBe(false);
    expect(isEnded('WITHDRAWN')).toBe(true);
    expect(isEnded('B_DECLINED')).toBe(true);
    expect(isEnded('MET')).toBe(false);
  });

  it('finds the translation key of a stage, or null for an unknown code', () => {
    expect(stageLabelKey('MET')).toBe('matrimonyOps.agent.franchise.stages.MET');
    expect(stageLabelKey('NEW_STAGE')).toBeNull();
    expect(stageLabelKey(null)).toBeNull();
  });

  it('names what is missing from the step form, in the order the fields appear', () => {
    expect(stepError(form({}), KEYS)).toBe('k.stage');
    expect(stepError(form({ stage: 'A_LIKED' }), KEYS)).toBe('k.by');
    expect(stepError(form({ stage: 'A_DECLINED', answeredBy: 'PARENT', reason: '  ' }), KEYS)).toBe('k.reason');
    expect(stepError(form({ stage: 'WITHDRAWN', reason: 'moved away' }), KEYS)).toBeNull();
    expect(stepError(form({ stage: 'MEETING_SET', meetingAt: '2026-12-01T10:00' }), KEYS)).toBe('k.meeting');
    expect(stepError(form({ stage: 'MEETING_SET', meetingAt: '2026-12-01T10:00', meetingVenue: 'Hotel' }), KEYS)).toBeNull();
    expect(stepError(form({ stage: 'SHOWN_TO_B' }), KEYS)).toBeNull();
  });

  it('sends only what the stage uses, with the meeting as an instant and blanks as null', () => {
    const meeting = toStepRequest(form({ stage: 'MEETING_SET', meetingAt: '2026-12-01T10:00', meetingVenue: ' Hotel ', reason: 'ignored', note: ' n ' }));

    expect(meeting.meetingAt).toBe(new Date('2026-12-01T10:00').toISOString());
    expect(meeting.meetingVenue).toBe('Hotel');
    expect(meeting.reason).toBeNull();
    expect(meeting.note).toBe('n');
    expect(meeting.weddingDate).toBeNull();

    const decline = toStepRequest(form({ stage: 'A_DECLINED', answeredBy: 'PARENT', channel: 'PHONE', reason: ' no match ', meetingVenue: 'ignored' }));
    expect(decline).toMatchObject({ stage: 'A_DECLINED', answeredBy: 'PARENT', channel: 'PHONE', reason: 'no match', meetingAt: null, meetingVenue: null });

    const fixed = toStepRequest(form({ stage: 'MARRIAGE_FIXED', weddingDate: '2027-02-14' }));
    expect(fixed.weddingDate).toBe('2027-02-14');
    expect(toStepRequest(form({ stage: 'MARRIAGE_FIXED' })).weddingDate).toBeNull();
  });
});

describe('marriage confirmation helpers', () => {
  const KEYS = { side: 'k.side', answeredBy: 'k.by', mode: 'k.mode', evidence: 'k.evidence' };
  const value = (patch: Partial<ConfirmFormValue>): ConfirmFormValue => ({ side: '', answeredBy: '', channel: '', mode: '', evidenceDocumentId: '', ...patch });

  it('names what is missing from the confirmation form, in the order the fields appear', () => {
    expect(confirmError(value({}), KEYS)).toBe('k.side');
    expect(confirmError(value({ side: 'A' }), KEYS)).toBe('k.by');
    expect(confirmError(value({ side: 'A', answeredBy: 'FAMILY' }), KEYS)).toBe('k.mode');
    expect(confirmError(value({ side: 'A', answeredBy: 'FAMILY', mode: 'SIGNED_FORM', evidenceDocumentId: '  ' }), KEYS)).toBe('k.evidence');
    expect(confirmError(value({ side: 'B', answeredBy: 'PARENT', mode: 'SIGNED_FORM', evidenceDocumentId: 'scan-1' }), KEYS)).toBeNull();
    expect(confirmError(value({ side: 'B', answeredBy: 'PARENT', mode: 'OTP' }), KEYS)).toBeNull();
  });

  it('sends blanks as null and trims the scanned form id', () => {
    expect(toConfirmRequest(value({ side: 'A', answeredBy: 'FAMILY', mode: 'SIGNED_FORM', evidenceDocumentId: ' scan-1 ', channel: 'IN_PERSON' })))
      .toEqual({ side: 'A', answeredBy: 'FAMILY', channel: 'IN_PERSON', mode: 'SIGNED_FORM', evidenceDocumentId: 'scan-1' });
    expect(toConfirmRequest(value({ side: 'B', answeredBy: 'CUSTOMER', mode: 'OTP' })))
      .toEqual({ side: 'B', answeredBy: 'CUSTOMER', channel: null, mode: 'OTP', evidenceDocumentId: null });
  });
});

describe('biodata helpers', () => {
  const biodata: FranchiseBiodata = {
    profileId: 'p1', franchiseId: 'fr-1', landAcres: 4.5, landDetails: 'land', propertyDetails: null, employer: 'Bank', jobSector: 'GOVERNMENT',
    jobLocation: null, fatherName: 'F', fatherOccupation: null, motherName: null, motherOccupation: null, siblings: null, nativePlace: 'Parkal',
    relatives: null, expectations: null, birthTime: '05:30', birthPlace: null, horoscopeDocumentId: null, consentGiven: true,
    consentAt: '2026-11-03T10:00:00Z', consentMode: 'OTP', consentEvidenceDocumentId: null, updatedAt: null,
  };

  it('shows missing values as empty text', () => {
    const value = toBiodataForm(biodata);

    expect(value.landAcres).toBe('4.5');
    expect(value.jobSector).toBe('GOVERNMENT');
    expect(value.propertyDetails).toBe('');
    expect(toBiodataForm({ ...biodata, landAcres: null, jobSector: null }).landAcres).toBe('');
    expect(toBiodataForm({ ...biodata, landAcres: null, jobSector: null }).jobSector).toBe('');
  });

  it('sends blanks as null, trims text and reads the acreage as a number', () => {
    const request = toBiodataRequest({ ...emptyBiodataForm(), landAcres: ' 2.25 ', employer: ' Bank ', jobSector: 'PRIVATE', siblings: '   ' });

    expect(request.landAcres).toBe(2.25);
    expect(request.employer).toBe('Bank');
    expect(request.jobSector).toBe('PRIVATE');
    expect(request.siblings).toBeNull();
    expect(request.fatherName).toBeNull();
  });

  it('treats an empty or non-numeric acreage as none', () => {
    expect(toBiodataRequest({ ...emptyBiodataForm(), landAcres: '' }).landAcres).toBeNull();
    expect(toBiodataRequest({ ...emptyBiodataForm(), landAcres: 'abc' }).landAcres).toBeNull();
    expect(toBiodataRequest(emptyBiodataForm()).jobSector).toBeNull();
  });
});
