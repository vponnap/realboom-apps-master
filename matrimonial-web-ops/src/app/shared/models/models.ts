// Flat file of every DTO/interface the ops portal talks to matrimonial-api
// with — mirrors the backend's DTO shapes exactly (field-for-field), so a
// component can pass an API response straight through without remapping.

import { RouAmount } from 'rou-shared-lib';

export type Gender = 'MALE' | 'FEMALE';
export type MaritalStatus = 'NEVER_MARRIED' | 'DIVORCED' | 'WIDOWED' | 'AWAITING_DIVORCE';
export type Diet = 'VEGETARIAN' | 'NON_VEGETARIAN' | 'EGGETARIAN' | 'VEGAN';
export type BodyType = 'SLIM' | 'AVERAGE' | 'ATHLETIC' | 'HEAVY';
export type FamilyType = 'NUCLEAR' | 'JOINT';
export type FamilyValues = 'TRADITIONAL' | 'MODERATE' | 'LIBERAL';
export type ProfileCreatedBy = 'SELF' | 'PARENT' | 'SIBLING' | 'RELATIVE' | 'FRIEND';
export type ReviewStatus = 'PENDING_REVIEW' | 'APPROVED' | 'REJECTED';
export type ReportReason =
  'INAPPROPRIATE_PHOTOS' | 'FAKE_PROFILE' | 'HARASSMENT' | 'SPAM' | 'OTHER';
export type ReportStatus = 'PENDING' | 'ACTIONED' | 'DISMISSED';
export type ReportEnforcementAction = 'NONE' | 'WARNING' | 'SUSPEND_ACCOUNT';
export type AuditAction =
  | 'PROFILE_APPROVED'
  | 'PROFILE_REJECTED'
  | 'REPORT_ACTIONED'
  | 'REPORT_DISMISSED'
  | 'SUCCESS_STORY_APPROVED'
  | 'SUCCESS_STORY_REJECTED'
  | 'OPS_USER_SUSPENDED'
  | 'CUSTOMER_ACCOUNT_WARNED'
  | 'CUSTOMER_ACCOUNT_SUSPENDED';
export type AuditEntityType = 'PROFILE' | 'REPORT' | 'SUCCESS_STORY' | 'OPS_USER' | 'USER';
export type ConfigCategory =
  | 'COMMUNITY'
  | 'RELIGION'
  | 'EDUCATION'
  | 'PROFESSION'
  | 'MOTHER_TONGUE'
  | 'GOTHRAM'
  | 'NAKSHATRA'
  | 'COUNTRY'
  | 'STATE'
  | 'CITY';
export type AccountStatus =
  | 'ACTIVE'
  | 'DEACTIVATED'
  | 'DELETED'
  | 'SUSPENDED'
  | 'PENDING_ACTIVATION';
export type OpsNotificationType =
  'PROFILE_PENDING_REVIEW' | 'REPORT_PENDING' | 'SUCCESS_STORY_PENDING' | 'AGENT_REQUEST';

// ---- Error envelope (every non-2xx response from matrimonial-api) ----
export interface ApiErrorEnvelope {
  timestamp: string;
  status: number;
  errorCode: string;
  message: string;
  fieldErrors?: Record<string, string>;
}

// ---- Auth ----
export interface LoginRequest {
  email: string;
  password: string;
}

export interface LoginResponse {
  accessToken: string;
  tokenType: string;
  expiresInSeconds: number;
  accountReactivated: boolean;
  forcePasswordChange: boolean;
}

/** A staff member as UAM's user directory returns them (id, name and email only). */
export interface StaffMember {
  id: string;
  displayName: string;
  email: string | null;
}

// ---- Agents / associates ----
export interface Agent {
  userId: string;
  email: string;
  accountStatus: AccountStatus;
  referralCode: string;
  totalReferrals: number;
  rewardedReferrals: number;
  totalCreditsEarned: number;
  createdAt: string;
}

export interface AgentReferral {
  referredUserId: string;
  /** The customer's profile; null until one is filed. */
  profileId?: string | null;
  email: string | null;
  fullName: string | null;
  accountStatus: AccountStatus | null;
  rewardCredits: number | null;
  createdAt: string;
}

