/** The deployment switches that decide what a member and a visitor are offered. */
export interface SelfRegistrationFeatures {
  registrationEnabled: boolean;
  passwordAtSignup: boolean;
  plansVisible: boolean;
  selfPurchase: boolean;
  /** The organization a sign-up joins, when the deployment fixes one. */
  organizationCode?: string | null;
  /** The calling code put in front of a mobile number typed without one, e.g. `+91`. */
  defaultCountryCode?: string;
}

/** The part of `GET /account/me` this app reads. */
export interface AccountSelf {
  accountStatus?: string;
}
