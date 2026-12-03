import { PROPOSAL_STAGE_LABEL_KEYS } from './franchise-matrimony.constants';
import {
  AnswerChannel, AnsweredBy, ConsentMode, FranchiseBiodata, FranchiseBiodataRequest, JobSector, ProposalConfirmRequest, ProposalStage, ProposalStepRequest, Side,
} from './franchise-matrimony.models';

/** What the agent must give to move a proposal to a stage (the screen shows only the matching fields). */
export interface StepNeeds {
  /** Who gave the answer: the customer or a family member. */
  answeredBy: boolean;
  /** Why a proposal ends without a marriage. */
  reason: boolean;
  /** A time and place for a meeting. */
  meeting: boolean;
  /** The wedding date (optional). */
  weddingDate: boolean;
}

const ANSWER_STAGES: readonly ProposalStage[] = ['A_LIKED', 'A_DECLINED', 'B_LIKED', 'B_DECLINED', 'FAMILIES_AGREED', 'FAMILIES_DECLINED'];
const ENDING_STAGES: readonly ProposalStage[] = ['A_DECLINED', 'B_DECLINED', 'FAMILIES_DECLINED', 'WITHDRAWN'];

export function stepNeeds(stage: ProposalStage | ''): StepNeeds {
  return {
    answeredBy: stage !== '' && ANSWER_STAGES.includes(stage),
    reason: stage !== '' && ENDING_STAGES.includes(stage),
    meeting: stage === 'MEETING_SET',
    weddingDate: stage === 'MARRIAGE_FIXED',
  };
}

/** The translation key of a stage, or null when it has none (the raw code is shown then). */
export function stageLabelKey(stage: string | null | undefined): string | null {
  return stage ? (PROPOSAL_STAGE_LABEL_KEYS as Record<string, string>)[stage] ?? null : null;
}

/** True for a stage nothing follows: a decline, a withdrawal, or both families having confirmed the marriage. */
export function isEnded(stage: ProposalStage): boolean {
  return stage === 'CONFIRMED' || ENDING_STAGES.includes(stage);
}

/** The values of the confirm-the-marriage form. */
export interface ConfirmFormValue {
  side: Side | '';
  answeredBy: AnsweredBy | '';
  channel: AnswerChannel | '';
  mode: ConsentMode | '';
  evidenceDocumentId: string;
}

/** Translation key of what is missing from the confirmation form, or null when it can be sent. */
export function confirmError(value: ConfirmFormValue, keys: { side: string; answeredBy: string; mode: string; evidence: string }): string | null {
  if (!value.side) {
    return keys.side;
  }
  if (!value.answeredBy) {
    return keys.answeredBy;
  }
  if (!value.mode) {
    return keys.mode;
  }
  if (value.mode === 'SIGNED_FORM' && !value.evidenceDocumentId.trim()) {
    return keys.evidence;
  }
  return null;
}

export function toConfirmRequest(value: ConfirmFormValue): ProposalConfirmRequest {
  return {
    side: value.side as Side,
    answeredBy: value.answeredBy as AnsweredBy,
    channel: value.channel || null,
    mode: value.mode as ConsentMode,
    evidenceDocumentId: value.evidenceDocumentId.trim() || null,
  };
}

/** The values of the record-a-step form. */
export interface StepFormValue {
  stage: ProposalStage | '';
  answeredBy: AnsweredBy | '';
  channel: AnswerChannel | '';
  reason: string;
  note: string;
  /** A `datetime-local` value (local time, no zone). */
  meetingAt: string;
  meetingVenue: string;
  weddingDate: string;
}

/** Translation key of what is missing from the step form, or null when it can be sent. */
export function stepError(value: StepFormValue, keys: { chooseStage: string; answeredBy: string; reason: string; meeting: string }): string | null {
  if (!value.stage) {
    return keys.chooseStage;
  }
  const needs = stepNeeds(value.stage);
  if (needs.answeredBy && !value.answeredBy) {
    return keys.answeredBy;
  }
  if (needs.reason && !value.reason.trim()) {
    return keys.reason;
  }
  if (needs.meeting && (!value.meetingAt || !value.meetingVenue.trim())) {
    return keys.meeting;
  }
  return null;
}

