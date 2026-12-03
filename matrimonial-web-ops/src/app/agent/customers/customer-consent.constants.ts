import { ConsentMethod, ConsentPurpose } from './customer-consent.models';

const NS = 'matrimonyOps.agent.customerConsent';

/** Privileges (exact names in privilege.json) behind the actions of the consent screen. */
export const CUSTOMER_CONSENT_PRIVILEGES = {
  list: 'MATRIMONY_AGENT_CUSTOMER_CONSENT_LIST',
  sendOtp: 'MATRIMONY_AGENT_CUSTOMER_CONSENT_OTP_CREATE',
  verifyOtp: 'MATRIMONY_AGENT_CUSTOMER_CONSENT_OTP_VERIFY_CREATE',
  signedForm: 'MATRIMONY_AGENT_CUSTOMER_CONSENT_SIGNED_FORM_CREATE',
  withdraw: 'MATRIMONY_AGENT_CUSTOMER_CONSENT_DELETE',
} as const;

/** The purposes an agent can record, in the order shown. The first three are ticked by default. */
export const CONSENT_PURPOSES: readonly ConsentPurpose[] = ['PROFILE_CREATE', 'PROFILE_PUBLISH', 'CONTACT_VIA_AGENT', 'SUCCESS_STORY'];
export const DEFAULT_CONSENT_PURPOSES: readonly ConsentPurpose[] = ['PROFILE_CREATE', 'PROFILE_PUBLISH', 'CONTACT_VIA_AGENT'];

/** Translation keys of the purposes and methods; a code with no key is shown as it is. */
export const CONSENT_PURPOSE_KEYS: Readonly<Record<ConsentPurpose, string>> = {
  PROFILE_CREATE: `${NS}.purposes.PROFILE_CREATE`,
  PROFILE_PUBLISH: `${NS}.purposes.PROFILE_PUBLISH`,
  CONTACT_VIA_AGENT: `${NS}.purposes.CONTACT_VIA_AGENT`,
  SUCCESS_STORY: `${NS}.purposes.SUCCESS_STORY`,
};
export const CONSENT_METHOD_KEYS: Readonly<Record<ConsentMethod, string>> = {
  OTP: `${NS}.methods.OTP`,
  SIGNED_FORM: `${NS}.methods.SIGNED_FORM`,
  IN_APP: `${NS}.methods.IN_APP`,
};

export const CUSTOMER_CONSENT_KEYS = {
  chooseCustomer: `${NS}.errors.chooseCustomer`,
  choosePurpose: `${NS}.errors.choosePurpose`,
  enterCode: `${NS}.errors.enterCode`,
  enterEvidence: `${NS}.errors.enterEvidence`,
  loadFailed: `${NS}.errors.loadFailed`,
  failed: `${NS}.errors.failed`,
  codeSent: `${NS}.toast.codeSent`,
  recorded: `${NS}.toast.recorded`,
  withdrawn: `${NS}.toast.withdrawn`,
} as const;

/** Query parameter that preselects the customer (set by the add-customer result). */
export const CONSENT_CUSTOMER_QUERY_PARAM = 'customer';
