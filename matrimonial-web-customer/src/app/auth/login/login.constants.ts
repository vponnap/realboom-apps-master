/**
 * The steps of the sign-in form: where to send the code, the code itself, then an authenticator code if the account has MFA.
 * `resetEmail` and `resetCode` are the forgot-password flow: the account's email, then the emailed code with the new password;
 * `resetDone` is the confirmation shown once the new password is saved.
 */
export type LoginStep = 'destination' | 'otp' | 'mfa' | 'resetEmail' | 'resetCode' | 'resetDone';

/** How a notice above the form is styled: `info` (e.g. session expired) or `warning`. */
export type LoginNoticeTone = 'info' | 'warning';

/** A translated message shown above the form. */
export interface LoginNotice {
  key: string;
  tone: LoginNoticeTone;
}

/**
 * Whether members may sign in with a mobile number. Switched off for now: the Mobile tab and the phone field are hidden and the
 * form starts on Email. Flip to true to bring them back (nothing else needs to change).
 */
export const PHONE_LOGIN_ENABLED = false;

/** Seconds before another code may be asked for when UAM does not say. */
export const DEFAULT_RESEND_SECONDS = 30;

/** Translation keys used by the login screen. */
export const LOGIN_I18N = {
  ariaLabel: 'customerApp.login.ariaLabel',
  title: 'customerApp.login.title',
  subtitle: 'customerApp.login.subtitle',
  logoAlt: 'customerApp.login.logoAlt',
  channelPhone: 'customerApp.login.form.channel.phone',
  channelEmail: 'customerApp.login.form.channel.email',
  phoneLabel: 'customerApp.login.form.phone.label',
  phoneInvalid: 'customerApp.login.form.phone.invalid',
  emailLabel: 'customerApp.login.form.email.label',
  emailPlaceholder: 'customerApp.login.form.email.placeholder',
  emailInvalid: 'customerApp.login.form.email.invalid',
  otpTitle: 'customerApp.login.otp.title',
  otpDescription: 'customerApp.login.otp.description',
  otpLabel: 'customerApp.login.form.otp.label',
  otpInvalid: 'customerApp.login.form.otp.invalid',
  resendIn: 'customerApp.login.otp.resendIn',
  resend: 'customerApp.login.otp.resend',
  mfaTitle: 'customerApp.login.mfa.title',
  mfaDescription: 'customerApp.login.mfa.description',
  totpLabel: 'customerApp.login.form.totp.label',
  totpInvalid: 'customerApp.login.form.totp.invalid',
  sendCode: 'customerApp.login.actions.sendCode',
  sending: 'customerApp.login.actions.sending',
  channelPassword: 'customerApp.login.form.channel.password',
  passwordSubtitle: 'customerApp.login.passwordSubtitle',
  passwordLabel: 'customerApp.login.form.password.label',
  passwordPlaceholder: 'customerApp.login.form.password.placeholder',
  passwordInvalid: 'customerApp.login.form.password.invalid',
  signIn: 'customerApp.login.actions.signIn',
  signingIn: 'customerApp.login.actions.signingIn',
  verify: 'customerApp.login.actions.verify',
  verifying: 'customerApp.login.actions.verifying',
  back: 'customerApp.login.actions.back',
  forgotLink: 'customerApp.login.forgot.link',
  forgotTitle: 'customerApp.login.forgot.title',
  forgotEmailDescription: 'customerApp.login.forgot.emailDescription',
  forgotCodeDescription: 'customerApp.login.forgot.codeDescription',
  newPasswordLabel: 'customerApp.login.forgot.newPassword.label',
  newPasswordPlaceholder: 'customerApp.login.forgot.newPassword.placeholder',
  newPasswordInvalid: 'customerApp.login.forgot.newPassword.invalid',
  confirmPasswordLabel: 'customerApp.login.forgot.confirmPassword.label',
  confirmPasswordInvalid: 'customerApp.login.forgot.confirmPassword.invalid',
  resetPassword: 'customerApp.login.forgot.actions.reset',
  resettingPassword: 'customerApp.login.forgot.actions.resetting',
  backToSignIn: 'customerApp.login.forgot.actions.backToSignIn',
  resetSuccess: 'customerApp.login.forgot.success',
  resetDoneTitle: 'customerApp.login.forgot.successTitle',
  resetDoneAction: 'customerApp.login.forgot.successAction',
  show: 'customerApp.password.show',
  hide: 'customerApp.password.hide',
} as const;