/** The request for the step form: only what the stage uses is sent, an instant for the meeting, blanks as null. */
export function toStepRequest(value: StepFormValue): ProposalStepRequest {
  const stage = value.stage as ProposalStage;
  const needs = stepNeeds(stage);
  return {
    stage,
    answeredBy: value.answeredBy || null,
    channel: value.channel || null,
    reason: needs.reason ? value.reason.trim() : null,
    note: value.note.trim() || null,
    meetingAt: needs.meeting ? new Date(value.meetingAt).toISOString() : null,
    meetingVenue: needs.meeting ? value.meetingVenue.trim() : null,
    weddingDate: needs.weddingDate && value.weddingDate ? value.weddingDate : null,
  };
}

/** The values of the biodata form: text fields as strings (empty when unset), the acreage as text for the input. */
export interface BiodataFormValue {
  landAcres: string;
  landDetails: string;
  propertyDetails: string;
  employer: string;
  jobSector: JobSector | '';
  jobLocation: string;
  fatherName: string;
  fatherOccupation: string;
  motherName: string;
  motherOccupation: string;
  siblings: string;
  nativePlace: string;
  relatives: string;
  expectations: string;
  birthTime: string;
  birthPlace: string;
  horoscopeDocumentId: string;
}

export function emptyBiodataForm(): BiodataFormValue {
  return {
    landAcres: '', landDetails: '', propertyDetails: '', employer: '', jobSector: '', jobLocation: '', fatherName: '', fatherOccupation: '',
    motherName: '', motherOccupation: '', siblings: '', nativePlace: '', relatives: '', expectations: '', birthTime: '', birthPlace: '',
    horoscopeDocumentId: '',
  };
}

export function toBiodataForm(biodata: FranchiseBiodata): BiodataFormValue {
  const text = (value: string | null) => value ?? '';
  return {
    landAcres: biodata.landAcres === null || biodata.landAcres === undefined ? '' : String(biodata.landAcres),
    landDetails: text(biodata.landDetails), propertyDetails: text(biodata.propertyDetails), employer: text(biodata.employer),
    jobSector: biodata.jobSector ?? '', jobLocation: text(biodata.jobLocation), fatherName: text(biodata.fatherName),
    fatherOccupation: text(biodata.fatherOccupation), motherName: text(biodata.motherName), motherOccupation: text(biodata.motherOccupation),
    siblings: text(biodata.siblings), nativePlace: text(biodata.nativePlace), relatives: text(biodata.relatives),
    expectations: text(biodata.expectations), birthTime: text(biodata.birthTime), birthPlace: text(biodata.birthPlace),
    horoscopeDocumentId: text(biodata.horoscopeDocumentId),
  };
}

/** The request for the biodata form: blanks become null (the server clears a field left out). */
export function toBiodataRequest(value: BiodataFormValue): FranchiseBiodataRequest {
  const text = (v: string) => v.trim() || null;
  const acres = value.landAcres.trim();
  return {
    landAcres: acres === '' || Number.isNaN(Number(acres)) ? null : Number(acres),
    landDetails: text(value.landDetails), propertyDetails: text(value.propertyDetails), employer: text(value.employer),
    jobSector: value.jobSector || null, jobLocation: text(value.jobLocation), fatherName: text(value.fatherName),
    fatherOccupation: text(value.fatherOccupation), motherName: text(value.motherName), motherOccupation: text(value.motherOccupation),
    siblings: text(value.siblings), nativePlace: text(value.nativePlace), relatives: text(value.relatives),
    expectations: text(value.expectations), birthTime: text(value.birthTime), birthPlace: text(value.birthPlace),
    horoscopeDocumentId: text(value.horoscopeDocumentId),
  };
}