/** Body of `POST /agent/customers/{userId}/fee`: the fee collected later from a customer awaiting payment. */
export interface AgentCollectFeeRequest {
  planId: string | null;
  paymentMode: OfflinePaymentMode;
  paymentReference: string | null;
  consentCollected: boolean;
}

export interface AgentCustomer {
  userId: string;
  email: string;
  profileId: string;
  accountStatus: AccountStatus;
  feeRecorded: RouAmount | null;
}

/** A plan an agent can pick when onboarding a customer; its price is the amount to collect. */
export interface OnboardingPlanOption {
  id: string;
  name: string;
  price: RouAmount | null;
  durationDays: number;
}

/** What the Add customer screen needs: the configured fee, the plans, and this deployment's onboarding policy. */
export interface OnboardingFee {
  amount: RouAmount | null;
  plans?: OnboardingPlanOption[];
  /** The offline modes the agent may record (cash first; more when the deployment enables them). */
  paymentModes?: OfflinePaymentMode[];
  consentRequired?: boolean;
  planRequired?: boolean;
  /** When false (the default) the agent's consent activates the customer; when true Ops confirm the money first. */
  approvalRequired?: boolean;
}

export type OfflinePaymentMode = 'CASH' | 'UPI' | 'BANK_TRANSFER' | 'CHEQUE' | 'OTHER';

// ---- Offline-payment activation queue ----
/** How a customer's account came to exist: they signed up themselves, an agent added them, or staff did. */
export type RegistrationSource = 'SELF' | 'AGENT' | 'OPS';

export interface PendingCustomer {
  userId: string;
  email: string;
  phoneNumber: string | null;
  registeredAt: string;
  profileId: string | null;
  fullName: string | null;
  onboardingFeeAmount: RouAmount | null;
  collectedAmount: RouAmount | null;
  collectedDetails: string | null;
  /** Absent on a server that does not record it yet. */
  registrationSource?: RegistrationSource | null;
  /** Where they signed up (web, app, ...): informational. */
  registeredVia?: string | null;
}

export interface CustomerActivationResponse {
  userId: string;
  accountStatus: AccountStatus;
  /** The plan the customer was activated on, when one was chosen. */
  planName?: string | null;
  planExpiresAt?: string | null;
}

// ---- Own account (profile/settings screen) ----
export interface AccountSelfResponse {
  userId: string;
  email: string;
  roles: string[];
  accountStatus: AccountStatus;
  phoneNumber: string | null;
  phoneVerified: boolean;
  /** Null when the account has no picture - the UI falls back to initials. */
  avatarFileId: string | null;
  passwordChangedAt: string | null;
  lastLoginAt: string | null;
  lastFailedLoginAt: string | null;
  failedLoginAttempts: number;
  createdAt: string;
  passwordRotationDue: boolean;
}

export interface AvatarUploadResponse {
  avatarFileId: string;
}

export interface ChangePasswordRequest {
  currentPassword: string;
  newPassword: string;
}

export interface SecurityPolicyResponse {
  sessionTimeoutMinutes: number;
  passwordRotationDays: number;
  forcePasswordChangeOnFirstLogin: boolean;
  updatedAt: string;
  updatedByUserId: string | null;
}

export interface SecurityPolicyRequest {
  sessionTimeoutMinutes: number;
  passwordRotationDays: number;
  forcePasswordChangeOnFirstLogin: boolean;
}

export type PaymentGatewayType = 'DEV_LOGGING' | 'RAZORPAY' | 'PAYU' | 'TOUCAN';

