/** Number of digits in an authenticator (TOTP) code. */
export const TOTP_CODE_LENGTH = 6;

/** A complete authenticator code: exactly {@link TOTP_CODE_LENGTH} digits. */
export const TOTP_CODE_PATTERN = /^\d{6}$/;

/** The two steps of the sign-in form. */
export type LoginStep = 'credentials' | 'mfa';

/** How a notice above the form is styled: `info` (e.g. session expired) or `warning` (access refused). */
export type LoginNoticeTone = 'info' | 'warning';

/** A translated message shown above the form. */
export interface LoginNotice {
  key: string;
  tone: LoginNoticeTone;
}

/** Translation keys used by the login screen. */
export const LOGIN_I18N = {
  ariaLabel: 'walletApp.login.ariaLabel',
  title: 'walletApp.login.title',
  subtitle: 'walletApp.login.subtitle',
  logoAlt: 'walletApp.login.logoAlt',
  usernameLabel: 'walletApp.login.form.username.label',
  usernamePlaceholder: 'walletApp.login.form.username.placeholder',
  usernameRequired: 'walletApp.login.form.username.required',
  passwordLabel: 'walletApp.login.form.password.label',
  passwordPlaceholder: 'walletApp.login.form.password.placeholder',
  passwordRequired: 'walletApp.login.form.password.required',
  passwordShow: 'walletApp.login.form.password.show',
  passwordHide: 'walletApp.login.form.password.hide',
  mfaTitle: 'walletApp.login.mfa.title',
  mfaDescription: 'walletApp.login.mfa.description',
  totpLabel: 'walletApp.login.form.totp.label',
  totpInvalid: 'walletApp.login.form.totp.invalid',
  signIn: 'walletApp.login.actions.signIn',
  signingIn: 'walletApp.login.actions.signingIn',
  verify: 'walletApp.login.actions.verify',
  back: 'walletApp.login.actions.back',
} as const;
