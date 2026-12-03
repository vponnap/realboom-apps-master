/** Translation keys for the profile detail dialog (labels are resolved at render time). */
export const PROFILE_DETAIL_NS = 'matrimonyOps.profileReview.detail';

export const PROFILE_DETAIL_FIELD_LABEL_KEYS = {
  maritalStatus: `${PROFILE_DETAIL_NS}.fields.maritalStatus`,
  height: `${PROFILE_DETAIL_NS}.fields.height`,
  community: `${PROFILE_DETAIL_NS}.fields.community`,
  religion: `${PROFILE_DETAIL_NS}.fields.religion`,
  motherTongue: `${PROFILE_DETAIL_NS}.fields.motherTongue`,
  gothram: `${PROFILE_DETAIL_NS}.fields.gothram`,
  nakshatra: `${PROFILE_DETAIL_NS}.fields.nakshatra`,
  education: `${PROFILE_DETAIL_NS}.fields.education`,
  profession: `${PROFILE_DETAIL_NS}.fields.profession`,
  annualIncome: `${PROFILE_DETAIL_NS}.fields.annualIncome`,
  diet: `${PROFILE_DETAIL_NS}.fields.diet`,
  bodyType: `${PROFILE_DETAIL_NS}.fields.bodyType`,
  familyType: `${PROFILE_DETAIL_NS}.fields.familyType`,
  familyValues: `${PROFILE_DETAIL_NS}.fields.familyValues`,
  createdBy: `${PROFILE_DETAIL_NS}.fields.createdBy`,
} as const;

export const PROFILE_DETAIL_PAYMENT_KEYS = {
  total: `${PROFILE_DETAIL_NS}.payments.total`,
  subscription: `${PROFILE_DETAIL_NS}.payments.subscription`,
  creditPack: `${PROFILE_DETAIL_NS}.payments.creditPack`,
  statusPrefix: `${PROFILE_DETAIL_NS}.payments.status`,
} as const;