export interface OperationalSettingsResponse {
  matchWeightAge: number;
  matchWeightLocation: number;
  matchWeightCommunity: number;
  matchWeightEducationProfession: number;
  matchWeightHeight: number;
  matchWeightMaritalStatus: number;
  matchWeightIncome: number;
  matchTopN: number;
  matchCandidatePoolSize: number;
  interestResendCooldownDays: number;
  interestFreeDailyLimit: number;
  boostDurationHours: number;
  rateLimitRegisterIpCapacity: number;
  rateLimitRegisterIpWindowMinutes: number;
  rateLimitRegisterEmailCapacity: number;
  rateLimitRegisterEmailWindowMinutes: number;
  rateLimitLoginIpCapacity: number;
  rateLimitLoginIpWindowMinutes: number;
  rateLimitLoginEmailCapacity: number;
  rateLimitLoginEmailWindowMinutes: number;
  rateLimitPhoneOtpCapacity: number;
  rateLimitPhoneOtpWindowMinutes: number;
  activePaymentGatewayProvider: PaymentGatewayType;
  phoneOtpExpiryMinutes: number;
  maxPhotoSizeBytes: number;
  maxPhotosPerProfile: number;
  maxProfilesPerDigestRun: number;

  /** When true, new profiles skip the review queue entirely - see the Moderation tab. */
  autoApproveProfiles: boolean;
  onboardingFeeAmount: RouAmount | null;
  agentReferralRewardCredits: number;
  customerReferralRewardCredits: number;
  updatedAt: string;
  updatedByUserId: string | null;
}

export interface MatchingWeightsRequest {
  weightAge: number;
  weightLocation: number;
  weightCommunity: number;
  weightEducationProfession: number;
  weightHeight: number;
  weightMaritalStatus: number;
  weightIncome: number;
  topN: number;
  candidatePoolSize: number;
}

export interface InterestSettingsRequest {
  resendCooldownDays: number;
  freeDailyLimit: number;
}

export interface BoostSettingsRequest {
  durationHours: number;
}

export interface RateLimitSettingsRequest {
  registerIpCapacity: number;
  registerIpWindowMinutes: number;
  registerEmailCapacity: number;
  registerEmailWindowMinutes: number;
  loginIpCapacity: number;
  loginIpWindowMinutes: number;
  loginEmailCapacity: number;
  loginEmailWindowMinutes: number;
  phoneOtpCapacity: number;
  phoneOtpWindowMinutes: number;
}

export interface PaymentGatewaySettingsRequest {
  activeProvider: PaymentGatewayType;
}

export interface AccountLimitsRequest {
  phoneOtpExpiryMinutes: number;
  maxPhotoSizeBytes: number;
  maxPhotosPerProfile: number;
  maxProfilesPerDigestRun: number;

  /** When true, new profiles skip the review queue entirely - see the Moderation tab. */
  autoApproveProfiles: boolean;
}

export interface UserSessionResponse {
  id: string;
  device: string;
  browser: string;
  ipAddress: string;
  createdAt: string;
  lastActiveAt: string;
  current: boolean;
  revoked: boolean;
}

// ---- Ops notifications (real, persisted feed — see OpsNotificationService) ----
export interface OpsNotification {
  id: string;
  type: OpsNotificationType;
  message: string;
  relatedEntityId: string;
  read: boolean;
  createdAt: string;
}

// ---- Analytics ----
/** Counts of `AnalyticsSummary` the host menu can show as "waiting" badges. */
export type BadgeKey = 'pendingReviewProfiles' | 'pendingReports' | 'pendingSuccessStories';

export interface AnalyticsSummary {
  totalUsers: number;
  activeUsers: number;
  deactivatedUsers: number;
  deletedUsers: number;

  totalProfiles: number;
  pendingReviewProfiles: number;
  approvedProfiles: number;
  rejectedProfiles: number;

  totalInterests: number;
  pendingInterests: number;
  acceptedInterests: number;
  declinedInterests: number;

  totalMessages: number;

  pendingReports: number;
  actionedReports: number;
  dismissedReports: number;

  totalReferrals: number;

  pendingSuccessStories: number;
  approvedSuccessStories: number;
  rejectedSuccessStories: number;

  // Gross and net are reported separately, not just netted: "took 50,000, gave 8,000 back"
  // and "took 42,000" are different facts about the business.
  grossCollected: RouAmount | null;
  totalRefunded: RouAmount | null;
  netCollected: RouAmount | null;

  succeededPayments: number;
  pendingPayments: number;
  failedPayments: number;
  refundedPayments: number;

