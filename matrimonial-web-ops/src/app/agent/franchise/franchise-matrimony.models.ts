/** Where a broker-led proposal stands (mirrors matrimonial-api's ProposalStage). Codes go to the API; show the translated label. */
export type ProposalStage =
  | 'REQUESTED'
  | 'SHARED'
  | 'A_LIKED'
  | 'SHOWN_TO_B'
  | 'B_LIKED'
  | 'MEETING_SET'
  | 'MET'
  | 'FAMILY_TALKS'
  | 'FAMILIES_AGREED'
  | 'MARRIAGE_FIXED'
  | 'CONFIRMED'
  | 'A_DECLINED'
  | 'B_DECLINED'
  | 'FAMILIES_DECLINED'
  | 'WITHDRAWN';

export type AnsweredBy = 'CUSTOMER' | 'PARENT' | 'FAMILY';
export type AnswerChannel = 'IN_PERSON' | 'PHONE' | 'OTHER';
export type ConsentMode = 'SIGNED_FORM' | 'OTP' | 'VERBAL_RECORDED';
export type Side = 'A' | 'B';
export type CommissionStatus = 'PENDING' | 'POSTED' | 'NOT_REQUIRED';
export type JobSector = 'GOVERNMENT' | 'PRIVATE' | 'BUSINESS' | 'AGRICULTURE' | 'SELF_EMPLOYED' | 'OTHER';

/** How to reach the agent who onboarded a customer (the person to call to arrange an introduction). */
export interface AgentContact {
  agentUserId: string;
  email: string | null;
  phoneNumber: string | null;
}

/** One side of a proposal. The list leaves {@code agent} null; the single-proposal detail fills it. */
export interface ProposalSide {
  profileId: string;
  fullName: string | null;
  city: string | null;
  agent: AgentContact | null;
}

/** A customer found by name across franchises, for picking the other side of a proposal. */
export interface CustomerLookup {
  profileId: string;
  fullName: string | null;
  city: string | null;
  age: number | null;
  franchiseId: string | null;
  consentGiven: boolean;
  agent: AgentContact | null;
}

export interface Proposal {
  id: string;
  /** A's franchise; null when the organization itself serves A. */
  franchiseId: string | null;
  /** B's franchise when it differs from A's (B's agent mediates their side). */
  franchiseBId: string | null;
  sideA: ProposalSide;
  sideB: ProposalSide;
  stage: ProposalStage;
  meetingAt: string | null;
  meetingVenue: string | null;
  weddingDate: string | null;
  declineReason: string | null;
  /** When each family confirmed the fixed marriage; the proposal is CONFIRMED once both have. */
  confirmedAAt: string | null;
  confirmedBAt: string | null;
  /** Where booking the success fee to the franchise ledger stands; null until the marriage is confirmed. */
  commissionStatus: CommissionStatus | null;
  commissionError: string | null;
  createdAt: string;
  updatedAt: string;
}

/** One recorded step of a proposal. */
export interface ProposalEvent {
  fromStage: ProposalStage | null;
  toStage: ProposalStage;
  actorUserId: string;
  answeredBy: AnsweredBy | null;
  channel: AnswerChannel | null;
  reason: string | null;
  note: string | null;
  at: string;
}

/** A proposal with its steps and the stages it may move to next. */
export interface ProposalDetail {
  proposal: Proposal;
  events: ProposalEvent[];
  allowedNext: ProposalStage[];
}

/** What the agent records: the stage the proposal moves to, and what that stage needs. */
export interface ProposalStepRequest {
  stage: ProposalStage;
  answeredBy: AnsweredBy | null;
  channel: AnswerChannel | null;
  reason: string | null;
  note: string | null;
  meetingAt: string | null;
  meetingVenue: string | null;
  weddingDate: string | null;
}

/** One family's confirmation that the fixed marriage will go ahead. */
export interface ProposalConfirmRequest {
  side: Side;
  answeredBy: AnsweredBy;
  channel: AnswerChannel | null;
  mode: ConsentMode;
  evidenceDocumentId: string | null;
}

export interface ProposalCreateRequest {
  profileAId: string;
  profileBId: string;
}

/** The land, job, family and horoscope details of a franchise customer, with whether consent to be shown is recorded. */
export interface FranchiseBiodata {
  profileId: string;
  franchiseId: string | null;
  landAcres: number | null;
  landDetails: string | null;
  propertyDetails: string | null;
  employer: string | null;
  jobSector: JobSector | null;
  jobLocation: string | null;
  fatherName: string | null;
  fatherOccupation: string | null;
  motherName: string | null;
  motherOccupation: string | null;
  siblings: string | null;
  nativePlace: string | null;
  relatives: string | null;
  expectations: string | null;
  birthTime: string | null;
  birthPlace: string | null;
  horoscopeDocumentId: string | null;
  consentGiven: boolean;
  consentAt: string | null;
  consentMode: ConsentMode | null;
  consentEvidenceDocumentId: string | null;
  updatedAt: string | null;
}

/** The fields an agent fills in (everything in {@link FranchiseBiodata} except the ids and the consent). */
export type FranchiseBiodataRequest = Omit<
  FranchiseBiodata,
  'profileId' | 'franchiseId' | 'consentGiven' | 'consentAt' | 'consentMode' | 'consentEvidenceDocumentId' | 'updatedAt'
>;

export interface ConsentRequest {
  mode: ConsentMode;
  evidenceDocumentId: string | null;
}

/** Body of `POST /agent/franchise/proposals/{id}/success-story`: the story of a confirmed marriage, with its proof already uploaded. */
export interface ProposalSuccessStoryRequest {
  title: string;
  story: string;
  proofDocumentId: string;
}
