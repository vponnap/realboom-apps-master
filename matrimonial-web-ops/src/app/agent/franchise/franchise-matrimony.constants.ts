import { AnswerChannel, AnsweredBy, ConsentMode, JobSector, ProposalStage } from './franchise-matrimony.models';

const NS = 'matrimonyOps.agent.franchise';

/** Privileges (exact names in privilege.json) behind the actions of the franchise matrimony screens. */
export const FRANCHISE_MATRIMONY_PRIVILEGES = {
  readBiodata: 'MATRIMONY_FRANCHISE_BIODATA_READ',
  updateBiodata: 'MATRIMONY_FRANCHISE_BIODATA_UPDATE',
  recordConsent: 'MATRIMONY_FRANCHISE_CONSENT_CREATE',
  createProposal: 'MATRIMONY_FRANCHISE_PROPOSAL_CREATE',
  listProposals: 'MATRIMONY_FRANCHISE_PROPOSAL_LIST',
  readProposal: 'MATRIMONY_FRANCHISE_PROPOSAL_READ',
  recordStep: 'MATRIMONY_FRANCHISE_PROPOSAL_STEP_CREATE',
  confirmMarriage: 'MATRIMONY_FRANCHISE_PROPOSAL_CONFIRMATION_CREATE',
  createSuccessStory: 'MATRIMONY_FRANCHISE_PROPOSAL_SUCCESS_STORY_CREATE',
  lookupCustomers: 'MATRIMONY_FRANCHISE_CUSTOMER_LOOKUP_LIST',
} as const;

/** Rows per page of the proposal list, and how many of the agent's customers the pickers offer. */
export const PROPOSALS_PAGE_SIZE = 20;
export const CUSTOMER_PICKER_SIZE = 200;

/** Customer lookup across franchises: shortest search text, wait after typing, and results offered. */
export const LOOKUP_MIN_CHARS = 2;
export const LOOKUP_DEBOUNCE_MS = 300;
export const LOOKUP_PAGE_SIZE = 10;

/** Translation keys of the stages; a code with no key is shown as it is. */
export const PROPOSAL_STAGE_LABEL_KEYS: Readonly<Record<ProposalStage, string>> = {
  REQUESTED: `${NS}.stages.REQUESTED`,
  SHARED: `${NS}.stages.SHARED`,
  A_LIKED: `${NS}.stages.A_LIKED`,
  SHOWN_TO_B: `${NS}.stages.SHOWN_TO_B`,
  B_LIKED: `${NS}.stages.B_LIKED`,
  MEETING_SET: `${NS}.stages.MEETING_SET`,
  MET: `${NS}.stages.MET`,
  FAMILY_TALKS: `${NS}.stages.FAMILY_TALKS`,
  FAMILIES_AGREED: `${NS}.stages.FAMILIES_AGREED`,
  MARRIAGE_FIXED: `${NS}.stages.MARRIAGE_FIXED`,
  CONFIRMED: `${NS}.stages.CONFIRMED`,
  A_DECLINED: `${NS}.stages.A_DECLINED`,
  B_DECLINED: `${NS}.stages.B_DECLINED`,
  FAMILIES_DECLINED: `${NS}.stages.FAMILIES_DECLINED`,
  WITHDRAWN: `${NS}.stages.WITHDRAWN`,
};

/** The stages the list can be filtered by, in the order a proposal moves through them. */
export const PROPOSAL_STAGE_ORDER: readonly ProposalStage[] = [
  'REQUESTED', 'SHARED', 'A_LIKED', 'SHOWN_TO_B', 'B_LIKED', 'MEETING_SET', 'MET', 'FAMILY_TALKS', 'FAMILIES_AGREED', 'MARRIAGE_FIXED', 'CONFIRMED',
  'A_DECLINED', 'B_DECLINED', 'FAMILIES_DECLINED', 'WITHDRAWN',
];

export const ANSWERED_BY_OPTIONS: readonly { value: AnsweredBy; labelKey: string }[] = [
  { value: 'CUSTOMER', labelKey: `${NS}.answeredBy.CUSTOMER` },
  { value: 'PARENT', labelKey: `${NS}.answeredBy.PARENT` },
  { value: 'FAMILY', labelKey: `${NS}.answeredBy.FAMILY` },
];