  activeSubscriptions: number;
}

// ---- Profile review ----
export interface OpsProfile {
  id: string;
  fullName: string;
  gender: Gender;
  dateOfBirth: string;
  maritalStatus: MaritalStatus;
  heightCm: number | null;
  community: string | null;
  religion: string | null;
  motherTongue: string | null;
  education: string | null;
  profession: string | null;
  /** Annual income { code, value } (money stage 3). */
  annualIncome: RouAmount | null;
  country: string | null;
  state: string | null;
  city: string | null;
  aboutMe: string | null;
  diet: Diet | null;
  gothram: string | null;
  nakshatra: string | null;
  bodyType: BodyType | null;
  familyType: FamilyType | null;
  familyValues: FamilyValues | null;
  createdBy: ProfileCreatedBy | null;
  photoIds: string[];
  reviewStatus: ReviewStatus;
  referralCode: string | null;
}

export interface ReviewDecisionRequest {
  notes?: string;
}

// ---- Reports ----
export interface OpsReport {
  id: string;
  reporterProfileId: string;
  reportedProfileId: string;
  reason: ReportReason;
  notes: string | null;
  status: ReportStatus;
  createdAt: string;
  reviewerUserId: string | null;
  reviewedAt: string | null;
  resolutionNotes: string | null;
  enforcementAction: ReportEnforcementAction | null;
}

export interface ReportDecisionRequest {
  notes?: string;
  enforcementAction?: ReportEnforcementAction;
}

// ---- Audit log ----
export interface AuditLog {
  id: string;
  actorUserId: string;
  actorEmail: string;
  action: AuditAction;
  entityType: AuditEntityType;
  entityId: string;
  details: string | null;
  createdAt: string;
}

// ---- Blocks (moderation visibility) ----
export interface OpsBlock {
  id: string;
  blockerProfileId: string;
  blockerFullName: string;
  blockedProfileId: string;
  blockedFullName: string;
  createdAt: string;
}

// ---- Success stories ----
/** A story in the review queue, as matrimonial-api's SuccessStoryResponse sends it. */
export interface OpsSuccessStory {
  id: string;
  submitterProfileId: string;
  submitterFullName: string | null;
  partnerProfileId: string | null;
  partnerFullName: string | null;
  title: string;
  story: string;
  status: ReviewStatus;
  createdAt: string;
  reviewerUserId?: string | null;
  reviewedAt?: string | null;
  reviewNotes?: string | null;
}

// ---- RM (relationship manager) cases ----
export interface RmAssignment {
  profileId: string;
  profileFullName: string;
  opsUserId: string;
  opsUserEmail: string;
  assignedAt: string;
  updatedAt: string;
}

export interface RmNote {
  id: string;
  profileId: string;
  opsUserId: string;
  opsUserEmail: string;
  note: string;
  createdAt: string;
}

export interface AssignRmRequest {
  opsUserId?: string;
}

export interface AddRmNoteRequest {
  note: string;
}

// ---- Platform config ----
export interface PlatformConfigOption {
  id: string;
  category: ConfigCategory;
  value: string;
  /** A state's country or a city's state; absent for the lists without a hierarchy. */
  parentValue?: string | null;
  active: boolean;
  displayOrder: number;
}

export interface CreatePlatformConfigOptionRequest {
  category: ConfigCategory;
  value: string;
  /** Required for a STATE (its country) and a CITY (its state). */
  parentValue?: string;
  displayOrder: number;
}

// ---- Photo verification ----
export interface PhotoVerificationQueueItem {
  photoId: string;
  profileId: string;
  profileFullName: string;
  contentType: string;
  sizeBytes: number;
  createdAt: string;
}

// ---- Payments (ops console) ----
export type PaymentStatus = 'CREATED' | 'PENDING' | 'SUCCEEDED' | 'FAILED' | 'CANCELLED' | 'EXPIRED';
export type PaymentTransactionType = 'SUBSCRIPTION' | 'CREDIT_PACK';
// PaymentGatewayType is already declared above for the operational-settings screen.
export type RefundStatus = 'PENDING' | 'SUCCEEDED' | 'FAILED';

/** GATEWAY sends money back via the provider; MANUAL records one already issued elsewhere. */
export type RefundMode = 'GATEWAY' | 'MANUAL';

export interface Refund {
  id: string;
  paymentTransactionId: string;
  amount: RouAmount | null;
  status: RefundStatus;
  issuedByUserId: string;
  reason: string;
  gatewayReference: string | null;
  /** What the reversal did to the customer's entitlement, in plain words. */
  entitlementOutcome: string | null;
  failureReason: string | null;
  createdAt: string;
}

export interface OpsPaymentTransaction {
  id: string;
  profileId: string;
  /** Null when the profile has been deleted - the payment is still shown. */
  customerName: string | null;
  type: PaymentTransactionType;
  referenceId: string;
  productName: string | null;
  amount: RouAmount | null;
  status: PaymentStatus;
  gatewayType: PaymentGatewayType;
  gatewayReference: string | null;
  createdAt: string;
  updatedAt: string;
  /** Null when this payment has not been refunded. */
  refund: Refund | null;
}

export interface PaymentStatusOverrideRequest {
  status: PaymentStatus;
  reason: string;
}

export interface PaymentRefundRequest {
  mode: RefundMode;
  amount?: RouAmount | null;
  reason: string;
  externalReference?: string;
}

// ---- Match digest ----
export interface MatchDigestSummary {
  profilesConsidered: number;
  digestsSent: number;
}

// ---- Monetization (subscription plans) ----

export type PlanTier = 'SILVER' | 'GOLD' | 'PLATINUM';

export interface SubscriptionPlan {
  id: string;
  name: string;
  durationDays: number;
  price: RouAmount | null;
  active: boolean;
  tier: PlanTier | null;
  tagline: string | null;
  /** Extra benefit lines Ops typed. */
  benefits: string[];
  /** -1 unlimited, 0 none, n a cap while the plan runs. */
  contactViews: number;
  unlimitedInterests: boolean;
  premiumSearchFilters: boolean;
  profileHighlight: boolean;
  relationshipManager: boolean;
  recommended: boolean;
  sortOrder: number;
  /** The price before a discount, or null. */
  listPrice: RouAmount | null;
  discountPercent: number | null;
  /** True for a plan every organization sees (no owner organization). */
  shared?: boolean;
  /** True when the signed-in user may change the plan. */
  editable?: boolean;
}

/** The body of creating or editing a plan (the same for both). */
export interface CreateSubscriptionPlanRequest {
  name: string;
  durationDays: number;
  price: RouAmount | null;
  tier: PlanTier | null;
  tagline: string | null;
  benefits: string[];
  contactViews: number;
  unlimitedInterests: boolean;
  premiumSearchFilters: boolean;
  profileHighlight: boolean;
  relationshipManager: boolean;
  recommended: boolean;
  sortOrder: number;
  listPrice: RouAmount | null;
  active?: boolean;
}

export interface SubscriptionPlanSummary {
  totalPlans: number;
  activePlans: number;
  activeMembers: number;
  expiringSoon: number;
  expiringWithinDays: number;
  perPlan: { planId: string; activeMembers: number; expiringSoon: number }[];
}

// ---- Paged list wrapper matching matrimonial-api's Spring Data `Page<T>` response
// shape, used by every ops list endpoint. ----
export interface Page<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
  first: boolean;
  last: boolean;
  numberOfElements: number;
  empty: boolean;
}

// ---------------------------------------------------------------- ops insights
// Mirrors matrimonial-api's Analytics*Response DTOs. Every series in a time-series
// response shares the same `buckets` axis, so the UI never aligns two series itself.

export type AnalyticsInterval = 'DAY' | 'WEEK' | 'MONTH';

export interface AnalyticsSeries {
  key: string;
  unit: 'COUNT' | 'MONEY';
  values: number[];
}

export interface AnalyticsTimeSeriesResponse {
  interval: AnalyticsInterval;
  from: string;
  to: string;
  buckets: string[];
  series: AnalyticsSeries[];
}