export const ANSWER_CHANNEL_OPTIONS: readonly { value: AnswerChannel; labelKey: string }[] = [
  { value: 'IN_PERSON', labelKey: `${NS}.channel.IN_PERSON` },
  { value: 'PHONE', labelKey: `${NS}.channel.PHONE` },
  { value: 'OTHER', labelKey: `${NS}.channel.OTHER` },
];

export const CONSENT_MODE_OPTIONS: readonly { value: ConsentMode; labelKey: string }[] = [
  { value: 'SIGNED_FORM', labelKey: `${NS}.consentMode.SIGNED_FORM` },
  { value: 'OTP', labelKey: `${NS}.consentMode.OTP` },
  { value: 'VERBAL_RECORDED', labelKey: `${NS}.consentMode.VERBAL_RECORDED` },
];

export const JOB_SECTOR_OPTIONS: readonly { value: JobSector; labelKey: string }[] = [
  { value: 'GOVERNMENT', labelKey: `${NS}.jobSector.GOVERNMENT` },
  { value: 'PRIVATE', labelKey: `${NS}.jobSector.PRIVATE` },
  { value: 'BUSINESS', labelKey: `${NS}.jobSector.BUSINESS` },
  { value: 'AGRICULTURE', labelKey: `${NS}.jobSector.AGRICULTURE` },
  { value: 'SELF_EMPLOYED', labelKey: `${NS}.jobSector.SELF_EMPLOYED` },
  { value: 'OTHER', labelKey: `${NS}.jobSector.OTHER` },
];

/** Translation keys of the commission statuses; a code with no key is shown as it is. */
export const COMMISSION_STATUS_LABEL_KEYS: Readonly<Record<string, string>> = {
  PENDING: `${NS}.detail.commission.PENDING`,
  POSTED: `${NS}.detail.commission.POSTED`,
  NOT_REQUIRED: `${NS}.detail.commission.NOT_REQUIRED`,
};

/** Translation keys of the messages the screens raise themselves. */
export const FRANCHISE_MATRIMONY_KEYS = {
  proposalsFailed: `${NS}.proposals.errors.loadFailed`,
  chooseBothCustomers: `${NS}.proposals.errors.chooseBoth`,
  sameCustomer: `${NS}.proposals.errors.sameCustomer`,
  proposalCreated: `${NS}.proposals.toast.created`,
  lookupFailed: `${NS}.proposals.errors.lookupFailed`,
  createFailed: `${NS}.proposals.errors.createFailed`,
  detailFailed: `${NS}.detail.errors.loadFailed`,
  chooseStage: `${NS}.detail.errors.chooseStage`,
  answeredByRequired: `${NS}.detail.errors.answeredBy`,
  reasonRequired: `${NS}.detail.errors.reason`,
  meetingRequired: `${NS}.detail.errors.meeting`,
  stepRecorded: `${NS}.detail.toast.recorded`,
  chooseSide: `${NS}.detail.confirm.errors.chooseSide`,
  confirmAnsweredBy: `${NS}.detail.confirm.errors.answeredBy`,
  confirmMode: `${NS}.detail.confirm.errors.mode`,
  confirmEvidence: `${NS}.detail.confirm.errors.evidence`,
  confirmFailed: `${NS}.detail.confirm.errors.failed`,
  confirmedOne: `${NS}.detail.confirm.toast.one`,
  confirmedBoth: `${NS}.detail.confirm.toast.both`,
  stepFailed: `${NS}.detail.errors.stepFailed`,
  biodataFailed: `${NS}.biodata.errors.loadFailed`,
  biodataSaved: `${NS}.biodata.toast.saved`,
  biodataSaveFailed: `${NS}.biodata.errors.saveFailed`,
  chooseCustomer: `${NS}.biodata.errors.chooseCustomer`,
  chooseConsentMode: `${NS}.biodata.errors.chooseConsentMode`,
  evidenceRequired: `${NS}.biodata.errors.evidence`,
  consentRecorded: `${NS}.biodata.toast.consentRecorded`,
  consentFailed: `${NS}.biodata.errors.consentFailed`,
} as const;