export interface AnalyticsFunnelStage {
  key: string;
  label: string;
  count: number;
  /** Null on the first stage - there is nothing before it to convert from. */
  conversionFromPrevious: number | null;
  conversionFromStart: number;
}

export interface AnalyticsFunnelResponse {
  from: string;
  to: string;
  stages: AnalyticsFunnelStage[];
}

export interface AnalyticsReviewer {
  opsUserId: string;
  email: string;
  profilesApproved: number;
  profilesRejected: number;
  reportsActioned: number;
  reportsDismissed: number;
  successStoriesReviewed: number;
  paymentInterventions: number;
  totalDecisions: number;
}

export interface AnalyticsQueue {
  key: string;
  label: string;
  pending: number;
  oldestPendingSince: string | null;
  /** Null when nothing was decided in the range - not zero, which would read as "instant". */
  medianDecisionMinutes: number | null;
}

export interface AnalyticsOpsPerformanceResponse {
  from: string;
  to: string;
  reviewers: AnalyticsReviewer[];
  queues: AnalyticsQueue[];
}

export interface AnalyticsRevenueBreakdown {
  key: string;
  gross: RouAmount | null;
  refunded: RouAmount | null;
  net: RouAmount | null;
  succeeded: number;
  failed: number;
  successRate: number | null;
}

export interface AnalyticsRevenueResponse {
  from: string;
  to: string;
  grossCollected: RouAmount | null;
  totalRefunded: RouAmount | null;
  netCollected: RouAmount | null;
  succeededCount: number;
  averageTransactionValue: RouAmount | null;
  byGateway: AnalyticsRevenueBreakdown[];
  byProductType: AnalyticsRevenueBreakdown[];
  activeSubscriptions: number;
  subscriptionsExpiringIn30Days: number;
}

export interface AnalyticsDemographicBucket {
  key: string;
  total: number;
  male: number;
  female: number;
}

export interface AnalyticsDemographicsResponse {
  approvedProfiles: number;
  byGender: AnalyticsDemographicBucket[];
  byAgeBand: AnalyticsDemographicBucket[];
  byMaritalStatus: AnalyticsDemographicBucket[];
  byReligion: AnalyticsDemographicBucket[];
  byMotherTongue: AnalyticsDemographicBucket[];
  byEducation: AnalyticsDemographicBucket[];
  byState: AnalyticsDemographicBucket[];
  topCities: AnalyticsDemographicBucket[];
}

/** Body of POST /agent/customers: the account, the profile, and the offline fee the agent collected. */
export interface AgentCustomerRequest {
  email: string;
  mobile: string;
  /** Profile answers by key; an amount answer (the income) is sent as { code, value }. */
  profile: Record<string, string | number | boolean | RouAmount>;
  feeCollected: boolean;
  paymentMode: OfflinePaymentMode | null;
  paymentReference: string | null;
  /** The chosen plan; the amount is that plan's price, decided by the server. */
  planId: string | null;
  /** The agent's consent that they collected the amount. */
  consentCollected: boolean;
  /** The application code of this deployment's profile; the customer is granted access to it. */
  applicationCode?: string;
}

/** One purchase-or-renewal of a plan with what the member used during it (matrimonial-api SubscriptionHistoryResponse). */
export interface SubscriptionHistoryRow {
  id: string;
  planId: string;
  planName: string | null;
  tier: PlanTier | null;
  startedAt: string;
  expiresAt: string;
  status: 'ACTIVE' | 'EXPIRED' | 'CANCELLED';
  current: boolean;
  amount: RouAmount | null;
  paymentTransactionId: string | null;
  contactViewsUsed: number;
  /** -1 unlimited, 0 none, n a cap. */
  contactViewsIncluded: number;
  interestsSent: number;
  /** Messages sent while the plan ran. */
  messagesSent: number;
  /** Members who looked at the profile while the plan ran. */
  profileViewsReceived: number;
  /** Profiles saved to favourites while the plan ran. */
  profilesSaved: number;
  /** Searches run with a premium filter while the plan ran. */
  premiumSearches: number;
  profileId: string | null;
  memberName: string | null;
  memberEmail: string | null;
}
